package org.dseelis.sc_qeusts.client.journal;

import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.network.QuestNetwork;
import org.dseelis.sc_qeusts.quest.QuestBook;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;
import static org.dseelis.sc_qeusts.client.journal.QuestScreen.tr;

final class QuestRewardChoiceScreen extends QuestUiScreen {
    private final QuestScreen journal;
    private final QuestBook.Quest quest;
    private int panel;
    private int left;
    private int rows;
    private int offset;

    QuestRewardChoiceScreen(QuestScreen journal, QuestBook.Quest quest) {
        super(tr("reward_choice"));
        this.journal = journal;
        this.quest = quest;
    }

    @Override
    protected void init() {
        rows = Math.max(1, (height - 62) / 22);
        panel = Math.min(320, width - 20);
        left = (width - panel) / 2;
        offset = Mth.clamp(offset, 0, Math.max(0, quest.rewards().size() - rows));
        for (int i = offset; i < Math.min(offset + rows, quest.rewards().size()); i++) {
            int index = i;
            var reward = quest.rewards().get(i);
            var item = QuestScreen.rewardStack(reward);
            addRenderableWidget(Button.builder(tr("reward_item", reward.count(), item.getHoverName()), widget -> {
                QuestClient.send(QuestNetwork.Action.CLAIM, quest.id(), Integer.toString(index));
                onClose();
            }).bounds(left, 33 + (i - offset) * 22, panel, 20).build(builder -> new QuestButton(builder, item)));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), widget -> onClose())
                .bounds(left + panel - 70, height - 24, 70, 18).build(QuestButton::new));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int x, int y, float partialTick) {
        drawBackground(graphics);
        graphics.centeredText(font, title, width / 2, 13, ACCENT.value());
        super.extractRenderState(graphics, x, y, partialTick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0) return false;
        offset = Mth.clamp(offset + (vertical > 0 ? -1 : 1), 0, Math.max(0, quest.rewards().size() - rows));
        rebuildWidgets();
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(journal);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
