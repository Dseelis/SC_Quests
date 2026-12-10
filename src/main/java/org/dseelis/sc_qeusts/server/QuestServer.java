package org.dseelis.sc_qeusts.server;

import org.dseelis.sc_qeusts.quest.QuestDataException;
import org.dseelis.sc_qeusts.Sc_qeusts;
import org.dseelis.sc_qeusts.config.QuestSettings;
import org.dseelis.sc_qeusts.integration.ftb.QuestFtbFilters;
import org.dseelis.sc_qeusts.network.QuestNetwork;
import org.dseelis.sc_qeusts.quest.QuestBook;
import org.dseelis.sc_qeusts.quest.QuestCatalog;

import com.mojang.logging.LogUtils;
import com.mojang.brigadier.StringReader;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;

public final class QuestServer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<MinecraftServer, QuestServer> SERVERS = new WeakHashMap<>();
    private final Map<UUID, QuestBook.View> lastSent = new HashMap<>();
    private final Map<UUID, RequestBudget> requestBudgets = new HashMap<>();
    private final Map<UUID, EditorUpload> uploads = new HashMap<>();
    private ResourceManager resources;
    private long revision;
    private QuestBook book = QuestBook.EMPTY;
    private Map<String, QuestBook.Quest> quests = Map.of();
    private Set<String> hiddenChapters = Set.of();
    private Map<QuestBook.Task, Predicate<ItemStack>> itemFilters = Map.of();

    static QuestBook catalog(MinecraftServer server) throws IOException {
        synchronized (SERVERS) {
            var loaded = SERVERS.get(server);
            if (loaded != null && loaded.resources == server.getResourceManager()) return loaded.book;
        }
        var source = QuestCatalog.source(server);
        if (Files.notExists(source)) return QuestBook.load(server.getResourceManager());
        try {
            return QuestCatalog.load(source);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
            throw new IOException("Invalid SC Quests catalog", exception);
        }
    }

    private static QuestServer forPlayer(ServerPlayer player) {
        return forServer(player.level().getServer());
    }

    private static QuestServer forServer(MinecraftServer server) {
        QuestServer state;
        synchronized (SERVERS) {
            state = SERVERS.computeIfAbsent(server, key -> new QuestServer());
        }
        if (state.resources != server.getResourceManager()) {
            state.resources = server.getResourceManager();
            var config = QuestCatalog.path();
            var source = QuestCatalog.source(server);
            if (!Files.notExists(source)) {
                try {
                    var loaded = QuestCatalog.load(source);
                    state.install(loaded, parseItemFilters(server, loaded));
                    if (!source.equals(config) && Files.notExists(config)) {
                        try {
                            QuestCatalog.save(config, loaded);
                            LOGGER.info("Moved quest catalog data from {} into {}", source, config);
                        } catch (IOException exception) {
                            LOGGER.error("Could not migrate quest catalog to {}", config, exception);
                        }
                    }
                } catch (IOException | com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException exception) {
                    LOGGER.error("Could not load {}", source, exception);
                }
            } else {
                try {
                    var loaded = QuestBook.load(state.resources);
                    state.install(loaded, parseItemFilters(server, loaded));
                } catch (RuntimeException exception) {
                    LOGGER.error("Could not load quest datapacks", exception);
                }
            }
        }
        return state;
    }

    private void install(QuestBook loaded, Map<QuestBook.Task, Predicate<ItemStack>> filters) {
        book = loaded;
        var hidden = new HashSet<String>();
        loaded.chapters().stream().filter(chapter -> chapter.look().hidden()).forEach(chapter -> hidden.add(chapter.id()));
        hiddenChapters = Set.copyOf(hidden);
        itemFilters = filters;
        Map<String, QuestBook.Quest> index = new HashMap<>();
        book.quests().forEach(quest -> index.put(quest.id(), quest));
        quests = Map.copyOf(index);
        revision++;
    }

    private static Map<QuestBook.Task, Predicate<ItemStack>> parseItemFilters(MinecraftServer server, QuestBook book) {
        var parser = new ItemParser(server.registryAccess());
        Map<QuestBook.Task, Predicate<ItemStack>> filters = new HashMap<>();
        for (var group : book.pack().rewardGroups()) {
            for (var reward : group.items()) {
                QuestBook.rewardStack(reward, server.registryAccess());
            }
        }
        for (var quest : book.quests()) {
            for (var reward : quest.rewards()) {
                QuestBook.rewardStack(reward, server.registryAccess());
            }
            for (var task : quest.tasks()) {
                if (task.components().isEmpty()) {
                    continue;
                }
                if (task.ftbFilter()) {
                    try {
                        filters.put(task, QuestFtbFilters.parse(task.components().substring(QuestFtbFilters.PREFIX.length()),
                                server.registryAccess()));
                    } catch (IllegalArgumentException exception) {
                        var error = new QuestDataException("task_ftb_filter", task.id(), quest.id(), QuestDataException.detail(exception));
                        error.initCause(exception);
                        throw error;
                    }
                    continue;
                }
                var reader = new StringReader(task.target() + task.components());
                try {
                    var parsed = parser.parse(reader);
                    if (reader.canRead()) {
                        throw new QuestDataException("task_components_trailing", task.id());
                    }
                    var components = parsed.components().entrySet();
                    filters.put(task, stack -> components.stream().allMatch(entry ->
                            Objects.equals(stack.get(entry.getKey()), entry.getValue().orElse(null))));
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
                    var error = new QuestDataException("task_components", task.id(), quest.id(), QuestDataException.detail(exception));
                    error.initCause(exception);
                    throw error;
                }
            }
        }
        return Map.copyOf(filters);
    }

    public static boolean canEdit(ServerPlayer player) {
        return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) || player.level().getServer().isSingleplayerOwner(new NameAndId(player.getGameProfile()));
    }

    public static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) {
            MinecraftServer server = player.level().getServer();
            QuestTeams.Team team = QuestProgress.get(server).teams.team(player.getUUID());
            List<ServerPlayer> members = onlineMembers(player, team);
            if (members.getFirst() == player) {
                QuestServer state = forPlayer(player);
                var view = state.evaluate(player, members);
                var progress = QuestProgress.get(server);
                for (QuestBook.Quest quest : state.book.quests()) {
                    var status = view.status().get(quest.id());
                    if (state.permanentlyHidden(quest) || !status.complete() || !QuestBook.hasRewards(quest)) {
                        continue;
                    }
                    for (ServerPlayer member : members) {
                        if (quest.rules().autoClaim()) {
                            claim(member, progress, team, quest, status, "");
                        } else if (quest.rules().rewardMode() == QuestBook.RewardMode.ALL) {
                            claimAutomaticItems(member, progress, team, quest);
                        }
                    }
                }
            }
        }
    }

    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            QuestProgress progress = QuestProgress.get(player.level().getServer());
            if (progress.teams.refreshName(player.getUUID(), player.getGameProfile().name())) {
                progress.setDirty();
            }
            if (progress.firstJoin(player.getUUID()) && QuestSettings.GIVE_ON_FIRST_JOIN.get()) {
                giveBook(player);
            }
        }
    }

    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered() && event.getEntity() instanceof ServerPlayer player
                && QuestSettings.GIVE_AFTER_DEATH.get()) {
            giveBook(player);
        }
    }

    private static void giveBook(ServerPlayer player) {
        var item = Sc_qeusts.QUEST_BOOK.get();
        if (player.getInventory().countItem(item) == 0) {
            var stack = item.getDefaultInstance();
            player.getInventory().add(stack);
            if (!stack.isEmpty()) {
                var drop = player.drop(stack, false);
                if (drop != null) {
                    drop.setTarget(player.getUUID());
                    drop.setNoPickUpDelay();
                }
            }
        }
    }

    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            QuestServer state = forPlayer(player);
            state.lastSent.remove(player.getUUID());
            state.requestBudgets.remove(player.getUUID());
            state.uploads.remove(player.getUUID());
        }
    }

    public static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.getCrafting().isEmpty()) {
            ItemStack stack = event.getCrafting();
            String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            forPlayer(player).record(player, QuestBook.TaskType.CRAFT, item, stack.getCount(), stack);
        }
    }

    public static void killed(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            String type = BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType()).toString();
            forPlayer(player).record(player, QuestBook.TaskType.KILL, type, 1, ItemStack.EMPTY);
        }
    }

    static boolean allowRequest(ServerPlayer player, boolean read) {
        int tick = player.level().getServer().getTickCount();
        return forPlayer(player).requestBudgets.computeIfAbsent(player.getUUID(), ignored -> new RequestBudget(tick))
                .tryAcquire(tick, read);
    }

    public static void handle(ServerPlayer player, QuestNetwork.Request request) {
        boolean read = request.action() == QuestNetwork.Action.OPEN || request.action() == QuestNetwork.Action.REFRESH;
        if (!allowRequest(player, read)) return;
        QuestServer state = forPlayer(player);
        UUID id = player.getUUID();
        if (read) {
            state.send(player, state.evaluate(player), false);
            return;
        }

        switch (request.action()) {
            case TEAM_CREATE, TEAM_INVITE, TEAM_JOIN, TEAM_LEAVE, TEAM_COLOR, TEAM_ICON, TEAM_TRUST, TEAM_UNTRUST -> {
                state.changeTeam(player, request);
                return;
            }
            case RESET_QUEST, RESET_CHAPTER -> {
                if (canEdit(player)) {
                    state.resetProgress(player, request.quest(), request.action() == QuestNetwork.Action.RESET_CHAPTER);
                }
                return;
            }
            case COMPLETE_QUEST -> {
                if (canEdit(player)) {
                    state.completeProgress(player, request.quest());
                }
                return;
            }
            case CLAIM_ALL -> {
                QuestProgress progress = QuestProgress.get(player.level().getServer());
                QuestBook.View view = state.evaluate(player);
                QuestTeams.Team team = progress.teams.team(id);
                boolean changed = false;
                for (QuestBook.Quest quest : state.book.quests()) {
                    if (!state.permanentlyHidden(quest) && quest.rules().rewardMode() != QuestBook.RewardMode.CHOICE
                            && !quest.rules().excludeFromBulk()) {
                        changed |= claim(player, progress, team, quest, view.status().get(quest.id()), "");
                    }
                }
                state.send(player, changed ? state.evaluate(player) : view, false);
                return;
            }
            default -> {}
        }

        QuestBook.Quest quest = state.quests.get(request.quest());
        if (quest == null || state.permanentlyHidden(quest)) {
            return;
        }
        QuestBook.View view = state.evaluate(player);
        QuestBook.Status status = view.status().get(quest.id());
        QuestProgress progress = QuestProgress.get(player.level().getServer());
        QuestTeams.Team team = progress.teams.team(id);
        boolean changed = switch (request.action()) {
            case CHECK, SUBMIT_ITEM -> {
                for (QuestBook.Task task : quest.tasks()) {
                    if (!task.id().equals(request.task()) || !status.active().contains(task.id())
                            || status.concealed().contains(task.id())) continue;
                    int previous = status.counts().get(task.id());
                    int added = request.action() == QuestNetwork.Action.CHECK && task.type() == QuestBook.TaskType.CHECK
                            ? 1 : request.action() == QuestNetwork.Action.SUBMIT_ITEM && task.consume()
                            ? state.submit(player, task, task.count() - previous) : 0;
                    if (added > 0) {
                        QuestProgress.child(progress.edit(id, team, quest.id()), "counts").putInt(task.id(), previous + added);
                    }
                    yield added > 0;
                }
                yield false;
            }
            case CLAIM -> claim(player, progress, team, quest, status, request.task());
            case REPEAT -> {
                if (status.repeatWait() == 0) {
                    var data = progress.edit(id, team, quest.id());
                    data.remove("counts");
                    data.remove("revealed");
                    data.remove("complete");
                    data.remove("completedAt");
                    data.remove("cycleRewards");
                    data.putBoolean("repeated", true);
                    yield true;
                }
                yield false;
            }
            default -> throw new IllegalStateException("Unexpected quest action " + request.action());
        };
        state.send(player, changed ? state.evaluate(player) : view, false);
    }

    private boolean permanentlyHidden(QuestBook.Quest quest) {
        return hiddenChapters.contains(quest.chapter()) || quest.rules().permanentlyHidden();
    }

    private void resetProgress(ServerPlayer player, String target, boolean chapter) {
        var affected = book.quests().stream().filter(quest -> (chapter ? quest.chapter() : quest.id()).equals(target)).toList();
        if (affected.isEmpty()) {
            return;
        }
        var progress = QuestProgress.get(player.level().getServer());
        UUID id = player.getUUID();
        var team = progress.teams.team(id);
        affected.forEach(quest -> progress.reset(id, team, quest.id()));
        syncProgress(player, team);
        player.sendSystemMessage(Component.translatable("screen.sc_qeusts.reset_done", affected.size()));
    }

    private void completeProgress(ServerPlayer player, String target) {
        var quest = quests.get(target);
        if (quest == null) {
            return;
        }
        var server = player.level().getServer();
        var progress = QuestProgress.get(server);
        UUID id = player.getUUID();
        var team = progress.teams.team(id);
        if (progress.read(id, team, target).getBooleanOr("complete", false)) {
            return;
        }
        markCompleted(progress.edit(id, team, target), server.overworld().getGameTime());
        syncProgress(player, team);
        player.sendSystemMessage(Component.translatable("screen.sc_qeusts.mark_completed_done"));
    }

    private void syncProgress(ServerPlayer player, QuestTeams.Team team) {
        var members = onlineMembers(player, team);
        for (var member : members) {
            send(member, evaluate(member, members, false), true);
        }
    }

    private static void markCompleted(CompoundTag state, long gameTime) {
        state.putBoolean("complete", true);
        state.putLong("completedAt", gameTime);
        state.remove("adminReset");
    }

    private void changeTeam(ServerPlayer player, QuestNetwork.Request request) {
        MinecraftServer server = player.level().getServer();
        QuestProgress progress = QuestProgress.get(server);
        QuestTeams teams = progress.teams;
        UUID id = player.getUUID();
        String username = player.getGameProfile().name();
        String input = request.quest().strip();
        ServerPlayer target = request.action() == QuestNetwork.Action.TEAM_INVITE || request.action() == QuestNetwork.Action.TEAM_TRUST
                ? server.getPlayerList().getPlayerByName(input) : null;
        var previousTeam = teams.team(id);
        QuestTeams.Notice notice = switch (request.action()) {
            case TEAM_CREATE -> teams.create(id, username, input);
            case TEAM_INVITE -> teams.invite(id, target);
            case TEAM_JOIN -> teams.join(id, username, input);
            case TEAM_LEAVE -> teams.leave(id);
            case TEAM_COLOR -> teams.style(id, input, false);
            case TEAM_ICON -> teams.style(id, input, true);
            case TEAM_TRUST -> teams.trust(id, target, null);
            case TEAM_UNTRUST -> teams.trust(id, null, input);
            default -> throw new IllegalStateException("Unexpected team action " + request.action());
        };
        switch (notice) {
            case CREATED, JOINED, LEFT, STYLE_UPDATED, TRUST_UPDATED -> {
                if (notice == QuestTeams.Notice.LEFT && previousTeam.members.isEmpty()) {
                    QuestTerritory.removeTeam(server, previousTeam.name);
                }
                progress.setDirty();
                send(player, evaluate(player), false);
            }
            case INVITED -> {
                progress.setDirty();
                target.sendSystemMessage(Component.translatable("screen.sc_qeusts.team.invitation",
                        username, teams.team(id).name));
            }
            default -> {}
        }
        PacketDistributor.sendToPlayer(player, new QuestNetwork.TeamNotice(notice.name().toLowerCase(Locale.ROOT)));
    }

    public static void edit(ServerPlayer player, QuestNetwork.EditChunk chunk) {
        if (!canEdit(player)) {
            editNotice(player, "denied", Component.empty());
            return;
        }
        QuestServer state = forPlayer(player);
        UUID id = player.getUUID();
        if (chunk.revision() != state.revision) {
            state.uploads.remove(id);
            if (chunk.index() == 0) {
                state.send(player, state.evaluate(player), true);
                editNotice(player, "stale", Component.empty());
            }
            return;
        }
        if (chunk.parts() < 1 || chunk.parts() > QuestNetwork.MAX_EDIT_PARTS) {
            state.uploads.remove(id);
            editNotice(player, "invalid", Component.translatable("screen.sc_qeusts.error.upload_size"));
            return;
        }
        if (chunk.index() == 0) {
            state.uploads.put(id, new EditorUpload(chunk.revision(), chunk.parts()));
        }
        EditorUpload upload = state.uploads.get(id);
        if (upload == null || upload.revision != chunk.revision() || upload.parts != chunk.parts()
                || upload.next != chunk.index() || upload.text.length() + chunk.data().length() > QuestNetwork.MAX_VIEW_SIZE) {
            state.uploads.remove(id);
            editNotice(player, "invalid", Component.translatable("screen.sc_qeusts.error.upload_incomplete"));
            return;
        }

        upload.text.append(chunk.data());
        if (++upload.next < upload.parts) {
            return;
        }
        state.uploads.remove(id);
        String json = upload.text.toString();
        if (json.getBytes(StandardCharsets.UTF_8).length > QuestNetwork.MAX_VIEW_SIZE) {
            editNotice(player, "invalid", Component.translatable("screen.sc_qeusts.error.upload_limit"));
            return;
        }
        QuestBook loaded;
        Map<QuestBook.Task, Predicate<ItemStack>> filters;
        try {
            loaded = QuestBook.readEdit(json, state.book.pack());
            filters = parseItemFilters(player.level().getServer(), loaded);
            Map<String, QuestBook.Status> largest = new LinkedHashMap<>();
            for (QuestBook.Quest quest : loaded.quests()) {
                Map<String, Integer> counts = new LinkedHashMap<>();
                quest.tasks().forEach(task -> counts.put(task.id(), task.count()));
                largest.put(quest.id(), new QuestBook.Status(false, false, false, counts, counts.keySet(), counts.keySet(), 0));
            }
            var trial = new QuestBook.View(loaded, largest, QuestProgress.get(player.level().getServer()).teams.view(id), false, Long.MAX_VALUE);
            if (QuestBook.JSON.toJson(trial).getBytes(StandardCharsets.UTF_8).length > QuestNetwork.MAX_VIEW_SIZE) {
                editNotice(player, "large", Component.empty());
                return;
            }
            QuestCatalog.save(QuestCatalog.path(), loaded);
        } catch (IOException exception) {
            LOGGER.error("Could not save quest catalog", exception);
            editNotice(player, "io", Component.empty());
            return;
        } catch (RuntimeException exception) {
            LOGGER.debug("Rejected quest catalog upload", exception);
            editNotice(player, "invalid", QuestDataException.detail(exception));
            return;
        }
        state.install(loaded, filters);
        state.send(player, state.evaluate(player), true);
        editNotice(player, "saved", Component.empty());
    }

    private static void editNotice(ServerPlayer player, String key, Component detail) {
        PacketDistributor.sendToPlayer(player, new QuestNetwork.EditNotice(key, detail));
    }

    private static final class RequestBudget {
        private static final int BURST = 8;
        private static final int REFILL_TICKS = 4;
        private static final int READ_INTERVAL_TICKS = 10;
        private int available = BURST;
        private int refillTick;
        private int lastReadTick;

        private RequestBudget(int tick) {
            refillTick = tick;
            lastReadTick = tick - READ_INTERVAL_TICKS;
        }

        private boolean tryAcquire(int tick, boolean read) {
            if (read && tick - lastReadTick < READ_INTERVAL_TICKS) return false;
            int refills = (tick - refillTick) / REFILL_TICKS;
            if (refills > 0) {
                available = Math.min(BURST, available + refills);
                refillTick += refills * REFILL_TICKS;
            }
            if (available == 0) return false;
            available--;
            if (read) lastReadTick = tick;
            return true;
        }
    }

    private static final class EditorUpload {
        final long revision;
        final int parts;
        final StringBuilder text = new StringBuilder();
        int next;

        EditorUpload(long revision, int parts) {
            this.revision = revision;
            this.parts = parts;
        }
    }

    private static boolean claim(ServerPlayer player, QuestProgress progress, QuestTeams.Team team, QuestBook.Quest quest,
                              QuestBook.Status status, String choice) {
        UUID id = player.getUUID();
        if (!status.unlocked() || !status.complete() || !QuestBook.hasRewards(quest) || progress.claimed(id, team, quest.id())) {
            return false;
        }
        List<QuestBook.Reward> items = quest.rewards();
        switch (quest.rules().rewardMode()) {
            case CHOICE -> {
                int index;
                try {
                    index = Integer.parseInt(choice);
                } catch (NumberFormatException ignored) {
                    return false;
                }
                if (index < 0 || index >= items.size()) return false;
                items = List.of(items.get(index));
            }
            case WEIGHTED -> {
                long total = items.stream().mapToLong(QuestBook.Reward::weight).sum();
                long roll = (long) (player.getRandom().nextDouble() * total);
                for (QuestBook.Reward item : items) {
                    roll -= item.weight();
                    if (roll < 0) {
                        items = List.of(item);
                        break;
                    }
                }
            }
            case ALL -> {
                var delivered = progress.rewardData(id, team, quest.id(), false).getCompoundOrEmpty("automaticItems");
                items = items.stream().filter(reward -> !reward.autoClaim() || !delivered.getBooleanOr(reward.id(), false)).toList();
            }
        }
        progress.rewardData(id, team, quest.id(), true).putBoolean("claimed", true);
        grant(player, items, quest.xp(), quest.levels());
        return true;
    }

    private static void claimAutomaticItems(ServerPlayer player, QuestProgress progress, QuestTeams.Team team, QuestBook.Quest quest) {
        UUID id = player.getUUID();
        var data = progress.rewardData(id, team, quest.id(), false);
        if (data.getBooleanOr("claimed", false)) {
            return;
        }
        var delivered = data.getCompoundOrEmpty("automaticItems");
        var outstanding = quest.rewards().stream().filter(QuestBook.Reward::autoClaim)
                .filter(reward -> !delivered.getBooleanOr(reward.id(), false)).toList();
        if (outstanding.isEmpty()) {
            return;
        }
        data = progress.rewardData(id, team, quest.id(), true);
        var updated = QuestProgress.child(data, "automaticItems");
        outstanding.forEach(reward -> updated.putBoolean(reward.id(), true));
        if (quest.xp() == 0 && quest.levels() == 0 && quest.rewards().stream().allMatch(QuestBook.Reward::autoClaim)) {
            data.putBoolean("claimed", true);
        }
        grant(player, outstanding, 0, 0);
    }

    private static void grant(ServerPlayer player, List<QuestBook.Reward> rewards, int xp, int levels) {
        for (QuestBook.Reward reward : rewards) {
            ItemStack stack = QuestBook.rewardStack(reward, player.registryAccess());
            int remaining = reward.count();
            while (remaining > 0) {
                int count = Math.min(remaining, stack.getMaxStackSize());
                ItemStack delivered = stack.copyWithCount(count);
                player.getInventory().add(delivered);
                if (!delivered.isEmpty()) {
                    var drop = player.drop(delivered, false);
                    if (drop != null) {
                        drop.setTarget(player.getUUID());
                        drop.setNoPickUpDelay();
                    }
                }
                remaining -= count;
            }
        }
        player.giveExperiencePoints(xp);
        if (levels > 0) player.giveExperienceLevels(levels);
    }

    private int submit(ServerPlayer player, QuestBook.Task task, int needed) {
        return switch (task.type()) {
            case ITEM -> surrender(player, task, needed);
            case XP -> {
                int count = Math.min(needed, experiencePoints(player));
                if (count > 0) player.giveExperiencePoints(-count);
                yield count;
            }
            case LEVEL -> {
                int count = Math.min(needed, player.experienceLevel);
                if (count > 0) player.giveExperienceLevels(-count);
                yield count;
            }
            default -> 0;
        };
    }

    private static int experiencePoints(ServerPlayer player) {
        long level = Math.clamp(player.experienceLevel, 0, 25000);
        long base = level <= 16 ? level * level + 6 * level
                : level <= 31 ? (5 * level * level - 81 * level + 720) / 2
                : (9 * level * level - 325 * level + 4440) / 2;
        return Math.clamp(base + Math.round(player.experienceProgress * player.getXpNeededForNextLevel()), 0, Integer.MAX_VALUE);
    }

    private int surrender(ServerPlayer player, QuestBook.Task task, int desired) {
        var inventory = player.getInventory();
        int delivered = 0;
        for (int slot = 0; slot < inventory.getContainerSize() && delivered < desired; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item.isEmpty() || !matchesTaskItem(item, task)) continue;
            int count = Math.min(desired - delivered, item.getCount());
            item.shrink(count);
            if (item.isEmpty()) inventory.setItem(slot, ItemStack.EMPTY);
            delivered += count;
        }
        if (delivered > 0) inventory.setChanged();
        return delivered;
    }

    private static boolean matchesItem(ItemStack item, String target) {
        if (QuestBook.isTag(target)) {
            return item.is(net.minecraft.tags.ItemTags.create(Identifier.parse(target.substring(1))));
        }
        return BuiltInRegistries.ITEM.getKey(item.getItem()).toString().equals(target);
    }

    private void send(ServerPlayer player, QuestBook.View view, boolean force) {
        UUID id = player.getUUID();
        if (!view.editable()) {
            view = QuestBook.visibleView(view);
        }
        if (!force && view.equals(lastSent.get(id))) {
            return;
        }
        String json = QuestBook.JSON.toJson(view);
        if (json.getBytes(StandardCharsets.UTF_8).length > QuestNetwork.MAX_VIEW_SIZE) {
            json = "";
        }
        for (var snapshot : QuestNetwork.snapshots(json)) {
            PacketDistributor.sendToPlayer(player, snapshot);
        }
        lastSent.put(id, view);
    }

    private boolean matchesComponents(ItemStack stack, QuestBook.Task task) {
        var filter = itemFilters.get(task);
        return filter == null || filter.test(stack);
    }

    private boolean matchesTaskItem(ItemStack stack, QuestBook.Task task) {
        return (task.ftbFilter() || matchesItem(stack, task.target())) && matchesComponents(stack, task);
    }

    private static boolean couldMatchEvent(QuestBook.TaskType type, String target, QuestBook.Task task) {
        return task.type() == type && (task.ftbFilter() || matchesEvent(type, target, task.target()));
    }

    private void record(ServerPlayer player, QuestBook.TaskType type, String target, int amount, ItemStack stack) {
        if (book.quests().stream().noneMatch(quest -> quest.tasks().stream()
                .anyMatch(task -> couldMatchEvent(type, target, task)))) {
            return;
        }
        QuestBook.View view = evaluate(player);
        QuestProgress progress = QuestProgress.get(player.level().getServer());
        UUID id = player.getUUID();
        QuestTeams.Team team = progress.teams.team(id);
        for (QuestBook.Quest quest : book.quests()) {
            QuestBook.Status status = view.status().get(quest.id());
            if (!status.unlocked()) {
                continue;
            }
            for (QuestBook.Task task : quest.tasks()) {
                if (status.active().contains(task.id()) && couldMatchEvent(type, target, task)
                        && matchesComponents(stack, task)) {
                    int previous = status.counts().get(task.id());
                    int current = previous + Math.min(amount, task.count() - previous);
                    if (current != previous) {
                        QuestProgress.child(progress.edit(id, team, quest.id()), "counts").putInt(task.id(), current);
                    }
                }
            }
        }
        evaluate(player);
    }

    private static boolean matchesEvent(QuestBook.TaskType type, String target, String wanted) {
        if (type == QuestBook.TaskType.CRAFT && QuestBook.isTag(wanted)) {
            return QuestBook.itemTag(wanted).map(tag -> BuiltInRegistries.ITEM.get(Identifier.parse(target))
                    .filter(tag::contains).isPresent()).orElse(false);
        }
        if (type == QuestBook.TaskType.KILL && QuestBook.isTag(wanted)) {
            return BuiltInRegistries.ENTITY_TYPE.get(Identifier.parse(target))
                    .map(holder -> holder.is(TagKey.create(Registries.ENTITY_TYPE, Identifier.parse(wanted.substring(1)))))
                    .orElse(false);
        }
        return target.equals(wanted);
    }

    private static List<ServerPlayer> onlineMembers(ServerPlayer player, QuestTeams.Team team) {
        if (team == null) {
            return List.of(player);
        }
        var players = player.level().getServer().getPlayerList();
        UUID playerId = player.getUUID();
        return team.members.keySet().stream()
                .map(id -> id.equals(playerId) ? player : players.getPlayer(id))
                .filter(Objects::nonNull).toList();
    }

    private QuestBook.View evaluate(ServerPlayer player) {
        var progress = QuestProgress.get(player.level().getServer());
        return evaluate(player, onlineMembers(player, progress.teams.team(player.getUUID())));
    }

    private QuestBook.View evaluate(ServerPlayer player, List<ServerPlayer> members) {
        return evaluate(player, members, true);
    }

    private QuestBook.View evaluate(ServerPlayer player, List<ServerPlayer> members, boolean notify) {
        MinecraftServer server = player.level().getServer();
        QuestProgress progress = QuestProgress.get(server);
        UUID id = player.getUUID();
        QuestTeams.Team team = progress.teams.team(id);
        Map<String, QuestBook.Status> statuses = new LinkedHashMap<>();
        Set<String> completedBefore = new HashSet<>();
        Map<String, Integer> items = new HashMap<>();
        Map<String, List<ItemStack>> stacks = new HashMap<>();
        for (ServerPlayer member : members) {
            var inventory = member.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.isEmpty()) {
                    String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                    items.merge(item, stack.getCount(), Integer::sum);
                    if (!itemFilters.isEmpty()) {
                        stacks.computeIfAbsent(item, ignored -> new java.util.ArrayList<>()).add(stack);
                    }
                }
            }
        }
        for (QuestBook.Quest quest : book.quests()) {
            CompoundTag saved = progress.read(id, team, quest.id());
            boolean complete = saved.getBooleanOr("complete", false);
            int threshold = quest.rules().minimumDependencies() == 0 ? quest.requires().size() : quest.rules().minimumDependencies();
            boolean restart = saved.getBooleanOr("repeated", false) && !saved.getBooleanOr("adminReset", false);
            boolean unlocked = complete || restart
                    || quest.requires().stream().filter(completedBefore::contains).count() >= threshold;
            CompoundTag savedCounts = saved.getCompoundOrEmpty("counts");
            CompoundTag savedReveals = saved.getCompoundOrEmpty("revealed");
            Map<String, Integer> counts = new LinkedHashMap<>();
            Set<String> concealed = new HashSet<>();
            Set<String> active = new HashSet<>();
            boolean precedingDone = true;
            for (QuestBook.Task task : quest.tasks()) {
                int stored = savedCounts.getIntOr(task.id(), 0);
                boolean revealed = savedReveals.getBooleanOr(task.id(), false);
                boolean canProgress = unlocked && (!quest.rules().sequential() || precedingDone)
                        && (task.reveal() != QuestBook.Reveal.AFTER_PREVIOUS || precedingDone || revealed);
                if (task.reveal() == QuestBook.Reveal.AFTER_PREVIOUS && canProgress && !revealed) {
                    QuestProgress.child(progress.edit(id, team, quest.id()), "revealed").putBoolean(task.id(), true);
                    revealed = true;
                }
                int value = complete && !task.optional() ? task.count() : stored;
                if (value < task.count() && canProgress) {
                    if (task.type() == QuestBook.TaskType.ITEM && !task.consume()) {
                        if (task.components().isEmpty()) {
                            value = heldItems(task.target(), items);
                        } else {
                            var candidates = task.ftbFilter() ? stacks.values().stream().flatMap(List::stream)
                                    : stacks.getOrDefault(task.target(), List.of()).stream();
                            value = (int) Math.min(Integer.MAX_VALUE, candidates.filter(stack -> matchesComponents(stack, task))
                                    .mapToLong(ItemStack::getCount).sum());
                        }
                    } else if (!task.consume() && (task.type() == QuestBook.TaskType.XP || task.type() == QuestBook.TaskType.LEVEL)) {
                        value = members.stream().mapToInt(member -> task.type() == QuestBook.TaskType.XP
                                ? experiencePoints(member) : member.experienceLevel).max().orElse(0);
                    } else if (task.type() == QuestBook.TaskType.STAT) {
                        var stat = net.minecraft.stats.Stats.CUSTOM.get(Identifier.parse(task.target()));
                        value = members.stream().mapToInt(member -> member.getStats().getValue(stat)).max().orElse(0);
                    } else if (discovered(task, server, members)) {
                        value = 1;
                    }
                }
                boolean done = value >= task.count();
                if (done && stored < task.count() && canProgress && (quest.rules().sequential()
                        || task.reveal() == QuestBook.Reveal.ON_COMPLETION || task.type() != QuestBook.TaskType.ITEM)) {
                    QuestProgress.child(progress.edit(id, team, quest.id()), "counts").putInt(task.id(), task.count());
                }
                boolean hidden = switch (task.reveal()) {
                    case VISIBLE -> false;
                    case WHEN_UNLOCKED -> !unlocked;
                    case AFTER_PREVIOUS -> !revealed && stored < task.count() && !complete;
                    case ON_COMPLETION -> !done;
                };
                if (hidden) concealed.add(task.id());
                if (canProgress && !done) active.add(task.id());
                counts.put(task.id(), Math.min(task.count(), value));
                precedingDone &= done || task.optional();
            }
            if (!complete && unlocked && precedingDone) {
                var state = progress.edit(id, team, quest.id());
                markCompleted(state, server.overworld().getGameTime());
                if (notify && !permanentlyHidden(quest)) {
                    boolean hideDerived = concealed.contains(quest.tasks().getFirst().id());
                    String icon = hideDerived && quest.automaticIcon() ? "minecraft:book" : quest.icon();
                    for (var member : members) {
                        if (member.connection != null) {
                            String language = member.clientInformation().language().toLowerCase(Locale.ROOT);
                            String title = quest.texts().title(language, quest.title());
                            int end = title.offsetByCodePoints(0, Math.min(120, title.codePointCount(0, title.length())));
                            String titleItem = hideDerived || quest.texts().titles().containsKey(language) ? "" : quest.texts().titleItem();
                            PacketDistributor.sendToPlayer(member,
                                    new QuestNetwork.Completed(quest.id(), title.substring(0, end), titleItem, icon));
                        }
                    }
                }
                complete = true;
            }
            if (complete || restart) {
                completedBefore.add(quest.id());
            }
            boolean claimed = complete && progress.claimed(id, team, quest.id());
            int repeatWait = complete && quest.rules().repeatSeconds() > 0
                    ? repeatWait(server, progress, id, team, quest) : -1;
            statuses.put(quest.id(), new QuestBook.Status(unlocked, complete, claimed, counts, concealed, active, 0, repeatWait));
        }
        return new QuestBook.View(book, statuses, progress.teams.view(id), canEdit(player), revision);
    }
    private static int repeatWait(MinecraftServer server, QuestProgress progress, UUID player,
                                  QuestTeams.Team team, QuestBook.Quest quest) {
        if (QuestBook.hasRewards(quest)) {
            var recipients = team == null ? Set.of(player) : team.members.keySet();
            if (recipients.stream().anyMatch(id -> !progress.claimed(id, team, quest.id()))) {
                return -2;
            }
        }
        var state = progress.read(player, team, quest.id());
        if (!state.contains("completedAt")) {
            return 0;
        }
        long remaining = state.getLongOr("completedAt", 0L) + quest.rules().repeatSeconds() * 20L - server.overworld().getGameTime();
        return (int) Math.max(0, (remaining + 19) / 20);
    }

    private static boolean discovered(QuestBook.Task task, MinecraftServer server, List<ServerPlayer> members) {
        return switch (task.type()) {
            case ADVANCEMENT -> {
                var goal = QuestBook.AdvancementGoal.parse(task.target());
                var advancement = server.getAdvancements().get(goal.id());
                yield advancement != null && members.stream().anyMatch(member -> {
                    var progress = member.getAdvancements().getOrStartProgress(advancement);
                    var criterion = progress.getCriterion(goal.criterion());
                    return goal.criterion().isEmpty() ? progress.isDone() : criterion != null && criterion.isDone();
                });
            }
            case BIOME -> {
                var key = ResourceKey.create(Registries.BIOME, Identifier.parse(task.target()));
                yield members.stream().anyMatch(member -> member.level().getBiome(member.blockPosition()).is(key));
            }
            case STRUCTURE -> {
                var key = ResourceKey.create(Registries.STRUCTURE, Identifier.parse(task.target()));
                yield members.stream().anyMatch(member -> member.level().structureManager()
                        .getStructureWithPieceAt(member.blockPosition(), holder -> holder.is(key)).isValid());
            }
            case DIMENSION -> members.stream().anyMatch(member ->
                    member.level().dimension().identifier().toString().equals(task.target()));
            case BOX -> {
                var box = QuestBook.Box.parse(task.target());
                yield members.stream().anyMatch(member -> box.contains(member.level().dimension().identifier(), member.blockPosition()));
            }
            case AREA -> {
                var area = QuestBook.Area.parse(task.target());
                yield members.stream().anyMatch(member -> member.level().dimension().identifier().equals(area.dimension())
                        && area.center().distSqr(member.blockPosition()) <= (double) area.radius() * area.radius());
            }
            default -> false;
        };
    }

    private static int heldItems(String target, Map<String, Integer> items) {
        if (!QuestBook.isTag(target)) {
            return items.getOrDefault(target, 0);
        }
        return QuestBook.itemTag(target).map(tag -> (int) Math.min(Integer.MAX_VALUE, tag.stream()
                .mapToLong(holder -> items.getOrDefault(BuiltInRegistries.ITEM.getKey(holder.value()).toString(), 0))
                .sum())).orElse(0);
    }

}
