package net.almson.fuse.fs;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongFunction;
import jnr.posix.FileStat;
import lombok.AccessLevel;
import lombok.Cleanup;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseErrorResponse;
import net.almson.fuse.FuseErrorResponse.NotImplemented;
import net.almson.fuse.FuseProtocol;
import net.almson.fuse.FuseProtocol.*;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.PosixModeBits;
import net.almson.fuse.RawFileSystem;
import net.almson.fuse.fs.NodeFileSystem.Node;
import static net.almson.util.LoopUtils.range;
import net.almson.util.Time;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * A simple yet highly awesome S3 filesystem.
 * 
 * @author alex
 */
@Slf4j @FieldDefaults(level = AccessLevel.PROTECTED) @RequiredArgsConstructor
public abstract class NodeFileSystem<TFileNode extends Node, TDirectoryNode extends Node, TFileHandle, TDirHandle> implements RawFileSystem {
    
    protected abstract Node lookup(String path, Node existingNode);
    protected void forget(Node node) { throw new NotImplemented(); }
    
    protected abstract NodeCreateResponse<TFileNode, TFileHandle> create(TDirectoryNode parentNode, String name, FlagSet<PosixModeBits> mode);
    protected abstract OpenResponse<TFileHandle> open(TFileNode node, FlagSet<LinuxOpenFlags> flags);
    protected void release(TFileNode node, TFileHandle handle, FlagSet<LinuxOpenFlags> flags) { }
    protected void read(TFileNode node, TFileHandle handle, long offset, ByteBuffer buf) { throw new NotImplemented(); }
    protected void write(TFileNode node, TFileHandle handle, long offset, ByteBuffer buf) { throw new NotImplemented(); }
    protected void truncate(TFileNode node, long size) { throw new NotImplemented(); }
    protected void flush(TFileNode node, TFileHandle handle) { throw new NotImplemented(); }
    protected void unlink(TFileNode node) { throw new NotImplemented(); }
    
    protected abstract DirectoryNode rootNode();
    protected TDirectoryNode mkdir(TDirectoryNode parentNode, String name, int mode) { throw new NotImplemented(); }
    protected OpenResponse<TDirHandle> opendir(TDirectoryNode node, FlagSet<LinuxOpenFlags> flags) { throw new NotImplemented(); }
    protected void releasedir(TDirectoryNode node, TDirHandle handle) { }
    protected void rmdir(TDirectoryNode node) { throw new NotImplemented(); }
    
    /**
     * Begins or continues listing a directory.
     * This method is called one or more times with a handle returned by {@link #opendir}.
     * To signal that the read has finished, return an empty list.
     * 
     * @param node directory node object
     * @param handle handle returned by {@link #opendir}
     * @param offset value of {@link NodeDirectoryEntry#next_off} of the last entry
     *               returned in the previous call or 0 if this is the first call with the given handle.
     * @param includeAttr hint whether it is required to set attributes in the returned node.
     *               If false, attributes may nevertheless be set. If true, they must be set.
     *               If attributes are not set, ensure that the subsequent {@link #lookup(String, Node) } will set them.
     * @return 
     */
    protected List<NodeDirectoryEntry> readdir(TDirectoryNode node, TDirHandle handle, long offset, boolean includeAttr) { throw new NotImplemented(); }
    
    
      protected
    NodeFileSystem(Time readAfterWriteDelay, Time readAfterCreateDelay, Time listingDelay) {
        if (readAfterWriteDelay.lessThan(Time.ZERO)
                || readAfterCreateDelay.lessThan(Time.ZERO)
                || listingDelay.lessThan(Time.ZERO))
            throw new IllegalArgumentException("Delay must be positive, 0, or 'max'");
        
        if (listingDelay.greaterThan(Time.ZERO) && listingDelay.lessThan(Time.MAX))
            log.info("Time-based listing caching is not yet implemented. "
                    + "Directory listings will not be cached unless listing delay is 'max'.");
        
        ENTRY_TIMEOUT = readAfterWriteDelay;
        ATTR_TIMEOUT = Time.MAX;
        LISTING_TIMEOUT = listingDelay;
        NONEXISTANT_ENTRY
            = new EntryOut
                (FuseProtocol.UNKNOWN_NODEID
                , 0
                , readAfterCreateDelay.toSecondsLong()
                , ATTR_TIMEOUT.toSecondsLong()
                , (int)(readAfterCreateDelay.toNanos() % 1_000_000_000)
                , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
                , Attributes.NULL.toAttr(0));
        
        log.info("readafterwrite_delay={}", readAfterWriteDelay);
        log.info("readaftercreate_delay={}", readAfterCreateDelay);
        log.info("listing_delay={}", LISTING_TIMEOUT);
    }
    
