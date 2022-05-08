package net.almson.fuse;

/**
 * Converted from libfuse fuse_kernel.h
 * 
 * @author alex
 */
public final class FuseKernel {
    /*
     * Version negotiation:
     *
     * Both the kernel and userspace send the version they support in the
     * INIT request and reply respectively.
     *
     * If the major versions match then both shall use the smallest
     * of the two minor versions for communication.
     *
     * If the kernel supports a larger major version, then userspace shall
     * reply with the major version it supports, ignore the rest of the
     * INIT message and expect a new INIT message from the kernel with a
     * matching major version.
     *
     * If the library supports a larger major version, then it shall fall
     * back to the major protocol version sent by the kernel for
     * communication and reply with that major version (and an arbitrary
     * supported minor version).
     */

    /** Version number of this interface. */
    static int KERNEL_VERSION = 7;

    /** Minor version number of this interface. */
    static int KERNEL_MINOR_VERSION = 31;

    /** The node ID of the root inode. */
    static int ROOT_ID = 1;

    /* Make sure all structures are padded to 64bit boundary, so 32bit
       userspace works under 64bit kernels. */

    public record Attr (
        long    ino,
        long    size,
        long    blocks,
        long    atime,
        long    mtime,
        long    ctime,
        int     atimensec,
        int     mtimensec,
        int     ctimensec,
        int     mode,
        int     nlink,
        int     uid,
        int     gid,
        int     rdev,
        int     blksize,
        int     padding
    )
    { }

    public record Kstatfs (
        long    blocks,
        long    bfree,
        long    bavail,
        long    files,
        long    ffree,
        int     bsize,
        int     namelen,
        int     frsize,
        int     padding
//        int     spare[6];
    )
    { }

    public record FileLock (
        long    start,
        long    end,
        int     type,
        /** tgid. */
        int     pid
    )
    { }

    /**
     * Bitmasks for SetattrIn.valid.
     */
    public enum AttrFlags {
        MODE (1 << 0),
        UID (1 << 1),
        GID (1 << 2),
        SIZE (1 << 3),
        ATIME (1 << 4),
        MTIME (1 << 5),
        FH (1 << 6),
        ATIME_NOW (1 << 7),
        MTIME_NOW (1 << 8),
        LOCKOWNER (1 << 9),
        CTIME (1 << 10);

        AttrFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * Flags returned by the OPEN request.
     */
    public enum OpenFlags {
        /** Bypass page cache for this open file. */
        DIRECT_IO (1 << 0),
        /** Don't invalidate the data cache on open. */
        KEEP_CACHE (1 << 1),
        /** The file is not seekable. */
        NONSEEKABLE (1 << 2),
        /** Allow caching this directory. */
        CACHE_DIR (1 << 3),
        /** The file is stream-like (no file position at all). */
        STREAM (1 << 4),
        /** Don't flush data cache on close (unless FUSE_WRITEBACK_CACHE). */
        NOFLUSH (1 << 5);

        OpenFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * INIT request/reply flags.
     */
    public enum InitFlags {
        /** Asynchronous read requests. */
        ASYNC_READ (1 << 0),
        /** Remote locking for POSIX file locks. */
        POSIX_LOCKS (1 << 1),
        /** Kernel sends file handle for fstat, etc. */
        FILE_OPS (1 << 2),
        /** Handles the O_TRUNC open flag in the filesystem. */
        ATOMIC_O_TRUNC (1 << 3),
        /** Filesystem handles lookups of "." and "..". */
        EXPORT_SUPPORT (1 << 4),
        /** Filesystem can handle write size larger than 4kB. */
        BIG_WRITES (1 << 5),
        /** Don't apply umask to file mode on create operations. */
        DONT_MASK (1 << 6),
        /** Kernel supports splice write on the device. */
        SPLICE_WRITE (1 << 7),
        /** Kernel supports splice move on the device. */
        SPLICE_MOVE (1 << 8),
        /** Kernel supports splice read on the device. */
        SPLICE_READ (1 << 9),
        /** Remote locking for BSD style file locks. */
        FLOCK_LOCKS (1 << 10),
        /** Kernel supports ioctl on directories. */
        HAS_IOCTL_DIR (1 << 11),
        /** Automatically invalidate cached pages. */
        AUTO_INVAL_DATA (1 << 12),
        /** Do READDIRPLUS (READDIR+LOOKUP in one). */
        DO_READDIRPLUS (1 << 13),
        /** Adaptive readdirplus. */
        READDIRPLUS_AUTO (1 << 14),
        /** Asynchronous direct I/O submission. */
        ASYNC_DIO (1 << 15),
        /** Use writeback cache for buffered writes. */
        WRITEBACK_CACHE (1 << 16),
        /** Kernel supports zero-message opens. */
        NO_OPEN_SUPPORT (1 << 17),
        /** Allow parallel lookups and readdir. */
        PARALLEL_DIROPS (1 << 18),
        /** Fs handles killing suid/sgid/cap on write/chown/trunc. */
        HANDLE_KILLPRIV (1 << 19),
        /** Filesystem supports posix acls. */
        POSIX_ACL (1 << 20),
        /** Reading the device after abort returns ECONNABORTED. */
        ABORT_ERROR (1 << 21),
        /** Init_out.max_pages contains the max number of req pages. */
        MAX_PAGES (1 << 22),
        /** Cache READLINK responses. */
        CACHE_SYMLINKS (1 << 23),
        /** Kernel supports zero-message opendir. */
        NO_OPENDIR_SUPPORT (1 << 24),
        /** Only invalidate cached pages on explicit request. */
        EXPLICIT_INVAL_DATA (1 << 25),
        MAP_ALIGNMENT (1 << 26),
        SUBMOUNTS (1 << 27),
        HANDLE_KILLPRIV_V2 (1 << 28),
        SETXATTR_EXT (1 << 29),
        INIT_EXT (1 << 30),
        INIT_RESERVED (1 << 31),
        // bits 32..63 get shifted down 32 bits into the flags2 field.
        SECURITY_CTX (1L << 32),
        HAS_INODE_DAX (1L << 33);

