package net.almson.fuse;

/**
 * This class implements a flow-control mechanism for signaling
 * that a method wishes to return an error response to FUSE.
 * 
 * @implNote This class does not record a stack trace,
 * and has much better performance than usual exceptions.
 * 
 * @author alex
 */
public class FuseFSError extends Throwable {
    
    /**
     * A generic FUSE error response.
     * 
     * @param error the negative, platform-specific {@code errno} to include in the FUSE response
     */
    public FuseFSError(int error) {
        this.error = error;
    }
    
    final int error;

    public @Override Throwable fillInStackTrace() { return this; }
}
