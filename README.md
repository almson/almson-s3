`almson-s3` allows mounting S3 buckets as a shared Linux filesystem, similar to `sshfs`. Its features are aggressive local caching, performance, and simplicity. It can be deployed in Kubernetes. It uses `almson-fuse`, a pure-Java FUSE library.

The current status is an actively-developed in-progress project. Basic reading, writing and listing work well. It's being used to store data for distributed applications. Features for general-purpose usage such as using as a home folder may not yet be implemented (permissions, attributes, locking, etc). Contributions welcome.

# How it works

The basic way that `almson-s3` works is to download objects (files) locally when they are opened, and upload them when they are closed (if they've been written to). Downloaded files are cached. The performance of accessing cached files is very good, exceeding 1GB/s and thousands of IO/s. On each open (unless configured otherwise), a request is made to S3 to check if the file has been changed. Although S3 doesn't directly support directories, the character '/' in object keys is treated as a directory separator to emulate the concept.

## Consistency of shared access

Consistency (coherence) of shared access can be implemented at different levels of granularity. Some filesystems may allow a file to be opened for writing by multiple clients and each write is immediately visible to all. S3 doesn't support this. In fact, S3 doesn't even (natively) support overwriting only part of an object. The consistency model of `almson-s3` is similar to S3. Read-after-create is consistent, newly created files are immediately visible to all clients. Read-after-write is also consistent, with writes immediately becoming visible when a file (object) is opened. If a file has already been opened by a process, writes by other clients will not be visible even if another process on the same client has just opened the file and downloaded a fresh copy. (Different object versions are stored separately in the cache.) Writes by other processes on the same client may be visible to processes that have also opened the file.

Consistency is controlled by the options `readafterwrite_delay`, `readaftercreate_delay`, and `listing_delay`. See section **Mount options** for details.

## Performance

Performance has a number of dimensions. As mentioned, the raw read/write performance is excellent because objects are cached locally and the overhead of `almson-fuse` is low (since Java itself is very fast and because `almson-fuse` accesses `/dev/fuse` directly). However, object access, and in particular checking for updates, requires calls to S3. These can be minimized by relaxing consistency. For example, if objects are created but never modified, then no update checks are needed.

Special considerations are required for directory listings. Even though `almson-s3` returns file attributes in the listing by taking advantage of the S3 protocol to make as few requests as possible (listing 250K files takes 20s when run in the same region as the S3 bucket and 2-3 minutes from a home connection halfway around the world), programs like `ls` or 'find' try to get the file attributes again. If `readafterwrite_delay` is set to '0', this results in an additional request for each object which can be very slow (10-300ms per request, ie 1 hour to 1 day for 250k files). A setting of `1` helps, but if the initial listing took longer than 1 second (folder contains several thousand files), then the cache will be cleared by the time this re-access occurs. Conversely, some applications (eg, dataloaders for AI training) may try to access (ie, get attributes of) thousands of files directly without first doing a directory listing. This will also be very slow even if `readafterwrite_delay=max`. A workaround is simply to first do `find <dir>` (or equivalent). Turn on debugging to see how requests are being sent.

## Memory usage

`almson-s3` has relatively low memory usage. It doesn't cache data in memory (it takes full advantage of the kernel I/O cache). It does store in memory the object metadata of files that are also cached in the kernel, so buckets with millions of objects may require gigabytes of RAM (this depends on the kernel cache, which may or may not want to keep all these files in cache, especially if memory is low). Note that listing a directory also loads the metadata of the objects into the cache. Baseline memory usage is under 40MB, but grows by ~1KB for each file that is cached by the kernel. Note that Java itself may not try very hard to minimize the amount of memory it allocates even if the app doesn't use most of it (the default G1 GC does an ok job). GC options and in particular a hard limit via `-Xmx` may help.

# Usage

## Building jar

Prerequisites: (libfuse is *not* required to build or run)
  - Non-ancient Linux kernel (to be specified)
  - Java 17
  - Maven (building)

To build a standalone jar:

    mvn package -P jar

### Running jar

    sudo java --add-exports=java.base/jdk.internal.access=ALL-UNNAMED -jar <path-to-jar> <bucket> <mount point> -o cache_path=<cache path>,allow_other

`almson-s3` needs to run with superuser privileges. It does not yet support the unprivileged `fusermount` helper from `libfuse`. The `allow_other` option allows all users to access the mounted folder (otherwise, the kernel fuse module blocks access). Neither the kernel or `almson-s3` check the actual file permissions (this requires the `default_permissions` mount option as well as mount options to set owner and mode, see below).

See below for additional mount options.

## Building standalone executable (GraalVM Native Image)

    **TODO: Not yet implemented.**

    mvn package -P native-image

### Running standalone executable

## Building container image

`almson-s3` can be run inside a privileged container.

First, edit pom.xml to point to your docker repo (in `dockerfile-maven-plugin` section)
    
    mvn deploy

### Running container in Kubernetes

`almson-s3` can be run in Kubernetes. The recommended way is as a DaemonSet. Individual workloads (pods) then bind to the host's mount path. There's no immediate plans to add support for mounting via Persistent Volumes, but if you have a use case let us know.

Prerequisites:

  - Set up Service Account associated with an IAM role with permissions for S3.
  - Create a DaemonSet such as in `example-k8s.yaml`
  - Tip: you may use something like [eks-nvme-ssd-provisioner](https://github.com/brunsgaard/eks-nvme-ssd-provisioner) to set up the instance storage provided by EC2 to use for object caching.

# Mount options

### almson-s3 options

  - `cache_path` - the directory to use to store the object cache. Defaults to `/tmp/almson-s3-<mount path with slashes replaced by '-'>`. Will be created if it doesn't exist.
  - `readafterwrite_delay` - maximum delay between checking for updates of files which have already been accessed. Set to `0` for perfect consistency (may make listings slow), a positive value in seconds, or `max` to disable checking. Default `1`.
  - `readaftercreate_delay` -- maximum delay between checking for existence of files which have already been unsuccessfully accessed. Set to `0` for perfect consistency (may make some things slow), a positive value in seconds, or `max` to disable checking. Default `1`.
  - `listing_delay` -- maximum delay between redownloading directory listings. Currently only `0` (download each time) and `max` (cache aggressively) are supported.

### FUSE kernel module options

  - `allow_other` - By default, the FUSE kernel module restricts access to the mounted filesystem to the user mounting the filesystem (usually, root). This option should be specified to restore usual mount behavior.
  - `default_permissions` - Turns on the usual user/group file permission checks.

# Debug logging

Pass the option `-Dorg.slf4j.simpleLogger.defaultLogLevel=debug` as the first argument (before the `-jar` option) to enable all debug logging or `-Dorg.slf4j.simpleLogger.log.net.almson.s3.S3FileSystem=debug` to only see S3 network requests.