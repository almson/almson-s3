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
import net.almson.util.Time;
import static org.apache.commons.lang3.StringUtils.split;

@Slf4j
public class App {
    
    enum AppOption {
        cache_path,
        readafterwrite_delay,
        readaftercreate_delay,
        listing_delay,
        ;
    }
    
    public static void main(String[] args) throws IOException {
        log.debug("args: {}", Arrays.toString(args));
        
        if (!(args.length == 2 || args.length == 4 && Objects.equals (args[2], "-o"))) {
            log.error("Usage: almson-s3 <bucket> <mount point> -o [<options>]");
            System.exit(-1);
        }
        
        var bucket = args[0];
        var mountPath = Path.of(args[1]);
        var opts = splitOpts(args.length == 4 ? args[3] : "");
        
        Path cachePath = getPathOpt(AppOption.cache_path, opts, Path.of("/tmp/almson-s3-" + mountPath.toString().replace('/', '-')));
        Time readAfterWriteDelay = getTimeOpt(AppOption.readafterwrite_delay, opts, Time.ofSeconds(1));
        Time readAfterCreateDelay = getTimeOpt(AppOption.readaftercreate_delay, opts, Time.ofSeconds(1));        
        Time listingDelay = getTimeOpt(AppOption.listing_delay, opts, readAfterCreateDelay);
        
        FuseServer fuse;
        try {
            log.info ("Mounting to " + mountPath);
            if (!Files.exists(mountPath))
                Files.createDirectories(mountPath);
//            var fs = new NullFS();
//            var fs = new HelloFS();
//            var fs = new MemoryFS();
            log.info ("Using cache directory " + cachePath);
            // Delete existing files
            if (Files.exists(cachePath))
                cleardir(cachePath);
            Files.createDirectories(cachePath);
            var fs = new S3FileSystem(bucket, cachePath, readAfterWriteDelay, readAfterCreateDelay, listingDelay);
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
            fuse.waitForUnmount();
        }
        catch (InterruptedException e) {
            log.info("Interrupted?");  // probably need to not return to allow unmount
            return;
        }
        finally {
            cleardir(cachePath);
        }
//        catch (FuseUnmountedException e) {
////            log.info ("Filesystem unmounted externally");
//            return;
//        }
//        catch (FuseException e) {
//            log.error ("Error", e);
//            return;
//        }
        log.info ("Filesystem unmounted (in app)");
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
        var appOptions
            = Stream.of(AppOption.values())
                .map(o -> o.toString())
                .collect(Collectors.toSet());
        return opts.entrySet().stream()
            .filter(e -> !appOptions.contains(e.getKey()))
            .map(e -> {
                if (e.getValue().isEmpty())
                    return e.getKey();
                else
                    return e.getKey() + "=" + e.getValue();
            })
            .collect(Collectors.joining(","));
    }
    
      static void
    cleardir(Path path) throws IOException {
        try (var dirStream = Files.walk(path)) {
            dirStream
                .map(Path::toFile)
                .sorted(Comparator.reverseOrder())
                .forEach(f -> {
                    if (!f.toPath().equals(path))
                        f.delete();
                });
        }
    }
    
      static Path
    getPathOpt(AppOption option, Map<String,String> opts, Path defaultValue) {
        if (opts.containsKey(option.toString()))
            return Path.of(opts.get(option.toString()));
        else
            return defaultValue;
      }
    
      static Time
    getTimeOpt(AppOption option, Map<String,String> opts, Time defaultValue) {
        if (opts.containsKey(option.toString()))
            return Time.parse(opts.get(option.toString()));
        else
            return defaultValue;
      }
}
