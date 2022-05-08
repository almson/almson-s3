package net.almson.s3;

import java.nio.file.Paths;
import java.util.Arrays;
import jnr.ffi.Platform;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
    
    public static void main(String[] args) {
        if (args.length < 2) {
            log.error("Usage: almson-s3 <bucket> <mount point> [<fuse options>]");
            System.exit(-1);
        }
        
        var bucket = args[0];
        var path = args[1];
        var fuseArgs = Arrays.copyOfRange (args, 2, args.length);
        
        var fuse = new S3Fuse(bucket);
        try {
            fuse.mount(Paths.get(path), true, true, fuseArgs);
//            fuse.mount(Paths.get(path), true, false, fuseArgs);
        } finally {
            fuse.umount();
        }
    }
}
