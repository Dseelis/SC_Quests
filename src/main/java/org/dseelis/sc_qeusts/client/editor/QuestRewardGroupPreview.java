package org.dseelis.sc_qeusts.client.editor;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.dseelis.sc_qeusts.client.journal.QuestScreen;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.quest.QuestBook;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;
import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

final class QuestRewardGroupPreview extends QuestUiScreen {
    private static final int ROW_HEIGHT = 22;
    private final Screen parent;
    private final QuestBook.RewardGroup group;
    private int left;
    private int top;
    private int panel;
    private int rows;
    private int offset;
    private Button up;
    private Button down;

    QuestRewardGroupPreview(Screen parent, QuestBook.RewardGroup group) {
        super(Component.literal(group.name()));
        this.parent = parent;
        this.group = group;
    }

    @Override
    protected void init() {
        panel = Math.min(330, width - 24);
        rows = Math.clamp((height - 48) / ROW_HEIGHT, 1, 8);
        rows = Math.min(rows, Math.max(1, group.items().size()));
        left = (width - panel) / 2;
        top = (height - panelHeight()) / 2;
        addRenderableWidget(QuestButton.themed(Component.literal("×"), button -> onClose())
                .bounds(left + panel - 18, top + 5, 18, 18).tooltip(Tooltip.create(Component.translatable("gui.back")))
                .build(builder -> new QuestButton(builder, QuestTheme.Icon.CLOSE, true)));
        up = null;
        down = null;
        if (group.items().size() > rows) {
            up = addRenderableWidget(QuestButton.themed(Component.literal("↑"), button -> scroll(-1))
                    .bounds(left + panel - 58, top + 5, 18, 18)
                    .build(builder -> new QuestButton(builder, QuestTheme.Icon.ARROW_UP, true)));
            down = addRenderableWidget(QuestButton.themed(Component.literal("↓"), button -> scroll(1))
                    .bounds(left + panel - 38, top + 5, 18, 18)
                    .build(builder -> new QuestButton(builder, QuestTheme.Icon.ARROW_DOWN, true)));
        }
        scroll(0);
    }

    private int panelHeight() {
        return 32 + rows * ROW_HEIGHT;
    }

    private void scroll(int amount) {
        int max = Math.max(0, group.items().size() - rows);
        offset = Math.clamp(offset + amount, 0, max);
        if (up != null && down != null) {
            up.active = offset > 0;
            down.active = offset < max;
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        drawDialog(graphics, parent, left - 8, top, left + panel + 8, top + panelHeight(), partialTick);
        graphics.drawString(font, QuestScreen.fitText(font, title, panel - (up == null ? 24 : 64)), left, top + 10, ACCENT.value());
        for (int i = 0; i < rows && offset + i < group.items().size(); i++) {
            var reward = group.items().get(offset + i);
            int y = top + 27 + i * ROW_HEIGHT;
            boolean hover = mouseX >= left && mouseX < left + panel && mouseY >= y && mouseY < y + ROW_HEIGHT - 2;
            graphics.fill(left, y, left + panel, y + ROW_HEIGHT - 2, hover ? LIST_HOVER.value() : LIST_ROW.value());
            var stack = QuestScreen.rewardStack(reward);
            graphics.renderItem(stack, left + 3, y + 2);
            Component weight = tr("reward_weight_value", reward.weight());
            int weightWidth = Math.min(panel / 3, font.width(weight));
            var label = QuestScreen.tr("reward_item", reward.count(), stack.getHoverName());
            graphics.drawString(font, QuestScreen.fitText(font, label, panel - weightWidth - 32), left + 23, y + 6, TEXT.value());
            graphics.drawString(font, QuestScreen.fitText(font, weight, weightWidth), left + panel - weightWidth - 5, y + 6, MUTED.value());
            if (hover) graphics.renderTooltip(font, stack, mouseX, mouseY);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        finishDialog(graphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (x >= left && x < left + panel && y >= top + 27 && y < top + panelHeight() && vertical != 0) {
            scroll(vertical > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
