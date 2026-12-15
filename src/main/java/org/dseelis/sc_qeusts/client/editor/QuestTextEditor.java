package org.dseelis.sc_qeusts.client.editor;

import org.dseelis.sc_qeusts.client.journal.QuestScreen;
import org.dseelis.sc_qeusts.client.picker.QuestLinkPicker;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestText;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.BiConsumer;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

final class QuestTextEditor extends QuestUiScreen {
    private static final String COLORS = "0123456789abcdef";
    private static final String STYLES = "klmnor";
    private final Screen previous;
    private final BiConsumer<String, Map<String, String>> apply;
    private final Map<String, String> variants;
    private String base;
    private String language = "";
    private final boolean singleLine;
    private final boolean allowEmpty;
    private String draft;
    private MultiLineEditBox input;
    private Component error;
    private int left;
    private int panel;
    private int previewY;

    QuestTextEditor(Screen previous, Component title, String text, Map<String, String> translations,
                    boolean singleLine, BiConsumer<String, Map<String, String>> apply) {
        this(previous, title, text, translations, singleLine, false, apply);
    }

    QuestTextEditor(Screen previous, Component title, String text, Map<String, String> translations,
                    boolean singleLine, boolean allowEmpty, BiConsumer<String, Map<String, String>> apply) {
        super(title);
        this.previous = previous;
        this.draft = text;
        this.base = text;
        this.variants = new LinkedHashMap<>(translations);
        this.singleLine = singleLine;
        this.allowEmpty = allowEmpty;
        this.apply = apply;
    }

    @Override
    protected void init() {
        panel = Math.min(width - 24, 470);
        left = (width - panel) / 2;
        int boxY = 84;
        int boxHeight = singleLine ? 25 : Math.max(26, (height - boxY - 58) * 2 / 3);
        previewY = boxY + boxHeight + 12;
        input = MultiLineEditBox.builder().setX(left).setY(boxY).setPlaceholder(title)
                .setTextColor(INPUT_TEXT.value()).setCursorColor(INPUT_TEXT.value()).setShowBackground(false)
                .build(font, panel, boxHeight, title);
        input.setCharacterLimit(singleLine ? 512 : 32_768);
        input.setValue(draft);
        input.setValueListener(value -> draft = value);
        addRenderableWidget(input);
        setInitialFocus(input);
        addRenderableWidget(Button.builder(tr("text_language", languageLabel(language)), button -> chooseLanguage())
                .bounds(left + panel - 150, 7, 150, 18).build(QuestButton::new));

        for (int i = 0; i < COLORS.length(); i++) {
            char code = COLORS.charAt(i);
            ChatFormatting color = ChatFormatting.getByCode(code);
            token(code, Component.literal("■").withStyle(color), tr("color", String.valueOf(code)),
                    left + (i % 8) * 23, 28 + (i / 8) * 18, 21);
        }
        String[] labels = {"obfuscated", "bold", "strike", "underline", "italic", "reset"};
        for (int i = 0; i < STYLES.length(); i++) {
            char code = STYLES.charAt(i);
            Component icon = tr("style_icon." + labels[i]);
            if (i > 0 && i < STYLES.length() - 1) {
                icon = icon.copy().withStyle(ChatFormatting.getByCode(code));
            }
            token(code, icon, tr(labels[i]), left + i * 27, 64, 25);
        }
        addRenderableWidget(Button.builder(tr("back"), button -> onClose())
                .bounds(left + panel - 143, height - 25, 68, 18).build(builder -> new QuestButton(builder, QuestTheme.Icon.BACK)));
        addRenderableWidget(Button.builder(tr("apply"), button -> accept())
                .bounds(left + panel - 70, height - 25, 70, 18).build(QuestButton::new));
    }

    private void token(char code, Component label, Component tooltip, int x, int y, int width) {
        addRenderableWidget(Button.builder(label, button -> {
            setFocused(input);
            input.charTyped(new CharacterEvent('&'));
            input.charTyped(new CharacterEvent(code));
        }).bounds(x, y, width, 16).tooltip(Tooltip.create(tooltip)).build(QuestButton::new));
    }

    private Component languageLabel(String code) {
        if (code.isEmpty()) return tr("text_default");
        var info = minecraft.getLanguageManager().getLanguage(code);
        return info == null ? Component.literal(code) : info.toComponent();
    }

    private void chooseLanguage() {
        if (!stash()) return;
        var codes = new TreeSet<>(minecraft.getLanguageManager().getLanguages().keySet());
        codes.addAll(variants.keySet());
        var entries = new ArrayList<String>();
        entries.add("");
        String current = QuestScreen.language();
        if (codes.remove(current)) entries.add(current);
        entries.addAll(codes);
        minecraft.setScreen(new QuestLinkPicker<>(this, tr("text_choose_language"), entries,
                code -> code.isEmpty() ? languageLabel(code) : QuestScreen.displayPair(languageLabel(code), Component.literal(code)),
                code -> code, code -> {
                    language = code;
                    draft = code.isEmpty() ? base : variants.getOrDefault(code, "");
                    error = null;
                }, tr("text_search_language"), tr("text_no_language")));
    }

    private boolean stash() {
        String value = singleLine ? draft.replace('\n', ' ').replace('\r', ' ').strip() : draft;
        if (singleLine && !value.isBlank() && !QuestEditorFields.hasTitle(value)) {
            error = tr("invalid_field", title);
            return false;
        }
        if (language.isEmpty()) {
            base = value;
        } else if (value.isBlank()) {
            variants.remove(language);
        } else {
            variants.put(language, value);
        }
        return true;
    }

    private void accept() {
        if (!stash()) return;
        if (singleLine && !allowEmpty && !QuestEditorFields.hasTitle(base)) {
            error = tr("text_need_default");
            return;
        }
        apply.accept(base, Map.copyOf(variants));
        onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawDialog(graphics, previous, left - 8, 3, left + panel + 8, height - 4, partialTick);
        graphics.text(font, QuestScreen.fitText(font, title, panel - 157), left, 12, ACCENT.value());
        boolean fallback = !language.isEmpty() && draft.isBlank();
        Component preview = error == null ? tr(fallback ? "text_default_preview" : "preview") : error;
        graphics.text(font, preview, left, previewY - 9, error == null ? MUTED.value() : ERROR.value());
        int bottom = Math.max(previewY + 1, height - 28);
        graphics.enableScissor(left, previewY, left + panel, bottom);
        graphics.textWithWordWrap(font, QuestText.parse(fallback ? base : draft), left, previewY + 2, panel, TEXT.value());
        graphics.disableScissor();
        graphics.fill(input.getX(), input.getY(), input.getRight(), input.getBottom(), INPUT.value());
        graphics.outline(input.getX(), input.getY(), input.getWidth(), input.getHeight(),
                (input.isFocused() ? INPUT_FOCUS : INPUT_BORDER).value());
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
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
