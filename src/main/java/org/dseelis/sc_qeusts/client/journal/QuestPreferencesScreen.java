package org.dseelis.sc_qeusts.client.journal;

import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.config.QuestConfig;
import org.dseelis.sc_qeusts.client.config.QuestConfigScreen;
import org.dseelis.sc_qeusts.client.editor.QuestEditorScreen;
import org.dseelis.sc_qeusts.client.integration.RecipeViewer;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.fabricmc.loader.api.FabricLoader;

import static org.dseelis.sc_qeusts.client.journal.QuestScreen.tr;
import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

final class QuestPreferencesScreen extends QuestUiScreen {
    private final QuestScreen parent;
    private int left;
    private int top;
    private int panel;

    QuestPreferencesScreen(QuestScreen parent) {
        super(tr("preferences"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panel = Math.min(284, width - 32);
        left = (width - panel) / 2;
        top = (height - 180) / 2;
        addRenderableWidget(QuestButton.themed(theme(), button -> {
            var choices = java.util.List.of(QuestTheme.Preset.choices());
            var current = QuestClient.THEME.preset.get().canonical();
            QuestClient.THEME.preset.set(choices.get((choices.indexOf(current) + 1) % choices.size()));
            QuestClient.THEME.preset.save();
            button.setMessage(theme());
        }).bounds(left, top + 26, panel, 18).build(QuestButton::new));
        addRenderableWidget(QuestButton.themed(viewer(), button -> {
            var modes = RecipeViewer.Viewer.values();
            QuestClient.VIEWER.set(modes[(QuestClient.VIEWER.get().ordinal() + 1) % modes.length]);
            QuestClient.VIEWER.save();
            button.setMessage(viewer());
        }).bounds(left, top + 49, panel, 18).build(QuestButton::new));
        addToggle("preference_inventory", QuestClient.SHOW_INVENTORY, 72);
        addToggle("preference_quest_labels", QuestClient.SHOW_QUEST_LABELS, 93);
        addToggle("preference_quest_hover_title", QuestClient.SHOW_QUEST_HOVER_TITLE, 114);
        if (FabricLoader.getInstance().isModLoaded("cloth-config")) {
            addRenderableWidget(QuestButton.themed(tr("preferences_advanced"), button -> minecraft.setScreen(QuestConfigScreen.create(this)))
                    .bounds(left, top + 145, panel / 2, 18).build(QuestButton::new));
        }
        addRenderableWidget(QuestButton.themed(Component.translatable("gui.done"), widget -> onClose())
                .bounds(left + panel - 78, top + 145, 78, 18).build(QuestButton::new));
    }

    private Component theme() {
        return tr("preference_theme", Component.translatable("config.sc_qeusts.theme." + QuestClient.THEME.preset.get().canonical().key()));
    }

    private Component viewer() {
        return tr("preference_viewer", QuestClient.VIEWER.get().name());
    }

    private void addToggle(String key, QuestConfig.Value<Boolean> value, int offset) {
        addRenderableWidget(QuestButton.themed(toggleLabel(key, value.get()), button -> {
            value.set(!value.get());
            value.save();
            button.setMessage(toggleLabel(key, value.get()));
        }).bounds(left, top + offset, panel, 18).build(QuestButton::new));
    }

    private Component toggleLabel(String key, boolean enabled) {
        return tr(key, QuestEditorScreen.tr(enabled ? "option_on" : "option_off"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        drawDialog(graphics, parent, left - 10, top, left + panel + 10, top + 173, partialTick);
        graphics.drawString(font, title, left, top + 10, ACCENT.value());
        super.render(graphics, mouseX, mouseY, partialTick);
        finishDialog(graphics, mouseX, mouseY);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
