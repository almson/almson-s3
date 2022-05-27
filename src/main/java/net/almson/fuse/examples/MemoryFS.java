package net.almson.fuse.examples;

import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ConcurrentNavigableMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicInteger;
import jnr.posix.FileStat;
import net.almson.fuse.FlagSet;
import net.almson.fuse.FuseErrorResponse;
import net.almson.fuse.FuseProtocol;
import net.almson.fuse.FuseProtocol.FileHandleFlag;
import net.almson.fuse.FuseProtocol.SetattrValidFlag;
import net.almson.fuse.LinuxOpenFlags;
import net.almson.fuse.PosixModeBits;
import net.almson.fuse.fs.Attributes;
import net.almson.fuse.fs.CreateResponse;
import net.almson.fuse.fs.DirectoryEntry;
import net.almson.fuse.fs.OpenResponse;
import net.almson.fuse.fs.PathFileSystem;
import static net.almson.util.LoopUtils.range;
import net.almson.util.Time;

public class MemoryFS extends PathFileSystem<String, String> {
    private class MemoryDirectory extends MemoryNode {
//        private ConcurrentMap<String, MemoryNode> listing = new ConcurrentHashMap<>();
        private ConcurrentNavigableMap<String, MemoryNode> listing = new ConcurrentSkipListMap<>();

        MemoryDirectory() { }

        void link(String name, MemoryNode node) {
            listing.put(name, node);
            node.nLinks.incrementAndGet(); // shouldn't matter if it's stale
        }

        void unlink(String name) {
            var node = listing.remove(name);
            var nodeLinks = node.nLinks.decrementAndGet(); // shouldn't matter if it's stale
            assert nodeLinks >= 0;
        }

        MemoryNode lookup(String path) {
            if (path.isEmpty())
                return this;
            int firstComponentLength = path.indexOf("/");
            if (firstComponentLength == -1)
                firstComponentLength = path.length();
            String firstComponent = path.substring(0, firstComponentLength);
            var node = listing.get(firstComponent);
            if (node instanceof MemoryDirectory dir) {
                String remainder;
                if (firstComponentLength + 1 > path.length())
                    remainder = "";
                else
                    remainder = path.substring (firstComponentLength + 1);
                node = dir.lookup(remainder);
            }
            return node;
        }

        Map<String, MemoryNode> readdir(String startFrom) {
            return listing.tailMap(startFrom);
        }

        @Override
        protected Attributes getattr() {
            return new Attributes
                    (0
                    , Instant.EPOCH, Instant.EPOCH, Instant.EPOCH
                    , FileStat.S_IFDIR | 0777
                    , 0, 0
//                    , getContext().uid.get()
//                    , getContext().gid.get()
                    , 0);
        }
        
        @Override
        protected Attributes setattr(Attributes attr, FlagSet<SetattrValidFlag> valid) {
            return getattr();
        }
    }

    private class MemoryFile extends MemoryNode {
        private ByteBuffer contents;

        MemoryFile() {
            contents = ByteBuffer.allocate(4096);
            contents.limit(0);
        }

        MemoryFile(String text) {
            contents = ByteBuffer.wrap(text.getBytes());
        }

        synchronized void read(ByteBuffer buffer, int offset, int length) {
            int bytesToRead = Math.min(contents.limit() - offset, length);
            var contentsSlice = contents.slice().position(offset).limit(bytesToRead);
            buffer.put(contentsSlice);
        }

        synchronized void write(ByteBuffer buffer, int offset, int length) {
            int maxWriteIndex = offset + length;
            if (maxWriteIndex > contents.capacity()) {
                // Need to grow the buffer
                ByteBuffer newContents = ByteBuffer.allocate(maxWriteIndex + Math.min(maxWriteIndex, 1<<27));
                newContents.limit(maxWriteIndex);
                newContents.slice().put(contents);
                contents = newContents;
            }
            else if (maxWriteIndex > contents.limit())
                contents.limit(maxWriteIndex);
            var contentsSlice = contents.slice().position(offset);
            contentsSlice.put(buffer);
            if (maxWriteIndex > contentsSlice.limit())
                contentsSlice.limit(maxWriteIndex);
        }

        synchronized void truncate(int size) {
            contents.limit(size);
        }

        @Override
        protected Attributes getattr() {
            return new Attributes
                    (contents.limit()
                    , Instant.EPOCH, Instant.EPOCH, Instant.EPOCH
                    , FileStat.S_IFREG | 0777
                    , 0, 0
//                    , getContext().uid.get()
//                    , getContext().gid.get()
                    , 0);
        }
        
