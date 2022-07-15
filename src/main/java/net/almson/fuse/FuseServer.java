package net.almson.fuse;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.ptr.LongByReference;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.ByteChannel;
import java.nio.channels.ClosedByInterruptException;
import java.nio.channels.ServerSocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.logging.Level;
import java.util.logging.Logger;
import jnr.constants.platform.Errno;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FuseProtocol.*;
import net.almson.util.Closer;
import static net.almson.util.LoopUtils.range;
import net.almson.util.NativeCommand;
import net.almson.util.NativeCommandException;
import net.almson.util.Tuple;

/**
 *
 * @see <a href="https://man.archlinux.org/man/core/util-linux/mount.8.en">mount(8) options.</a>
 * @author alex
 */
@Slf4j
public class FuseServer implements AutoCloseable {
    
    /**
     * 
     * @param fsName descriptive name to use as mount source
     * @param fsSubtype descriptive name for the filesystem type
     */
    public FuseServer(RawFileSystem fs, Path mountPath, String options) throws FuseMountException {
//        assert fsName.matches("[a-zA-Z0-9-]+");
//        assert fsSubtype.matches("[a-zA-Z0-9-]+");
        if (!fs.name().matches("[a-zA-Z0-9-]+"))
            throw new IllegalArgumentException("fsName should only contain alphanumeric chars and hyphen");
        if (!fs.subtype().matches("[a-zA-Z0-9-]+"))
            throw new IllegalArgumentException("fsSubtype should only contain alphanumeric chars and hyphen");
        
        this.fs = fs;
        this.mountPath = mountPath;
        
        int sessionFd = openDevFuse(0);
        mountNatively (sessionFd, mountPath, options +",rootmode=40000");
        
        for (int i : range(1, N_THREADS)) {
            int workerFd = openDevFuse(i);
            cloneFuseFD(sessionFd, workerFd);
        }
        
        for (int i : range(N_THREADS)) {
            threads[i] = new Thread(() -> {
                runEventLoop(fuseChannels[i]);
            });
            threads[i].start();
        }

//        var res = openSocket();
//        long fuseSocketFd = res.a;
//        ServerSocketChannel serverSocket = res.b;
//        mountUser (fuseSocketFd, mountPath, "rootmode=40000");
//        acceptSocket(serverSocket);
    }
    
      public @Override void
    close() throws FuseUnmountException {
//        for (int i : range(N_THREADS))
//            threads[i].interrupt();
        // We don't need to close threads
        closeFuseChannels();
        unmountNatively (mountPath);
        log.info ("Filesystem has been unmounted");
    }
    
    private interface CStdLib extends Library {
        int getuid();
        int getgid();
        int mount(String fsName, String mountPath, String type, long flags, String options);
        int umount(String mountPath);
//        int umount2(String mountPath, int flags);
//        int syscall(int number, Object... args);
        
        static final int _IOC_NRBITS = 8;
        static final int _IOC_TYPEBITS = 8;
        
        static final int _IOC_SIZEBITS = 14;
        static final int _IOC_DIRBITS = 2;
        
        static final int _IOC_NRSHIFT = 0;
        static final int _IOC_TYPESHIFT = _IOC_NRSHIFT+_IOC_NRBITS;
        static final int _IOC_SIZESHIFT = _IOC_TYPESHIFT+_IOC_TYPEBITS;
        static final int _IOC_DIRSHIFT = _IOC_SIZESHIFT+_IOC_SIZEBITS;
        
        static final int _IOC_NONE = 0;
        static final int _IOC_WRITE = 1;
        static final int _IOC_READ = 2;
        
        static int _IOC(int dir, int type, int nr, int size) {
            return (dir << _IOC_DIRSHIFT) |
                (type << _IOC_TYPESHIFT) |
                (nr << _IOC_NRSHIFT) |
                (size << _IOC_SIZESHIFT);
        }
        
        static int _IOR(int type, int nr, int size) {
            return _IOC(_IOC_READ, type, nr, size);
        }
        
        static final int FUSE_DEV_IOC_MAGIC = 229;
        static final long FUSE_DEV_IOC_CLONE = _IOR(FUSE_DEV_IOC_MAGIC, 0, Integer.BYTES);
        
