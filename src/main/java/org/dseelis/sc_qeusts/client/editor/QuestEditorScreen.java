package org.dseelis.sc_qeusts.client.editor;

import org.dseelis.sc_qeusts.quest.QuestDataException;
import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.client.journal.QuestChapterRows;
import org.dseelis.sc_qeusts.client.journal.QuestMapMarkers;
import org.dseelis.sc_qeusts.client.journal.QuestNodeFrame;
import org.dseelis.sc_qeusts.client.journal.QuestScreen;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestConfirmScreen;
import org.dseelis.sc_qeusts.client.ui.QuestText;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.network.QuestNetwork;
import org.dseelis.sc_qeusts.quest.QuestBook;
import org.dseelis.sc_qeusts.quest.QuestCatalog;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestEditorScreen extends QuestUiScreen {
    private static final int TOP = 34;
    private final QuestScreen journal;
    private QuestDraft draft;
    private QuestBook baseline;
    private QuestBook checkpoint;
    private final Deque<QuestBook> undo = new ArrayDeque<>();
    private final Deque<QuestBook> redo = new ArrayDeque<>();
    private long revision;
    private String chapter;
    private String selected;
    private final Set<String> selection = new LinkedHashSet<>();
    private int sidebar;
    private boolean resizingSidebar;
    private int chapterOffset;
    private final Set<String> collapsedGroups = new LinkedHashSet<>();
    private double panX;
    private double panY;
    private double zoom = 1;
    private double dragX;
    private double dragY;
    private boolean panning;
    private boolean dragged;
    private int draggedMarker = -1;
    private Position markerOrigin;
    private final Map<QuestDraft.Node, Position> dragOrigins = new LinkedHashMap<>();
    private ContextMenu menu;
    private Component message;
    private int waiting;
    private int refreshTicks;
    private Button newQuest;
    private Button settings;
    private QuestAppearance copiedAppearance;

    public QuestEditorScreen(QuestScreen journal, QuestBook.View view) {
        super(tr("title"));
        this.journal = journal;
        load(view);
    }

    public void openQuest(String id) {
        openQuest(id, false);
    }

    public void openFrame(String id) {
        openQuest(id, true);
    }

    private void openQuest(String id, boolean frame) {
        var node = draft.nodes.get(id);
        if (node != null) {
            var client = net.minecraft.client.Minecraft.getInstance();
            if (width == 0 && client.screen != null) {
                init(client.screen.width, client.screen.height);
            }
            if (!node.chapter.equals(chapter)) {
                selectChapter(node.chapter);
            }
            if (client.screen != this) {
                panX = -node.x * zoom;
                panY = -node.y * zoom;
            }
            selectNode(node);
            var screen = frame ? new QuestFramePicker(this, node) : new QuestEditorDetails(this, draft, node);
            client.setScreen(screen);
        }
    }

    private void load(QuestBook.View view) {
        baseline = view.book();
        revision = view.revision();
        draft = new QuestDraft(baseline);
        checkpoint = baseline;
        undo.clear();
        redo.clear();
        if (!draft.chapters.containsKey(chapter)) {
            chapter = draft.chapters.keySet().stream().findFirst().orElse(null);
        }
        if (!draft.nodes.containsKey(selected)) {
            selected = null;
        }
        center();
    }

    @Override
    protected void init() {
        recordChange();
        menu = null;
        dragOrigins.clear();
        draggedMarker = -1;
        panning = false;
        selection.removeIf(id -> !draft.nodes.containsKey(id) || !draft.nodes.get(id).chapter.equals(chapter));
        if (activeNode() != null && !activeNode().chapter.equals(chapter)) {
            selected = null;
        }
        if (selected != null) {
            selection.add(selected);
        } else {
            selected = selection.stream().findFirst().orElse(null);
        }
        int savedWidth = QuestClient.EDITOR_SIDEBAR_WIDTH.get();
        sidebar = Mth.clamp(savedWidth == 0 ? Math.min(width / 4, 138) : savedWidth, 70, maxSidebar());
        addRenderableWidget(Button.builder(tr("journal"), widget -> onClose())
                .bounds(width - 54, 9, 21, 18).tooltip(Tooltip.create(tr("journal")))
                .build(builder -> QuestButton.editorToggle(builder, true)));
        headerButton("reload", width - 79, QuestTheme.Icon.RELOAD, this::reload);
        headerButton("save", width - 104, QuestTheme.Icon.SAVE, this::save);
        var pack = draft.pack;
        String packName = pack.texts().title(QuestScreen.language(), pack.name());
        Component packLabel = packName.isBlank() ? tr("pack_settings") : QuestText.parse(packName);
        addRenderableWidget(Button.builder(packLabel, widget -> packForm())
                .bounds(8, height - 72, sidebar - 14, 18).tooltip(Tooltip.create(tr("pack_settings")))
                .build(builder -> new QuestButton(builder, QuestScreen.iconStack(pack.icon()))));
        button(tr("add_chapter"), 8, height - 50, sidebar - 14, QuestTheme.Icon.ADD, () -> chapterForm(null));
        Button chapterSettings = button(tr("chapter_settings"), 8, height - 28, sidebar - 14,
                () -> chapterForm(draft.chapters.get(chapter)));
        chapterSettings.active = chapter != null;
        int x = sidebar + 7;
        int toolWidth = Math.max(18, (width - x - 20) / 4);
        int addWidth = Math.min(84, toolWidth);
        int settingsWidth = Math.min(105, toolWidth);
        newQuest = button(tr("add_quest"), x, height - 28, addWidth, QuestTheme.Icon.ADD, this::newQuest);
        newQuest.active = chapter != null;
        settings = button(tr("quest_settings"), x + addWidth + 4, height - 28, settingsWidth, this::questSettings);
        settings.active = activeNode() != null;
        int transferWidth = Math.min(78, toolWidth);
        button(tr("chapter_transfer"), x + addWidth + settingsWidth + 8, height - 28, transferWidth, this::transferChapter);
        addRenderableWidget(Button.builder(tr("reward_groups"), widget -> QuestRewardGroups.browse(this, draft.pack.rewardGroups()))
                .bounds(x + addWidth + settingsWidth + transferWidth + 12, height - 28, Math.min(120, toolWidth), 18)
                .tooltip(Tooltip.create(tr("reward_groups")))
                .build(builder -> new QuestButton(builder, QuestTheme.Icon.CLAIM_ALL, toolWidth < 85)));
        if (chapter != null) {
            button(tr("chapter_appearance"), 8, height - 94, sidebar - 14, this::chapterAppearance);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mx, int my, float partialTick) {
        drawBackground(graphics);
        graphics.text(font, title, 9, 13, ACCENT.value());
        drawChapters(graphics, mx, my);
        drawMap(graphics);
        divider(graphics, sidebar - 1, TOP, height - 98,
                resizingSidebar || Math.abs(mx - (sidebar - 1)) <= 3 && my >= TOP && my < height - 98);
        if (message != null) {
            graphics.text(font, shortened(message, width - sidebar - 16), sidebar + 7, height - 41, ACCENT.value());
        } else {
            graphics.text(font, shortened(tr("controls"), width - sidebar - 16), sidebar + 7, height - 41, MUTED.value());
        }
        super.extractRenderState(graphics, mx, my, partialTick);
        if (menu != null) {
            drawMenu(graphics, mx, my);
        }
    }

    private void drawChapters(GuiGraphicsExtractor graphics, int mx, int my) {
        graphics.fill(8, TOP, sidebar - 6, height - 98, PANEL.value());
        graphics.text(font, tr("chapters"), 13, TOP + 5, MUTED.value());
        var rows = QuestChapterRows.build(draft.chapters.values(), collapsedGroups);
        chapterOffset = Math.min(chapterOffset, Math.max(0, rows.size() - chapterRows()));
        for (int slot = 0; slot < chapterRows() && chapterOffset + slot < rows.size(); slot++) {
            var row = rows.get(chapterOffset + slot);
            var entry = row.chapter();
            int y = TOP + 16 + slot * 20;
            boolean current = entry != null && entry.id().equals(chapter);
            int color = current ? LIST_SELECTED.value()
                    : mx >= 10 && mx < sidebar - 8 && my >= y && my < y + 18 ? LIST_HOVER.value() : TASK.value();
            graphics.fill(10, y, sidebar - 8, y + 18, color);
            int x = 14;
            if (!row.icon().isEmpty()) {
                graphics.item(QuestScreen.iconStack(row.icon()), x, y + 1);
                x += 17;
            }
            Component label = entry == null ? Component.literal(collapsedGroups.contains(row.group()) ? "› " : "⌄ ")
                    .append(QuestText.parse(row.texts().title(QuestScreen.language(), row.group()))) : QuestScreen.chapterTitle(entry);
            if (entry != null && entry.look().hidden()) label = Component.literal("⊘ ").append(label);
            graphics.text(font, shortened(label, sidebar - x - 10), x, y + 5, entry == null ? ACCENT.value() : TEXT.value());
        }
    }

    private void drawMap(GuiGraphicsExtractor graphics) {
        int left = sidebar + 3;
        int bottom = height - 46;
        graphics.fill(left, TOP, width - 8, bottom, MAP.value());
        graphics.enableScissor(left, TOP, width - 8, bottom);
        var entry = draft.chapters.get(chapter);
        if (entry != null) {
            QuestScreen.drawGrid(graphics, entry.look().style(), left, TOP, width - 8, bottom, mapX(0), mapY(0), zoom);
            drawMarkers(graphics, entry, QuestBook.MarkerLayer.BEHIND);
        }

        List<QuestDraft.Node> nodes = chapterNodes();
        for (QuestDraft.Node node : nodes) {
            for (String id : node.requires) {
                QuestDraft.Node prerequisite = draft.nodes.get(id);
                if (prerequisite != null && prerequisite.chapter.equals(chapter) && node.linkLines.showsFrom(prerequisite.linkLines)) {
                    int startX = mapX(prerequisite.x);
                    int startY = mapY(prerequisite.y);
                    int endX = mapX(node.x);
                    int endY = mapY(node.y);
                    int middle = (startX + endX) / 2;
                    int color = selection.contains(node.id) || selection.contains(prerequisite.id) ? LINK_SELECTED.value() : LINK.value();
                    line(graphics, startX, middle, startY, color);
                    graphics.fill(middle, Math.min(startY, endY), middle + 1, Math.max(startY, endY) + 1, color);
                    line(graphics, middle, endX, endY, color);
                }
            }
        }
        graphics.nextStratum();
        for (QuestDraft.Node node : nodes) {
            int x = mapX(node.x);
            int y = mapY(node.y);
            if (x < left - 45 || x > width + 45 || y < TOP - 20 || y > bottom + 20) {
                continue;
            }
            int radius = Mth.clamp((int)(node.rules.nodeSize() * zoom), 8, 40);
            QuestNodeFrame.draw(graphics, x, y, radius, node.rules.shape(), node.rules.frameStyle(),
                    MUTED.value(), NODE_BACKGROUND.value(), false);
        }
        if (entry != null) {
            graphics.nextStratum();
            drawMarkers(graphics, entry, QuestBook.MarkerLayer.BETWEEN);
        }
        graphics.nextStratum();
        var labels = QuestClient.SHOW_QUEST_LABELS.get() ? new QuestMapMarkers.NodeLabels(zoom) : null;
        for (QuestDraft.Node node : nodes) {
            int x = mapX(node.x);
            int y = mapY(node.y);
            if (x < left - 45 || x > width + 45 || y < TOP - 20 || y > bottom + 20) {
                continue;
            }
            int radius = Mth.clamp((int)(node.rules.nodeSize() * zoom), 8, 40);
            QuestMapMarkers.drawNodeIcon(graphics, node.icon, node.iconSize, x, y, radius, zoom);
            if (selection.contains(node.id)) {
                QuestNodeFrame.highlight(graphics, x, y, radius, NODE_SELECTED.value());
            }
            if (labels != null && zoom >= 1) {
                var label = QuestScreen.questTitle(node.id, node.title, node.texts);
                if (node.rules.permanentlyHidden()) label = Component.literal("⊘ ").append(label);
                labels.add(label, x, y, radius, TEXT.value(), selection.contains(node.id));
            }
        }
        if (entry != null) {
            if (labels != null) labels.draw(graphics, font, entry.look().fontSize());
            graphics.nextStratum();
            drawMarkers(graphics, entry, QuestBook.MarkerLayer.FRONT);
        }
        if (nodes.isEmpty() && (entry == null || entry.look().markers().isEmpty())) {
            graphics.centeredText(font, tr(chapter == null ? "empty_chapters" : "empty_quests"),
                    (left + width - 8) / 2, (TOP + bottom) / 2, MUTED.value());
        }
        graphics.disableScissor();
    }

    private void showMenu(double x, double y, List<MenuOption> options) {
        int menuWidth = Math.min(width - 16, Math.max(110,
                options.stream().mapToInt(entry -> font.width(entry.label())).max().orElse(0) + 15));
        menu = new ContextMenu(Mth.clamp((int) x, 8, width - menuWidth - 8),
                Mth.clamp((int) y, 8, height - options.size() * 20 - 8), menuWidth, options);
    }

    private void drawMarkers(GuiGraphicsExtractor graphics, QuestBook.Chapter entry, QuestBook.MarkerLayer layer) {
        for (var marker : entry.look().markers()) {
            if (marker.layer() != layer) continue;
            var target = draft.nodes.get(marker.value());
            QuestMapMarkers.render(graphics, font, marker, target == null ? null : target.quest(),
                    mapX(marker.x()), mapY(marker.y()), markerZoom(marker, entry.look()), ACCENT.value(), false);
        }
    }

    private double markerZoom(QuestBook.Marker marker, QuestBook.ChapterLook look) {
        return marker.kind() == QuestBook.MarkerKind.TEXT ? zoom * look.fontSize() / 100 : zoom;
    }

    private void drawMenu(GuiGraphicsExtractor graphics, int mx, int my) {
        graphics.nextStratum();
        graphics.fill(menu.x - 1, menu.y - 1, menu.x + menu.width + 1,
                menu.y + menu.options.size() * 20 + 1, MENU_BORDER.value());
        for (int row = 0; row < menu.options.size(); row++) {
            var option = menu.options.get(row);
            int y = menu.y + row * 20;
            boolean hover = mx >= menu.x && mx < menu.x + menu.width && my >= y && my < y + 20;
            graphics.fill(menu.x, y, menu.x + menu.width, y + 20, hover ? MENU_HOVER.value() : MENU.value());
            graphics.text(font, shortened(option.label, menu.width - 10), menu.x + 5, y + 6, TEXT.value());
        }
    }

    private void questMenu(double x, double y, QuestDraft.Node target) {
        var source = activeNode();
        var options = new ArrayList<MenuOption>();
        if (source != null && source != target) {
            options.add(new MenuOption(tr(source.requires.contains(target.id) ? "unlink_depends" : "link_depends"),
                    () -> link(source, target)));
            options.add(new MenuOption(tr(target.requires.contains(source.id) ? "unlink_needed" : "link_needed"),
                    () -> link(target, source)));
        }
        options.add(new MenuOption(QuestScreen.tr("quick_edit"), () -> {
            selectNode(target);
            questSettings();
        }));
        options.add(new MenuOption(tr("quest_frame"), () -> openFrame(target.id)));
        options.add(new MenuOption(QuestScreen.tr("copy_quest_id"), () -> minecraft.keyboardHandler.setClipboard(target.id)));
        baseline.quests().stream().filter(quest -> quest.id().equals(target.id)).findFirst().ifPresent(quest -> {
            var view = journal.questView();
            var status = view == null ? null : view.status().get(quest.id());
            if (status == null || !status.complete()) {
                options.add(new MenuOption(QuestScreen.tr("mark_completed"), () ->
                        confirmProgress(QuestNetwork.Action.COMPLETE_QUEST, quest.id(), "mark_completed", "mark_completed_warning")));
            }
            options.add(new MenuOption(QuestScreen.tr("reset_quest"), () -> resetProgress(quest.id(), false)));
            options.add(new MenuOption(QuestScreen.tr("reset_chapter"), () -> resetProgress(quest.chapter(), true)));
        });
        showMenu(x, y, options);
    }

    private void resetProgress(String id, boolean chapter) {
        confirmProgress(chapter ? QuestNetwork.Action.RESET_CHAPTER : QuestNetwork.Action.RESET_QUEST,
                id, chapter ? "reset_chapter" : "reset_quest", "reset_warning");
    }

    private void confirmProgress(QuestNetwork.Action action, String id, String title, String warning) {
        minecraft.setScreen(new QuestConfirmScreen(confirmed -> {
            minecraft.setScreen(this);
            if (confirmed) {
                QuestClient.send(action, id, "");
            }
        }, QuestScreen.tr(title), QuestScreen.tr(warning)));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        if (waiting > 0) {
            return true;
        }
        if (menu != null) {
            var open = menu;
            menu = null;
            if (button == 0 && x >= open.x && x < open.x + open.width
                    && y >= open.y && y < open.y + open.options.size() * 20) {
                open.options.get(((int) y - open.y) / 20).action.run();
                return true;
            }
            if (button == 0) return true;
        }
        if (button == 0 && Math.abs(x - (sidebar - 1)) <= 3 && y >= TOP && y < height - 98) {
            resizingSidebar = true;
            return true;
        }
        if ((button == 0 || button == 1) && x >= 8 && x < sidebar - 6 && y >= TOP + 16 && y < height - 98) {
            var rows = QuestChapterRows.build(draft.chapters.values(), collapsedGroups);
            int index = chapterOffset + ((int) y - TOP - 16) / 20;
            if (index < rows.size() && index < chapterOffset + chapterRows()) {
                var row = rows.get(index);
                if (row.chapter() == null) {
                    if (button == 1) {
                        groupAppearance(row.group());
                    } else {
                        QuestChapterRows.toggle(collapsedGroups, row.group());
                    }
                } else if (button == 1) {
                    var entry = row.chapter();
                    var options = new ArrayList<MenuOption>();
                    options.add(new MenuOption(tr("chapter_settings"), () -> chapterForm(entry)));
                    options.add(new MenuOption(tr("chapter_title_editor"), () -> chapterTitleEditor(entry)));
                    options.add(new MenuOption(tr(entry.look().hidden() ? "chapter_show" : "chapter_hide"), () -> {
                        draft.chapters.put(entry.id(), new QuestBook.Chapter(entry.id(), entry.title(), entry.order(),
                                entry.look().withHidden(!entry.look().hidden()), entry.texts()));
                        recordChange();
                    }));

                    if (baseline.chapters().stream().anyMatch(chapter -> chapter.id().equals(entry.id()))) {
                        options.add(new MenuOption(QuestScreen.tr("reset_chapter"), () -> resetProgress(entry.id(), true)));
                    }
                    showMenu(x, y, options);
                } else {
                    selectChapter(row.chapter().id());
                }
                return true;
            }
        }
        if (inMap(x, y)) {
            QuestDraft.Node node = nodeAt(x, y);
            int marker = node == null || event.hasAltDown() ? markerAt(x, y) : -1;
            if (button == 1 && node != null && marker < 0) {
                questMenu(x, y, node);
                return true;
            }
            if (button == 1 && chapter != null) {
                if (marker >= 0) {
                    var kind = draft.chapters.get(chapter).look().markers().get(marker).kind();
                    var options = new ArrayList<MenuOption>();
                    options.add(new MenuOption(tr("edit_marker"), () -> markerForm(marker, 0, 0, kind)));
                    for (var option : QuestBook.MarkerKind.values()) {
                        if (option == kind) continue;
                        options.add(new MenuOption(tr("change_marker", tr("map_kind_" + option.name().toLowerCase(java.util.Locale.ROOT))),
                                () -> markerForm(marker, 0, 0, option)));
                    }
                    showMenu(x, y, options);
                } else {
                    int localX = Mth.clamp((int) Math.round((x - mapX(0)) / zoom), -100_000, 100_000);
                    int localY = Mth.clamp((int) Math.round((y - mapY(0)) / zoom), -100_000, 100_000);
                    showMenu(x, y, List.of(new MenuOption(tr("add_quest"), () -> createQuest(localX, localY)),
                            new MenuOption(tr("add_map_text"), () -> markerForm(-1, localX, localY, QuestBook.MarkerKind.TEXT)),
                            new MenuOption(tr("add_map_image"), () -> markerForm(-1, localX, localY, QuestBook.MarkerKind.IMAGE)),
                            new MenuOption(tr("add_map_link"), () -> markerForm(-1, localX, localY, QuestBook.MarkerKind.LINK))));
                }
                return true;
            }
            if (button == 0 && marker >= 0) {
                var entry = draft.chapters.get(chapter).look().markers().get(marker);
                if (!entry.locked()) {
                    draggedMarker = marker;
                    markerOrigin = new Position(entry.x(), entry.y());
                    dragX = x;
                    dragY = y;
                    return true;
                }
            }
            if (button == 0 || button == 2) {
                if (node != null && button == 0) {
                    if (event.hasControlDownWithQuirk()) {
                        if (!selection.add(node.id)) {
                            selection.remove(node.id);
                        }
                        selected = selection.contains(node.id) ? node.id : selection.stream().reduce((a, b) -> b).orElse(null);
                    } else if (!selection.contains(node.id)) {
                        selectNode(node);
                    } else {
                        selected = node.id;
                    }
                    settings.active = selected != null;
                    if (selection.contains(node.id)) {
                        dragOrigins.clear();
                        selection.forEach(id -> {
                            var member = draft.nodes.get(id);
                            dragOrigins.put(member, new Position(member.x, member.y));
                        });
                        dragX = x;
                        dragY = y;
                        dragged = false;
                    }
                } else {
                    if (button == 0 && !event.hasControlDownWithQuirk()) {
                        selection.clear();
                        selected = null;
                        settings.active = false;
                    }
                    panning = true;
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        if (button == 0 && resizingSidebar) {
            sidebar = Mth.clamp((int) x + 1, 70, maxSidebar());
            return true;
        }
        if (draggedMarker >= 0 && button == 0) {
            int localX = Mth.clamp(markerOrigin.x + (int) Math.round((x - dragX) / zoom), -100_000, 100_000);
            int localY = Mth.clamp(markerOrigin.y + (int) Math.round((y - dragY) / zoom), -100_000, 100_000);
            var marker = draft.chapters.get(chapter).look().markers().get(draggedMarker);
            draft.marker(chapter, draggedMarker, marker.at(localX, localY));
            return true;
        }
        if (!dragOrigins.isEmpty() && button == 0) {
            double mx = x - dragX;
            double my = y - dragY;
            if (dragged || Math.hypot(mx, my) >= 3) {
                dragged = true;
                int shiftX = (int) Math.round(mx / zoom);
                int shiftY = (int) Math.round(my / zoom);
                if (event.hasShiftDown()) {
                    Position anchor = dragOrigins.get(activeNode());
                    shiftX = Math.round((anchor.x + shiftX) / 12.0f) * 12 - anchor.x;
                    shiftY = Math.round((anchor.y + shiftY) / 12.0f) * 12 - anchor.y;
                }
                move(dragOrigins, shiftX, shiftY);
            }
            return true;
        }
        if (panning) {
            panX = Mth.clamp(panX + dx, -250_000, 250_000);
            panY = Mth.clamp(panY + dy, -250_000, 250_000);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        int button = event.button();
        if (button == 0 && resizingSidebar) {
            QuestClient.EDITOR_SIDEBAR_WIDTH.set(sidebar);
            QuestClient.EDITOR_SIDEBAR_WIDTH.save();
            resizingSidebar = false;
            rebuildWidgets();
            return true;
        }
        if (!dragOrigins.isEmpty() || panning || draggedMarker >= 0) {
            draggedMarker = -1;
            dragOrigins.clear();
            panning = false;
            recordChange();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || !dragOrigins.isEmpty() || draggedMarker >= 0) {
            return false;
        }
        if (inMap(x, y)) {
            double next = Mth.clamp(zoom * Math.pow(1.18, vertical), 0.35, 2.2);
            panX += (x - mapX(0)) * (1 - next / zoom);
            panY += (y - mapY(0)) * (1 - next / zoom);
            zoom = next;
            return true;
        }
        if (x < sidebar) {
            chapterOffset = Mth.clamp(chapterOffset + (vertical < 0 ? 1 : -1), 0,
                    Math.max(0, QuestChapterRows.build(draft.chapters.values(), collapsedGroups).size() - chapterRows()));
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (waiting > 0 || !dragOrigins.isEmpty() || draggedMarker >= 0) {
            return true;
        }
        if (event.hasControlDownWithQuirk() && (key == GLFW.GLFW_KEY_Z || key == GLFW.GLFW_KEY_Y)) {
            boolean repeating = key == GLFW.GLFW_KEY_Y || event.hasShiftDown();
            restore(repeating ? redo : undo, repeating ? undo : redo, repeating ? "redo" : "undo");
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && menu != null) {
            menu = null;
            return true;
        }
        if (event.hasControlDownWithQuirk() && key == GLFW.GLFW_KEY_C && !event.hasShiftDown() && activeNode() != null) {
            minecraft.keyboardHandler.setClipboard(activeNode().id);
            message = tr("quest_id_copied");
            return true;
        }
        if (event.hasControlDownWithQuirk() && key == GLFW.GLFW_KEY_I) {
            transferChapter();
            return true;
        }
        if (event.hasControlDownWithQuirk() && event.hasShiftDown() && key == GLFW.GLFW_KEY_C && activeNode() != null) {
            var node = activeNode();
            copiedAppearance = new QuestAppearance(node.icon, node.rules.shape(), node.rules.frameStyle(), node.rules.nodeSize(), node.iconSize);
            message = tr("appearance_copied");
            return true;
        }
        if (event.hasControlDownWithQuirk() && event.hasShiftDown() && key == GLFW.GLFW_KEY_V && copiedAppearance != null) {
            for (String id : selection) {
                var node = draft.nodes.get(id);
                var rules = node.rules;
                node.icon = copiedAppearance.icon;
                node.iconSize = copiedAppearance.iconSize;
                node.automaticIcon = false;
                node.rules = new QuestBook.Rules(rules.hidden(), rules.sequential(), rules.minimumDependencies(),
                        rules.rewardMode(), rules.autoClaim(), copiedAppearance.shape, copiedAppearance.size, rules.repeatSeconds(), rules.excludeFromBulk(), copiedAppearance.style, rules.visibility());
            }
            recordChange();
            message = tr("appearance_applied");
            return true;
        }
        if (event.hasControlDownWithQuirk() && key == GLFW.GLFW_KEY_A && chapter != null) {
            selection.clear();
            chapterNodes().forEach(node -> selection.add(node.id));
            selected = selection.stream().findFirst().orElse(null);
            settings.active = selected != null;
            return true;
        }
        if (event.hasControlDownWithQuirk() && key == GLFW.GLFW_KEY_D && !selection.isEmpty()) {
            duplicateSelection();
            recordChange();
            return true;
        }
        int step = event.hasShiftDown() ? 12 : 1;
        int x = key == GLFW.GLFW_KEY_LEFT ? -step : key == GLFW.GLFW_KEY_RIGHT ? step : 0;
        int y = key == GLFW.GLFW_KEY_UP ? -step : key == GLFW.GLFW_KEY_DOWN ? step : 0;
        if ((x != 0 || y != 0) && !selection.isEmpty() && dragOrigins.isEmpty()) {
            Map<QuestDraft.Node, Position> origins = new LinkedHashMap<>();
            selection.forEach(id -> {
                var node = draft.nodes.get(id);
                origins.put(node, new Position(node.x, node.y));
            });
            move(origins, x, y);
            recordChange();
            return true;
        }
        return super.keyPressed(event);
    }

    private void duplicateSelection() {
        Map<String, String> copies = new LinkedHashMap<>();
        selection.forEach(id -> copies.put(id, QuestDraft.id("quest")));
        for (var entry : copies.entrySet()) {
            var original = draft.nodes.get(entry.getKey()).quest();
            var requires = original.requires().stream().map(id -> copies.getOrDefault(id, id)).toList();
            var copy = new QuestBook.Quest(entry.getValue(), original.chapter(), original.title(), original.description(),
                    original.icon(), Mth.clamp(original.x() + 36, -100_000, 100_000),
                    Mth.clamp(original.y() + 36, -100_000, 100_000), requires,
                    original.tasks(), original.rewards(), original.xp(), original.rules(), original.levels(),
                    original.texts(), original.automaticIcon(), original.iconSize(), original.linkLines());
            draft.nodes.put(copy.id(), new QuestDraft.Node(copy));
        }
        selected = copies.get(selected);
        selection.clear();
        selection.addAll(copies.values());
    }

    private static void move(Map<QuestDraft.Node, Position> origins, int x, int y) {
        for (Position origin : origins.values()) {
            x = Mth.clamp(x, -100_000 - origin.x, 100_000 - origin.x);
            y = Mth.clamp(y, -100_000 - origin.y, 100_000 - origin.y);
        }
        for (var entry : origins.entrySet()) {
            entry.getKey().x = entry.getValue().x + x;
            entry.getKey().y = entry.getValue().y + y;
        }
    }

    private void selectNode(QuestDraft.Node node) {
        selection.clear();
        selection.add(node.id);
        selected = node.id;
    }

    private void newQuest() {
        int originX = Mth.clamp((int) Math.round(-panX / zoom), -100_000, 100_000);
        int y = Mth.clamp((int) Math.round(-panY / zoom), -100_000, 100_000);
        createQuest(vacantX(originX, y), y);
    }

    private void createQuest(int x, int y) {
        String id = QuestDraft.id("quest");
        var draftNode = new QuestDraft.Node(new QuestBook.Quest(id, chapter, tr("new_quest").getString(), "",
                "minecraft:book", x, y, List.of(),
                List.of(new QuestBook.Task("check", QuestBook.TaskType.CHECK, null, 1)), List.of(), 0));
        draft.nodes.put(id, draftNode);
        selectNode(draftNode);
        recordChange();
        if (!inMap(mapX(x), mapY(y))) {
            panX = -x * zoom;
            panY = -y * zoom;
        }
        questSettings();
    }

    private int vacantX(int start, int y) {
        var existing = chapterNodes().stream().filter(node -> Math.abs(node.y - y) < 38)
                .mapToInt(node -> node.x).sorted().toArray();
        int x = start;
        for (int occupied : existing) {
            if (Math.abs(occupied - x) < 38) {
                x = occupied + 48;
            }
        }
        if (x <= 100_000) {
            return x;
        }
        x = start;
        for (int i = existing.length - 1; i >= 0; i--) {
            if (Math.abs(existing[i] - x) < 38) {
                x = existing[i] - 48;
            }
        }
        return Math.max(-100_000, x);
    }

    private void packForm() {
        var pack = draft.pack;
        minecraft.setScreen(new QuestEditorFields(this, tr("pack_settings"),
                List.of(new QuestEditorFields.Field("pack_name", pack.name(), QuestBook.PackInfo.MAX_NAME_LENGTH),
                        new QuestEditorFields.Field("pack_icon", pack.icon(), 1152, QuestEditorFields.Picker.ITEM)),
                values -> {
                    String name = values.getFirst().strip();
                    String icon = values.get(1).strip();
                    if (!name.isEmpty() && !QuestEditorFields.hasTitle(name)) {
                        throw new IllegalArgumentException("pack_name");
                    }
                    if (!QuestBook.validIcon(icon)) {
                        throw new IllegalArgumentException("pack_icon");
                    }
                    draft.pack = new QuestBook.PackInfo(name, icon, pack.texts(), pack.rewardGroups());
                }, null));
    }

    private void chapterTitleEditor(QuestBook.Chapter entry) {
        minecraft.setScreen(new QuestTextEditor(this, tr("chapter_title_editor"), entry.title(), entry.texts().titles(), true,
                (value, localized) -> draft.chapters.put(entry.id(), new QuestBook.Chapter(entry.id(), value,
                        entry.order(), entry.look(), new QuestBook.Texts(localized, entry.texts().descriptions(), "")))));
    }

    private void chapterForm(QuestBook.Chapter entry) {
        String defaultOrder = entry == null ? Integer.toString(draft.chapters.size() * 10) : Integer.toString(entry.order());
        String name = entry == null ? "" : entry.title();
        minecraft.setScreen(new QuestEditorFields(this, tr(entry == null ? "add_chapter" : "chapter_settings"),
                List.of(new QuestEditorFields.Field("name", name, 100), new QuestEditorFields.Field("order", defaultOrder, 11),
                        new QuestEditorFields.Field("chapter_hidden", Boolean.toString(entry != null && entry.look().hidden()),
                                5, QuestEditorFields.Picker.TOGGLE)),
                values -> {
                    String title = values.getFirst().strip();
                    if (!QuestEditorFields.hasTitle(title)) {
                        throw new IllegalArgumentException("name");
                    }
                    int order = QuestEditorFields.number(values.get(1), Integer.MIN_VALUE, Integer.MAX_VALUE, "order");
                    String id = entry == null ? QuestDraft.id("chapter") : entry.id();
                    var look = entry == null ? QuestBook.ChapterLook.DEFAULT : entry.look();
                    draft.chapters.put(id, new QuestBook.Chapter(id, title, order, look.withHidden(Boolean.parseBoolean(values.get(2))), entry == null ? QuestBook.Texts.EMPTY : entry.texts()));
                    selectChapter(id);
                }, entry == null ? null : () -> confirm("delete_chapter", () -> {
                    draft.removeChapter(entry.id());
                    chapterOffset = Math.min(chapterOffset, Math.max(0, draft.chapters.size() - chapterRows()));
                    selectChapter(draft.chapters.keySet().stream().findFirst().orElse(null));
                })));
    }

    private void transferChapter() {
        minecraft.setScreen(new QuestUiScreen(tr("chapter_transfer")) {
            @Override
            protected void init() {
                int w = Math.min(230, width - 24);
                int left = (width - w) / 2;
                int y = height / 2 - 35;
                addRenderableWidget(Button.builder(tr("export_chapter"), button -> {
                    minecraft.keyboardHandler.setClipboard(QuestCatalog.encode(draft.exportChapter(chapter)));
                    message = tr("chapter_copied");
                    onClose();
                }).bounds(left, y, w, 18).build(QuestButton::new)).active = chapter != null;
                addRenderableWidget(Button.builder(tr("import_chapter"), button -> {
                    try {
                        String data = minecraft.keyboardHandler.getClipboard();
                        if (data.length() > QuestNetwork.MAX_VIEW_SIZE) {
                            throw new QuestDataException("chapter_size");
                        }
                        selectChapter(draft.importChapter(QuestCatalog.decode(data)));
                        message = tr("chapter_imported");
                    } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException error) {
                        message = tr("chapter_import_error", QuestDataException.detail(error));
                    }
                    onClose();
                }).bounds(left, y + 23, w, 18).build(QuestButton::new));
                addRenderableWidget(Button.builder(tr("ftb_import"), button -> {
                    minecraft.setScreen(new QuestFtbImportScreen(QuestEditorScreen.this, draft.book()));
                }).bounds(left, y + 46, w, 18).build(QuestButton::new));
                addRenderableWidget(Button.builder(tr("back"), button -> onClose())
                        .bounds(left, y + 69, w, 18).build(QuestButton::new));
            }

            @Override
            public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
                drawBackground(graphics);
                graphics.centeredText(font, title, width / 2, height / 2 - 54, ACCENT.value());
                super.extractRenderState(graphics, mouseX, mouseY, partialTick);
            }

            @Override
            public void onClose() {
                minecraft.setScreen(QuestEditorScreen.this);
            }

            @Override
            public boolean isPauseScreen() {
                return false;
            }
        });
    }

    void acceptFtbImport(QuestBook book) {
        String firstImported = book.chapters().stream().map(QuestBook.Chapter::id)
                .filter(id -> !draft.chapters.containsKey(id)).findFirst().orElse(chapter);
        draft = new QuestDraft(book);
        selectChapter(firstImported);
        recordChange();
        message = tr("ftb_applied");
    }

    private void groupAppearance(String group) {
        var current = draft.groupStyle(group, QuestBook.GroupStyle.DEFAULT);
        minecraft.setScreen(new QuestEditorFields(this, tr("group_appearance"),
                List.of(new QuestEditorFields.Field("chapter_group", group, 80),
                        new QuestEditorFields.Field("group_icon", current.icon(), 1152, QuestEditorFields.Picker.ITEM),
                        new QuestEditorFields.Field("order", Integer.toString(current.order()), 11)), values -> {
                    String name = values.get(0).strip();
                    if (!QuestEditorFields.hasTitle(name) || !name.equals(group)
                            && draft.chapters.values().stream().anyMatch(entry -> entry.look().group().equals(name))) {
                        throw new IllegalArgumentException("chapter_group");
                    }
                    String icon = values.get(1).strip();
                    if (!icon.isEmpty() && !QuestBook.validIcon(icon)) throw new IllegalArgumentException("group_icon");
                    int order = QuestEditorFields.number(values.get(2), Integer.MIN_VALUE, Integer.MAX_VALUE, "order");
                    var style = new QuestBook.GroupStyle(order, icon, current.texts());
                    draft.chapters.replaceAll((id, entry) -> {
                        var look = entry.look();
                        return group.equals(look.group()) ? new QuestBook.Chapter(id, entry.title(), entry.order(),
                                new QuestBook.ChapterLook(name, look.icon(), look.focus(), look.style(), look.markers(), style, look.hidden(), look.fontSize()), entry.texts()) : entry;
                    });
                    if (collapsedGroups.remove(group)) {
                        collapsedGroups.add(name);
                    }
                }, null));
    }

    private int maxSidebar() {
        return Math.max(70, Math.min(280, width - 175));
    }

    private void chapterAppearance() {
        var entry = draft.chapters.get(chapter);
        if (entry == null) {
            return;
        }
        var look = entry.look();
        minecraft.setScreen(new QuestEditorFields(this, tr("chapter_appearance"),
                List.of(new QuestEditorFields.Field("chapter_group", look.group(), 80),
                        new QuestEditorFields.Field("chapter_icon", look.icon(), 1152, QuestEditorFields.Picker.ITEM),
                        new QuestEditorFields.Field("map_style", look.style().name().toLowerCase(java.util.Locale.ROOT), 6),
                        new QuestEditorFields.Field("chapter_font_size", Integer.toString(look.fontSize()), 3)),
                values -> {
                    String group = values.get(0).strip();
                    String icon = values.get(1).strip();
                    if (!icon.isEmpty() && !QuestBook.validIcon(icon)) {
                        throw new IllegalArgumentException("chapter_icon");
                    }
                    QuestBook.MapStyle style;
                    try {
                        style = QuestBook.MapStyle.valueOf(values.get(2).strip().toUpperCase(java.util.Locale.ROOT));
                    } catch (IllegalArgumentException exception) {
                        throw new IllegalArgumentException("map_style");
                    }
                    draft.chapters.put(entry.id(), new QuestBook.Chapter(entry.id(), entry.title(), entry.order(),
                            new QuestBook.ChapterLook(group, icon, look.focus(), style, look.markers(),
                                    draft.groupStyle(group, QuestBook.GroupStyle.DEFAULT), look.hidden(),
                                    QuestEditorFields.number(values.get(3), 50, 200, "chapter_font_size")), entry.texts()));
                    collapsedGroups.remove(group);
                }, null));
    }

    private int markerAt(double x, double y) {
        var entry = draft.chapters.get(chapter);
        if (entry == null) return -1;
        var markers = entry.look().markers();
        int hit = -1;
        for (int i = markers.size() - 1; i >= 0; i--) {
            var marker = markers.get(i);
            if (hit >= 0 && marker.layer().ordinal() <= markers.get(hit).layer().ordinal()) continue;
            double scale = markerZoom(marker, entry.look());
            int radius = QuestMapMarkers.radius(marker, scale);
            int height = marker.kind() == QuestBook.MarkerKind.TEXT
                    ? QuestMapMarkers.textHeight(font, marker, scale) : radius;
            if (Math.abs(x - mapX(marker.x())) <= radius && Math.abs(y - mapY(marker.y())) <= height) hit = i;
        }
        return hit;
    }

    private void markerForm(int index, int x, int y, QuestBook.MarkerKind kind) {
        String chapterId = chapter;
        var markers = draft.chapters.get(chapterId).look().markers();
        if (index < 0 && markers.size() >= 128) {
            message = tr("marker_limit");
            return;
        }
        int sizeHint = kind == QuestBook.MarkerKind.TEXT ? 120 : 32;
        var marker = index >= 0 ? markers.get(index) : new QuestBook.Marker(kind, "", x, y, sizeHint, 0xFFFFFF, false);
        String field = switch (kind) {
            case TEXT -> "map_text";
            case IMAGE -> "map_texture";
            case LINK -> "map_link";
        };
        var picker = kind == QuestBook.MarkerKind.IMAGE ? QuestEditorFields.Picker.TEXTURE : QuestEditorFields.Picker.NONE;
        minecraft.setScreen(new QuestEditorFields(this, tr(index < 0 ? "add_marker" : "edit_marker"),
                List.of(new QuestEditorFields.Field(field, marker.kind() == kind ? marker.value() : "", 240, picker),
                        new QuestEditorFields.Field(kind == QuestBook.MarkerKind.TEXT ? "map_text_width" : "decor_size",
                                Integer.toString(marker.size()), 3),
                        new QuestEditorFields.Field("decor_tint", "%06X".formatted(marker.tint()), 6, QuestEditorFields.Picker.COLOR),
                        new QuestEditorFields.Field("map_lock", Boolean.toString(marker.locked()), 5, QuestEditorFields.Picker.TOGGLE),
                        new QuestEditorFields.Field("decor_layer", marker.layer().name(), 8, QuestEditorFields.Picker.LAYER)),
                values -> {
                    String value = values.get(0).strip();
                    var resource = net.minecraft.resources.Identifier.tryParse(value);
                    if (value.isBlank() || kind == QuestBook.MarkerKind.LINK && !draft.nodes.containsKey(value)
                            || kind == QuestBook.MarkerKind.IMAGE && (resource == null || !QuestBook.validId(value)
                            || !resource.getPath().startsWith("textures/") || !resource.getPath().endsWith(".png"))) {
                        throw new IllegalArgumentException(field);
                    }
                    int size = QuestEditorFields.number(values.get(1), 4, 256, "decor_size");
                    if (!values.get(2).matches("(?i)[0-9a-f]{6}")) throw new IllegalArgumentException("decor_tint");
                    int tint = Integer.parseInt(values.get(2), 16);
                    draft.marker(chapterId, index, new QuestBook.Marker(kind, value, marker.x(), marker.y(), size, tint,
                            Boolean.parseBoolean(values.get(3)), QuestBook.MarkerLayer.valueOf(values.get(4))));
                }, index < 0 ? null : () -> confirm("delete_marker", () -> draft.marker(chapterId, index, null))));
    }

    private void questSettings() {
        QuestDraft.Node node = activeNode();
        if (node != null) {
            minecraft.setScreen(new QuestEditorDetails(this, draft, node));
        }
    }

    void deleteQuest(QuestDraft.Node node) {
        confirm("delete_quest", () -> {
            draft.removeQuest(node.id);
            selection.remove(node.id);
            selected = null;
        });
    }

    private void confirm(String key, Runnable action) {
        minecraft.setScreen(new QuestConfirmScreen(accepted -> {
            if (accepted) {
                action.run();
            }
            minecraft.setScreen(this);
        }, tr(key), tr(key + "_warning")));
    }

    boolean link(QuestDraft.Node dependent, QuestDraft.Node prerequisite) {
        boolean applied = draft.link(dependent, prerequisite);
        message = applied ? null : tr("cycle");
        if (applied && minecraft.screen == this) {
            recordChange();
        }
        return applied;
    }

    private void selectChapter(String id) {
        chapter = id;
        var entry = draft.chapters.get(id);
        if (entry != null) {
            collapsedGroups.remove(entry.look().group());
        }
        selection.clear();
        selected = null;
        center();
        if (newQuest != null) {
            newQuest.active = id != null;
            settings.active = false;
        }
    }

    private void center() {
        zoom = 1;
        List<QuestDraft.Node> nodes = chapterNodes();
        if (nodes.isEmpty()) {
            panX = 0;
            panY = 0;
        } else {
            var entry = draft.chapters.get(chapter);
            QuestDraft.Node node = draft.nodes.get(entry.look().focus());
            if (node == null || !node.chapter.equals(chapter)) {
                node = nodes.getFirst();
            }
            panX = -node.x;
            panY = -node.y;
        }
    }

    private QuestDraft.Node activeNode() {
        return draft.nodes.get(selected);
    }

    private List<QuestDraft.Node> chapterNodes() {
        return draft.nodes.values().stream().filter(node -> node.chapter.equals(chapter)).toList();
    }

    private QuestDraft.Node nodeAt(double x, double y) {
        for (QuestDraft.Node node : chapterNodes().reversed()) {
            int radius = Mth.clamp((int)(node.rules.nodeSize() * zoom), 8, 40);
            if (Math.abs(mapX(node.x) - x) <= radius + 1 && Math.abs(mapY(node.y) - y) <= radius + 1) {
                return node;
            }
        }
        return null;
    }

    private boolean inMap(double x, double y) {
        return x >= sidebar + 3 && x < width - 8 && y >= TOP && y < height - 46;
    }

    private int mapX(int value) {
        return (sidebar + width - 5) / 2 + (int) Math.round(panX + value * zoom);
    }

    private int mapY(int value) {
        return (TOP + height - 46) / 2 + (int) Math.round(panY + value * zoom);
    }

    private int chapterRows() {
        return Math.max(1, (height - 98 - TOP - 16) / 20);
    }

    private static void line(GuiGraphicsExtractor graphics, int x1, int x2, int y, int color) {
        graphics.fill(Math.min(x1, x2), y, Math.max(x1, x2) + 1, y + 1, color);
    }

    private void headerButton(String key, int x, QuestTheme.Icon icon, Runnable action) {
        Component label = tr(key);
        addRenderableWidget(Button.builder(label, widget -> action.run())
                .bounds(x, 9, 21, 18).tooltip(Tooltip.create(label))
                .build(builder -> new QuestButton(builder, icon, true)));
    }

    private Button button(Component label, int x, int y, int width, Runnable action) {
        return button(label, x, y, width, null, action);
    }

    private Button button(Component label, int x, int y, int width, QuestTheme.Icon icon, Runnable action) {
        return addRenderableWidget(Button.builder(label, button -> action.run()).bounds(x, y, width, 18)
                .tooltip(Tooltip.create(label)).build(builder -> new QuestButton(builder, icon)));
    }

    private Component shortened(Component text, int pixels) {
        return QuestScreen.fitText(font, text, pixels);
    }

    private void save() {
        if (waiting > 0 || minecraft.getConnection() == null) {
            return;
        }
        String json;
        try {
            json = QuestBook.JSON.toJson(QuestBook.validateEdited(draft.book()));
        } catch (RuntimeException error) {
            message = tr("notice.invalid", QuestDataException.detail(error));
            return;
        }
        if (json.getBytes(StandardCharsets.UTF_8).length > QuestNetwork.MAX_VIEW_SIZE) {
            message = tr("notice.large");
            return;
        }
        List<String> parts = QuestNetwork.split(json, QuestNetwork.EDIT_CHUNK_LENGTH);
        waiting = 200;
        message = tr("saving");
        for (int i = 0; i < parts.size(); i++) {
            ClientPacketDistributor.sendToServer(new QuestNetwork.EditChunk(revision, i, parts.size(), parts.get(i)));
        }
    }

    public void notice(QuestNetwork.EditNotice notice) {
        waiting = 0;
        message = tr("notice." + notice.key(), notice.detail());
        if (notice.key().equals("saved") && journal.questView() != null) {
            baseline = draft.book();
            revision = journal.questView().revision();
        }
    }

    private void reload() {
        Runnable reset = () -> {
            QuestBook.View view = journal.questView();
            if (view != null) {
                load(view);
                message = null;
                chapterOffset = 0;
                rebuildWidgets();
            }
        };
        if (changed()) {
            confirm("reload", reset);
        } else {
            reset.run();
        }
    }

    private void recordChange() {
        QuestBook current = draft.book();
        if (!current.equals(checkpoint)) {
            if (undo.size() == 32) {
                undo.removeFirst();
            }
            undo.addLast(checkpoint);
            redo.clear();
            checkpoint = current;
        }
    }

    private void restore(Deque<QuestBook> source, Deque<QuestBook> destination, String action) {
        recordChange();
        if (!source.isEmpty()) {
            destination.addLast(checkpoint);
            checkpoint = source.removeLast();
            draft = new QuestDraft(checkpoint);
            if (!draft.chapters.containsKey(chapter)) {
                selectChapter(draft.chapters.keySet().stream().findFirst().orElse(null));
            }
            message = tr(action);
            rebuildWidgets();
        }
    }

    private boolean changed() {
        return !draft.book().equals(baseline);
    }

    @Override
    public void tick() {
        if (waiting > 0 && --waiting == 0) {
            message = tr("notice.timeout");
        }
        if (++refreshTicks >= 20) {
            refreshTicks = 0;
            QuestClient.send(QuestNetwork.Action.REFRESH, "", "");
        }
    }

    @Override
    public void onClose() {
        if (waiting > 0) {
            return;
        }
        if (changed()) {
            minecraft.setScreen(new QuestConfirmScreen(accepted -> minecraft.setScreen(accepted ? journal : this),
                    tr("journal"), tr("discard_warning")));
        } else {
            minecraft.setScreen(journal);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public static Component tr(String key, Object... args) {
        return Component.translatable("screen.sc_qeusts.editor." + key, args);
    }

    private record QuestAppearance(String icon, QuestBook.Shape shape, QuestBook.FrameStyle style, int size, int iconSize) {}

    private record Position(int x, int y) {}

    private record ContextMenu(int x, int y, int width, List<MenuOption> options) {}
    private record MenuOption(Component label, Runnable action) {}
}
