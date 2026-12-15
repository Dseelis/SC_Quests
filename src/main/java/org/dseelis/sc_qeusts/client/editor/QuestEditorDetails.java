package org.dseelis.sc_qeusts.client.editor;

import org.dseelis.sc_qeusts.client.journal.QuestScreen;
import org.dseelis.sc_qeusts.client.journal.QuestMapMarkers;
import org.dseelis.sc_qeusts.client.picker.QuestLinkPicker;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.integration.ftb.QuestFtbFilters;
import org.dseelis.sc_qeusts.quest.QuestBook;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;
import static org.dseelis.sc_qeusts.client.journal.QuestScreen.displayPair;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

final class QuestEditorDetails extends QuestUiScreen {
    private enum Section {
        GENERAL(Items.WRITABLE_BOOK), TASKS(Items.PAPER), REWARDS(Items.CHEST), LINKS(Items.LEAD), RULES(Items.REDSTONE);

        private final Item icon;

        Section(Item icon) {
            this.icon = icon;
        }
    }

    private final QuestEditorScreen editor;
    private final QuestDraft draft;
    private final QuestDraft.Node node;
    private Section section = Section.GENERAL;
    private int index;
    private int left;
    private int panel;
    private int dialogTop;
    private int dialogHeight;
    private Component message;

    QuestEditorDetails(QuestEditorScreen editor, QuestDraft draft, QuestDraft.Node node) {
        super(tr("quest_settings"));
        this.editor = editor;
        this.draft = draft;
        this.node = node;
    }

    @Override
    protected void init() {
        panel = Math.min(400, width - 32);
        dialogHeight = Math.min(216, height - 8);
        dialogTop = (height - dialogHeight) / 2;
        left = (width - panel) / 2;
        int tabWidth = panel / Section.values().length;
        for (Section tab : Section.values()) {
            Button button = button(tr(tab.name().toLowerCase(Locale.ROOT)), left + tab.ordinal() * tabWidth, 29,
                    tabWidth - 3, tab.icon.getDefaultInstance(), () -> {
                        section = tab;
                        index = 0;
                        message = null;
                        rebuildWidgets();
                    });
            button.active = section != tab;
        }
        button(tr("back"), left + panel - 77, dialogHeight - 25, 77, this::onClose);
        switch (section) {
            case GENERAL -> general();
            case TASKS -> tasks();
            case REWARDS -> rewards();
            case LINKS -> links();
            case RULES -> rules();
        }
    }

    private void general() {
        int half = (panel - 5) / 2;
        button(tr("name"), left, 56, half,
                () -> minecraft.setScreen(new QuestTextEditor(this, tr("name"), node.title, node.texts.titles(), true,
                        (value, variants) -> {
                            String titleItem = value.equals(node.title) ? node.texts.titleItem() : "";
                            node.title = value;
                            node.texts = new QuestBook.Texts(variants, node.texts.descriptions(), titleItem);
                        })));
        button(tr("description"), left + half + 5, 56, panel - half - 5,
                () -> minecraft.setScreen(new QuestTextEditor(this, tr("description"), node.description, node.texts.descriptions(), false,
                        (value, variants) -> {
                            node.description = value;
                            node.texts = new QuestBook.Texts(node.texts.titles(), variants, node.texts.titleItem());
                        })));
        button(tr("appearance"), left, 78, half, this::appearance);
        button(tr("quest_frame"), left + half + 5, 78, panel - half - 5,
                () -> minecraft.setScreen(new QuestFramePicker(this, node)));
        boolean canMove = draft.chapters.size() > 1;
        button(tr(draft.isStartingQuest(node) ? "clear_starting_quest" : "focus_quest"), left, 100, canMove ? half : panel, () -> {
            draft.toggleStartingQuest(node);
            rebuildWidgets();
        });
        if (canMove) {
            button(tr("move_chapter", QuestScreen.chapterTitle(draft.chapters.get(node.chapter))), left + half + 5, 100,
                    panel - half - 5, this::nextChapter);
        }
        button(tr("delete_quest"), left, dialogHeight - 25, Math.min(120, panel / 2), () -> editor.deleteQuest(node));
    }

