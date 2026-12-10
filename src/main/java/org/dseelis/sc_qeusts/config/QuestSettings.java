package org.dseelis.sc_qeusts.config;

import org.dseelis.sc_qeusts.network.TerritoryNetwork.Permission;

import java.util.EnumMap;
import java.util.Map;

public final class QuestSettings {
    public static final QuestConfig SPEC = new QuestConfig("common");
    public static final QuestConfig.Value<Boolean> GIVE_ON_FIRST_JOIN = SPEC.bool("giveBookOnFirstJoin", true);
    public static final QuestConfig.Value<Boolean> GIVE_AFTER_DEATH = SPEC.bool("giveBookAfterDeath", false);
    public static final QuestConfig.Value<Boolean> TERRITORY_ENABLED = SPEC.bool("territory.enabled", true);
    public static final QuestConfig.Value<Integer> CLAIM_LIMIT = SPEC.integer("territory.claimLimit", 50, 0, Integer.MAX_VALUE);
    public static final QuestConfig.Value<Boolean> FORCE_LOAD_ENABLED = SPEC.bool("territory.forceLoadEnabled", true);
    public static final QuestConfig.Value<Boolean> FORCE_ONLINE_ONLY = SPEC.bool("territory.forceLoadOnlineOnly", false);
    public static final QuestConfig.Value<Integer> FORCE_LOAD_LIMIT = SPEC.integer("territory.forceLoadLimit", 6, 0, Integer.MAX_VALUE);
    public static final QuestConfig.Value<Integer> SERVER_FORCE_LOAD_LIMIT = SPEC.integer("territory.serverForceLoadLimit", 0, 0, Integer.MAX_VALUE);
    public static final Map<Permission, QuestConfig.Value<AccessPolicy>> TERRITORY_ACCESS;

    public enum AccessPolicy { TEAM, ALLOW, DENY }

    static {
        var access = new EnumMap<Permission, QuestConfig.Value<AccessPolicy>>(Permission.class);
        for (var permission : Permission.values()) {
            access.put(permission, SPEC.enumeration("territory.visitorAccess." + permission.key(), AccessPolicy.TEAM));
        }
        TERRITORY_ACCESS = Map.copyOf(access);
    }
}
