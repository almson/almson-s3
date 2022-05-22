package net.almson.s3;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import jnr.constants.platform.Errno;
import jnr.ffi.Pointer;
import jnr.ffi.types.mode_t;
import jnr.ffi.types.off_t;
import jnr.ffi.types.size_t;
import jnr.posix.FileStat;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import static net.almson.util.CollectionUtils.getLast;
import org.apache.commons.lang3.StringUtils;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * @author Aleksandr Dubinsky
 */
@Slf4j
@RequiredArgsConstructor
public class S3Fuse {
    
    // jnr-fuse stubs
    record FileAttr(
        AtomicInteger st_mode,
        AtomicInteger st_blksize,
        AtomicInteger st_nlink,
        AtomicLong st_size,
        AtomicLong st_blocks
    ) { }
    record FuseFileInfo() { }
    interface FuseFillDir {
        int apply(ByteBuffer buf, String name, Object attr, int offset);
    }
    
    static final S3Client CLIENT = S3Client.builder()
                       .httpClientBuilder(ApacheHttpClient.builder())
                       .build();

    public static final String HELLO_PATH = "/hello";
    public static final String HELLO_STR = "Hello World!";
    
    final String bucket;
    
    record ObjectInfo(boolean isDirectory, long size) {}
    final Map<String, ObjectInfo> objects = new ConcurrentHashMap<>();
    {
        objects.put("/", new ObjectInfo(true, 0));
    }

//    @Override
    public int getattr(String path, FileAttr stat) {
//        log.info ("INSIDE GETATTR path: {} stat: {}", path, stat);
        log.info ("INSIDE GETATTR path: {}", path);

        if (objects.containsKey(path)) {
            var obj = objects.get(path);
            setStat(stat, obj);
            return 0;
        }
        
//        boolean fillcache = path.endsWith("*");
//        if (fillcache) {
//            var obj = new ObjectInfo(true, 0);
//            setStat(stat, obj);
//            return 0;
//        }
        
        try {
//            var res = CLIENT.headObject(HeadObjectRequest.builder()
//                    .bucket(bucket)
//                    .key(path).build());
//            
//            setIsFile(res.contentLength(), stat);
//            return 0;

            var res = CLIENT.listObjectsV2(ListObjectsV2Request.builder()
                    .bucket(bucket)
                    .prefix(path.substring(1)) // remove initial `/`
                    .maxKeys(1)
                    .delimiter("/").build());
            
            if (! res.commonPrefixes().isEmpty()) {
                var obj = new ObjectInfo(true, 0);
                objects.put(path, obj);
                setStat(stat, obj);
                return 0;
            }
            else if (! res.contents().isEmpty()) {
                var size = res.contents().get(0).size();
                var obj = new ObjectInfo(false, size);
                objects.put(path, obj);
                setStat(stat, obj);
                return 0;
            }
            else {
                var obj = objects.remove(path);
                if (obj == null) {
                    // check if dir and remove all children
                }
                return -Errno.ENOENT.value();
            }
        }
        catch (S3Exception e) {
            log.error("Error", e);
            return -Errno.EAGAIN.value();
        }
    }
    