    private void nextChapter() {
        List<String> chapters = List.copyOf(draft.chapters.keySet());
        draft.moveQuest(node, chapters.get((chapters.indexOf(node.chapter) + 1) % chapters.size()));
        rebuildWidgets();
    }

    private void appearance() {
        minecraft.setScreen(new QuestEditorFields(this, tr("appearance"),
                List.of(new QuestEditorFields.Field("icon", node.icon, 1152, QuestEditorFields.Picker.ITEM), field("x", node.x, 8), field("y", node.y, 8),
                        field("node_size", node.rules.nodeSize(), 2), field("node_icon_size", node.iconSize, 2)), values -> {
                    String icon = values.getFirst().strip();
                    if (!QuestBook.validIcon(icon)) {
                        throw new IllegalArgumentException("icon");
                    }
                    int x = QuestEditorFields.number(values.get(1), -100_000, 100_000, "x");
                    int y = QuestEditorFields.number(values.get(2), -100_000, 100_000, "y");
                    int size = QuestEditorFields.number(values.get(3), 8, 32, "node_size");
                    int iconSize = QuestEditorFields.number(values.get(4), 0, 64, "node_icon_size");
                    node.iconSize = iconSize;
                    if (!icon.equals(node.icon)) node.automaticIcon = false;
                    node.icon = icon;
                    node.x = x;
                    node.y = y;
                    updateRules(node.rules.sequential(), node.rules.minimumDependencies(),
                            node.rules.rewardMode(), node.rules.autoClaim(), node.rules.shape(), size);
                }, null));
    }

    private void tasks() {
        chooser(node.tasks.size(), 55);
        int part = (panel - 12) / 4;
        button(tr("add_task"), left, 82, part, () -> taskTypes(-1));
        button(tr("edit"), left + part + 4, 82, part, () -> taskTypes(index)).active = !node.tasks.isEmpty();
        button(tr("task_label"), left + 2 * (part + 4), 82, part, Items.WRITABLE_BOOK.getDefaultInstance(),
                this::openTaskLabel).active = !node.tasks.isEmpty();
        button(tr("delete"), left + 3 * (part + 4), 82, part, () -> {
            node.tasks.remove(index);
            rebuildWidgets();
        }).active = node.tasks.size() > 1 && (node.tasks.get(index).optional()
                || node.tasks.stream().filter(task -> !task.optional()).count() > 1);
        if (!node.tasks.isEmpty()) {
            var task = node.tasks.get(index);
            button(tr("reveal", enumLabel("reveal_", task.reveal())), left, 104, panel, () -> {
                QuestBook.Reveal next = next(task.reveal());
                if (next == QuestBook.Reveal.ON_COMPLETION && (task.type() == QuestBook.TaskType.CHECK || task.consume())) {
                    next = QuestBook.Reveal.VISIBLE;
                }
                node.tasks.set(index, task.options(next, task.optional(), task.consume()));
                rebuildWidgets();
            });
            int half = (panel - 4) / 2;
            var optional = button(tr("optional", toggle(task.optional())), left, 126, half, () -> {
                node.tasks.set(index, task.options(task.reveal(), !task.optional(), task.consume()));
                rebuildWidgets();
            });
            optional.active = task.optional() || node.tasks.stream().filter(t -> !t.optional()).count() > 1;
            if (task.type() == QuestBook.TaskType.ITEM || task.type() == QuestBook.TaskType.XP || task.type() == QuestBook.TaskType.LEVEL) {
                button(tr("consume", toggle(task.consume())), left + half + 4, 126, half, () -> {
                    var reveal = task.reveal() == QuestBook.Reveal.ON_COMPLETION && !task.consume()
                            ? QuestBook.Reveal.WHEN_UNLOCKED : task.reveal();
                    node.tasks.set(index, task.options(reveal, task.optional(), !task.consume()));
                    rebuildWidgets();
                });
            }
            button(tr("move_task_earlier"), left, 148, half, () -> moveTask(-1)).active = index > 0;
            button(tr("move_task_later"), left + half + 4, 148, half, () -> moveTask(1)).active = index + 1 < node.tasks.size();
        }
    }

