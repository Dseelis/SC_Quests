package org.dseelis.sc_qeusts;

import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.config.QuestSettings;
import org.dseelis.sc_qeusts.item.QuestBookItem;
import org.dseelis.sc_qeusts.network.QuestNetwork;
import org.dseelis.sc_qeusts.server.QuestServer;
import org.dseelis.sc_qeusts.server.FtbWorldMigration;
import org.dseelis.sc_qeusts.server.QuestTerritory;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@Mod(Sc_qeusts.MODID)
public final class Sc_qeusts {
    public static final String MODID = "sc_qeusts";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredItem<QuestBookItem> QUEST_BOOK = ITEMS.registerItem("quest_book", QuestBookItem::new,
            new Item.Properties().stacksTo(1));

    public Sc_qeusts(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        modBus.addListener(QuestNetwork::register);
        modBus.addListener(QuestTerritory::registerTickets);
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                event.accept(QUEST_BOOK);
            }
        });
        container.registerConfig(ModConfig.Type.COMMON, QuestSettings.SPEC);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> FtbWorldMigration.register(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener(QuestTerritory::started);
        NeoForge.EVENT_BUS.addListener(QuestTerritory::tickLoads);
        NeoForge.EVENT_BUS.addListener(QuestTerritory::onBreak);
        NeoForge.EVENT_BUS.addListener(QuestTerritory::onPlace);
        NeoForge.EVENT_BUS.addListener(QuestTerritory::onUse);
        NeoForge.EVENT_BUS.addListener(QuestServer::tick);
        NeoForge.EVENT_BUS.addListener(QuestServer::login);
        NeoForge.EVENT_BUS.addListener(QuestServer::respawn);
        NeoForge.EVENT_BUS.addListener(QuestServer::logout);
        NeoForge.EVENT_BUS.addListener(QuestServer::crafted);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, QuestServer::killed);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            QuestClient.configure(container, modBus);
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
