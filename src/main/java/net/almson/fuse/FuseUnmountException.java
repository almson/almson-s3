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
public class FuseUnmountException extends FuseException {
    
      static FuseUnmountException 
    of(IOException e) {
        return switch (e.getMessage()) {
            default
                -> new FuseUnmountException
                    ("Failed to close `/dev/fuse`", e);
        };
    }
    
      static FuseUnmountException 
    ofErrno(Errno value) {
        return new FuseUnmountException("Unmount failed " + value.name() + ": " + value);
    }
    
      static FuseUnmountException 
    ofLastError(LastError value) {
        return new FuseUnmountException("Unmount failed " + value.name() + ": " + value);
    }
    
}
