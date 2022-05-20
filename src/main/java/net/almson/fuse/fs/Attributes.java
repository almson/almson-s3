package net.almson.fuse.fs;

import lombok.experimental.PackagePrivate;
import net.almson.util.Time;

/**
 *
 * @author alex
 */
public record Attributes (
    /**
     * File size.
     * This field gives the size of the file (if it is a regular
     * file or a symbolic link) in bytes.  The size of a symbolic
     * link is the length of the pathname it contains, without a
     * terminating null byte.
     */
    long    size,
    /**
     * Last access timestamp (atime).
     * 
     * This is the file's last access timestamp.  It is changed
     * by file accesses, for example, by execve(2), mknod(2),
     * pipe(2), utime(2), and read(2) (of more than zero bytes).
     * Other interfaces, such as mmap(2), may or may not update
     * the atime timestamp
     * 
     * <p> Some filesystem types allow mounting in such a way that
     * file and/or directory accesses do not cause an update of
     * the atime timestamp.  (See noatime, nodiratime, and
     * relatime in mount(8), and related information in
     * mount(2).)  In addition, the atime timestamp is not
     * updated if a file is opened with the O_NOATIME flag; see
     * open(2).
     */
    long    atime,
    /**
     * Last modification timestamp (mtime).
     * 
     * This is the file's last modification timestamp.  It is
     * changed by file modifications, for example, by mknod(2),
     * truncate(2), utime(2), and write(2) (of more than zero
     * bytes).  Moreover, the mtime timestamp of a directory is
     * changed by the creation or deletion of files in that
     * directory.  The mtime timestamp is not changed for changes
     * in owner, group, hard link count, or mode.
     */
    long    mtime,
    /**
     * Last status change timestamp (ctime).
     * 
     * This is the file's last status change timestamp.  It is
     * changed by writing or by setting inode information (i.e.,
     * owner, group, link count, mode, etc.).
     */
    long    ctime,
    int     atimensec,
    int     mtimensec,
    int     ctimensec,
    /** File type and mode. */
    int     mode,
    /**
     * User ID.
     * This field records the user ID of the owner of the file.
     * For newly created files, the file user ID is the effective
     * user ID of the creating process.  The user ID of a file
     * can be changed using chown(2).
     */
    int     uid,
    /**
     * Group ID.
     * The inode records the ID of the group owner of the file.
     * For newly created files, the file group ID is either the
     * group ID of the parent directory or the effective group ID
     * of the creating process, depending on whether or not the
     * set-group-ID bit is set on the parent directory (see
     * below).  The group ID of a file can be changed using
     * chown(2).
     */
    int     gid,
    int     flags    
)
{
    @PackagePrivate static Attributes NULL 
        = new Attributes 
            (0, 0, 0, 0, 0
            , 0, 0, 0, 0, 0, 0);
    
    public Attributes(
            long    size,
            Time    atime,
            Time    mtime,
            Time    ctime,
            /** File type and mode. */
            int     mode,
            int     uid,
            int     gid,
            int     flags) {
        
        this (size
            , atime.toSecondsInt()
            , mtime.toSecondsInt()
            , ctime.toSecondsInt()
            , (int)(atime.toNanos() % 1_000_000_000)
            , (int)(mtime.toNanos() % 1_000_000_000)
            , (int)(ctime.toNanos() % 1_000_000_000)
            , mode
            , uid, gid
            , flags);
    }
    public Attributes(
            /** File type and mode. */
            int     mode) {
        
        this (0
            , 0, 0, 0
            , 0, 0, 0
            , mode
            , 0, 0, 0);
    }
};