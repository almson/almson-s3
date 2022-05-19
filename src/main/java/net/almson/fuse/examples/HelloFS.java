package net.almson.fuse.examples;

import java.nio.ByteBuffer;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FlagSet;
import ru.serce.jnrfuse.struct.FileStat;
import net.almson.fuse.FuseErrorResponse;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.fs.Attributes;
import net.almson.fuse.fs.PathFileSystem;
import net.almson.fuse.fs.OpenResponse;
import net.almson.fuse.fs.DirectoryEntry;
import net.almson.util.Time;

/**
 */
@Slf4j
public class HelloFS extends PathFileSystem<String> {
    
    public static final String HELLO_PATH = "hello";
    public static final String HELLO_STR = "Hello World!";
    
      public @Override String
    name() { return "dummy"; }
    
      public @Override String
    subtype() { return "hello-fuse"; }

      public @Override Attributes 
    getattr(String path) throws FuseErrorResponse {
        return switch (path) {
            case "" -> 
                new Attributes
                    (0
                    , Time.ZERO, Time.ZERO, Time.ZERO
                    , FileStat.S_IFDIR | 0755
                    , 0, 0, 0);
                
            case HELLO_PATH ->
                new Attributes 
                    (HELLO_STR.getBytes().length
                    , Time.ZERO, Time.ZERO, Time.ZERO
                    , FileStat.S_IFREG | 0444
                    , 0, 0, 0);
                
            default ->
                throw new FuseErrorResponse.DoesntExist();
        };
    }

      public @Override List<DirectoryEntry>
    readdir(String path, long offset) throws FuseErrorResponse {
        if (offset == 1)
            return List.of();
        
        return switch (path) {
            case "" ->
                List.of
                    (new DirectoryEntry
                        (HELLO_PATH
                        , new Attributes (FileStat.S_IFREG)));
//                List.of
//                    (new DirectoryEntry
//                        ("."
//                        , new Attributes (FileStat.S_IFDIR))
//                    , new DirectoryEntry
//                        (".."
//                        , new Attributes (FileStat.S_IFDIR))
//                    , new DirectoryEntry
//                        (HELLO_PATH
//                        , new Attributes (FileStat.S_IFREG)));
            default ->
                throw new FuseErrorResponse.DoesntExist();
        };
    }

      public @Override OpenResponse<String>
    open(String path, FlagSet<LinuxOpenFlags> flags) throws FuseErrorResponse {
        return switch (path) {
            case HELLO_PATH ->
                new OpenResponse<>(path, FlagSet.none());
                
            default ->
                throw new FuseErrorResponse.DoesntExist();
        };
    }

      public @Override void
    read(String path, long offset, int length, ByteBuffer buf) throws FuseErrorResponse {
        switch (path) {
            case HELLO_PATH -> {
                byte[] bytes = HELLO_STR.getBytes();
                int size = bytes.length;
                if (offset < size) {
                    if (offset + length > size) {
                        length = (int)(size - offset);
                    }
                    buf.put(bytes, 0, bytes.length);
                }
            }
                
            default ->
                throw new FuseErrorResponse.DoesntExist();
        };
    }
}