    private void setStat(FileAttr stat, ObjectInfo obj) {
        if (obj.isDirectory) {
            stat.st_mode.set(FileStat.S_IFDIR | 0755);
            stat.st_nlink.set(2);
        }
        else {
            stat.st_mode.set(FileStat.S_IFREG | 0444);
            stat.st_nlink.set(1);
            stat.st_size.set(obj.size);
            stat.st_blksize.set(512);
            stat.st_blocks.set((obj.size + 511)/512);
        }
    }

//    @Override
    public int readdir(String path, ByteBuffer buf, FuseFillDir filler, @off_t long offset, FuseFileInfo fi) {
        log.info ("INSIDE READDIR path: {} offset: {} fileInfo: {}", path, offset, fi);
//        log.info ("INSIDE READDIR path: {} offset: {}", path, offset);
        
//        boolean fillcache = path.endsWith("*");
//        if (fillcache) {
//            path = path.substring(0, path.length() - 1);
//            if (path.endsWith("/"))
//                path = path.substring(0, path.length() - 1);
//        }
        
        try {
            var dir = path.substring(1); // remove initial `/`
            if (!dir.isEmpty())
                dir += "/";
            
            var res = CLIENT.listObjectsV2Paginator(ListObjectsV2Request.builder()
                    .bucket(bucket)
                    .prefix(dir)
                    .delimiter("/").build());
//                    .delimiter(!fillcache ? "/" : null).build());
            
            filler.apply(buf, ".", null, 0);
            filler.apply(buf, "..", null, 0);
            for (var page : res) {
                for (var prefix : page.commonPrefixes()) {
                    var objPath = "/" + prefix.prefix().substring(0, prefix.prefix().length() - 1);
                    var objInfo = new ObjectInfo(true, 0);
                    objects.put(objPath, objInfo);
//                    if (fillcache)
//                        continue;
                    // not supported in FUSE 2
//                    var stat = new FileStat(Runtime.getSystemRuntime());
//                    setStat(stat, objInfo);
                    var name = getLast(StringUtils.split(objPath, '/'));
                    var stop = filler.apply(buf, name, null, 0);
                    if (stop != 0) {
                        log.error ("FILLER RETURNED NONZERO");
                        return 0;
                    }
                }
                for (var obj : page.contents()) {
                    var objPath = "/" + obj.key();
                    var size = obj.size();
                    var objInfo = new ObjectInfo(false, size);
                    objects.put(objPath, objInfo);
//                    if (fillcache)
//                        continue;
                    // not supported in FUSE 2
//                    var stat = new FileStat(Runtime.getSystemRuntime());
//                    setStat(stat, objInfo);
                    var name = getLast(StringUtils.split(objPath, '/'));
                    var stop = filler.apply(buf, name, null, 0);
                    if (stop != 0) {
                        log.error ("FILLER RETURNED NONZERO");
                        return 0;
                    }
                }
            }
            return 0;
        }
        catch (S3Exception e) {
            log.error("Error", e);
            return -Errno.EAGAIN.value();
        }
    }

//    @Override
    public int create(String path, @mode_t long mode, FuseFileInfo fi) {
        log.info ("INSIDE CREATE path: {} mode: {} fi: {}", path, mode, fi);
        try {
            var res = CLIENT.putObject(PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(path.substring(1))
                    .build(), RequestBody.empty());
            return 0;
        }
        catch (S3Exception e) {
            return -Errno.EAGAIN.value();
        }
    }

//    @Override
    public int open(String path, FuseFileInfo fi) {
        log.info ("INSIDE OPEN path: {} fileInfo: {}", path, fi);
        return 0;
//        return super.open(path, fi);
//        return -Errno.ENOSYS.value(); // If this request is answered with an error code of ENOSYS 
        // and FUSE_CAP_NO_OPEN_SUPPORT is set in fuse_conn_info.capable, 
        // this is treated as success and future calls to open will also succeed 
        // without being send to the filesystem process.
    }

//    @Override
    public int read(String path, Pointer buf, @size_t long size, @off_t long offset, FuseFileInfo fi) {
        log.info ("INSIDE READ path: {} size: {} offset: {} fileInfo: {}", path, size, offset, fi);
//        return (int) size;

        if (size > Integer.MAX_VALUE) {
            log.error("Asked to read more than MAX_INT: {}", size);
            return -Errno.EFBIG.value();
        }
            
        try {
            log.info("Range will be: {}", "bytes=" + offset + "-" + (offset+size-1));
            var res = CLIENT.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(path.substring(1))
//                    .range("bytes=" + offset + "-" + (offset+size-1))
                    .build());
            buf.put(offset, res.asByteArray(), 0, res.asByteArray().length);
            return (int) size;
        }
        catch (S3Exception e) {
            log.error("Error", e);
            return -Errno.EAGAIN.value();
        }
    }
    
//    @Override
    public int write(String path, Pointer buf, @size_t long size, @off_t long offset, FuseFileInfo fi) {
        log.info ("INSIDE WRITE path: {} size: {} offset: {} fileInfo: {}", path, size, offset, fi);
        
        if (size > Integer.MAX_VALUE) {
            log.error("Asked to write more than MAX_INT: {}", size);
            return -Errno.EFBIG.value();
        }
        
        try {
            var bytes = new byte[(int)size];
            buf.get(0, bytes, 0, 3);
            log.info("bytes: {}", new String(bytes, StandardCharsets.UTF_8));
            var res = CLIENT.putObject
                    (PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(path.substring(1))
                        .build()
                    , RequestBody.fromBytes(bytes));
            return (int) size;
        }
        catch (S3Exception e) {
            return -Errno.EAGAIN.value();
        }
    }

//    @Override
    public int flush(String path, FuseFileInfo fi) {
        log.info ("INSIDE FLUSH path: {} fileInfo: {}", path, fi);
        return 0;
    }

//    @Override
    public int release(String path, FuseFileInfo fi) {
        log.info ("INSIDE RELEASE path: {} fileInfo: {}", path, fi);
        return 0;
    }
    
    
    
}
