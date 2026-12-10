package org.dseelis.sc_qeusts.config;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.dseelis.sc_qeusts.network.TerritoryNetwork.Permission;

import java.util.EnumMap;
import java.util.Map;

public final class QuestSettings {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue GIVE_ON_FIRST_JOIN;
    public static final ModConfigSpec.BooleanValue GIVE_AFTER_DEATH;
    public static final ModConfigSpec.BooleanValue TERRITORY_ENABLED;
    public static final ModConfigSpec.IntValue CLAIM_LIMIT;
    public static final ModConfigSpec.BooleanValue FORCE_LOAD_ENABLED;
    public static final ModConfigSpec.BooleanValue FORCE_ONLINE_ONLY;
    public static final ModConfigSpec.IntValue FORCE_LOAD_LIMIT;
    public static final ModConfigSpec.IntValue SERVER_FORCE_LOAD_LIMIT;
    public static final Map<Permission, ModConfigSpec.EnumValue<AccessPolicy>> TERRITORY_ACCESS;

    public enum AccessPolicy { TEAM, ALLOW, DENY }

    static {
        var builder = new ModConfigSpec.Builder();
        GIVE_ON_FIRST_JOIN = builder.comment("Give a quest book to each player on their first join.")
                .define("giveBookOnFirstJoin", true);
        GIVE_AFTER_DEATH = builder.comment("Give a quest book after death if the player has none.")
                .define("giveBookAfterDeath", false);
        builder.push("territory");
        TERRITORY_ENABLED = builder.comment("Enable team claims and their protection. Disabling this also suspends force-loading.")
                .define("enabled", true);
        CLAIM_LIMIT = builder.comment("Maximum claimed chunks per team across all dimensions.")
                .defineInRange("claimLimit", 50, 0, Integer.MAX_VALUE);
        FORCE_LOAD_ENABLED = builder.comment("Enable ticking chunk tickets for team claims.")
                .define("forceLoadEnabled", true);
        FORCE_ONLINE_ONLY = builder.comment("Keep territory tickets only while a teammate is online.")
                .define("forceLoadOnlineOnly", false);
        FORCE_LOAD_LIMIT = builder.comment("Maximum force-loaded chunks per team across all dimensions.")
                .defineInRange("forceLoadLimit", 6, 0, Integer.MAX_VALUE);
        SERVER_FORCE_LOAD_LIMIT = builder.comment("Server-wide force-load limit for ordinary players. 0 means unlimited.")
                .defineInRange("serverForceLoadLimit", 0, 0, Integer.MAX_VALUE);
        builder.push("visitorAccess");
        var access = new EnumMap<Permission, ModConfigSpec.EnumValue<AccessPolicy>>(Permission.class);
        for (Permission permission : Permission.values()) {
            access.put(permission, builder.comment("TEAM lets the team owner choose. ALLOW and DENY lock this permission.")
                    .defineEnum(permission.key(), AccessPolicy.TEAM));
        }
        TERRITORY_ACCESS = Map.copyOf(access);
        builder.pop(2);
        SPEC = builder.build();
    }
}
