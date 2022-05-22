package net.almson.fuse.examples;

import java.nio.ByteBuffer;
import jnr.posix.FileStat;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.fs.PathFileSystem;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseErrorResponse;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.PosixModeBits;
import net.almson.fuse.fs.Attributes;
import net.almson.fuse.fs.CreateResponse;
import net.almson.util.Time;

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
    getattr(String path) throws FuseErrorResponse {
        if (!created)
            throw new FuseErrorResponse.DoesntExist();
        else
            return new Attributes
                (0
                , Time.ZERO, Time.ZERO, Time.ZERO
                , FileStat.S_IFDIR | 0777
                , 0, 0
                , 0);
    }

      public @Override CreateResponse 
    create(String path, FlagSet<LinuxOpenFlags> flags, FlagSet<PosixModeBits> mode) {
        return new CreateResponse
            (0
            , FlagSet.none() // FlagSet.of(OpenFlag.NOFLUSH)
            , new Attributes
                (0
                , Time.ZERO, Time.ZERO, Time.ZERO
                , FileStat.S_IFREG | 0777
                , 0, 0
                , 0));
    }
    
      public @Override void
    write(String path, long offset, int length, ByteBuffer buf) {
        
    }
    
}
