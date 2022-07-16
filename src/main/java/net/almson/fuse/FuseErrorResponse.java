package net.almson.fuse;

import jnr.constants.platform.Errno;

/**
 * This class implements a flow-control mechanism for signaling
 * that a method wishes to return an error response to FUSE.
 * Use nested subclasses to return common error responses.
 * 
 * @implNote This class does not record a stack trace,
 * and has much better performance than usual exceptions.
 * Testing shows that throwing and catching it takes 10ns,
 * compared to over 5000ns for a regular exception.
 * 
 * @author alex
 */
public class FuseErrorResponse extends RuntimeException {
    
//    /**
//     * A generic FUSE error response.
//     * 
//     * @param error the negative, platform-specific {@code errno} to include in the FUSE response
//     */
//    public FuseErrorResponse(int error) {
//        this.error = Errno.valueOf(-error);
//    }
    
    public FuseErrorResponse(Errno error) {
        this.error = error;
    }
    
    final Errno error;

    public @Override Throwable fillInStackTrace() { return this; }

    public static class DoesntExist extends FuseErrorResponse {
        public DoesntExist() {
            super(Errno.ENOENT);
        }
    }

    public static class Exists extends FuseErrorResponse {
        public Exists() {
            super(Errno.EEXIST);
        }
    }

    public static class NotImplemented extends FuseErrorResponse {
        public NotImplemented() {
            super(Errno.ENOSYS);
        }
    }

    public static class IO extends FuseErrorResponse {
        public IO() {
            super(Errno.EIO);
        }
    }
    
    public static class IsDirectory extends FuseErrorResponse {
        public IsDirectory() {
            super(Errno.EISDIR);
        }
    }
    
    public static class IsNotDirectory extends FuseErrorResponse {
        public IsNotDirectory() {
            super(Errno.ENOTDIR);
        }
    }
    
    public static class OutOfRange extends FuseErrorResponse {
        public OutOfRange() { 
            super(Errno.E2BIG);
        }
    }
    
    public static class DirIsNotEmpty extends FuseErrorResponse {
        public DirIsNotEmpty() {
            super(Errno.ENOTEMPTY);
        }
    }
}