        @Override
        protected Attributes setattr(Attributes attr, FlagSet<SetattrValidFlag> valid) {
            return getattr();
        }
    }

    private abstract class MemoryNode {
        AtomicInteger nLinks = new AtomicInteger();

        protected abstract Attributes getattr();
        protected abstract Attributes setattr(Attributes attr, FlagSet<SetattrValidFlag> valid);
    }

    private MemoryDirectory rootDirectory = new MemoryDirectory();

    public MemoryFS() {
        // Sprinkle some files around
        rootDirectory.link("Sample file.txt", new MemoryFile("Hello there, feel free to look around.\n"));
        rootDirectory.link("Sample directory", new MemoryDirectory());
        MemoryDirectory dirWithFiles = new MemoryDirectory();
        dirWithFiles.link("hello.txt", new MemoryFile("This is some sample text.\n"));
        dirWithFiles.link("hello again.txt", new MemoryFile("This another file with text in it! Oh my!\n"));
        MemoryDirectory nestedDirectory = new MemoryDirectory();
        nestedDirectory.link("So deep.txt", new MemoryFile("Man, I'm like, so deep in this here file structure.\n"));
        dirWithFiles.link("Sample nested directory", nestedDirectory);
        rootDirectory.link("Directory with files", dirWithFiles);
        MemoryDirectory manyFilesDirectory = new MemoryDirectory();
        for (int i : range(1_000_000))
            manyFilesDirectory.link(i+".txt", new MemoryFile("File "+i+"\n"));
        rootDirectory.link("many-files", manyFilesDirectory);
    }

    @Override
    public String name() {
        return "dummy";
    }

    @Override
    public String subtype() {
        return "memoryfs";
    }

    @Override
    public CreateResponse create(String path, FlagSet<LinuxOpenFlags> flags, FlagSet<PosixModeBits> mode) throws FuseErrorResponse {
        if (rootDirectory.lookup(path) != null) 
            throw new FuseErrorResponse.Exists();
        
        String parentPath = getParentPath(path);
        var parent = rootDirectory.lookup(parentPath);
        if (!(parent instanceof MemoryDirectory _parent))
            throw new FuseErrorResponse.DoesntExist();
        
        var node = new MemoryFile();
        
        String name = getLastComponent(path);
        _parent.link(name, node);
        
        return new CreateResponse
            (path
            , FlagSet.none() // FlagSet.of(OpenFlag.NOFLUSH)
            , node.getattr());
    }

    @Override
    public Attributes getattr(String path) throws FuseErrorResponse {
        MemoryNode node = rootDirectory.lookup(path);
        if (node == null)
            throw new FuseErrorResponse.DoesntExist();
        return node.getattr();
    }
    
    @Override
    public Attributes setattr(String path, Attributes attr, FlagSet<SetattrValidFlag> valid) throws FuseErrorResponse {
        MemoryNode node = rootDirectory.lookup(path);
        if (node == null)
            throw new FuseErrorResponse.DoesntExist();
        return node.setattr(attr, valid);
    }

    @Override
    public Attributes mkdir(String path, FlagSet<PosixModeBits> mode) throws FuseErrorResponse {
        if (rootDirectory.lookup(path) != null) 
            throw new FuseErrorResponse.Exists();
        
        String parentPath = getParentPath(path);
        var parent = rootDirectory.lookup(parentPath);
        if (!(parent instanceof MemoryDirectory _parent))
            throw new FuseErrorResponse.DoesntExist();
        
        var node = new MemoryDirectory();
        
        String name = getLastComponent(path);
        _parent.link(name, node);
        
        return node.getattr();
    }
    
    @Override
    protected OpenResponse<String> open(String path, FlagSet<LinuxOpenFlags> flags) throws FuseErrorResponse { 
        return new OpenResponse<>(path, FlagSet.none());
    }

    @Override
    public void read(String path, long offset, int length, ByteBuffer buf) throws FuseErrorResponse {
        MemoryNode p = rootDirectory.lookup(path);
        if (p == null)
            throw new FuseErrorResponse.DoesntExist();
        if (!(p instanceof MemoryFile file))
            throw new FuseErrorResponse.IsDirectory();
        if (offset + length >= Integer.MAX_VALUE)
            throw new FuseErrorResponse.OutOfRange();
        file.read(buf, (int)offset, length);
    }

