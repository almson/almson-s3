package net.almson.s3;

import com.sun.nio.file.ExtendedOpenOption;
import java.io.IOException;
import static java.lang.Math.toIntExact;
import static java.lang.String.format;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.TRUNCATE_EXISTING;
import static java.nio.file.StandardOpenOption.WRITE;
import java.text.NumberFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import jnr.posix.FileStat;
import lombok.Cleanup;
import lombok.Value;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseErrorResponse;
import net.almson.fuse.FuseErrorResponse.DoesntExist;
import net.almson.fuse.FuseProtocol;
import net.almson.fuse.FuseServer;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.PosixModeBits;
import net.almson.fuse.fs.Attributes;
import net.almson.fuse.fs.NodeCreateResponse;
import net.almson.fuse.fs.NodeDirectoryEntry;
import net.almson.fuse.fs.NodeFileSystem;
import net.almson.fuse.fs.OpenResponse;
import net.almson.s3.S3FileSystem.S3DirectoryHandle;
import net.almson.s3.S3FileSystem.S3DirectoryNode;
import net.almson.s3.S3FileSystem.S3FileNode;
import net.almson.threadpool.ThreadPool;
import net.almson.util.LoopUtils;
import net.almson.util.MathUtils;
import static net.almson.util.MathUtils.divideRoundingUp;
import net.almson.util.Time;
import net.almson.util.Tuple;
import org.apache.commons.io.IOUtils;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.retry.conditions.RetryOnExceptionsCondition;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 *
 * @author alex
 */
@Slf4j
public class S3FileSystem extends NodeFileSystem<S3FileNode, S3DirectoryNode, FileChannel, S3DirectoryHandle> {
    
    static final int DEFAULT_UID = 0;
    static final int DEFAULT_GID = 0;
    final int DEFAULT_FILE_MODE = 0666;
    final int DEFAULT_FILE_FLAGS = 0;
    static final int DEFAULT_DIR_MODE = 0755;
    static final int DEFAULT_DIR_FLAGS = 0;
    
    
    protected static @Value class S3DirectoryHandle {
        @NonFinal volatile String nextContinuationToken;
    }
    
    protected static @Value class S3DirectoryNode extends DirectoryNode {
        S3DirectoryNode(long id, String path, Attributes attr) {
            super(id, getLastComponent(path), path, attr);
        }
    }
    
    protected static @Value class S3FileNode extends FileNode {
        S3FileNode(long id, String path, Path cachePath, Attributes attr) {
            super(id, getLastComponent(path), path, attr);
            this.cachePath = cachePath;
            this.etag = null;
            this.version = null;
        }
        
        S3FileNode(long id, String path, Path cachePath, String etag, String version, Attributes attr) {
            super(id, getLastComponent(path), path, attr);
            this.cachePath = cachePath;
            this.etag = etag;
            this.version = version;
        }
        
        public Path cachePath;
        public @NonFinal String etag;
        public @NonFinal String version;
        public @NonFinal boolean dirty = false;
    }
    
    static final DirectoryNode ROOT_NODE 
        = new S3DirectoryNode(FuseProtocol.ROOT_NODEID, ""
            , new Attributes
                (0
                , Instant.EPOCH, Instant.EPOCH, Instant.EPOCH
                , DEFAULT_DIR_MODE | FileStat.S_IFDIR
                , DEFAULT_UID, DEFAULT_GID
                , DEFAULT_DIR_FLAGS));
    
    
    public S3FileSystem(String bucket, Path cache, Time readAfterWriteDelay, Time readAfterCreateDelay, Time listingDelay) {
        this(bucket, cache
            , readAfterWriteDelay, readAfterCreateDelay, listingDelay
            , S3Client.builder()
                .httpClientBuilder(ApacheHttpClient.builder()
                    .maxConnections(FuseServer.N_THREADS + N_TXRX_THREADS + 1))
                .overrideConfiguration(b -> b
                    .retryPolicy(bb -> bb
                        .numRetries(10)
                        .retryCondition
                            (RetryOnExceptionsCondition.create
                                (Set.of
                                    (org.apache.http.conn.ConnectionPoolTimeoutException.class
                                    , java.net.SocketTimeoutException.class
                                    , java.net.SocketException.class
                                    , software.amazon.awssdk.core.exception.SdkClientException.class)))))
//                .serviceConfiguration(S3Configuration.builder().)
                .build());
    }
    
