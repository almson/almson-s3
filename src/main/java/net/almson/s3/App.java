package net.almson.s3;

import java.net.URL;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import jnr.constants.ConstantSet;
import jnr.constants.PlatformConstants;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FuseServer;
import net.almson.fuse.FuseException;
import net.almson.fuse.FuseMountException;
import net.almson.fuse.FuseUnmountException;
import net.almson.fuse.FuseUnmountedException;
import net.almson.fuse.examples.HelloFS;
import net.almson.fuse.examples.WriteOnlyFS;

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
    
    public static void main(String[] args) {
        log.debug("args: {}", Arrays.toString(args));
        
        if (!(args.length == 2 || args.length == 4 && Objects.equals (args[2], "-o"))) {
            log.error("Usage: almson-s3 <bucket> <mount point> -o [<options>]");
            System.exit(-1);
        }
        
        var bucket = args[0];
        var mountPath = Path.of(args[1]);
        var opts = args.length == 4 ? args[3] : "";
        
        FuseServer fuse = null;
        try {
//            fuse = new FuseServer (new WriteOnlyFS());
            fuse = new FuseServer (new HelloFS());
            fuse.mount(mountPath, opts);
            fuse.runEventLoop();
            unmount(fuse);
            log.info ("Filesystem has been unmounted");
        }
        catch (FuseMountException e) {
            log.error ("Could not mount", e);
        }
        catch (FuseUnmountedException e) {
            log.info ("Filesystem has been unmounted");
        }
        catch (FuseException e) {
            log.error ("Error", e);
            unmount(fuse);
        }
    }
    
    static void unmount(FuseServer fuse) {
        try {
            if (fuse != null)
                fuse.unmount();
            log.debug ("Filesystem has been unmounted");
        } catch (FuseUnmountException e) {
            log.error ("Error unmounting", e);
        }
    }
}
