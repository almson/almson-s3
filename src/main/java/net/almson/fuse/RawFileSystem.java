package net.almson.fuse;

import java.nio.ByteBuffer;
import net.almson.fuse.FuseErrorResponse.NotImplemented;
import net.almson.fuse.FuseProtocol.*;

/**
 * Low-level interface for directly implementing the FUSE protocol.
 * You probably want to inherit from an abstract class like {@link net.almson.fuse.fs.PathFileSystem}.
 * 
 * @author alex
 */
public interface RawFileSystem {
    
    String name();
    String subtype();
    
    default InitOut init(InHeader requestHeader, InitIn request, int pageSize, short maxPages) { throw new FuseErrorResponse.NotImplemented(); }
    default StatfsOut statfs() { return StatfsOut.ZERO; }
    default EntryOut lookup(InHeader requestHeader, LookupIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default void forget(InHeader requestHeader, ForgetIn request) { throw new NotImplemented(); }
    default void batchforget(InHeader requestHeader, BatchForgetIn request) { throw new NotImplemented(); }
    default AttrOut getattr(InHeader requestHeader, GetattrIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default AttrOut setattr(InHeader requestHeader, SetattrIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default EntryOut mkdir(InHeader requestHeader, MkdirIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default EntryOut mknod(InHeader requestHeader, MknodIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default void unlink(InHeader requestHeader, UnlinkIn request) { throw new NotImplemented(); }
    default void rmdir(InHeader requestHeader, RmdirIn request) { throw new NotImplemented(); }
    default OpenOut open(InHeader requestHeader, OpenIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default void release(InHeader requestHeader, ReleaseIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default void read(InHeader requestHeader, ReadIn request, ByteBuffer buffer) { throw new FuseErrorResponse.NotImplemented(); }
    default void write(InHeader requestHeader, WriteIn request, ByteBuffer buffer) { throw new FuseErrorResponse.NotImplemented(); }
    default void flush(InHeader requestHeader, FlushIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default OpenOut opendir(InHeader requestHeader, OpenIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default void releasedir(InHeader requestHeader, ReleaseIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default void readdir(InHeader requestHeader, ReadIn request, ByteBuffer out) { throw new FuseErrorResponse.NotImplemented(); }
    default void readdirplus(InHeader requestHeader, ReadIn request, ByteBuffer out) { throw new FuseErrorResponse.NotImplemented(); }
    default CreateOut create(InHeader requestHeader, CreateIn request) { throw new FuseErrorResponse.NotImplemented(); }
    default void interrupt(InHeader requestHeader, InterruptIn request) { throw new NotImplemented(); }
    default IoctlOut ioctl(InHeader requestHeader, IoctlIn request) { throw new NotImplemented(); }
}
