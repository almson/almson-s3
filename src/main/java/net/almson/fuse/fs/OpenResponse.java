package net.almson.fuse.fs;

import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseProtocol.FileHandleFlag;

/**
 *
 * @author alex
 */
public record OpenResponse<THandle> (
    THandle handle,
    FlagSet<FileHandleFlag> flags
) 
{
}