        int ioctl(int fd, long command, LongByReference session_fd);
    }
    
        
    protected static final Path FUSE_DEVICE_PATH = Path.of("/dev/fuse");
    protected static final int PAGE_SIZE = 4096; // need to dynamically fetch
    protected static final short MAX_PAGES = 32;
//    protected static final short MAX_PAGES = 256;
    protected static final int BUFFER_USEABLE_SIZE = MAX_PAGES*PAGE_SIZE;
    protected static final int MAX_HEADER_SIZE = 4096;
    protected static final int BUFFER_SIZE = BUFFER_USEABLE_SIZE + MAX_HEADER_SIZE;
    
    protected final RawFileSystem fs;
    protected volatile CountDownLatch run = new CountDownLatch(1);
    
    private final CStdLib c = (CStdLib)Native.load(CStdLib.class);;
    protected final Path mountPath;
    
    protected static final int N_THREADS = 128;
    protected final Thread[] threads = new Thread[N_THREADS];
    protected ByteChannel[] fuseChannels = new ByteChannel[N_THREADS];
    
    
      public void
    waitForUnmount() throws InterruptedException {
        run.await();
    }
    
      private int
    openDevFuse(int index) throws FuseMountException {
        try {
            long pid = ProcessHandle.current().pid();
//            Files.list(Path.of("/proc/"+pid+"/fd")).forEachOrdered(fd -> log.info(fd.toString()));
            int guessedFd = Math.toIntExact(Files.list(Path.of("/proc/"+pid+"/fd")).count());
            log.debug("Guessing that /dev/fuse filedescriptor is {}", guessedFd);
            var file = new java.io.RandomAccessFile(FUSE_DEVICE_PATH.toFile(), "rw");
            fuseChannels[index] = file.getChannel();
            var javaFd = file.getFD();
            try {
//                Field f = FileDescriptor.class.getDeclaredField("fd");
//                f.setAccessible(true);
//                var trueFd = (int) f.get(javaFd);
                int trueFd = jdk.internal.access.SharedSecrets.getJavaIOFileDescriptorAccess().get(javaFd);
                log.debug("True /dev/fuse filedescriptor is {}", guessedFd);
                return trueFd;
            }
//            catch (InaccessibleObjectException | NoSuchFieldException | IllegalAccessException e) {
            catch (IllegalAccessError e) {
                log.warn("Could not get true file descriptor. "
//                        + "Add `--add-opens=java.base/java.io=ALL-UNNAMED` to jvm options. "
                        + "Add `--add-exports=java.base/jdk.internal.access=ALL-UNNAMED` to jvm options. "
                        + "Will use guess.");
                return guessedFd;
            }
        }
        catch(IOException e) {
            throw FuseMountException.of (e);
        }
    }
    
      private void
    cloneFuseFD(int sessionFd, int workerFd) throws FuseMountException {
        Object[] args = { workerFd, CStdLib.FUSE_DEV_IOC_CLONE, new LongByReference(sessionFd) };
        log.debug("Calling ioctl({}, {}, {})", args);
        int res = c.ioctl((int)args[0], (long)args[1], (LongByReference)args[2]);
        if (res != 0) {
            var errno = Errno.valueOf(Native.getLastError());
            throw FuseMountException.ofErrno(errno);
        }
    }
    
      private void
    closeFuseChannels() throws FuseUnmountException {
        try {
            Closer.close(fuseChannels);
        }
        catch(Exception e) {
            throw new FuseUnmountException(e);
        }
    }
    
      private void
    mountNatively(long fd, Path mountPoint, String... kernelOptions) throws FuseMountException {
        int uid = c.getuid();
        int gid = c.getgid();
        Object[] args = { fs.name(), mountPoint.toString(), "fuse."+fs.subtype()
                , 0x6L // NOSUID, NODEV
                ,  "fd="+fd+",user_id="+uid+",group_id="+gid+","+String.join(",", kernelOptions) };
        log.debug("Calling mount({}, {}, {}, {}, {})", args);
        int res = c.mount((String)args[0], (String)args[1], (String)args[2], (long)args[3], (String)args[4]);
        if (res != 0) {
            var errno = Errno.valueOf(Native.getLastError());
            throw FuseMountException.ofErrno(errno);
        }
    }
    