    final Time ENTRY_TIMEOUT;
    final Time ATTR_TIMEOUT;
    final Time LISTING_TIMEOUT;
    final EntryOut NONEXISTANT_ENTRY;
    
    static final int BLOCK_SIZE = 4096;
    static final FlagSet<InitFlag> SUPPORTED_FLAGS
        = FlagSet.of
            (InitFlag.BIG_WRITES
            , InitFlag.MAX_PAGES
            , InitFlag.DO_READDIRPLUS);  // no InitFlag.READDIRPLUS_AUTO
    
    protected abstract static @NonFinal @Value class Node implements AutoCloseable {
          protected void
        incrementNLookup() {
            nlookup.incrementAndGet();
        }
        
          /** Declared for use with lombok.Cleanup. */
          public void 
        close() {
            lock.unlock();
        }
        
        public long id;
        public String name;
        public String fullPath;
        public Attributes attr;
        private ReentrantLock lock = new ReentrantLock();
        private AtomicLong nlookup = new AtomicLong(0);
    }
    
    protected static @NonFinal @Value class DirectoryNode extends Node {
        protected DirectoryNode(long id, String name, String fullPath, Attributes attr) {
            super(id, name, fullPath, attr);
        }
    }
    
    protected abstract static @NonFinal @Value class FileNode extends Node {
        protected FileNode(long id, String name, String fullPath, Attributes attr) {
            super(id, name, fullPath, attr);
        }
    }
    
    final AtomicLong nodeIdGenerator = new AtomicLong(1);
    final Map<String, Node> pathToNode = new ConcurrentHashMap<>();
    final Map<Long, Node> nodeIdToNode = new ConcurrentHashMap<>();
    protected static final String ROOT_PATH = "";
    static final DirectoryNode DOT_NODE = new DirectoryNode(FuseProtocol.UNKNOWN_NODEID, ".", null, Attributes.NULL);
    static final DirectoryNode DOUBLEDOT_NODE = new DirectoryNode(FuseProtocol.UNKNOWN_NODEID, "..", null, Attributes.NULL);
    
    final Set<Long> inactiveNodeids = ConcurrentHashMap.newKeySet();
    final Set<Long> deletedNodeids = ConcurrentHashMap.newKeySet();
    
    final AtomicLong openHandleIdGenerator = new AtomicLong();
    final Map<Long, Object> idToOpenHandle = new ConcurrentHashMap<>();
    
    final Map<Long, List<NodeDirectoryEntry>> readdirRemainders = new ConcurrentHashMap<>();
    
    
      public @Override InitOut
    init(InHeader requestHeader, InitIn request, int pageSize, short maxPages) {
        if (pathToNode.isEmpty()) {
            var rootNode = rootNode();
            pathToNode.put(ROOT_PATH, rootNode);
            nodeIdToNode.put(FuseProtocol.ROOT_NODEID, rootNode);
//            pathToNode.put(".", DOT_NODE);
//            pathToNode.put("..", DOUBLEDOT_NODE);
        }
        
        log.debug("FYI: libfuse default init flags: " + FlagSet.of(0x0040f039, FuseProtocol.InitFlag.class));
        var bufferSize = pageSize * maxPages;
        return new InitOut
            (FuseProtocol.VERSION, FuseProtocol.MINOR_VERSION
            , (1<<23)
            , SUPPORTED_FLAGS
            , (short)0
            , (short)0
            , bufferSize
            , 0
            , maxPages
            , (short)0);
    }
    
      public @Override EntryOut
    lookup(InHeader requestHeader, LookupIn request) {
        var parentNode = (TDirectoryNode) getNode(requestHeader.nodeid());
        String path = getPath(parentNode, request.filename());
        @Cleanup var existingNode = lookupAndLockNode(path);
        try {
            var node = lookup(path, existingNode);
            node.incrementNLookup();
            return toEntryOut(node);
        }
        catch (FuseErrorResponse.DoesntExist e) {
            return NONEXISTANT_ENTRY;  // Lets us specify entry_timeout
        }
    }
    
      public @Override void 
    forget(InHeader requestHeader, ForgetIn request) {
        var nodeid = requestHeader.nodeid();
        var nlookup = request.nlookup();
        forgetImpl(nodeid, nlookup);
    }
    
