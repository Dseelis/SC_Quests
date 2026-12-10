package org.dseelis.sc_qeusts.server;

import org.dseelis.sc_qeusts.config.QuestSettings;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public final class QuestTeams {
    public static final int MAX_NAME_LENGTH = 24;
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}_-]+(?: [\\p{L}\\p{N}_-]+)*");
    private final Map<String, Team> byName = new LinkedHashMap<>();
    private final Map<UUID, Team> membership = new HashMap<>();

    static final class Team {
        final String name;
        final Map<UUID, String> members = new LinkedHashMap<>();
        final Set<UUID> invitations = new HashSet<>();
        final CompoundTag progress;
        int visitorAccess;
        int visitorLocks;

        private Team(String name, CompoundTag progress) {
            this.name = name;
            this.progress = progress;
        }

        UUID owner() {
            return members.keySet().iterator().next();
        }
    }

    public record Member(String name, boolean owner) {}

    public record View(String name, boolean canInvite, List<Member> members, List<String> invitations,
                       Boolean territoryEnabled) {
        public boolean territoryAvailable() {
            // Snapshots from older servers omit this setting.
            return !Boolean.FALSE.equals(territoryEnabled);
        }
    }

    enum Notice {
        CREATED, INVITED, JOINED, LEFT, ALREADY_IN_TEAM, NOT_IN_TEAM, INVALID_NAME, NAME_TAKEN,
        TEAM_MISSING, NO_INVITATION, NOT_OWNER, PLAYER_OFFLINE, PLAYER_IN_TEAM, ALREADY_INVITED
    }

    QuestTeams(ListTag saved) {
        for (int i = 0; i < saved.size(); i++) {
            CompoundTag entry = saved.getCompoundOrEmpty(i);
            Team team = new Team(entry.getStringOr("name", ""), entry.getCompoundOrEmpty("progress"));
            team.visitorAccess = entry.getIntOr("visitorAccess", 0);
            team.visitorLocks = entry.getIntOr("visitorLocks", 0);
            ListTag members = entry.getListOrEmpty("members");
            for (int j = 0; j < members.size(); j++) {
                CompoundTag member = members.getCompoundOrEmpty(j);
                UUID id = member.read("id", UUIDUtil.CODEC).orElseThrow();
                team.members.put(id, member.getStringOr("name", ""));
                membership.put(id, team);
            }
            if (team.members.isEmpty()) {
                continue;
            }
            ListTag invitations = entry.getListOrEmpty("invitations");
            for (int j = 0; j < invitations.size(); j++) {
                team.invitations.add(UUID.fromString(invitations.getStringOr(j, "")));
            }
            byName.put(key(team.name), team);
        }
    }

    ListTag save() {
        ListTag saved = new ListTag();
        for (Team team : byName.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("name", team.name);
            entry.put("progress", team.progress.copy());
            entry.putInt("visitorAccess", team.visitorAccess);
            entry.putInt("visitorLocks", team.visitorLocks);
            ListTag members = new ListTag();
            for (var member : team.members.entrySet()) {
                CompoundTag data = new CompoundTag();
                data.store("id", UUIDUtil.CODEC, member.getKey());
                data.putString("name", member.getValue());
                members.add(data);
            }
            entry.put("members", members);
            ListTag invitations = new ListTag();
            team.invitations.stream().sorted().forEach(id -> invitations.add(StringTag.valueOf(id.toString())));
            entry.put("invitations", invitations);
            saved.add(entry);
        }
        return saved;
    }

    Team team(UUID player) {
        return membership.get(player);
    }

    Team named(String name) {
        return byName.get(key(name));
    }

    View view(UUID player) {
        Team team = team(player);
        if (team == null) {
            List<String> invitations = byName.values().stream().filter(t -> t.invitations.contains(player))
                    .map(t -> t.name).sorted(String.CASE_INSENSITIVE_ORDER).toList();
            return new View(null, false, List.of(), invitations, QuestSettings.TERRITORY_ENABLED.get());
        }
        UUID owner = team.owner();
        List<Member> members = team.members.entrySet().stream()
                .map(entry -> new Member(entry.getValue(), owner.equals(entry.getKey()))).toList();
        return new View(team.name, owner.equals(player), members, List.of(), QuestSettings.TERRITORY_ENABLED.get());
    }

    Notice create(UUID player, String username, String name) {
        if (team(player) != null) {
            return Notice.ALREADY_IN_TEAM;
        }
        if (name.length() > MAX_NAME_LENGTH || !NAME.matcher(name).matches()) {
            return Notice.INVALID_NAME;
        }
        String key = key(name);
        if (byName.containsKey(key)) {
            return Notice.NAME_TAKEN;
        }
        Team team = new Team(name, new CompoundTag());
        byName.put(key, team);
        addMember(team, player, username);
        return Notice.CREATED;
    }

    Notice invite(UUID player, ServerPlayer target) {
        Team team = team(player);
        if (team == null) {
            return Notice.NOT_IN_TEAM;
        }
        if (!team.owner().equals(player)) {
            return Notice.NOT_OWNER;
        }
        if (target == null) {
            return Notice.PLAYER_OFFLINE;
        }
        UUID invited = target.getUUID();
        if (membership.containsKey(invited)) {
            return Notice.PLAYER_IN_TEAM;
        }
        return team.invitations.add(invited) ? Notice.INVITED : Notice.ALREADY_INVITED;
    }

    Notice join(UUID player, String username, String name) {
        if (team(player) != null) {
            return Notice.ALREADY_IN_TEAM;
        }
        Team team = byName.get(key(name));
        if (team == null) {
            return Notice.TEAM_MISSING;
        }
        if (!team.invitations.remove(player)) {
            return Notice.NO_INVITATION;
        }
        addMember(team, player, username);
        return Notice.JOINED;
    }

    Notice leave(UUID player) {
        Team team = membership.remove(player);
        if (team == null) {
            return Notice.NOT_IN_TEAM;
        }
        team.members.remove(player);
        if (team.members.isEmpty()) {
            byName.remove(key(team.name));
        }
        return Notice.LEFT;
    }

    boolean refreshName(UUID player, String name) {
        Team team = team(player);
        if (team == null || name.equals(team.members.get(player))) {
            return false;
        }
        team.members.put(player, name);
        return true;
    }

    private void addMember(Team team, UUID player, String username) {
        team.members.put(player, username);
        membership.put(player, team);
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
