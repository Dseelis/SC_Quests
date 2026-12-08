package org.dseelis.sc_qeusts.client.editor;

import java.util.stream.Collectors;
import java.io.IOException;
import org.dseelis.sc_qeusts.quest.QuestDataException;
import org.dseelis.sc_qeusts.client.journal.QuestScreen;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestEditBox;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.integration.ftb.FtbQuestImport;
import org.dseelis.sc_qeusts.quest.QuestBook;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;
import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

final class QuestFtbImportScreen extends QuestUiScreen {
    private final QuestEditorScreen editor;
    private final QuestBook original;
    private String path = "config/ftbquests/quests";
    private FtbQuestImport.Result result;
    private Component error;
    private boolean loading;
    private boolean refresh;
    private Button refreshButton;
    private Button apply;
    private Button copy;
    private Button inspect;
    private EditBox directory;
    private int left;
    private int panel;
    private int offset;

    QuestFtbImportScreen(QuestEditorScreen editor, QuestBook original) {
        super(tr("ftb_import"));
        this.editor = editor;
        this.original = original;
    }

    @Override
    protected void init() {
        panel = Math.min(530, width - 24);
        left = (width - panel) / 2;
        directory = new QuestEditBox(font, left, 31, panel - 82, 18, tr("ftb_path"));
        directory.setMaxLength(1024);
        directory.setValue(path);
        directory.setResponder(value -> {
            path = value;
            result = null;
            error = null;
            updateButtons();
        });
        addRenderableWidget(directory);
        inspect = addRenderableWidget(Button.builder(tr("ftb_read"), button -> inspect())
                .bounds(left + panel - 78, 31, 78, 18).build(QuestButton::new));
        refreshButton = addRenderableWidget(Button.builder(refreshLabel(), button -> {
            refresh = !refresh;
            result = null;
            error = null;
            refreshButton.setMessage(refreshLabel());
            updateButtons();
        }).bounds(left, 53, panel, 18).tooltip(net.minecraft.client.gui.components.Tooltip.create(tr("ftb_refresh_hint")))
                .build(QuestButton::new));
        int y = height - 25;
        int portion = (panel - 8) / 3;
        addRenderableWidget(Button.builder(tr("back"), button -> onClose()).bounds(left, y, portion, 18).build(QuestButton::new));
        copy = addRenderableWidget(Button.builder(tr("ftb_report"), button -> {
            if (result != null) {
                minecraft.keyboardHandler.setClipboard(summary().getString() + "\n" + refreshed().getString() + "\n" + result.warnings().stream().map(Component::getString).collect(Collectors.joining("\n")));
            }
        }).bounds(left + portion + 4, y, portion, 18).build(QuestButton::new));
        apply = addRenderableWidget(Button.builder(tr("ftb_apply"), button -> {
            if (result != null) {
                editor.acceptFtbImport(result.book());
                onClose();
            }
        }).bounds(left + 2 * (portion + 4), y, portion, 18).build(QuestButton::new));
        updateButtons();
    }

    private void inspect() {
        Path input;
        try {
            input = Path.of(path.strip());
            if (!input.isAbsolute()) {
                input = minecraft.gameDirectory.toPath().resolve(input);
            }
        } catch (IllegalArgumentException exception) {
            error = tr("ftb_error", tr("ftb_invalid_path"));
            return;
        }
        loading = true;
        result = null;
        error = null;
        offset = 0;
        updateButtons();
        Path source = input;
        String locale = minecraft.getLanguageManager().getSelected();
        var client = minecraft;
        boolean refreshExisting = refresh;
        CompletableFuture.supplyAsync(() -> {
            try {
                return FtbQuestImport.read(source, locale, original, refreshExisting);
            } catch (IOException | RuntimeException exception) {
                throw new java.util.concurrent.CompletionException(exception);
            }
        }, net.minecraft.util.Util.ioPool()).whenComplete((imported, failure) -> client.execute(() -> {
            if (client.screen != this) return;
            loading = false;
            if (failure == null) {
                result = imported;
            } else {
                Throwable cause = failure.getCause();
                error = tr("ftb_error", cause instanceof IOException
                        ? tr("ftb_read_error", source.toString()) : QuestDataException.detail(cause));
            }
            updateButtons();
        }));
    }

    private void updateButtons() {
        if (inspect != null && apply != null && copy != null) {
            inspect.active = !loading && !path.isBlank();
            refreshButton.active = !loading;
            directory.setEditable(!loading);
            apply.active = result != null && !result.book().equals(original);
            copy.active = result != null;
        }
    }

    private Component summary() {
        return tr("ftb_summary", result.book().chapters().size() - original.chapters().size(),
                result.book().quests().size() - original.quests().size(),
                result.book().pack().rewardGroups().size() - original.pack().rewardGroups().size(), result.warnings().size());
    }

    private Component refreshed() {
        return tr("ftb_refreshed", result.refreshedChapters(), result.refreshedQuests());
    }

    private Component refreshLabel() {
        return tr("ftb_refresh_texts", tr(refresh ? "option_on" : "option_off"));
    }

    private int rows() { return Math.max(1, (height - 139) / 14); }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawBackground(graphics);
        graphics.text(font, title, left, 12, ACCENT.value());
        if (result != null) {
            graphics.text(font, QuestScreen.fitText(font, summary(), panel), left, 77, ACCENT.value());
            if (result.refreshedChapters() > 0 || result.refreshedQuests() > 0) {
                graphics.text(font, QuestScreen.fitText(font, refreshed(), panel), left, 89, MUTED.value());
            }
            List<Component> report = result.warnings();
            for (int row = 0; row < rows() && offset + row < report.size(); row++) {
                int y = 104 + row * 14;
                graphics.fill(left, y, left + panel, y + 13, MENU.value());
                Component line = report.get(offset + row);
                graphics.text(font, QuestScreen.fitText(font, line, panel - 10), left + 5, y + 3, TEXT.value());
                if (mouseX >= left && mouseX < left + panel && mouseY >= y && mouseY < y + 13) {
                    graphics.setTooltipForNextFrame(font, font.split(line, panel), mouseX, mouseY);
                }
            }
        } else {
            Component status = error != null ? error : tr(loading ? "ftb_loading" : "ftb_path_help");
            graphics.textWithWordWrap(font, status, left, 78, panel, error == null ? MUTED.value() : ERROR.value());
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (result == null || vertical == 0) return super.mouseScrolled(x, y, horizontal, vertical);
        offset = Mth.clamp(offset + (vertical > 0 ? -1 : 1), 0, Math.max(0, result.warnings().size() - rows()));
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(editor);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
