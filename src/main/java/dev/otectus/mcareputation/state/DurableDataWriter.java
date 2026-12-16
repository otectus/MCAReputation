package dev.otectus.mcareputation.state;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.neoforged.neoforge.common.IOUtilities;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Writes the world file synchronously and returns only once it is on disk, or throws.
 *
 * <p>The same steps as the Forge build's writer — the parent directory created, the payload wrapped and
 * stamped with the data version exactly as vanilla wraps a {@code SavedData}, a temporary file forced to
 * disk and moved into place atomically, then the directory forced best-effort — with NeoForge's
 * {@link IOUtilities#writeNbtCompressed} doing the temporary-file, force and move in the middle. What
 * this adds over NeoForge's own save is that it runs on the caller's thread and reports failure, which
 * is what lets {@code ReputationSavedData} advance the standing journal only after the write landed.
 */
final class DurableDataWriter {

    private DurableDataWriter() {
    }

    static void write(Path destination, CompoundTag data) throws IOException {
        Path parent = destination.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        CompoundTag root = new CompoundTag();
        root.put("data", data);
        NbtUtils.addCurrentDataVersion(root);
        IOUtilities.writeNbtCompressed(root, destination);
        if (parent != null) {
            try (FileChannel directory = FileChannel.open(parent, StandardOpenOption.READ)) {
                directory.force(true);
            } catch (IOException ignored) {
                // Best effort: not every platform lets a directory be opened to be forced.
            }
        }
    }
}
