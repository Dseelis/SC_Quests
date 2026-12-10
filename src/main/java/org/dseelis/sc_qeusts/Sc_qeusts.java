package org.dseelis.sc_qeusts;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.CreativeModeTab;
import org.dseelis.sc_qeusts.config.QuestSettings;
import org.dseelis.sc_qeusts.item.QuestBookItem;
import org.dseelis.sc_qeusts.network.QuestNetwork;
import org.dseelis.sc_qeusts.server.QuestServer;
import org.dseelis.sc_qeusts.server.FtbWorldMigration;
import org.dseelis.sc_qeusts.server.QuestTerritory;

public final class Sc_qeusts implements ModInitializer {
    public static final String MODID = "sc_qeusts";
    private static final ResourceKey<CreativeModeTab> TOOLS_AND_UTILITIES =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.withDefaultNamespace("tools_and_utilities"));
    public static final Item QUEST_BOOK = new QuestBookItem(new Item.Properties().stacksTo(1));

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.ITEM, id("quest_book"), QUEST_BOOK);
        ItemGroupEvents.modifyEntriesEvent(TOOLS_AND_UTILITIES).register(entries -> entries.accept(QUEST_BOOK));
        QuestSettings.SPEC.load();
        QuestNetwork.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> FtbWorldMigration.register(dispatcher));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> QuestServer.login(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> QuestServer.logout(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) -> {
            if (!alive) QuestServer.respawn(player);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(QuestServer::killed);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 == 0) QuestSettings.SPEC.reloadIfChanged();
            QuestTerritory.tickLoads(server);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) QuestServer.tick(player);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(QuestTerritory::started);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) ->
                !(player instanceof ServerPlayer serverPlayer) || QuestTerritory.canBreak(serverPlayer, pos));
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
