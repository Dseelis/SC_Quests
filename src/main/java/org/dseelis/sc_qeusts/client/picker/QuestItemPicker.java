package org.dseelis.sc_qeusts.client.picker;

import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestEditBox;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestItemPicker extends QuestUiScreen {
    private static final int SLOT = 22;
    private static final int TOP = 55;

    private final Screen previous;
    private final Consumer<String> pick;
    private final boolean allowTags;
    private final String current;
    private final List<Entry> items;
    private final List<Entry> tags;
    private List<Entry> matches = List.of();
    private boolean showTags;
    private String query = "";
    private int left;
    private int panel;
    private int columns;
    private int rows;
    private int offset;
    private Button up;
    private Button down;

    public QuestItemPicker(Screen previous, String current, boolean allowTags, Consumer<String> pick) {
        super(tr("picker.title"));
        this.previous = previous;
        this.current = current;
        this.allowTags = allowTags;
        this.pick = pick;
        showTags = allowTags && current.startsWith("#");
        items = BuiltInRegistries.ITEM.entrySet().stream()
                .filter(entry -> entry.getValue() != Items.AIR)
                .map(entry -> new Entry(entry.getKey().identifier().toString(), entry.getValue().getDefaultInstance()))
                .sorted(Comparator.comparing(Entry::name).thenComparing(Entry::id)).toList();
        tags = allowTags ? BuiltInRegistries.ITEM.getTags()
                .filter(tag -> tag.size() != 0)
                .map(tag -> new Entry("#" + tag.key().location(), tag.get(0).value().getDefaultInstance()))
                .sorted(Comparator.comparing(Entry::id)).toList() : List.of();
    }

    @Override
    protected void init() {
        columns = Math.max(1, Math.min(15, (width - 20) / SLOT));
        rows = Math.max(1, (height - TOP - 32) / SLOT);
        panel = columns * SLOT;
        left = (width - panel) / 2;

        int toggleWidth = allowTags ? 66 : 0;
        EditBox search = new QuestEditBox(font, left, 29, panel - toggleWidth, 18, tr("picker.search"));
        search.setMaxLength(128);
        search.setHint(tr("picker.search"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            filter(true);
        });
        addRenderableWidget(search);
        setInitialFocus(search);

        if (allowTags) {
            addRenderableWidget(Button.builder(mode(), button -> {
                showTags = !showTags;
                button.setMessage(mode());
                filter(true);
            }).bounds(left + panel - 62, 29, 62, 18).build(QuestButton::new));
        }

        int footer = height - 24;
        addRenderableWidget(Button.builder(tr("back"), button -> onClose())
                .bounds(left + panel - 64, footer, 64, 18).build(builder -> new QuestButton(builder, QuestTheme.Icon.BACK)));
        up = addRenderableWidget(Button.builder(Component.literal("‹"), button -> scroll(-rows))
                .bounds(left, footer, 20, 18).build(builder -> new QuestButton(builder, QuestTheme.Icon.ARROW_LEFT, true)));
        down = addRenderableWidget(Button.builder(Component.literal("›"), button -> scroll(rows))
                .bounds(left + 23, footer, 20, 18).build(builder -> new QuestButton(builder, QuestTheme.Icon.ARROW_RIGHT, true)));
        filter(false);
    }

    private Component mode() {
        return tr(showTags ? "picker.tags" : "picker.items");
    }

    private void filter(boolean reset) {
        String[] terms = query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        matches = (showTags ? tags : items).stream().filter(entry -> matches(entry, terms)).toList();
        if (reset) {
            offset = 0;
        }
        scroll(0);
    }

    private static boolean matches(Entry entry, String[] terms) {
        String id = entry.id.toLowerCase(Locale.ROOT);
        String name = entry.name();
        String namespace = id.substring(id.startsWith("#") ? 1 : 0, id.indexOf(':'));
        for (String term : terms) {
            if (term.startsWith("@") ? !namespace.contains(term.substring(1)) : !(id.contains(term) || name.contains(term))) {
                return false;
            }
        }
        return true;
    }

    private void scroll(int delta) {
        int max = Math.max(0, Mth.positiveCeilDiv(matches.size(), columns) - rows);
        offset = Mth.clamp(offset + delta, 0, max);
        up.active = offset != 0;
        down.active = offset < max;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawBackground(graphics);
        graphics.text(font, title, left, 12, ACCENT.value());
        graphics.fill(left, TOP, left + panel, TOP + rows * SLOT, MAP.value());
        Entry hover = null;
        for (int cell = 0, first = offset * columns; cell < rows * columns && first + cell < matches.size(); cell++) {
            Entry entry = matches.get(first + cell);
            int x = left + cell % columns * SLOT;
            int y = TOP + cell / columns * SLOT;
            boolean hit = mouseX >= x && mouseX < x + SLOT && mouseY >= y && mouseY < y + SLOT;
            int fill = hit ? LIST_HOVER.value() : entry.id.equals(current) ? PICKER_SELECTED.value() : LIST_ROW.value();
            graphics.fill(x, y, x + SLOT - 1, y + SLOT - 1, fill);
            graphics.item(entry.stack, x + 3, y + 3);
            if (hit) {
                hover = entry;
            }
        }
        if (matches.isEmpty()) {
            graphics.centeredText(font, tr("picker.empty"), width / 2, TOP + 8, MUTED.value());
        }
        graphics.text(font, tr("picker.results", matches.size()), left + 50, height - 19, MUTED.value());
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (hover != null) {
            graphics.setTooltipForNextFrame(font, List.of(hover.id.startsWith("#") ? Component.literal(hover.id) : hover.stack.getHoverName(),
                            Component.translatable(hover.id.startsWith("#") ? "screen.sc_qeusts.editor.picker.tag_example" : "screen.sc_qeusts.editor.picker.item_id",
                                    hover.id.startsWith("#") ? hover.stack.getHoverName() : hover.id)),
                    Optional.empty(), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        if (button == 0 && x >= left && x < left + panel && y >= TOP && y < TOP + rows * SLOT) {
            int index = (offset + ((int) y - TOP) / SLOT) * columns + ((int) x - left) / SLOT;
            if (index < matches.size()) {
                select(matches.get(index));
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && matches.size() == 1) {
            select(matches.getFirst());
            return true;
        }
        return super.keyPressed(event);
    }

    private void select(Entry entry) {
        pick.accept(entry.id);
        onClose();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && y >= TOP && y < TOP + rows * SLOT) {
            scroll(vertical > 0 ? -1 : 1);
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

    private record Entry(String id, ItemStack stack, String name) {
        Entry(String id, ItemStack stack) {
            this(id, stack, stack.getHoverName().getString().toLowerCase(Locale.ROOT));
        }
    }
}