      public @Override void
    batchforget(InHeader requestHeader, BatchForgetIn request) {
        for (int i : range (request.count())) {
            var nodeid = request.data()[i*2 + 0];
            var nlookup = request.data()[i*2 + 1];
            forgetImpl(nodeid, nlookup);
        }
    }
    
      void
    forgetImpl(long nodeid, long nlookup) {
        @Cleanup final var node = getAndLockNode(nodeid);
        var nlookupRemaining = node.nlookup.addAndGet(-nlookup);
        if (nlookupRemaining <= 0)
            try {
                if (nlookupRemaining < 0)
                    log.warn("nlookup {} less than 0", node.nlookup.get());
                log.debug("Deleting nodeid {}", node.id);
                forget(node);
            }
            finally {
                removeNode(node);
            }
    }
    
      public final @Override AttrOut
    getattr(InHeader requestHeader, GetattrIn request) {
        long nodeid = requestHeader.nodeid();
        var node = getNode(nodeid);
        
        return toAttrOut(node);
    }
    
      public final @Override AttrOut
    setattr(InHeader requestHeader, SetattrIn request) {
        long nodeid = requestHeader.nodeid();
        var node = getNode(nodeid);
        
        for (var field : request.valid())
            switch (field) {
                case SIZE -> {
                    var oldSize = node.attr.size.getAndSet(request.size());
                    if (oldSize > request.size()) {
                        // Apparently FUSE (or cat?) uses this to truncate
                        // We can't just ignore this, right? Or do we wait for flush?
                        // Doesn't need to be atomic (it's a race anyway)
                        assert node instanceof FileNode;
                        truncate((TFileNode)node, request.size());
                    }
                }
                case LOCKOWNER -> { }  // do nothing
                default -> log.warn("Unsupported set attribute " + field);
            }
        
        return toAttrOut(node);
    }

      public final @Override CreateOut 
    create(InHeader requestHeader, CreateIn request) {
        var parentNode = (TDirectoryNode) getNode(requestHeader.nodeid());
        
        String path = getPath(parentNode, request.filename());
        if (lookupNode(path) != null)
            throw new FuseErrorResponse.Exists();
        
        var r = create(parentNode, request.filename(), request.mode());
        r.node().incrementNLookup();
        
        var flags = new FlagSet(request.flags());
        flags.add(LinuxOpenFlags.O_CREAT);
        
        return new CreateOut
            (toEntryOut(r.node())
            , openImpl(r.node(), flags));
    }

      public @Override OpenOut 
    open(InHeader requestHeader, OpenIn request) {
        @Cleanup final var node = (TFileNode) getAndLockNode(requestHeader.nodeid());
        return openImpl(node, request.flags());
    }

      OpenOut 
    openImpl(TFileNode node, FlagSet<LinuxOpenFlags> flags) {
        OpenResponse<TFileHandle> r = open(node, flags);
        
        long fh = createOpenHandleId(r.handle());
        
        return new OpenOut (fh, r.flags());
    }
    
      public final @Override void
    release(InHeader requestHeader, ReleaseIn request) {
        // Lock the node to prevent inconsistent lookups
        @Cleanup final var node = (TFileNode) getAndLockNode(requestHeader.nodeid());
        var handle = releaseFileHandle(request.fh());
        
        release(node, handle, request.flags());
    }
    
      public final @Override void 
    read(InHeader requestHeader, ReadIn request, ByteBuffer buffer) {
        var node = (TFileNode) getNode(requestHeader.nodeid());
        var handle = getFileHandle(request.fh());

        assert request.size() == buffer.remaining();
        read(node, handle, request.offset(), buffer);
    }
    
      public final @Override void
    write(InHeader requestHeader, WriteIn request, ByteBuffer buffer) {
        var node = (TFileNode) getNode(requestHeader.nodeid());
        var handle = getFileHandle(request.fh());
        
        assert request.size() == buffer.remaining();
        write(node, handle, request.offset(), buffer);
        
        // Update attr.size
        // If there are concurrent writes, we want to take the max.
        // If there are concurrent truncates, it's a race anyway
        var writeEnd = request.offset() + request.size();
        node.attr.size.updateAndGet(v -> Math.max (v, writeEnd));
    }
    
      public final @Override void
    flush(InHeader requestHeader, FlushIn request) {
        var node = (TFileNode) getNode(requestHeader.nodeid());
        var handle = getFileHandle(request.fh());
        flush(node, handle);
    }
    
