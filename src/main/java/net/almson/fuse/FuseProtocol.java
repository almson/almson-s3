package net.almson.fuse;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import jnr.constants.platform.Errno;
import lombok.Data;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import lombok.experimental.Tolerate;
import static net.almson.util.LoopUtils.range;
import static net.almson.util.MathUtils.roundUp;

/**
 * The FUSE protocol data structures.
 * Assembled from {@code linux/fuse.h}, {@code libfuse/fuse_kernel.h}, {@code go-fuse}, and other sources.
 * 
 * <p> The best documentation is the Linux kernel git commit messages and the source code.
 * Use {@code git blame} on the Linux {@code fuse.h} (as well as the {@code libfuse fuse_kernel.h})
 * to find relevant commits.
 * I've assembled links to some of the features in the file {@code PROTOCOL CHANELOG.md}.
 * Be careful that a lot of the information online is specific to {@code libfuse}.
 * 
 * @see <a href="https://man.archlinux.org/man/core/man-pages/fuse.4.en">fuse(4) man page</a>
 * @see <a href="https://docs.kernel.org/filesystems/fuse.html">docs.kernel.org FUSE</a>
 * @see <a href="https://docs.kernel.org/filesystems/fuse.html">docs.kernel.org FUSE I/O Modes</a>
 * @see <a href="https://github.com/torvalds/linux/blob/master/include/uapi/linux/fuse.h">Linux fuse.h</a>
 * @see <a href="https://github.com/libfuse/libfuse/blob/master/include/fuse_kernel.h">libfuse fuse_kernel.</a>
 * @see <a href="https://man.archlinux.org/man/core/util-linux/mount.8.en">mount(8) options.</a>
 * @see <a href="http://ptspts.blogspot.com/2009/11/fuse-protocol-tutorial-for-linux-26.html">Yet another unfinished FUSE doc 1</a>
 * @see <a href="https://duckduckgo.com/?t=ffab&q=fuse+wire+protocol&ia=web">Some useful notes and links</a>
 * @author alex
 */
public final class FuseProtocol {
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
    public static int VERSION = 7;

    /** Minor version number of this interface. */
    public static int MINOR_VERSION = 45;

    /** The node ID of the root inode. */
    public static long ROOT_NODEID = 1;
    public static long UNKNOWN_NODEID = 0;
    
    static final Charset FILENAME_CHARSET = Charset.forName(System.getProperty("sun.jnu.encoding"));
    
    interface Response {
        int responseSize();
        void write(ByteBuffer buffer);
        
        static Response EMPTY = new Response() {
            public @Override int responseSize() { return 0; }
            public @Override void write(ByteBuffer buffer) { }
        };
    }

