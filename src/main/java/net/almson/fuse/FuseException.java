package net.almson.fuse;

import java.io.IOException;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.ClosedChannelException;
import jnr.constants.platform.linux.Errno;
import static jnr.constants.platform.linux.Errno.EINVAL;
import lombok.experimental.StandardException;

/**
 *
 * @author alex
 */
@StandardException
public class FuseException extends Exception {
      
      /** 
       * Converts a generic IOException to a more specific one.
       * 
       * @param e exception thrown during read or write of `/dev/fuse`
       * @return a more specific exception that inherits from FuseException
       * 
       * @implNote man fuse(4) says:
       * E2BIG  Returned from read(2) operations when the kernel's request
       *        is too large for the provided buffer and the request was
       *        FUSE_SETXATTR.
       * EINVAL Returned from write(2) if validation of the reply failed.
       *        Not all mistakes in replies will be caught by this
       *        validation.  However, basic mistakes, such as short
       *        replies or an incorrect unique value, are detected.
       * EIO    Returned from read(2) operations when the kernel's request
       *        is too large for the provided buffer.
       *
       *        Note: There are various ways in which incorrect use of
       *        these interfaces can cause operations on the provided
       *        filesystem's files and directories to fail with EIO.
       *        Among the possible incorrect uses are:
       *        *  changing mode & S_IFMT for an inode that has previously
       *           been reported to the kernel; or
       *        *  giving replies to the kernel that are shorter than what
       *           the kernel expected.
       * ENODEV Returned from read(2) and write(2) if the FUSE filesystem
       *        was unmounted.
       * EPERM  Returned from operations on a /dev/fuse file descriptor
       *        that has not been mounted.
       * 
       */
      static FuseException 
    of(IOException e) {
        if (e instanceof AsynchronousCloseException || e instanceof ClosedChannelException)
            return new FuseUnmountedException ("Filesystem been unmounted.", e);
        if (e.getMessage() == null)
            return new FuseException(e);
        
        return switch (e.getMessage()) {
            case "Argument list too long" // Errno.E2BIG // Hasn't been observed
                -> throw new AssertionError
                    ("The kernel's request is too large for the provided buffer and the request was FUSE_SETXATTR.", e);
            case "Invalid argument" // Errno.EINVAL
                -> new FuseException
                    ("Validation of the FUSE response failed.", e);
            case "Input/output error" // Errno.EIO // Hasn't been observed
                -> throw new AssertionError
                    ("The kernel's request is too large for the provided buffer.", e);
            case "Operation not permitted"
                -> new FuseException
                    ("Filesystem not been mounted.", e);
            case "No such device"
                -> new FuseUnmountedException
                    ("Filesystem been unmounted.", e);
            default 
                -> new FuseException
                    ("Unknown FUSE error.", e);
        };
    }
}
