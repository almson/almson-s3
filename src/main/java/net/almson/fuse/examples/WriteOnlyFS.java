package net.almson.fuse.examples;

import java.nio.ByteBuffer;
import net.almson.fuse.highlevel.HighLevelFuseFS;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseFSDoesntExistError;
import net.almson.fuse.FuseFSError;
import net.almson.fuse.FuseProtocol.*;
import net.almson.fuse.highlevel.Attributes;
import net.almson.fuse.highlevel.CreateResponse;
import ru.serce.jnrfuse.struct.FileStat;

/**
 *
 * @author alex
 */
public class WriteOnlyFS extends HighLevelFuseFS {
    
    public WriteOnlyFS (String fsName, String fsSubtype) {
        super(fsName, fsSubtype);
    }
    
    boolean created;
    
      protected @Override Attributes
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

      protected @Override CreateResponse 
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
    
      protected @Override void
    write(String path, long fileHandle, ByteBuffer buf) {
        
    }
    
}
