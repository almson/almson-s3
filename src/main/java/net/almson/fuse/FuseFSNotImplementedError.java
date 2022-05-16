package net.almson.fuse;

import jnr.constants.platform.Errno;

/**
 *
 * @author alex
 */
public class FuseFSNotImplementedError extends FuseFSError {
    public FuseFSNotImplementedError() { super (-Errno.ENOSYS.value()); }
}
