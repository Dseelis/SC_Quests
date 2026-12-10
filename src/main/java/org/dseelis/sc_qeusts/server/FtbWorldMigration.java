package org.dseelis.sc_qeusts.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.serialization.JsonOps;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.dseelis.sc_qeusts.integration.ftb.FtbSnbt;
import org.dseelis.sc_qeusts.network.TerritoryNetwork;
import org.dseelis.sc_qeusts.quest.QuestBook;
import org.dseelis.sc_qeusts.quest.QuestCatalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class FtbWorldMigration {
    private static final String IMPORT_PREFIX = "ftb_import:quest/";
    private static final UUID SHARED_REWARD = new UUID(0, 0);
    private static final int MAX_FILES = 4096;
    private static final long MAX_BYTES = 32_000_000;

    private record Input(Map<UUID, String> players, Map<UUID, JsonObject> parties,
                         Map<UUID, JsonObject> quests, Map<UUID, JsonObject> chunks,
                         Map<String, Set<String>> rewards) {}

    private FtbWorldMigration() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("scquests")
                .then(Commands.literal("import-ftb").requires(source -> source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                        .then(Commands.literal("preview").executes(context -> run(context.getSource(), false)))
                        .then(Commands.literal("apply").executes(context -> run(context.getSource(), true)))));
    }

    private static int run(CommandSourceStack source, boolean apply) {
        MinecraftServer server = source.getServer();
        try {
            var input = load(server.getWorldPath(LevelResource.ROOT),
                    QuestCatalog.path().getParent().getParent().resolve("ftbquests/quests/chapters"));
            if (input.parties().isEmpty() && input.quests().isEmpty() && input.chunks().isEmpty()) {
                source.sendFailure(Component.translatable("commands.sc_qeusts.ftb.empty"));
                return 0;
            }
            var report = migrate(server, input, QuestServer.catalog(server), apply);
            source.sendSuccess(() -> Component.translatable("commands.sc_qeusts.ftb.summary",
                    Component.translatable(apply ? "commands.sc_qeusts.ftb.applied" : "commands.sc_qeusts.ftb.preview"),
                    report.teams, report.progress, report.receipts, report.chunks, report.forced, report.skipped), false);
            report.notes.forEach(note -> source.sendSuccess(() -> note, false));
            return report.teams + report.progress + report.receipts + report.chunks;
        } catch (IOException | IllegalArgumentException exception) {
            source.sendFailure(Component.translatable("commands.sc_qeusts.ftb.failed", exception.getMessage()));
            return 0;
        }
    }

    private static Input load(Path world, Path chapters) throws IOException {
        var reader = new Reader();
        var players = new HashMap<UUID, String>();
        reader.byId(world.resolve("ftbteams/player")).forEach((id, data) -> {
            if ("player".equals(text(data.get("type")))) players.put(id, text(data.get("player_name")));
        });
        var parties = reader.byId(world.resolve("ftbteams/party"));
        var quests = reader.byId(world.resolve("ftbquests"));
        var chunks = reader.byId(world.resolve("ftbchunks"));
        var rewards = new HashMap<String, Set<String>>();
        for (var file : reader.files(chapters, true)) {
            for (var entry : array(reader.read(file).get("quests"))) {
                if (!entry.isJsonObject()) continue;
                var quest = entry.getAsJsonObject();
                var id = hex(quest.get("id"));
                if (id.isEmpty()) continue;
                var ids = new HashSet<String>();
                for (var reward : array(quest.get("rewards"))) {
                    if (reward.isJsonObject()) {
                        var rewardId = hex(reward.getAsJsonObject().get("id"));
                        ids.add(rewardId);
                    }
                }
                rewards.put(id, ids);
            }
        }
        return new Input(players, parties, quests, chunks, rewards);
    }

    private static Report migrate(MinecraftServer server, Input input, QuestBook book, boolean apply) {
        var report = new Report();
        var progress = QuestProgress.get(server);
        var teams = apply ? progress.teams : new QuestTeams(progress.teams.save());
        var partyNames = new HashMap<UUID, QuestTeams.Team>();
        input.parties().forEach((id, data) -> {
            var owner = uuid(text(data.get("owner")));
            if (!"party".equals(text(data.get("type"))) || owner == null) {
                report.skip("team", id);
                return;
            }
            var members = new LinkedHashMap<UUID, String>();
            members.put(owner, playerName(input, owner));
            for (var rank : object(data.get("ranks")).entrySet()) {
                UUID member = uuid(rank.getKey());
                if (member != null && Set.of("owner", "officer", "member").contains(text(rank.getValue()))) {
                    members.putIfAbsent(member, playerName(input, member));
                }
            }
            var name = text(object(data.get("properties")).get("ftbteams:display_name"));
            var existing = teams.fromFtb(id);
            var team = teams.importFtb(id, name, members);
            if (team == null) report.skip("team", id);
            else {
                partyNames.put(id, team);
                if (existing == null) report.teams++;
            }
        });

        var imported = book.quests().stream().filter(quest -> quest.id().startsWith(IMPORT_PREFIX)).toList();
        var knownTaskIds = new HashSet<String>();
        for (var quest : imported) {
            quest.tasks().forEach(task -> knownTaskIds.add(task.id()));
        }
        var knownRewards = new HashSet<String>();
        input.rewards().values().forEach(knownRewards::addAll);
        for (var entry : input.quests().entrySet()) {
            UUID id = entry.getKey();
            var team = partyNames.get(id);
            if (team == null && !isPersonal(server, input, id)) {
                report.skip("progress", id);
                continue;
            }
            var data = entry.getValue();
            if (!id.equals(uuid(text(data.get("uuid"))))) {
                report.skip("progress", id);
                continue;
            }
            var counts = hexKeys(data.get("task_progress"));
            var completed = hexKeys(data.get("completed"));
            var claimed = claimedRewards(data.get("claimed_rewards"));
            if (!knownTaskIds.containsAll(counts.keySet()) || imported.isEmpty() && !completed.isEmpty()) {
                report.skip("progress", id);
            }
            if (claimed.values().stream().anyMatch(ids -> !knownRewards.containsAll(ids))) report.skip("reward", id);

            for (var quest : imported) {
                var original = quest.id().substring(IMPORT_PREFIX.length());
                var complete = completed.getOrDefault(original, 0L) > 0;
                var goals = new HashMap<String, Integer>();
                for (var task : quest.tasks()) {
                    long count = counts.getOrDefault(task.id(), 0L);
                    if (count > 0) goals.put(task.id(), (int) Math.min(task.count(), count));
                }
                if (!complete && goals.isEmpty()) continue;
                var rewardIds = input.rewards().get(original);
                if (quest.rules().repeatSeconds() > 0) {
                    report.skip("repeat", quest.id());
                    continue;
                }
                Set<UUID> members = team == null ? Set.of(id) : team.members.keySet();
                if (QuestBook.hasRewards(quest) && rewardIds != null && !rewardIds.isEmpty()
                        && members.stream().anyMatch(player -> rewardCount(rewardIds, claimed, player) > 0
                            && rewardCount(rewardIds, claimed, player) < rewardIds.size())) {
                    report.skip("reward", quest.id());
                    continue;
                }
                if (complete && QuestBook.hasRewards(quest) && (rewardIds == null || rewardIds.isEmpty() || rewardIds.contains(""))) {
                    report.skip("reward", quest.id());
                    continue;
                }

                if (progress.read(id, team, quest.id()).isEmpty()) {
                    report.progress++;
                    if (apply) {
                        var state = progress.edit(id, team, quest.id());
                        if (complete) {
                            state.putBoolean("complete", true);
                            state.putLong("completedAt", server.overworld().getGameTime());
                        }
                        if (!goals.isEmpty()) {
                            var targetCounts = QuestProgress.child(state, "counts");
                            goals.forEach(targetCounts::putInt);
                        }
                    }
                }
                if (complete && QuestBook.hasRewards(quest) && rewardIds != null && !rewardIds.isEmpty()) {
                    for (UUID player : members) {
                        if (rewardCount(rewardIds, claimed, player) == rewardIds.size()
                                && !progress.claimed(player, team, quest.id())) {
                            report.receipts++;
                            if (apply) progress.edit(player, null, quest.id()).putBoolean("claimed", true);
                        }
                    }
                }
            }
        }

        var imports = new ArrayList<QuestTerritory.FtbClaim>();
        input.chunks().forEach((id, data) -> {
            var dimensions = object(data.get("chunks"));
            if (dimensions.isEmpty()) return;
            var team = partyNames.get(id);
            if (team == null && isPersonal(server, input, id)) {
                var existing = teams.fromFtb(id);
                var members = Map.of(id, playerName(input, id));
                team = teams.importFtb(id, playerName(input, id), members);
                if (team != null && existing == null) report.teams++;
            }
            if (team == null) {
                report.skip("claims", id);
                return;
            }
            String teamName = team.name;
            dimensions.forEach((dimension, value) -> {
                for (var chunk : array(value)) {
                    var fields = object(chunk);
                    long x = number(fields.get("x"), Long.MAX_VALUE);
                    long z = number(fields.get("z"), Long.MAX_VALUE);
                    int limit = TerritoryNetwork.MAX_CHUNK_COORDINATE;
                    if (x < -limit || x > limit || z < -limit || z > limit) {
                        report.skip("claims", id);
                        continue;
                    }
                    long expiry = number(fields.get("expiry_time"), 0);
                    boolean forced = number(fields.get("force_loaded"), 0) > 0
                            && (expiry == 0 || expiry > System.currentTimeMillis());
                    imports.add(new QuestTerritory.FtbClaim(dimension, (int) x, (int) z, teamName, forced));
                }
            });
        });
        var claims = QuestTerritory.importFtb(server, imports, apply);
        report.chunks = claims.added();
        report.forced = claims.forced();
        report.skipped += claims.skipped();
        if (claims.skipped() > 0) report.notes.add(Component.translatable("commands.sc_qeusts.ftb.claim_skips", claims.skipped()));
        if (apply && report.teams > 0) progress.setDirty();
        return report;
    }

    private static boolean isPersonal(MinecraftServer server, Input input, UUID id) {
        return !input.parties().containsKey(id) && (input.players().containsKey(id)
                || Files.isRegularFile(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat")));
    }

    private static String playerName(Input input, UUID id) {
        var name = input.players().getOrDefault(id, "");
        return name.isBlank() ? "FTB-" + id.toString().substring(0, 8) : name;
    }

    private static int rewardCount(Set<String> ids, Map<UUID, Set<String>> receipts, UUID player) {
        var personal = receipts.getOrDefault(player, Set.of());
        var shared = receipts.getOrDefault(SHARED_REWARD, Set.of());
        return (int) ids.stream().filter(id -> personal.contains(id) || shared.contains(id)).count();
    }

    private static Map<UUID, Set<String>> claimedRewards(JsonElement element) {
        var result = new HashMap<UUID, Set<String>>();
        object(element).forEach((key, value) -> {
            var pair = key.split(":", 2);
            if (pair.length != 2 || number(value, 0) <= 0) return;
            var player = uuid(pair[0]);
            var reward = hex(pair[1]);
            if (player != null && !reward.isEmpty()) result.computeIfAbsent(player, ignored -> new HashSet<>()).add(reward);
        });
        return result;
    }

    private static Map<String, Long> hexKeys(JsonElement element) {
        var result = new HashMap<String, Long>();
        object(element).forEach((id, value) -> result.put(hex(id), number(value, 0)));
        return result;
    }

    private static String hex(JsonElement value) {
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            return Long.toHexString(value.getAsLong());
        }
        return hex(text(value));
    }

    private static String hex(String input) {
        String value = input.toLowerCase(Locale.ROOT);
        return value.matches("[0-9a-f]{1,16}") ? value.replaceFirst("^0+(?!$)", "") : "";
    }

    private static UUID uuid(String input) {
        String clean = input.replace("-", "");
        if (!clean.matches("(?i)[0-9a-f]{32}")) return null;
        return UUID.fromString(clean.replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5"));
    }

    private static Map<String, JsonElement> object(JsonElement value) {
        if (value == null || !value.isJsonObject()) return Map.of();
        return value.getAsJsonObject().asMap();
    }

    private static List<JsonElement> array(JsonElement value) {
        return value != null && value.isJsonArray() ? value.getAsJsonArray().asList() : List.of();
    }

    private static String text(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
    }

    private static long number(JsonElement value, long fallback) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() ? value.getAsLong() : fallback;
    }

    private static final class Report {
        int teams, progress, receipts, chunks, forced, skipped;
        final List<Component> notes = new ArrayList<>();

        void skip(String kind, Object id) {
            skipped++;
            if (notes.size() < 12) notes.add(Component.translatable("commands.sc_qeusts.ftb.skip_" + kind, id.toString()));
        }
    }

    private static final class Reader {
        private long bytes;
        private int files;

        List<Path> files(Path directory, boolean recursive) throws IOException {
            if (!Files.isDirectory(directory)) return List.of();
            try (var paths = Files.walk(directory, recursive ? 8 : 1)) {
                var result = paths.filter(path -> path.getFileName().toString().endsWith(".snbt"))
                        .filter(path -> Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        .limit(MAX_FILES + 1L).sorted().toList();
                if (result.size() > MAX_FILES - files) throw new IOException("Too many FTB files");
                files += result.size();
                return result;
            }
        }

        Map<UUID, JsonObject> byId(Path directory) throws IOException {
            var results = new LinkedHashMap<UUID, JsonObject>();
            for (var file : files(directory, false)) {
                String filename = file.getFileName().toString();
                var id = uuid(filename.substring(0, filename.length() - 5));
                if (id != null) results.put(id, read(file));
            }
            return results;
        }

        JsonObject read(Path file) throws IOException {
            long size = Files.size(file);
            if (size > 4_000_000 || size > MAX_BYTES - bytes) throw new IOException("FTB files exceed the import size limit");
            bytes += size;
            try {
                return NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, FtbSnbt.parse(Files.readString(file))).getAsJsonObject();
            } catch (RuntimeException exception) {
                throw new IOException(file.getFileName() + ": " + exception.getMessage(), exception);
            }
        }
    }
}
