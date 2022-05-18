package net.almson.fuse.highlevel;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseFS;
import net.almson.fuse.FuseFSDoesntExistError;
import net.almson.fuse.FuseFSError;
import net.almson.fuse.FuseProtocol;
import net.almson.fuse.FuseProtocol.*;
import static net.almson.util.MathUtils.divideRoundingUp;
import ru.serce.jnrfuse.struct.FileStat;

/**
 *
 * @author alex
 */
public abstract class HighLevelFuseFS extends FuseFS {
    
    protected abstract Attributes getattr(String path) throws FuseFSError;
    protected abstract CreateResponse create(String path) throws FuseFSError;
    protected abstract void write(String path, long fileHandle, ByteBuffer buf) throws FuseFSError;
    
    
    protected HighLevelFuseFS (String fsName, String fsSubtype) {
        super(fsName, fsSubtype);
    }
    
    private static final int BLOCK_SIZE = 512;
    private record Dentry(String path, long nodeid) {}
    
    private final Map<String, Long> pathToNodeId = new ConcurrentHashMap<>();
    private final Map<Long, String> nodeIdToPath = new ConcurrentHashMap<>();
    private final AtomicLong nodeIdGenerator = new AtomicLong(1);
    {
        pathToNodeId.put("", FuseProtocol.ROOT_ID);
        nodeIdToPath.put(FuseProtocol.ROOT_ID, "");
    }
    
    
    
      protected @Override InitOut
    init(InHeader requestHeader, InitIn request) {
        return new InitOut
            (FuseProtocol.VERSION, FuseProtocol.MINOR_VERSION
            , MAX_PAGES*PAGE_SIZE
            , FlagSet.of(InitFlag.BIG_WRITES)
            , (short)0
            , (short)0
            , 0
            , 0
            , (short)0
            , (short)0);
    }
    
      protected final @Override EntryOut
    lookup(InHeader requestHeader, LookupIn request) throws FuseFSError {
        Dentry dentry = computePath(requestHeader.nodeid(), request.path());
        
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

      protected final @Override CreateOut 
    create(InHeader requestHeader, CreateIn request) throws FuseFSError {
        Dentry dentry = computePath(requestHeader.nodeid(), request.path());
        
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
                , r.open_flags()
                , 0));
    }
    
      protected final @Override WriteOut
    write(InHeader requestHeader, WriteIn request, ByteBuffer buf) throws FuseFSError {
        Dentry dentry = getPath(requestHeader.nodeid());
        
        write (dentry.path, request.fh(), buf);
        
        return new WriteOut
            (request.size()
            , 0);
    }
    
      private Dentry
    getPath(long nodeId) throws FuseFSDoesntExistError {
        var path = nodeIdToPath.get(nodeId);
        if (path == null)
            throw new FuseFSDoesntExistError();
        
        return new Dentry(path, nodeId);
    }
    
      private Dentry
    computePath(long parentNodeId, String childPath) {
        var parentPath = nodeIdToPath.get(parentNodeId);
        if (parentPath == null)
            throw new AssertionError("Parent inode " + parentNodeId + " not in cache.");
        
        var path = parentPath + "/" + childPath;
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
}
