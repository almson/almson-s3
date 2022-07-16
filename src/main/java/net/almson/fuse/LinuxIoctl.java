package net.almson.fuse;

import lombok.RequiredArgsConstructor;
import static net.almson.fuse.LinuxIoctl.IoctlDirection._IOC_READ;
import static net.almson.fuse.LinuxIoctl.IoctlType.FUSE_DEV_IOC_MAGIC;

/**
 *
 * @author alex
 */
public class LinuxIoctl {
        
    static final int _IOC_NRBITS = 8;
    static final int _IOC_TYPEBITS = 8;
    static final int _IOC_SIZEBITS = 14;
    static final int _IOC_DIRBITS = 2;

    static final int _IOC_NRSHIFT = 0;
    static final int _IOC_TYPESHIFT = _IOC_NRSHIFT+_IOC_NRBITS;
    static final int _IOC_SIZESHIFT = _IOC_TYPESHIFT+_IOC_TYPEBITS;
    static final int _IOC_DIRSHIFT = _IOC_SIZESHIFT+_IOC_SIZEBITS;

    enum IoctlDirection {
        _IOC_NONE,
        _IOC_WRITE,
        _IOC_READ;
        
        public static IoctlDirection valueOf(int value) {
            return values()[value];
        }
    }
    
    @RequiredArgsConstructor
    enum IoctlType {
        FUSE_DEV_IOC_MAGIC(229);
        
        public final int value;
        
        public static IoctlType valueOf(int value) {
            return switch (value) {
                case 229 -> FUSE_DEV_IOC_MAGIC;
                default -> throw new IllegalArgumentException("Unknown value " + value);
            };
        }
    }
        
    static int _IOC(IoctlDirection dir, IoctlType type, int nr, int size) {
        return (dir.ordinal() << _IOC_DIRSHIFT) |
            (size << _IOC_SIZESHIFT) |
            (type.value << _IOC_TYPESHIFT) |
            (nr << _IOC_NRSHIFT);
    }

    static int _IOR(IoctlType type, int nr, int size) {
        return _IOC(_IOC_READ, type, nr, size);
    }
    
    static final long FUSE_DEV_IOC_CLONE = _IOR(FUSE_DEV_IOC_MAGIC, 0, Integer.BYTES);

    /**
     * @param type ascii character supposedly unique to each driver
     * @param nr function #
     */
    public record IoctlCommand (
        IoctlDirection  dir,
        int             size,
        /** ascii character supposedly unique to each driver. */
//        IoctlType       type,
        int             type,
        /** function #. */
        int             nr
    )
    {
        public IoctlCommand(int value) {
            this(IoctlDirection.valueOf(getField(value, _IOC_DIRSHIFT, _IOC_DIRBITS))
                , getField(value, _IOC_SIZESHIFT, _IOC_SIZEBITS)
//                , IoctlType.valueOf(getField(value, _IOC_TYPESHIFT, _IOC_TYPEBITS))
                , getField(value, _IOC_TYPESHIFT, _IOC_TYPEBITS)
                , getField(value, _IOC_NRSHIFT, _IOC_NRBITS));
        }
    
        private static int getField(int value, int shift, int bits) {
            return (value >>> shift) & ((1<<bits)-1);
        }
    }
}
