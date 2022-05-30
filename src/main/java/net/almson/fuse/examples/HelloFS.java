package net.almson.fuse.examples;

import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.List;
import jnr.posix.FileStat;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseErrorResponse;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.fs.Attributes;
import net.almson.fuse.fs.PathFileSystem;
import net.almson.fuse.fs.OpenResponse;
import net.almson.fuse.fs.PathDirectoryEntry;

/**
 */
@Slf4j
public class HelloFS extends PathFileSystem<String, String> {
    
    public static final String HELLO_PATH = "hello";
    public static final String HELLO_STR = "Hello World!";
    public static final Attributes HELLO_DIR_ATTR
            = new Attributes
                    (0
                    , Instant.EPOCH, Instant.EPOCH, Instant.EPOCH
                    , FileStat.S_IFDIR | 0755
                    , 0, 0, 0);
    public static final Attributes HELLO_FILE_ATTR
            = new Attributes 
                    (HELLO_STR.getBytes().length
                    , Instant.EPOCH, Instant.EPOCH, Instant.EPOCH
                    , FileStat.S_IFREG | 0444
                    , 0, 0, 0);
    
      public @Override String
    name() { return "dummy"; }
    
      public @Override String
    subtype() { return "hello-fuse"; }

      public @Override Attributes 
    getattr(String path) {
        return switch (path) {
            case "" -> 
                HELLO_DIR_ATTR;
            case HELLO_PATH -> 
                HELLO_FILE_ATTR;
            default -> 
                throw new FuseErrorResponse.DoesntExist();
        };
    }
    
      protected @Override OpenResponse<String> 
    opendir(String path, FlagSet<LinuxOpenFlags> flags) { 
        return new OpenResponse<>(path, FlagSet.none());
    }

      public @Override List<PathDirectoryEntry>
    readdir(String path, long offset, boolean includeAttr) {
        if (offset == 1)
            return List.of();
        
        return switch (path) {
            case "" ->
                List.of (new PathDirectoryEntry (HELLO_PATH, 1, HELLO_FILE_ATTR));
            default ->
                throw new FuseErrorResponse.DoesntExist();
        };
    }

      public @Override OpenResponse<String>
    open(String path, FlagSet<LinuxOpenFlags> flags) {
        return switch (path) {
            case HELLO_PATH ->
                new OpenResponse<>(path, FlagSet.none());
                
            default ->
                throw new FuseErrorResponse.DoesntExist();
        };
    }

      public @Override void
    read(String path, long offset, ByteBuffer buf) {
        switch (path) {
            case HELLO_PATH -> {
                byte[] bytes = HELLO_STR.getBytes();
                int size = bytes.length;
                int length = buf.remaining();
                if (offset < size) {
                    if (offset + length > size) {
                        length = (int)(size - offset);
                    }
                    buf.put(bytes, (int)offset, length);
                }
            }
                
            default ->
                throw new FuseErrorResponse.DoesntExist();
        };
    }
}
