package net.almson.s3;

import com.sun.nio.file.ExtendedOpenOption;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import jnr.posix.FileStat;
import lombok.AllArgsConstructor;
import lombok.Cleanup;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseErrorResponse;
import net.almson.fuse.FuseProtocol;
import net.almson.fuse.FuseProtocol.*;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.RawFileSystem;
import net.almson.fuse.fs.DirectoryEntry;
import static net.almson.util.LoopUtils.range;
import net.almson.util.Time;
import org.checkerframework.checker.nullness.qual.Nullable;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * A simple yet highly awesome S3 filesystem.
 * 
 * @author alex
 */
@lombok.extern.slf4j.Slf4j
public class S3FileSystem implements RawFileSystem {
    
    public S3FileSystem(String bucket, Path cache) {
        this(bucket, cache
            , S3Client.builder()
                .httpClientBuilder(ApacheHttpClient.builder())
//                .serviceConfiguration(S3Configuration.builder().)
                .build());
    }
    
    public S3FileSystem(String bucket, Path cache, S3Client client) {
        this.bucket = bucket;
        if (cache != null)
            this.cache = cache;
        else
//            this.cache = mountTmpFs();
            throw new NullPointerException("cache");
        this.client = client;
    }
    
    
    final String bucket;
    final Path cache;
    final S3Client client;
    
//    final Time ENTRY_TIMEOUT = Time.ZERO;
    final Time ENTRY_TIMEOUT = Time.ofMillis(10);
    final Time ATTR_TIMEOUT = Time.MAX;
    final Time NOTFOUND_TIMEOUT = Time.ofSeconds(1);
//    final boolean useCacheControl
    final EntryOut ENTRY_NOT_FOUND
        = new EntryOut
            (FuseProtocol.UNKNOWN_NODEID
            , 0
            , NOTFOUND_TIMEOUT.toSecondsInt()
            , NOTFOUND_TIMEOUT.toSecondsInt()
            , (int)(NOTFOUND_TIMEOUT.toNanos() % 1_000_000_000)
            , (int)(NOTFOUND_TIMEOUT.toNanos() % 1_000_000_000)
            , Attributes.NULL.toAttr(0));
    
    static final int BLOCK_SIZE = 4096;
    static final FlagSet<InitFlag> SUPPORTED_FLAGS
        = FlagSet.of
            (InitFlag.BIG_WRITES
            , InitFlag.MAX_PAGES
            , InitFlag.DO_READDIRPLUS);  // no InitFlag.READDIRPLUS_AUTO
    
    @AllArgsConstructor
    static class Inode {
        /** Declared for use with lombok.Cleanup. */
        void close() {
            lock.unlock();
        }
        
        final long id;
        final String path;
        final boolean isDirectory;
        final Path cachePath;
        String etag;
        String version;
        Attributes attr;
        final ReentrantLock lock;
        final AtomicLong nlookup;
    }
    
    final AtomicLong nodeIdGenerator = new AtomicLong(1);
    final Map<String, Inode> pathToNode = new ConcurrentHashMap<>();
    final Map<Long, Inode> nodeIdToNode = new ConcurrentHashMap<>();
    static final String ROOT_PATH = "";
    static final Inode ROOT_NODE = newDirectoryNode(FuseProtocol.ROOT_NODEID, ROOT_PATH);
    static final Inode UNKNOWN_NODE = newDirectoryNode(FuseProtocol.ROOT_NODEID, null);
    {
        pathToNode.put(ROOT_PATH, ROOT_NODE);
        nodeIdToNode.put(FuseProtocol.ROOT_NODEID, ROOT_NODE);
        pathToNode.put(".", UNKNOWN_NODE);
        pathToNode.put("..", UNKNOWN_NODE);
    }
    final Set<Long> inactiveNodeids = ConcurrentHashMap.newKeySet();
    final Set<Long> deletedNodeids = ConcurrentHashMap.newKeySet();
    
