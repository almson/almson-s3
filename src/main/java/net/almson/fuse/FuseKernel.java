package net.almson.fuse;

import java.util.EnumSet;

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
        /** Bypass page cache for this open file. (FOPEN_DIRECT_IO) */
        DIRECT_IO (1 << 0),
        /** Don't invalidate the data cache on open. (FOPEN_KEEP_CACHE) */
        KEEP_CACHE (1 << 1),
        /** The file is not seekable. (FOPEN_NONSEEKABLE) */
        NONSEEKABLE (1 << 2),
        /** Allow caching this directory. (FOPEN_CACHE_DIR) */
        CACHE_DIR (1 << 3),
        /** The file is stream-like (no file position at all). (FOPEN_STREAM) */
        STREAM (1 << 4),
        /** Don't flush data cache on close (unless {@link InitFlags#WRITEBACK_CACHE}). (FOPEN_NOFLUSH) */
        NOFLUSH (1 << 5);

        OpenFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * INIT request/reply flags.
     */
    public enum InitFlags {
        /** Asynchronous read requests. (FUSE_ASYNC_READ) */
        ASYNC_READ (1 << 0),
        /** Remote locking for POSIX file locks. (FUSE_POSIX_LOCKS) */
        POSIX_LOCKS (1 << 1),
        /** Kernel sends file handle for fstat, etc. (FUSE_FILE_OPS) */
        FILE_OPS (1 << 2),
        /** Handles the O_TRUNC open flag in the filesystem. (FUSE_ATOMIC_O_TRUNC) */
        ATOMIC_O_TRUNC (1 << 3),
        /** Filesystem handles lookups of "." and "..". (FUSE_EXPORT_SUPPORT) */
        EXPORT_SUPPORT (1 << 4),
        /** Filesystem can handle write size larger than 4kB. (FUSE_BIG_WRITES) */
        BIG_WRITES (1 << 5),
        /** Don't apply umask to file mode on create operations. (FUSE_DONT_MASK) */
        DONT_MASK (1 << 6),
        /** Kernel supports splice write on the device. (FUSE_SPLICE_WRITE) */
        SPLICE_WRITE (1 << 7),
        /** Kernel supports splice move on the device. (FUSE_SPLICE_MOVE) */
        SPLICE_MOVE (1 << 8),
        /** Kernel supports splice read on the device. (FUSE_SPLICE_READ) */
        SPLICE_READ (1 << 9),
        /** Remote locking for BSD style file locks. (FUSE_FLOCK_LOCKS) */
        FLOCK_LOCKS (1 << 10),
        /** Kernel supports ioctl on directories. (FUSE_HAS_IOCTL_DIR) */
        HAS_IOCTL_DIR (1 << 11),
        /** Automatically invalidate cached pages. (FUSE_AUTO_INVAL_DATA) */
        AUTO_INVAL_DATA (1 << 12),
        /** Do READDIRPLUS (READDIR+LOOKUP in one). (FUSE_DO_READDIRPLUS) */
        DO_READDIRPLUS (1 << 13),
        /** Adaptive readdirplus. (FUSE_READDIRPLUS_AUTO) */
        READDIRPLUS_AUTO (1 << 14),
        /** Asynchronous direct I/O submission. (FUSE_ASYNC_DIO) */
        ASYNC_DIO (1 << 15),
        /** Use writeback cache for buffered writes. (FUSE_WRITEBACK_CACHE) */
        WRITEBACK_CACHE (1 << 16),
        /** Kernel supports zero-message opens. (FUSE_NO_OPEN_SUPPORT) */
        NO_OPEN_SUPPORT (1 << 17),
        /** Allow parallel lookups and readdir. (FUSE_PARALLEL_DIROPS) */
        PARALLEL_DIROPS (1 << 18),
        /** Fs handles killing suid/sgid/cap on write/chown/trunc. (FUSE_HANDLE_KILLPRIV) */
        HANDLE_KILLPRIV (1 << 19),
        /** Filesystem supports posix acls. (FUSE_POSIX_ACL) */
        POSIX_ACL (1 << 20),
        /** Reading the device after abort returns ECONNABORTED. (FUSE_ABORT_ERROR) */
        ABORT_ERROR (1 << 21),
        /** Init_out.max_pages contains the max number of req pages. (FUSE_MAX_PAGES) */
        MAX_PAGES (1 << 22),
        /** Cache {@link Opcode#READLINK} responses. (FUSE_CACHE_SYMLINKS) */
        CACHE_SYMLINKS (1 << 23),
        /** Kernel supports zero-message opendir. (FUSE_NO_OPENDIR_SUPPORT) */
        NO_OPENDIR_SUPPORT (1 << 24),
        /** Only invalidate cached pages on explicit request. (FUSE_EXPLICIT_INVAL_DATA) */
        EXPLICIT_INVAL_DATA (1 << 25),
        /** (FUSE_MAP_ALIGNMENT) */
        MAP_ALIGNMENT (1 << 26),
        /** (FUSE_SUBMOUNTS) */
        SUBMOUNTS (1 << 27),
        /** (FUSE_HANDLE_KILLPRIV_V2) */
        HANDLE_KILLPRIV_V2 (1 << 28),
        /** (FUSE_SETXATTR_EXT) */
        SETXATTR_EXT (1 << 29),
        /** (FUSE_INIT_EXT) */
        INIT_EXT (1 << 30),
        /** (FUSE_INIT_RESERVED) */
        INIT_RESERVED (1 << 31),
        // bits 32..63 get shifted down 32 bits into the flags2 field.
        /** (FUSE_SECURITY_CTX) */
        SECURITY_CTX (1L << 32),
        /** (FUSE_HAS_INODE_DAX) */
        HAS_INODE_DAX (1L << 33);

        InitFlags(long value) { this.value = value; }
        final long value;
    }

    /**
     * CUSE_INIT request/reply flags.
     */
    public enum CuseInitFlags {
        /** Use unrestricted ioctl. (CUSE_UNRESTRICTED_IOCTL) */
        UNRESTRICTED_IOCTL (1 << 0);

        CuseInitFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * RELEASE flags.
     */
    public enum ReleaseFlags {
        /** (FUSE_RELEASE_FLUSH) */
        FLUSH (1 << 0),
        /** (FUSE_RELEASE_FLOCK_UNLOCK) */
        FLOCK_UNLOCK (1 << 1);

        ReleaseFlags(int value) { this.value = value; }
        final int value;
    }

    /**
     * GETATTR flags.
     */
    public enum GetattrFlags {
        /** Use {@link GetattrIn#fh} instead of {@link InHeader#nodeid}. */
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
        /**
         * Directly following the header is a filename to be looked
         * up in the directory indicated by {@link InHeader#nodeid}.
         * 
         * <p> The combination of nodeid and generation must be unique
         * for the filesystem's lifetime.
         * 
         * <p> The interpretation of timeouts and attr is as for {@link #GETATTR}.
         * 
         * @see EntryOut
         */
        LOOKUP(1),
        /** no reply. */
        FORGET(2),
        /**
         * The requested operation is to compute the attributes to be
         * returned by stat(2) and similar operations for the given
         * filesystem object.  The object for which the attributes
         * should be computed is indicated either by header->nodeid
         * or, if GetattrFlags.FH is set, by the file handle fh.
         * The latter case of operation is analogous to fstat(2).
         * 
         * <p> For performance reasons, these attributes may be cached in
         * the kernel for a specified duration of time.  While the
         * cache timeout has not been exceeded, the attributes will
         * be served from the cache and will not cause additional
         * Opcode.GETATTR requests.
         * 
         * <p> The computed attributes and the requested cache timeout
         * should then be returned in {@link AttrOut}.
         * 
         * @see GetattrIn
         * @see AttrOut
         */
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
        /** 
         * The requested operation is to open the node indicated by
         * {@link InHeader#nodeid}.
         * The exact semantics of what this means
         * will depend on the filesystem being implemented.  However,
         * at the very least the filesystem should validate that the
         * requested flags are valid for the indicated resource and
         * then send a {@link OpenOut} reply.
         * 
         * <p> The fh field is an opaque identifier that the kernel will
         * use to refer to this resource.  The {@link OpenOut#open_flags} field is a
         * bit mask of any number of the flags that indicate
         * properties of this file handle to the kernel.
         * 
         * @see OpenIn
         * @see OpenOut
         */
        OPEN(14),
        READ(15),
        WRITE(16),
        /**
         * This operation implements statfs(2) for this filesystem.
         * There is no input data associated with this request.
         * 
         * <p> For the interpretation of these fields, see statfs(2).
         * 
         * @see StatfsOut
         */
        STATFS(17),
        /**
         * This the converse of {@link #OPEN}.
         * The daemon may now free any resources
         * associated with the file handle {@link ReleaseIn#fh} as the kernel will no
         * longer refer to it.  There is no reply data associated
         * with this request, but a reply still needs to be issued
         * once the request has been completely processed.
         * 
         * @see ReleaseIn
         */
        RELEASE(18),
        FSYNC(20),
        SETXATTR(21),
        GETXATTR(22),
        LISTXATTR(23),
        REMOVEXATTR(24),
        /** 
         * The requested action is to flush any pending changes to
         * the indicated file handle.  No reply data is expected.
         * However, an empty reply message still needs to be issued
         * once the flush operation is complete.
         * 
         * @see FlushIn
         */
        FLUSH(25),
        /**
         * This is the first request sent by the kernel to the daemon.
         * It is used to negotiate the protocol version and
         * other filesystem parameters.  Note that the protocol
         * version may affect the layout of any structure in the
         * protocol (including this structure).  The daemon must thus
         * remember the negotiated version and flags for each
         * session.
         * 
         * <p> If the major version supported by the kernel is larger
         * than that supported by the daemon, the reply shall consist
         * of only uint32_t major (following the usual header),
         * indicating the largest major version supported by the
         * daemon.  The kernel will then issue a new INIT
         * request conforming to the older version.  In the reverse
         * case, the daemon should quietly fall back to the kernel's
         * major version.
         * 
         * <p> The negotiated minor version is considered to be the
         * minimum of the minor versions provided by the daemon and
         * the kernel and both parties should use the protocol
         * corresponding to said minor version.
         * 
         * @see InitIn
         * @see InitOut
         */
        INIT(26),
        /** @see #OPEN */
        OPENDIR(27),
        READDIR(28),
        /**
         * This the converse of {@link #OPENDIR}.
         * The daemon may now free any resources
         * associated with the file handle {@link ReleaseIn#fh} as the kernel will no
         * longer refer to it.  There is no reply data associated
         * with this request, but a reply still needs to be issued
         * once the request has been completely processed.
         * 
         * @see ReleaseIn
         */
        RELEASEDIR(29),
        FSYNCDIR(30),
        GETLK(31),
        SETLK(32),
        SETLKW(33),
        /**
         * If the default_permissions mount options is not used, this
         * request may be used for permissions checking.
         * No reply data is expected, but errors may be indicated as usual by
         * setting the error field in the reply header (in particular, 
         * access denied errors may be indicated by returning -EACCES).
         * 
         * @see AccessIn
         */
        ACCESS(34),
        CREATE(35),
        /**
         * The requested action is to cancel the pending operation
         * indicated by {@link InterruptIn#unique}.
         * This request requires no response.
         * However, receipt of this message does not by itself cancel
         * the indicated operation.  The kernel will still expect a
         * reply to said operation (e.g., an EINTR error or a short
         * read).  At most one {@code INTERRUPT} request will be issued
         * for a given operation.  After issuing said operation, the
         * kernel will wait uninterruptibly for completion of the
         * indicated request.
         * 
         * @see InterruptIn
         */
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
        /** Set only if GetattrFlags.FH. */
        long    fh
    )
    { }

    static int FUSE_COMPAT_ATTR_OUT_SIZE = 96;

    public record AttrOut (
        /** Cache timeout for the attributes. */
        long    attr_valid,
        int     attr_valid_nsec,
        int     dummy,
        Attr    attr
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
        /** Opaque identifier that the kernel will use to refer to this resource. */
        long    fh,
        /** Bit mask of any number of the flags that indicate properties of this file handle to the kernel. */
        int     open_flags,
//        EnumSet<OpenFlags> open_flags,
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
    
    /** Init request. */
    public record InitIn ( // struct fuse_init_in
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

    /** Init response. */
    public record InitOut ( // struct fuse_init_out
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

    /**
     * Every message that is read by the daemon begins with this header.
     */
    public record InHeader ( // struct fuse_in_header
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

    /**
     * All replies must start with this header.
     */
    public record OutHeader ( // struct fuse_out_header
        /** Total length of data written to the file descriptor. */
        int     len,
        /** Any error that occurred (0 if none). */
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