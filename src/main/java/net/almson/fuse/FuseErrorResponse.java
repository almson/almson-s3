package net.almson.fuse;

import jnr.constants.platform.Errno;

/**
 * This class implements a flow-control mechanism for signaling
 * that a method wishes to return an error response to FUSE.
 * Use nested subclasses to return common error responses.
 * 
 * @implNote This class does not record a stack trace,
 * and has much better performance than usual exceptions.
 * 
 * @author alex
 */
public class FuseErrorResponse extends Throwable {
    
    /**
     * A generic FUSE error response.
     * 
     * @param error the negative, platform-specific {@code errno} to include in the FUSE response
     */
    public FuseErrorResponse(int error) {
        this.error = error;
    }
    
    final int error;

    public @Override Throwable fillInStackTrace() { return this; }

    /**
     *
     * @author alex
     */
    public static class DoesntExist extends FuseErrorResponse {

        public DoesntExist() {
            super(-Errno.ENOENT.value());
        }
    }

    /**
     *
     * @author alex
     */
    public static class NotImplemented extends FuseErrorResponse {

        public NotImplemented() {
            super(-Errno.ENOSYS.value());
        }
    }
}
