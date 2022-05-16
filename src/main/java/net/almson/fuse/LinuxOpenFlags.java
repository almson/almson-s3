package net.almson.fuse;

/**
 *
 * @author alex
 */
public enum LinuxOpenFlags {
//    O_RDONLY,   // 00000000
    O_WRONLY,   // 00000001
    O_RDWR,     // 00000002
    RESERVED1,  // 00000004
    RESERVED2,  // 00000010
    RESERVED3,  // 00000020
    RESERVED4,  // 00000040
    O_CREAT,    // 00000100	/* not fcntl */
    O_EXCL,     // 00000200	/* not fcntl */
    O_NOCTTY,   // 00000400	/* not fcntl */
    O_TRUNC,    // 00001000	/* not fcntl */
    O_APPEND,   // 00002000
    O_NONBLOCK, // 00004000
    /** Used to be O_SYNC. */
    O_DSYNC,    // 00010000
    /** fcntl, for BSD compatibility. */
    FASYNC,     // 00020000
    /** Direct disk access hint. */
    O_DIRECT,   // 00040000
    O_LARGEFILE,// 00100000
    /** Must be a directory. */
    O_DIRECTORY,// 00200000
    /** Don't follow links. */
    O_NOFOLLOW, // 00400000
    O_NOATIME,  // 01000000
    /** Set close_on_exec. */
    O_CLOEXEC,  // 02000000
    /**
     * NOTE: Always also set O_DSYNC if using O_SYNC.
     */
    O_SYNC,     // 04000000
    /**
     * Obtain a file descriptor for the file, but do not open the file for reading or writing.
     * Permission checks for the file itself are skipped when the file is opened 
     * (but permission to access the directory that contains it is still needed), 
     * and permissions are checked when the descriptor is used later on.
     * 
     * <p> For example, such descriptors can be used with the fexecve function (see Executing a File).
     */
    O_PATH,     // 010000000
    O_TMPFILE   // 020000000
    ;
//    boolean isReadOnly() { return 
}
