package org.dseelis.sc_qeusts.client.editor;

import org.dseelis.sc_qeusts.client.journal.QuestScreen;
import org.dseelis.sc_qeusts.client.picker.QuestItemPicker;
import org.dseelis.sc_qeusts.client.picker.QuestTexturePicker;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestEditBox;
import org.dseelis.sc_qeusts.client.ui.QuestText;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;

import org.dseelis.sc_qeusts.quest.QuestBook;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestEditorFields extends QuestUiScreen {
    public static Screen singleText(Screen previous, Component title, String key, int maxLength, Consumer<String> apply) {
        return new QuestEditorFields(previous, title, List.of(new Field(key, "", maxLength)), values -> {
            String text = values.getFirst().strip();
            if (text.isEmpty()) throw new IllegalArgumentException(key);
            apply.accept(text);
        }, null);
    }

    enum Picker { NONE, ITEM, ITEM_OR_TAG, TEXTURE, TOGGLE, COLOR, LAYER, REWARD_MODE }

    record Field(String key, String value, int length, Picker picker) {
        Field(String key, String value, int length) {
            this(key, value, length, Picker.NONE);
        }
    }

    private final Screen previous;
    private final List<Field> fields;
    private final List<String> values;
    private final Consumer<List<String>> apply;
    private final Runnable delete;
    private Component error;
    private int left;
    private int right;
    private int spacing;
    private int top;
    private int bottom;

    QuestEditorFields(Screen previous, Component title, List<Field> fields, Consumer<List<String>> apply, Runnable delete) {
        super(title);
        this.previous = previous;
        this.fields = fields;
        this.values = new ArrayList<>(fields.stream().map(Field::value).toList());
        this.apply = apply;
        this.delete = delete;
    }

    @Override
    protected void init() {
        int panel = Math.min(width - 24, 350);
        left = (width - panel) / 2;
        right = left + panel;
        spacing = 21;
        int dialogHeight = fields.size() * spacing + 71;
        top = Math.max(2, (height - dialogHeight) / 2);
        bottom = top + dialogHeight;
        for (int i = 0; i < fields.size(); i++) {
            Field field = fields.get(i);
            int index = i;
            int y = top + 27 + i * spacing;
            int labelWidth = spacing < 28 ? Math.min(112, panel / 3) : 0;
            int inputY = y + (labelWidth == 0 ? 10 : 0);
            if (field.picker == Picker.TOGGLE || field.picker == Picker.REWARD_MODE) {
                addRenderableWidget(Button.builder(toggleLabel(index), button -> {
                    values.set(index, Boolean.toString(!Boolean.parseBoolean(values.get(index))));
                    button.setMessage(toggleLabel(index));
                }).bounds(left + labelWidth, inputY, panel - labelWidth, 17).build(QuestButton::new));
                continue;
            }
            if (field.picker == Picker.LAYER) {
                addRenderableWidget(Button.builder(layerLabel(index), button -> {
                    var layers = QuestBook.MarkerLayer.values();
                    var layer = QuestBook.MarkerLayer.valueOf(values.get(index));
                    values.set(index, layers[(layer.ordinal() + 1) % layers.length].name());
                    button.setMessage(layerLabel(index));
                }).bounds(left + labelWidth, inputY, panel - labelWidth, 17).build(QuestButton::new));
                continue;
            }
            int pickerWidth = field.picker == Picker.NONE ? 0 : 79;
            EditBox input = new QuestEditBox(font, left + labelWidth, inputY,
                    panel - labelWidth - pickerWidth, 17, tr(field.key));
            input.setMaxLength(field.length);
            input.setValue(values.get(i));
            input.setResponder(value -> values.set(index, value));
            addRenderableWidget(input);
            if (field.picker == Picker.COLOR) {
                addRenderableWidget(Button.builder(tr("color_wheel"), button ->
                        minecraft.setScreen(new QuestColorPicker(this, values.get(index), hex -> values.set(index, hex))))
                        .bounds(right - pickerWidth + 3, inputY - 1, pickerWidth - 3, 18).build(QuestButton::new));
            } else if (field.picker != Picker.NONE) {
                addRenderableWidget(Button.builder(tr("picker.choose"), button -> {
                            Screen picker = field.picker == Picker.TEXTURE ? new QuestTexturePicker(this, selected -> values.set(index, selected))
                                    : new QuestItemPicker(this, values.get(index), field.picker == Picker.ITEM_OR_TAG, selected -> values.set(index, selected));
                            minecraft.setScreen(picker);
                        }).bounds(right - pickerWidth + 3, inputY - 1, pickerWidth - 3, 18)
                        .tooltip(Tooltip.create(tr(field.picker == Picker.TEXTURE ? "textures_title" : "picker.title"))).build(builder -> new QuestButton(builder, QuestTheme.Icon.SEARCH)));
            }
            if (i == 0) {
                setInitialFocus(input);
            }
        }
        int y = bottom - 24;
        addRenderableWidget(Button.builder(tr("apply"), button -> accept()).bounds(right - 68, y, 68, 18).build(QuestButton::new));
        addRenderableWidget(Button.builder(tr("back"), button -> onClose()).bounds(right - 140, y, 68, 18).build(builder -> new QuestButton(builder, QuestTheme.Icon.BACK)));
        if (delete != null) {
            addRenderableWidget(Button.builder(tr("delete"), button -> delete.run()).bounds(left, y, 78, 18).build(builder -> new QuestButton(builder, QuestTheme.Icon.DELETE)));
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        drawDialog(graphics, previous, left - 8, top, right + 8, bottom, partialTick);
        graphics.drawString(font, title, left, top + 9, ACCENT.value());
        for (int i = 0; i < fields.size(); i++) {
            int maxWidth = spacing < 28 ? Math.min(112, (right - left) / 3) - 3 : right - left;
            graphics.drawString(font, QuestScreen.fitText(font, tr(fields.get(i).key), maxWidth), left,
                    top + 27 + i * spacing + (spacing < 28 ? 4 : 0), MUTED.value());
        }
        if (error != null) {
            graphics.drawString(font, QuestScreen.fitText(font, error, right - left), left, bottom - 37, ERROR.value());
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        finishDialog(graphics, mouseX, mouseY);
    }

    private Component layerLabel(int index) {
        return tr("decor_layer_" + values.get(index).toLowerCase(java.util.Locale.ROOT));
    }

    private Component toggleLabel(int index) {
        boolean enabled = Boolean.parseBoolean(values.get(index));
        return tr(fields.get(index).picker == Picker.REWARD_MODE
                ? enabled ? "reward_group_choice" : "reward_group_random"
                : enabled ? "option_on" : "option_off");
    }

    private void accept() {
        try {
            apply.accept(List.copyOf(values));
            onClose();
        } catch (IllegalArgumentException exception) {
            error = tr("invalid_field", tr(exception.getMessage()));
        }
    }

    static int number(String value, int min, int max, String key) {
        try {
            int parsed = Integer.parseInt(value.strip());
            if (parsed >= min && parsed <= max) {
                return parsed;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException(key);
    }

    static boolean hasTitle(String title) {
        return !QuestText.parse(title).getString().isBlank();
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
