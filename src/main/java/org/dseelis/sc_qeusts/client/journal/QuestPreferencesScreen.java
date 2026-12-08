package org.dseelis.sc_qeusts.client.journal;

import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.client.config.QuestConfigScreen;
import org.dseelis.sc_qeusts.client.editor.QuestEditorScreen;
import org.dseelis.sc_qeusts.client.integration.RecipeViewer;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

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
        top = (height - 138) / 2;
        addRenderableWidget(Button.builder(theme(), button -> {
            var choices = java.util.List.of(QuestTheme.Preset.choices());
            var current = QuestClient.THEME.preset.get().canonical();
            QuestClient.THEME.preset.set(choices.get((choices.indexOf(current) + 1) % choices.size()));
            QuestClient.THEME.preset.save();
            button.setMessage(theme());
        }).bounds(left, top + 26, panel, 18).build(QuestButton::new));
        addRenderableWidget(Button.builder(viewer(), button -> {
            var modes = RecipeViewer.Viewer.values();
            QuestClient.VIEWER.set(modes[(QuestClient.VIEWER.get().ordinal() + 1) % modes.length]);
            QuestClient.VIEWER.save();
            button.setMessage(viewer());
        }).bounds(left, top + 49, panel, 18).build(QuestButton::new));
        addRenderableWidget(Button.builder(inventory(), button -> {
            QuestClient.SHOW_INVENTORY.set(!QuestClient.SHOW_INVENTORY.get());
            QuestClient.SHOW_INVENTORY.save();
            button.setMessage(inventory());
        }).bounds(left, top + 72, panel, 18).build(QuestButton::new));
        if (ModList.get().isLoaded("cloth_config")) {
            addRenderableWidget(Button.builder(tr("preferences_advanced"), button -> minecraft.setScreen(QuestConfigScreen.create(this)))
                    .bounds(left, top + 103, panel / 2, 18).build(QuestButton::new));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), widget -> onClose())
                .bounds(left + panel - 78, top + 103, 78, 18).build(QuestButton::new));
    }

    private Component theme() {
        return tr("preference_theme", Component.translatable("config.sc_qeusts.theme." + QuestClient.THEME.preset.get().canonical().key()));
    }

    private Component viewer() {
        return tr("preference_viewer", QuestClient.VIEWER.get().name());
    }

    private Component inventory() {
        return tr("preference_inventory", QuestEditorScreen.tr(QuestClient.SHOW_INVENTORY.get() ? "option_on" : "option_off"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        drawDialog(graphics, parent, left - 10, top, left + panel + 10, top + 131, partialTick);
        graphics.drawString(font, title, left, top + 10, ACCENT.value());
        super.render(graphics, mouseX, mouseY, partialTick);
        finishDialog(graphics, mouseX, mouseY);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
