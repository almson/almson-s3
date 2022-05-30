package net.almson.fuse.fs;

import net.almson.fuse.fs.NodeFileSystem.Node;

/**
 *
 * @author alex
 */
public record NodeDirectoryEntry(
    Node    node,
    long    next_off
)
{ }