    public S3FileSystem(String bucket, Path cache, Time readAfterWriteDelay, Time readAfterCreateDelay, Time listingDelay, S3Client client) {
        super(readAfterWriteDelay, readAfterCreateDelay, listingDelay);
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
    
    final static int N_TXRX_THREADS = 16;
    ThreadPool pool = new ThreadPool (N_TXRX_THREADS);
    

      public @Override String 
    name() {
        return bucket;
    }

      public @Override String
    subtype() {
        return "almson-s3";
    }
    
      protected @Override DirectoryNode
    rootNode() {
        return ROOT_NODE;
    }
    
      public @Override Node
    lookup(String path, Node existingNode) {
        Node node;
        
        if (existingNode instanceof FileNode || existingNode == null) {
            node = lookupFile(path, existingNode);
            if (node == null)
                node = lookupDirectory(path, existingNode);
        }
        else {
            node = lookupDirectory(path, existingNode);
            if (node == null)
                node = lookupFile(path, existingNode);
        }
        
        if (node == null)
            throw new DoesntExist();
        
        return node;
    }
    
      private Node
    lookupFile(String path, Node existingNode) {
        var r = headObject(path, existingNode instanceof S3FileNode ? ((S3FileNode)existingNode).etag : null);
        
        boolean found;
        if (r.error == null)
            found = true;
        else if (r.error.statusCode() == 304) {
            // not changed
            assert existingNode instanceof S3FileNode;
            return (S3FileNode) existingNode;
        }
        else if (r.error.statusCode() == 404)
            found = false;
        else {
            log.error("S3 Error", r.error);
            throw new FuseErrorResponse.IO();
        }
        
        if (existingNode instanceof FileNode) 
            // The method would have already returned if the file exists and is unchanged,
            // so we know the file has either been deleted or changed.
            // We'll add the node to the stale list so the node will be deleted from the cache.
            // but note that the old nodeid is still valid for reads/writes until it's forgotten.
            // (We can implement different behavior by returning an error on future access,
            // but it's not the usual posix behavior and is unnecessary except perhaps
            // under cache pressure.)
            deletedNodeids.add(existingNode.id);
        else if (found && existingNode instanceof DirectoryNode)
            // Node changed from directory to file.
            // We don't need to do anything to the old node
            // (it only exists in memory; S3 doesn't record directories directly).
            ;
        
        if (!found)
            return null;

        return lookupOrCreateNode(path, id 
            -> new S3FileNode
                (id, path, cache.resolve(Long.toString(id))
                , r.obj.eTag(), r.obj.versionId()
                , new Attributes
                    (r.obj.contentLength()
                    , r.obj.lastModified()
                    , r.obj.lastModified()
                    , r.obj.lastModified()
                    , FileStat.S_IFREG | DEFAULT_FILE_MODE
                    , DEFAULT_UID
                    , DEFAULT_GID
                    , DEFAULT_FILE_FLAGS)));
    }
    
      private Node
    lookupDirectory(String path, Node existingNode) {
        var r = headDirectory(path);
        
        if (r.error != null) {
            log.error("Listing of `"+path+"` failed", r.error);
            throw new FuseErrorResponse.IO();
        }
        
        if (!r.found) {
            if (existingNode instanceof DirectoryNode)
                // directories never "exist" on S3, only in local memory. do nothing
                ;
            else if (existingNode instanceof FileNode)
                // file has been deleted
                // node will be deleted when it's forgotten
                deletedNodeids.add(existingNode.id);
        
            return null;
        }
        
        if (existingNode instanceof DirectoryNode)
            return (S3DirectoryNode) existingNode;
        
        // directory is new
        return lookupOrCreateNode(path, id 
            -> new S3DirectoryNode
                (id, path
                , new Attributes
                    (0
                    , Instant.EPOCH
                    , Instant.EPOCH
                    , Instant.EPOCH
                    , FileStat.S_IFDIR | DEFAULT_DIR_MODE
                    , DEFAULT_UID
                    , DEFAULT_GID
                    , DEFAULT_DIR_FLAGS)));
    }
    
      protected @Override void
    forget(Node _node) {
        if (!(_node instanceof S3FileNode node))
            return; // only files are cached
        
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
    }

      public final @Override NodeCreateResponse<S3FileNode, FileChannel>
    create(S3DirectoryNode parentNode, String name, FlagSet<PosixModeBits> mode) {
        String path = getPath(parentNode, name);
        
        var node = lookupOrCreateNode(path, id 
            -> new S3FileNode
                (id, path, cache.resolve(Long.toString(id))
                , new Attributes
                    (0
                    , Instant.now()
                    , Instant.now()
                    , Instant.now()
                    , FileStat.S_IFREG | DEFAULT_FILE_MODE
                    , DEFAULT_UID
                    , DEFAULT_GID
                    , DEFAULT_FILE_FLAGS)));
        
        return new NodeCreateResponse<> (node);
    }

      protected @Override OpenResponse<FileChannel>
    open(S3FileNode node, FlagSet<LinuxOpenFlags> flags) {
        if (!Files.exists(node.cachePath)) {
            if (flags.contains(LinuxOpenFlags.O_WRONLY))
                wrapIOE("creating " + node.cachePath
                    , () -> Files.createFile(node.cachePath));
            else {
                var e = download(node);
                if (e != null) {
                    if (e.statusCode() == 304 // when non-versioned object and its etag has changed
                            || e.statusCode() == 404) // (not sure?) when versioned object's version has been deleted
                        throw new FuseErrorResponse.DoesntExist();
                    else {
                        log.error("S3 error when downloading " + node.fullPath + " to " + node.cachePath, e);
                        throw new FuseErrorResponse.IO();
                    }
                }
            }
        }
        
        var openOptions = new HashSet<OpenOption>();
        for (var openFlag : flags)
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
        
        // cache is always valid because objects cannot be modified remotely (only replaced)
        var handleFlags = FlagSet.of(FuseProtocol.FileHandleFlag.KEEP_CACHE);
        if (flags.contains(LinuxOpenFlags.O_DIRECT))
            handleFlags.add(FuseProtocol.FileHandleFlag.DIRECT_IO);
//        handleFlags.add(FileHandleFlag.NOFLUSH); // Do I need this?
        
        return new OpenResponse (fc, handleFlags);
    }
    
      protected @Override void
    release(S3FileNode node, FileChannel fc, FlagSet<LinuxOpenFlags> flags) {
        if (node.dirty) {
            log.warn ("Dirty flag is true on `release`.");  // This shouldn't happen
            if (!(flags.contains(LinuxOpenFlags.O_WRONLY) 
                      || flags.contains(LinuxOpenFlags.O_RDWR)))
                log.warn ("Dirty despite being opened read-only??");  // This shouldn't happen
            
            flush(node, fc);
        }
        wrapIOE("closing " + node.cachePath, () 
            -> fc.close());
    }
    
      protected @Override void 
    read(S3FileNode node, FileChannel fc, long offset, ByteBuffer buffer) {
        wrapIOE("writing " + node.cachePath, () 
            -> fc.read(buffer, offset));
    }
    
      protected @Override void
    write(S3FileNode node, FileChannel fc, long offset, ByteBuffer buffer) {
        wrapIOE("writing " + node.cachePath, () 
            -> fc.write(buffer, offset));
        node.dirty = true;
    }
    
      protected @Override void
    truncate(S3FileNode node, long size) {
        wrapIOE("truncating " + node.cachePath, () -> {
            try (var fc = FileChannel.open(node.cachePath, StandardOpenOption.WRITE)) {
                fc.truncate(size);
            }
        });
        node.dirty = true;
    }
    
      protected @Override void
    flush(S3FileNode node, FileChannel fc) {
        // The system release is asynchronous and will not wait until we will upload the file to bucket.
        // So we are doing the upload here
        if (node.dirty) {
            var error = upload(node);
            if (error != null) {
                log.error("Error uploading " + node.fullPath, error);
                throw new FuseErrorResponse.IO();
            }
            node.dirty = false;
        }
    }
    
      public final @Override void
    unlink(S3FileNode node) {
        var error = deleteFile(node);
        if (error != null) {
            log.error("Deleting " + node.fullPath, error);
            throw new FuseErrorResponse.IO();
        }
        node.dirty = false;
    }
    
    
      protected @Override S3DirectoryNode
    mkdir(S3DirectoryNode parentNode, String name, int mode) {
        String path = getPath(parentNode, name);
        return (S3DirectoryNode) lookupOrCreateNode(path
                , id -> new S3DirectoryNode
                        (id, path
                        , new Attributes
                            (0
                            , Instant.EPOCH, Instant.EPOCH, Instant.EPOCH
                            , FileStat.S_IFDIR | DEFAULT_DIR_MODE
                            , DEFAULT_UID, DEFAULT_GID
                            , DEFAULT_DIR_FLAGS)));
    }
    
      protected @Override OpenResponse<S3DirectoryHandle>
    opendir(S3DirectoryNode node, FlagSet<LinuxOpenFlags> flags) {
        return new OpenResponse<>(new S3DirectoryHandle(null), FlagSet.none());
    }
    
      protected @Override List<NodeDirectoryEntry>
    readdir(S3DirectoryNode node, S3DirectoryHandle handle, long offset, boolean includeAttr) {
        var start = Time.now();
        
        if (offset == 2)
            return List.of();
        
        try {
            var req = ListObjectsV2Request.builder()
                .bucket(bucket)
                .prefix(node.fullPath.isBlank() ? "" : node.fullPath + "/")
                .delimiter("/")
                .continuationToken(handle.nextContinuationToken);
            
            var res = client.listObjectsV2(req.build());
            
            handle.nextContinuationToken = res.nextContinuationToken();
            
            var listing = new ArrayList<NodeDirectoryEntry>(res.commonPrefixes().size() + res.contents().size());
            
            for (var dir : res.commonPrefixes()) {
                var path = trimTrailingSlash(dir.prefix());
                var childNode = lookupOrCreateNode(path
                    , (id) -> new S3DirectoryNode
                        (id, path
                        , new Attributes
                            (0
                            , Instant.EPOCH, Instant.EPOCH, Instant.EPOCH
                            , FileStat.S_IFDIR | DEFAULT_DIR_MODE
                            , DEFAULT_UID, DEFAULT_GID
                            , DEFAULT_DIR_FLAGS)));
                
                listing.add (new NodeDirectoryEntry (childNode, res.isTruncated() ? 1 : 2));
            }
            
            for (var file : res.contents()) {
                var path = file.key();
                var childNode = lookupOrCreateNode(path
                    , (id) -> new S3FileNode
                        (id, path, cache.resolve(Long.toString(id))
                        , file.eTag(), null // why can't I get the version?!
                        , new Attributes
                            (file.size()
                            , file.lastModified(), file.lastModified(), file.lastModified()
                            , FileStat.S_IFREG | DEFAULT_FILE_MODE
                            , DEFAULT_UID, DEFAULT_GID
                            , DEFAULT_DIR_FLAGS)));
                
                listing.add (new NodeDirectoryEntry (childNode, res.isTruncated() ? 1 : 2));
            }
            
            log.debug("Listing of dir `{}` {}ms", node.fullPath, Time.now().minus(start).toMillis());
            return listing;
        }
        catch (S3Exception|SdkClientException e) {
            log.error("S3 listing failed", e);
            throw new FuseErrorResponse.IO();
        }
    }
    
      public final @Override void
    rmdir(S3DirectoryNode node) {
        var error = deleteDirectory(node);
        if (error != null) {
            log.error("Deleting " + node.fullPath, error);
            throw new FuseErrorResponse.IO();
        }
    }
    
    
    record HeadObjectResult(HeadObjectResponse obj, S3Exception error) {}
    record HeadDirectoryResult(boolean found, S3Exception error) {}
    NumberFormat MS_FORMAT = NumberFormat.getNumberInstance();
    
      HeadObjectResult
    headObject(String path, String etag) {
        var start = Time.now();
        try {
            var req = HeadObjectRequest.builder()
                .bucket(bucket)
                .key(path)
                .ifNoneMatch(etag);
            var obj = client.headObject(req.build());
            log.debug("Check if obj `{}` exists {}ms (exists)", path, MS_FORMAT.format(Time.now().minus(start).toMillis()));
            return new HeadObjectResult(obj, null);
        }
        catch (S3Exception e) {
            if (e.statusCode() == 304)
                log.debug("Check if obj `{}` exists {}ms (exists, cached)", path, MS_FORMAT.format(Time.now().minus(start).toMillis()));
            else
                log.debug("Check if obj `{}` exists {}ms (not found)", path, MS_FORMAT.format(Time.now().minus(start).toMillis()));
            return new HeadObjectResult(null, e);
        }
        catch (SdkClientException e) {
            log.error("S3 Client exception", e);
            throw new FuseErrorResponse.IO();
        }
    }
    
      HeadDirectoryResult
    headDirectory(String path) {
        var start = Time.now();
        try {
            var req = ListObjectsV2Request.builder()
                .bucket(bucket)
                .prefix(path.isBlank() ? "" : path + "/")
                .maxKeys(1);
            var obj = client.listObjectsV2(req.build());
            if (obj.contents().isEmpty()) {
                log.debug("Check if dir `{}` exists {}ms (not found)", path, MS_FORMAT.format(Time.now().minus(start).toMillis()));
                return new HeadDirectoryResult(false, null);
            }
            log.debug("Check if dir `{}` exists {}ms (found)", path, MS_FORMAT.format(Time.now().minus(start).toMillis()));
            return new HeadDirectoryResult(true, null);
        }
        catch (S3Exception e) {
            return new HeadDirectoryResult(false, e);
        }
        catch (SdkClientException e) {
            log.error("S3 Client exception", e);
            throw new FuseErrorResponse.IO();
        }
    }
    
      S3Exception
    download(S3FileNode node) {
        var start = Time.now();
        var size = node.attr.size.get();
        try {
            var req = GetObjectRequest.builder()
                .bucket(bucket)
                .key(node.fullPath);
            
            if (node.version != null)
                req.versionId(node.version);
            else
                req.ifMatch(node.etag);
            
            downloadImpl(req, node.cachePath, size);
            
            var duration = Time.now().minus(start);
            var speed = String.format("%,.0f", size/1024f/duration.toSeconds());
            log.debug("Downloaded `{}` {}KB in {}ms, {}KB/s", node.fullPath, size/1024, MS_FORMAT.format(duration.toMillis()), speed);
            return null;
        }
        catch (S3Exception e) {
            log.debug("Download of `{}` failed after {}ms", node.fullPath, MS_FORMAT.format(Time.now().minus(start).toMillis()));
            return e;
        }
        catch (Throwable e) {
            log.error("S3 Client exception", e);
            throw new FuseErrorResponse.IO();
        }
    }
    
      void
    downloadImpl(GetObjectRequest.Builder request, Path path, long size) throws Throwable {
        final int PART_SIZE = 5 * (1<<20); // 5 MiB
        
        @Cleanup var channel 
            = FileChannel.open(path, WRITE, CREATE, TRUNCATE_EXISTING);
        
        if (size <= PART_SIZE) {
            ResponseInputStream<GetObjectResponse> response = null;
            try {
                response = client.getObject(request.build());
                ByteBuffer buffer = ByteBuffer.allocate (toIntExact(size));
                IOUtils.readFully(response, buffer.array());
                channel.write(buffer);
            }
            finally {
                if (response != null)
                    response.close();
            }
        }
        else {
            long pieceCount = MathUtils.divideRoundingUp(size, PART_SIZE);
            List<Future<?>> futures = new ArrayList();
            AtomicInteger progress = new AtomicInteger();
        
            for (var range : LoopUtils.ranges(size, PART_SIZE))
                futures.add (pool.submit(() -> {
                    ResponseInputStream<GetObjectResponse> response = null;
                    try {
                        var req = request.copy();
                        req.range("bytes="+range.from + "-" + (range.to - 1));
                        response = client.getObject(req.build());
                        ByteBuffer buffer = ByteBuffer.allocate (range.size);
                        IOUtils.readFully(response, buffer.array());
                        channel.write(buffer, range.from);
                        double percent = (double) progress.incrementAndGet() / pieceCount * 100.0;
                        log.debug("Download of inode {} {}%", path.getFileName(), format("%.2f", percent));
                    }
                    finally {
                        if (response != null)
                            response.close();
                    }
                }));

            for (var future : futures)
                try { 
                    future.get();
                } catch (ExecutionException e) { 
                    for (var f : futures)
                        f.cancel(true);
                    throw e.getCause();
                }
        }
    }
    
      S3Exception
    upload(S3FileNode node) {
        var start = Time.now();
        var size = wrapIOE("", () -> Files.size(node.cachePath));
        try {
            var req = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(node.fullPath);
            
            var resp = uploadImpl(req, node.cachePath, size);
            
            node.etag = resp.a;
            node.version = resp.b;
            
            var duration = Time.now().minus(start);
            var speed = String.format("%,.0f", size/1024f/duration.toSeconds());
            log.debug("Uploaded `{}` {}KB in {}ms, {}KB/s", node.fullPath, size/1024, MS_FORMAT.format(duration.toMillis()), speed);
            return null;
        }
        catch (S3Exception e) {
            log.debug("Upload of `{}` failed after {}ms", node.fullPath, MS_FORMAT.format(Time.now().minus(start).toMillis()));
            return e;
        }
        catch (Throwable e) {
            log.error("S3 Client exception", e);
            throw new FuseErrorResponse.IO();
        }
    }
    
      Tuple<String, String>
    uploadImpl(PutObjectRequest.Builder request, Path path, long size) throws Throwable {
        final int MIN_PART_SIZE = 5*(1<<20); // 5 MiB
//        final long MAX_PART_SIZE = 5*(1L<<30); // 5 GiB, Max supported by S3
        final int MAX_PART_SIZE = Integer.MAX_VALUE - 128; // 2 GiB, Max byte buffer
        final int MAX_PARTS = 10_000;
        final long MAX_OBJ_SIZE = 5*(1L<<40); // 5 TiB (S3 maximum object size)
        
        var key = request.build().key();
        
        if (size > MAX_OBJ_SIZE) {
            log.error ("File too large to store in S3. Max size is {} TiB. {}", MAX_OBJ_SIZE/(1L<<40), key);
            throw new FuseErrorResponse.IO();
        }
        
        if (size <= MIN_PART_SIZE) {
            var res = client.putObject(request.build(), path);
            return Tuple.of(res.eTag(), res.versionId());
        }
        else {
            int partSize = toIntExact(divideRoundingUp(size, MAX_PARTS));
            partSize = MathUtils.clamp(partSize, MIN_PART_SIZE, MAX_PART_SIZE);
            int partCount = toIntExact(divideRoundingUp(size, partSize));
                
            List<Future<CompletedPart>> futures = new ArrayList();
            AtomicInteger progress = new AtomicInteger();

            var mpu = client.createMultipartUpload
                (req -> req.bucket(bucket)
                           .key(key));

            @Cleanup var channel = FileChannel.open(path, READ);

            for (var range : LoopUtils.ranges(size, partSize)) {
                int i = (int) MathUtils.divideRoundingUp(range.from, partSize);
                futures.add (pool.submit(() -> {
                    ByteBuffer buffer = ByteBuffer.allocate (range.size);
                    channel.read(buffer, range.from);
                    buffer.flip();

                    var iPart = i + 1;
                    var reponse = client.uploadPart
                        (req -> req.bucket(bucket)
                                   .key(key)
                                   .uploadId(mpu.uploadId())
                                   .partNumber(iPart)
                        , RequestBody
                            .fromRemainingByteBuffer(buffer));
                    var part = CompletedPart.builder()
                            .partNumber(iPart)
                            .eTag(reponse.eTag()).build();

                    double percent = (double) progress.incrementAndGet() / partCount * 100.0;
                    log.debug("Upload of inode {} {}%", path.getFileName(), String.format("%.2f", percent));
                    return part;
                }));
            }

            List<CompletedPart> parts = new ArrayList<>();
            for (var future : futures)
                try { 
                    var part = future.get();
                    parts.add(part);
                } 
                catch (ExecutionException e) { 
                    for (var f : futures)
                        f.cancel(true);
                    
                    try {
                        client.abortMultipartUpload(req -> 
                                req.bucket(bucket)
                                   .key(key)
                                   .uploadId(mpu.uploadId()));
                        log.debug("Multi-part upload {} canceled", mpu.uploadId());
                    }
                    catch (Throwable t) {
                        log.error("Failed to cancel multi-part upload {}", mpu.uploadId());
                    }
                    
                    throw e.getCause();
                }
            
            var c = client.completeMultipartUpload(req -> 
                    req.bucket(bucket)
                       .key(key)
                       .uploadId(mpu.uploadId())
                       .multipartUpload(b -> b.parts(parts)));
            
            return Tuple.of(c.eTag(), c.versionId());
        }
    }
    
      S3Exception
    deleteFile(S3FileNode node) {
        var start = Time.now();
        try {
            var req = DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(node.fullPath);
            
            var obj = client.deleteObject(req.build());
            wrapIOE("", () -> {
                if (Files.exists(node.cachePath))
                    Files.delete(node.cachePath);
            });
            node.etag = null;
            node.version = null;
            
            var duration = Time.now().minus(start);
            log.debug("Deleted `{}` {}ms", node.fullPath, MS_FORMAT.format(duration.toMillis()));
            return null;
        }
        catch (S3Exception e) {
            log.debug("Deletion of `{}` failed {}ms", node.fullPath, MS_FORMAT.format(Time.now().minus(start)));
            return e;
        }
        catch (SdkClientException e) {
            log.error("S3 Client exception", e);
            throw new FuseErrorResponse.IO();
        }
    }
    
      S3Exception
    deleteDirectory(S3DirectoryNode node) {
        var r = headDirectory(node.fullPath);
        if (r.found)
            throw new FuseErrorResponse.DirIsNotEmpty();
        return null;
    }

//      private String 
//    getParentPath(String path) {
//        var parentPathLength = path.lastIndexOf("/");
//        if (parentPathLength == -1)
//            return "";
//        else
//            return path.substring(0, parentPathLength);
//    }

      static private String 
    getLastComponent(String path) {
        var parentPathLength = path.lastIndexOf("/");
        if (parentPathLength == -1)
            return path;
        else
            return path.substring(parentPathLength + 1);
    }

      static private String 
    trimTrailingSlash(String path) {
        return path.substring(0, path.length() - 1);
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
}
