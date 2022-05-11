package net.almson.fuse;

import com.sun.jna.Library;
import com.sun.jna.Native;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.EnumSet;
import jnr.constants.platform.Errno;
import jnr.constants.platform.LastError;
import lombok.extern.slf4j.Slf4j;
import net.almson.fuse.FuseKernel.*;
import ru.serce.jnrfuse.struct.FileStat;

/**
 *
 * @author alex
 */
@Slf4j
public class Fuse {
        
    /**
     * 
     * @param fsName descriptive name to use as mount source
     * @param fsSubtype descriptive name for the filesystem type
     */
    public Fuse(String fsName, String fsSubtype) {
//        assert fsName.matches("[a-zA-Z0-9-]+");
//        assert fsSubtype.matches("[a-zA-Z0-9-]+");
        if (!fsName.matches("[a-zA-Z0-9-]+"))
            throw new IllegalArgumentException("fsName should only contain alphanumeric chars and hyphen");
        if (!fsSubtype.matches("[a-zA-Z0-9-]+"))
            throw new IllegalArgumentException("fsSubtype should only contain alphanumeric chars and hyphen");
        
        this.fsName = fsName;
        this.fsSubtype = fsSubtype;
    }
    
    private interface CStdLib extends Library {
        int syscall(int number, Object... args);
    }
    
    static final Path FUSE_DEVICE_PATH = Path.of("/dev/fuse");
    static final int PAGE_SIZE = 4096; // need to dynamically fetch
    static final short MAX_PAGES = 32;
    static final int GETUID_SYSCALL = 102;
    static final int GETGID_SYSCALL = 104;
    static final int MOUNT_SYSCALL = 165;
    static final int UMOUNT_SYSCALL = 166;
    
    private final String fsName;
    private final String fsSubtype;
    
    private FileChannel fuse;
    private final ByteBuffer buffer = ByteBuffer.allocateDirect((MAX_PAGES+1) * PAGE_SIZE).order(ByteOrder.LITTLE_ENDIAN);
    private final ByteBuffer zero = ByteBuffer.allocateDirect((MAX_PAGES+1) * PAGE_SIZE).order(ByteOrder.LITTLE_ENDIAN);
    
    
      public void
    mount(Path mountPoint, String options) throws FuseMountException {
        long fuseFd = openDevFuse();
        mountNatively (fuseFd, mountPoint, "rootmode=40000");
    }
    
      private long
    openDevFuse() throws FuseMountException {
        try {
            long pid = ProcessHandle.current().pid();
//            Files.list(Path.of("/proc/"+pid+"/fd")).forEachOrdered(fd -> log.info(fd.toString()));
            long fuseFd = Files.list(Path.of("/proc/"+pid+"/fd")).count();
            fuse = FileChannel.open(FUSE_DEVICE_PATH, StandardOpenOption.READ, StandardOpenOption.WRITE /*, O_CLOEXEC*/);
            log.debug("Guessing that /dev/fuse filedescriptor is {}", fuseFd);
            return fuseFd;
        }
        catch(IOException e) {
            throw FuseMountException.of (e);
        }
    }
    
      private void
    mountNatively(long fd, Path mountPoint, String... kernelOptions) throws FuseMountException {
        CStdLib c = (CStdLib)Native.load(CStdLib.class);
        int uid = c.syscall(GETUID_SYSCALL);
        int gid = c.syscall(GETGID_SYSCALL);
        Object[] args = { fsName, mountPoint.toString(), "fuse."+fsSubtype
                , 0x6 // NOSUID, NODEV
                ,  "fd="+fd+",user_id="+uid+",group_id="+gid+","+String.join(",", kernelOptions) };
        log.debug("Calling mount syscall("+MOUNT_SYSCALL+", {}, {}, {}, {}, {})", args);
        int res = c.syscall(MOUNT_SYSCALL, args);
        if (res != 0) {
            var errno = Errno.valueOf(Native.getLastError());
            throw FuseMountException.ofErrno(errno);
        }
    }
    
