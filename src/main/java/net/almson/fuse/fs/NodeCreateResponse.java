package net.almson.fuse.fs;

import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseProtocol.FileHandleFlag;
import net.almson.fuse.fs.NodeFileSystem.FileNode;

/**
 *
 * @author alex
 */
public record NodeCreateResponse<TFileNode, TFileHandle> (
    TFileNode        node
)
{
}