      private void
    unmountNatively(Path mountPoint) throws FuseUnmountException {
        Object[] args = { mountPoint.toString() };
        log.trace("Calling umount({})", args);
        int res = c.umount((String)args[0]);
        if (res != 0) {
            var errno = Errno.valueOf(Native.getLastError());
            if (errno == Errno.EINVAL) {
                log.debug("umount returned {}, likely unmounted by user", errno.name());
                return; // Unmounted externally
            }
            throw FuseUnmountException.ofErrno(errno);
        }
    }
    
//      private Tuple<Long, ServerSocketChannel>
//    openSocket() throws FuseMountException {
//        try {
//            long pid = ProcessHandle.current().pid();
////            Files.list(Path.of("/proc/"+pid+"/fd")).forEachOrdered(fd -> log.info(fd.toString()));
//            long fuseFd = Files.list(Path.of("/proc/"+pid+"/fd")).count();
//            
////            fuse = FileChannel.open(FUSE_DEVICE_PATH, StandardOpenOption.READ, StandardOpenOption.WRITE /*, O_CLOEXEC*/);
//            var serverChannel = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
//            serverChannel.bind(UnixDomainSocketAddress.of("/tmp/almson-s3-socket"));
//            
//            log.debug("Guessing that /dev/fuse filedescriptor is {}", fuseFd);
//            return Tuple.of(fuseFd, serverChannel);
//        }
//        catch(IOException e) {
//            throw FuseMountException.of (e);
//        }
//    }
//    
//      private void
//    mountUser(long fd, Path mountPoint, String... kernelOptions) throws FuseMountException {
////        int uid = c.getuid();
////        int gid = c.getgid();
//        String[] args 
//                = {"-o", "fsname="+fs.name()+","+String.join(",", kernelOptions)
//                  , mountPoint.toString() };
//        log.debug("Calling fusermount {} {} {}", (Object[])args);
//        try {
//            NativeCommand.fromArguments("fusermount", args)
//                    .withEnvironmentVariable("_FUSE_COMMFD", fd)
//                    .execute();
//        }
//        catch (NativeCommandException e) {
//            throw new FuseMountException(e);
//        }
//    }
//    
//      private void
//    acceptSocket(ServerSocketChannel serverChannel) throws FuseMountException {
//        try {
//            fuse = serverChannel.accept();
//        }
//        catch(IOException e) {
//            throw FuseMountException.of (e);
//        }
//    }
    