    final AtomicLong fileHandleIdGenerator = new AtomicLong();
    final Map<Long, FileChannel> idToFileChannel = new ConcurrentHashMap<>();
    
    final Map<Long, List<DirectoryEntry>> readdirRemainders = new ConcurrentHashMap<>();
    

      public @Override String 
    name() {
        return bucket;
    }

      public @Override String
    subtype() {
        return "almson-s3";
    }
    
      public @Override InitOut
    init(InHeader requestHeader, InitIn request, int pageSize, short maxPages) {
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
        String path = getPath(requestHeader.nodeid(), request.filename());
        @Cleanup var node = lookupAndLockNode(path);
        
        var r = headObject(path, node != null ? node.etag : null);
        
        if (r.obj != null) {
            // object is new or has changed (new etag)
            if (node != null) {
                if (node.isDirectory)
                    // node changed from directory to file.
                    // we'll just do nothing with the old node and create a new one.
                    ;
                else
                    // file contents has changed. 
                    // old nodeid is still valid for reads/writes until it's forgotten.
                    // we'll add it to stale list so the node will be deleted from the cache.
                    deletedNodeids.add(node.id);
            }
            var newNode = createFileInode(path, r.obj);
            return toEntryOut(newNode);
        }
        else if (r.error == null)
            throw new AssertionError("Both result and error are null");
        else if (r.error.statusCode() == 304) {
            // not changed
            assert node != null;
            node.nlookup.incrementAndGet();
            return toEntryOut(node);
        }
        else if (r.error.statusCode() == 404)
            ; // not a file but might be a directory, continue
        else {
            log.error("S3 Error", r.error);
            throw new FuseErrorResponse.IO();
        }
        
        // try querying for a directory
        var dr = headDirectory(path);
        
        if (dr.found) {
            if (node != null) {
                node.nlookup.incrementAndGet();
                return toEntryOut(node);
            }
            else {
                // directory is new
                Inode newNode = createDirectoryInode(path);
                return toEntryOut(newNode);
            }
        }
        else if (dr.error == null) {
            // node doesn't exist
            if (node != null)
                // node will be deleted when it's forgotten
                deletedNodeids.add(node.id);
            throw new FuseErrorResponse.DoesntExist();
        }
        else {
            log.error("S3 Error", r.error);
            throw new FuseErrorResponse.IO();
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
        if (nlookupRemaining == 0) {
            log.debug("Deleting nodeid {}", nodeid);
            try {
                if (deletedNodeids.contains(node.id)) {
                    deletedNodeids.remove(node.id);
                    if (Files.exists(node.cachePath))
                        Files.delete(node.cachePath);
                }
                else {
                    // we'll implement a cache, but for now just delete
                    if (Files.exists(node.cachePath))
                        Files.delete(node.cachePath);
                }
            }
            catch (IOException e) {
                log.error("Error deleting " + node.cachePath, e);
                throw new FuseErrorResponse.IO();
            }
            finally {
                pathToNode.remove(node.path);
                nodeIdToNode.remove(node.id);
            }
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
                    if (oldSize > request.size())
                        // Apparently FUSE (or cat?) uses this to truncate
                        // We can't just ignore this, right? Or do we wait for flush?
                        // Doesn't need to be atomic (it's a race anyway)
                        wrapIOE("truncating " + node.cachePath, () -> {
                            try (var fc = FileChannel.open(node.cachePath, StandardOpenOption.WRITE)) {
                                fc.truncate(request.size());
                            }
                        });
                }
                case LOCKOWNER -> { }  // do nothing
                default -> log.warn("Unsupported set attribute " + field);
            }
        
        return toAttrOut(node);
    }

