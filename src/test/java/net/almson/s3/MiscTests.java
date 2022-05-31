package net.almson.s3;

import java.io.IOException;
import static java.lang.System.out;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;
import java.util.logging.Logger;
import lombok.extern.slf4j.Slf4j;
import static net.almson.util.LoopUtils.range;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 *
 * @author alex
 */
@Slf4j
@Disabled
public class MiscTests {

    @Test public void testGetAndLock() {
        var map = new ConcurrentHashMap<String, ReentrantLock>();
        map.put("a", new ReentrantLock());
        
        var t = new Thread(() -> {
            map.compute("a", (key, lock) -> {
                lock.lock();
                return lock;
            });
            out.println("Lock 1 acquired");
            try {
                Thread.sleep(2000);
            } catch (InterruptedException ex) {
                Logger.getLogger(MiscTests.class.getName()).log(Level.SEVERE, null, ex);
            }
            out.println("Lock 1 released");
            map.get("a").unlock();
        });
        t.start();
        
        map.compute("a", (key, lock) -> {
            lock.lock();
            return lock;
        });
        out.println("Lock 2 acquired");
        out.println("Lock 2 released");
        map.get("a").unlock();
    }
    
    @Test public void testS3Head() throws Exception {
        var client = S3Client.builder()
                .httpClientBuilder(ApacheHttpClient.builder())
//                .serviceConfiguration(S3Configuration.builder().)
                .build();
        
        var req = HeadObjectRequest.builder()
            .bucket("syncwords")
            .key("production_20220302.war")
            .ifNoneMatch(null);
//            .ifNoneMatch("86b7af42d6a9df64ee51bcc21c23495e-70");
            
        HeadObjectResponse res;
        try {
            res = client.headObject(req.build());
        }
        catch (S3Exception e) {
            log.error("S3EXCEPTION type: {}", e.getClass());
            log.error("S3EXCEPTION code: {}", e.statusCode());
            log.error("S3EXCEPTION error details: {}", e.awsErrorDetails());
            log.error("S3EXCEPTION error details code: {}", e.awsErrorDetails().errorCode());
            log.error("S3EXCEPTION error details message: {}", e.awsErrorDetails().errorMessage());
            log.error("S3EXCEPTION: ", e);
        }
    }
    
    @Test public void getAttr() throws IOException {
        var path = Files.createTempFile("almson-s3-test-getattr", ".txt");
        var attr = Files.getFileAttributeView(path, PosixFileAttributeView.class);
        out.println(attr);
    }
    
    @Test public void concurrentWriting() throws IOException {
        var path = Files.createTempFile("almson-s3-test-concurwrite", ".txt");
        out.println(path);
        var fc1 = FileChannel.open(path, StandardOpenOption.WRITE);
        var fc2 = FileChannel.open(path, StandardOpenOption.WRITE);
        fc1.write(ByteBuffer.wrap(new byte[] { 0x31 }));
        fc2.write(ByteBuffer.wrap(new byte[] { 0x32 }));
        fc2.close();
        fc1.close();
    }
    
    @Test public void concurrentTruncate() throws IOException {
        var path = Files.createTempFile("almson-s3-test-concurwrite", ".txt");
        out.println(path);
        var fc1 = FileChannel.open(path, StandardOpenOption.WRITE);
        var fc2 = FileChannel.open(path, StandardOpenOption.WRITE);
        fc1.write(ByteBuffer.wrap(new byte[] { 0x31, 0x32 }));
        fc2.truncate(1);
        fc2.close();
        fc1.close();
    }
    
    @Test
    void keepOpenAndWrite() throws IOException, InterruptedException {
        var fc = FileChannel.open(Path.of("/tmp/mnt/asdf"), WRITE, READ, CREATE);
        
        for (int i : range (1000)) {
            fc.write(ByteBuffer.wrap(new byte[] { 0x45 }));
            Thread.sleep(2000);
        }
    }
}
