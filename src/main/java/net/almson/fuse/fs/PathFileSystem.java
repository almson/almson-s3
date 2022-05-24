package net.almson.fuse.fs;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import jnr.posix.FileStat;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseErrorResponse;
import net.almson.fuse.FuseProtocol;
import net.almson.fuse.FuseProtocol.*;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.PosixModeBits;
import net.almson.fuse.RawFileSystem;
import net.almson.util.Time;

/**
 * Abstract class that helps implement a file system based on paths and file handles rather than inode numbers.
 * It also helps implement readdir.
 * 
 * @author alex
 */
public abstract class PathFileSystem<TFileHandle, TDirHandle> implements RawFileSystem {
    
    // final init()
    // final lookup()
    // final forget()
    protected abstract Attributes getattr(String path) throws FuseErrorResponse.DoesntExist, FuseErrorResponse;
    protected Attributes setattr(String path, Attributes attr, FlagSet<SetattrValidFlag> valid) throws FuseErrorResponse.DoesntExist, FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected Attributes mkdir(String path, FlagSet<PosixModeBits> mode) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    /** The default implementation should return {@code path}, but that would require TFileHandle to be String. */
    protected abstract OpenResponse<TFileHandle> open(String path, FlagSet<LinuxOpenFlags> flags) throws FuseErrorResponse;
    protected void release(TDirHandle handle) throws FuseErrorResponse { }
    protected void read(TFileHandle handle, long offset, int length, ByteBuffer buf) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected void write(TFileHandle handle, long offset, int length, ByteBuffer buf) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    /** The default implementation should return {@code path}, but that would require TDirHandle to be String. */
    protected abstract OpenResponse<TDirHandle> opendir(String path, FlagSet<LinuxOpenFlags> flags) throws FuseErrorResponse;
    protected void releasedir(TDirHandle handle) throws FuseErrorResponse { }
    protected List<DirectoryEntry> readdir(TDirHandle handle, long offset, boolean includeAttr) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    protected CreateResponse create(String path, FlagSet<LinuxOpenFlags> flags, FlagSet<PosixModeBits> mode) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    
    protected final Time ENTRY_TIMEOUT = Time.ofSeconds(1);  // Time.MAX also ok?
    protected final Time ATTR_TIMEOUT = Time.ofSeconds(1);  // Time.MAX also ok?
    protected final Time NOTFOUND_TIMEOUT = Time.ofSeconds(1);
    
    static final int BLOCK_SIZE = 4096;
    private static final FlagSet<InitFlag> SUPPORTED_FLAGS
            = FlagSet.of
                    (InitFlag.BIG_WRITES
                    , InitFlag.MAX_PAGES
                    , InitFlag.DO_READDIRPLUS
                    , InitFlag.READDIRPLUS_AUTO);
    
    private final Map<String, Long> pathToNodeId = new ConcurrentHashMap<>();
    private final Map<Long, String> nodeIdToPath = new ConcurrentHashMap<>();
    private final AtomicLong nodeIdGenerator = new AtomicLong(1);
    {
        pathToNodeId.put("", FuseProtocol.ROOT_NODEID);
        nodeIdToPath.put(FuseProtocol.ROOT_NODEID, "");
        pathToNodeId.put(".", FuseProtocol.UNKNOWN_NODEID);
        pathToNodeId.put("..", FuseProtocol.UNKNOWN_NODEID);
    }
    
    private final AtomicLong fileHandleIdGenerator = new AtomicLong();
    private final Map<Long, Object> idToFileHandle = new ConcurrentHashMap<>();
    
    private final Map<Long, List<DirectoryEntry>> readdirRemainders = new ConcurrentHashMap<>();
    
    private final EntryOut ENTRY_NOT_FOUND
        = new EntryOut
            (FuseProtocol.UNKNOWN_NODEID
            , 0
            , NOTFOUND_TIMEOUT.toSecondsInt()
            , NOTFOUND_TIMEOUT.toSecondsInt()
            , (int)(NOTFOUND_TIMEOUT.toNanos() % 1_000_000_000)
            , (int)(NOTFOUND_TIMEOUT.toNanos() % 1_000_000_000)
            , Attributes.NULL.toAttr(0));
    
    
      public @Override InitOut
    init(InHeader requestHeader, InitIn request, int pageSize, short maxPages) {
        var bufferSize = pageSize * maxPages;
        return new InitOut
            (FuseProtocol.VERSION, FuseProtocol.MINOR_VERSION
            , (1<<17)
            , SUPPORTED_FLAGS
            , (short)0
            , (short)0
            , bufferSize
            , 0
            , maxPages
            , (short)0);
    }
    
