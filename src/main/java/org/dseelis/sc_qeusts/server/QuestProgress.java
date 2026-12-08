package org.dseelis.sc_qeusts.server;

import org.dseelis.sc_qeusts.Sc_qeusts;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

final class QuestProgress extends SavedData {
    private static final Factory<QuestProgress> FACTORY = new Factory<>(QuestProgress::new, QuestProgress::load, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    private final CompoundTag players;
    final QuestTeams teams;

    QuestProgress() {
        this(new CompoundTag(), new ListTag());
    }

    private QuestProgress(CompoundTag players, ListTag teams) {
        this.players = players;
        this.teams = new QuestTeams(teams);
    }

    static QuestProgress get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, Sc_qeusts.MODID + "_progress");
    }

    private static QuestProgress load(CompoundTag tag, HolderLookup.Provider registries) {
        return new QuestProgress(tag.getCompound("players"), tag.getList("teams", Tag.TAG_COMPOUND));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("players", players.copy());
        tag.put("teams", teams.save());
        return tag;
    }

    CompoundTag read(UUID player, QuestTeams.Team team, String quest) {
        CompoundTag scope = team == null ? players.getCompound(player.toString()) : team.progress;
        return scope.getCompound(quest);
    }

    CompoundTag edit(UUID player, QuestTeams.Team team, String quest) {
        setDirty();
        CompoundTag scope = team == null ? child(players, player.toString()) : team.progress;
        return child(scope, quest);
    }

    void reset(UUID player, QuestTeams.Team team, String quest) {
        var state = edit(player, team, quest);
        state.remove("counts");
        state.remove("revealed");
        state.remove("complete");
        state.remove("completedAt");
        if (state.getBoolean("repeated")) {
            state.remove("cycleRewards");
            state.putBoolean("adminReset", true);
        } else if (team == null) {
            clearRewards(state);
        } else {
            for (UUID member : team.members.keySet()) clearRewards(read(member, null, quest));
        }
    }

    private static void clearRewards(CompoundTag state) {
        state.remove("claimed");
        state.remove("automaticItems");
    }

    boolean firstJoin(UUID player) {
        var state = child(players, player.toString());
        if (state.getBoolean("joined")) {
            return false;
        }
        state.putBoolean("joined", true);
        setDirty();
        return true;
    }

    CompoundTag rewardData(UUID player, QuestTeams.Team team, String quest, boolean write) {
        CompoundTag scope = read(player, team, quest);
        if (!scope.getBoolean("repeated")) {
            return write ? edit(player, null, quest) : read(player, null, quest);
        }
        return write ? child(child(edit(player, team, quest), "cycleRewards"), player.toString())
                : scope.getCompound("cycleRewards").getCompound(player.toString());
    }

    boolean claimed(UUID player, QuestTeams.Team team, String quest) {
        return rewardData(player, team, quest, false).getBoolean("claimed");
    }

    static CompoundTag child(CompoundTag parent, String key) {
        if (!parent.contains(key, Tag.TAG_COMPOUND)) {
            parent.put(key, new CompoundTag());
        }
        return parent.getCompound(key);
    }
}