      public @Override OpenOut 
    open(InHeader requestHeader, OpenIn request) {
        @Cleanup final var node = getAndLockNode(requestHeader.nodeid());
        
        if (!Files.exists(node.cachePath)) {
            if (request.flags().contains(LinuxOpenFlags.O_WRONLY))
                wrapIOE("creating " + node.cachePath, () 
                    -> Files.createFile(node.cachePath));
            else {
                var e = download(node);
                if (e != null) {
                    if (e.statusCode() == 304)
                        throw new FuseErrorResponse.DoesntExist();
                    else {
                        log.error("S3 error when downloading " + node.path + " to " + node.cachePath, e);
                        throw new FuseErrorResponse.IO();
                    }
                }
            }
        }
        
        var openOptions = new HashSet<OpenOption>();
        for (var openFlag : request.flags())
            switch (openFlag) {
                case O_WRONLY -> openOptions.add(StandardOpenOption.WRITE);
                case O_RDWR -> { 
                    openOptions.add(StandardOpenOption.READ);
                    openOptions.add(StandardOpenOption.WRITE);
                }
                case O_CREAT -> openOptions.add(StandardOpenOption.CREATE);
                case O_TRUNC -> openOptions.add(StandardOpenOption.TRUNCATE_EXISTING);
                case O_APPEND -> openOptions.add(StandardOpenOption.APPEND);
                case O_DSYNC -> openOptions.add(StandardOpenOption.DSYNC);
                case O_DIRECT -> openOptions.add(ExtendedOpenOption.DIRECT);
                case O_SYNC -> openOptions.add(StandardOpenOption.SYNC);
                case O_LARGEFILE -> { } // doesn't do anything. shouldn't even be set on 64bit OS
//                case O_EXCL, O_NOCTTY, O_NONBLOCK, FASYNC, O_LARGEFILE, O_DIRECTORY, 
//                     O_NOFOLLOW, O_NOATIME, O_CLOEXEC, O_PATH, O_TMPFILE, default -> 
                default ->
                    log.warn("Unsupported open option " + openFlag);
            }
                
        FileChannel fc = wrapIOE("opening " + node.cachePath, () 
            -> FileChannel.open(node.cachePath, openOptions));
        
        long fh = createFileChannelId(fc);
        
        var handleFlags = FlagSet.of(FileHandleFlag.KEEP_CACHE); // objects cannot be remotely modified (only swapped)
        if (request.flags().contains(LinuxOpenFlags.O_DIRECT))
            handleFlags.add(FileHandleFlag.DIRECT_IO);
//        handleFlags.add(FileHandleFlag.NOFLUSH); // Do I need this?
        
        return new OpenOut (fh, handleFlags, 0);
    }
    
      public final @Override void 
    read(InHeader requestHeader, ReadIn request, ByteBuffer buffer) {
        var node = getNode(requestHeader.nodeid());
        var fc = getFileChannel(request.fh());

        assert request.size() == buffer.remaining();
        wrapIOE("writing " + node.cachePath, () 
            -> fc.read(buffer, request.offset()));
    }
    
      public final @Override void
    write(InHeader requestHeader, WriteIn request, ByteBuffer buffer) {
        var node = getNode(requestHeader.nodeid());
        var fc = getFileChannel(request.fh());
        
        assert request.size() == buffer.remaining();
        wrapIOE("writing " + node.cachePath, () 
            -> fc.write(buffer, request.offset()));
        
        // Update attr.size
        // If there are concurrent writes, we want to take the max.
        // If there are concurrent truncates, it's a race anyway
        var writeEnd = request.offset() + request.size();
        node.attr.size.updateAndGet(v -> Math.max (v, writeEnd));
    }
    
      public final @Override void
    flush(InHeader requestHeader, FlushIn request) {
        ;  // Pretend to flush?
    }
    
