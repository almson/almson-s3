package net.almson.fuse.highlevel;

import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseProtocol.OpenFlag;

/**
 *
 * @author alex
 */
public record CreateResponse (
    /** Opaque identifier that the kernel will use to refer to this resource. */
    long    fh,
    /** Bit mask of any number of the flags that indicate properties of this file handle to the kernel. */
    FlagSet<OpenFlag> open_flags,
    Attributes    attr
)
{
}
