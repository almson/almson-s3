package net.almson.fuse.examples;

import java.nio.ByteBuffer;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FlagSet;
import ru.serce.jnrfuse.struct.FileStat;
import net.almson.fuse.FuseFSDoesntExistError;
import net.almson.fuse.FuseFSError;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.highlevel.Attributes;
import net.almson.fuse.highlevel.HighLevelFuseFS;
import net.almson.fuse.highlevel.OpenResponse;
import net.almson.fuse.highlevel.DirectoryEntry;
import net.almson.util.Time;

/**
 * @author Sergey Tselovalnikov
 * @see <a href="http://fuse.sourceforge.net/helloworld.html">helloworld</a>
 * @since 31.05.15
 */
@Slf4j
public class HelloFuse extends HighLevelFuseFS<String> {
    
    public HelloFuse() {
        super("hello-fuse", "hello");
    }

    public static final String HELLO_PATH = "hello";
    public static final String HELLO_STR = "Hello World!";

      public @Override Attributes 
    getattr(String path) throws FuseFSError {
        log.info("getattr: {}", path);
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
                throw new FuseFSDoesntExistError();
        };
    }

      public @Override List<DirectoryEntry>
    readdir(String path, long offset) throws FuseFSError {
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
                throw new FuseFSDoesntExistError();
        };
    }

      public @Override OpenResponse<String>
    open(String path, FlagSet<LinuxOpenFlags> flags) throws FuseFSError {
        return switch (path) {
            case HELLO_PATH ->
                new OpenResponse<>(path, FlagSet.none());
                
            default ->
                throw new FuseFSDoesntExistError();
        };
    }

      public @Override void
    read(String path, long offset, int length, ByteBuffer buf) throws FuseFSError {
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
                throw new FuseFSDoesntExistError();
        };
    }
}
