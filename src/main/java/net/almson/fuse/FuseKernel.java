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
    static int FUSE_KERNEL_VERSION = 7;

    /** Minor version number of this interface. */
    static int FUSE_KERNEL_MINOR_VERSION = 31;

    /** The node ID of the root inode. */
    static int FUSE_ROOT_ID = 1;

    /* Make sure all structures are padded to 64bit boundary, so 32bit
       userspace works under 64bit kernels. */

    public record fuse_attr (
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

    public record fuse_kstatfs (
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

    public record fuse_file_lock (
        long    start,
        long    end,
        int     type,
        /** tgid. */
        int     pid
    )
    { }

    /**
     * Bitmasks for fuse_setattr_in.valid.
     */
    static int FATTR_MODE = 1 << 0;
    static int FATTR_UID = 1 << 1;
    static int FATTR_GID = 1 << 2;
    static int FATTR_SIZE = 1 << 3;
    static int FATTR_ATIME = 1 << 4;
    static int FATTR_MTIME = 1 << 5;
    static int FATTR_FH = 1 << 6;
    static int FATTR_ATIME_NOW = 1 << 7;
    static int FATTR_MTIME_NOW = 1 << 8;
    static int FATTR_LOCKOWNER = 1 << 9;
    static int FATTR_CTIME = 1 << 10;

    /**
     * Flags returned by the OPEN request.
     *
     * FOPEN_DIRECT_IO: bypass page cache for this open file
     * FOPEN_KEEP_CACHE: don't invalidate the data cache on open
     * FOPEN_NONSEEKABLE: the file is not seekable
     * FOPEN_CACHE_DIR: allow caching this directory
     * FOPEN_STREAM: the file is stream-like (no file position at all)
     * FOPEN_NOFLUSH: don't flush data cache on close (unless FUSE_WRITEBACK_CACHE)
     */
    static int FOPEN_DIRECT_IO = 1 << 0;
    static int FOPEN_KEEP_CACHE = 1 << 1;
    static int FOPEN_NONSEEKABLE = 1 << 2;
    static int FOPEN_CACHE_DIR = 1 << 3;
    static int FOPEN_STREAM = 1 << 4;
    static int FOPEN_NOFLUSH = 1 << 5;

    /**
     * INIT request/reply flags
     *
     * FUSE_ASYNC_READ: asynchronous read requests
     * FUSE_POSIX_LOCKS: remote locking for POSIX file locks
     * FUSE_FILE_OPS: kernel sends file handle for fstat, etc... (not yet supported)
     * FUSE_ATOMIC_O_TRUNC: handles the O_TRUNC open flag in the filesystem
     * FUSE_EXPORT_SUPPORT: filesystem handles lookups of "." and ".."
     * FUSE_BIG_WRITES: filesystem can handle write size larger than 4kB
     * FUSE_DONT_MASK: don't apply umask to file mode on create operations
     * FUSE_SPLICE_WRITE: kernel supports splice write on the device
     * FUSE_SPLICE_MOVE: kernel supports splice move on the device
     * FUSE_SPLICE_READ: kernel supports splice read on the device
     * FUSE_FLOCK_LOCKS: remote locking for BSD style file locks
     * FUSE_HAS_IOCTL_DIR: kernel supports ioctl on directories
     * FUSE_AUTO_INVAL_DATA: automatically invalidate cached pages
     * FUSE_DO_READDIRPLUS: do READDIRPLUS (READDIR+LOOKUP in one)
     * FUSE_READDIRPLUS_AUTO: adaptive readdirplus
     * FUSE_ASYNC_DIO: asynchronous direct I/O submission
     * FUSE_WRITEBACK_CACHE: use writeback cache for buffered writes
     * FUSE_NO_OPEN_SUPPORT: kernel supports zero-message opens
     * FUSE_PARALLEL_DIROPS: allow parallel lookups and readdir
     * FUSE_HANDLE_KILLPRIV: fs handles killing suid/sgid/cap on write/chown/trunc
     * FUSE_POSIX_ACL: filesystem supports posix acls
     * FUSE_ABORT_ERROR: reading the device after abort returns ECONNABORTED
     * FUSE_MAX_PAGES: init_out.max_pages contains the max number of req pages
     * FUSE_CACHE_SYMLINKS: cache READLINK responses
     * FUSE_NO_OPENDIR_SUPPORT: kernel supports zero-message opendir
     * FUSE_EXPLICIT_INVAL_DATA: only invalidate cached pages on explicit request
     */
    static int FUSE_ASYNC_READ = 1 << 0;
    static int FUSE_POSIX_LOCKS = 1 << 1;
    static int FUSE_FILE_OPS = 1 << 2;
    static int FUSE_ATOMIC_O_TRUNC = 1 << 3;
    static int FUSE_EXPORT_SUPPORT = 1 << 4;
    static int FUSE_BIG_WRITES = 1 << 5;
    static int FUSE_DONT_MASK = 1 << 6;
    static int FUSE_SPLICE_WRITE = 1 << 7;
    static int FUSE_SPLICE_MOVE = 1 << 8;
    static int FUSE_SPLICE_READ = 1 << 9;
    static int FUSE_FLOCK_LOCKS = 1 << 10;
    static int FUSE_HAS_IOCTL_DIR = 1 << 11;
    static int FUSE_AUTO_INVAL_DATA = 1 << 12;
    static int FUSE_DO_READDIRPLUS = 1 << 13;
    static int FUSE_READDIRPLUS_AUTO = 1 << 14;
    static int FUSE_ASYNC_DIO = 1 << 15;
    static int FUSE_WRITEBACK_CACHE = 1 << 16;
    static int FUSE_NO_OPEN_SUPPORT = 1 << 17;
    static int FUSE_PARALLEL_DIROPS = 1 << 18;
    static int FUSE_HANDLE_KILLPRIV = 1 << 19;
    static int FUSE_POSIX_ACL = 1 << 20;
    static int FUSE_ABORT_ERROR = 1 << 21;
    static int FUSE_MAX_PAGES = 1 << 22;
    static int FUSE_CACHE_SYMLINKS = 1 << 23;
    static int FUSE_NO_OPENDIR_SUPPORT = 1 << 24;
    static int FUSE_EXPLICIT_INVAL_DATA = 1 << 25;
    static int FUSE_MAP_ALIGNMENT = 1 << 26;
    static int FUSE_SUBMOUNTS = 1 << 27;
    static int FUSE_HANDLE_KILLPRIV_V2 = 1 << 28;
    static int FUSE_SETXATTR_EXT = 1 << 29;
    static int FUSE_INIT_EXT = 1 << 30;
    static int FUSE_INIT_RESERVED = 1 << 31;
    /* bits 32..63 get shifted down 32 bits into the flags2 field. */
    static long FUSE_SECURITY_CTX = 1L << 32;
    static long FUSE_HAS_INODE_DAX = 1L << 33;

    /**
     * CUSE INIT request/reply flags.
     *
     * CUSE_UNRESTRICTED_IOCTL:  use unrestricted ioctl
     */
    static int CUSE_UNRESTRICTED_IOCTL = 1 << 0;

    /**
     * Release flags.
     */
    static int FUSE_RELEASE_FLUSH = 1 << 0;
    static int FUSE_RELEASE_FLOCK_UNLOCK = 1 << 1;

    /**
     * Getattr flags.
     */
    static int FUSE_GETATTR_FH = 1 << 0;

    /**
     * Lock flags.
     */
    static int FUSE_LK_FLOCK = 1 << 0;

    /**
     * WRITE flags.
     *
     * FUSE_WRITE_CACHE: delayed write from page cache, file handle is guessed
     * FUSE_WRITE_LOCKOWNER: lock_owner field is valid
     * FUSE_WRITE_KILL_PRIV: kill suid and sgid bits
     */
    static int FUSE_WRITE_CACHE = 1 << 0;
    static int FUSE_WRITE_LOCKOWNER = 1 << 1;
    static int FUSE_WRITE_KILL_PRIV = 1 << 2;

    /**
     * Read flags.
     */
    static int FUSE_READ_LOCKOWNER = 1 << 1;

    /**
     * Ioctl flags
     *
     * FUSE_IOCTL_COMPAT: 32bit compat ioctl on 64bit machine
     * FUSE_IOCTL_UNRESTRICTED: not restricted to well-formed ioctls, retry allowed
     * FUSE_IOCTL_RETRY: retry with new iovecs
     * FUSE_IOCTL_32BIT: 32bit ioctl
     * FUSE_IOCTL_DIR: is a directory
     * FUSE_IOCTL_COMPAT_X32: x32 compat ioctl on 64bit machine (64bit time_t)
     *
     * FUSE_IOCTL_MAX_IOV: maximum of in_iovecs + out_iovecs
     */
    static int FUSE_IOCTL_COMPAT = 1 << 0;
    static int FUSE_IOCTL_UNRESTRICTED = 1 << 1;
    static int FUSE_IOCTL_RETRY = 1 << 2;
    static int FUSE_IOCTL_32BIT = 1 << 3;
    static int FUSE_IOCTL_DIR = 1 << 4;
    static int FUSE_IOCTL_COMPAT_X32 = 1 << 5;

    static int FUSE_IOCTL_MAX_IOV = 256;

    /**
     * Poll flags
     *
     * FUSE_POLL_SCHEDULE_NOTIFY: request poll notify
     */
    static int FUSE_POLL_SCHEDULE_NOTIFY = 1 << 0;

    /**
     * Fsync flags
     *
     * FUSE_FSYNC_FDATASYNC: Sync data only, not metadata
     */
    static int FUSE_FSYNC_FDATASYNC = 1 << 0;

    enum Opcode {
        FUSE_LOOKUP(1),
        /** no reply. */
        FUSE_FORGET(2),
        FUSE_GETATTR(3),
        FUSE_SETATTR(4),
        FUSE_READLINK(5),
        FUSE_SYMLINK(6),
        FUSE_MKNOD(8),
        FUSE_MKDIR(9),
        FUSE_UNLINK(10),
        FUSE_RMDIR(11),
        FUSE_RENAME(12),
        FUSE_LINK(13),
        FUSE_OPEN(14),
        FUSE_READ(15),
        FUSE_WRITE(16),
        FUSE_STATFS(17),
        FUSE_RELEASE(18),
        FUSE_FSYNC(20),
        FUSE_SETXATTR(21),
        FUSE_GETXATTR(22),
        FUSE_LISTXATTR(23),
        FUSE_REMOVEXATTR(24),
        FUSE_FLUSH(25),
        FUSE_INIT(26),
        FUSE_OPENDIR(27),
        FUSE_READDIR(28),
        FUSE_RELEASEDIR(29),
        FUSE_FSYNCDIR(30),
        FUSE_GETLK(31),
        FUSE_SETLK(32),
        FUSE_SETLKW(33),
        FUSE_ACCESS(34),
        FUSE_CREATE(35),
        FUSE_INTERRUPT(36),
        FUSE_BMAP(37),
        FUSE_DESTROY(38),
        FUSE_IOCTL(39),
        FUSE_POLL(40),
        FUSE_NOTIFY_REPLY(41),
        FUSE_BATCH_FORGET(42),
        FUSE_FALLOCATE(43),
        FUSE_READDIRPLUS(44),
        FUSE_RENAME2(45),
        FUSE_LSEEK(46),
        FUSE_COPY_FILE_RANGE(47),
        /**
         * CUSE specific operations.
         */
        CUSE_INIT(4096);

        final int value;

        Opcode(int value) {
            this.value = value;
        }
    };

    enum fuse_notify_code {
        FUSE_NOTIFY_POLL   (1),
        FUSE_NOTIFY_INVAL_INODE (2),
        FUSE_NOTIFY_INVAL_ENTRY (3),
        FUSE_NOTIFY_STORE (4),
        FUSE_NOTIFY_RETRIEVE (5),
        FUSE_NOTIFY_DELETE (6),
        FUSE_NOTIFY_CODE_MAX (Integer.MAX_VALUE);

        final int value;

        fuse_notify_code(int value) {
            this.value = value;
        }
    };

    /* The read buffer is required to be at least 8k, but may be much larger. */
    static int FUSE_MIN_READ_BUFFER = 8192;

    static int FUSE_COMPAT_ENTRY_OUT_SIZE = 120;

    public record fuse_entry_out (
        /** Inode ID. */
        long    nodeid,       
        long    generation,    /* Inode generation: nodeid:gen must
                           be unique for the fs's lifetime. */
        /** Cache timeout for the name. */
        long    entry_valid,   
        /** Cache timeout for the attributes. */
        long    attr_valid,   
        int     entry_valid_nsec,
        int     attr_valid_nsec,
        fuse_attr attr
    )
    { }

    public record fuse_forget_in (
        long    nlookup
    )
    { }

    public record fuse_forget_one (
        long    nodeid,
        long    nlookup
    )
    { }

    public record fuse_batch_forget_in (
        int     count,
        int     dummy
    )
    { }

    public record fuse_getattr_in (
        int     getattr_flags,
        int     dummy,
        long    fh
    )
    { }

    static int FUSE_COMPAT_ATTR_OUT_SIZE = 96;

    public record fuse_attr_out (
        long    attr_valid,	/* Cache timeout for the attributes. */
        int     attr_valid_nsec,
        int     dummy,
        fuse_attr attr
    )
    { }

    static int FUSE_COMPAT_MKNOD_IN_SIZE = 8;

    public record fuse_mknod_in (
        int     mode,
        int     rdev,
        int     umask,
        int     padding
    )
    { }

    public record fuse_mkdir_in (
        int     mode,
        int     umask
    )
    { }

    public record fuse_rename_in (
        long    newdir
    )
    { }

    public record fuse_rename2_in (
        long    newdir,
        int     flags,
        int     padding
    )
    { }

    public record fuse_link_in (
        long    oldnodeid
    )
    { }

    public record fuse_setattr_in (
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

    public record fuse_open_in (
        int     flags,
        int     unused
    )
    { }

    public record fuse_create_in (
        int     flags,
        int     mode,
        int     umask,
        int     padding
    )
    { }

    public record fuse_open_out (
        long    fh,
        int     open_flags,
        int     padding
    )
    { }

    public record fuse_release_in (
        long    fh,
        int     flags,
        int     release_flags,
        long    lock_owner
    )
    { }

    public record fuse_flush_in (
        long    fh,
        int     unused,
        int     padding,
        long    lock_owner
    )
    { }

    public record fuse_read_in (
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

    public record fuse_write_in (
        long    fh,
        long    offset,
        int     size,
        int     write_flags,
        long    lock_owner,
        int     flags,
        int     padding
    )
    { }

    public record fuse_write_out (
        int     size,
        int     padding
    )
    { }

    static int FUSE_COMPAT_STATFS_SIZE = 48;

    public record fuse_statfs_out (
        fuse_kstatfs st
    )
    { }

    public record fuse_fsync_in (
        long    fh,
        int     fsync_flags,
        int     padding
    )
    { }

    public record fuse_setxattr_in (
        int     size,
        int     flags
    )
    { }

    public record fuse_getxattr_in (
        int     size,
        int     padding
    )
    { }

    public record fuse_getxattr_out (
        int     size,
        int     padding
    )
    { }

    public record fuse_lk_in (
        long    fh,
        long    owner,
        fuse_file_lock lk,
        int     lk_flags,
        int     padding
    )
    { }

    public record fuse_lk_out (
        fuse_file_lock lk
    )
    { }

    public record fuse_access_in (
        int     mask,
        int     padding
    )
    { }

    public record fuse_init_in (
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

    public record fuse_init_out (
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

    public record cuse_init_in (
        int     major,
        int     minor,
        int     unused,
        int     flags
    )
    { }

    public record cuse_init_out (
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

    public record fuse_interrupt_in (
        long    unique
    )
    { }

    public record fuse_bmap_in (
        long    block,
        int     blocksize,
        int     padding
    )
    { }

    public record fuse_bmap_out (
        long    block
    )
    { }

    public record fuse_ioctl_in (
        long    fh,
        int     flags,
        int     cmd,
        long    arg,
        int     in_size,
        int     out_size
    )
    { }

    public record fuse_ioctl_iovec (
        long    base,
        long    len
    )
    { }

    public record fuse_ioctl_out (
        int     result,
        int     flags,
        int     in_iovs,
        int     out_iovs
    )
    { }

    public record fuse_poll_in (
        long    fh,
        long    kh,
        int     flags,
        int     events
    )
    { }

    public record fuse_poll_out (
        int     revents,
        int     padding
    )
    { }

    public record fuse_notify_poll_wakeup_out (
        long    kh
    )
    { }

    public record fuse_fallocate_in (
        long    fh,
        long    offset,
        long    length,
        int     mode,
        int     padding
    )
    { }

    public record fuse_in_header (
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

    public record fuse_out_header (
        int     len,
        int     error,
        long    unique
    )
    { }

    public record fuse_dirent (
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

    public record fuse_direntplus (
        fuse_entry_out entry_out,
        fuse_dirent dirent
    )
    { }

//    #define FUSE_NAME_OFFSET_DIRENTPLUS \
//        offsetof(struct fuse_direntplus, dirent.name)
//    #define FUSE_DIRENTPLUS_SIZE(d) \
//        FUSE_DIRENT_ALIGN(FUSE_NAME_OFFSET_DIRENTPLUS + (d)->dirent.namelen)

    public record fuse_notify_inval_inode_out (
        long    ino,
        long    off,
        long    len
    )
    { }

    public record fuse_notify_inval_entry_out (
        long    parent,
        int     namelen,
        int     padding
    )
    { }

    public record fuse_notify_delete_out (
        long    parent,
        long    child,
        int     namelen,
        int     padding
    )
    { }

    public record fuse_notify_store_out (
        long    nodeid,
        long    offset,
        int     size,
        int     padding
    )
    { }

    public record fuse_notify_retrieve_out (
        long    notify_unique,
        long    nodeid,
        long    offset,
        int     size,
        int     padding
    )
    { }

    /* Matches the size of fuse_write_in. */
    public record fuse_notify_retrieve_in (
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

    public record fuse_lseek_in (
        long    fh,
        long    offset,
        int     whence,
        int     padding
    )
    { }

    public record fuse_lseek_out (
        long    offset
    )
    { }

    public record fuse_copy_file_range_in (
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