      public final @Override void
    unlink(InHeader requestHeader, UnlinkIn request) {
        var parentNode = (TDirectoryNode) getNode(requestHeader.nodeid());
        String path = getPath(parentNode, request.filename());
        @Cleanup var node = (TFileNode) lookupAndLockNode(path);
        unlink(node);
        // after `unlink`, `forget` will be called and the node deleted
    }
    
      /**
       * Creates a virtual directory.
       * Because S3 doesn't support directories directly,
       * the directory won't actually be created unless files exist inside it.
       */
      public final @Override EntryOut
    mkdir(InHeader requestHeader, MkdirIn request) {
        var parent = (TDirectoryNode) getNode(requestHeader.nodeid());
        
        var node = mkdir(parent, request.dirname(), request.mode());
        node.incrementNLookup();
        
        return toEntryOut(node);
    }
    
      public final @Override OpenOut
    opendir(InHeader requestHeader, OpenIn request) {
        var node = (TDirectoryNode) getNode(requestHeader.nodeid());
        
        OpenResponse<TDirHandle> r = opendir(node, request.flags());
        long hid = createOpenHandleId(r.handle());
        
        var flags = new FlagSet<>(FileHandleFlag.class, r.flags());
        if (LISTING_TIMEOUT.equals(Time.MAX)) {
            flags.add(FuseProtocol.FileHandleFlag.KEEP_CACHE);
            flags.add(FuseProtocol.FileHandleFlag.CACHE_DIR);
        }
        
        return new OpenOut(hid, flags);
    }
    
      public final @Override void 
    releasedir(InHeader requestHeader, ReleaseIn request) {
        long hid = request.fh();
        
        releaseDirHandle(hid);
        if (readdirRemainders.containsKey(hid))
            readdirRemainders.remove(hid);
    }
    
      public final @Override void 
    rmdir(InHeader requestHeader, RmdirIn request) {
        var parentNode = (TDirectoryNode) getNode(requestHeader.nodeid());
        String path = getPath(parentNode, request.dirname());
        @Cleanup var node = (TDirectoryNode) lookupAndLockNode(path);
        rmdir(node);
    }
    
      public final @Override void
    readdir(InHeader requestHeader, ReadIn request, ByteBuffer out) {
        readdirImpl(requestHeader, request, out, false);
    }
    
      public final @Override void
    readdirplus(InHeader requestHeader, ReadIn request, ByteBuffer out) {
        readdirImpl(requestHeader, request, out, true);
    }
    
      void
    readdirImpl(InHeader requestHeader, ReadIn request, ByteBuffer out, boolean includeAttr) {
        long hid = request.fh();
        var node = (TDirectoryNode) getNode(requestHeader.nodeid());
        var handle = getDirHandle(hid);
        
        if (readdirRemainders.containsKey(hid)) {
            var remainder = writeDirents(out, readdirRemainders.get(hid), includeAttr);
            if (remainder != null) {
                readdirRemainders.put(hid, remainder);
                return;
            }
            else
                readdirRemainders.remove(hid);
        }
        
        List<NodeDirectoryEntry> entries = new ArrayList<>();
        if (request.offset() == 0) {
            entries.add(new NodeDirectoryEntry (DOT_NODE, Long.MAX_VALUE));
            entries.add(new NodeDirectoryEntry (DOUBLEDOT_NODE, Long.MAX_VALUE));
        }
        entries.addAll (readdir(node, handle, request.offset(), includeAttr));
        
        for (var entry : entries)
            entry.node().incrementNLookup();
        
        var remainder = writeDirents(out, entries, includeAttr);
        if (remainder != null)
            readdirRemainders.put(hid, remainder);
        
//        throw new NotImplementedException("Should we adopt libfuse convention of offset=0 signaling complete listing?");
    }
    
