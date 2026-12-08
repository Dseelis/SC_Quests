package org.dseelis.sc_qeusts.client.picker;

import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestEditBox;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;
import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestTexturePicker extends QuestUiScreen {
    private static final int CELL = 34;
    private final Screen parent;
    private final Consumer<String> select;
    private List<Identifier> textures;
    private List<Identifier> matches = List.of();
    private String query = "";
    private int offset;
    private int columns;
    private int rows;
    private int left;
    private int top;

    public QuestTexturePicker(Screen parent, Consumer<String> select) {
        super(tr("textures_title"));
        this.parent = parent;
        this.select = select;
    }

    @Override
    protected void init() {
        if (textures == null) {
            textures = minecraft.getResourceManager().listResources("textures", id -> id.getPath().endsWith(".png"))
                    .keySet().stream().sorted().toList();
        }
        columns = Mth.clamp((width - 32) / CELL, 1, 12);
        rows = Mth.clamp((height - 94) / CELL, 1, 7);
        left = (width - columns * CELL) / 2;
        top = (height - (rows * CELL + 69)) / 2;
        EditBox search = new QuestEditBox(font, left, top + 22, columns * CELL, 18, tr("textures_search"));
        search.setHint(tr("textures_search"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            offset = 0;
            filter();
        });
        addRenderableWidget(search);
        setInitialFocus(search);
        addRenderableWidget(Button.builder(tr("back"), button -> onClose())
                .bounds(left + columns * CELL - 68, gridTop() + rows * CELL + 5, 68, 18).build(QuestButton::new));
        filter();
    }

    private void filter() {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        String[] words = needle.split("\\s+");
        matches = textures.stream().filter(id -> {
            for (String word : words) {
                if (word.startsWith("@") ? !id.getNamespace().contains(word.substring(1)) : !id.toString().contains(word)) return false;
            }
            return true;
        }).toList();
        offset = Math.min(offset, maxOffset());
    }

    private int gridTop() { return top + 43; }
    private int maxOffset() { return Math.max(0, (matches.size() + columns - 1) / columns - rows); }

    private int index(double x, double y) {
        if (x < left || x >= left + columns * CELL || y < gridTop() || y >= gridTop() + rows * CELL) return -1;
        return (offset + ((int) y - gridTop()) / CELL) * columns + ((int) x - left) / CELL;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int x, int y, float partialTick) {
        drawDialog(graphics, parent, left - 8, top, left + columns * CELL + 8, gridTop() + rows * CELL + 31, partialTick);
        graphics.text(font, title, left, top + 8, ACCENT.value());
        int hovered = index(x, y);
        for (int slot = 0; slot < columns * rows && offset * columns + slot < matches.size(); slot++) {
            int i = offset * columns + slot;
            int cx = left + slot % columns * CELL;
            int cy = gridTop() + slot / columns * CELL;
            graphics.fill(cx, cy, cx + CELL - 2, cy + CELL - 2, i == hovered ? MENU_HOVER.value() : MAP.value());
            QuestTheme.drawFittedTexture(graphics, matches.get(i), cx + 4, cy + 4, CELL - 10);
        }
        if (matches.isEmpty()) graphics.text(font, tr("textures_empty"), left, gridTop() + 7, MUTED.value());
        super.extractRenderState(graphics, x, y, partialTick);
        if (hovered >= 0 && hovered < matches.size()) {
            graphics.setTooltipForNextFrame(font, Component.literal(matches.get(hovered).toString()), x, y);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        int index = index(x, y);
        if (button == 0 && index >= 0 && index < matches.size()) {
            select.accept(matches.get(index).toString());
            onClose();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (index(x, y) >= 0 && vertical != 0) {
            offset = Mth.clamp(offset + (vertical < 0 ? 1 : -1), 0, maxOffset());
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
