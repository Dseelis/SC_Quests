package org.dseelis.sc_qeusts.client.journal;

import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.client.editor.QuestEditorScreen;
import org.dseelis.sc_qeusts.client.integration.RecipeViewer;
import org.dseelis.sc_qeusts.client.picker.QuestLinkPicker;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestText;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestLinkStyle;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.network.QuestNetwork;
import org.dseelis.sc_qeusts.quest.QuestBook;
import org.dseelis.sc_qeusts.server.QuestTeams;

import net.minecraft.server.permissions.Permissions;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestScreen extends QuestUiScreen {
    private static final int TOP = 35;
    private static final int MARGIN = 8;
    private static final int ROW = 22;

    private final Screen previous;
    private final List<Hit> hits = new ArrayList<>();
    private ContextMenu menu;
    private QuestBook.View view;
    private QuestBook.View editorView;
    private Button teamButton;
    private Button searchButton;
    private Button nowButton;
    private Button guideButton;
    private Button editorButton;
    private Button preferencesButton;
    private Button claimAllButton;
    private Map<String, QuestBook.Quest> quests = Map.of();
    private List<QuestBook.Quest> chapterQuests = List.of();
    private String chapter;
    private String selected;
    private Component feedback;
    private int feedbackTicks;
    private int refreshTicks;
    private int chapterOffset;
    private final Set<String> collapsedGroups = new LinkedHashSet<>();
    private int detailScroll;
    private int descriptionPage;
    private int detailMaxScroll;
    private int chapterRight;
    private int detailLeft;
    private int resizing;
    private int bottom;
    private boolean loadError;
    private boolean dragging;
    private double zoom = 1;
    private double panX;
    private double panY;

    public QuestScreen(Screen previous) {
        super(tr("quests"));
        this.previous = previous;
    }

    public void update(QuestBook.View received) {
        var previousView = view;
        if (received == null || previousView != null && (received.revision() != previousView.revision()
                || received.editable() != previousView.editable())) {
            menu = null;
        }
        editorView = received;
        view = received == null ? null : QuestBook.visibleView(received);
        received = view;
        updateButtons();
        loadError = received == null;
        if (received == null) {
            quests = Map.of();
            chapterQuests = List.of();
            selected = null;
            return;
        }
        if (previousView != null && previousView.book().equals(received.book())) {
            return;
        }
        hits.clear();
        Map<String, QuestBook.Quest> index = new LinkedHashMap<>();
        received.book().quests().forEach(quest -> index.put(quest.id(), quest));
        quests = index;
        var chapters = received.book().chapters();
        if (chapter == null || chapters.stream().noneMatch(entry -> entry.id().equals(chapter))) {
            selectChapter(chapters.isEmpty() ? null : chapters.getFirst().id());
            chapterOffset = 0;
        } else {
            updateChapterQuests();
            if (!quests.containsKey(selected) || !quests.get(selected).chapter().equals(chapter)) {
                selected = null;
            }
        }
    }

    @Override
    protected void init() {
        dragging = false;
        menu = null;
        resizing = 0;
        int chapterPref = QuestClient.CHAPTER_WIDTH.get();
        int detailPref = QuestClient.DETAIL_WIDTH.get();
        int detailWidth = detailPref == 0 ? Mth.clamp(width * 37 / 100, 104, 236) : detailPref;
        detailLeft = Math.max(MARGIN + 52 + 55, width - MARGIN - Math.max(95, detailWidth));
        int chapterWidth = chapterPref == 0 ? Mth.clamp(width / 5, 58, 116) - MARGIN : chapterPref;
        chapterRight = Mth.clamp(MARGIN + chapterWidth, MARGIN + 52, detailLeft - 55);
        bottom = height - 23;
        addRenderableWidget(Button.builder(Component.literal("×"), widget -> onClose())
                .bounds(width - 29, 9, 21, 18).tooltip(Tooltip.create(tr("close"))).build(builder -> new QuestButton(builder, QuestTheme.Icon.CLOSE, true)));
        preferencesButton = addRenderableWidget(Button.builder(tr("preferences"), widget -> minecraft.setScreen(new QuestPreferencesScreen(this)))
                .bounds(width - 54, 9, 21, 18).tooltip(Tooltip.create(tr("preferences")))
                .build(builder -> new QuestButton(builder, QuestTheme.Icon.SETTINGS, true)));
        teamButton = addRenderableWidget(Button.builder(teamLabel(), widget -> minecraft.setScreen(new TeamScreen(this)))
                .bounds(width - 168, 9, 84, 18).build(builder -> new QuestButton(builder, QuestTheme.Icon.TEAM)));
        searchButton = addRenderableWidget(Button.builder(tr("search"), widget -> openSearch())
                .bounds(width - 193, 9, 21, 18).tooltip(Tooltip.create(tr("search")))
                .build(builder -> new QuestButton(builder, QuestTheme.Icon.SEARCH, true)));
        nowButton = addRenderableWidget(Button.builder(tr("now"), widget -> openNow())
                .bounds(width - 251, 9, 54, 18).tooltip(Tooltip.create(tr("now_hint")))
                .build(builder -> new QuestButton(builder, Items.COMPASS.getDefaultInstance())));
        guideButton = addRenderableWidget(Button.builder(tr("guides"), widget -> openGuides())
                .bounds(width - 309, 9, 54, 18).tooltip(Tooltip.create(tr("guides_hint")))
                .build(builder -> new QuestButton(builder, Items.BOOK.getDefaultInstance())));
        editorButton = addRenderableWidget(Button.builder(tr("editor_button"), widget -> {
            if (canOpenEditor()) {
                minecraft.setScreen(new QuestEditorScreen(this, editorView));
            }
        }).bounds(width - 54, 9, 21, 18).tooltip(Tooltip.create(tr("editor_button")))
                .build(builder -> QuestButton.editorToggle(builder, false)));
        claimAllButton = addRenderableWidget(Button.builder(tr("claim_all"), widget ->
                        QuestClient.send(QuestNetwork.Action.CLAIM_ALL, "", ""))
                .bounds(width - 79, 9, 21, 18).tooltip(Tooltip.create(tr("claim_all")))
                .build(builder -> new QuestButton(builder, QuestTheme.Icon.CLAIM_ALL, true)));
        updateButtons();
        if (view != null) {
            chapterOffset = Math.min(chapterOffset, maxChapterOffset());
        }
    }

    private boolean canOpenEditor() {
        return view != null && view.editable() && minecraft.player != null
                && (minecraft.hasSingleplayerServer() || minecraft.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));
    }

    private void updateButtons() {
        boolean showEditor = canOpenEditor();
        int offset = showEditor ? 25 : 0;
        if (preferencesButton != null) preferencesButton.setX(width - 54 - offset);
        if (teamButton != null) {
            teamButton.setX(width - 168 - offset);
            teamButton.setMessage(teamLabel());
        }
        if (searchButton != null) {
            searchButton.setX(width - 193 - offset);
            searchButton.active = view != null && !view.book().quests().isEmpty();
        }
        if (nowButton != null) {
            nowButton.setX(width - 251 - offset);
            nowButton.active = view != null;
        }
        if (guideButton != null) {
            guideButton.setX(Math.max(MARGIN, width - 309 - offset));
            guideButton.setWidth(Math.max(0, nowButton.getX() - guideButton.getX() - 4));
            guideButton.visible = view != null && view.book().chapters().stream().anyMatch(entry -> entry.look().guide());
            guideButton.active = guideButton.visible;
        }
        if (editorButton != null) {
            editorButton.visible = showEditor;
            editorButton.active = showEditor;
        }
        if (claimAllButton != null) {
            claimAllButton.setX(width - 79 - offset);
            claimAllButton.active = view != null && view.book().quests().stream().anyMatch(quest -> {
                var status = view.status().get(quest.id());
                return status.complete() && !status.claimed() && QuestBook.hasRewards(quest)
                        && quest.rules().rewardMode() != QuestBook.RewardMode.CHOICE && !quest.rules().excludeFromBulk();
            });
        }
    }

    public QuestBook.View playerView() {
        return view;
    }

    public boolean hasSnapshot() {
        return editorView != null || loadError;
    }

    public QuestBook.View questView() {
        return editorView;
    }

    QuestTeams.View teamView() {
        return view == null ? null : view.team();
    }

    private Component teamLabel() {
        var team = teamView();
        if (team == null) {
            return TeamScreen.tr("title");
        }
        if (team.name() != null) {
            return TeamScreen.tr("named", team.name());
        }
        return team.invitations().isEmpty() ? TeamScreen.tr("title")
                : TeamScreen.tr("pending", team.invitations().size());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(previous);
    }

    @Override
    public void tick() {
        if (editorButton != null && editorButton.visible != canOpenEditor()) {
            menu = null;
            updateButtons();
        }
        if (++refreshTicks >= 20) {
            refreshTicks = 0;
            QuestClient.send(QuestNetwork.Action.REFRESH, "", "");
        }
        if (feedbackTicks > 0 && --feedbackTicks == 0) {
            feedback = null;
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int code = event.key();
        if (code == GLFW.GLFW_KEY_ESCAPE && menu != null) {
            menu = null;
            return true;
        }
        if (QuestClient.OPEN.matches(event)) {
            onClose();
            return true;
        }
        if (code == GLFW.GLFW_KEY_F && event.hasControlDownWithQuirk() && view != null) {
            openSearch();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        drawBackground(graphics);
        graphics.fill(MARGIN, 30, width - MARGIN, 31, BORDER.value());
        renderPackHeader(graphics);
        if (view == null || view.book().chapters().isEmpty()) {
            String key = loadError ? "load_error" : view == null ? "loading" : "empty_book";
            graphics.centeredText(font, tr(key), width / 2, height / 2, TEXT.value());
            if (canOpenEditor()) {
                graphics.centeredText(font, tr("empty_editor"), width / 2, height / 2 + 13, MUTED.value());
            }
        } else {
            renderChapters(graphics, mouseX, mouseY);
            renderMap(graphics, mouseX, mouseY);
            renderDetail(graphics, mouseX, mouseY);
            divider(graphics, chapterRight + 1, TOP, bottom, resizing == 1 || dividerAt(mouseX, mouseY) == 1);
            divider(graphics, detailLeft - 2, TOP, bottom, resizing == 2 || dividerAt(mouseX, mouseY) == 2);
            int footerWidth = width - 2 * MARGIN;
            if (feedback != null) {
                Component text = fit(feedback, width - MARGIN * 2 - 8);
                int labelWidth = font.width(text);
                int labelX = (width - labelWidth) / 2;
                graphics.nextStratum();
                graphics.fill(labelX - 4, bottom - 17, labelX + labelWidth + 4, bottom - 3, NOTICE.value());
                graphics.text(font, text, labelX, bottom - 14, ACCENT.value());
            } else if (footerWidth > 45) {
                graphics.text(font, fit(tr("map_controls"), footerWidth), MARGIN, height - 15, MUTED.value());
            }
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (menu != null) {
            renderMenu(graphics, mouseX, mouseY);
            return;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (hit.tooltip != null && hit.area.contains(mouseX, mouseY)) {
                graphics.setTooltipForNextFrame(font, hit.tooltip, mouseX, mouseY);
                break;
            }
        }
    }

    private Component packName() {
        if (view == null) return title;
        var pack = view.book().pack();
        String name = pack.texts().title(language(), pack.name());
        return name.isBlank() ? title : QuestText.parse(name);
    }

    @Override
    public Component getNarrationMessage() {
        return packName();
    }

    private void renderPackHeader(GuiGraphicsExtractor graphics) {
        var pack = view == null ? QuestBook.PackInfo.DEFAULT : view.book().pack();
        int left = MARGIN + 4;
        int right = (guideButton.visible ? guideButton : nowButton).getX();
        if (right - left < 20) return;
        graphics.item(iconStack(pack.icon()), left, 10);
        int textX = left + 22;
        graphics.text(font, fit(packName(), Math.max(0, right - textX - 6)),
                textX, 14, ACCENT.value());
    }

    private void renderChapters(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect panel = new Rect(MARGIN, TOP, chapterRight, bottom);
        graphics.fill(panel.left, panel.top, panel.right, panel.bottom, PANEL.value());
        var overview = new Rect(panel.left, TOP, panel.right, TOP + 21);
        graphics.text(font, fit(tr("chapters"), panel.width() - 12), panel.left + 6, TOP + 7,
                overview.contains(mouseX, mouseY) ? ACCENT.value() : MUTED.value());
        hits.add(new Hit(overview, this::openOverview, tr("overview")));
        Rect rows = new Rect(panel.left, TOP + 21, panel.right, bottom);
        graphics.enableScissor(rows.left, rows.top, rows.right, rows.bottom);
        var chapters = QuestChapterRows.build(view.book().chapters(), collapsedGroups);
        chapterOffset = Math.min(chapterOffset, maxChapterOffset());
        for (int i = chapterOffset; i < chapters.size(); i++) {
            int y = rows.top + (i - chapterOffset) * ROW;
            if (y >= bottom) {
                break;
            }
            var chapterRow = chapters.get(i);
            var entry = chapterRow.chapter();
            Rect row = new Rect(panel.left + 3, y, panel.right - 3, y + ROW - 2);
            boolean current = entry != null && entry.id().equals(chapter);
            graphics.fill(row.left, row.top, row.right, row.bottom,
                    current ? LIST_SELECTED.value() : row.contains(mouseX, mouseY) ? LIST_HOVER.value() : LIST_ROW.value());
            if (current) {
                graphics.fill(row.left, row.top, row.left + 2, row.bottom, ACCENT.value());
            }
            int x = row.left + 5;
            if (!chapterRow.icon().isEmpty()) {
                graphics.item(iconStack(chapterRow.icon()), x, y + 2);
                x += 17;
            }
            Component name = entry == null ? Component.literal(collapsedGroups.contains(chapterRow.group()) ? "› " : "⌄ ")
                    .append(QuestText.parse(chapterRow.texts().title(language(), chapterRow.group()))) : chapterTitle(entry);
            graphics.text(font, fit(name, row.right - x - 4), x, y + 6,
                    current || entry == null ? ACCENT.value() : TEXT.value());
            String subtitle = entry == null ? "" : entry.texts().description(language(), entry.texts().description("en_us", ""));
            Component tooltip = subtitle.isBlank() ? name : name.copy().append("\n").append(QuestText.parse(subtitle));
            hits.add(new Hit(row.clip(rows), () -> {
                if (entry == null) {
                    QuestChapterRows.toggle(collapsedGroups, chapterRow.group());
                } else {
                    selectChapter(entry.id());
                }
            }, tooltip, null));
        }
        graphics.disableScissor();
    }

    private void renderMap(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect area = mapArea();
        graphics.fill(area.left, area.top, area.right, area.bottom, MAP.value());
        graphics.enableScissor(area.left, area.top, area.right, area.bottom);
        var current = currentChapter();
        if (current != null) {
            drawGrid(graphics, current.look().style(), area.left, area.top, area.right, area.bottom, mapX(0), mapY(0), zoom);
            drawMarkers(graphics, current, area, QuestBook.MarkerLayer.BEHIND);
        }
        for (QuestBook.Quest quest : chapterQuests) {
            int x = mapX(quest.x());
            int y = mapY(quest.y());
            for (String id : quest.requires()) {
                QuestBook.Quest parent = quests.get(id);
                if (parent.chapter().equals(chapter) && quest.linkLines().showsFrom(parent.linkLines())) {
                    int startX = mapX(parent.x());
                    int startY = mapY(parent.y());
                    int color = view.status().get(id).complete() ? LINK_COMPLETED.value() : LINK.value();
                    QuestLinkStyle.draw(graphics, QuestClient.LINK_STYLE.get(), startX, startY, x, y, color);
                }
            }
        }
        graphics.nextStratum();
        for (QuestBook.Quest quest : chapterQuests) {
            int x = mapX(quest.x());
            int y = mapY(quest.y());
            int radius = Mth.clamp((int) Math.round(quest.rules().nodeSize() * zoom), 8, 40);
            Rect node = new Rect(x - radius, y - radius, x + radius + 1, y + radius + 1);
            if (!node.intersects(area)) {
                continue;
            }
            QuestBook.Status status = view.status().get(quest.id());
            int color = statusColor(status, QuestBook.hasRewards(quest));
            QuestNodeFrame.draw(graphics, x, y, radius, quest.rules().shape(), quest.rules().frameStyle(), color,
                    status.unlocked() ? NODE_BACKGROUND.value() : NODE_LOCKED_BACKGROUND.value(), !status.unlocked());
        }
        if (current != null) {
            graphics.nextStratum();
            drawMarkers(graphics, current, area, QuestBook.MarkerLayer.BETWEEN);
        }
        graphics.nextStratum();
        var labels = QuestClient.SHOW_QUEST_LABELS.get() ? new QuestMapMarkers.NodeLabels(zoom) : null;
        for (QuestBook.Quest quest : chapterQuests) {
            int x = mapX(quest.x());
            int y = mapY(quest.y());
            int radius = Mth.clamp((int) Math.round(quest.rules().nodeSize() * zoom), 8, 40);
            Rect node = new Rect(x - radius, y - radius, x + radius + 1, y + radius + 1);
            if (!node.intersects(area)) {
                continue;
            }
            QuestBook.Status status = view.status().get(quest.id());
            int color = statusColor(status, QuestBook.hasRewards(quest));
            QuestMapMarkers.drawNodeIcon(graphics, quest.icon(), quest.iconSize(), x, y, radius, zoom);
            if (zoom >= 1) {
                int indicatorWidth = Math.min(radius, 8);
                graphics.fill(x - indicatorWidth, node.bottom + 1, x + indicatorWidth + 1, node.bottom + 3, color);
                statusIcon(status, QuestBook.hasRewards(quest)).draw(graphics, node.right - 9, node.top + 1, 8);
            }
            boolean focused = quest.id().equals(selected) || area.contains(mouseX, mouseY) && node.contains(mouseX, mouseY);
            if (focused) QuestNodeFrame.highlight(graphics, x, y, radius, NODE_SELECTED.value());
            if (labels != null) {
                labels.add(questTitle(quest), x, y, radius, status.unlocked() ? TEXT.value() : MUTED.value(), focused);
            }
            Component tooltip = statusText(status, QuestBook.hasRewards(quest));
            if (QuestClient.SHOW_QUEST_HOVER_TITLE.get()) {
                tooltip = tr("node", questTitle(quest), tooltip);
            }
            String iconItem = QuestBook.iconItem(quest.icon());
            if (!QuestBook.CHECKMARK_ICON.equals(iconItem) && !QuestBook.validItem(iconItem)) {
                tooltip = tooltip.copy().append("\n").append(tr("missing_icon", iconItem));
            }
            hits.add(new Hit(node.clip(area), () -> selectQuest(quest), tooltip, () -> questMenu(quest)));
        }
        if (current != null) {
            if (labels != null) labels.draw(graphics, font, current.look().fontSize());
            graphics.nextStratum();
            drawMarkers(graphics, current, area, QuestBook.MarkerLayer.FRONT);
        }
        if (chapterQuests.isEmpty() && (current == null || current.look().markers().isEmpty())) {
            graphics.centeredText(font, tr("empty"), (area.left + area.right) / 2,
                    (area.top + area.bottom) / 2, MUTED.value());
        }
        graphics.disableScissor();
    }

    private void drawMarkers(GuiGraphicsExtractor graphics, QuestBook.Chapter current, Rect area, QuestBook.MarkerLayer layer) {
        for (var marker : current.look().markers()) {
            if (marker.layer() != layer) continue;
            var linked = quests.get(marker.value());
            int x = mapX(marker.x());
            int y = mapY(marker.y());
            var state = linked == null ? null : view.status().get(linked.id());
            QuestMapMarkers.render(graphics, font, marker, linked, x, y, marker.kind() == QuestBook.MarkerKind.TEXT ? zoom * current.look().fontSize() / 100 : zoom,
                    state == null ? ACCENT.value() : statusColor(state, QuestBook.hasRewards(linked)),
                    state != null && !state.unlocked());
            if (marker.kind() == QuestBook.MarkerKind.LINK && linked != null) {
                int radius = Math.max(9, QuestMapMarkers.radius(marker, zoom));
                var box = new Rect(x - radius, y - radius, x + radius + 1, y + radius + 1);
                if (box.intersects(area)) {
                    Component tooltip = QuestClient.SHOW_QUEST_HOVER_TITLE.get() ? questTitle(linked) : null;
                    hits.add(new Hit(box.clip(area), () -> jumpTo(linked), tooltip, () -> questMenu(linked)));
                }
            }
        }
    }

    private void renderDetail(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect area = detailArea();
        graphics.fill(area.left, area.top, area.right, area.bottom, PANEL.value());
        QuestBook.Quest quest = quests.get(selected);
        if (quest == null) {
            drawWrapped(graphics, tr("select"), area.left + 8, TOP + 9, area.width() - 16, MUTED.value());
            return;
        }

        QuestBook.Status status = view.status().get(quest.id());
        boolean hasRewards = QuestBook.hasRewards(quest);
        int x = area.left + 8;
        int textWidth = area.width() - 16;
        Rect pin = new Rect(area.right - 25, TOP + 4, area.right - 8, TOP + 20);
        boolean pinned = QuestClient.isPinned(quest.id());
        QuestButton.drawFrame(graphics, pin.left, pin.top, pin.width(), pin.height(), true, pin.contains(mouseX, mouseY));
        graphics.centeredText(font, pinned ? "★" : "☆", pin.left + pin.width() / 2, pin.top + 4, ACCENT.value());
        hits.add(new Hit(pin, () -> QuestClient.togglePinned(quest.id()), tr(pinned ? "unpin" : "pin")));
        graphics.text(font, fit(statusText(status, hasRewards), textWidth - 20), x, TOP + 8,
                statusColor(status, hasRewards));
        graphics.fill(x, TOP + 21, area.right - 8, TOP + 22, BORDER.value());
        boolean repeating = status.repeatWait() != -1 && (!hasRewards || status.claimed());
        Rect body = new Rect(area.left + 2, TOP + 24, area.right - 2, bottom - (hasRewards || repeating ? 26 : 4));
        graphics.enableScissor(body.left, body.top, body.right, body.bottom);
        int y = body.top + 3 - detailScroll;
        y = drawWrapped(graphics, questTitle(quest), x, y, textWidth, ACCENT.value()) + 4;
        String translated = selectedText("quest", quest.id(), "description", quest.description(), quest.texts().descriptions());
        if (!translated.isBlank()) {
            String[] pages = translated.split("\\R---\\R", -1);
            descriptionPage = Math.min(descriptionPage, pages.length - 1);
            y = drawWrapped(graphics, QuestText.parse(pages[descriptionPage]), x, y, textWidth, TEXT.value()) + 5;
            if (pages.length > 1) {
                Rect prev = new Rect(x, y, x + 15, y + 15);
                Rect next = new Rect(x + textWidth - 15, y, x + textWidth, y + 15);
                pageArrow(graphics, prev, body, mouseX, mouseY, -1, descriptionPage > 0);
                pageArrow(graphics, next, body, mouseX, mouseY, 1, descriptionPage < pages.length - 1);
                graphics.centeredText(font, fit(tr("page", descriptionPage + 1, pages.length), textWidth - 34),
                        x + textWidth / 2, y + 4, MUTED.value());
                y += 20;
            }
        }
        if (!status.unlocked()) {
            int threshold = quest.rules().minimumDependencies();
            if (threshold > 0) {
                y = drawWrapped(graphics, tr("requires_count", threshold), x, y, textWidth, MUTED.value());
            }
            for (String parent : quest.requires()) {
                if (!view.status().get(parent).complete()) {
                    y = drawWrapped(graphics, tr("requires", questTitle(quests.get(parent))), x, y, textWidth, MUTED.value());
                }
            }
            if (quest.requires().stream().allMatch(parent -> view.status().get(parent).complete())) {
                y = drawWrapped(graphics, tr("secret_requirements"), x, y, textWidth, MUTED.value());
            }
            y += 4;
        }
        float taskTextScale = currentChapter().look().fontSize() / 100f;
        graphics.text(font, tr("tasks"), x, y, MUTED.value());
        y += 13;
        var required = quest.tasks().stream().filter(task -> !task.optional()).toList();
        if (status.hiddenTasks() == 0 && required.size() > 1) {
            double overall = required.stream().mapToDouble(task -> fraction(status, task)).average().orElse(0);
            progressBar(graphics, x, y, textWidth, overall);
            y += 8;
        }
        for (QuestBook.Task task : quest.tasks()) {
            float scale = task.type() == QuestBook.TaskType.CHECK ? 1 : taskTextScale;
            y = renderTask(graphics, body, quest, task, status, x, y, textWidth, scale, mouseX, mouseY);
        }
        if (status.hiddenTasks() > 0) {
            y = drawWrapped(graphics, tr("secret_tasks", status.hiddenTasks()), x, y + 2, textWidth, MUTED.value(), taskTextScale);
        }
        if (hasRewards) {
            y += 4;
            Component rewardHeading = switch (quest.rules().rewardMode()) {
                case ALL -> tr("rewards");
                case CHOICE -> tr("reward_choice");
                case WEIGHTED -> tr("reward_weighted");
            };
            graphics.text(font, fit(rewardHeading, textWidth), x, y, MUTED.value());
            y += 12;
            for (QuestBook.Reward reward : quest.rewards()) {
                ItemStack stack = rewardStack(reward);
                Rect row = new Rect(x, y, x + textWidth, y + 18);
                if (row.intersects(body)) {
                    Rect target = row.clip(body);
                    if (target.contains(mouseX, mouseY)) {
                        graphics.fill(row.left, row.top, row.right, row.bottom, REWARD_HOVER.value());
                    }
                    graphics.item(stack, x, y);
                    graphics.text(font, fit(tr("reward_item", reward.count(), stack.getHoverName()), textWidth - 21),
                            x + 21, y + 4, TEXT.value());
                    hits.add(recipeHit(target, stack));
                }
                y += 19;
            }
            if (quest.xp() > 0) {
                y = drawWrapped(graphics, tr("xp", quest.xp()), x, y, textWidth, TEXT.value());
            }
            if (quest.levels() > 0) {
                y = drawWrapped(graphics, tr("experience_levels", quest.levels()), x, y, textWidth, TEXT.value());
            }
        }
        detailMaxScroll = Math.max(0, y + detailScroll + 3 - body.bottom);
        detailScroll = Math.min(detailScroll, detailMaxScroll);
        graphics.disableScissor();
        if (detailMaxScroll > 0) {
            int track = body.height();
            int thumb = Math.max(9, track * track / (track + detailMaxScroll));
            int start = body.top + (track - thumb) * detailScroll / detailMaxScroll;
            graphics.fill(body.right - 1, start, body.right, start + thumb, SCROLLBAR.value());
        }

        if (repeating) {
            Rect button = new Rect(x, bottom - 22, area.right - 8, bottom - 4);
            boolean ready = status.repeatWait() == 0;
            Component label = tr(ready ? "repeat" : status.repeatWait() == -2 ? "repeat_pending" : "repeat_wait", status.repeatWait());
            QuestButton.drawFrame(graphics, button.left, button.top, button.width(), button.height(),
                    ready, button.contains(mouseX, mouseY));
            graphics.centeredText(font, fit(label, button.width() - 6), button.left + button.width() / 2,
                    button.top + 5, ready ? TEXT.value() : MUTED.value());
            hits.add(new Hit(button, ready ? () -> QuestClient.send(QuestNetwork.Action.REPEAT, quest.id(), "") : null, label));
        } else if (hasRewards) {
            Rect claim = new Rect(x, bottom - 22, area.right - 8, bottom - 4);
            boolean claimable = status.complete() && !status.claimed();
            graphics.fill(claim.left, claim.top, claim.right, claim.bottom,
                    claimable ? claim.contains(mouseX, mouseY) ? REWARD_BUTTON_HOVER.value() : REWARD_BUTTON.value() : REWARD_BUTTON_DISABLED.value());
            int textLeft = claim.left;
            if (QuestTheme.Icon.CLAIM.isVisible()) {
                QuestTheme.Icon.CLAIM.draw(graphics, claim.left + 3, claim.top + 3, 12);
                textLeft += 15;
            }
            graphics.centeredText(font, fit(tr(status.claimed() ? "claimed" : "claim"), claim.right - textLeft - 6),
                    (textLeft + claim.right) / 2, claim.top + 5, claimable ? REWARD_BUTTON_TEXT.value() : MUTED.value());
            if (claimable) {
                hits.add(new Hit(claim, () -> claim(quest), null));
            }
        }
    }

    private void pageArrow(GuiGraphicsExtractor graphics, Rect arrow, Rect body, int mouseX, int mouseY,
                           int step, boolean enabled) {
        Rect target = arrow.clip(body);
        QuestButton.drawFrame(graphics, arrow.left, arrow.top, arrow.width(), arrow.height(),
                enabled, target.contains(mouseX, mouseY));
        graphics.centeredText(font, step < 0 ? "‹" : "›", arrow.left + 7, arrow.top + 4,
                enabled ? TEXT.value() : MUTED.value());
        if (enabled && arrow.intersects(body)) {
            hits.add(new Hit(target, () -> {
                descriptionPage += step;
                detailScroll = 0;
            }, null));
        }
    }

    private int renderTask(GuiGraphicsExtractor graphics, Rect body, QuestBook.Quest quest, QuestBook.Task task,
                           QuestBook.Status status, int x, int y, int textWidth, float scale, int mouseX, int mouseY) {
        int line = Math.max(1, Math.round(font.lineHeight * scale));
        int rowHeight = Math.max(26, line * 2 + 8);
        Rect row = new Rect(x, y, x + textWidth, y + rowHeight);
        boolean submit = task.consume() && status.active().contains(task.id());
        int buttonHeight = Math.max(17, line + 8);
        Rect button = new Rect(x, row.bottom + 2, x + textWidth, row.bottom + 2 + buttonHeight);
        int nextY = submit ? button.bottom + 3 : row.bottom + 4;
        if (!row.intersects(body) && (!submit || !button.intersects(body))) return nextY;
        boolean item = task.type() == QuestBook.TaskType.ITEM || task.type() == QuestBook.TaskType.CRAFT;
        boolean check = task.type() == QuestBook.TaskType.CHECK && status.active().contains(task.id());
        boolean tag = QuestBook.isTag(task.target()) && (task.type() == QuestBook.TaskType.ITEM || task.type() == QuestBook.TaskType.CRAFT);
        ItemStack stack = !item ? ItemStack.EMPTY : tag
                ? QuestBook.itemTag(task.target()).filter(entries -> entries.size() > 0)
                        .map(entries -> entries.get(0).value().getDefaultInstance()).orElse(ItemStack.EMPTY)
                : QuestBook.stack(task.target());
        Rect target = row.clip(body);
        boolean recipe = !stack.isEmpty();
        boolean hover = target.contains(mouseX, mouseY);
        graphics.fill(row.left, row.top, row.right, row.bottom, hover && (recipe || check) ? TASK_HOVER.value() : TASK.value());
        if (item) {
            graphics.item(stack, x + 3, y + (rowHeight - 16) / 2);
        }
        Component label = taskLabel(task);
        int labelX = x + (item ? 22 : 5);
        int labelWidth = row.right - labelX - 4;
        drawScaledTaskText(graphics, label, labelX, y + 4, labelWidth, scale, TEXT.value());
        int count = status.counts().get(task.id());
        drawScaledTaskText(graphics, tr("task_progress", count, task.count()), labelX, y + 4 + line, labelWidth,
                scale, count >= task.count() ? TASK_DONE.value() : MUTED.value());
        if (task.count() > 1) {
            progressBar(graphics, labelX, row.bottom - 3, labelWidth, fraction(status, task));
        }
        if (recipe) {
            var hint = tr("recipe_hint", stack.getHoverName());
            if (!task.components().isEmpty()) {
                hint = hint.copy().append("\n").append(task.components());
            }
            hits.add(new Hit(target, () -> openRecipe(stack), hint));
        } else {
            Runnable click = check ? () -> QuestClient.send(QuestNetwork.Action.CHECK, quest.id(), task.id()) : null;
            hits.add(new Hit(target, click, label));
        }
        if (submit) {
            Rect clipped = button.clip(body);
            QuestButton.drawFrame(graphics, button.left, button.top, button.width(), button.height(), true,
                    clipped.contains(mouseX, mouseY));
            var caption = fit(tr(task.type() == QuestBook.TaskType.ITEM ? "submit_item" : "submit_xp"),
                    (int) ((textWidth - 6) / scale));
            int inset = (textWidth - Math.round(font.width(caption) * scale)) / 2;
            drawScaledTaskText(graphics, caption, x + inset, button.top + (buttonHeight - line) / 2,
                    textWidth - inset, scale, BUTTON_TEXT.value());
            hits.add(new Hit(clipped, () -> QuestClient.send(QuestNetwork.Action.SUBMIT_ITEM, quest.id(), task.id()), null));
        }
        return nextY;
    }

    private void drawScaledTaskText(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, float scale, int color) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        graphics.text(font, fit(text, (int) (width / scale)), 0, 0, color);
        graphics.pose().popMatrix();
    }

    public static ItemStack rewardStack(QuestBook.Reward reward) {
        var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
        try {
            return QuestBook.rewardStack(reward, connection == null ? null : connection.registryAccess());
        } catch (IllegalArgumentException ignored) {
            return QuestBook.stack(reward.item());
        }
    }

    public static Component taskLabel(QuestBook.Task task) {
        boolean tag = QuestBook.isTag(task.target()) && (task.type() == QuestBook.TaskType.ITEM || task.type() == QuestBook.TaskType.CRAFT);
        String custom = task.displayLabel(language());
        Component label = custom.isBlank() ? switch (task.type()) {
            case ITEM -> tr("task.item", tag ? Component.literal(task.target()) : QuestBook.stack(task.target()).getHoverName());
            case CRAFT -> tr("task.craft", tag ? Component.literal(task.target()) : QuestBook.stack(task.target()).getHoverName());
            case KILL -> tr("task.kill", QuestBook.isTag(task.target()) ? Component.literal(task.target())
                    : BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(task.target())).getDescription());
            case ADVANCEMENT -> tr("task.advancement", advancementTitle(task.target()));
            case CHECK -> tr("task.check");
            case BIOME -> tr("task.biome", Component.translatable("biome." + task.target().replace(':', '.')));
            case STRUCTURE -> tr("task.structure", task.target());
            case AREA, BOX -> tr("task.area", task.target());
            case DIMENSION -> tr("task.dimension", task.target());
            case XP -> tr("task.xp");
            case LEVEL -> tr("task.level");
            case STAT -> tr("task.stat", Component.translatableWithFallback("stat." + task.target().replace(':', '.'), task.target()));
        } : QuestText.parse(custom);
        if (!task.components().isEmpty()) label = tr(task.ftbFilter() ? "task.ftb_filter" : "task.filtered", label);
        if (task.optional()) label = tr("task.optional", label);
        return label;
    }

    public static void drawGrid(GuiGraphicsExtractor graphics, QuestBook.MapStyle style, int left, int top, int right, int bottom,
                         int originX, int originY, double zoom) {
        if (style == QuestBook.MapStyle.PLAIN) {
            return;
        }
        int grid = Math.max(12, (int) (24 * zoom));
        int x0 = left + Math.floorMod(originX - left, grid);
        int y0 = top + Math.floorMod(originY - top, grid);
        int color = GRID.value();
        if (style == QuestBook.MapStyle.GRID) {
            for (int x = x0; x < right; x += grid) graphics.fill(x, top, x + 1, bottom, color);
            for (int y = y0; y < bottom; y += grid) graphics.fill(left, y, right, y + 1, color);
        } else {
            for (int x = x0; x < right; x += grid) {
                for (int y = y0; y < bottom; y += grid) graphics.fill(x, y, x + 1, y + 1, color);
            }
        }
    }

    private static Component advancementTitle(String id) {
        var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
        var goal = QuestBook.AdvancementGoal.parse(id);
        var advancement = connection == null ? null : connection.getAdvancements().get(goal.id());
        Component name = advancement == null ? Component.literal(goal.id().toString()) : advancement.value().display()
                .map(display -> display.getTitle()).orElse(Component.literal(goal.id().toString()));
        return goal.criterion().isEmpty() ? name : displayPair(name, Component.literal(goal.criterion()));
    }

    private static double fraction(QuestBook.Status status, QuestBook.Task task) {
        return Mth.clamp(status.counts().getOrDefault(task.id(), 0) / (double) task.count(), 0, 1);
    }

    private static void progressBar(GuiGraphicsExtractor graphics, int x, int y, int width, double fraction) {
        if (width > 0) {
            graphics.fill(x, y, x + width, y + 2, NODE_LOCKED_BACKGROUND.value());
            int filled = (int) Math.floor(width * fraction);
            if (filled > 0) graphics.fill(x, y, x + filled, y + 2, TASK_DONE.value());
        }
    }

    private void claim(QuestBook.Quest quest) {
        if (quest.rules().rewardMode() == QuestBook.RewardMode.CHOICE) {
            minecraft.setScreen(new QuestRewardChoiceScreen(this, quest));
        } else {
            QuestClient.send(QuestNetwork.Action.CLAIM, quest.id(), "");
        }
    }

    private void questMenu(QuestBook.Quest quest) {
        var options = new ArrayList<MenuOption>();
        options.add(new MenuOption(tr(QuestClient.isPinned(quest.id()) ? "unpin" : "pin"),
                () -> QuestClient.togglePinned(quest.id()), true));
        if (canOpenEditor()) {
            options.add(new MenuOption(tr("quick_edit"), () -> new QuestEditorScreen(this, editorView).openQuest(quest.id()), true));
            options.add(new MenuOption(QuestEditorScreen.tr("quest_frame"),
                    () -> new QuestEditorScreen(this, editorView).openFrame(quest.id()), true));
            options.add(new MenuOption(tr("copy_quest_id"), () -> minecraft.keyboardHandler.setClipboard(quest.id()), true));
        }
        var status = view.status().get(quest.id());
        if (QuestBook.hasRewards(quest)) {
            options.add(new MenuOption(tr("claim"), () -> claim(quest), status.complete() && !status.claimed()));
        }
        openMenu(options);
    }

    private int menuX;
    private int menuY;

    private void openMenu(List<MenuOption> options) {
        int w = Mth.clamp(options.stream().mapToInt(entry -> font.width(entry.label())).max().orElse(0) + 17, 112, width - 8);
        menu = new ContextMenu(Mth.clamp(menuX, 3, width - w - 3),
                Mth.clamp(menuY, 3, height - options.size() * 19 - 3), w, options);
    }

    private void renderMenu(GuiGraphicsExtractor graphics, int x, int y) {
        graphics.nextStratum();
        graphics.fill(menu.x - 1, menu.y - 1, menu.x + menu.width + 1,
                menu.y + menu.options.size() * 19 + 1, MENU_BORDER.value());
        for (int i = 0; i < menu.options.size(); i++) {
            int top = menu.y + i * 19;
            var option = menu.options.get(i);
            boolean hover = x >= menu.x && x < menu.x + menu.width && y >= top && y < top + 19;
            graphics.fill(menu.x, top, menu.x + menu.width, top + 19, hover && option.enabled ? MENU_HOVER.value() : MENU.value());
            graphics.text(font, fit(option.label, menu.width - 12), menu.x + 6, top + 5,
                    option.enabled ? TEXT.value() : MUTED.value());
        }
    }

    private Hit recipeHit(Rect target, ItemStack stack) {
        return new Hit(target, () -> openRecipe(stack), tr("recipe_hint", stack.getHoverName()));
    }

    private void openRecipe(ItemStack stack) {
        RecipeViewer.Result result = RecipeViewer.show(stack, this);
        if (result == RecipeViewer.Result.OPENED) {
            QuestClient.markRecipeReturn();
        }
        feedback = result == RecipeViewer.Result.OPENED ? null : tr("recipe." + result.name().toLowerCase(Locale.ROOT));
        feedbackTicks = 100;
    }

    private int dividerAt(double x, double y) {
        if (view == null || view.book().chapters().isEmpty() || y < TOP || y >= bottom) return 0;
        if (Math.abs(x - (chapterRight + 1)) <= 3) return 1;
        return Math.abs(x - (detailLeft - 2)) <= 3 ? 2 : 0;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        if (menu != null) {
            var open = menu;
            menu = null;
            if (button == 0 && x >= open.x && x < open.x + open.width
                    && y >= open.y && y < open.y + open.options.size() * 19) {
                var option = open.options.get(((int) y - open.y) / 19);
                if (option.enabled) option.action.run();
                return true;
            }
            if (button == 0) return true;
        }
        if (button == 1) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                var hit = hits.get(i);
                if (hit.context != null && hit.area.contains(x, y)) {
                    menuX = (int) x;
                    menuY = (int) y;
                    hit.context.run();
                    return true;
                }
            }
        }
        if (button == 0) {
            resizing = dividerAt(x, y);
            if (resizing != 0) return true;
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit hit = hits.get(i);
                if (hit.action != null && hit.area.contains(x, y)) {
                    hit.action.run();
                    return true;
                }
            }
            if (view != null && mapArea().contains(x, y)) {
                dragging = true;
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        int button = event.button();
        if (button == 0 && resizing != 0) {
            var value = resizing == 1 ? QuestClient.CHAPTER_WIDTH : QuestClient.DETAIL_WIDTH;
            value.set(resizing == 1 ? chapterRight - MARGIN : width - MARGIN - detailLeft);
            value.save();
            resizing = 0;
            return true;
        }
        if (button == 0 && dragging) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double x = event.x();
        int button = event.button();
        if (button == 0 && resizing != 0) {
            if (resizing == 1) {
                chapterRight = Mth.clamp((int) x - 1, MARGIN + 52, detailLeft - 55);
            } else {
                detailLeft = Mth.clamp((int) x + 2, chapterRight + 55, width - MARGIN - 95);
            }
            return true;
        }
        if (button == 0 && dragging) {
            panX = Mth.clamp(panX + dx, -250_000, 250_000);
            panY = Mth.clamp(panY + dy, -250_000, 250_000);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (view == null || vertical == 0) {
            return super.mouseScrolled(x, y, horizontal, vertical);
        }
        if (mapArea().contains(x, y)) {
            double scale = Mth.clamp(zoom * Math.pow(1.18, vertical), 0.5, 2.2);
            panX += (x - mapX(0)) * (1 - scale / zoom);
            panY += (y - mapY(0)) * (1 - scale / zoom);
            zoom = scale;
            return true;
        }
        if (detailArea().contains(x, y)) {
            detailScroll = Mth.clamp(detailScroll + (int) Math.round(-vertical * 24), 0, detailMaxScroll);
            return true;
        }
        if (x >= MARGIN && x < chapterRight && y >= TOP && y < bottom) {
            chapterOffset = Mth.clamp(chapterOffset + (vertical < 0 ? 1 : -1), 0, maxChapterOffset());
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    private void selectChapter(String id) {
        chapter = id;
        var entry = currentChapter();
        if (entry != null) {
            collapsedGroups.remove(entry.look().group());
        }
        selectQuest(null);
        updateChapterQuests();
        zoom = 1;
        panX = 0;
        panY = 0;
        var focus = entry == null ? null : quests.get(entry.look().focus());
        if (focus != null && focus.chapter().equals(chapter)) {
            panX = -focus.x();
            panY = -focus.y();
            selectQuest(focus);
        } else if (!chapterQuests.isEmpty()) {
            int left = chapterQuests.stream().mapToInt(QuestBook.Quest::x).min().orElseThrow();
            int right = chapterQuests.stream().mapToInt(QuestBook.Quest::x).max().orElseThrow();
            int top = chapterQuests.stream().mapToInt(QuestBook.Quest::y).min().orElseThrow();
            int lowest = chapterQuests.stream().mapToInt(QuestBook.Quest::y).max().orElseThrow();
            zoom = Mth.clamp(Math.min((mapArea().width() - 40.0) / Math.max(1, right - left),
                    (mapArea().height() - 44.0) / Math.max(1, lowest - top)), 0.5, 1);
            var first = chapterQuests.getFirst();
            panX = -((right - left) * zoom <= mapArea().width() - 28 ? (left + right) / 2.0 : first.x()) * zoom;
            panY = -((lowest - top) * zoom <= mapArea().height() - 28 ? (top + lowest) / 2.0 : first.y()) * zoom;
        }
    }

    private QuestBook.Chapter currentChapter() {
        return view.book().chapters().stream().filter(entry -> entry.id().equals(chapter)).findFirst().orElse(null);
    }

    private void selectQuest(QuestBook.Quest quest) {
        selected = quest == null ? null : quest.id();
        detailScroll = 0;
        descriptionPage = 0;
    }

    private void openSearch() {
        Map<String, QuestBook.Chapter> chapters = new LinkedHashMap<>();
        view.book().chapters().forEach(entry -> chapters.put(entry.id(), entry));
        minecraft.setScreen(new QuestLinkPicker<>(this, tr("search"), List.copyOf(quests.values()),
                quest -> displayPair(questTitle(quest), chapterTitle(chapters.get(quest.chapter()))),
                QuestBook.Quest::id, this::jumpTo));
    }

    private void openGuides() {
        if (view == null) return;
        var chapters = new LinkedHashMap<String, QuestBook.Chapter>();
        for (var entry : view.book().chapters()) {
            if (entry.look().guide()) chapters.put(entry.id(), entry);
        }
        var entries = quests.values().stream().filter(quest -> chapters.containsKey(quest.chapter()))
                .filter(quest -> view.status().get(quest.id()).unlocked()).toList();
        minecraft.setScreen(new QuestLinkPicker<>(this, tr("guides"), entries,
                quest -> displayPair(questTitle(quest), chapterTitle(chapters.get(quest.chapter()))),
                QuestBook.Quest::id, quest -> {
                    var current = quests.get(quest.id());
                    if (current != null) jumpTo(current);
                }, tr("guides_search"), tr("guides_empty")));
    }

    private void openOverview() {
        if (view == null) return;
        var chapters = new LinkedHashMap<String, QuestBook.Chapter>();
        view.book().chapters().forEach(entry -> chapters.put(entry.id(), entry));
        var contents = new LinkedHashMap<String, List<QuestBook.Quest>>();
        for (var quest : quests.values()) {
            contents.computeIfAbsent(quest.chapter(), ignored -> new ArrayList<>()).add(quest);
        }
        var status = view.status();
        var entries = chapters.values().stream().map(entry -> {
            var nodes = contents.getOrDefault(entry.id(), List.of());
            int completed = (int) nodes.stream().filter(node -> status.get(node.id()).complete()).count();
            var requirements = new LinkedHashSet<String>();
            for (var node : nodes) {
                for (var id : node.requires()) {
                    var dependency = quests.get(id);
                    if (dependency != null && !entry.id().equals(dependency.chapter())) {
                        requirements.add(dependency.chapter());
                    }
                }
            }
            var label = tr("overview_progress", chapterTitle(entry), completed, nodes.size());
            if (!requirements.isEmpty()) {
                var names = Component.empty();
                for (var id : requirements) {
                    if (!names.getSiblings().isEmpty()) names.append(", ");
                    names.append(chapterTitle(chapters.get(id)));
                }
                label = displayPair(label, tr("overview_requires", names));
            }
            return new ChapterOverview(entry.id(), label);
        }).toList();
        minecraft.setScreen(new QuestLinkPicker<>(this, tr("overview"), entries, ChapterOverview::label,
                ChapterOverview::id, row -> {
                    if (view != null && view.book().chapters().stream().anyMatch(entry -> entry.id().equals(row.id()))) {
                        selectChapter(row.id());
                    }
                }, tr("overview_search"), tr("overview_empty")));
    }

    private record ChapterOverview(String id, Component label) {}

    private void openNow() {
        if (view == null) return;
        var status = view.status();
        var entries = quests.values().stream()
                .filter(quest -> nowPriority(quest, status.get(quest.id())) < 3)
                .sorted(java.util.Comparator.comparingInt(quest -> nowPriority(quest, status.get(quest.id()))))
                .toList();
        var chapters = new LinkedHashMap<String, QuestBook.Chapter>();
        view.book().chapters().forEach(entry -> chapters.put(entry.id(), entry));
        minecraft.setScreen(new QuestLinkPicker<>(this, tr("now"), entries, quest -> {
            var title = questTitle(quest);
            if (QuestClient.isPinned(quest.id())) title = Component.literal("★ ").append(title);
            var state = status.get(quest.id());
            Component detail = statusText(state, QuestBook.hasRewards(quest));
            if (!state.complete()) {
                var task = quest.tasks().stream().filter(goal -> state.active().contains(goal.id())
                        && state.counts().getOrDefault(goal.id(), 0) < goal.count()).findFirst();
                if (task.isPresent()) {
                    var goal = task.get();
                    detail = tr("now_progress", taskLabel(goal), state.counts().getOrDefault(goal.id(), 0), goal.count());
                }
            }
            return displayPair(displayPair(title, detail), chapterTitle(chapters.get(quest.chapter())));
        }, QuestBook.Quest::id, quest -> {
            var current = quests.get(quest.id());
            if (current != null) jumpTo(current);
        }, tr("now_search"), tr("now_empty")));
    }

    private static int nowPriority(QuestBook.Quest quest, QuestBook.Status status) {
        if (status == null) return 3;
        if (status.complete() && !status.claimed() && QuestBook.hasRewards(quest)) return 0;
        if (QuestClient.isPinned(quest.id())) return 1;
        return status.unlocked() && !status.complete() ? 2 : 3;
    }

    private void jumpTo(QuestBook.Quest quest) {
        selectChapter(quest.chapter());
        selectQuest(quest);
        panX = -quest.x() * zoom;
        panY = -quest.y() * zoom;
    }

    private void updateChapterQuests() {
        chapterQuests = quests.values().stream().filter(quest -> quest.chapter().equals(chapter)).toList();
    }

    private Rect mapArea() {
        return new Rect(chapterRight + 4, TOP, detailLeft - 4, bottom);
    }

    private Rect detailArea() {
        return new Rect(detailLeft, TOP, width - MARGIN, bottom);
    }

    private int mapX(int x) {
        return mapArea().left + mapArea().width() / 2 + (int) Math.round(panX + x * zoom);
    }

    private int mapY(int y) {
        return TOP + mapArea().height() / 2 + (int) Math.round(panY + y * zoom);
    }

    private int maxChapterOffset() {
        int visible = Math.max(1, (bottom - TOP - 21) / ROW);
        return Math.max(0, QuestChapterRows.build(view.book().chapters(), collapsedGroups).size() - visible);
    }

    private int drawWrapped(GuiGraphicsExtractor graphics, Component text, int x, int y, int maxWidth, int color) {
        return drawWrapped(graphics, text, x, y, maxWidth, color, 1);
    }

    private int drawWrapped(GuiGraphicsExtractor graphics, Component text, int x, int y, int maxWidth, int color, float scale) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        int offset = 0;
        for (var line : font.split(text, (int) (maxWidth / scale))) {
            graphics.text(font, line, 0, offset, color, false);
            offset += 11;
        }
        graphics.pose().popMatrix();
        return y + Math.round(offset * scale);
    }

    private Component fit(Component text, int available) {
        return fitText(font, text, available);
    }

    public static Component fitText(Font font, Component text, int available) {
        if (font.width(text) <= available) {
            return text;
        }
        var trimmed = font.getSplitter().headByWidth(text, Math.max(0, available - font.width("…")), Style.EMPTY);
        var result = Component.empty();
        trimmed.visit((style, part) -> {
            result.append(Component.literal(part).setStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return result.append("…");
    }

    private static Component statusText(QuestBook.Status status, boolean rewards) {
        if (status.claimed()) {
            return tr("claimed");
        }
        if (status.complete()) {
            return tr(rewards ? "reward_ready" : "complete");
        }
        return tr(status.unlocked() ? "available" : "locked");
    }

    private static QuestTheme.Icon statusIcon(QuestBook.Status status, boolean rewards) {
        if (!status.unlocked()) {
            return QuestTheme.Icon.LOCKED;
        }
        if (!status.complete()) {
            return QuestTheme.Icon.AVAILABLE;
        }
        return rewards && !status.claimed() ? QuestTheme.Icon.REWARD_READY : QuestTheme.Icon.COMPLETED;
    }

    private static int statusColor(QuestBook.Status status, boolean rewards) {
        if (!status.unlocked()) {
            return NODE_LOCKED.value();
        }
        if (status.complete() && rewards && !status.claimed()) {
            return REWARD_READY.value();
        }
        return status.complete() ? NODE_COMPLETED.value() : NODE_AVAILABLE.value();
    }

    public static String language() {
        return net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected().toLowerCase(Locale.ROOT);
    }

    public static Component chapterTitle(QuestBook.Chapter chapter) {
        return QuestText.parse(selectedText("chapter", chapter.id(), "title", chapter.title(), chapter.texts().titles()));
    }

    public static Component questTitle(QuestBook.Quest quest) {
        return questTitle(quest.id(), quest.title(), quest.texts());
    }

    public static Component questTitle(String id, String title, QuestBook.Texts texts) {
        String override = texts.titles().get(language());
        return override == null ? questTitle(id, title, texts.titleItem()) : QuestText.parse(override);
    }

    public static Component questTitle(String id, String title, String titleItem) {
        if (titleItem.isEmpty()) {
            return QuestText.parse(localized("quest", id, "title", title));
        }
        String item = QuestBook.iconItem(titleItem);
        return QuestBook.validItem(item) ? iconStack(titleItem).getHoverName() : Component.literal(item);
    }

    private static String selectedText(String type, String id, String field, String fallback, Map<String, String> translations) {
        String value = translations.get(language());
        return value == null ? localized(type, id, field, fallback) : value;
    }

    private static String localized(String type, String id, String field, String fallback) {
        return Component.translatableWithFallback(type + "." + id.replace(':', '.').replace('/', '.') + "." + field, fallback).getString();
    }

    public static ItemStack iconStack(String icon) {
        var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
        return QuestBook.iconStack(icon, connection == null ? null : connection.registryAccess());
    }

    public static Component displayPair(Component first, Component second) {
        return tr("detail_pair", first, second);
    }

    public static Component tr(String key, Object... args) {
        return Component.translatable("screen.sc_qeusts." + key, args);
    }

    private record Rect(int left, int top, int right, int bottom) {
        int width() { return right - left; }
        int height() { return bottom - top; }

        boolean contains(double x, double y) {
            return x >= left && x < right && y >= top && y < bottom;
        }

        boolean intersects(Rect rect) {
            return left < rect.right && right > rect.left && top < rect.bottom && bottom > rect.top;
        }

        Rect clip(Rect rect) {
            return new Rect(Math.max(left, rect.left), Math.max(top, rect.top),
                    Math.min(right, rect.right), Math.min(bottom, rect.bottom));
        }
    }

    private record ContextMenu(int x, int y, int width, List<MenuOption> options) {}
    private record MenuOption(Component label, Runnable action, boolean enabled) {}

    private record Hit(Rect area, Runnable action, Component tooltip, Runnable context) {
        Hit(Rect area, Runnable action, Component tooltip) {
            this(area, action, tooltip, null);
        }
    }
}
