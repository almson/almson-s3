The following is copied from https://github.com/torvalds/linux/blob/master/include/uapi/linux/fuse.h
To learn more about each feature, it's best to use Git blame to find the commit in which it was added and read the notes and possibly the source code.

## Protocol changelog:

 - 7.1:
    - add the following messages:
        FUSE_SETATTR, FUSE_SYMLINK, FUSE_MKNOD, FUSE_MKDIR, FUSE_UNLINK,
        FUSE_RMDIR, FUSE_RENAME, FUSE_LINK, FUSE_OPEN, FUSE_READ, FUSE_WRITE,
        FUSE_RELEASE, FUSE_FSYNC, FUSE_FLUSH, FUSE_SETXATTR, FUSE_GETXATTR,
        FUSE_LISTXATTR, FUSE_REMOVEXATTR, FUSE_OPENDIR, FUSE_READDIR,
        FUSE_RELEASEDIR
    - add padding to messages to accommodate 32-bit servers on 64-bit kernels
  
 - 7.2:
    - add FOPEN_DIRECT_IO and FOPEN_KEEP_CACHE flags
    - add FUSE_FSYNCDIR message
  
 - 7.3:
    - add FUSE_ACCESS message
    - add FUSE_CREATE message
    - add filehandle to fuse_setattr_in
  
 - 7.4:
    - add frsize to fuse_kstatfs
    - clean up request size limit checking
  
 - 7.5:
    - add flags and max_write to fuse_init_out
  
 - 7.6:
    - add max_readahead to fuse_init_in and fuse_init_out
  
 - 7.7:
    - add FUSE_INTERRUPT message
    - add POSIX file lock support
  
 - 7.8:
    - add lock_owner and flags fields to fuse_release_in
    - add FUSE_BMAP message
    - add FUSE_DESTROY message
  
 - 7.9:
    - new fuse_getattr_in input argument of GETATTR
    - add lk_flags in fuse_lk_in
    - add lock_owner field to fuse_setattr_in, fuse_read_in and fuse_write_in
    - add blksize field to fuse_attr
    - add file flags field to fuse_read_in and fuse_write_in
    - Add ATIME_NOW and MTIME_NOW flags to fuse_setattr_in
  
 - 7.10
    - add nonseekable open flag
  
 - 7.11
    - add IOCTL message
    - add unsolicited notification support
    - add POLL message and NOTIFY_POLL notification
  
 - 7.12
    - add umask flag to input argument of create, mknod and mkdir
    - add notification messages for invalidation of inodes and
      directory entries
  
 - 7.13
    - make max number of background requests and congestion threshold
      tunables
  
 - 7.14
    - add splice support to fuse device
  
 - 7.15
    - add store notify
    - add retrieve notify
  
 - 7.16
    - add BATCH_FORGET request
    - FUSE_IOCTL_UNRESTRICTED shall now return with array of 'struct
      fuse_ioctl_iovec' instead of ambiguous 'struct iovec'
    - add FUSE_IOCTL_32BIT flag
  
 - 7.17
    - add FUSE_FLOCK_LOCKS and FUSE_RELEASE_FLOCK_UNLOCK
  
 - 7.18
    - add FUSE_IOCTL_DIR flag
    - add FUSE_NOTIFY_DELETE
  
 - 7.19
    - add FUSE_FALLOCATE
  
 - 7.20
    - add FUSE_AUTO_INVAL_DATA
  
 - 7.21
    - add FUSE_READDIRPLUS
    - send the requested events in POLL request
  
 - 7.22
    - add FUSE_ASYNC_DIO
  
 - 7.23
    - add FUSE_WRITEBACK_CACHE
    - add time_gran to fuse_init_out
    - add reserved space to fuse_init_out
    - add FATTR_CTIME
    - add ctime and ctimensec to fuse_setattr_in
    - add FUSE_RENAME2 request
    - add FUSE_NO_OPEN_SUPPORT flag
  
  - 7.24
    - add FUSE_LSEEK for SEEK_HOLE and SEEK_DATA support
  
  - 7.25 (Linux 4.7)
    - [add FUSE_PARALLEL_DIROPS](https://github.com/torvalds/Linux/commit/5c672ab3f0ee0f78f7acad183f34db0f8781a200)
  
  - 7.26 (Linux 4.9)
    - [add FUSE_HANDLE_KILLPRIV](https://github.com/torvalds/Linux/commit/5e940c1dd3c1f7561924954eecee956ec277a79b)
    - [add FUSE_POSIX_ACL](https://github.com/torvalds/Linux/commit/60bcc88ad185d512f5718f2f8dcccb483ea8fb73)
  
  - 7.27 (Linux 4.18)
    - [add FUSE_ABORT_ERROR](https://github.com/torvalds/Linux/commit/3b7008b226f3de811d4ac34238e9cf670f7c9fe7)
  
  - 7.28
    - add FUSE_COPY_FILE_RANGE
    - add FOPEN_CACHE_DIR
    - add FUSE_MAX_PAGES, add max_pages to init_out
    - add FUSE_CACHE_SYMLINKS
  
  - 7.29
    - add FUSE_NO_OPENDIR_SUPPORT flag
  
  - 7.30
    - add FUSE_EXPLICIT_INVAL_DATA
    - add FUSE_IOCTL_COMPAT_X32
  
  - 7.31
    - add FUSE_WRITE_KILL_PRIV flag
    - add FUSE_SETUPMAPPING and FUSE_REMOVEMAPPING
    - add map_alignment to fuse_init_out, add FUSE_MAP_ALIGNMENT flag
  
  - 7.32
    - add flags to fuse_attr, add FUSE_ATTR_SUBMOUNT, add FUSE_SUBMOUNTS
  
  - 7.33
    - add FUSE_HANDLE_KILLPRIV_V2, FUSE_WRITE_KILL_SUIDGID, FATTR_KILL_SUIDGID
    - add FUSE_OPEN_KILL_SUIDGID
    - extend fuse_setxattr_in, add FUSE_SETXATTR_EXT
    - add FUSE_SETXATTR_ACL_KILL_SGID
  
  - 7.34
    - add FUSE_SYNCFS
  
  - 7.35
    - add FOPEN_NOFLUSH
  
 *  7.36
 *  - extend fuse_init_in with reserved fields, add FUSE_INIT_EXT init flag
 *  - add flags2 to fuse_init_in and fuse_init_out
 *  - add FUSE_SECURITY_CTX init flag
 *  - add security context to create, mkdir, symlink, and mknod requests
 *  - add FUSE_HAS_INODE_DAX, FUSE_ATTR_DAX
 *
 *  7.37
 *  - add FUSE_TMPFILE
 *
 *  7.38
 *  - add FUSE_EXPIRE_ONLY flag to fuse_notify_inval_entry
 *  - add FOPEN_PARALLEL_DIRECT_WRITES
 *  - add total_extlen to fuse_in_header
 *  - add FUSE_MAX_NR_SECCTX
 *  - add extension header
 *  - add FUSE_EXT_GROUPS
 *  - add FUSE_CREATE_SUPP_GROUP
 *  - add FUSE_HAS_EXPIRE_ONLY
 *
 *  7.39
 *  - add FUSE_DIRECT_IO_ALLOW_MMAP
 *  - add FUSE_STATX and related structures
 *
 *  7.40
 *  - add max_stack_depth to fuse_init_out, add FUSE_PASSTHROUGH init flag
 *  - add backing_id to fuse_open_out, add FOPEN_PASSTHROUGH open flag
 *  - add FUSE_NO_EXPORT_SUPPORT init flag
 *  - add FUSE_NOTIFY_RESEND, add FUSE_HAS_RESEND init flag
 *
 *  7.41
 *  - add FUSE_ALLOW_IDMAP
 *  7.42
 *  - Add FUSE_OVER_IO_URING and all other io-uring related flags and data
 *    structures:
 *    - struct fuse_uring_ent_in_out
 *    - struct fuse_uring_req_header
 *    - struct fuse_uring_cmd_req
 *    - FUSE_URING_IN_OUT_HEADER_SZ
 *    - FUSE_URING_OP_IN_OUT_SZ
 *    - enum fuse_uring_cmd
 *
 *  7.43
 *  - add FUSE_REQUEST_TIMEOUT
 *
 *  7.44
 *  - add FUSE_NOTIFY_INC_EPOCH
 *
 *  7.45
 *  - add FUSE_COPY_FILE_RANGE_64
 *  - add struct fuse_copy_file_range_out
 *  - add FUSE_NOTIFY_PRUNE