package net.almson.fuse;

import jnr.constants.platform.Errno;

/**
 *
 * @author alex
 */
public class FuseFSDoesntExistError extends FuseFSError {
    public FuseFSDoesntExistError() { super (-Errno.ENOENT.value()); }
}