    private void moveTask(int step) {
        int target = index + step;
        java.util.Collections.swap(node.tasks, index, target);
        index = target;
        rebuildWidgets();
    }

    private void rules() {
        var r = node.rules;
        button(tr("quest_visibility", enumLabel("visibility_", r.visibility())), left, 55, panel, () -> {
            node.rules = node.rules.withVisibility(next(node.rules.visibility()));
            rebuildWidgets();
        });
        button(tr("sequential", toggle(r.sequential())), left, 78, panel, () ->
                updateRules(!r.sequential(), r.minimumDependencies(), r.rewardMode(), r.autoClaim(), r.shape(), r.nodeSize()));
        Component number = r.minimumDependencies() == 0 ? tr("dependencies_all") : Component.literal(Integer.toString(r.minimumDependencies()));
        button(tr("minimum_dependencies", number), left, 101, panel, () ->
                minecraft.setScreen(new QuestEditorFields(this, tr("dependencies_threshold"),
                        List.of(field("dependencies_zero_all", r.minimumDependencies(), 7)),
                        values -> updateRules(r.sequential(), QuestEditorFields.number(values.getFirst(), 0,
                                node.requires.size(), "dependencies_zero_all"), r.rewardMode(), r.autoClaim(), r.shape(), r.nodeSize()), null)));
        button(tr("repeat_delay"), left, 124, panel, () ->
                minecraft.setScreen(new QuestEditorFields(this, tr("repeat_delay"),
                        List.of(field("repeat_seconds", r.repeatSeconds(), 6)),
                        values -> node.rules = r.repeat(QuestEditorFields.number(values.getFirst(), 0, 604800, "repeat_seconds")), null)));
    }

    private void updateRules(boolean sequential, int min, QuestBook.RewardMode rewardMode,
                             boolean auto, QuestBook.Shape shape, int size) {
        node.rules = new QuestBook.Rules(node.rules.hidden(), sequential, min, rewardMode, auto, shape, size,
                node.rules.repeatSeconds(), node.rules.excludeFromBulk(), node.rules.frameStyle(), node.rules.visibility());
        rebuildWidgets();
    }

    private static Component toggle(boolean value) {
        return tr(value ? "option_on" : "option_off");
    }

    private static Component enumLabel(String prefix, Enum<?> value) {
        return tr(prefix + value.name().toLowerCase(Locale.ROOT));
    }

    private static <T extends Enum<T>> T next(T current) {
        T[] candidates = current.getDeclaringClass().getEnumConstants();
        return candidates[(current.ordinal() + 1) % candidates.length];
    }

