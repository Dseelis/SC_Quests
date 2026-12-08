package org.dseelis.sc_qeusts.client.picker;

import org.dseelis.sc_qeusts.client.journal.QuestScreen;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestEditBox;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestLinkPicker<T> extends QuestUiScreen {
    private final Screen previous;
    private final List<T> entries;
    private final Function<T, Component> label;
    private final Function<T, String> id;
    private final Consumer<T> select;
    private final Component hint;
    private final Component empty;
    private String query = "";
    private List<T> matches = List.of();
    private int left;
    private int panel;
    private int offset;
    private int rows;
    private int top;

    public QuestLinkPicker(Screen previous, Component title, List<T> entries,
                    Function<T, Component> label, Function<T, String> id, Consumer<T> select) {
        this(previous, title, entries, label, id, select, tr("find_link_hint"), tr("find_link_empty"));
    }

    public QuestLinkPicker(Screen previous, Component title, List<T> entries,
                    Function<T, Component> label, Function<T, String> id, Consumer<T> select,
                    Component hint, Component empty) {
        super(title);
        this.previous = previous;
        this.entries = entries;
        this.label = label;
        this.id = id;
        this.select = select;
        this.hint = hint;
        this.empty = empty;
    }

    @Override
    protected void init() {
        panel = Math.min(width - 24, 380);
        left = (width - panel) / 2;
        rows = Math.clamp((height - 80) / 20, 1, 8);
        top = (height - (77 + rows * 20)) / 2;
        EditBox search = new QuestEditBox(font, left, top + 29, panel, 18, title);
        search.setMaxLength(128);
        search.setHint(hint);
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            offset = 0;
            filter();
        });
        addRenderableWidget(search);
        setInitialFocus(search);
        addRenderableWidget(Button.builder(tr("back"), button -> onClose())
                .bounds(left + panel - 72, top + 52 + rows * 20, 72, 18).build(builder -> new QuestButton(builder, QuestTheme.Icon.BACK)));
        filter();
    }

    private void filter() {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        matches = entries.stream().filter(entry -> id.apply(entry).contains(needle)
                || label.apply(entry).getString().toLowerCase(Locale.ROOT).contains(needle)).toList();
        offset = Math.min(offset, Math.max(0, matches.size() - rows));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawDialog(graphics, previous, left - 8, top, left + panel + 8, top + 76 + rows * 20, partialTick);
        graphics.text(font, title, left, top + 12, ACCENT.value());
        for (int i = 0; i < rows && offset + i < matches.size(); i++) {
            int y = top + 52 + i * 20;
            boolean hover = mouseX >= left && mouseX < left + panel && mouseY >= y && mouseY < y + 18;
            graphics.fill(left, y, left + panel, y + 18, hover ? LIST_HOVER.value() : LIST_ROW.value());
            graphics.text(font, QuestScreen.fitText(font, label.apply(matches.get(offset + i)), panel - 10),
                    left + 5, y + 5, TEXT.value());
        }
        if (matches.isEmpty()) {
            graphics.centeredText(font, empty, width / 2, top + 61, MUTED.value());
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        if (button == 0 && x >= left && x < left + panel && y >= top + 52 && y < top + 52 + rows * 20) {
            int index = offset + ((int) y - top - 52) / 20;
            if (index < matches.size()) {
                select.accept(matches.get(index));
                if (minecraft.screen == this) onClose();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (y >= top + 52 && y < top + 52 + rows * 20 && vertical != 0) {
            offset = Mth.clamp(offset + (vertical > 0 ? -1 : 1), 0, Math.max(0, matches.size() - rows));
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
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