      public void
    runEventLoop() throws FuseException {
        
        var run = true;
        while (run)
        {
            buffer.clear();
            fuseRead (buffer);
            log.debug("Read from /dev/fuse {} bytes", buffer.position());
            
            buffer.flip();

            var requestHeader = FuseKernel.InHeader.read(buffer);
            log.debug(requestHeader.toString());

            switch (requestHeader.opcode()) {
                case INIT -> {
                    var request = InitIn.read(buffer);
                    log.debug(request.toString());

                    buffer.clear();
                    
                    var responseHeader = new OutHeader(OutHeader.SIZE + InitOut.SIZE, 0, requestHeader.unique());
                    log.debug(responseHeader.toString());
                    responseHeader.write(buffer);
                    var response = new InitOut
                            (FuseKernel.KERNEL_VERSION, FuseKernel.KERNEL_MINOR_VERSION
                            , MAX_PAGES*PAGE_SIZE
                            , FlagSet.none()
                            , (short)0
                            , (short)0
                            , 0
                            , 0
                            , MAX_PAGES // need to check what this does
                            , (short)0);
                    log.debug(response.toString());
                    response.write(buffer);
                }
                case GETATTR -> {
                    var request = GetattrIn.read(buffer);
                    log.debug(request.toString());
                    
                    buffer.clear();
                    
                    var responseHeader = new OutHeader(OutHeader.SIZE + AttrOut.SIZE, 0, requestHeader.unique());
                    log.debug(responseHeader.toString());
                    responseHeader.write(buffer);
                    var response = new AttrOut
                            (0
                            , 0
                            , 0
                            , new Attr
                                (1
                                , 0
                                , 0
                                , 0, 0, 0
                                , 0, 0, 0
                                , FileStat.S_IFDIR | 0777
                                , 1
                                , 0, 0
                                , 0
                                , 1
                                , 0));
                    log.debug(response.toString());
                    response.write(buffer);
                }
                case OPENDIR -> {
                    var request = OpenIn.read(buffer);
                    log.debug(request.toString());
                    
                    buffer.clear();
                    
                    var responseHeader = new OutHeader(OutHeader.SIZE + OpenOut.SIZE, 0, requestHeader.unique());
                    log.debug(responseHeader.toString());
                    responseHeader.write(buffer);
                    var response = new OpenOut
                            (0
                            , FlagSet.none()
                            , 0);
                    log.debug(response.toString());
                    response.write(buffer);
                }
//                case READDIR -> {
//                    var request = OpenIn.read(buffer);
//                    log.debug(request.toString());
//                    
//                    buffer.clear();
//                    
//                    var responseHeader = new OutHeader(OutHeader.SIZE + OpenOut.SIZE, 0, requestHeader.unique());
//                    log.debug(responseHeader.toString());
//                    responseHeader.write(buffer);
//                    var response = new ReadOut
//                            (0
//                            , FlagSet.none()
//                            , 0);
//                    log.debug(response.toString());
//                    response.write(buffer);
//                }
                default -> {
                    buffer.clear();
                        
                    var outHeader = new OutHeader(OutHeader.SIZE, Errno.ENOSYS.value(), requestHeader.unique());
                    log.debug(outHeader.toString());
                    outHeader.write(buffer);
                }
            }

            buffer.flip();
            log.debug("Writing to /dev/fuse {} bytes", buffer.remaining());
            fuseWrite(buffer);
        }
    }
    
      private void
    fuseRead (ByteBuffer buf) throws FuseException {
        try {
            var toRead = FuseKernel.InHeader.SIZE;
            var read = fuse.read(buf);
            if (read == -1)
                // Should we expect this?
                throw new AssertionError("Received End-of-Stream when reading /dev/fuse");
            else if (read < toRead)
                // Should we expect this?
                throw new AssertionError("Didn't read full message");
        } 
        catch (IOException e) { 
            throw FuseException.of(e);
        }
    }
    
      private void
    fuseWrite (ByteBuffer buf) throws FuseException {
        try {
            var toWrite = buf.remaining();
            var wrote = fuse.write(buf);
            if (wrote == -1)
                // Should we expect this?
                throw new AssertionError("Received End-of-Stream when writing /dev/fuse");
            else if (wrote < toWrite)
                // Should we expect this?
                throw new AssertionError("Didn't write full message");
        } 
        catch (IOException e) { 
            throw FuseException.of(e);
        }
    }
}
