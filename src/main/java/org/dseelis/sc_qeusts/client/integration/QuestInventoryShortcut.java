package org.dseelis.sc_qeusts.client.integration;

import org.dseelis.sc_qeusts.Sc_qeusts;
import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.slf4j.Logger;

import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class QuestInventoryShortcut {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation FTB_BUTTON = Sc_qeusts.id("quests");
    private static final ResourceLocation FTB_ACTION = Sc_qeusts.id("open_gui");
    private static boolean ftbRegistered;

    public static void registerFtbSidebar() {
        if (!ModList.get().isLoaded("ftblibrary")) return;
        try {
            Class<?> event = Class.forName("dev.architectury.event.Event");
            var register = event.getMethod("register", Object.class);
            Class<?> click = Class.forName("dev.ftb.mods.ftblibrary.ui.CustomClickEvent");
            Class<?> created = Class.forName("dev.ftb.mods.ftblibrary.api.sidebar.SidebarButtonCreatedEvent");
            Class<?> sidebarButton = Class.forName("dev.ftb.mods.ftblibrary.api.sidebar.SidebarButton");
            Class<?> actor = Class.forName("dev.architectury.event.EventActor");
            Class<?> result = Class.forName("dev.architectury.event.EventResult");
            var clickId = click.getMethod("id");
            var getButton = created.getMethod("getButton");
            var buttonId = sidebarButton.getMethod("getId");
            var addVisibility = sidebarButton.getMethod("addVisibilityCondition", BooleanSupplier.class);
            Object pass = result.getMethod("pass").invoke(null);
            Object handled = result.getMethod("interruptFalse").invoke(null);
            Object clickHandler = Proxy.newProxyInstance(actor.getClassLoader(), new Class<?>[]{actor}, (proxy, method, args) -> {
                return switch (method.getName()) {
                    case "act" -> {
                        if (!FTB_ACTION.equals(clickId.invoke(args[0]))) yield pass;
                        Screen current = Minecraft.getInstance().screen;
                        if (QuestClient.canShowInventoryShortcut(current)) QuestClient.openFromShortcut(current);
                        yield handled;
                    }
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> FTB_ACTION.toString();
                    default -> throw new UnsupportedOperationException(method.toString());
                };
            });
            Consumer<Object> configureButton = notification -> {
                try {
                    Object button = getButton.invoke(notification);
                    if (!FTB_BUTTON.equals(buttonId.invoke(button))) return;
                    BooleanSupplier visible = () -> QuestClient.canShowInventoryShortcut(Minecraft.getInstance().screen);
                    addVisibility.invoke(button, visible);
                } catch (ReflectiveOperationException exception) {
                    LOGGER.warn("Could not configure the SC Quests sidebar button", exception);
                }
            };
            register.invoke(click.getField("EVENT").get(null), clickHandler);
            register.invoke(created.getField("EVENT").get(null), configureButton);
            ftbRegistered = true;
        } catch (ReflectiveOperationException | LinkageError exception) {
            LOGGER.warn("Could not register the SC Quests shortcut with FTB Library", exception);
        }
    }

    public static void init(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        boolean recipe = QuestViewerOverlay.isRecipeScreen(screen);
        if (recipe || QuestClient.canShowInventoryShortcut(screen) && !useFtbSidebar()) {
            event.addListener(new IconButton(screen));
        }
    }

    public static void render(ScreenEvent.Render.Post event) {
        IconButton button = findButton(event.getScreen());
        if (button != null && button.position(event.getScreen())) {
            button.drawIcon(event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
        }
    }

    public static void click(ScreenEvent.MouseButtonPressed.Pre event) {
        IconButton button = findButton(event.getScreen());
        if (button != null && button.position(event.getScreen())
                && button.mouseClicked(event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    private static IconButton findButton(Screen screen) {
        if (QuestClient.canShowInventoryShortcut(screen)
                || QuestClient.SHOW_INVENTORY.get() && QuestViewerOverlay.isRecipeScreen(screen)) {
            for (var child : screen.children()) {
                if (child instanceof IconButton button) {
                    return button;
                }
            }
        }
        return null;
    }

    private static boolean useFtbSidebar() {
        return ftbRegistered && Minecraft.getInstance().getResourceManager()
                .getResource(Sc_qeusts.id("sidebar_buttons/quests.json")).isPresent();
    }

    private static final class IconButton extends Button {
        private static final int SIZE = 20;
        private static final int MARGIN = 4;

        IconButton(Screen previous) {
            super(MARGIN, MARGIN, SIZE, SIZE, Component.translatable("screen.sc_qeusts.quests"),
                    button -> QuestClient.openFromShortcut(previous), DEFAULT_NARRATION);
            setTooltip(Tooltip.create(Component.translatable("key.sc_qeusts.open")));
            visible = false;
        }

        boolean position(Screen screen) {
            QuestViewerOverlay.Bounds bounds = QuestViewerOverlay.shortcut(screen, SIZE);
            if (bounds != null) {
                setPosition(bounds.x(), bounds.y());
            } else {
                setPosition(MARGIN, MARGIN);
            }
            visible = bounds != null || QuestClient.canShowInventoryShortcut(screen);
            return visible;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            // Draw on the overlay layer after the inventory and its recipe viewers.
        }

        void drawIcon(GuiGraphics graphics, int mouseX, int mouseY) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 380);
            QuestButton.drawFrame(graphics, getX(), getY(), SIZE, SIZE, true, isMouseOver(mouseX, mouseY) || isFocused());
            QuestTheme.Icon.SHORTCUT.draw(graphics, getX() + 2, getY() + 2, 16);
            graphics.pose().popPose();
        }
    }
}
