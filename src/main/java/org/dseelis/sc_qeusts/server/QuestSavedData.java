package org.dseelis.sc_qeusts.server;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;
import org.dseelis.sc_qeusts.Sc_qeusts;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.function.Function;

final class QuestSavedData {
    private QuestSavedData() {}

    static <T extends SavedData> T get(MinecraftServer server, SavedDataType<T> type, String name,
                                     Function<CompoundTag, T> readLegacy) {
        var storage = server.getDataStorage();
        T current = storage.get(type);
        if (current != null) return current;

        var legacy = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(Sc_qeusts.MODID + "_" + name + ".dat");
        if (Files.notExists(legacy)) return storage.computeIfAbsent(type);

        try {
            var contents = NbtIo.readCompressed(legacy, NbtAccounter.unlimitedHeap()).getCompound("data")
                    .orElseThrow(() -> new IOException("Missing saved data payload"));
            T migrated = readLegacy.apply(contents);
            storage.set(type, migrated);
            return migrated;
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not migrate SC Quests data from " + legacy, exception);
        }
    }
}
