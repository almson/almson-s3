package net.almson.fuse.examples;

import java.nio.ByteBuffer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.fs.PathFileSystem;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseFSDoesntExistError;
import net.almson.fuse.FuseFSError;
import net.almson.fuse.FuseProtocol.*;
import net.almson.fuse.fs.Attributes;
import net.almson.fuse.fs.CreateResponse;
import ru.serce.jnrfuse.struct.FileStat;

/**
 *
 * @author alex
 */
@Slf4j
@RequiredArgsConstructor
public class WriteOnlyFS extends PathFileSystem<String> {
    
    boolean created;
    
    
      public @Override String
    name() { return "dummy"; }
    
      public @Override String
    subtype() { return "write-only-fs"; }
    
      public @Override Attributes
    getattr(String path) throws FuseFSError {
        if (!created)
            throw new FuseFSDoesntExistError();
        else
            return new Attributes
                (0
                , 0, 0, 0
                , 0, 0, 0
                , FileStat.S_IFDIR | 0777
                , 0, 0
                , 0);
    }

      public @Override CreateResponse 
    create(String path) {
        return new CreateResponse
            (0
            , FlagSet.none() // FlagSet.of(OpenFlag.NOFLUSH)
            , new Attributes
                (0
                , 0, 0, 0
                , 0, 0, 0
                , FileStat.S_IFREG | 0777
                , 0, 0
                , 0));
    }
    
      public @Override void
    write(String path, ByteBuffer buf) {
        
    }
    
}
