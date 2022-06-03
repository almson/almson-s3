package net.almson.fuse;

import com.sun.jna.Library;
import com.sun.jna.Native;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.ByteChannel;
import java.nio.channels.ServerSocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import jnr.constants.platform.Errno;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FuseProtocol.*;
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
        
        long fuseFd = openDevFuse();
        mountNatively (fuseFd, mountPath, options +",rootmode=40000");

//        var res = openSocket();
//        long fuseSocketFd = res.a;
//        ServerSocketChannel serverSocket = res.b;
//        mountUser (fuseSocketFd, mountPath, "rootmode=40000");
//        acceptSocket(serverSocket);
    }
    
      public @Override void
    close() throws FuseUnmountException {
        closeDevFuse();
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
    }
    
        
    protected static final Path FUSE_DEVICE_PATH = Path.of("/dev/fuse");
    protected static final int PAGE_SIZE = 4096; // need to dynamically fetch
    protected static final short MAX_PAGES = 32;
//    protected static final short MAX_PAGES = 256;
    protected static final int BUFFER_USEABLE_SIZE = MAX_PAGES*PAGE_SIZE;
    protected static final int MAX_HEADER_SIZE = 4096;
    protected static final int BUFFER_SIZE = BUFFER_USEABLE_SIZE + MAX_HEADER_SIZE;
    
    protected final RawFileSystem fs;
    
    private final CStdLib c = (CStdLib)Native.load(CStdLib.class);;
    protected final Path mountPath;
    protected ByteChannel fuse;
    protected final ByteBuffer buffer = ByteBuffer.allocateDirect(BUFFER_SIZE).order(ByteOrder.LITTLE_ENDIAN);
    
    
      private long
    openDevFuse() throws FuseMountException {
        try {
            long pid = ProcessHandle.current().pid();
//            Files.list(Path.of("/proc/"+pid+"/fd")).forEachOrdered(fd -> log.info(fd.toString()));
            long guessedFd = Files.list(Path.of("/proc/"+pid+"/fd")).count();
            log.debug("Guessing that /dev/fuse filedescriptor is {}", guessedFd);
            var file = new java.io.RandomAccessFile(FUSE_DEVICE_PATH.toFile(), "rw");
            fuse = file.getChannel();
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
    closeDevFuse() throws FuseUnmountException {
        try {
            fuse.close();
        }
        catch(IOException e) {
            throw FuseUnmountException.of (e);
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
    
      private Tuple<Long, ServerSocketChannel>
    openSocket() throws FuseMountException {
        try {
            long pid = ProcessHandle.current().pid();
//            Files.list(Path.of("/proc/"+pid+"/fd")).forEachOrdered(fd -> log.info(fd.toString()));
            long fuseFd = Files.list(Path.of("/proc/"+pid+"/fd")).count();
            
//            fuse = FileChannel.open(FUSE_DEVICE_PATH, StandardOpenOption.READ, StandardOpenOption.WRITE /*, O_CLOEXEC*/);
            var serverChannel = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
            serverChannel.bind(UnixDomainSocketAddress.of("/tmp/almson-s3-socket"));
            
            log.debug("Guessing that /dev/fuse filedescriptor is {}", fuseFd);
            return Tuple.of(fuseFd, serverChannel);
        }
        catch(IOException e) {
            throw FuseMountException.of (e);
        }
    }
    
      private void
    mountUser(long fd, Path mountPoint, String... kernelOptions) throws FuseMountException {
//        int uid = c.getuid();
//        int gid = c.getgid();
        String[] args 
                = {"-o", "fsname="+fs.name()+","+String.join(",", kernelOptions)
                  , mountPoint.toString() };
        log.debug("Calling fusermount {} {} {}", (Object[])args);
        try {
            NativeCommand.fromArguments("fusermount", args)
                    .withEnvironmentVariable("_FUSE_COMMFD", fd)
                    .execute();
        }
        catch (NativeCommandException e) {
            throw new FuseMountException(e);
        }
    }
    
      private void
    acceptSocket(ServerSocketChannel serverChannel) throws FuseMountException {
        try {
            fuse = serverChannel.accept();
        }
        catch(IOException e) {
            throw FuseMountException.of (e);
        }
    }
    
      public void
    runEventLoop() throws FuseException {
        var run = true;
        while (run)
        {
            log.debug("---");
            
            buffer.clear();
            fuseRead (buffer);
            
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
                        yield new WriteOut(nWrittenBytes, 0);
                    }
                    case FLUSH -> {
                        var request = new FlushIn(buffer);
                        log.debug("{}", request);
                        fs.flush(requestHeader, request);
                        yield Response.EMPTY;
                    }
                    case DESTROY -> {
                        run = false;
                        yield null;  // no response
                    }
                    default -> throw new FuseErrorResponse.NotImplemented();
                };
                sendResponse(response, requestHeader, buffer);
            }
            catch (FuseErrorResponse.NotImplemented e) {
                log.info("Unimplemented operation " + requestHeader.opcode());
                sendErrorResponse(e.error, requestHeader, buffer);
            }
            catch (FuseErrorResponse e) {
                sendErrorResponse(e.error, requestHeader, buffer);
            }
        }
    }
    
      private void
    sendResponse(Response response, InHeader requestHeader, ByteBuffer buffer) throws FuseException {
        if (response == null)
            // Request doesn't need a response
            return;
            
        buffer.clear();
        writeOkResponseHeader(response.responseSize(), requestHeader.unique(), buffer);
        writeResponseBody(response, buffer);
        buffer.flip();
        fuseWrite(buffer);
    }
      private void
    sendErrorResponse(int error, InHeader requestHeader, ByteBuffer buffer) throws FuseException {
        buffer.clear();
        writeErrorResponseHeader(error, requestHeader.unique(), buffer);
        buffer.flip();
        fuseWrite(buffer);
    }
    
      private static void
    writeOkResponseHeader(int responseSize, long unique, ByteBuffer buffer) {
        var responseHeader = new OutHeader(OutHeader.SIZE + responseSize, 0, unique);
        log.debug(responseHeader.toString());
        responseHeader.write(buffer);
    }
    
      private static void
    writeErrorResponseHeader(int error, long unique, ByteBuffer buffer) {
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
    fuseRead (ByteBuffer buf) throws FuseException {
        try {
            var read = fuse.read(buf);
            if (read == -1)
                // Should we expect this?
                throw new AssertionError("Received End-of-Stream when reading /dev/fuse");
            log.trace("Read from /dev/fuse {} bytes", buffer.position());
        } 
        catch (IOException e) { 
            throw FuseException.of(e);
        }
    }
    
      private void
    fuseWrite (ByteBuffer buf) throws FuseException {
        try {
            log.trace("Writing to /dev/fuse {} bytes", buffer.remaining());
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