        InitFlags(long value) { this.value = value; }
        final long value;
    }

    /**
     * CUSE_INIT request/reply flags.
     */
    public enum CuseInitFlags {
        /** Use unrestricted ioctl. */
        UNRESTRICTED_IOCTL (1 << 0);

        CuseInitFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * RELEASE flags.
     */
    public enum ReleaseFlags {
        FLUSH (1 << 0),
        FLOCK_UNLOCK (1 << 1);

        ReleaseFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * GETATTR flags.
     */
    public enum GetattrFlags {
        FH (1 << 0);

        GetattrFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * LOCK flags.
     */
    public enum LockFlags {
        FLOCK (1 << 0);

        LockFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * WRITE flags.
     */
    public enum WriteFlags {
        /** FUSE_WRITE_CACHE: delayed write from page cache, file handle is guessed. */
        CACHE (1 << 0),
        /** FUSE_WRITE_LOCKOWNER: lock_owner field is valid. */
        LOCKOWNER (1 << 1),
        /** FUSE_WRITE_KILL_PRIV: kill suid and sgid bits. */
        KILL_PRIV (1 << 2);

        WriteFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * READ flags.
     */
    public enum ReadFlags {
        LOCKOWNER (1 << 1);

        ReadFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * IOCTL flags.
     */
    public enum IoctlFlags {
        /** 32bit compat ioctl on 64bit machine. */
        COMPAT (1 << 0),
        /** Not restricted to well-formed ioctls, retry allowed. */
        UNRESTRICTED (1 << 1),
        /** Retry with new iovecs. */
        RETRY (1 << 2),
        /** 32bit ioctl. */
        _32BIT (1 << 3),
        /** Is a directory. */
        DIR (1 << 4),
        /** x32 compat ioctl on 64bit machine (64bit time_t). */
        COMPAT_X32 (1 << 5),
        /** Maximum of in_iovecs + out_iovecs. */
        MAX_IOV (256);

        IoctlFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * POLL flags.
     */
    public enum PollFlags {
        /** Request poll notify. */
        SCHEDULE_NOTIFY (1 << 0);

        PollFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * FSYNC flags.
     */
    public enum FsyncFlags {
        /** Sync data only, not metadata. */
        FUSE_FSYNC_FDATASYNC (1 << 0);

        FsyncFlags(int value) { this.value = value; }
        final int value; 
    }

    enum Opcode {
        LOOKUP(1),
        /** no reply. */
        FORGET(2),
        GETATTR(3),
        SETATTR(4),
        READLINK(5),
        SYMLINK(6),
        MKNOD(8),
        MKDIR(9),
        UNLINK(10),
        RMDIR(11),
        RENAME(12),
        LINK(13),
        OPEN(14),
        READ(15),
        WRITE(16),
        STATFS(17),
        RELEASE(18),
        FSYNC(20),
        SETXATTR(21),
        GETXATTR(22),
        LISTXATTR(23),
        REMOVEXATTR(24),
        FLUSH(25),
        INIT(26),
        OPENDIR(27),
        READDIR(28),
        RELEASEDIR(29),
        FSYNCDIR(30),
        GETLK(31),
        SETLK(32),
        SETLKW(33),
        ACCESS(34),
        CREATE(35),
        INTERRUPT(36),
        BMAP(37),
        DESTROY(38),
        IOCTL(39),
        POLL(40),
        NOTIFY_REPLY(41),
        BATCH_FORGET(42),
        FALLOCATE(43),
        READDIRPLUS(44),
        RENAME2(45),
        LSEEK(46),
        COPY_FILE_RANGE(47),
        /**
         * CUSE specific operations.
         */
        CUSE_INIT(4096);

