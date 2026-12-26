package com.thelasttrain.persistence;

import com.thelasttrain.LastTrain;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/**
 * Compressed NBT files that survive a crash at any moment: each is written beside its place, read back, and only then moved there, while the
 * file it replaces is kept as {@code <name>.prev.dat}. Reading falls back on that copy. Writing happens on another thread, in order.
 */
public final class CheckpointFiles {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,48}");

    private final Path folder;
    private final Executor executor;
    private CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);

    public CheckpointFiles(Path folder, Executor executor) {
        this.folder = folder;
        this.executor = executor;
    }

    public static boolean isName(String name) {
        return NAME.matcher(name).matches();
    }

    private Path file(String name) {
        if (!isName(name)) {
            throw new IllegalArgumentException("Not a checkpoint name: " + name);
        }
        return folder.resolve(name + ".dat");
    }

    private Path previous(String name) {
        return folder.resolve(name + ".prev.dat");
    }

    /** Queues a write. The tag must not change afterwards. */
    public void write(CompoundTag tag, String... names) {
        writing = writing.thenRunAsync(() -> {
            for (String name : names) {
                try {
                    writeNow(name, tag);
                } catch (IOException | RuntimeException e) {
                    LastTrain.LOG.error("Could not write {}; the file before it is still there", file(name), e);
                }
            }
        }, executor);
    }

    private void writeNow(String name, CompoundTag tag) throws IOException {
        Files.createDirectories(folder);
        Path to = file(name);
        Path fresh = folder.resolve(name + ".new");
        NbtIo.writeCompressed(tag, fresh);
        try (FileChannel c = FileChannel.open(fresh, StandardOpenOption.WRITE)) {
            c.force(true);
        }
        readFile(fresh);
        if (readable(to)) {
            move(to, previous(name)); // a damaged file never replaces a good copy
        }
        move(fresh, to);
    }

    private static boolean readable(Path file) {
        try {
            readFile(file);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Virus scanners and backups hold files open for a moment on Windows, so a refused move is tried again. */
    private static void move(Path from, Path to) throws IOException {
        for (int attempt = 1; ; attempt++) {
            try {
                moveOnce(from, to);
                return;
            } catch (FileSystemException e) {
                if (attempt == 8) {
                    throw e;
                }
                try {
                    Thread.sleep(40L * attempt);
                } catch (InterruptedException x) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    private static void moveOnce(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Unpacks all of the file before reading it, because only the end of a gzip stream holds the checksum. */
    private static CompoundTag readFile(Path file) throws IOException {
        byte[] plain;
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(Files.readAllBytes(file)))) {
            plain = in.readAllBytes();
        }
        return NbtIo.read(new DataInputStream(new ByteArrayInputStream(plain)), NbtAccounter.create(256L << 20));
    }

    /** Waits until everything queued is on disk. */
    public void flush() {
        writing.join();
    }

    /** The newest readable copy, or null when neither can be read. */
    @Nullable
    public CompoundTag read(String name) {
        flush();
        for (Path p : List.of(file(name), previous(name))) {
            if (Files.exists(p)) {
                try {
                    return readFile(p);
                } catch (IOException | RuntimeException e) {
                    LastTrain.LOG.error("{} is damaged; trying the copy before it", p, e);
                }
            }
        }
        return null;
    }

    /** The copy before the newest one. */
    @Nullable
    public CompoundTag readPrevious(String name) {
        flush();
        try {
            return Files.exists(previous(name)) ? readFile(previous(name)) : null;
        } catch (IOException | RuntimeException e) {
            LastTrain.LOG.error("{} is damaged", previous(name), e);
            return null;
        }
    }

    public List<String> names() {
        flush();
        List<String> out = new ArrayList<>();
        if (Files.isDirectory(folder)) {
            try (var files = Files.list(folder)) {
                files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".dat") && !n.endsWith(".prev.dat"))
                    .map(n -> n.substring(0, n.length() - 4)).filter(CheckpointFiles::isName).sorted().forEach(out::add);
            } catch (IOException e) {
                LastTrain.LOG.error("Could not list {}", folder, e);
            }
        }
        return out;
    }

    /** Removes files of ours by name, with their copies. */
    public void delete(List<String> names) {
        flush();
        for (String name : names) {
            try {
                Files.deleteIfExists(file(name));
                Files.deleteIfExists(previous(name));
            } catch (IOException e) {
                LastTrain.LOG.error("Could not delete checkpoint {}", name, e);
            }
        }
    }
}
