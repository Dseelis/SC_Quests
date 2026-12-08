package org.dseelis.sc_qeusts.client.ui;

import org.dseelis.sc_qeusts.client.journal.QuestScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.function.Function;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestButton extends Button {
    private final QuestTheme.Icon icon;
    private final boolean iconOnly;
    private final ItemStack item;
    private final int iconTint;

    public QuestButton(Builder builder) {
        this(builder, null, false);
    }

    public QuestButton(Builder builder, QuestTheme.Icon icon) {
        this(builder, icon, false);
    }

    public QuestButton(Builder builder, QuestTheme.Icon icon, boolean iconOnly) {
        this(builder, icon, iconOnly, ItemStack.EMPTY);
    }

    public QuestButton(Builder builder, ItemStack item) {
        this(builder, null, false, item);
    }

    private QuestButton(Builder builder, QuestTheme.Icon icon, boolean iconOnly, ItemStack item) {
        this(builder, icon, iconOnly, item, 0xFFFFFF);
    }

    private QuestButton(Builder builder, QuestTheme.Icon icon, boolean iconOnly, ItemStack item, int iconTint) {
        super(builder.x, builder.y, builder.width, builder.height, builder.message, builder.onPress, DEFAULT_NARRATION);
        setTooltip(builder.tooltip);
        this.icon = icon;
        this.iconOnly = iconOnly;
        this.item = item;
        this.iconTint = iconTint;
    }

    public static QuestButton editorToggle(Builder builder, boolean selected) {
        return new QuestButton(builder, QuestTheme.Icon.EDITOR, true, ItemStack.EMPTY,
                selected ? 0xF8BD1C : 0xDBDBDB);
    }

    public static Builder themed(Component message, OnPress onPress) {
        return new Builder(message, onPress);
    }

    public static final class Builder {
        private final Component message;
        private final OnPress onPress;
        private int x;
        private int y;
        private int width;
        private int height;
        private Tooltip tooltip;

        private Builder(Component message, OnPress onPress) {
            this.message = message;
            this.onPress = onPress;
        }

        public Builder bounds(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            return this;
        }

        public Builder tooltip(Tooltip tooltip) {
            this.tooltip = tooltip;
            return this;
        }

        public QuestButton build(Function<Builder, QuestButton> factory) {
            return factory.apply(this);
        }
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean hover = isHoveredOrFocused();
        drawFrame(graphics, getX(), getY(), getWidth(), getHeight(), active, hover);
        int color = !active ? BUTTON_DISABLED_TEXT.value() : hover ? BUTTON_HOVER_TEXT.value() : BUTTON_TEXT.value();
        var font = Minecraft.getInstance().font;
        if (item.isEmpty() && (icon == null || !icon.isVisible())) {
            renderString(graphics, font, color);
            return;
        }

        int edge = Math.min(item.isEmpty() ? 12 : 16, getHeight() - 2);
        int iconX = iconOnly ? getX() + (getWidth() - edge) / 2 : getX() + 3;
        int iconY = getY() + (getHeight() - edge) / 2;
        if (item.isEmpty()) {
            if (iconTint != 0xFFFFFF) {
                graphics.setColor((iconTint >> 16 & 255) / 255f, (iconTint >> 8 & 255) / 255f, (iconTint & 255) / 255f, 1);
            }
            icon.draw(graphics, iconX, iconY, edge);
            if (iconTint != 0xFFFFFF) graphics.setColor(1, 1, 1, 1);
        } else {
            graphics.renderItem(item, iconX, iconY);
        }
        if (!iconOnly) {
            int left = iconX + edge + 3;
            int available = getRight() - left - 3;
            Component label = QuestScreen.fitText(font, getMessage(), available);
            graphics.drawCenteredString(font, label, left + available / 2, getY() + (getHeight() - 8) / 2, color);
        }
    }

    public static void drawFrame(GuiGraphics graphics, int x, int y, int width, int height, boolean active, boolean hover) {
        int fill = !active ? BUTTON_DISABLED.value() : hover ? BUTTON_HOVER.value() : BUTTON.value();
        graphics.fill(x, y, x + width, y + height, fill);
        graphics.renderOutline(x, y, width, height, BUTTON_BORDER.value());
    }
}
