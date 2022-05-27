package net.almson.s3;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FuseServer;
import net.almson.fuse.FuseException;
import net.almson.fuse.FuseMountException;
import net.almson.fuse.FuseUnmountException;
import net.almson.fuse.FuseUnmountedException;
import net.almson.fuse.examples.HelloFS;
import net.almson.fuse.examples.MemoryFS;
import net.almson.fuse.examples.NullFS;

@Slf4j
public class App {
//    public static void main(String... args) {
//        log.info("Application starts");
//        
//        if (args.length < 1) {
//            log.error("Usage: almson-s3 <bucket>");
//            System.exit(-1);
//        }
//
//        Handler handler = new Handler(args[0]);
//        handler.sendRequest();
//
//        log.info("Application ends");
//    }
    
//    public static void main(String[] args) {
//        if (args.length < 2) {
//            log.error("Usage: almson-s3 <bucket> <mount point> [<fuse options>]");
//            System.exit(-1);
//        }
//        
//        var bucket = args[0];
//        var path = args[1];
//        var fuseArgs = Arrays.copyOfRange (args, 2, args.length);
//        
////        var fuse = new S3Fuse(bucket);
//        var fuse = new MemoryFS();
//        try {
////            fuse.mount(Path.get(path), true, true, fuseArgs);
//            fuse.mount(Path.get(path), true, false, fuseArgs);
//        } finally {
//            fuse.umount();
//        }
//    }
    
    public static void main(String[] args) throws IOException {
        log.debug("args: {}", Arrays.toString(args));
        
        if (!(args.length == 2 || args.length == 4 && Objects.equals (args[2], "-o"))) {
            log.error("Usage: almson-s3 <bucket> <mount point> -o [<options>]");
            System.exit(-1);
        }
        
        var bucket = args[0];
        var mountPath = Path.of(args[1]);
        var opts = args.length == 4 ? args[3] : "";
        
        
        FuseServer fuse;
        try {
//            var fs = new NullFS();
//            var fs = new HelloFS();
//            var fs = new MemoryFS();
            var cachePath = Path.of("/tmp/almson-s3-" + mountPath.toString().replace('/', '-'));
            if (Files.exists(cachePath))
                try (var dirStream = Files.walk(cachePath)) {
                    dirStream
                        .map(Path::toFile)
                        .sorted(Comparator.reverseOrder())
                        .forEach(File::delete);
                }
            Files.createDirectory(cachePath);
            var fs = new S3FileSystem(bucket, cachePath);
            fuse = new FuseServer (fs, mountPath, opts);
        }
        catch (FuseMountException e) {
            log.error ("Could not mount", e);
            return;
        }
        
        // Catch SIGTERM, SIGINT (not SIGKILL) as well as calls to exit()
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { 
                fuse.close(); 
            } catch (Throwable t) {
                log.error("Exception thrown while unmounting", t);
            }
        }));
        
        try {
            fuse.runEventLoop();
        }
        catch (FuseUnmountedException e) {
//            log.info ("Filesystem unmounted externally");
            return;
        }
        catch (FuseException e) {
            log.error ("Error", e);
            return;
        }
    }
}