      public final @Override void
    release(InHeader requestHeader, ReleaseIn request) {
        // Lock the node to prevent inconsistent lookups
        @Cleanup final var node = getAndLockNode(requestHeader.nodeid());
        var fc = releaseFileChannel(request.fh());
        
        if (request.flags().contains(LinuxOpenFlags.O_WRONLY)
                || request.flags().contains(LinuxOpenFlags.O_RDWR)) {
            // assume dirty
            var error = upload(node);
            if (error != null) {
                log.error("Error uploading " + node.path, error);
                throw new FuseErrorResponse.IO();
            }
        }
        
        wrapIOE("closing " + node.cachePath, () 
            -> fc.close());
    }
    
//      public final @Override EntryOut
//    mkdir(InHeader requestHeader, MkdirIn request) {
//        String path = getPath(requestHeader.nodeid(), request.dirname());
//        
//        Attributes attr = mkdir(path, FlagSet.of(request.mode(), PosixModeBits.class));
//        long nodeid = lookupNodeId(path);
//        
//        return toEntryOut(nodeid, attr);
//    }
//    
//      public final @Override OpenOut
//    opendir(InHeader requestHeader, OpenIn request) {
//        String path = getPath(requestHeader.nodeid());
//        
//        OpenResponse<TDirHandle> r = opendir(path, request.flags());
//        long fh = createFileHandleId(r.fileHandle());
//        
//        return new OpenOut(fh, r.flags(), 0);
//    }
//    
//      public final @Override void 
//    releasedir(InHeader requestHeader, ReleaseIn request) {
//        long fh = request.fh();
//        var handle = (TDirHandle) getFileHandle(fh);
//        
//        try {
//            releasedir(handle);
//        }
//        finally {
//            releaseFileHandle(fh);
//
//            if (readdirRemainders.containsKey(fh))
//                readdirRemainders.remove(fh);
//        }
//    }
//    
//      public final @Override void
//    readdir(InHeader requestHeader, ReadIn request, ByteBuffer out) {
//        readdirImpl(requestHeader, request, out, false);
//    }
//    
//      public final @Override void
//    readdirplus(InHeader requestHeader, ReadIn request, ByteBuffer out) {
//        readdirImpl(requestHeader, request, out, true);
//    }
//    
//      void
//    readdirImpl(InHeader requestHeader, ReadIn request, ByteBuffer out, boolean includeAttr) {
//        long nodeid = requestHeader.nodeid();
//        long fh = request.fh();
//        var handle = (TDirHandle) getFileHandle(fh);
//        
//        if (readdirRemainders.containsKey(fh)) {
//            var remainder = readdirFill(out, readdirRemainders.get(fh), nodeid, includeAttr);
//            if (remainder != null)
//                readdirRemainders.put(fh, remainder);
//            else
//                readdirRemainders.remove(fh);
//        }
//        
//        List<DirectoryEntry> entries = new ArrayList<>();
//        if (request.offset() == 0) {
//            entries.add(new DirectoryEntry (".", Long.MAX_VALUE, Attributes.NULL));
//            entries.add(new DirectoryEntry ("..", Long.MAX_VALUE, Attributes.NULL));
//        }
//        entries.addAll (readdir(handle, request.offset(), includeAttr));
//        
//        var remainder = readdirFill(out, entries, nodeid, includeAttr);
//        if (remainder != null)
//            readdirRemainders.put(fh, remainder);
//        
////        throw new NotImplementedException("Should we adopt libfuse convention of offset=0 signaling complete listing?");
//    }
//    
//      List<DirectoryEntry>
//    readdirFill(ByteBuffer buf, List<DirectoryEntry> listing, long parentNodeid, boolean includeAttr) {
//        if (listing.isEmpty())
//            return null;
//        
//        var written = 0;
//        for (var entry : listing) {
//            var dirent = toDirent(entry, parentNodeid, includeAttr);
//            if (dirent.responseSize() <= buf.remaining()) {
//                dirent.write(buf);
//                written++;
//            }
//            else
//                break;
//        }
//
//        if (written == listing.size())
//            return null;
//
//        return listing.subList(written, listing.size());
//    }
//    
//      GenericDirent
//    toDirent(DirectoryEntry e, long parentNodeid, boolean includeAttr) {
//        var childPath = getPath(parentNodeid, e.name());
//        var childNodeid = lookupNodeId(childPath);
//        return includeAttr
//            ? new DirentPlus
//                (toEntryOut(childNodeid, e.attr())
//                , new Dirent
//                    ((childNodeid != FuseProtocol.UNKNOWN_NODEID ? childNodeid : -1)
//                    , e.next_off()
//                    , (e.attr().mode() & FileStat.S_IFMT) >> 12
//                    , e.name()))
//            : new Dirent
//                ((childNodeid != FuseProtocol.UNKNOWN_NODEID ? childNodeid : -1)
//                , e.next_off()
//                , (e.attr().mode() & FileStat.S_IFMT) >> 12
//                , e.name());
//    }
//
//      public final @Override CreateOut 
//    create(InHeader requestHeader, CreateIn request) {
//        String path = getPath(requestHeader.nodeid(), request.filename());
//        
//        CreateResponse<TFileHandle> r = create(path, request.flags(), request.mode());
//        long nodeid = lookupNodeId(path);
//        long fh = createFileHandleId(r.fileHandle());
//        
//        return new CreateOut
//            (toEntryOut(nodeid, r.attr())
//            , new OpenOut
//                (fh
//                , r.fileHandleFlags()
//                , 0));
//    }
    
