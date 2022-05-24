package net.almson.fuse;

import java.nio.ByteBuffer;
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
    
    default InitOut init(InHeader requestHeader, InitIn request, int pageSize, short maxPages) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default EntryOut lookup(InHeader requestHeader, LookupIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default void forget(InHeader requestHeader, ForgetIn request) throws FuseErrorResponse { }
    default void batchforget(InHeader requestHeader, BatchForgetIn request) throws FuseErrorResponse { }
    default AttrOut getattr(InHeader requestHeader, GetattrIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default AttrOut setattr(InHeader requestHeader, SetattrIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default EntryOut mkdir(InHeader requestHeader, MkdirIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default EntryOut mknod(InHeader requestHeader, MknodIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default OpenOut open(InHeader requestHeader, OpenIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default void release(InHeader requestHeader, ReleaseIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default void read(InHeader requestHeader, ReadIn request, ByteBuffer buffer) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default WriteOut write(InHeader requestHeader, WriteIn request, ByteBuffer buffer) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default void flush(InHeader requestHeader, FlushIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default OpenOut opendir(InHeader requestHeader, OpenIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default void releasedir(InHeader requestHeader, ReleaseIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default void readdir(InHeader requestHeader, ReadIn request, ByteBuffer out) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default void readdirplus(InHeader requestHeader, ReadIn request, ByteBuffer out) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
    default CreateOut create(InHeader requestHeader, CreateIn request) throws FuseErrorResponse { throw new FuseErrorResponse.NotImplemented(); }
}