      private void
    runEventLoop(ByteChannel fuseChannel) {
        var buffer = ByteBuffer.allocateDirect(BUFFER_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        while (run.getCount() > 0)
        {
            try {
                if (Thread.interrupted())
                    throw new InterruptedException();
                
                log.debug("---");

                buffer.clear();
                fuseRead (fuseChannel, buffer);

                buffer.flip();

                var requestHeader = new InHeader(buffer);
                log.debug("{}", requestHeader);

                try {
                    var response = switch (requestHeader.opcode()) {
                        case INIT -> {
                            var request = new InitIn(buffer);
                            log.debug("{}", request);
                            yield fs.init(requestHeader, request, PAGE_SIZE, MAX_PAGES);
                        }
                        case GETATTR -> {
                            var request = new GetattrIn(buffer);
                            log.debug("{}", request);
                            yield fs.getattr(requestHeader, request);
                        }
                        case SETATTR -> {
                            var request = new SetattrIn(buffer);
                            log.debug("{}", request);
                            yield fs.setattr(requestHeader, request);
                        }
                        case MKDIR -> {
                            var request = new MkdirIn(buffer);
                            log.debug("{}", request);
                            yield fs.mkdir(requestHeader, request);
                        }
                        case OPENDIR -> {
                            var request = new OpenIn(buffer);
                            log.debug("{}", request);
                            yield fs.opendir(requestHeader, request);
                        }
                        case READDIR -> {
                            var request = new ReadIn(buffer, ReaddirFlag.class);
                            log.debug("{}", request);
                            buffer.clear()
                                  .position(OutHeader.SIZE)
                                  .limit(OutHeader.SIZE + request.size());
                            fs.readdir(requestHeader, request, buffer);
                            var nReadBytes = buffer.position() - OutHeader.SIZE;
                            yield new ReadOut(nReadBytes);
                        }
                        case READDIRPLUS -> {
                            var request = new ReadIn(buffer, ReaddirFlag.class);
                            log.debug("{}", request);
                            buffer.clear()
                                  .position(OutHeader.SIZE)
                                  .limit(OutHeader.SIZE + request.size());
                            fs.readdirplus(requestHeader, request, buffer);
                            var nReadBytes = buffer.position() - OutHeader.SIZE;
                            yield new ReadOut(nReadBytes);
                        }
                        case RELEASEDIR -> {
                            var request = new ReleaseIn(buffer);
                            log.debug("{}", request);
                            fs.releasedir(requestHeader, request);
                            yield Response.EMPTY;
                        }
                        case LOOKUP -> {
                            var request = new LookupIn(buffer);
                            log.debug("{}", request);
                            yield fs.lookup(requestHeader, request);

                        }
                        case CREATE -> {
                            var request = new CreateIn(buffer);
                            log.debug("{}, Flags: 0%o, Mode: 0%o, Umask: 0%o"
                                    , request, request.flags().intValue()
                                    , request.mode().intValue(), request.umask());
                            yield fs.create(requestHeader, request);
                        }
                        case MKNOD -> {
                            var request = new MknodIn(buffer);
                            log.debug("{}", request);
                            yield fs.mknod(requestHeader, request);
                        }
                        case UNLINK -> {
                            var request = new UnlinkIn(buffer);
                            log.debug("{}", request);
                            fs.unlink(requestHeader, request);
                            yield Response.EMPTY;
                        }
                        case RMDIR -> {
                            var request = new RmdirIn(buffer);
                            log.debug("{}", request);
                            fs.rmdir(requestHeader, request);
                            yield Response.EMPTY;
                        }
                        case FORGET -> {
                            var request = new ForgetIn(buffer);
                            log.debug("{}", request);
                            try {
                                fs.forget(requestHeader, request);
                            }
                            catch (FuseErrorResponse.NotImplemented e) {
                                log.info("Unimplemented operation " + requestHeader.opcode());
                            }
                            catch (FuseErrorResponse e) {
                                log.error("FORGET should not return a response or throw FuseErrorResponse");
                            }
                            yield null; // no response
                        }
                        case BATCH_FORGET -> {
                            var request = new BatchForgetIn(buffer);
                            log.debug("{}", request);
                            try {
                                fs.batchforget(requestHeader, request);
                            }
                            catch (FuseErrorResponse e) {
                                log.error("BATCH_FORGET should not return a response or throw FuseErrorResponse");
                            }
                            yield null; // no response
                        }
                        case OPEN -> {
                            var request = new OpenIn(buffer);
                            log.debug("{}", request);
                            yield fs.open(requestHeader, request);
                        }
                        case RELEASE -> {
                            var request = new ReleaseIn(buffer);
                            log.debug("{}", request);
                            fs.release(requestHeader, request);
                            yield Response.EMPTY;
                        }
                        case READ -> {
                            var request = new ReadIn(buffer, ReadFlag.class);
                            log.debug("{}", request);
                            buffer.clear();
                            buffer.position(OutHeader.SIZE).limit(buffer.position() + request.size());
                            fs.read(requestHeader, request, buffer);
                            var nReadBytes = buffer.position() - OutHeader.SIZE;
                            yield new ReadOut(nReadBytes);
                        }
                        case WRITE -> {
                            var request = new WriteIn(buffer);
                            log.debug("{}", request);
                            var start = buffer.position();
                            buffer.limit(buffer.position() + request.size());
                            fs.write(requestHeader, request, buffer);
                            var nWrittenBytes = buffer.position() - start;
                            yield new WriteOut(nWrittenBytes);
                        }
                        case FLUSH -> {
                            var request = new FlushIn(buffer);
                            log.debug("{}", request);
                            fs.flush(requestHeader, request);
                            yield Response.EMPTY;
                        }
                        case STATFS -> {
                            yield fs.statfs();
                        }
                        case IOCTL -> {
                            var request = new IoctlIn(buffer);
                            log.info("{}", request);
                            throw new FuseErrorResponse.NotImplemented();
                        }
                        case INTERRUPT -> {
                            var request = new InterruptIn(buffer);
                            try {
                                fs.interrupt(requestHeader, request);
                            }
                            catch (FuseErrorResponse.NotImplemented e) {
                                log.info("Unimplemented operation " + requestHeader.opcode());
                            }
                            catch (FuseErrorResponse e) {
                                log.error("INTERRUPT should not return a response or throw FuseErrorResponse");
                            }
                            yield null;  // unsupported; no response
                        }
                        case DESTROY -> {
                            run.countDown();
                            yield null;  // no response
                        }
                        default -> throw new FuseErrorResponse.NotImplemented();
                    };
                    writeResponse(response, requestHeader, buffer);
                }
                catch (FuseErrorResponse.NotImplemented e) {
                    log.info("Unimplemented operation " + requestHeader.opcode());
                    writeErrorResponse(e.error, requestHeader, buffer);
                }
                catch (FuseErrorResponse e) {
                    writeErrorResponse(e.error, requestHeader, buffer);
                }

                fuseWrite(fuseChannel, buffer);
            }
            catch (InterruptedException e) {
                log.debug("Thread interrupted");
                run.countDown();
            }
            catch (FuseUnmountedException e) {
//                log.debug("Filesystem unmounted (thrown inside thread)");
                run.countDown();
            }
            catch (FuseException e) {
                log.error("Error", e);
                run.countDown();
            }
            catch (Throwable e) {
                log.error("Fatal error", e);
                run.countDown();
            }
        }
    }
    
      private void
    writeResponse(Response response, InHeader requestHeader, ByteBuffer buffer) throws FuseException {
        buffer.clear();
        if (response != null) {
            writeOkResponseHeader(response.responseSize(), requestHeader.unique(), buffer);
            writeResponseBody(response, buffer);
        }
        buffer.flip();
    }
      private void
    writeErrorResponse(Errno error, InHeader requestHeader, ByteBuffer buffer) throws FuseException {
        buffer.clear();
        writeErrorResponseHeader(error, requestHeader.unique(), buffer);
        buffer.flip();
    }
    
      private static void
    writeOkResponseHeader(int responseSize, long unique, ByteBuffer buffer) {
        var responseHeader = new OutHeader(OutHeader.SIZE + responseSize, null, unique);
        log.debug(responseHeader.toString());
        responseHeader.write(buffer);
    }
    
      private static void
    writeErrorResponseHeader(Errno error, long unique, ByteBuffer buffer) {
        var responseHeader = new OutHeader(OutHeader.SIZE, error, unique);
        log.debug(responseHeader.toString());
        responseHeader.write(buffer);
    }
    
      private static void
    writeResponseBody(Response response, ByteBuffer buffer) {
        if (response == Response.EMPTY)
            return;
        log.debug(response.toString());
        response.write(buffer);
    }
    
      private void
    fuseRead (ByteChannel fuse, ByteBuffer buf) throws FuseException {
        try {
            var read = fuse.read(buf);
            if (read == -1)
                // Should we expect this?
                throw new AssertionError("Received End-of-Stream when reading /dev/fuse");
            log.trace("Read from /dev/fuse {} bytes", buf.position());
        }
        catch (IOException e) { 
            throw FuseException.of(e);
        }
    }
    
      private void
    fuseWrite (ByteChannel fuse, ByteBuffer buf) throws FuseException {
        if (buf.remaining() == 0)
            return;
        
        try {
            log.trace("Writing to /dev/fuse {} bytes", buf.remaining());
            var toWrite = buf.remaining();
            var wrote = fuse.write(buf);
            if (wrote == -1)
                // Should we expect this?
                throw new AssertionError("Received End-of-Stream when writing /dev/fuse");
            else if (wrote < toWrite)
                // Should we expect this?
                throw new AssertionError("Didn't write full message. Wrote " + wrote + " of " + toWrite);
        } 
        catch (IOException e) { 
//            throw FuseException.of(e);
            log.error("Error writing to /dev/fuse", e);
        }
    }
}