      public final @Override EntryOut
    lookup(InHeader requestHeader, LookupIn request) throws FuseErrorResponse {
        String path = getPath(requestHeader.nodeid(), request.filename());
        
        try {
            var attr = getattr(path);
            long nodeid = lookupNodeId(path);
            return toEntryOut(nodeid, attr);
        }
        catch (FuseErrorResponse.DoesntExist e) {
            return ENTRY_NOT_FOUND;
        }
    }
    
      public final @Override AttrOut
    getattr(InHeader requestHeader, GetattrIn request) throws FuseErrorResponse {
        long nodeid = requestHeader.nodeid();
        String path = getPath(nodeid);
        Attributes attr = getattr(path);
        return toAttrOut(nodeid, attr);
    }
    
      public final @Override AttrOut
    setattr(InHeader requestHeader, SetattrIn request) throws FuseErrorResponse {
        long nodeid = requestHeader.nodeid();
        String path = getPath(nodeid);
        Attributes attr = setattr(path, new Attributes(request), request.valid());
        return toAttrOut(nodeid, attr);
    }
    
      public final @Override EntryOut
    mkdir(InHeader requestHeader, MkdirIn request) throws FuseErrorResponse {
        String path = getPath(requestHeader.nodeid(), request.dirname());
        
        Attributes attr = mkdir(path, FlagSet.of(request.mode(), PosixModeBits.class));
        long nodeid = lookupNodeId(path);
        
        return toEntryOut(nodeid, attr);
    }
    
      public final @Override OpenOut
    opendir(InHeader requestHeader, OpenIn request) throws FuseErrorResponse {
        String path = getPath(requestHeader.nodeid());
        
        OpenResponse<TDirHandle> r = opendir(path, request.flags());
        long fh = createFileHandleId(r.fileHandle());
        
        return new OpenOut(fh, r.flags(), 0);
    }
    
      public final @Override void 
    releasedir(InHeader requestHeader, ReleaseIn request) throws FuseErrorResponse {
        long fh = request.fh();
        var handle = (TDirHandle) getFileHandle(fh);
        
        try {
            releasedir(handle);
        }
        finally {
            releaseFileHandle(fh);

            if (readdirRemainders.containsKey(fh))
                readdirRemainders.remove(fh);
        }
    }
    
      public final @Override void
    readdir(InHeader requestHeader, ReadIn request, ByteBuffer out) throws FuseErrorResponse {
        readdirImpl(requestHeader, request, out, false);
    }
    
      public final @Override void
    readdirplus(InHeader requestHeader, ReadIn request, ByteBuffer out) throws FuseErrorResponse {
        readdirImpl(requestHeader, request, out, true);
    }
    
      private void
    readdirImpl(InHeader requestHeader, ReadIn request, ByteBuffer out, boolean includeAttr) throws FuseErrorResponse {
        long nodeid = requestHeader.nodeid();
        long fh = request.fh();
        var handle = (TDirHandle) getFileHandle(fh);
        
        if (readdirRemainders.containsKey(fh)) {
            var remainder = readdirFill(out, readdirRemainders.get(fh), nodeid, includeAttr);
            if (remainder != null)
                readdirRemainders.put(fh, remainder);
            else
                readdirRemainders.remove(fh);
        }
        
        List<DirectoryEntry> entries = new ArrayList<>();
        if (request.offset() == 0) {
            entries.add(new DirectoryEntry (".", Long.MAX_VALUE, Attributes.NULL));
            entries.add(new DirectoryEntry ("..", Long.MAX_VALUE, Attributes.NULL));
        }
        entries.addAll (readdir(handle, request.offset(), includeAttr));
        
        var remainder = readdirFill(out, entries, nodeid, includeAttr);
        if (remainder != null)
            readdirRemainders.put(fh, remainder);
        
//        throw new NotImplementedException("Should we adopt libfuse convention of offset=0 signaling complete listing?");
    }
    
