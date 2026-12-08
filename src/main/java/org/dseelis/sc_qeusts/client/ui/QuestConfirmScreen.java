package org.dseelis.sc_qeusts.client.ui;

import org.dseelis.sc_qeusts.client.journal.QuestScreen;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestConfirmScreen extends QuestUiScreen {
    private final BooleanConsumer callback;
    private final Component message;
    private int panel;

    public QuestConfirmScreen(BooleanConsumer callback, Component title, Component message) {
        super(title);
        this.callback = callback;
        this.message = message;
    }

    @Override
    protected void init() {
        panel = Math.min(width - 24, 360);
        int buttonWidth = (panel - 12) / 2;
        int left = (width - panel) / 2;
        int y = height / 2 + 46;
        addRenderableWidget(Button.builder(CommonComponents.GUI_YES, button -> callback.accept(true))
                .bounds(left, y, buttonWidth, 20).build(QuestButton::new));
        addRenderableWidget(Button.builder(CommonComponents.GUI_NO, button -> onClose())
                .bounds(left + panel - buttonWidth, y, buttonWidth, 20).build(QuestButton::new));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawBackground(graphics);
        int left = (width - panel) / 2;
        int top = height / 2 - 48;
        graphics.fill(left - 6, top, left + panel + 6, height / 2 + 73, PANEL.value());
        graphics.outline(left - 6, top, panel + 12, 121, BORDER.value());
        graphics.centeredText(font, QuestScreen.fitText(font, title, panel), width / 2, top + 10, ACCENT.value());
        graphics.textWithWordWrap(font, message, left + 4, top + 31, panel - 8, TEXT.value());
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public Component getNarrationMessage() {
        return CommonComponents.joinForNarration(title, message);
    }

    @Override
    public void onClose() {
        callback.accept(false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
