package org.dseelis.sc_qeusts.client;

import org.dseelis.sc_qeusts.client.config.QuestConfigScreen;
import org.dseelis.sc_qeusts.client.editor.QuestEditorScreen;
import org.dseelis.sc_qeusts.client.integration.QuestInventoryShortcut;
import org.dseelis.sc_qeusts.client.integration.QuestViewerOverlay;
import org.dseelis.sc_qeusts.client.integration.RecipeViewer;
import org.dseelis.sc_qeusts.client.integration.TerritoryOverlay;
import org.dseelis.sc_qeusts.client.journal.QuestScreen;
import org.dseelis.sc_qeusts.client.journal.TeamScreen;
import org.dseelis.sc_qeusts.client.journal.TeamTerritoryScreen;
import org.dseelis.sc_qeusts.client.journal.TeamTerritoryAccessScreen;
import org.dseelis.sc_qeusts.client.ui.QuestCompletionToast;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestLinkStyle;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.network.QuestNetwork;
import org.dseelis.sc_qeusts.network.TerritoryNetwork;
import org.dseelis.sc_qeusts.quest.QuestBook;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class QuestClient {
    public static final KeyMapping OPEN = new KeyMapping("key.sc_qeusts.open", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, "key.categories.sc_qeusts");
    private static final ModConfigSpec CONFIG;
    public static final ModConfigSpec.EnumValue<RecipeViewer.Viewer> VIEWER;
    public static final ModConfigSpec.EnumValue<QuestLinkStyle.Style> LINK_STYLE;
    public static final ModConfigSpec.BooleanValue SHOW_INVENTORY;
    public static final ModConfigSpec.BooleanValue SHOW_QUEST_LABELS;
    public static final ModConfigSpec.BooleanValue SHOW_QUEST_HOVER_TITLE;
    public static final ModConfigSpec.BooleanValue JOURNEYMAP_TERRITORY;
    public static final QuestTheme.Options THEME;
    public static final ModConfigSpec.IntValue CHAPTER_WIDTH;
    public static final ModConfigSpec.IntValue DETAIL_WIDTH;
    public static final ModConfigSpec.IntValue EDITOR_SIDEBAR_WIDTH;
    private static QuestScreen journal;
    private static Screen recipeParent;
    private static boolean recipesFromJournal;
    private static String pinned;
    private static int refreshTicks;
    private static QuestBook.View lastTrackedView;
    private static final QuestNetwork.SnapshotReader SNAPSHOTS = new QuestNetwork.SnapshotReader();

    static {
        var builder = new ModConfigSpec.Builder();
        LINK_STYLE = builder.defineEnum("questLinkStyle", QuestLinkStyle.Style.LINE);
        VIEWER = builder.comment("Recipe viewer used by the quest journal.")
                .defineEnum("recipeViewer", RecipeViewer.Viewer.AUTO);
        SHOW_INVENTORY = builder.define("showInventoryButton", true);
        SHOW_QUEST_LABELS = builder.define("showQuestLabels", false);
        SHOW_QUEST_HOVER_TITLE = builder.define("showQuestHoverTitle", true);
        JOURNEYMAP_TERRITORY = builder.comment("Show claimed chunks in JourneyMap when available.").define("journeyMapTerritory", true);
        THEME = new QuestTheme.Options(builder);
        builder.push("layout");
        CHAPTER_WIDTH = builder.defineInRange("chapterWidth", 0, 0, 4096);
        DETAIL_WIDTH = builder.defineInRange("detailWidth", 0, 0, 4096);
        EDITOR_SIDEBAR_WIDTH = builder.defineInRange("editorChapterWidth", 0, 0, 4096);
        builder.pop();
        CONFIG = builder.build();
    }

    public static void configure(ModContainer container, IEventBus modBus) {
        container.registerConfig(ModConfig.Type.CLIENT, CONFIG);
        if (ModList.get().isLoaded("cloth_config")) {
            container.registerExtensionPoint(IConfigScreenFactory.class,
                    (mod, parent) -> QuestConfigScreen.create(parent));
        }
        modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(OPEN));
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((ResourceManagerReloadListener) manager -> QuestTheme.clearTextures()));
        NeoForge.EVENT_BUS.addListener(QuestClient::tooltip);
        NeoForge.EVENT_BUS.addListener(QuestClient::tick);
        NeoForge.EVENT_BUS.addListener(QuestClient::renderTracker);
        NeoForge.EVENT_BUS.addListener(QuestInventoryShortcut::init);
        QuestInventoryShortcut.registerFtbSidebar();
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, QuestInventoryShortcut::render);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, QuestInventoryShortcut::click);
        NeoForge.EVENT_BUS.addListener(QuestClient::opening);
        NeoForge.EVENT_BUS.addListener(QuestClient::logout);
    }

    private static void tooltip(RenderTooltipEvent.Color event) {
        if (Minecraft.getInstance().screen instanceof QuestUiScreen) {
            event.setBackground(QuestTheme.Color.TOOLTIP_BACKGROUND.value());
            int border = QuestTheme.Color.TOOLTIP_BORDER.value();
            event.setBorderStart(border);
            event.setBorderEnd(border);
        }
    }

    public static void send(QuestNetwork.Action action, String quest, String task) {
        if (Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(new QuestNetwork.Request(action, quest, task));
        }
    }

    public static void receive(QuestNetwork.Snapshot packet) {
        String json = SNAPSHOTS.accept(packet);
        if (journal != null && json != null) {
            journal.update(json.isEmpty() ? null : QuestBook.JSON.fromJson(json, QuestBook.View.class));
            lastTrackedView = journal.playerView();
            if (Minecraft.getInstance().screen instanceof TeamScreen team) {
                team.update();
            }
        }
    }

    public static void receive(TerritoryNetwork.View packet) {
        if (packet.overlay()) TerritoryOverlay.receive(packet);
        else if (Minecraft.getInstance().screen instanceof TeamTerritoryScreen territory) territory.receive(packet);
    }

    public static void receive(TerritoryNetwork.Access packet) {
        if (Minecraft.getInstance().screen instanceof TeamTerritoryAccessScreen access) access.receive(packet);
    }

    public static void receive(TerritoryNetwork.Notice packet) {
        if (Minecraft.getInstance().screen instanceof TeamTerritoryScreen territory) territory.receive(packet);
        if (Minecraft.getInstance().screen instanceof TeamTerritoryAccessScreen access) access.receive(packet);
    }

    public static void receive(QuestNetwork.TeamNotice packet) {
        if (Minecraft.getInstance().screen instanceof TeamScreen team) {
            team.notice(packet.notice());
        }
    }

    public static void receive(QuestNetwork.EditNotice packet) {
        if (Minecraft.getInstance().screen instanceof QuestEditorScreen editor) {
            editor.notice(packet);
        }
    }

    public static void returnFromEmi(Screen parent) {
        recipeParent = parent;
    }

    public static void markRecipeReturn() {
        recipesFromJournal = true;
    }

    public static void openFromShortcut(Screen previous) {
        if (recipesFromJournal && journal != null && QuestViewerOverlay.isRecipeScreen(previous)) {
            Minecraft.getInstance().setScreen(journal);
        } else {
            open(previous);
        }
    }

    public static void open(Screen previous) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.getConnection() != null) {
            recipeParent = null;
            recipesFromJournal = false;
            QuestScreen cached = journal;
            journal = new QuestScreen(previous);
            minecraft.setScreen(journal);
            if (cached != null && cached.hasSnapshot()) {
                journal.update(cached.questView());
            }
            send(QuestNetwork.Action.OPEN, "", "");
        }
    }

    private static void tick(ClientTickEvent.Post event) {
        TerritoryOverlay.tick();
        boolean pressed = false;
        while (OPEN.consumeClick()) {
            pressed = true;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (pressed && minecraft.screen == null) {
            open(null);
        }
        if (journal != null && minecraft.player != null && minecraft.screen == null && ++refreshTicks >= 40) {
            refreshTicks = 0;
            send(QuestNetwork.Action.REFRESH, "", "");
        }
    }

    public static boolean isPinned(String quest) {
        return quest.equals(pinned);
    }

    public static void togglePinned(String quest) {
        pinned = isPinned(quest) ? null : quest;
    }

    public static void receive(QuestNetwork.Completed packet) {
        var title = QuestScreen.questTitle(packet.quest(), packet.title(), packet.titleItem());
        var icon = QuestScreen.iconStack(packet.icon());
        Minecraft.getInstance().getToasts().addToast(new QuestCompletionToast(title, icon));
    }

    private static void renderTracker(RenderGuiEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        if (pinned == null || lastTrackedView == null || minecraft.options.hideGui || minecraft.screen != null) {
            return;
        }
        var status = lastTrackedView.status().get(pinned);
        if (status == null) {
            return;
        }
        var quest = lastTrackedView.book().quests().stream().filter(entry -> isPinned(entry.id())).findFirst().orElse(null);
        if (quest == null) {
            return;
        }
        var graphics = event.getGuiGraphics();
        int panel = Math.min(graphics.guiWidth() / 2, 188);
        int right = graphics.guiWidth() - 8;
        int left = right - panel;
        int visibleTasks = Math.min(quest.tasks().size(), Math.max(1, (graphics.guiHeight() - 66) / 11));
        int extra = status.hiddenTasks() > 0 ? 1 : 0;
        int top = 34;
        graphics.fill(left, top, right, top + 21 + (visibleTasks + extra) * 11, (QuestTheme.Color.PANEL.value() & 0xFFFFFF) | 0x88000000);
        graphics.drawString(minecraft.font, QuestScreen.fitText(minecraft.font, QuestScreen.questTitle(quest), panel - 14),
                left + 6, top + 6, QuestTheme.Color.ACCENT.value());
        for (int i = 0; i < visibleTasks; i++) {
            var task = quest.tasks().get(i);
            int value = status.counts().getOrDefault(task.id(), 0);
            Component count = QuestScreen.tr("task_progress_compact", value, task.count());
            int countWidth = minecraft.font.width(count);
            int y = top + 19 + i * 11;
            Component label = QuestScreen.fitText(minecraft.font, QuestScreen.taskLabel(task), panel - countWidth - 18);
            int color = value >= task.count() ? QuestTheme.Color.TASK_DONE.value() : QuestTheme.Color.TEXT.value();
            graphics.drawString(minecraft.font, label, left + 6, y, color);
            graphics.drawString(minecraft.font, count, right - countWidth - 6, y, color);
        }
        if (extra > 0) {
            graphics.drawString(minecraft.font, QuestScreen.fitText(minecraft.font,
                            QuestScreen.tr("secret_tasks", status.hiddenTasks()), panel - 14), left + 6,
                    top + 19 + visibleTasks * 11, QuestTheme.Color.MUTED.value());
        }
    }

    public static boolean isPlayerInventory(Screen screen) {
        return screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen;
    }

    public static boolean canShowInventoryShortcut(Screen screen) {
        return isPlayerInventory(screen) && screen != recipeParent && SHOW_INVENTORY.get();
    }

    private static void opening(ScreenEvent.Opening event) {
        if (recipeParent != null && event.getNewScreen() == recipeParent && event.getCurrentScreen() != journal) {
            event.setNewScreen(journal);
            recipeParent = null;
        }
        if (!QuestViewerOverlay.isRecipeScreen(event.getNewScreen())) {
            recipesFromJournal = false;
        }
    }

    private static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        TerritoryOverlay.clear();
        journal = null;
        pinned = null;
        lastTrackedView = null;
        SNAPSHOTS.clear();
        refreshTicks = 0;
        recipeParent = null;
        recipesFromJournal = false;
    }
}
