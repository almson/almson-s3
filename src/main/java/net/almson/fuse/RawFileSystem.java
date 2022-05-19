package net.almson.fuse;

import java.nio.ByteBuffer;
import net.almson.fuse.FuseProtocol.*;

/**
 *
 * @author alex
 */
public interface RawFileSystem {
    
    String name();
    String subtype();
    
    default InitOut init(InHeader requestHeader, InitIn request, int bufferSize) throws FuseFSError { throw new FuseFSNotImplementedError(); }
    default EntryOut lookup(InHeader requestHeader, LookupIn request) throws FuseFSError { throw new FuseFSNotImplementedError(); }
    default void forget(InHeader requestHeader, ForgetIn request) throws FuseFSError { throw new FuseFSNotImplementedError(); }
    default AttrOut getattr(InHeader requestHeader, GetattrIn request) throws FuseFSError { throw new FuseFSNotImplementedError(); }
    default EntryOut mknod(InHeader requestHeader, MknodIn request) throws FuseFSError { throw new FuseFSNotImplementedError(); }
    default OpenOut open(InHeader requestHeader, OpenIn request) throws FuseFSError { throw new FuseFSNotImplementedError(); }
    default void read(InHeader requestHeader, ReadIn request, ByteBuffer buffer) throws FuseFSError { throw new FuseFSNotImplementedError(); }
    default WriteOut write(InHeader requestHeader, WriteIn request, ByteBuffer buffer) throws FuseFSError { throw new FuseFSNotImplementedError(); }
    default OpenOut opendir(InHeader requestHeader, OpenIn request) throws FuseFSError { throw new FuseFSNotImplementedError(); }
    default ReaddirOut readdir(InHeader requestHeader, ReadIn request) throws FuseFSError { throw new FuseFSNotImplementedError(); }
    default CreateOut create(InHeader requestHeader, CreateIn request) throws FuseFSError { throw new FuseFSNotImplementedError(); }
}
