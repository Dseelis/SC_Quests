package org.dseelis.sc_qeusts.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestMultilineEditBox extends MultiLineEditBox {
    public QuestMultilineEditBox(Font font, int x, int y, int width, int height, Component placeholder, Component message) {
        super(font, x, y, width, height, placeholder, message);
    }

    @Override
    protected void renderBorder(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, INPUT.value());
        graphics.renderOutline(x, y, width, height, (isFocused() ? INPUT_FOCUS : INPUT_BORDER).value());
    }

    @Override
    protected void renderDecorations(GuiGraphics graphics) {
        if (scrollbarVisible()) {
            int height = getHeight();
            int thumb = Mth.clamp(height * height / Math.max(1, getInnerHeight() + 4), Math.min(12, height), height);
            int y = getY() + (int) ((height - thumb) * scrollAmount() / Math.max(1, getMaxScrollAmount()));
            int x = getRight();
            graphics.fill(x, getY(), x + scrollbarWidth(), getBottom(), INPUT.value());
            graphics.fill(x + 1, y, x + scrollbarWidth() - 1, y + thumb, SCROLLBAR.value());
        }
    }
}
