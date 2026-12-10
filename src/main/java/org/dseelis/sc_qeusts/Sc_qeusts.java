package org.dseelis.sc_qeusts;

import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.config.QuestSettings;
import org.dseelis.sc_qeusts.item.QuestBookItem;
import org.dseelis.sc_qeusts.network.QuestNetwork;
import org.dseelis.sc_qeusts.server.QuestServer;
import org.dseelis.sc_qeusts.server.FtbWorldMigration;
import org.dseelis.sc_qeusts.server.QuestTerritory;

import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.item.CreativeModeTabs;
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

import java.util.function.Supplier;

@Mod(Sc_qeusts.MODID)
public final class Sc_qeusts {
    public static final String MODID = "sc_qeusts";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister<TicketType> TICKET_TYPES = DeferredRegister.create(Registries.TICKET_TYPE, MODID);
    public static final DeferredItem<QuestBookItem> QUEST_BOOK = ITEMS.registerItem("quest_book", QuestBookItem::new,
            properties -> properties.stacksTo(1));

    public static final Supplier<TicketType> TERRITORY_WARMUP = TICKET_TYPES.register(
            "territory_warmup", () -> new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING));

    public Sc_qeusts(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        TICKET_TYPES.register(modBus);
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
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            QuestClient.configure(container, modBus);
        }
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