      EntryOut 
    toEntryOut(Inode node) {
        return new EntryOut
            (node.id
            , 0
            , ENTRY_TIMEOUT.toNanos() / 1_000_000_000
            , ATTR_TIMEOUT.toNanos() / 1_000_000_000
            , (int)(ENTRY_TIMEOUT.toNanos() % 1_000_000_000)
            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
            , node.attr.toAttr(node.id));
    }
    
      AttrOut
    toAttrOut(Inode node) {
        return new AttrOut
            (ATTR_TIMEOUT.toNanos() / 1_000_000_000
            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
            , 0
            , node.attr.toAttr(node.id));
    }
    
      String
    getPath(long parentNodeId, String filename) {
        var parentNode = nodeIdToNode.get(parentNodeId);
        if (parentNode == null)
            throw new AssertionError("Parent inode " + parentNodeId + " not in cache.");
        
        return parentNode.path + (parentNodeId != FuseProtocol.ROOT_NODEID ? "/" : "") + filename;
    }
    
//      Inode
//    lookupNode(String path) {
//        var node = pathToInode.get(path);
//        if (node == null)
//            return null;
//        node.nlookup.incrementAndGet();
//        return node;
//    }
    
      @Nullable Inode
    lookupNode(String path) {
        var node = pathToNode.get(path);
        if (node == null)
            return null;
        return node;
    }
    
      Inode
    getNode(long nodeId) {
        var node = nodeIdToNode.get(nodeId);
        if (node == null)
            throw new FuseErrorResponse.DoesntExist();
        return node;
    }
    
      @Nullable Inode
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
    
      Inode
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
    
      Inode
    createFileInode(String path, HeadObjectResponse obj) {
        var node = pathToNode.get(path);
        if (node == null) {
            var nodeid = nodeIdGenerator.incrementAndGet();
            node = newFileNode
                (nodeid, path
                , obj.eTag(), obj.versionId()
                , new Attributes
                    (new AtomicLong(obj.contentLength())
                    , obj.lastModified()
                    , obj.lastModified()
                    , obj.lastModified()
                    , 0644 | FileStat.S_IFREG
                    , 0
                    , 0
                    , 0));
            var existing = pathToNode.put(path, node);
            if (existing == null)
                nodeIdToNode.put(nodeid, node);
            else
                // concurrent conflict
                node = existing;
        }
        return node;
    }
    