    /**
     * Metadata describing an inode.
     * 
     * @see <a href="https://man.archlinux.org/man/core/man-pages/inode.7.en">INODE(7)</a>
     * 
     * @param ino Inode number.
     *            Each file in a filesystem has a unique inode number.
     *            Inode numbers are guaranteed to be unique only within a
     *            filesystem (i.e., the same inode numbers may be used by
     *            different filesystems, which is the reason that hard links
     *            may not cross filesystem boundaries).  This field contains
     *            the file's inode number.
     */
    public record Attr (
        /**
         * How does javadoc work for Records? Omg, wtf!
         */
        long    ino,
        /**
         * File size.
         * This field gives the size of the file (if it is a regular
         * file or a symbolic link) in bytes.  The size of a symbolic
         * link is the length of the pathname it contains, without a
         * terminating null byte.
         */
        long    size,
        /**
         * Number of blocks allocated to the file
         * This field indicates the number of blocks allocated to the
         * file, 512-byte units, (This may be smaller than
         * st_size/512 when the file has holes.)
         * <p> The POSIX.1 standard notes that the unit for the st_blocks
         * member of the stat structure is not defined by the
         * standard.  On many  implementations it is 512 bytes; on a
         * few systems, a different unit is used, such as 1024.
         * Furthermore, the unit may differ on a per-filesystem
         * basis.
         */
        long    blocks,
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
         * Link count.
         * This field contains the number of hard links to the file.
         * Additional links to an existing file are created using
         * link(2).
         */
        int     nlink,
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
        /** 
         * Device represented by this inode.
         * If this file (inode) represents a device, then the inode
         * records the major and minor ID of that device.
         */
        int     rdev,
        /**
         * Preferred block size for I/O.
         * This field gives the "preferred" blocksize for efficient
         * filesystem I/O.  (Writing to a file in smaller chunks may
         * cause an inefficient read-modify-rewrite.)
         */
        int     blksize,
        int     flags
    ) implements Response
    {
        static final int SIZE = 6*8 + 10*4; // 88
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(ino);
            buf.putLong(size);
            buf.putLong(blocks);
            buf.putLong(atime);
            buf.putLong(mtime);
            buf.putLong(ctime);
            buf.putInt(atimensec);
            buf.putInt(mtimensec);
            buf.putInt(ctimensec);
            buf.putInt(mode);
            buf.putInt(nlink);
            buf.putInt(uid);
            buf.putInt(gid);
            buf.putInt(rdev);
            buf.putInt(blksize);
            buf.putInt(flags);
        }
    }

    public record Kstatfs (
        long    blocks,
        long    bfree,
        long    bavail,
        long    files,
        long    ffree,
        int     bsize,
        int     namelen,
        int     frsize
//        int     padding,
//        int     spare[6],
    )
    {
        public final static Kstatfs ZERO = new Kstatfs(0, 0, 0, 0, 0, 0, 0, 0);
        
        final static int SIZE = 80;
        public void write (ByteBuffer buf) {
            buf.putLong(blocks);
            buf.putLong(bfree);
            buf.putLong(bavail);
            buf.putLong(files);
            buf.putLong(ffree);
            buf.putInt(bsize);
            buf.putInt(namelen);
            buf.putInt(frsize);
            buf.putInt(0);
            buf.putLong(0);
            buf.putLong(0);
            buf.putLong(0);
        }
    }

    public record FileLock (
        long    start,
        long    end,
        int     type,
        /** tgid. */
        int     pid
    )
    {
        FileLock(ByteBuffer buf) {
            this (buf.getLong(), buf.getLong(), buf.getInt(), buf.getInt());
            assert buf.remaining() == 0;
        }
        final static int SIZE = 16;
        public void write (ByteBuffer buf) {
            buf.putLong(start);
            buf.putLong(end);
            buf.putInt(type);
            buf.putInt(pid);
        }
    }

    /**
     * Indicates which fields of {@link SetattrIn} are valid.
     * Used by {@link SetattrIn#valid}.
     */
    public enum SetattrValidFlag {
        MODE, // 0
        UID, // 1
        GID, // 2
        SIZE, // 3
        ATIME, // 4
        MTIME, // 5
        FH, // 6
        ATIME_NOW, // 7
        MTIME_NOW, // 8
        LOCKOWNER, // 9
        CTIME; // 10
    }

    /**
     * Indicates properties of a file handle.
     * Used by {@link OpenOut#fileHandleFlags}.
     */
    public enum FileHandleFlag {
        /** Bypass page cache for this open file. (FOPEN_DIRECT_IO) */
        DIRECT_IO, // 0
        /** Don't invalidate the data cache on open. (FOPEN_KEEP_CACHE) */
        KEEP_CACHE, // 1
        /** The file is not seekable. (FOPEN_NONSEEKABLE) */
        NONSEEKABLE, // 2
        /** Allow caching this directory. (FOPEN_CACHE_DIR) */
        CACHE_DIR, // 3
        /** The file is stream-like (no file position at all). (FOPEN_STREAM) */
        STREAM, // 4
        /** Don't flush data cache on close (unless {@link InitFlags#WRITEBACK_CACHE}). (FOPEN_NOFLUSH) */
        NOFLUSH; // 5
    }

    /**
     * Indicates features supported by the kernel and the filesystem module.
     * Used in {@link InitIn#flags} and {@link InitOut#flags}.
     */
    public enum InitFlag {
        /** Asynchronous read requests. (FUSE_ASYNC_READ) */
        ASYNC_READ, // 0
        /** Remote locking for POSIX file locks. (FUSE_POSIX_LOCKS) */
        POSIX_LOCKS, // 1
        /** Kernel sends file handle for fstat, etc. (FUSE_FILE_OPS) */
        FILE_OPS, // 2
        /** Handles the O_TRUNC open flag in the filesystem. (FUSE_ATOMIC_O_TRUNC) */
        ATOMIC_O_TRUNC, // 3
        /** Filesystem handles lookups of "." and "..". (FUSE_EXPORT_SUPPORT) */
        EXPORT_SUPPORT, // 4
        /** Filesystem can handle write size larger than 4kB. (FUSE_BIG_WRITES) */
        BIG_WRITES, // 5
        /** Don't apply umask to file mode on create operations. (FUSE_DONT_MASK) */
        DONT_MASK, // 6
        /** Kernel supports splice write on the device. (FUSE_SPLICE_WRITE) */
        SPLICE_WRITE, // 7
        /** Kernel supports splice move on the device. (FUSE_SPLICE_MOVE) */
        SPLICE_MOVE, // 8
        /** Kernel supports splice read on the device. (FUSE_SPLICE_READ) */
        SPLICE_READ, // 9
        /** Remote locking for BSD style file locks. (FUSE_FLOCK_LOCKS) */
        FLOCK_LOCKS, // 10
        /** Kernel supports ioctl on directories. (FUSE_HAS_IOCTL_DIR) */
        HAS_IOCTL_DIR, // 11
        /** Automatically invalidate cached pages. (FUSE_AUTO_INVAL_DATA) */
        AUTO_INVAL_DATA, // 12
        /** Do READDIRPLUS (READDIR+LOOKUP in one). (FUSE_DO_READDIRPLUS) */
        DO_READDIRPLUS, // 13
        /** Adaptive readdirplus. (FUSE_READDIRPLUS_AUTO) */
        READDIRPLUS_AUTO, // 14
        /** Asynchronous direct I/O submission. (FUSE_ASYNC_DIO) */
        ASYNC_DIO, // 15
        /** Use writeback cache for buffered writes. (FUSE_WRITEBACK_CACHE) */
        WRITEBACK_CACHE, // 16
        /** Kernel supports zero-message opens. (FUSE_NO_OPEN_SUPPORT) */
        NO_OPEN_SUPPORT, // 17
        /** Allow parallel lookups and readdir. (FUSE_PARALLEL_DIROPS) */
        PARALLEL_DIROPS, // 18
        /** Fs handles killing suid/sgid/cap on write/chown/trunc. (FUSE_HANDLE_KILLPRIV) */
        HANDLE_KILLPRIV, // 19
        /** Filesystem supports posix acls. (FUSE_POSIX_ACL) */
        POSIX_ACL, // 20
        /** Reading the device after abort returns ECONNABORTED. (FUSE_ABORT_ERROR) */
        ABORT_ERROR, // 21
        /** Init_out.max_pages contains the max number of req pages. (FUSE_MAX_PAGES) */
        MAX_PAGES, // 22
        /** Cache {@link Opcode#READLINK} responses. (FUSE_CACHE_SYMLINKS) */
        CACHE_SYMLINKS, // 23
        /** Kernel supports zero-message opendir. (FUSE_NO_OPENDIR_SUPPORT) */
        NO_OPENDIR_SUPPORT, // 24
        /** Only invalidate cached pages on explicit request. (FUSE_EXPLICIT_INVAL_DATA) */
        EXPLICIT_INVAL_DATA, // 25
        /** {@link InitOut#map_alignment} contains log2(byte alignment) for foffset and moffset fields in struct fuse_setupmapping_out and fuse_removemapping_one. (FUSE_MAP_ALIGNMENT) */
        MAP_ALIGNMENT, // 26
        /** Kernel supports auto-mounting directory submounts. (FUSE_SUBMOUNTS) */
        SUBMOUNTS, // 27
        /** 
         * Fs kills suid/sgid/cap on write/chown/trunc.
         * Upon write/truncate suid/sgid is only killed if caller
         * does not have CAP_FSETID. Additionally upon
         * write/truncate sgid is killed only if file has group
         * execute permission. (Same as Linux VFS behavior). 
         * (FUSE_HANDLE_KILLPRIV_V2) 
         */
        HANDLE_KILLPRIV_V2, // 28
        /** Server supports extended {@link SetxattrIn}. (FUSE_SETXATTR_EXT) */
        SETXATTR_EXT, // 29
        /** (FUSE_INIT_EXT) */
        INIT_EXT, // 30
        /** (FUSE_INIT_RESERVED) */
        INIT_RESERVED; // 31
    }
    
    /**
     * Indicates features supported by the kernel and the filesystem module.
     * Used in {@link InitIn#flags2} and {@link InitOut#flags2}.
     */
    public enum InitFlag2 {
        /** (FUSE_SECURITY_CTX) */
        SECURITY_CTX, // 0
        /** (FUSE_HAS_INODE_DAX) */
        HAS_INODE_DAX; // 1
    }

    /**
     * Indicates features supported by the kernel and the filesystem module.
     * Used in {@link CuseInitIn#flags} and {@link CuseInitOut#flags}.
     */
    public enum CuseInitFlag {
        /** Use unrestricted ioctl. (CUSE_UNRESTRICTED_IOCTL) */
        UNRESTRICTED_IOCTL; // 0
    }

    /**
     * Indicates parameters of a RELEASE request.
     * Used in {@link ReleaseIn#release_flags}.
     */
    public enum ReleaseFlag {
        /** (FUSE_RELEASE_FLUSH) */
        FLUSH, // 0
        /** (FUSE_RELEASE_FLOCK_UNLOCK) */
        FLOCK_UNLOCK; // 1
    }

    /**
     * Indicates parameters of a GETATTR request.
     * Used in {@link GetattrIn#flags}.
     */
    public enum GetattrFlag {
        /** Use {@link GetattrIn#fh} instead of {@link InHeader#nodeid}. */
        FH; // 0
    }

    /**
     * Uncertain.
     * Possibly, indicates parameters of a GETLK request.
     * Unused.
     */
    public enum LkFlag {
        FLOCK; // 0
    }

    /**
     * Indicates parameters of a WRITE request.
     * Used in {@link WriteIn#flags}.
     */
    public enum WriteFlag {
        /** Delayed write from page cache, file handle is guessed. (FUSE_WRITE_CACHE) */
        CACHE, // 0
        /** lock_owner field is valid. (FUSE_WRITE_LOCKOWNER) */
        LOCKOWNER, // 1
        /** Kill suid and sgid bits. (FUSE_WRITE_KILL_SUIDGID, FUSE_WRITE_KILL_PRIV) */
        KILL_SUIDGID; // 2
    }

    /**
     * Indicates parameters of a READ request.
     * Used in {@link ReadIn#flags}.
     */
    public enum ReadFlag {
        RESERVED, // 0
        LOCKOWNER; // 1
    }
    
    /**
     * Parameters of READDIR request.
     * Used in {@link ReadIn#flags}.
     */
    public enum ReaddirFlag {
        /**
         * "Plus" mode.
         *
         * The kernel wants to prefill the inode cache during readdir.  The
         * filesystem may honour this by filling in the attributes and setting
         * FUSE_FILL_DIR_FLAGS for the filler function.  The filesystem may also
         * just ignore this flag completely.
         */
        READDIR_PLUS; // 0,
    };

    public enum FillDirFlag {
        /**
         * "Plus" mode: all file attributes are valid
         *
         * The attributes are used by the kernel to prefill the inode cache
         * during a readdir.
         *
         * It is okay to set FUSE_FILL_DIR_PLUS if FUSE_READDIR_PLUS is not set
         * and vice versa.
         */
        RESERVED, // 0
        FILL_DIR_PLUS; // 1
    };

    /**
     * Indicates parameters of IOCTL requests and responses.
     * Used in {@link IoctlIn#flags} and {@link IoctlOut#flags}.
     */
    public enum IoctlFlag {
        /** 32bit compat ioctl on 64bit machine. */
        COMPAT, // 0
        /** Not restricted to well-formed ioctls, retry allowed. */
        UNRESTRICTED, // 1
        /** Retry with new iovecs. */
        RETRY, // 2
        /** 32bit ioctl. */
        _32BIT, // 3
        /** Is a directory. */
        DIR, // 4
        /** x32 compat ioctl on 64bit machine (64bit time_t). */
        COMPAT_X32; // 5
    }
    
    /** Maximum of in_iovecs + out_iovecs. */
    public static final int FUSE_IOCTL_MAX_IOV = 256;

    /**
     * Indicates parameters of a POLL request.
     * Used in {@link PollIn#flags}.
     */
    public enum PollFlag {
        /** Request poll notify. */
        SCHEDULE_NOTIFY; // 0
    }

    /**
     * Indicates parameters of an FSYNC request.
     * Used in {@link FsyncIn#flags}.
     */
    public enum FsyncFlag {
        /** Sync data only, not metadata. */
        FDATASYNC; // 0
    }

    /**
     * Indicates parameters of an ATTR response.
     * Used in {@link Attr#flags}.
     */
    public enum AttrFlag {
        /** Object is a submount root. (FUSE_ATTR_SUBMOUNT) */
        SUBMOUNT; // 0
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
         * use to refer to this resource.  The {@link OpenOut#fileHandleFlags} field is a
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
        /**
         * Creates and opens a file.
         * Response consists of {@link EntryOut} and {@link OpenOut}.
         * Optional operation. If not supported, return -ENOSYS
         * and it won't be attempted again.
         * 
         * @see EntryOut
         * @see OpenOut
         */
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
        FUSE_REMOVEMAPPING(49),
        FUSE_SYNCFS(50),
        FUSE_TMPFILE(51),
        FUSE_STATX(52),
        FUSE_COPY_FILE_RANGE_64(53),
        /**
         * CUSE specific operations.
         */
        CUSE_INIT(4096),

        /** Reserved opcodes: helpful to detect structure endian-ness. */
        CUSE_INIT_BSWAP_RESERVED(1048576),	/* CUSE_INIT << 8 */
        FUSE_INIT_BSWAP_RESERVED(436207616);	/* FUSE_INIT << 24 */;
        
        Opcode(int value) { this.value = value; }
        final int value;

        static final Opcode[] table = new Opcode[54];
        static {
            for (var opcode : values())
                switch (opcode) {
                    case CUSE_INIT, CUSE_INIT_BSWAP_RESERVED, FUSE_INIT_BSWAP_RESERVED -> {
                        continue;
                    }
                    default -> {
                        table[opcode.value] = opcode;
                    }
                }
        }
        
        /** Get Opcode instance corresponding to protocol value. */
        public static Opcode of(int intValue) {
            return switch (intValue) {
                case 4096 -> Opcode.CUSE_INIT;
                case 1048576 -> Opcode.CUSE_INIT_BSWAP_RESERVED;
                case 436207616 -> Opcode.FUSE_INIT_BSWAP_RESERVED;
                default -> table[intValue];
            };
        }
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

    public record LookupIn (
        String  filename
    )
    {
        LookupIn(ByteBuffer buf) {
            this(readString(buf));
            assert buf.remaining() == 0;
        }
    }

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
        Attr    attr
    )
        implements Response
    {
        final static int SIZE = 4*8 + 2*4 + Attr.SIZE; // 40 + 88 = 128
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(nodeid);
            buf.putLong(generation);
            buf.putLong(entry_valid);
            buf.putLong(attr_valid);
            buf.putInt(entry_valid_nsec);
            buf.putInt(attr_valid_nsec);
            attr.write(buf);
        }
    }

    public record ForgetIn (
        long    nlookup
    )
    {
        ForgetIn(ByteBuffer buf) {
            this (buf.getLong());
            assert buf.remaining() == 0;
        }
    }

    public record ForgetOne (
        long    nodeid,
        long    nlookup
    )
        implements Response
    {
        final static int SIZE = 2*Long.SIZE;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(nodeid);
            buf.putLong(nlookup);
        }
    }

    @Data @Accessors(fluent = true) @FieldDefaults(makeFinal = true)
    public static class BatchForgetIn {
        int     count;
        int     dummy;
        long[]  data;
        
        @Tolerate
        BatchForgetIn(ByteBuffer buf) {
            this(buf.getInt(), buf.getInt(), readLongs(buf));
            assert buf.remaining() == 0;
        }
    }

    public record GetattrIn (
        FlagSet<GetattrFlag> flags,
        int     dummy,
        /** Set only if GetattrFlags.FH. */
        long    fh
    )
    {
        GetattrIn(ByteBuffer buf) {
            this (FlagSet.of(buf.getInt(), GetattrFlag.class), buf.getInt(), buf.getLong());
            assert buf.remaining() == 0;
        }
    }

    static int FUSE_COMPAT_ATTR_OUT_SIZE = 96;

    public record AttrOut (
        /** Cache timeout for the attributes. */
        long    attr_valid,
        int     attr_valid_nsec,
        int     dummy,
        Attr    attr
    )
        implements Response
    {
        final static int SIZE = 16 + Attr.SIZE;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(attr_valid);
            buf.putInt(attr_valid_nsec);
            buf.putInt(dummy);
            attr.write(buf);
        }
    }

    static int FUSE_COMPAT_MKNOD_IN_SIZE = 8;

    public record MknodIn (
        FlagSet<PosixModeBits> mode,
        int     rdev,
        int     umask,
        int     padding,
        String  filename
    )
    {
        MknodIn(ByteBuffer buf) {
            this(FlagSet.of(buf.getInt(), PosixModeBits.class)
                , buf.getInt(), buf.getInt(), buf.getInt()
                , readString(buf));
            assert buf.remaining() == 0;
        }
    }

    public record MkdirIn (
        int     mode,
        int     umask,
        String  dirname
    )
    {
        MkdirIn(ByteBuffer buf) {
            this (buf.getInt(), buf.getInt(), readString(buf));
            assert buf.remaining() == 0;
        }
    }

    public record RmdirIn (
        String  dirname
    )
    {
        RmdirIn(ByteBuffer buf) {
            this (readString(buf));
            assert buf.remaining() == 0;
        }
    }

    public record SymlinkIn (
        String  sourceFilename,
        String  targetPath
    )
    {
        SymlinkIn(ByteBuffer buf) {
            this (readString(buf), readString(buf));
            assert buf.remaining() == 0;
        }
    }

    public record RenameIn (
        long    targetDirId,
        String  sourceFilename,
        String  targetFilename
    )
    {
        RenameIn(ByteBuffer buf) {
            this (buf.getLong(), readString(buf), readString(buf));
            assert buf.remaining() == 0;
        }
    }

    public record Rename2In (
        long    newdir,
        int     flags,
        int     padding
    )
    {
        Rename2In(ByteBuffer buf) {
            this (buf.getLong(), buf.getInt(), buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    public record LinkIn (
        long    sourceNodeid,
        String  targetFilename
    )
    {
        LinkIn(ByteBuffer buf) {
            this (buf.getLong(), readString(buf));
            assert buf.remaining() == 0;
        }
    }

    public record UnlinkIn (
        String  filename
    )
    {
        UnlinkIn(ByteBuffer buf) {
            this (readString(buf));
            assert buf.remaining() == 0;
        }
    }

    public record SetattrIn (
        FlagSet<SetattrValidFlag> valid,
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
    {
        SetattrIn(ByteBuffer buf) {
            this(FlagSet.of(buf.getInt(), SetattrValidFlag.class)
                , buf.getInt(), buf.getLong(), buf.getLong(), buf.getLong(), buf.getLong(), buf.getLong(), buf.getLong()
                , buf.getInt(), buf.getInt(), buf.getInt(), buf.getInt(), buf.getInt(), buf.getInt(), buf.getInt(), buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    public record OpenIn (
        FlagSet<LinuxOpenFlags> flags,
        int     unused
    )
    {
        OpenIn(ByteBuffer buf) {
            this(FlagSet.of(buf.getInt(), LinuxOpenFlags.class)
                , buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    public record CreateIn (
        FlagSet<LinuxOpenFlags> flags,
        FlagSet<PosixModeBits> mode,
        FlagSet<PosixModeBits> umask,
        int     padding,
        String  filename
    )
    {
        CreateIn(ByteBuffer buf) {
            this(FlagSet.of(buf.getInt(), LinuxOpenFlags.class)
                , FlagSet.of(buf.getInt(), PosixModeBits.class)
                , FlagSet.of(buf.getInt(), PosixModeBits.class)
                , buf.getInt()
                , readString(buf));
            assert buf.remaining() == 0;
        }
    }

    public record CreateOut (
        EntryOut entryOut,
        OpenOut openOut
    )
        implements Response
    {
        final static int SIZE = EntryOut.SIZE + OpenOut.SIZE;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            entryOut.write(buf);
            openOut.write(buf);
        }
    }

    public record OpenOut (
        /** Opaque identifier that the kernel will use to refer to this resource. */
        long    fh,
        /** Bit mask of any number of the flags that indicate properties of this file handle to the kernel. */
        FlagSet<FileHandleFlag> fileHandleFlags
//        int     padding
    )
        implements Response
    {
        final static int SIZE = 16;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(fh);
            buf.putInt(fileHandleFlags.intValue());
            buf.putInt(0);
        }
    }

    public record ReleaseIn (
        long    fh,
        FlagSet<LinuxOpenFlags> flags,
        FlagSet<ReleaseFlag> release_flags,
        long    lock_owner
    )
    {
        ReleaseIn(ByteBuffer buf) {
            this(buf.getLong()
                , FlagSet.of(buf.getInt(), LinuxOpenFlags.class)
                , FlagSet.of(buf.getInt(), ReleaseFlag.class)
                , buf.getLong());
            assert buf.remaining() == 0;
        }
    }

    public record FlushIn (
        long    fh,
        int     unused,
        int     padding,
        long    lock_owner
    )
    {
        FlushIn(ByteBuffer buf) {
            this(buf.getLong(), buf.getInt(), buf.getInt(), buf.getLong());
            assert buf.remaining() == 0;
        }
    }

    public record ReadIn<TFlag extends Enum<TFlag>> (
        long    fh,
        long    offset,
        int     size,
        FlagSet<TFlag> read_flags,
        long    lock_owner,
        int     flags, // FlagSet<TFlag> flags,
        int     padding
    )
    {
        ReadIn(ByteBuffer buf, Class<TFlag> flagClazz) {
            this(buf.getLong(), buf.getLong()
                , buf.getInt()
                , FlagSet.of(buf.getInt(), flagClazz)
                , buf.getLong()
                , buf.getInt() // FlagSet.of(buf.getInt(), flagClazz)
                , buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    static int FUSE_COMPAT_WRITE_IN_SIZE = 24;

    public record WriteIn (
        long    fh,
        long    offset,
        int     size,
        int     write_flags,
        long    lock_owner,
//        FlagSet<WriteFlag> flags,
        int     flags,
        int     padding
    )
    {
        WriteIn(ByteBuffer buf) {
            this(buf.getLong(), buf.getLong()
                , buf.getInt(), buf.getInt()
                , buf.getLong()
//                , new FlagSet(WriteFlag.class, buf.getInt())
                , buf.getInt()
                , buf.getInt());
//            assert buf.remaining() == 0;
        }
    }

    public record WriteOut (
        int     size
//        int     padding
    )
        implements Response
    {
        final static int SIZE = 8;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putInt(size);
            buf.putInt(0);
        }
    }

    static int FUSE_COMPAT_STATFS_SIZE = 48;

    public record StatfsOut (
        Kstatfs st
    )
        implements Response
    {
        public final static StatfsOut ZERO = new StatfsOut(Kstatfs.ZERO);
        
        final static int SIZE = 0;
        public @Override int responseSize() { return SIZE + Kstatfs.SIZE; }
        public @Override void write (ByteBuffer buf) {
            st.write(buf);
        }
    }

    public record FsyncIn (
        long    fh,
        FlagSet<FsyncFlag> flags,
        int     padding
    )
    {
        FsyncIn(ByteBuffer buf) {
            this(buf.getLong()
                , FlagSet.of(buf.getInt(), FsyncFlag.class)
                , buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    public record SetxattrIn (
        int     size,
        int     flags
    )
    {
        SetxattrIn(ByteBuffer buf) {
            this(buf.getInt(), buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    public record GetxattrIn (
        int     size,
        int     padding,
        String  filename
    )
    {
        GetxattrIn(ByteBuffer buf) {
            this(buf.getInt(), buf.getInt(), readString(buf));
            assert buf.remaining() == 0;
        }
    }

    public record GetxattrOut (
        int     size
//        int     padding
    )
        implements Response
    {
        final static int SIZE = 8;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putInt(size);
            buf.putInt(0);
        }
    }

    public record RemovexattrIn (
        String  filename
    )
    {
        RemovexattrIn(ByteBuffer buf) {
            this(readString(buf));
            assert buf.remaining() == 0;
        }
    }

    public record LkIn (
        long    fh,
        long    owner,
        FileLock lk,
        int     lk_flags,
        int     padding
    )
    {
        LkIn(ByteBuffer buf) {
            this(buf.getLong(), buf.getLong()
                , new FileLock(buf)
                , buf.getInt(), buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    public record LkOut (
        FileLock lk
    )
        implements Response
    {
        final static int SIZE = 0;
        public @Override int responseSize() { return SIZE + FileLock.SIZE; }
        public @Override void write (ByteBuffer buf) {
            lk.write(buf);
        }
    }

    public record AccessIn (
        int     mask,
        int     padding
    )
    {
        AccessIn(ByteBuffer buf) {
            this (buf.getInt(), buf.getInt());
            assert buf.remaining() == 0;
        }
    }
    
    /** Init request. */
    public record InitIn ( // struct fuse_init_in
        int     major,
        int     minor,
        int     max_readahead,
        FlagSet<InitFlag> flags
//        FlagSet<InitFlag2> flags2
//        int     unused[11]
    )
    {
        InitIn(ByteBuffer buf) {
            this (buf.getInt(), buf.getInt(), buf.getInt(), FlagSet.of(buf.getInt(), InitFlag.class));
//            assert buf.remaining() == 0;
        }
    }

    static int FUSE_COMPAT_INIT_OUT_SIZE = 8;
    static int FUSE_COMPAT_22_INIT_OUT_SIZE = 24;

    /** Init response. */
    public record InitOut ( // struct fuse_init_out
        int     major,
        int     minor,
        int     max_readahead,
        FlagSet<InitFlag> flags,
        short   max_background,
        short   congestion_threshold,
        int     max_write,
        int     time_gran,
        short   max_pages,
        short   map_alignment
//        FlagSet<InitFlag2> flags2
//        int     unused[7]
    )
        implements Response
    {
        final static int SIZE = 8*4;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putInt(major);
            buf.putInt(minor);
            buf.putInt(max_readahead);
            buf.putInt(flags.intValue());
            buf.putShort(max_background);
            buf.putShort(congestion_threshold);
            buf.putInt(max_write);
            buf.putInt(time_gran);
            buf.putShort(max_pages);
            buf.putShort(map_alignment);
//            buf.putInt(flags2.intValue());
        }
    }

    static int CUSE_INIT_INFO_MAX = 4096;

    public record CuseInitIn (
        int     major,
        int     minor,
        int     unused,
        FlagSet<CuseInitFlag> flags
    )
    {
        CuseInitIn(ByteBuffer buf) {
            this(buf.getInt(), buf.getInt(), buf.getInt()
                , FlagSet.of(buf.getInt(), CuseInitFlag.class));
            assert buf.remaining() == 0;
        }
    }

    public record CuseInitOut (
        int     major,
        int     minor,
        int     unused,
        FlagSet<CuseInitFlag> flags,
        int     max_read,
        int     max_write,
        /** chardev major. */
        int     dev_major,
        /** chardev minor. */
        int     dev_minor
//        int     spare[10]
    )
        implements Response
    {
        final static int SIZE = 8*Integer.BYTES;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putInt(major);
            buf.putInt(minor);
            buf.putInt(unused);
            buf.putInt(flags.intValue());
            buf.putInt(max_read);
            buf.putInt(max_write);
            buf.putInt(dev_major);
            buf.putInt(dev_minor);
        }
    }

    public record InterruptIn (
        long    unique
    )
    {
        InterruptIn(ByteBuffer buf) {
            this (buf.getLong());
            assert buf.remaining() == 0;
        }
    }

    public record BmapIn (
        long    block,
        int     blocksize,
        int     padding
    )
    {
        BmapIn(ByteBuffer buf) {
            this (buf.getLong(), buf.getInt(), buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    public record BmapOut (
        long    block
    )
        implements Response
    {
        final static int SIZE = 1*Long.BYTES;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(block);
        }
    }

    public record IoctlIn (
        long    fh,
        FlagSet<IoctlFlag> flags,
        LinuxIoctl.IoctlCommand     cmd,
        long    arg,
        int     in_size,
        int     out_size
    )
    {
        IoctlIn(ByteBuffer buf) {
            this(buf.getLong(), FlagSet.of(buf.getInt(), IoctlFlag.class)
                , new LinuxIoctl.IoctlCommand(buf.getInt())
                , buf.getLong(), buf.getInt(), buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    public record IoctlIovec (
        long    base,
        long    len
    )
    { }

    public record IoctlOut (
        int     result,
        FlagSet<IoctlFlag> flags,
        int     in_iovs,
        int     out_iovs
    )
        implements Response
    {
        final static int SIZE = 4*Integer.SIZE;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putInt(result);
            buf.putInt(flags.intValue());
            buf.putInt(in_iovs);
            buf.putInt(out_iovs);
        }
    }

    public record PollIn (
        long    fh,
        long    kh,
        FlagSet<PollFlag> flags,
        int     events
    )
    {
        PollIn(ByteBuffer buf) {
            this(buf.getLong(), buf.getLong()
                , FlagSet.of(buf.getInt()
                , PollFlag.class), buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    public record PollOut (
        int     revents
//        int     padding
    )
        implements Response
    {
        final static int SIZE = 2*Integer.SIZE;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putInt(revents);
            buf.putInt(0);
        }
    }

    public record NotifyPollWakeupOut (
        long    kh
    )
        implements Response
    {
        final static int SIZE = 1*Long.BYTES;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(kh);
        }
    }

    public record FallocateIn (
        long    fh,
        long    offset,
        long    length,
        int     mode,
        int     padding
    )
    {
        FallocateIn(ByteBuffer buf) {
            this(buf.getLong(), buf.getLong(), buf.getLong()
                , buf.getInt(), buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    /**
     * Every message that is read by the daemon begins with this header.
     */
    public record InHeader ( // struct fuse_in_header
        /** Total length of the data, including this header. */
        int     len,
        /** The kind of operation (see below). */
        Opcode  opcode,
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
    {
        InHeader(ByteBuffer buf) {
            this (buf.getInt(), Opcode.of(buf.getInt()), buf.getLong(), buf.getLong()
                , buf.getInt(), buf.getInt(), buf.getInt(), buf.getInt());
        }
    }

    /**
     * All replies must start with this header.
     */
    public record OutHeader ( // struct fuse_out_header
        /** Total length of data written to the file descriptor. */
        int     len,
        /** Any error that occurred (0 if none). */
        Errno   error,
        long    unique
    )
        implements Response
    {
        final static int SIZE = 16;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putInt(len);
            buf.putInt(error != null ? -error.value() : 0);
            buf.putLong(unique);
        }
        public @Override String toString() {
            return String.format("OutHeader[len=%d, error=%s, unique=%d]"
                , len
                , error == null
                    ? "0 OK"
                    : -error.value() + " " + error.name() + " (" + error.toString() + ")"
                , unique);
        }
    }
    
    public record ReadOut(
        int nReadBytes
    )
        implements Response
    {
        public @Override int responseSize() { 
            return nReadBytes; 
        }
        public @Override void write (ByteBuffer buf) {
            // to avoid unnecessary copies, we only pretend to write
            buf.position(buf.position() + nReadBytes);
        }
    }
    
    public interface GenericDirent extends Response {
        
    }

    public record Dirent (
        long    nodeid,
        long    nextOffset,
//        int     namelen, // can't (efficiently) calculate this in constructor
        int     type,
        byte[]  name
    )
        implements GenericDirent
    {
        public Dirent(long nodeid, long nextOffset, int type, String  name) {
            this (nodeid, nextOffset, type, name.getBytes(FILENAME_CHARSET));
        }
        
        final static int SIZE = 2*Long.BYTES + 2*Integer.BYTES;
//        public @Override int responseSize() { return SIZE + name.length; }
        public @Override int responseSize() { return roundUp(SIZE + name.length, Long.BYTES); }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(nodeid);
            buf.putLong(nextOffset);
            buf.putInt(name.length);
            buf.putInt(type);
            buf.put(name);
            
            var alignedLength = roundUp(buf.position(), Long.BYTES);
            var padding = alignedLength - buf.position();
            for (int i : range (padding))
                buf.put((byte)0);
        }
    }

    public record DirentPlus (
        EntryOut entry,
        Dirent  dirent
    )
        implements GenericDirent
    {
        public @Override int responseSize() { return entry.responseSize() + dirent.responseSize(); }
        public @Override void write (ByteBuffer buf) {
            entry.write(buf);
            dirent.write(buf);
        }
    }

    public record NotifyInvalInodeOut (
        long    ino,
        long    off,
        long    len
    )
        implements Response
    {
        final static int SIZE = 3*Long.BYTES;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(ino);
            buf.putLong(off);
            buf.putLong(len);
        }
    }

    public record NotifyInvalEntryOut (
        long    parent,
        int     namelen
//        int     padding
    )
        implements Response
    {
        final static int SIZE = 1*Long.BYTES + 2*Integer.BYTES;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(parent);
            buf.putInt(namelen);
            buf.putInt(0);
        }
    }

    public record NotifyDeleteOut (
        long    parent,
        long    child,
        int     namelen
//        int     padding
    )
        implements Response
    {
        final static int SIZE = 2*Long.BYTES + 2*Integer.BYTES;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(parent);
            buf.putLong(child);
            buf.putInt(namelen);
            buf.putInt(0);
        }
    }

    public record NotifyStoreOut (
        long    nodeid,
        long    offset,
        int     size
//        int     padding
    )
        implements Response
    {
        final static int SIZE = 2*Long.BYTES + 2*Integer.BYTES;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(nodeid);
            buf.putLong(offset);
            buf.putInt(size);
            buf.putInt(0);
        }
    }

    public record NotifyRetrieveOut (
        long    notify_unique,
        long    nodeid,
        long    offset,
        int     size
//        int     padding
    )
        implements Response
    {
        final static int SIZE = 16;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(notify_unique);
            buf.putLong(nodeid);
            buf.putLong(offset);
            buf.putInt(size);
            buf.putInt(0);
        }
    }

    /* Matches the size of WriteIn. */
    public record NotifyRetrieveIn (
        long    dummy1,
        long    offset,
        int     size,
        int     dummy2,
        long    dummy3,
        long    dummy4
    )
    {
        NotifyRetrieveIn(ByteBuffer buf) {
            this(buf.getLong(), buf.getLong(), buf.getInt()
                , buf.getInt(), buf.getLong(), buf.getLong());
            assert buf.remaining() == 0;
        }
    }

//    /* Device ioctls: */
//    #define FUSE_DEV_IOC_CLONE	_IOR(229, 0, uint32_t)

    public record LseekIn (
        long    fh,
        long    offset,
        int     whence,
        int     padding
    )
    {
        LseekIn(ByteBuffer buf) {
            this(buf.getLong(), buf.getLong(), buf.getInt(), buf.getInt());
            assert buf.remaining() == 0;
        }
    }

    public record LseekOut (
        long    offset
    )
        implements Response
    {
        final static int SIZE = 1*Long.SIZE;
        public @Override int responseSize() { return SIZE; }
        public @Override void write (ByteBuffer buf) {
            buf.putLong(offset);
        }
    }

    public record CopyFileRangeIn (
        long    fh_in,
        long    off_in,
        long    nodeid_out,
        long    fh_out,
        long    off_out,
        long    len,
        long    flags
    )
    {
        CopyFileRangeIn(ByteBuffer buf) {
            this(buf.getLong(), buf.getLong(), buf.getLong(), buf.getLong(), buf.getLong()
                , buf.getLong(), buf.getLong());
            assert buf.remaining() == 0;
        }
    }
    
    private static String readString(ByteBuffer buf) {
        ByteBuffer slice = buf.slice();
        int len = 0;
        while(buf.hasRemaining())
            if (buf.get() == 0x00)
                break;
            else
                len++;
        return FILENAME_CHARSET.decode(slice.limit(len)).toString();
    }
    
    private static long[] readLongs(ByteBuffer buf) {
        var array = new long[buf.remaining() / 8];
        buf.asLongBuffer().get(array);
        buf.position(buf.position() + array.length*8);
        return array;
    }
}