package net.almson.fuse;

import lombok.experimental.StandardException;

/**
 * The filesystem has been unmounted.
 * 
 * @author alex
 */
@StandardException
public class FuseUnmountedException extends FuseException {
}
