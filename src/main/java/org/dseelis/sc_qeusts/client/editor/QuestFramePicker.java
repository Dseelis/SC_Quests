package org.dseelis.sc_qeusts.client.editor;

import org.dseelis.sc_qeusts.client.journal.QuestNodeFrame;
import org.dseelis.sc_qeusts.client.journal.QuestScreen;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.quest.QuestBook;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;
import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

final class QuestFramePicker extends QuestUiScreen {
    private final Screen previous;
    private final QuestDraft.Node node;
    private final Map<QuestBook.Shape, Button> shapeButtons = new EnumMap<>(QuestBook.Shape.class);
    private final Map<QuestBook.FrameStyle, Button> styleButtons = new EnumMap<>(QuestBook.FrameStyle.class);
    private QuestBook.Shape shape;
    private QuestBook.FrameStyle style;
    private int left;
    private int panel;
    private int top;

    QuestFramePicker(Screen previous, QuestDraft.Node node) {
        super(tr("quest_frame"));
        this.previous = previous;
        this.node = node;
        shape = node.rules.shape();
        style = node.rules.frameStyle();
    }

    @Override
    protected void init() {
        panel = Math.min(width - 24, 450);
        top = Math.max(2, (height - 163) / 2);
        left = (width - panel) / 2;
        styleButtons.clear();
        shapeButtons.clear();
        int styleWidth = panel / QuestBook.FrameStyle.values().length;
        for (var option : QuestBook.FrameStyle.values()) {
            var label = tr("frame_style_" + option.name().toLowerCase(Locale.ROOT));
            styleButtons.put(option, button(label, left + option.ordinal() * styleWidth, top + 32, styleWidth - 4, () -> {
                style = option;
                updateSelection();
            }));
        }

        int tileWidth = panel / QuestBook.Shape.values().length;
        for (var option : QuestBook.Shape.values()) {
            var label = tr("shape_" + option.name().toLowerCase(Locale.ROOT));
            shapeButtons.put(option, button(label, left + option.ordinal() * tileWidth, top + 105, tileWidth - 4, () -> {
                shape = option;
                updateSelection();
            }));
        }
        button(tr("back"), left + panel - 150, top + 136, 70, this::onClose);
        button(tr("apply"), left + panel - 74, top + 136, 74, () -> {
            node.rules = node.rules.frame(shape, style);
            onClose();
        });
        updateSelection();
    }

    private void updateSelection() {
        styleButtons.forEach((option, button) -> button.active = option != style);
        shapeButtons.forEach((option, button) -> button.active = option != shape);
    }

    private Button button(Component label, int x, int y, int width, Runnable action) {
        return addRenderableWidget(Button.builder(label, widget -> action.run()).bounds(x, y, width, 18)
                .tooltip(Tooltip.create(label)).build(QuestButton::new));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawDialog(graphics, previous, left - 8, top, left + panel + 8, top + 162, partialTick);
        graphics.text(font, title, left, top + 13, ACCENT.value());
        int tileWidth = panel / QuestBook.Shape.values().length;
        var icon = QuestScreen.iconStack(node.icon);
        for (var option : QuestBook.Shape.values()) {
            int x = left + option.ordinal() * tileWidth + (tileWidth - 4) / 2;
            int radius = Math.min(19, tileWidth / 2 - 4);
            QuestNodeFrame.draw(graphics, x, top + 78, radius, option, style, MUTED.value(), NODE_BACKGROUND.value(), false);
            graphics.item(icon, x - 8, top + 70);
            if (option == shape) {
                QuestNodeFrame.highlight(graphics, x, top + 78, radius, NODE_SELECTED.value());
            }
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        if (button == 0 && y >= top + 55 && y < top + 104 && x >= left) {
            int tileWidth = panel / QuestBook.Shape.values().length;
            int index = ((int) x - left) / tileWidth;
            if (index < QuestBook.Shape.values().length) {
                shape = QuestBook.Shape.values()[index];
                updateSelection();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(previous);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
