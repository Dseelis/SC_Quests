package org.dseelis.sc_qeusts.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import net.minecraft.network.chat.Component;

public abstract class QuestUiScreen extends Screen {
    private int dialogDepth;
    private boolean drawingDialog;
    private boolean drawingParent;
    private DialogTooltip dialogTooltip;
    protected QuestUiScreen(Component title) {
        super(title);
    }

    protected final void drawBackground(GuiGraphics graphics) {
        graphics.fillGradient(0, 0, width, height,
                QuestTheme.Color.BACKGROUND_TOP.value(), QuestTheme.Color.BACKGROUND_BOTTOM.value());
    }

    protected final void drawDialog(GuiGraphics graphics, Screen parent, int left, int top, int right, int bottom,
                                    float partialTick) {
        boolean parentReady = parent.width == width && parent.height == height;
        if (parentReady) {
            QuestUiScreen active = minecraft.screen instanceof QuestUiScreen screen ? screen : this;
            boolean previous = active.drawingParent;
            active.drawingParent = true;
            try {
                parent.render(graphics, -1, -1, partialTick);
            } finally {
                active.drawingParent = previous;
            }
            dialogDepth = parent instanceof QuestUiScreen screen ? screen.dialogDepth + 400 : 400;
        } else {
            drawBackground(graphics);
            dialogDepth = 400;
        }
        drawingDialog = true;
        dialogTooltip = null;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, dialogDepth);
        if (parentReady) graphics.fill(0, 0, width, height, 0x66000000);
        graphics.fill(left, top, right, bottom, QuestTheme.Color.PANEL.value());
        graphics.renderOutline(left, top, right - left, bottom - top, QuestTheme.Color.BORDER.value());
    }

    @Override
    public void setTooltipForNextRenderPass(List<FormattedCharSequence> lines, ClientTooltipPositioner positioner, boolean override) {
        if (drawingParent) {
            return;
        }
        if (!drawingDialog) {
            super.setTooltipForNextRenderPass(lines, positioner, override);
        } else if (dialogTooltip == null || override) {
            dialogTooltip = new DialogTooltip(lines, positioner);
        }
    }

    protected final void finishDialog(GuiGraphics graphics, int mouseX, int mouseY) {
        try {
            if (dialogTooltip != null) {
                // Vanilla normally draws widget tooltips after the dialog's drawing layer has been popped.
                graphics.renderTooltip(font, dialogTooltip.lines(), dialogTooltip.positioner(), mouseX, mouseY);
            }
        } finally {
            dialogTooltip = null;
            drawingDialog = false;
            graphics.pose().popPose();
        }
    }

    private record DialogTooltip(List<FormattedCharSequence> lines, ClientTooltipPositioner positioner) {}

    protected static void divider(GuiGraphics graphics, int x, int top, int bottom, boolean active) {
        int center = (top + bottom) / 2;
        int color = active ? QuestTheme.Color.ACCENT.value() : QuestTheme.Color.BORDER.value();
        graphics.fill(x, top, x + 1, bottom, color);
        for (int y = center - 6; y <= center + 6; y += 4) graphics.fill(x - 1, y, x + 2, y + 2, color);
    }

    @Override
    public final void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Quest screens draw their gradient before their content and widgets.
    }
}