    @Override
    public void write(String path, long offset, int length, ByteBuffer buf) throws FuseErrorResponse {
        MemoryNode p = rootDirectory.lookup(path);
        if (p == null)
            throw new FuseErrorResponse.DoesntExist();
        if (!(p instanceof MemoryFile file))
            throw new FuseErrorResponse.IsDirectory();
        if (offset + length >= Integer.MAX_VALUE)
            throw new FuseErrorResponse.OutOfRange();
        file.write(buf, (int)offset, length);
    }
    
    @Override
    protected OpenResponse<String> opendir(String path, FlagSet<LinuxOpenFlags> flags) throws FuseErrorResponse { 
        return new OpenResponse<>
                (path
                , FlagSet.of(FileHandleFlag.KEEP_CACHE, FileHandleFlag.CACHE_DIR));
    }

    @Override
    public List<DirectoryEntry> readdir(String path, long offset, boolean includeAttr) throws FuseErrorResponse {
        if (offset >= 1) // TODO support listing continuation
            return List.of();
        
        MemoryNode node = rootDirectory.lookup(path);
        if (node == null)
            throw new FuseErrorResponse.DoesntExist();
        if (!(node instanceof MemoryDirectory dir))
            throw new FuseErrorResponse.IsNotDirectory();
        
        List<DirectoryEntry> listing = new ArrayList<>();
        for (var e : dir.readdir("").entrySet()) // TODO support listing continuation
            listing.add (new DirectoryEntry(e.getKey(), 1, includeAttr ? e.getValue().getattr() : null));
        return listing;
    }


//    @Override
//    public int statfs(String path, Statvfs stbuf) {
//        if (Platform.getNativePlatform().getOS() == WINDOWS) {
//            // statfs needs to be implemented on Windows in order to allow for copying
//            // data from other devices because winfsp calculates the volume size based
//            // on the statvfs call.
//            // see https://github.com/billziss-gh/winfsp/blob/14e6b402fe3360fdebcc78868de8df27622b565f/src/dll/fuse/fuse_intf.c#L654
//            if ("/".equals(path)) {
//                stbuf.f_blocks.set(1024 * 1024); // total data blocks in file system
//                stbuf.f_frsize.set(1024);        // fs block size
//                stbuf.f_bfree.set(1024 * 1024);  // free blocks in fs
//            }
//        }
//        return super.statfs(path, stbuf);
//    }

//    @Override
//    public int rename(String path, String newName) {
//        MemoryNode p = getPath(path);
//        if (p == null) {
//            return -ErrorCodes.ENOENT();
//        }
//        MemoryNode newParent = getParentPath(newName);
//        if (newParent == null) {
//            return -ErrorCodes.ENOENT();
//        }
//        if (!(newParent instanceof MemoryDirectory)) {
//            return -ErrorCodes.ENOTDIR();
//        }
//        p.delete();
//        p.rename(newName.substring(newName.lastIndexOf("/")));
//        ((MemoryDirectory) newParent).add(p);
//        return 0;
//    }
//
//    @Override
//    public int rmdir(String path) {
//        MemoryNode p = getPath(path);
//        if (p == null) {
//            return -ErrorCodes.ENOENT();
//        }
//        if (!(p instanceof MemoryDirectory)) {
//            return -ErrorCodes.ENOTDIR();
//        }
//        p.delete();
//        return 0;
//    }
//
//    @Override
//    public int truncate(String path, long offset) {
//        MemoryNode p = getPath(path);
//        if (p == null) {
//            return -ErrorCodes.ENOENT();
//        }
//        if (!(p instanceof MemoryFile)) {
//            return -ErrorCodes.EISDIR();
//        }
//        ((MemoryFile) p).truncate(offset);
//        return 0;
//    }
//
//    @Override
//    public int unlink(String path) {
//        MemoryNode p = getPath(path);
//        if (p == null) {
//            return -ErrorCodes.ENOENT();
//        }
//        p.delete();
//        return 0;
//    }

    private String getParentPath(String path) {
        var parentPathLength = path.lastIndexOf("/");
        if (parentPathLength == -1)
            return "";
        else
            return path.substring(0, parentPathLength);
    }

    private String getLastComponent(String path) {
        var parentPathLength = path.lastIndexOf("/");
        if (parentPathLength == -1)
            return path;
        else
            return path.substring(parentPathLength + 1);
    }
}
