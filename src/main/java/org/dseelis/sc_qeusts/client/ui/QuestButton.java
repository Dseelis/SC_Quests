package org.dseelis.sc_qeusts.client.ui;

import org.dseelis.sc_qeusts.client.journal.QuestScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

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
        super(builder);
        this.icon = icon;
        this.iconOnly = iconOnly;
        this.item = item;
        this.iconTint = iconTint;
    }

    public static QuestButton editorToggle(Builder builder, boolean selected) {
        return new QuestButton(builder, QuestTheme.Icon.EDITOR, true, ItemStack.EMPTY,
                selected ? 0xF8BD1C : 0xDBDBDB);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        boolean hover = isHoveredOrFocused();
        drawFrame(graphics, getX(), getY(), getWidth(), getHeight(), active, hover);
        int color = !active ? BUTTON_DISABLED_TEXT.value() : hover ? BUTTON_HOVER_TEXT.value() : BUTTON_TEXT.value();
        var font = Minecraft.getInstance().font;
        if (item.isEmpty() && (icon == null || !icon.isVisible())) {
            int textX = getX() + (getWidth() - font.width(getMessage())) / 2;
            graphics.enableScissor(getX() + 2, getY(), getRight() - 2, getBottom());
            graphics.text(font, getMessage(), textX, getY() + (getHeight() - 8) / 2, color);
            graphics.disableScissor();
            return;
        }

        int edge = Math.min(item.isEmpty() ? 12 : 16, getHeight() - 2);
        int iconX = iconOnly ? getX() + (getWidth() - edge) / 2 : getX() + 3;
        int iconY = getY() + (getHeight() - edge) / 2;
        if (item.isEmpty()) {
            icon.draw(graphics, iconX, iconY, edge, 0xFF000000 | iconTint);
        } else {
            graphics.item(item, iconX, iconY);
        }
        if (!iconOnly) {
            int left = iconX + edge + 3;
            int available = getRight() - left - 3;
            Component label = QuestScreen.fitText(font, getMessage(), available);
            graphics.centeredText(font, label, left + available / 2, getY() + (getHeight() - 8) / 2, color);
        }
    }

    public static void drawFrame(GuiGraphicsExtractor graphics, int x, int y, int width, int height, boolean active, boolean hover) {
        int fill = !active ? BUTTON_DISABLED.value() : hover ? BUTTON_HOVER.value() : BUTTON.value();
        graphics.fill(x, y, x + width, y + height, fill);
        graphics.outline(x, y, width, height, BUTTON_BORDER.value());
    }
}
