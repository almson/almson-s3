package net.almson.fuse.highlevel;

import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseProtocol.FileHandleFlag;

/**
 *
 * @author alex
 */
public record OpenResponse<TFileHandle> (
    TFileHandle fileHandle,
    FlagSet<FileHandleFlag> flags
) 
{
}
