package net.almson.fuse;

import java.nio.file.attribute.PosixFileAttributes;
import lombok.Getter;
import lombok.experimental.Accessors;
import net.almson.util.Lazy;

/**
 *
 * @author alex
 */
public enum PosixModeBits {
    /** Others have execute permission. */
    S_IXOTH, // 00001
    /** Others have write permission. */
    S_IWOTH, // 00002
    /** Others have read permission. */
    S_IROTH, // 00004

    /** Group has execute permission. */
    S_IXGRP, // 00010
    /** Group has write permission. */
    S_IWGRP, // 00020
    /** Group has read permission. */
    S_IRGRP, // 00040

    /** Owner has execute permission. */
    S_IXUSR, // 00100
    /** Owner has write permission. */
    S_IWUSR, // 00200
    /** Owner has read permission. */
    S_IRUSR, // 00400
    
    /** 
     * Sticky bit.
     * 
     * The sticky bit (S_ISVTX) on a directory means that a file in that
     * directory can be renamed or deleted only by the owner of the
     * file, by the owner of the directory, and by a privileged process.
     */
    S_ISVTX, // 01000
    /** 
     * Set-Group-ID bit (see below).
     * 
     * The set-group-ID bit (S_ISGID) has several special uses.  For a
     * directory, it indicates that BSD semantics are to be used for
     * that directory: files created there inherit their group ID from
     * the directory, not from the effective group ID of the creating
     * process, and directories created there will also get the S_ISGID
     * bit set.  For an executable file, the set-group-ID bit causes the
     * effective group ID of a process that executes the file to change
     * as described in execve(2).  For a file that does not have the
     * group execution bit (S_IXGRP) set, the set-group-ID bit indicates
     * mandatory file/record locking.
     */
    S_ISGID, // 02000
    /** 
     * Set-User-ID bit. See execve(2).
     */
    S_ISUID, // 04000

    /** Is FIFO. */
    S_IFIFO, // 0010000
    /** Is character device. */
    S_IFCHR, // 0020000
    /** Is directory. */
    S_IFDIR, // 0040000
    /** Is regular file. */
    S_IFREG, // 0100000
    ;
    
    // These are lazy because otherwise class initialization throws "Recursive update".
    
    /** Is block device. */
    @Getter(lazy = true) @Accessors(fluent = true)
    private static final FlagSet<PosixModeBits> S_IFBLK = FlagSet.of(S_IFDIR, S_IFCHR); // 0060000
    /** Is symbolic link. */
    @Getter(lazy = true) @Accessors(fluent = true)
    private static final FlagSet<PosixModeBits> S_IFLNK = FlagSet.of(S_IFREG, S_IFCHR); // 0120000
    /** Is socket. */
    @Getter(lazy = true) @Accessors(fluent = true)
    private static final FlagSet<PosixModeBits> S_IFSOCK = FlagSet.of(S_IFREG, S_IFDIR); // 0140000
       
    public static FlagSet<PosixModeBits> of(PosixFileAttributes attr) {
        var r = new FlagSet(PosixModeBits.class);
        
        if (attr.isRegularFile())
            r.add(S_IFREG);
        else if (attr.isDirectory())
            r.add(S_IFDIR);
        else if (attr.isSymbolicLink())
            r.add(S_IFLNK);
        else
            throw new IllegalArgumentException("Must be one of regular, directory, or symlink");
        
        for (var perm : attr.permissions())
            r.add(switch (perm) {
                case OTHERS_EXECUTE -> S_IXOTH;
                case OTHERS_WRITE -> S_IWOTH;
                case OTHERS_READ -> S_IROTH;
                case GROUP_EXECUTE -> S_IXGRP;
                case GROUP_WRITE -> S_IWGRP;
                case GROUP_READ -> S_IRGRP;
                case OWNER_EXECUTE -> S_IXUSR;
                case OWNER_WRITE -> S_IWUSR;
                case OWNER_READ -> S_IRUSR;
            });
        
        return r;
    }
}
