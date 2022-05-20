package net.almson.fuse.fs;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseErrorResponse;
import net.almson.fuse.FuseProtocol;
import net.almson.fuse.FuseProtocol.*;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.RawFileSystem;
import static net.almson.util.LoopUtils.range;
import static net.almson.util.MathUtils.divideRoundingUp;
import net.almson.util.Time;
import ru.serce.jnrfuse.struct.FileStat;

/**
 *
 * @author alex
 */
public abstract class PathFileSystem<TFileHandle> implements RawFileSystem {
    
    // final init()
    // final lookup()
    // final forget()
    protected abstract Attributes getattr(String path) throws FuseErrorResponse.DoesntExist, FuseErrorResponse;
    protected OpenResponse<TFileHandle> open(String path, FlagSet<LinuxOpenFlags> flags) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected void read(TFileHandle handle, long offset, int length, ByteBuffer buf) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected void write(TFileHandle handle, ByteBuffer buf) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected List<DirectoryEntry> readdir(String path, long offset) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected CreateResponse create(String path) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    
//    protected final Time ENTRY_TIMEOUT = Time.ZERO;
//    protected final Time ATTR_TIMEOUT = Time.ZERO;
//    protected final Time ENTRY_TIMEOUT = Time.ofSeconds(1);
//    protected final Time ATTR_TIMEOUT = Time.ofSeconds(1);
    protected final Time ENTRY_TIMEOUT = Time.ofHours(1);
    protected final Time ATTR_TIMEOUT = Time.ofHours(1);
    
    
//    protected PathFileSystem (String fsName, String fsSubtype) {
//        super(fsName, fsSubtype);
//    }
    
    private static final int BLOCK_SIZE = 4096;
    private static final FlagSet<InitFlag> SUPPORTED_FLAGS
            = FlagSet.of
                    (InitFlag.BIG_WRITES
                    , InitFlag.DO_READDIRPLUS);
    
    private final Map<String, Long> pathToNodeId = new ConcurrentHashMap<>();
    private final Map<Long, String> nodeIdToPath = new ConcurrentHashMap<>();
    private final AtomicLong nodeIdGenerator = new AtomicLong(1);
    {
        pathToNodeId.put("", FuseProtocol.ROOT_NODEID);
        nodeIdToPath.put(FuseProtocol.ROOT_NODEID, "");
        pathToNodeId.put(".", FuseProtocol.UNKNOWN_NODEID);
        nodeIdToPath.put(FuseProtocol.UNKNOWN_NODEID, ".");
        pathToNodeId.put("..", FuseProtocol.UNKNOWN_NODEID);
        nodeIdToPath.put(FuseProtocol.UNKNOWN_NODEID, "..");
    }
    
//    private final Map<String, Long> fileHandleToId = new ConcurrentHashMap<>();
    private final Map<Long, TFileHandle> idToFileHandle = new ConcurrentHashMap<>();
    private final AtomicLong fileHandleIdGenerator = new AtomicLong();
    
    
    
      public @Override InitOut
    init(InHeader requestHeader, InitIn request, int bufferSize) {
        return new InitOut
            (FuseProtocol.VERSION, FuseProtocol.MINOR_VERSION
            , bufferSize
            , SUPPORTED_FLAGS
            , (short)0
            , (short)0
            , 0
            , 0
            , (short)0
            , (short)0);
    }
    
      public final @Override EntryOut
    lookup(InHeader requestHeader, LookupIn request) throws FuseErrorResponse {
        String path = getPath(requestHeader.nodeid(), request.filename());
        
        long nodeid;
        Attributes attr;
        try {
            attr = getattr(path);
            nodeid = computeNodeId(path);
        }
        catch (FuseErrorResponse e) {
            attr = Attributes.NULL;
            nodeid = FuseProtocol.UNKNOWN_NODEID;
        }
        
        return new EntryOut
            (nodeid
            , 1
            , ENTRY_TIMEOUT.toSecondsInt()
            , ATTR_TIMEOUT.toSecondsInt()
            , (int)(ENTRY_TIMEOUT.toNanos() % 1_000_000_000)
            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
            , new Attr
                (nodeid
                , attr.size()
                , divideRoundingUp(attr.size(), BLOCK_SIZE)
                , attr.atime(), attr.mtime(), attr.ctime()
                , attr.atimensec(), attr.mtimensec(), attr.ctimensec()
                , attr.mode()
                , (((attr.mode() & FileStat.S_IFDIR) != 0) ? 2 : 1)
                , attr.uid(), attr.gid()
                , 0
                , BLOCK_SIZE
                , attr.flags()));
    }
    