        Opcode(int value) { this.value = value; }
        final int value;
    };

    enum NotifyCode {
        POLL   (1),
        INVAL_INODE (2),
        INVAL_ENTRY (3),
        STORE (4),
        RETRIEVE (5),
        DELETE (6),
        CODE_MAX (Integer.MAX_VALUE);

        NotifyCode(int value) { this.value = value; }
        final int value;
    };

    /* The read buffer is required to be at least 8k, but may be much larger. */
    static int FUSE_MIN_READ_BUFFER = 8192;

    static int FUSE_COMPAT_ENTRY_OUT_SIZE = 120;

    public record EntryOut (
        /** Inode ID. */
        long    nodeid,
        /** Inode generation: nodeid:gen must be unique for the fs's lifetime. */
        long    generation,
        /** Cache timeout for the name. */
        long    entry_valid,   
        /** Cache timeout for the attributes. */
        long    attr_valid,   
        int     entry_valid_nsec,
        int     attr_valid_nsec,
        Attr attr
    )
    { }

    public record ForgetIn (
        long    nlookup
    )
    { }

    public record ForgetOne (
        long    nodeid,
        long    nlookup
    )
    { }

    public record BatchForgetIn (
        int     count,
        int     dummy
    )
    { }

    public record GetattrIn (
        int     getattr_flags,
        int     dummy,
        long    fh
    )
    { }

    static int FUSE_COMPAT_ATTR_OUT_SIZE = 96;

    public record AttrOut (
        long    attr_valid,	/* Cache timeout for the attributes. */
        int     attr_valid_nsec,
        int     dummy,
        Attr attr
    )
    { }

    static int FUSE_COMPAT_MKNOD_IN_SIZE = 8;

    public record MknodIn (
        int     mode,
        int     rdev,
        int     umask,
        int     padding
    )
    { }

    public record MkdirIn (
        int     mode,
        int     umask
    )
    { }

    public record RenameIn (
        long    newdir
    )
    { }

    public record Rename2In (
        long    newdir,
        int     flags,
        int     padding
    )
    { }

    public record LinkIn (
        long    oldnodeid
    )
    { }

    public record SetattrIn (
        int     valid,
        int     padding,
        long    fh,
        long    size,
        long    lock_owner,
        long    atime,
        long    mtime,
        long    ctime,
        int     atimensec,
        int     mtimensec,
        int     ctimensec,
        int     mode,
        int     unused4,
        int     uid,
        int     gid,
        int     unused5
    )
    { }

    public record OpenIn (
        int     flags,
        int     unused
    )
    { }

    public record CreateIn (
        int     flags,
        int     mode,
        int     umask,
        int     padding
    )
    { }

    public record OpenOut (
        long    fh,
        int     open_flags,
        int     padding
    )
    { }

    public record ReleaseIn (
        long    fh,
        int     flags,
//        EnumSet<ReleaseFlags>     flags,
        int     release_flags,
        long    lock_owner
    )
    { }

    public record FlushIn (
        long    fh,
        int     unused,
        int     padding,
        long    lock_owner
    )
    { }

    public record ReadIn (
        long    fh,
        long    offset,
        int     size,
        int     read_flags,
        long    lock_owner,
        int     flags,
        int     padding
    )
    { }

    static int FUSE_COMPAT_WRITE_IN_SIZE = 24;

    public record WriteIn (
        long    fh,
        long    offset,
        int     size,
        int     write_flags,
        long    lock_owner,
        int     flags,
        int     padding
    )
    { }

    public record WriteOut (
        int     size,
        int     padding
    )
    { }

    static int FUSE_COMPAT_STATFS_SIZE = 48;

    public record StatfsOut (
        Kstatfs st
    )
    { }

    public record FsyncIn (
        long    fh,
        int     fsync_flags,
        int     padding
    )
    { }

    public record SetxattrIn (
        int     size,
        int     flags
    )
    { }

    public record GetxattrIn (
        int     size,
        int     padding
    )
    { }

    public record GetxattrOut (
        int     size,
        int     padding
    )
    { }

    public record LkIn (
        long    fh,
        long    owner,
        FileLock lk,
        int     lk_flags,
        int     padding
    )
    { }

    public record LkOut (
        FileLock lk
    )
    { }

    public record AccessIn (
        int     mask,
        int     padding
    )
    { }

    public record InitIn (
        int     major,
        int     minor,
        int     max_readahead,
        int     flags,
        int     flags2
//        int     unused[11]
    )
    { }

