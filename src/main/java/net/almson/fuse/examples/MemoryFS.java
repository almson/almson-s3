package net.almson.fuse.examples;

import net.almson.fuse.AbstractFuseFS;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseFSDoesntExistError;
import net.almson.fuse.FuseFSError;
import net.almson.fuse.FuseProtocol.*;
import ru.serce.jnrfuse.struct.FileStat;

/**
 *
 * @author alex
 */
public class MemoryFS extends AbstractFuseFS {
    
    public MemoryFS (String fsName, String fsSubtype) {
        super(fsName, fsSubtype);
    }
    
    boolean created;

      protected @Override EntryOut
    lookup(InHeader requestHeader, LookupIn request) throws FuseFSError {
        return switch (request.path()) {
            case "temp" -> {
                if (!created)
                    throw new FuseFSDoesntExistError();
                else
                    yield new EntryOut
                        (requestHeader.nodeid()
                        , 1
                        , 0, 0, 0, 0
                        , new Attr
                            (2, 0, 0, 0, 0, 0, 0, 0, 0
                            , 0644
                            , 2, 1, 1, 1, 512, 0));
            }
            default -> throw new FuseFSDoesntExistError();
        };
    }
    
      protected @Override AttrOut
    getattr(InHeader requestHeader, GetattrIn request) throws FuseFSError {
        throw new FuseFSDoesntExistError(); 
//        return new AttrOut
//            (ATTR_TIMEOUT.toSecondsInt()
//            , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
//            , 0
//            , new Attr
//                (1
//                , 0
//                , 0
//                , 0, 0, 0
//                , 0, 0, 0
//                , FileStat.S_IFDIR | 0777
//                , 1
//                , 0, 0
//                , 0
//                , 1
//                , 0));
    }

      protected @Override CreateOut 
    create(InHeader requestHeader, CreateIn request) {
        return new CreateOut
            (new EntryOut
                (2 // requestHeader.nodeid()
                , 0
                , ENTRY_TIMEOUT.toSecondsInt()
                , ATTR_TIMEOUT.toSecondsInt()
                , (int)(ENTRY_TIMEOUT.toNanos() % 1_000_000_000)
                , (int)(ATTR_TIMEOUT.toNanos() % 1_000_000_000)
                , new Attr
                    (2, 0, 0, 0, 0, 0, 0, 0, 0
                    , request.mode().intValue()
                    , 1, 0, 0, 0, 0, 0))
            , new OpenOut
                (0
                , FlagSet.none() // FlagSet.of(OpenFlag.NOFLUSH)
                , 0));
    }
    
      protected @Override EntryOut 
    mknod(InHeader requestHeader, MknodIn request) {
        return new EntryOut
            (2 //requestHeader.nodeid()
            , 0
            , 1, 1, 0, 0
            , new Attr
                (2, 13, 0, 0, 0, 0, 0, 0, 0
                , request.mode().intValue()
                , 1, 0, 0, 0, 0, 0));
    }
    
}
