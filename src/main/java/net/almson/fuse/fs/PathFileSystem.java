package net.almson.fuse.fs;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseServer;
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
    protected abstract Attributes getattr(String path) throws FuseErrorResponse;
    protected OpenResponse<TFileHandle> open(String path, FlagSet<LinuxOpenFlags> flags) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected void read(TFileHandle handle, long offset, int length, ByteBuffer buf) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected void write(TFileHandle handle, ByteBuffer buf) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected List<DirectoryEntry> readdir(String path, long offset) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected CreateResponse create(String path) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    
//    protected final Time ENTRY_TIMEOUT = Time.ZERO;
//    protected final Time ATTR_TIMEOUT = Time.ZERO;
    protected final Time ENTRY_TIMEOUT = Time.ofSeconds(1);
    protected final Time ATTR_TIMEOUT = Time.ofSeconds(1);
    
    
//    protected PathFileSystem (String fsName, String fsSubtype) {
//        super(fsName, fsSubtype);
//    }
    
    private static final int BLOCK_SIZE = 4096;
    private record Dentry(String path, long nodeid) {}
    
    private final Map<String, Long> pathToNodeId = new ConcurrentHashMap<>();
    private final Map<Long, String> nodeIdToPath = new ConcurrentHashMap<>();
    private final AtomicLong nodeIdGenerator = new AtomicLong(1);
    {
        pathToNodeId.put("", FuseProtocol.ROOT_ID);
        nodeIdToPath.put(FuseProtocol.ROOT_ID, "");
    }
    
//    private final Map<String, Long> fileHandleToId = new ConcurrentHashMap<>();
    private final Map<Long, TFileHandle> idToFileHandle = new ConcurrentHashMap<>();
    private final AtomicLong fileHandleIdGenerator = new AtomicLong();
    
    
    
      public @Override InitOut
    init(InHeader requestHeader, InitIn request, int bufferSize) {
        return new InitOut
            (FuseProtocol.VERSION, FuseProtocol.MINOR_VERSION
            , bufferSize
            , FlagSet.of(InitFlag.BIG_WRITES)
            , (short)0
            , (short)0
            , 0
            , 0
            , (short)0
            , (short)0);
    }
    
      public final @Override EntryOut
    lookup(InHeader requestHeader, LookupIn request) throws FuseErrorResponse {
        Dentry dentry = computePath(requestHeader.nodeid(), request.filename());
        
        Attributes attr = getattr(dentry.path());
        
        return new EntryOut
            (dentry.nodeid()
            , 1
            , ENTRY_TIMEOUT.toSecondsInt()
            , ATTR_TIMEOUT.toSecondsInt()
            , (int)(ENTRY_TIMEOUT.toNanos() % 1_000_000_000)
            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
            , new Attr
                (dentry.nodeid()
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
        Dentry dentry = getPath(requestHeader.nodeid());
        Attributes attr = getattr(dentry.path());
        return new AttrOut
            (ATTR_TIMEOUT.toSecondsInt()
            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
            , 0
            , new Attr
                (dentry.nodeid()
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
        Dentry dentry = getPath(requestHeader.nodeid());
//        TFileHandle fh = 
        
        List<DirectoryEntry> entries = readdir(dentry.path(), request.offset());
        
        var dirents = new Dirent[entries.size()];
        for (int i : range(entries.size())) {
            var e = entries.get(i);
            var childDentry = computePath(requestHeader.nodeid(), e.name());
            dirents[i] = new Dirent
                (childDentry.nodeid()
                , i+1
                , (e.attr().mode() & FileStat.S_IFMT) >> 12
                , e.name());
        }
        
        return new ReaddirOut(dirents);
    }

      public final @Override CreateOut 
    create(InHeader requestHeader, CreateIn request) throws FuseErrorResponse {
        Dentry dentry = computePath(requestHeader.nodeid(), request.filename());
        
        CreateResponse r = create(dentry.path);
        
        return new CreateOut
            (new EntryOut
                (dentry.nodeid
                , 0
                , ENTRY_TIMEOUT.toSecondsInt()
                , ATTR_TIMEOUT.toSecondsInt()
                , (int)(ENTRY_TIMEOUT.toNanos() % 1_000_000_000)
                , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
                , new Attr
                    (dentry.nodeid()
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
        Dentry dentry = getPath(requestHeader.nodeid());
        
        var r = open(dentry.path(), request.flags());
        long fh = createFileHandleId(r.fileHandle());
        
        return new OpenOut
                (fh
                , r.flags()
                , 0);
    }
    
      public void 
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
    
      private Dentry
    getPath(long nodeId) throws FuseErrorResponse.DoesntExist {
        var path = nodeIdToPath.get(nodeId);
        if (path == null)
            throw new FuseErrorResponse.DoesntExist();
        
        return new Dentry(path, nodeId);
    }
    
      private Dentry
    computePath(long parentNodeId, String filename) {
        var parentPath = nodeIdToPath.get(parentNodeId);
        if (parentPath == null)
            throw new AssertionError("Parent inode " + parentNodeId + " not in cache.");
        
        var path = parentPath + (parentNodeId != FuseProtocol.ROOT_ID ? "/" : "") + filename;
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
        
        return new Dentry(path, ino);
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
