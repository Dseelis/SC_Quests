package org.dseelis.sc_qeusts.quest;

import com.google.gson.JsonElement;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.SnbtPrinterTagVisitor;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

public final class QuestCatalog {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PACK = "pack.snbt";
    private static final String CHAPTERS = "chapters";
    private static final String REWARD_GROUPS = "reward_groups";

    private record PackFile(QuestBook.PackInfo pack, List<String> questOrder) {}
    private record ChapterFile(QuestBook.Chapter chapter, List<QuestBook.Quest> quests) {}
    private record GroupFile(int order, QuestBook.RewardGroup group) {}

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("sc_quests").resolve("catalog");
    }

    public static Path source(MinecraftServer server) {
        Path catalog = path();
        if (!Files.notExists(catalog)) return catalog;
        Path previous = previous(catalog);
        if (!Files.notExists(previous)) return previous;
        Path config = catalog.resolveSibling("quests.snbt");
        if (!Files.notExists(config)) return config;
        return server.getWorldPath(LevelResource.ROOT).resolve("sc_quests").resolve("quests.snbt");
    }

    public static QuestBook load(Path source) throws IOException, CommandSyntaxException {
        if (!Files.isDirectory(source)) return QuestBook.validateEdited(decode(Files.readString(source)));

        var header = read(source.resolve(PACK), PackFile.class);
        if (header.pack() == null) throw new IOException("Missing pack metadata in " + source.resolve(PACK));
        var chapters = new ArrayList<QuestBook.Chapter>();
        var quests = new ArrayList<QuestBook.Quest>();
        for (Path file : list(source.resolve(CHAPTERS))) {
            var entry = read(file, ChapterFile.class);
            if (entry.chapter() == null || entry.quests() == null || entry.chapter().id() == null
                    || entry.quests().stream().anyMatch(quest -> quest == null || !entry.chapter().id().equals(quest.chapter()))) {
                throw new IOException("Invalid chapter file " + file);
            }
            chapters.add(entry.chapter());
            quests.addAll(entry.quests());
        }
        var groups = new ArrayList<GroupFile>();
        for (Path file : list(source.resolve(REWARD_GROUPS))) {
            var entry = read(file, GroupFile.class);
            if (entry.group() == null) throw new IOException("Invalid reward group file " + file);
            groups.add(entry);
        }
        groups.sort(Comparator.comparingInt(GroupFile::order));
        if (header.questOrder() != null) {
            var order = new HashMap<String, Integer>();
            for (int i = 0; i < header.questOrder().size(); i++) {
                order.putIfAbsent(header.questOrder().get(i), i);
            }
            quests.sort(Comparator.comparingInt(quest -> order.getOrDefault(quest.id(), Integer.MAX_VALUE)));
        }
        var pack = header.pack().withRewardGroups(groups.stream().map(GroupFile::group).toList());
        return QuestBook.validateEdited(new QuestBook(pack, chapters, quests));
    }

    private static List<Path> list(Path directory) throws IOException {
        if (Files.notExists(directory)) return List.of();
        try (var entries = Files.list(directory)) {
            return entries.filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".snbt"))
                    .sorted().toList();
        }
    }

    private static <T> T read(Path file, Class<T> type) throws IOException, CommandSyntaxException {
        return QuestBook.JSON.fromJson(parse(Files.readString(file)), type);
    }

    public static QuestBook decode(String text) throws CommandSyntaxException {
        return QuestBook.JSON.fromJson(parse(text), QuestBook.class);
    }

    private static JsonElement parse(String text) throws CommandSyntaxException {
        return NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, TagParser.parseTag(text));
    }

    public static String encode(QuestBook book) {
        return snbt(book);
    }

    private static String snbt(Object value) {
        var tag = JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, QuestBook.JSON.toJsonTree(value));
        return new SnbtPrinterTagVisitor().visit(tag) + "\n";
    }

    public static synchronized void save(Path catalog, QuestBook book) throws IOException {
        Files.createDirectories(catalog.getParent());
        Path stage = Files.createTempDirectory(catalog.getParent(), ".catalog-stage-");
        Path previous = previous(catalog);

        try {
            writeCatalog(stage, book);
            if (Files.exists(catalog)) {
                deleteTree(previous);
                move(catalog, previous);
            }
            try {
                move(stage, catalog);
            } catch (IOException exception) {
                if (Files.notExists(catalog) && Files.exists(previous)) {
                    try {
                        move(previous, catalog);
                    } catch (IOException restoreFailure) {
                        exception.addSuppressed(restoreFailure);
                    }
                }
                throw exception;
            }
            clean(previous);
        } finally {
            clean(stage);
        }
    }

    private static void writeCatalog(Path folder, QuestBook book) throws IOException {
        var header = new PackFile(book.pack().withRewardGroups(List.of()),
                book.quests().stream().map(QuestBook.Quest::id).toList());
        Files.writeString(folder.resolve(PACK), snbt(header));
        var chapters = Files.createDirectory(folder.resolve(CHAPTERS));
        var groups = Files.createDirectory(folder.resolve(REWARD_GROUPS));
        var byChapter = book.quests().stream().collect(Collectors.groupingBy(QuestBook.Quest::chapter));
        for (var chapter : book.chapters()) {
            var entry = new ChapterFile(chapter, byChapter.getOrDefault(chapter.id(), List.of()));
            String id = chapter.id();
            Files.writeString(chapters.resolve(fileName(id, id)), snbt(entry));
        }
        var rewardGroups = book.pack().rewardGroups();
        for (int i = 0; i < rewardGroups.size(); i++) {
            var group = rewardGroups.get(i);
            String identity = group.sourceId().isEmpty() ? "name:" + group.name() : "source:" + group.sourceId();
            Files.writeString(groups.resolve(fileName(group.name(), identity)), snbt(new GroupFile(i, group)));
        }
    }

    private static String fileName(String label, String identity) {
        String stem = label.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-");
        stem = stem.substring(0, Math.min(36, stem.length()));
        return stem + "-" + UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)) + ".snbt";
    }

    private static Path previous(Path catalog) {
        return catalog.resolveSibling(".catalog-previous");
    }

    private static void move(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target);
        }
    }

    private static void deleteTree(Path directory) throws IOException {
        if (Files.notExists(directory)) return;
        try (var paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
        }
    }

    private static void clean(Path directory) {
        try {
            deleteTree(directory);
        } catch (IOException exception) {
            LOGGER.warn("Could not clean up quest catalog directory {}", directory, exception);
        }
    }
}
