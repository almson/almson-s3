package net.almson.fuse;

import java.io.IOException;
import jnr.constants.platform.Errno;
import jnr.constants.platform.LastError;
import lombok.experimental.StandardException;

/**
 * Thrown in case filesystem could not be mounted.
 * 
 * @author alex
 */
@StandardException
public class FuseMountException extends FuseException {
    
      static FuseMountException 
    of(IOException e) {
        return switch (e.getMessage()) {
            case "No such file or directory" // Errno.ENOENT
                -> new FuseMountException
                    ("Device `/dev/fuse` not found, try `modprobe fuse` first", e);
            default
                -> new FuseMountException
                    ("Failed to open `/dev/fuse`", e);
        };
    }
    
      static FuseMountException 
    ofErrno(Errno value) {
        return new FuseMountException("Mount failed " + value.name() + ": " + value);
    }
    
      static FuseMountException 
    ofLastError(LastError value) {
        return new FuseMountException("Mount failed " + value.name() + ": " + value);
    }
    
}