      private List<DirectoryEntry>
    readdirFill(ByteBuffer buf, List<DirectoryEntry> listing, long parentNodeid, boolean includeAttr) {
        if (listing.isEmpty())
            return null;
        
        var written = 0;
        for (var entry : listing) {
            var dirent = toDirent(entry, parentNodeid, includeAttr);
            if (dirent.responseSize() <= buf.remaining()) {
                dirent.write(buf);
                written++;
            }
            else
                break;
        }

        if (written == listing.size())
            return null;

        return listing.subList(written, listing.size());
    }
    
      private GenericDirent
    toDirent(DirectoryEntry e, long parentNodeid, boolean includeAttr) {
        var childPath = getPath(parentNodeid, e.name());
        var childNodeid = lookupNodeId(childPath);
        return includeAttr
            ? new DirentPlus
                (toEntryOut(childNodeid, e.attr())
                , new Dirent
                    ((childNodeid != FuseProtocol.UNKNOWN_NODEID ? childNodeid : -1)
                    , e.next_off()
                    , (e.attr().mode() & FileStat.S_IFMT) >> 12
                    , e.name()))
            : new Dirent
                ((childNodeid != FuseProtocol.UNKNOWN_NODEID ? childNodeid : -1)
                , e.next_off()
                , (e.attr().mode() & FileStat.S_IFMT) >> 12
                , e.name());
    }

      public final @Override CreateOut 
    create(InHeader requestHeader, CreateIn request) throws FuseErrorResponse {
        String path = getPath(requestHeader.nodeid(), request.filename());
        
        CreateResponse<TFileHandle> r = create(path, request.flags(), request.mode());
        long nodeid = lookupNodeId(path);
        long fh = createFileHandleId(r.fileHandle());
        
        return new CreateOut
            (toEntryOut(nodeid, r.attr())
            , new OpenOut
                (fh
                , r.fileHandleFlags()
                , 0));
    }

      public @Override OpenOut 
    open(InHeader requestHeader, OpenIn request) throws FuseErrorResponse {
        String path = getPath(requestHeader.nodeid());
        
        var r = open(path, request.flags());
        long fh = createFileHandleId(r.fileHandle());
        
        return new OpenOut
                (fh
                , r.flags()
                , 0);
    }
    
      public final @Override void 
    read(InHeader requestHeader, ReadIn request, ByteBuffer buffer) throws FuseErrorResponse {
        var handle = (TFileHandle) getFileHandle(request.fh());

        read(handle, request.offset(), request.size(), buffer); 
    }
    
      public final @Override WriteOut
    write(InHeader requestHeader, WriteIn request, ByteBuffer buf) throws FuseErrorResponse {
        var handle = (TFileHandle) getFileHandle(request.fh());
        
        var pos = buf.position();
        write (handle, request.offset(), request.size(), buf);
        var written = buf.position() - pos;
        
        return new WriteOut
            (written
            , 0);
    }
    
      private EntryOut 
    toEntryOut(long nodeid, Attributes attr) {
        return new EntryOut
            (nodeid
            , 0
            , ENTRY_TIMEOUT.toNanos() / 1_000_000_000
            , ATTR_TIMEOUT.toNanos() / 1_000_000_000
            , (int)(ENTRY_TIMEOUT.toNanos() % 1_000_000_000)
            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
            , attr.toAttr(nodeid));
    }
    
      private AttrOut
    toAttrOut(long nodeid, Attributes attr) {
        return new AttrOut
            (ATTR_TIMEOUT.toNanos() / 1_000_000_000
            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
            , 0
            , attr.toAttr(nodeid));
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
    lookupNodeId(String path) {
        var nodeid = pathToNodeId.get(path);
        if (nodeid == null) {
            nodeid = nodeIdGenerator.incrementAndGet();
            var existing = pathToNodeId.put(path, nodeid);
            if (existing == null)
                nodeIdToPath.put(nodeid, path);
            else
                // concurrent conflict
                nodeid = existing;
        }
        return nodeid;
    }
    
      private long
    createFileHandleId(Object fileHandle) {
        var id = fileHandleIdGenerator.incrementAndGet();
        if (fileHandle != null) {
            var oldFh = idToFileHandle.put(id, fileHandle);
            assert oldFh == null;
        }
        return id;
    }
    
      private Object
    getFileHandle(long id) {
        return idToFileHandle.get(id);
    }
    
      private void
    releaseFileHandle(long id) {
        idToFileHandle.remove(id);
    }
}
