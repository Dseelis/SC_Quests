package org.dseelis.sc_qeusts.client.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import net.minecraft.network.chat.Component;

public abstract class QuestUiScreen extends Screen {
    protected QuestUiScreen(Component title) {
        super(title);
    }

    protected final void drawBackground(GuiGraphicsExtractor graphics) {
        graphics.fillGradient(0, 0, width, height,
                QuestTheme.Color.BACKGROUND_TOP.value(), QuestTheme.Color.BACKGROUND_BOTTOM.value());
    }

    protected final void drawDialog(GuiGraphicsExtractor graphics, Screen parent, int left, int top, int right, int bottom,
                                    float partialTick) {
        boolean parentReady = parent.width == width && parent.height == height;
        if (parentReady) {
            parent.extractRenderState(graphics, -1, -1, partialTick);
        } else {
            drawBackground(graphics);
        }
        graphics.nextStratum();
        if (parentReady) graphics.fill(0, 0, width, height, 0x66000000);
        graphics.fill(left, top, right, bottom, QuestTheme.Color.PANEL.value());
        graphics.outline(left, top, right - left, bottom - top, QuestTheme.Color.BORDER.value());
    }

    protected static void divider(GuiGraphicsExtractor graphics, int x, int top, int bottom, boolean active) {
        int center = (top + bottom) / 2;
        int color = active ? QuestTheme.Color.ACCENT.value() : QuestTheme.Color.BORDER.value();
        graphics.fill(x, top, x + 1, bottom, color);
        for (int y = center - 6; y <= center + 6; y += 4) graphics.fill(x - 1, y, x + 2, y + 2, color);
    }

    @Override
    public final void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Quest screens draw their gradient before their content and widgets.
    }
}
