package net.almson.fuse.fs;

import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseProtocol.FileHandleFlag;

/**
 *
 * @author alex
 */
public record CreateResponse<TFileHandle> (
    /** Opaque identifier that the kernel will use to refer to this resource. */
    TFileHandle   fileHandle,
    /** Bit mask of any number of the flags that indicate properties of this file handle to the kernel. */
    FlagSet<FileHandleFlag> fileHandleFlags,
    Attributes    attr
)
{
}