      List<NodeDirectoryEntry>
    writeDirents(ByteBuffer buf, List<NodeDirectoryEntry> listing, boolean includeAttr) {
        if (listing.isEmpty())
            return null;
        
        var written = 0;
        for (var entry : listing) {
            var dirent = toDirent(entry, includeAttr);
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
    
      GenericDirent
    toDirent(NodeDirectoryEntry e, boolean includeAttr) {
        var dirent = new Dirent
                ((e.node().id != FuseProtocol.UNKNOWN_NODEID ? e.node().id : -1)
                , e.next_off()
                , (e.node().attr.mode & FileStat.S_IFMT) >> 12
                , e.node().name);
        
        return !includeAttr
            ? dirent
            : new DirentPlus (toEntryOut(e.node()), dirent);
    }
    
      EntryOut 
    toEntryOut(Node node) {
        return new EntryOut
            (node.id
            , 0
            , ENTRY_TIMEOUT.toSecondsLong()
            , ATTR_TIMEOUT.toSecondsLong()
            , (int)(ENTRY_TIMEOUT.toNanos() % 1_000_000_000)
            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
            , node.attr.toAttr(node.id));
    }
    
      AttrOut
    toAttrOut(Node node) {
        return new AttrOut
            (ATTR_TIMEOUT.toSecondsLong()
            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
            , 0
            , node.attr.toAttr(node.id));
    }
    
      protected String
    getPath(TDirectoryNode parentNode, String filename) {
        return parentNode.fullPath + (parentNode != rootNode() ? "/" : "") + filename;
    }
    
      protected @Nullable Node
    lookupNode(String path) {
        return pathToNode.get(path);
    }
    
      Node
    getNode(long nodeId) {
        var node = nodeIdToNode.get(nodeId);
        if (node == null)
            throw new FuseErrorResponse.DoesntExist();
        return node;
    }
    
      @Nullable Node
    lookupAndLockNode(String path) {
        var node = pathToNode.compute(path
            , (k, n) -> {
                if (n == null) return n;
                n.lock.lock();
                return n;
            });
        if (node == null)
            return null;
        return node;
    }
    
      Node
    getAndLockNode(long nodeId) {
        var node = nodeIdToNode.compute(nodeId
            , (k, n) -> {
                if (n == null) return n;
                n.lock.lock();
                return n;
            });
        if (node == null)
            throw new FuseErrorResponse.DoesntExist();
        return node;
    }
    
      protected <TNode extends Node> TNode
    lookupOrCreateNode(String path, LongFunction<TNode> nodeGenerator) {
        var node = (TNode) pathToNode.get(path);
        if (node == null) {
            var nodeid = nodeIdGenerator.incrementAndGet();
            node = nodeGenerator.apply(nodeid);
            var existing = (TNode) pathToNode.put(path, node);
            if (existing == null)
                nodeIdToNode.put(nodeid, node);
            else
                // concurrent conflict
                node = existing;
        }
        return node;
    }
    
      protected <TNode extends Node> void
    removeNode(TNode node) {
        pathToNode.remove(node.fullPath);
        nodeIdToNode.remove(node.id);
    }
    
      long
    createOpenHandleId(Object fileHandle) {
        var id = openHandleIdGenerator.incrementAndGet();
        if (fileHandle != null) {
            var oldFh = idToOpenHandle.put(id, fileHandle);
            assert oldFh == null;
        }
        return id;
    }
    
      TFileHandle
    getFileHandle(long id) {
        return (TFileHandle) idToOpenHandle.get(id);
    }
    
      TDirHandle
    getDirHandle(long id) {
        return (TDirHandle) idToOpenHandle.get(id);
    }
    
      TFileHandle
    releaseFileHandle(long id) {
        return (TFileHandle) idToOpenHandle.remove(id);
    }
    
      void
    releaseDirHandle(long id) {
        idToOpenHandle.remove(id);
    }
}


    
//      Attr
//    toAttr(long nodeid, PosixFileAttributes attr) {
//        var atime = attr.lastAccessTime().toInstant();
//        var mtime = attr.lastModifiedTime().toInstant();
//        var ctime = attr.creationTime().toInstant();
//        return new Attr
//            (nodeid
//            , attr.size()
//            , divideRoundingUp(attr.size(), BLOCK_SIZE)
//            , atime.getEpochSecond()
//            , mtime.getEpochSecond()
//            , ctime.getEpochSecond()
//            , atime.getNano()
//            , mtime.getNano()
//            , ctime.getNano()
//            , toMode(attr)
//            , (attr.isDirectory() ? 2 : 1)
//            , Integer.valueOf(attr.owner().getName())
//            , 0
//            , 0
//            , BLOCK_SIZE
//            , 0);
//    }
    
//      int
//    toMode(PosixFileAttributes attr) {
////        assert ! attr.isOther();
////        return (attr.isRegularFile() ? 0100000 
////                : attr.isDirectory() ? 0040000 
////                : attr.isSymbolicLink() ? 0030000 
////                : 0xFFFFFFFF)
////            | attr.permissions().;
//        return PosixModeBits.of(attr).intValue();
//    }