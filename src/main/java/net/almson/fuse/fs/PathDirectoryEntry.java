package net.almson.fuse.fs;

/**
 *
 * @author alex
 */
public record PathDirectoryEntry(
    String      name,
    long        next_off,
    Attributes  attr
)
{ }
