package org.dseelis.sc_qeusts.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestEditBox extends EditBox {
    public QuestEditBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x + 4, y, width - 8, height, message);
        setBordered(false);
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(getX() - 4, getY(), getRight() + 4, getBottom(), INPUT.value());
        graphics.outline(getX() - 4, getY(), getWidth() + 8, getHeight(), (isFocused() ? INPUT_FOCUS : INPUT_BORDER).value());
        setTextColor(INPUT_TEXT.value());
        setTextColorUneditable(MUTED.value());
        graphics.pose().pushMatrix();
        graphics.pose().translate(0, (getHeight() - 8) / 2);
        super.extractWidgetRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popMatrix();
    }
}
