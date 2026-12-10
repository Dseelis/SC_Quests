package org.dseelis.sc_qeusts.server;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.common.world.chunk.TicketHelper;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.dseelis.sc_qeusts.Sc_qeusts;
import org.dseelis.sc_qeusts.config.QuestSettings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.dseelis.sc_qeusts.network.TerritoryNetwork.*;

public final class QuestTerritory extends SavedData {
    private static final SavedDataType<QuestTerritory> TYPE = new SavedDataType<>(Sc_qeusts.id("territory"),
            QuestTerritory::new, CompoundTag.CODEC.xmap(QuestTerritory::load, QuestTerritory::saveTag),
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    private static final TicketController TICKETS = new TicketController(Sc_qeusts.id("territory"), QuestTerritory::validateTickets);
    private static final int CONCURRENT_WARMUPS = 4;
    private static final int TICKET_DISTANCE = 2;

    private record Position(Identifier dimension, long chunk) {}
    private record Claim(String team, boolean forced) {}
    private final Map<Position, Claim> claims = new HashMap<>();
    private final Map<String, Set<Position>> byTeam = new HashMap<>();
    private final Map<String, Integer> forced = new HashMap<>();
    private final LinkedHashMap<Position, ServerLevel> pending = new LinkedHashMap<>();
    private final Map<Position, ServerLevel> warming = new LinkedHashMap<>();
    private int totalForced;
    private boolean loadingEnabled;

    private static QuestTerritory get(MinecraftServer server) {
        return QuestSavedData.get(server, TYPE, "territory", QuestTerritory::load);
    }

    private static QuestTerritory load(CompoundTag tag) {
        var territory = new QuestTerritory();
        for (Tag value : tag.getListOrEmpty("claims")) {
            if (!(value instanceof CompoundTag entry)) continue;
            var dimension = Identifier.tryParse(entry.getStringOr("dimension", ""));
            String team = entry.getStringOr("team", "");
            if (dimension != null && !team.isBlank()) {
                territory.put(new Position(dimension, entry.getLongOr("chunk", 0L)), new Claim(team, entry.getBooleanOr("forced", false)));
            }
        }
        territory.setDirty(false);
        return territory;
    }

    private CompoundTag saveTag() {
        var tag = new CompoundTag();
        var list = new ListTag();
        claims.forEach((position, claim) -> {
            var entry = new CompoundTag();
            entry.putString("dimension", position.dimension().toString());
            entry.putLong("chunk", position.chunk());
            entry.putString("team", claim.team());
            entry.putBoolean("forced", claim.forced());
            list.add(entry);
        });
        tag.put("claims", list);
        return tag;
    }

    private void put(Position position, Claim updated) {
        Claim old = updated == null ? claims.remove(position) : claims.put(position, updated);
        if (old != null) {
            var owned = byTeam.get(old.team());
            owned.remove(position);
            if (owned.isEmpty()) byTeam.remove(old.team());
            if (old.forced()) {
                forced.computeIfPresent(old.team(), (team, count) -> count == 1 ? null : count - 1);
                totalForced--;
            }
        }
        if (updated != null) {
            byTeam.computeIfAbsent(updated.team(), ignored -> new HashSet<>()).add(position);
            if (updated.forced()) {
                forced.merge(updated.team(), 1, Integer::sum);
                totalForced++;
            }
        }
        setDirty();
    }

    public static void registerTickets(RegisterTicketControllersEvent event) {
        event.register(TICKETS);
    }

    private static BlockPos ticketOwner(ChunkPos pos) {
        return pos.getWorldPosition();
    }

    private static void ticket(ServerLevel level, ChunkPos pos, boolean load) {
        TICKETS.forceChunk(level, ticketOwner(pos), pos.x(), pos.z(), load, true);
    }

    private void startLoading(ServerLevel level, Position position) {
        var pos = ChunkPos.unpack(position.chunk());
        if (level.getChunkSource().getChunkNow(pos.x(), pos.z()) != null) {
            ticket(level, pos, true);
        } else {
            pending.put(position, level);
        }
    }

    private void stopLoading(Position position, ServerLevel level) {
        pending.remove(position);
        var pos = ChunkPos.unpack(position.chunk());
        if (warming.remove(position) != null) level.getChunkSource().removeTicketWithRadius(Sc_qeusts.TERRITORY_WARMUP.get(), pos, TICKET_DISTANCE);
        ticket(level, pos, false);
    }

    public static void tickLoads(ServerTickEvent.Post event) {
        var server = event.getServer();
        var territory = get(server);
        territory.applyLoadingSettings(server);
        territory.promoteLoads();
    }

    private void promoteLoads() {
        for (var iterator = warming.entrySet().iterator(); iterator.hasNext();) {
            var job = iterator.next();
            var level = job.getValue();
            var pos = ChunkPos.unpack(job.getKey().chunk());
            if (level.getChunkSource().getChunkNow(pos.x(), pos.z()) != null) {
                ticket(level, pos, true);
                level.getChunkSource().removeTicketWithRadius(Sc_qeusts.TERRITORY_WARMUP.get(), pos, TICKET_DISTANCE);
                iterator.remove();
            }
        }
        while (warming.size() < CONCURRENT_WARMUPS && !pending.isEmpty()) {
            var job = pending.pollFirstEntry();
            var level = job.getValue();
            var pos = ChunkPos.unpack(job.getKey().chunk());
            level.getChunkSource().addTicketWithRadius(Sc_qeusts.TERRITORY_WARMUP.get(), pos, TICKET_DISTANCE);
            warming.put(job.getKey(), level);
        }
    }

    private static void validateTickets(ServerLevel level, TicketHelper tickets) {
        var server = level.getServer();
        var state = get(server);
        var teams = QuestProgress.get(server).teams;
        var dimension = level.dimension().identifier();
        tickets.getBlockTickets().forEach((owner, sets) -> {
            sets.normal().forEach((long chunk) -> tickets.removeTicket(owner, chunk, false));
            sets.naturalSpawning().forEach((long chunk) -> {
                Claim claim = state.claims.get(new Position(dimension, chunk));
                if (!forceEnabled() || claim == null || !claim.forced() || teams.named(claim.team()) == null
                        || !owner.equals(ticketOwner(ChunkPos.unpack(chunk)))) {
                    tickets.removeTicket(owner, chunk, true);
                }
            });
        });
    }

    public static void started(ServerStartedEvent event) {
        var server = event.getServer();
        var state = get(server);
        var teams = QuestProgress.get(server).teams;
        for (String name : Set.copyOf(state.byTeam.keySet())) {
            if (teams.named(name) == null) removeTeam(server, name);
        }
        state.applyLoadingSettings(server);
    }

    private static boolean forceEnabled() {
        return QuestSettings.TERRITORY_ENABLED.get() && QuestSettings.FORCE_LOAD_ENABLED.get();
    }

    private void applyLoadingSettings(MinecraftServer server) {
        boolean enabled = forceEnabled();
        if (enabled == loadingEnabled) return;
        loadingEnabled = enabled;
        var levels = new HashMap<Identifier, ServerLevel>();
        server.getAllLevels().forEach(level -> levels.put(level.dimension().identifier(), level));
        claims.forEach((position, claim) -> {
            ServerLevel level = levels.get(position.dimension());
            if (level != null && claim.forced()) {
                if (enabled) startLoading(level, position);
                else stopLoading(position, level);
            }
        });
    }

    static void removeTeam(MinecraftServer server, String name) {
        var state = get(server);
        var owned = state.byTeam.get(name);
        if (owned == null) return;
        for (Position position : Set.copyOf(owned)) {
            if (state.claims.get(position).forced()) {
                for (ServerLevel level : server.getAllLevels()) {
                    if (level.dimension().identifier().equals(position.dimension())) state.stopLoading(position, level);
                }
            }
            state.put(position, null);
        }
    }

    public static void handle(ServerPlayer player, Request request) {
        ServerLevel level = player.level();
        boolean overlay = request.action() == Action.OVERLAY;
        boolean read = request.action() == Action.VIEW || overlay;
        if (!level.dimension().identifier().equals(request.dimension()) || !QuestServer.allowRequest(player, read)) return;
        if (Math.abs((long) request.x()) > MAX_CHUNK_COORDINATE || Math.abs((long) request.z()) > MAX_CHUNK_COORDINATE) return;
        var server = level.getServer();
        var territory = get(server);
        var teams = QuestProgress.get(server).teams;
        var team = teams.team(player.getUUID());
        boolean operator = QuestServer.canEdit(player);
        if (!read) {
            Result result = territory.change(player, request, teams, team, operator);
            PacketDistributor.sendToPlayer(player, new Notice(result.name().toLowerCase(java.util.Locale.ROOT)));
            return;
        }
        String own = team == null ? "" : team.name;
        var tiles = new ArrayList<Tile>();
        var limits = new Limits(QuestSettings.TERRITORY_ENABLED.get(), forceEnabled(), QuestSettings.CLAIM_LIMIT.get(),
                QuestSettings.FORCE_LOAD_LIMIT.get(), QuestSettings.SERVER_FORCE_LOAD_LIMIT.get());
        if (limits.enabled()) {
            for (int z = request.z() - MAP_RADIUS; z <= request.z() + MAP_RADIUS; z++) {
                for (int x = request.x() - MAP_RADIUS; x <= request.x() + MAP_RADIUS; x++) {
                    Claim claim = territory.claims.get(new Position(request.dimension(), ChunkPos.pack(x, z)));
                    if (claim != null) tiles.add(new Tile(x, z, claim.team(), claim.forced()));
                }
            }
        }
        PacketDistributor.sendToPlayer(player, new View(request.dimension(), request.x(), request.z(), own, operator,
                team != null && team.owner().equals(player.getUUID()), territory.count(own), territory.forced.getOrDefault(own, 0),
                limits, overlay, tiles));
    }

    private int count(String team) {
        var owned = byTeam.get(team);
        return owned == null ? 0 : owned.size();
    }

    private Result change(ServerPlayer player, Request request, QuestTeams teams, QuestTeams.Team own, boolean operator) {
        if (!QuestSettings.TERRITORY_ENABLED.get()) return Result.CLAIMS_DISABLED;
        if (!operator && (own == null || !own.owner().equals(player.getUUID()))) return Result.DENIED;
        var level = player.level();
        var pos = new ChunkPos(request.x(), request.z());
        var key = new Position(request.dimension(), pos.pack());
        var old = claims.get(key);
        Action action = request.action();
        if (action == Action.CLAIM) {
            if (old != null) return Result.OCCUPIED;
            if (!level.getWorldBorder().isWithinBounds(pos)) return Result.OUTSIDE_BORDER;
            var team = operator && !request.team().isBlank() ? teams.named(request.team().strip()) : own;
            if (team == null) return Result.NO_TEAM;
            if (!operator && count(team.name) >= QuestSettings.CLAIM_LIMIT.get()) return Result.CLAIM_LIMIT_REACHED;
            put(key, new Claim(team.name, false));
            return Result.OK;
        }
        if (old == null) return Result.UNCLAIMED;
        if (!operator && !old.team().equals(own.name)) return Result.DENIED;
        switch (action) {
            case RELEASE -> {
                if (old.forced()) stopLoading(key, level);
                put(key, null);
            }
            case FORCE -> {
                if (!forceEnabled()) return Result.FORCE_DISABLED;
                if (old.forced()) return Result.OK;
                if (!operator && forced.getOrDefault(old.team(), 0) >= QuestSettings.FORCE_LOAD_LIMIT.get()) {
                    return Result.FORCE_LIMIT_REACHED;
                }
                int serverLimit = QuestSettings.SERVER_FORCE_LOAD_LIMIT.get();
                if (!operator && serverLimit > 0 && totalForced >= serverLimit) return Result.SERVER_FORCE_LIMIT_REACHED;
                if (!level.getWorldBorder().isWithinBounds(pos)) return Result.OUTSIDE_BORDER;
                startLoading(level, key);
                put(key, new Claim(old.team(), true));
            }
            case UNFORCE -> {
                if (!old.forced()) return Result.OK;
                stopLoading(key, level);
                put(key, new Claim(old.team(), false));
            }
            case TRANSFER -> {
                if (!operator) return Result.DENIED;
                var recipient = teams.named(request.team().strip());
                if (recipient == null) return Result.NO_TEAM;
                if (!recipient.name.equals(old.team())) put(key, new Claim(recipient.name, old.forced()));
            }
            default -> { return Result.DENIED; }
        }
        return Result.OK;
    }

    private enum Result {
        OK, DENIED, NO_TEAM, OCCUPIED, UNCLAIMED, OUTSIDE_BORDER, CLAIM_LIMIT_REACHED, FORCE_LIMIT_REACHED,
        SERVER_FORCE_LIMIT_REACHED, CLAIMS_DISABLED, FORCE_DISABLED
    }

    public static void handleAccess(ServerPlayer player, AccessRequest request) {
        int index = request.permission();
        if (index < -1 || index >= Permission.values().length || !QuestServer.allowRequest(player, index == -1)) return;
        var progress = QuestProgress.get(player.level().getServer());
        var own = progress.teams.team(player.getUUID());
        boolean operator = QuestServer.canEdit(player);
        if (!QuestSettings.TERRITORY_ENABLED.get()) {
            PacketDistributor.sendToPlayer(player, new Access("", 0, 0, 0, false, operator));
            PacketDistributor.sendToPlayer(player, new Notice("claims_disabled"));
            return;
        }
        var team = request.team().isBlank() ? own : progress.teams.named(request.team().strip());
        if (team == null || team != own && !operator) {
            PacketDistributor.sendToPlayer(player, new Access("", 0, 0, 0, false, operator));
            return;
        }
        boolean canManage = operator || team.owner().equals(player.getUUID());
        if (index != -1) {
            var permission = Permission.values()[index];
            int mask = permission.mask();
            boolean serverLocked = QuestSettings.TERRITORY_ACCESS.get(permission).get() != QuestSettings.AccessPolicy.TEAM;
            if (!canManage || request.lock() && !operator) {
                PacketDistributor.sendToPlayer(player, new Notice("denied"));
            } else if (serverLocked || !operator && (team.visitorLocks & mask) != 0) {
                PacketDistributor.sendToPlayer(player, new Notice("access_locked"));
            } else {
                if (request.lock()) {
                    int updated = setPermission(team.visitorLocks, mask, request.value());
                    if (team.visitorLocks != updated) progress.setDirty();
                    team.visitorLocks = updated;
                } else {
                    int updated = setPermission(team.visitorAccess, mask, request.value());
                    if (team.visitorAccess != updated) progress.setDirty();
                    team.visitorAccess = updated;
                }
            }
        }
        int allowed = 0;
        int locked = 0;
        for (Permission permission : Permission.values()) {
            if (allows(team, permission)) allowed |= permission.mask();
            if (QuestSettings.TERRITORY_ACCESS.get(permission).get() != QuestSettings.AccessPolicy.TEAM) locked |= permission.mask();
        }
        PacketDistributor.sendToPlayer(player, new Access(team.name, allowed, locked, team.visitorLocks, canManage, operator));
    }

    private static int setPermission(int flags, int mask, boolean enabled) {
        return enabled ? flags | mask : flags & ~mask;
    }

    private static boolean allows(QuestTeams.Team team, Permission permission) {
        return switch (QuestSettings.TERRITORY_ACCESS.get(permission).get()) {
            case ALLOW -> true;
            case DENY -> false;
            case TEAM -> team != null && (team.visitorAccess & permission.mask()) != 0;
        };
    }

    private static boolean denied(ServerPlayer player, BlockPos pos, Permission permission) {
        if (!QuestSettings.TERRITORY_ENABLED.get()) return false;
        var level = player.level();
        var state = get(level.getServer());
        var claim = state.claims.get(new Position(level.dimension().identifier(), ChunkPos.containing(pos).pack()));
        if (claim == null || QuestServer.canEdit(player)) return false;
        var teams = QuestProgress.get(level.getServer()).teams;
        var owner = teams.named(claim.team());
        return owner != null && owner != teams.team(player.getUUID()) && !allows(owner, permission);
    }

    public static void onBreak(BreakBlockEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && denied(player, event.getPos(), Permission.BREAK)) event.setCanceled(true);
    }

    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multiple) {
            if (multiple.getReplacedBlockSnapshots().stream().anyMatch(snapshot -> denied(player, snapshot.getPos(), Permission.PLACE))) {
                event.setCanceled(true);
            }
        } else if (denied(player, event.getPos(), Permission.PLACE)) {
            event.setCanceled(true);
        }
    }

    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && denied(player, event.getPos(), Permission.USE)) event.setCanceled(true);
    }
}
