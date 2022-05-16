package net.almson.fuse;

import net.almson.fuse.FuseProtocol.*;

/**
 *
 * @author alex
 */
public abstract class AbstractFuseFS extends FuseFS {
    
    protected AbstractFuseFS (String fsName, String fsSubtype) {
        super(fsName, fsSubtype);
    }
    
    
      protected @Override InitOut
    init(InHeader requestHeader, InitIn request) {
        return new InitOut
            (FuseProtocol.VERSION, FuseProtocol.MINOR_VERSION
            , MAX_PAGES*PAGE_SIZE
            , FlagSet.of(InitFlag.BIG_WRITES)
            , (short)0
            , (short)0
            , 0
            , 0
            , (short)0
            , (short)0);
    }
}
