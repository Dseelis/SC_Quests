package org.dseelis.sc_qeusts.server;

import org.dseelis.sc_qeusts.Sc_qeusts;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.UUID;

final class QuestProgress extends SavedData {
    private static final SavedDataType<QuestProgress> TYPE = new SavedDataType<>(Sc_qeusts.id("progress"),
            QuestProgress::new, CompoundTag.CODEC.xmap(QuestProgress::load, QuestProgress::saveTag),
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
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
        return QuestSavedData.get(server, TYPE, "progress", QuestProgress::load);
    }

    private static QuestProgress load(CompoundTag tag) {
        return new QuestProgress(tag.getCompoundOrEmpty("players"), tag.getListOrEmpty("teams"));
    }

    private CompoundTag saveTag() {
        var tag = new CompoundTag();
        tag.put("players", players.copy());
        tag.put("teams", teams.save());
        return tag;
    }

    CompoundTag read(UUID player, QuestTeams.Team team, String quest) {
        CompoundTag scope = team == null ? players.getCompoundOrEmpty(player.toString()) : team.progress;
        return scope.getCompoundOrEmpty(quest);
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
        if (state.getBooleanOr("repeated", false)) {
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
        if (state.getBooleanOr("joined", false)) {
            return false;
        }
        state.putBoolean("joined", true);
        setDirty();
        return true;
    }

    CompoundTag rewardData(UUID player, QuestTeams.Team team, String quest, boolean write) {
        CompoundTag scope = read(player, team, quest);
        if (!scope.getBooleanOr("repeated", false)) {
            return write ? edit(player, null, quest) : read(player, null, quest);
        }
        return write ? child(child(edit(player, team, quest), "cycleRewards"), player.toString())
                : scope.getCompoundOrEmpty("cycleRewards").getCompoundOrEmpty(player.toString());
    }

    boolean claimed(UUID player, QuestTeams.Team team, String quest) {
        return rewardData(player, team, quest, false).getBooleanOr("claimed", false);
    }

    static CompoundTag child(CompoundTag parent, String key) {
        if (!(parent.get(key) instanceof CompoundTag)) {
            parent.put(key, new CompoundTag());
        }
        return parent.getCompoundOrEmpty(key);
    }
}