    static int FUSE_COMPAT_INIT_OUT_SIZE = 8;
    static int FUSE_COMPAT_22_INIT_OUT_SIZE = 24;

    public record InitOut (
        int     major,
        int     minor,
        int     max_readahead,
        int     flags,
        short   max_background,
        short   congestion_threshold,
        int     max_write,
        int     time_gran,
        short   max_pages,
        short   map_alignment,
        int     flags2
//        int     unused[7]
    )
    { }

    static int CUSE_INIT_INFO_MAX = 4096;

    public record CuseInitIn (
        int     major,
        int     minor,
        int     unused,
        int     flags
    )
    { }

    public record CuseInitOut (
        int     major,
        int     minor,
        int     unused,
        int     flags,
        int     max_read,
        int     max_write,
        /** chardev major. */
        int     dev_major,
        /** chardev minor. */
        int     dev_minor
//        int     spare[10]
    )
    { }

    public record InterruptIn (
        long    unique
    )
    { }

    public record BmapIn (
        long    block,
        int     blocksize,
        int     padding
    )
    { }

    public record BmapOut (
        long    block
    )
    { }

    public record IoctlIn (
        long    fh,
        int     flags,
        int     cmd,
        long    arg,
        int     in_size,
        int     out_size
    )
    { }

    public record IoctlIovec (
        long    base,
        long    len
    )
    { }

    public record IoctlOut (
        int     result,
        int     flags,
        int     in_iovs,
        int     out_iovs
    )
    { }

    public record PollIn (
        long    fh,
        long    kh,
        int     flags,
        int     events
    )
    { }

    public record PollOut (
        int     revents,
        int     padding
    )
    { }

    public record NotifyPollWakeupOut (
        long    kh
    )
    { }

    public record FallocateIn (
        long    fh,
        long    offset,
        long    length,
        int     mode,
        int     padding
    )
    { }

    public record InHeader (
        /** Total length of the data, including this header. */
        int     len,
        /** The kind of operation (see below). */
        int     opcode,
        /** A unique identifier for this request. */
        long    unique,
        /** ID of the filesystem object being operated on. */
        long    nodeid,
        /** UID of the requesting process. */
        int     uid,
        /** GID of the requesting process. */
        int     gid,
        /** PID of the requesting process. */
        int     pid,
        int     padding
    )
    { }

    public record OutHeader (
        int     len,
        int     error,
        long    unique
    )
    { }

    public record Dirent (
        long    ino,
        long    off,
        int     namelen,
        int     type,
        byte[]  name
    )
    { }

//    #define FUSE_NAME_OFFSET offsetof(struct fuse_dirent, name)
//    #define FUSE_DIRENT_ALIGN(x) \
//        (((x) + sizeof(long) - 1) & ~(sizeof(long) - 1))
//    #define FUSE_DIRENT_SIZE(d) \
//        FUSE_DIRENT_ALIGN(FUSE_NAME_OFFSET + (d)->namelen)

    public record Direntplus (
        EntryOut entry_out,
        Dirent dirent
    )
    { }

//    #define FUSE_NAME_OFFSET_DIRENTPLUS \
//        offsetof(struct fuse_direntplus, dirent.name)
//    #define FUSE_DIRENTPLUS_SIZE(d) \
//        FUSE_DIRENT_ALIGN(FUSE_NAME_OFFSET_DIRENTPLUS + (d)->dirent.namelen)

    public record NotifyInvalInodeOut (
        long    ino,
        long    off,
        long    len
    )
    { }

    public record NotifyInvalEntryOut (
        long    parent,
        int     namelen,
        int     padding
    )
    { }

    public record NotifyDeleteOut (
        long    parent,
        long    child,
        int     namelen,
        int     padding
    )
    { }

    public record NotifyStoreOut (
        long    nodeid,
        long    offset,
        int     size,
        int     padding
    )
    { }

    public record NotifyRetrieveOut (
        long    notify_unique,
        long    nodeid,
        long    offset,
        int     size,
        int     padding
    )
    { }

    /* Matches the size of WriteIn. */
    public record NotifyRetrieveIn (
        long    dummy1,
        long    offset,
        int     size,
        int     dummy2,
        long    dummy3,
        long    dummy4
    )
    { }

//    /* Device ioctls: */
//    #define FUSE_DEV_IOC_CLONE	_IOR(229, 0, uint32_t)

    public record LseekIn (
        long    fh,
        long    offset,
        int     whence,
        int     padding
    )
    { }

    public record LseekOut (
        long    offset
    )
    { }

    public record CopyFileRangeIn (
        long    fh_in,
        long    off_in,
        long    nodeid_out,
        long    fh_out,
        long    off_out,
        long    len,
        long    flags
    )
    { }
}