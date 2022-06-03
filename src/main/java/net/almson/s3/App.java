package net.almson.s3;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FuseServer;
import net.almson.fuse.FuseException;
import net.almson.fuse.FuseMountException;
import net.almson.fuse.FuseUnmountException;
import net.almson.fuse.FuseUnmountedException;
import net.almson.fuse.examples.HelloFS;
import net.almson.fuse.examples.MemoryFS;
import net.almson.fuse.examples.NullFS;
import static org.apache.commons.lang3.StringUtils.split;

@Slf4j
public class App {
    
    static final String OPT_CACHE_DIR = "cache_dir";
    
    public static void main(String[] args) throws IOException {
        log.debug("args: {}", Arrays.toString(args));
        
        if (!(args.length == 2 || args.length == 4 && Objects.equals (args[2], "-o"))) {
            log.error("Usage: almson-s3 <bucket> <mount point> -o [<options>]");
            System.exit(-1);
        }
        
        var bucket = args[0];
        var mountPath = Path.of(args[1]);
        var opts = splitOpts(args.length == 4 ? args[3] : "");
        
        Path cachePath;
        if (opts.containsKey(OPT_CACHE_DIR))
            cachePath = Path.of(opts.get(OPT_CACHE_DIR));
        else
            cachePath = Path.of("/tmp/almson-s3-" + mountPath.toString().replace('/', '-'));
            
        
        FuseServer fuse;
        try {
            log.info ("Mounting to " + mountPath);
            Files.createDirectories(mountPath);
//            var fs = new NullFS();
//            var fs = new HelloFS();
//            var fs = new MemoryFS();
            log.info ("Using cache directory " + cachePath);
            // Delete existing files
            if (Files.exists(cachePath))
                rmdir(cachePath);
            Files.createDirectories(cachePath);
            var fs = new S3FileSystem(bucket, cachePath);
            fuse = new FuseServer (fs, mountPath, combineOpts(opts));
        }
        catch (FuseMountException e) {
            log.error ("Could not mount", e);
            return;
        }
        
        // Catch SIGTERM, SIGINT (not SIGKILL) as well as calls to exit()
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { 
                fuse.close(); 
            } catch (FuseUnmountException t) {
                log.error("Exception thrown while unmounting", t);
            } catch (Throwable t) {
                log.error("Error", t);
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
    
      static Map<String,String>
    splitOpts(String opts) {
        return Stream.of(split(opts, ","))
            .collect(Collectors.toMap((String v) -> split(v, "=")[0], v -> {
                var elems = split(v, "=");
                if (elems.length == 1)
                    return "";
                else
                    return elems[1];
            }));
    }
    
      static String
    combineOpts(Map<String,String> opts) {
        return opts.entrySet().stream()
            .filter(e -> !e.getKey().equals(OPT_CACHE_DIR))
            .map(e -> {
                if (e.getValue().isEmpty())
                    return e.getKey();
                else
                    return e.getKey() + "=" + e.getValue();
            })
            .collect(Collectors.joining(","));
    }
    
      static void
    rmdir(Path path) throws IOException {
        try (var dirStream = Files.walk(path)) {
            dirStream
                .map(Path::toFile)
                .sorted(Comparator.reverseOrder())
                .forEach(File::delete);
        }
    }
}
