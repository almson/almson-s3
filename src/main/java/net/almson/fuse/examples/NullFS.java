package net.almson.fuse.examples;

import java.nio.ByteBuffer;
import java.time.Instant;
import jnr.posix.FileStat;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.fs.PathFileSystem;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseErrorResponse;
import net.almson.fuse.FuseProtocol.SetattrValidFlag;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.fs.Attributes;
import net.almson.fuse.fs.OpenResponse;
import net.almson.util.Time;

/**
 *
 * @author alex
 */
@Slf4j
@RequiredArgsConstructor
public class NullFS extends PathFileSystem<String, String> {
    
    static final Attributes ROOT_ATTR 
        = new Attributes
            (0
            , Instant.EPOCH, Instant.EPOCH, Instant.EPOCH
            , FileStat.S_IFDIR | 0777
            , 0, 0
            , 0);
    
    static final Attributes FILE_ATTR 
        = new Attributes
            (Long.MAX_VALUE
            , Instant.EPOCH, Instant.EPOCH, Instant.EPOCH
            , FileStat.S_IFREG | 0644
            , 0, 0
            , 0);
    
    
      public @Override String
    name() { return "nothing"; }
    
      public @Override String
    subtype() { return "nullfs"; }
    
      public @Override Attributes
    getattr(String path) throws FuseErrorResponse {
        if (path .equals (""))
            return ROOT_ATTR;
        else
            return FILE_ATTR;
    }
    
      public @Override Attributes 
    setattr(String path, Attributes attr, FlagSet<SetattrValidFlag> valid) throws FuseErrorResponse {
        return FILE_ATTR;
    }
    
      protected @Override OpenResponse<String> 
    open(String path, FlagSet<LinuxOpenFlags> flags) throws FuseErrorResponse { 
        return new OpenResponse<>(path, FlagSet.none());
    }
    
      public @Override void
    read(String path, long offset, int length, ByteBuffer buf) {
        buf.position(buf.position() + length);
    }
    
      public @Override void
    write(String path, long offset, int length, ByteBuffer buf) {
        buf.position(buf.limit());
    }
    
      protected @Override OpenResponse<String> 
    opendir(String path, FlagSet<LinuxOpenFlags> flags) throws FuseErrorResponse { 
        throw new FuseErrorResponse.NotImplemented(); // ok to throw since readdir throws too
    }
}