    private void taskTypes(int at) {
        Screen returnTo = this;
        minecraft.setScreen(new QuestUiScreen(tr("task_type")) {
            private int top;
            private int x;
            private int panel;

            @Override
            protected void init() {
                panel = Math.min(275, width - 30);
                x = (width - panel) / 2;
                top = Math.max(1, (height - 210) / 2);
                int y = top + 28;
                QuestBook.TaskType[] types = QuestBook.TaskType.values();
                for (int i = 0; i < types.length; i++) {
                    QuestBook.TaskType type = types[i];
                    int column = i % 2;
                    int row = i / 2;
                    addRenderableWidget(QuestButton.themed(typeName(type), b -> {
                        minecraft.setScreen(returnTo);
                        taskForm(at, type);
                    }).bounds(x + column * (panel / 2 + 2), y + row * 20, panel / 2 - 2, 18).build(QuestButton::new));
                }
                addRenderableWidget(QuestButton.themed(tr("back"), b -> onClose())
                        .bounds(x + panel - 74, top + 176, 74, 18).build(QuestButton::new));
            }

            @Override
            public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                drawDialog(graphics, returnTo, x - 8, top, x + panel + 8, top + 204, partialTick);
                graphics.drawCenteredString(font, title, width / 2, top + 12, ACCENT.value());
                super.render(graphics, mouseX, mouseY, partialTick);
                finishDialog(graphics, mouseX, mouseY);
            }

            @Override
            public void onClose() {
                minecraft.setScreen(returnTo);
            }

            @Override
            public boolean isPauseScreen() {
                return false;
            }
        });
    }

    private void taskForm(int at, QuestBook.TaskType type) {
        QuestBook.Task existing = at < 0 ? null : node.tasks.get(at);
        String id = existing == null ? java.util.UUID.randomUUID().toString() : existing.id();
        if (type == QuestBook.TaskType.XP || type == QuestBook.TaskType.LEVEL) {
            minecraft.setScreen(new QuestEditorFields(this, typeName(type),
                    List.of(field("count", existing != null && existing.type() == type ? existing.count() : 1, 10)),
                    values -> setTask(at, new QuestBook.Task(id, type, null,
                            QuestEditorFields.number(values.getFirst(), 1, Integer.MAX_VALUE, "count"),
                            existing == null ? QuestBook.Reveal.VISIBLE : existing.reveal(), existing != null && existing.optional(),
                            existing != null && existing.consume())), null));
            return;
        }
        if (type == QuestBook.TaskType.CHECK) {
            var reveal = existing == null || existing.reveal() == QuestBook.Reveal.ON_COMPLETION
                    ? QuestBook.Reveal.VISIBLE : existing.reveal();
            setTask(at, new QuestBook.Task(id, type, null, 1, reveal, existing != null && existing.optional(), false));
            rebuildWidgets();
            return;
        }
        String target = existing != null && existing.type() == type ? existing.target() : switch (type) {
            case ITEM, CRAFT -> "minecraft:";
            case KILL -> "minecraft:zombie";
            case ADVANCEMENT -> "minecraft:story/mine_stone";
            case STAT -> "minecraft:jump";
            case BIOME -> "minecraft:plains";
            case STRUCTURE -> "minecraft:village_plains";
            case DIMENSION -> minecraft.player.level().dimension().location().toString();
            case AREA, BOX -> {
                var player = minecraft.player;
                var pos = player.blockPosition();
                yield player.level().dimension().location() + "@" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + (type == QuestBook.TaskType.BOX ? ",16,16,16" : ",16");
            }
            default -> "";
        };
        boolean quantifiable = type == QuestBook.TaskType.ITEM || type == QuestBook.TaskType.CRAFT || type == QuestBook.TaskType.KILL
                || type == QuestBook.TaskType.STAT;
        List<QuestEditorFields.Field> fields = new ArrayList<>();
        fields.add(type == QuestBook.TaskType.ITEM || type == QuestBook.TaskType.CRAFT
                ? itemField("target", target, true) : field(type == QuestBook.TaskType.AREA ? "area_target" : type == QuestBook.TaskType.BOX ? "box_target" : "target", target, 128));
        if (quantifiable) {
            fields.add(field("count", existing == null ? 1 : existing.count(), 10));
        }
        boolean item = type == QuestBook.TaskType.ITEM || type == QuestBook.TaskType.CRAFT;
        if (item) {
            fields.add(field("item_components", existing == null ? "" : existing.components(), 1024));
        }
        minecraft.setScreen(new QuestEditorFields(this, typeName(type), fields, values -> {
            String value = values.getFirst().strip();
            boolean valid = switch (type) {
                case ITEM -> QuestBook.validItemTarget(value);
                case CRAFT -> QuestBook.validItemTarget(value);
                case KILL -> QuestBook.isTag(value) ? QuestBook.validId(value.substring(1))
                        : QuestBook.validId(value) && BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.parse(value));
                case ADVANCEMENT -> QuestBook.AdvancementGoal.parse(value) != null;
                case STAT -> QuestBook.validId(value) && BuiltInRegistries.CUSTOM_STAT.containsKey(ResourceLocation.parse(value));
                case BIOME, STRUCTURE, DIMENSION -> QuestBook.validId(value);
                case AREA -> QuestBook.Area.parse(value) != null;
                case BOX -> QuestBook.Box.parse(value) != null;
                default -> false;
            };
            if (!valid) {
                throw new IllegalArgumentException("target");
            }
            int count = quantifiable ? QuestEditorFields.number(values.get(1), 1, Integer.MAX_VALUE, "count") : 1;
            var reveal = existing == null ? QuestBook.Reveal.VISIBLE : existing.reveal();
            String components = item ? values.get(2).strip() : "";
            if (!components.isEmpty() && (QuestBook.isTag(value)
                    || !(components.startsWith("[") && components.endsWith("]")
                    || components.startsWith(QuestFtbFilters.PREFIX) && components.length() > QuestFtbFilters.PREFIX.length()))) {
                throw new IllegalArgumentException("item_components");
            }
            setTask(at, new QuestBook.Task(id, type, value, count, reveal, existing != null && existing.optional(),
                    type == QuestBook.TaskType.ITEM && existing != null && existing.consume(), components));
        }, null));
    }

    private void openTaskLabel() {
        int at = index;
        QuestBook.Task task = node.tasks.get(at);
        minecraft.setScreen(new QuestTextEditor(this, tr("task_label"), task.label(), task.labels(), true, true,
                (label, variants) -> node.tasks.set(at, task.withLabel(label, variants))));
    }

    private void setTask(int at, QuestBook.Task task) {
        if (at < 0) {
            node.tasks.add(task);
            index = node.tasks.size() - 1;
        } else {
            QuestBook.Task previous = node.tasks.get(at);
            node.tasks.set(at, task.withLabel(previous.label(), previous.labels()));
        }
    }

    private void rewards() {
        chooser(node.rewards.size(), 55);
        int part = (panel - 8) / 3;
        button(tr("add_reward"), left, 82, part, () -> rewardForm(-1));
        button(tr("edit"), left + part + 4, 82, part, () -> rewardForm(index)).active = !node.rewards.isEmpty();
        button(tr("delete"), left + 2 * (part + 4), 82, part, () -> {
            node.rewards.remove(index);
            rebuildWidgets();
        }).active = !node.rewards.isEmpty();
        button(tr("xp", node.xp), left, 106, panel, () -> minecraft.setScreen(new QuestEditorFields(this, tr("experience"),
                List.of(field("experience", node.xp, 5), field("experience_levels", node.levels, 4)),
                values -> {
                    int xp = QuestEditorFields.number(values.getFirst(), 0, 10_000, "experience");
                    int levels = QuestEditorFields.number(values.get(1), 0, 1000, "experience_levels");
                    node.xp = xp;
                    node.levels = levels;
                }, null)));
        var r = node.rules;
        int half = (panel - 4) / 2;
        button(tr("reward_mode", enumLabel("reward_mode_", r.rewardMode())), left, 128, half, () -> {
            var mode = next(r.rewardMode());
            if (mode != QuestBook.RewardMode.ALL) {
                node.rewards.replaceAll(reward -> new QuestBook.Reward(reward.item(), reward.count(), reward.weight(), reward.id(), false, reward.components()));
            }
            updateRules(r.sequential(), r.minimumDependencies(), mode,
                    r.autoClaim() && mode != QuestBook.RewardMode.CHOICE, r.shape(), r.nodeSize());
        });
        button(tr("auto_claim", toggle(r.autoClaim())), left + half + 4, 128, half, () ->
                updateRules(r.sequential(), r.minimumDependencies(), r.rewardMode(), !r.autoClaim(), r.shape(), r.nodeSize()))
                .active = r.rewardMode() != QuestBook.RewardMode.CHOICE;
        button(tr("exclude_bulk", toggle(r.excludeFromBulk())), left, 150, half, () -> {
            node.rules = r.excludeFromBulk(!r.excludeFromBulk());
            rebuildWidgets();
        });
        button(tr("reward_groups"), left + half + 4, 150, half, this::rewardGroups);
    }

    private void rewardGroups() {
        minecraft.setScreen(new QuestRewardGroups(this, draft, node));
    }

    private void rewardForm(int at) {
        QuestBook.Reward reward = at < 0 ? new QuestBook.Reward("minecraft:", 1) : node.rewards.get(at);
        minecraft.setScreen(new QuestEditorFields(this, tr(at < 0 ? "add_reward" : "edit"),
                List.of(itemField("item", reward.item(), false), field("count", reward.count(), 4),
                        field("reward_weight", reward.weight(), 5),
                        field("reward_auto", Boolean.toString(reward.autoClaim()), 5),
                        field("reward_components", reward.components(), 1024)), values -> {
                    String item = values.getFirst().strip();
                    if (!QuestBook.validItem(item)) {
                        throw new IllegalArgumentException("item");
                    }
                    int count = QuestEditorFields.number(values.get(1), 1, 2304, "count");
                    int weight = QuestEditorFields.number(values.get(2), 1, 10000, "reward_weight");
                    String automatic = values.get(3).strip();
                    if (!automatic.equals("true") && !automatic.equals("false")
                            || automatic.equals("true") && node.rules.rewardMode() != QuestBook.RewardMode.ALL) {
                        throw new IllegalArgumentException("reward_auto");
                    }
                    String id = reward.id().isEmpty() ? java.util.UUID.randomUUID().toString() : reward.id();
                    String components = values.get(4).strip();
                    var updated = new QuestBook.Reward(item, count, weight, id, Boolean.parseBoolean(automatic), components);
                    try {
                        QuestBook.rewardStack(updated, minecraft.getConnection().registryAccess());
                    } catch (IllegalArgumentException exception) {
                        throw new IllegalArgumentException("reward_components");
                    }
                    if (at < 0) {
                        node.rewards.add(updated);
                        index = node.rewards.size() - 1;
                    } else {
                        node.rewards.set(at, updated);
                    }
                }, null));
    }

    private void links() {
        List<QuestDraft.Node> others = candidates();
        chooser(others.size(), 55);
        var lines = node.linkLines;
        int half = (panel - 4) / 2;
        button(tr("incoming_lines", toggle(!lines.hideIncoming())), left, 150, half, () -> {
            node.linkLines = new QuestBook.LinkLines(!lines.hideIncoming(), lines.hideOutgoing());
            rebuildWidgets();
        });
        button(tr("outgoing_lines", toggle(!lines.hideOutgoing())), left + half + 4, 150, half, () -> {
            node.linkLines = new QuestBook.LinkLines(lines.hideIncoming(), !lines.hideOutgoing());
            rebuildWidgets();
        });
        if (!others.isEmpty()) {
            var other = others.get(index);
            button(tr(node.requires.contains(other.id) ? "unlink_depends" : "link_depends"),
                    left, 82, panel, () -> changeLink(node, other));
            button(tr(other.requires.contains(node.id) ? "unlink_needed" : "link_needed"),
                    left, 104, panel, () -> changeLink(other, node));
            if (others.size() > 1) {
                button(tr("find_link"), left, 126, panel, () -> minecraft.setScreen(
                        new QuestLinkPicker<>(this, tr("find_link"), others,
                                entry -> displayPair(QuestScreen.questTitle(entry.id, entry.title, entry.texts),
                                        QuestScreen.chapterTitle(draft.chapters.get(entry.chapter))),
                                entry -> entry.id, found -> index = others.indexOf(found))));
            }
        }
    }

    private void changeLink(QuestDraft.Node dependent, QuestDraft.Node prerequisite) {
        message = editor.link(dependent, prerequisite) ? null : tr("cycle");
        rebuildWidgets();
    }

    private List<QuestDraft.Node> candidates() {
        return draft.nodes.values().stream().filter(candidate -> candidate != node).toList();
    }

    private void chooser(int size, int y) {
        index = Math.clamp(index, 0, Math.max(0, size - 1));
        button(Component.literal("‹"), left, y, 24, () -> navigate(-1)).active = index > 0;
        button(Component.literal("›"), left + panel - 24, y, 24, () -> navigate(1)).active = index + 1 < size;
    }

    private void navigate(int direction) {
        index += direction;
        message = null;
        rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics graphics, int mx, int my, float partialTick) {
        drawDialog(graphics, editor, left - 8, dialogTop, left + panel + 8, dialogTop + dialogHeight, partialTick);
        centered(graphics, QuestScreen.questTitle(node.id, node.title, node.texts), 12, panel, ACCENT.value());
        switch (section) {
            case RULES -> { }
            case GENERAL -> {
                int y = dialogTop + 124;
                QuestMapMarkers.drawQuestIcon(graphics, node.icon, left, y);
                graphics.drawString(font, tr("quest_position_summary", node.icon, node.x, node.y), left + 23, y + 4, MUTED.value());
            }
            case TASKS -> {
                if (!node.tasks.isEmpty()) {
                    QuestBook.Task task = node.tasks.get(index);
                    Component label = task.target() == null ? typeName(task.type())
                            : tr("task_summary", typeName(task.type()), task.target(), task.count());
                    centered(graphics, label, 56, panel - 57, TEXT.value());
                    if (!task.displayLabel(QuestScreen.language()).isBlank()) {
                        centered(graphics, QuestScreen.taskLabel(task), 68, panel - 57, MUTED.value());
                    }
                }
            }
            case REWARDS -> {
                Component label = tr("empty_rewards");
                if (!node.rewards.isEmpty()) {
                    QuestBook.Reward reward = node.rewards.get(index);
                    label = Component.translatable("screen.sc_qeusts.reward_item", reward.count(), QuestScreen.rewardStack(reward).getHoverName());
                    if (node.rules.rewardMode() == QuestBook.RewardMode.WEIGHTED) {
                        label = displayPair(label, tr("reward_weight_value", reward.weight()));
                    }
                }
                centered(graphics, label, 60, panel - 57, TEXT.value());
            }
            case LINKS -> {
                List<QuestDraft.Node> others = candidates();
                Component label = tr("empty_links");
                if (!others.isEmpty()) {
                    var other = others.get(index);
                    var chapter = draft.chapters.get(other.chapter);
                    label = QuestScreen.questTitle(other.id, other.title, other.texts);
                    if (chapter != null) label = displayPair(label, QuestScreen.chapterTitle(chapter));
                }
                centered(graphics, label, 60, panel - 57, TEXT.value());
            }
        }
        if (message != null) {
            centered(graphics, message, dialogHeight - 40, panel, ERROR.value());
        }
        super.render(graphics, mx, my, partialTick);
        finishDialog(graphics, mx, my);
    }

    private void centered(GuiGraphics graphics, Component text, int y, int limit, int color) {
        Component label = QuestScreen.fitText(font, text, limit);
        graphics.drawCenteredString(font, label, width / 2, dialogTop + y, color);
    }

    private Button button(Component label, int x, int y, int width, Runnable action) {
        return button(label, x, y, width, ItemStack.EMPTY, action);
    }

    private Button button(Component label, int x, int y, int width, ItemStack icon, Runnable action) {
        return addRenderableWidget(QuestButton.themed(label, button -> action.run()).bounds(x, dialogTop + y, width, 18)
                .tooltip(Tooltip.create(label)).build(builder -> new QuestButton(builder, icon)));
    }

    private static Component typeName(QuestBook.TaskType type) {
        return tr("type." + type.name().toLowerCase(Locale.ROOT));
    }

    private static QuestEditorFields.Field itemField(String key, String value, boolean tags) {
        return new QuestEditorFields.Field(key, value, 129, tags
                ? QuestEditorFields.Picker.ITEM_OR_TAG : QuestEditorFields.Picker.ITEM);
    }

    private static QuestEditorFields.Field field(String key, Object value, int length) {
        return new QuestEditorFields.Field(key, String.valueOf(value), length);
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
