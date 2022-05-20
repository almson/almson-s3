package net.almson.fuse.fs;

/**
 *
 * @author alex
 */
public record DirectoryEntry(
    String      name,
    long        next_off,
    Attributes  attr
)
{ }