      Inode
    createDirectoryInode(String path) {
        var node = pathToNode.get(path);
        if (node == null) {
            var nodeid = nodeIdGenerator.incrementAndGet();
            node = newDirectoryNode(nodeid, path);
            var existing = pathToNode.put(path, node);
            if (existing == null)
                nodeIdToNode.put(nodeid, node);
            else
                // concurrent conflict
                node = existing;
        }
        return node;
    }
    
      Inode 
    newFileNode (long id, String path, String etag, String version, Attributes attr) {
        return new Inode 
            (id, path, false
            , cache.resolve(Long.toString(id))
            , etag, version
            , attr
            , new ReentrantLock(), new AtomicLong(1));
    }
    
      static Inode
    newDirectoryNode (long id, String path) {
        return new Inode 
            (id, path, true
            , null
            , null, null
            , new Attributes
                (new AtomicLong()
                , Instant.EPOCH, Instant.EPOCH, Instant.EPOCH
                , 0755 | FileStat.S_IFDIR
                , 0, 0
                , 0)
            , null, new AtomicLong(1));
    }
    
      long
    createFileChannelId(FileChannel fileHandle) {
        var id = fileHandleIdGenerator.incrementAndGet();
        if (fileHandle != null) {
            var oldFh = idToFileChannel.put(id, fileHandle);
            assert oldFh == null;
        }
        return id;
    }
    
      FileChannel
    getFileChannel(long id) {
        return idToFileChannel.get(id);
    }
    
      FileChannel
    releaseFileChannel(long id) {
        return idToFileChannel.remove(id);
    }
    
    
    interface IORunnable { void run() throws IOException; }
    interface IOSupplier<T> { T get() throws IOException; }
    
      void
    wrapIOE (String message, IORunnable runnable) {
        try {
            runnable.run();
        }
        catch (IOException e) {
            log.error("Error when " + message, e);
            throw new FuseErrorResponse.IO();
        }
    }
    
      <T> T
    wrapIOE (String message, IOSupplier<T> runnable) {
        try {
            return runnable.get();
        }
        catch (IOException e) {
            log.error("Error when " + message, e);
            throw new FuseErrorResponse.IO();
        }
    }
    
    
    record HeadObjectResult(HeadObjectResponse obj, S3Exception error) {}
    record HeadDirectoryResult(boolean found, S3Exception error) {}
    
      HeadObjectResult
    headObject(String path, String etag) {
        try {
            var req = HeadObjectRequest.builder()
                .bucket(bucket)
                .key(path)
                .ifNoneMatch(etag);
            var obj = client.headObject(req.build());
            return new HeadObjectResult(obj, null);
        }
        catch (S3Exception e) {
            return new HeadObjectResult(null, e);
        }
    }
    
      HeadDirectoryResult
    headDirectory(String path) {
        try {
            var req = ListObjectsV2Request.builder()
                .bucket(bucket)
                .prefix(path)
                .maxKeys(1);
            var obj = client.listObjectsV2(req.build());
            if (obj.contents().isEmpty())
                return new HeadDirectoryResult(false, null);
            return new HeadDirectoryResult(true, null);
        }
        catch (S3Exception e) {
            return new HeadDirectoryResult(false, e);
        }
    }
    
      S3Exception
    download(Inode node) {
        try {
            var req = GetObjectRequest.builder()
                .bucket(bucket)
                .key(node.path);
            
            if (node.version != null)
                req.versionId(node.version);
            else
                req.ifMatch(node.etag);
            
            var obj = client.getObject(req.build(), node.cachePath);
            
            return null;
        }
        catch (S3Exception e) {
            return e;
        }
    }
    
      S3Exception
    upload(Inode node) {
        try {
            var req = PutObjectRequest.builder()
                .bucket(bucket)
                .key(node.path);
            
            var obj = client.putObject(req.build(), node.cachePath);
            node.etag = obj.eTag();
            node.version = obj.versionId();
            
            return null;
        }
        catch (S3Exception e) {
            return e;
        }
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