      public final @Override AttrOut
    getattr(InHeader requestHeader, GetattrIn request) throws FuseErrorResponse {
        long nodeid = requestHeader.nodeid();
        String path = getPath(nodeid);
        Attributes attr = getattr(path);
        return new AttrOut
            (ATTR_TIMEOUT.toSecondsInt()
            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
            , 0
            , new Attr
                (nodeid
                , attr.size()
                , divideRoundingUp(attr.size(), BLOCK_SIZE)
                , attr.atime(), attr.mtime(), attr.ctime()
                , attr.atimensec(), attr.mtimensec(), attr.ctimensec()
                , attr.mode()
                , (((attr.mode() & FileStat.S_IFDIR) != 0) ? 2 : 1)
                , attr.uid(), attr.gid()
                , 0
                , BLOCK_SIZE
                , attr.flags()));
    }
    
      public final @Override ReaddirOut
    readdir(InHeader requestHeader, ReadIn request) throws FuseErrorResponse {
        long nodeid = requestHeader.nodeid();
        String path = getPath(nodeid);
//        TFileHandle fh = 
        
        List<DirectoryEntry> entries = new ArrayList<>();
        if (request.offset() == 0) {
            entries.add(new DirectoryEntry (".", 0, Attributes.NULL));
            entries.add(new DirectoryEntry ("..", 0, Attributes.NULL));
        }
        
        entries.addAll (readdir(path, request.offset()));
        
        var dirents = new Dirent[entries.size()];
        for (int i : range(entries.size())) {
            var e = entries.get(i);
            var childPath = getPath(requestHeader.nodeid(), e.name());
            var childNodeid = computeNodeId(childPath);
            dirents[i] = new Dirent
                ((childNodeid != FuseProtocol.UNKNOWN_NODEID ? childNodeid : -1)
                , e.next_off()
                , (e.attr().mode() & FileStat.S_IFMT) >> 12
                , e.name());
        }
        
        return new ReaddirOut(dirents);
    }
    
      public final @Override ReaddirplusOut
    readdirplus(InHeader requestHeader, ReadIn request) throws FuseErrorResponse {
        long nodeid = requestHeader.nodeid();
        String path = getPath(nodeid);
//        TFileHandle fh = 
        
        List<DirectoryEntry> entries = new ArrayList<>();
        if (request.offset() == 0) {
            entries.add(new DirectoryEntry (".", 0, Attributes.NULL));
            entries.add(new DirectoryEntry ("..", 0, Attributes.NULL));
        }
        
        entries.addAll (readdir(path, request.offset()));
        
        var dirents = new DirentPlus[entries.size()];
        for (int i : range(entries.size())) {
            var e = entries.get(i);
            var childPath = getPath(requestHeader.nodeid(), e.name());
            var childNodeid = computeNodeId(childPath);
            dirents[i] = new DirentPlus
                (new EntryOut
                    (childNodeid
                    , 1
                    , ENTRY_TIMEOUT.toSecondsInt()
                    , ATTR_TIMEOUT.toSecondsInt()
                    , (int)(ENTRY_TIMEOUT.toNanos() % 1_000_000_000)
                    , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
                    , new Attr
                        ((childNodeid != FuseProtocol.UNKNOWN_NODEID ? childNodeid : -1)
                        , e.attr().size()
                        , divideRoundingUp(e.attr().size(), BLOCK_SIZE)
                        , e.attr().atime(), e.attr().mtime(), e.attr().ctime()
                        , e.attr().atimensec(), e.attr().mtimensec(), e.attr().ctimensec()
                        , e.attr().mode()
                        , (((e.attr().mode() & FileStat.S_IFDIR) != 0) ? 2 : 1)
                    , e.attr().uid(), e.attr().gid()
                    , 0
                    , BLOCK_SIZE
                    , e.attr().flags()))
                , new Dirent
                    ((childNodeid != FuseProtocol.UNKNOWN_NODEID ? childNodeid : -1)
                    , e.next_off()
                    , (e.attr().mode() & FileStat.S_IFMT) >> 12
                    , e.name()));
        }
        
        return new ReaddirplusOut(dirents);
    }

      public final @Override CreateOut 
    create(InHeader requestHeader, CreateIn request) throws FuseErrorResponse {
        long nodeid = requestHeader.nodeid();
        String path = getPath(nodeid);
        
        CreateResponse r = create(path);
        
        return new CreateOut
            (new EntryOut
                (nodeid
                , 0
                , ENTRY_TIMEOUT.toSecondsInt()
                , ATTR_TIMEOUT.toSecondsInt()
                , (int)(ENTRY_TIMEOUT.toNanos() % 1_000_000_000)
                , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
                , new Attr
                    (nodeid
                    , r.attr().size()
                    , divideRoundingUp(r.attr().size(), BLOCK_SIZE)
                    , r.attr().atime(), r.attr().mtime(), r.attr().ctime()
                    , r.attr().atimensec(), r.attr().mtimensec(), r.attr().ctimensec()
                    , r.attr().mode()
                    , (((r.attr().mode() & FileStat.S_IFDIR) != 0) ? 2 : 1)
                    , 0, 0
                    , 0
                    , BLOCK_SIZE
                    , r.attr().flags()))
            , new OpenOut
                (r.fh()
                , r.fileHandleFlags()
                , 0));
    }

      public @Override OpenOut 
    open(InHeader requestHeader, OpenIn request) throws FuseErrorResponse {
        long nodeid = requestHeader.nodeid();
        String path = getPath(nodeid);
        
        var r = open(path, request.flags());
        long fh = createFileHandleId(r.fileHandle());
        
        return new OpenOut
                (fh
                , r.flags()
                , 0);
    }
    
      public final @Override void 
    read(InHeader requestHeader, ReadIn request, ByteBuffer buffer) throws FuseErrorResponse {
        var handle = idToFileHandle.get(request.fh());

        read(handle, request.offset(), request.size(), buffer); 
    }
    
      public final @Override WriteOut
    write(InHeader requestHeader, WriteIn request, ByteBuffer buf) throws FuseErrorResponse {
//        Dentry dentry = getPath(requestHeader.nodeid());
        var handle = idToFileHandle.get(request.fh());
        
        var pos = buf.position();
        write (handle, buf);
        var written = buf.position() - pos;
        
        return new WriteOut
            (written
            , 0);
    }
    
      private String
    getPath(long parentNodeId, String filename) {
        var parentPath = nodeIdToPath.get(parentNodeId);
        if (parentPath == null)
            throw new AssertionError("Parent inode " + parentNodeId + " not in cache.");
        
        return parentPath + (parentNodeId != FuseProtocol.ROOT_NODEID ? "/" : "") + filename;
    }
    
      private String
    getPath(long nodeId) throws FuseErrorResponse.DoesntExist {
        var path = nodeIdToPath.get(nodeId);
        if (path == null)
            throw new FuseErrorResponse.DoesntExist();
        return path;
    }
    
      private long
    computeNodeId(String path) {
        var ino = pathToNodeId.get(path);
        if (ino == null) {
            ino = nodeIdGenerator.incrementAndGet();
            var existing = pathToNodeId.put(path, ino);
            if (existing == null)
                nodeIdToPath.put(ino, path);
            else
                // concurrent conflict
                ino = existing;
        }
        return ino;
    }
    
      private long
    createFileHandleId(TFileHandle fileHandle) {
        var id = fileHandleIdGenerator.incrementAndGet();
        var oldFh = idToFileHandle.put(id, fileHandle);
        assert oldFh == null;
        return id;
//        var ino = pathToNodeId.get(fileHandle);
//        if (ino == null) {
//            ino = nodeIdGenerator.incrementAndGet();
//            var existing = pathToNodeId.put(path, ino);
//            if (existing == null)
//                nodeIdToPath.put(ino, path);
//            else
//                // concurrent conflict
//                ino = existing;
//        }
//        
//        return new Dentry(path, ino);
    }
    
      private TFileHandle
    getFileHandle(long id) {
        var fh = idToFileHandle.get(id);
//        if (fh == null)
//            throw new FuseFS
        return fh;
//        var ino = pathToNodeId.get(fileHandle);
//        if (ino == null) {
//            ino = nodeIdGenerator.incrementAndGet();
//            var existing = pathToNodeId.put(path, ino);
//            if (existing == null)
//                nodeIdToPath.put(ino, path);
//            else
//                // concurrent conflict
//                ino = existing;
//        }
//        
//        return new Dentry(path, ino);
    }
}
