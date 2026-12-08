package org.dseelis.sc_qeusts.client.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.dseelis.sc_qeusts.client.picker.QuestLinkPicker;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestConfirmScreen;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.quest.QuestBook;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;
import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.ACCENT;

final class QuestRewardGroups extends QuestUiScreen {
    private final QuestEditorDetails parent;
    private final QuestDraft draft;
    private final QuestDraft.Node node;
    private int left;
    private int top;
    private int panel;

    QuestRewardGroups(QuestEditorDetails parent, QuestDraft draft, QuestDraft.Node node) {
        super(tr("reward_groups"));
        this.parent = parent;
        this.draft = draft;
        this.node = node;
    }

    @Override
    protected void init() {
        panel = Math.min(250, width - 24);
        left = (width - panel) / 2;
        top = (height - 149) / 2;
        button("reward_group_save", 27, this::saveGroup).active = !node.rewards.isEmpty() && node.rewards.size() <= 64;
        boolean hasGroups = !draft.pack.rewardGroups().isEmpty();
        button("reward_group_apply", 49, () -> choose(this::applyGroup)).active = hasGroups;
        button("reward_group_remove", 71, () -> choose(this::removeGroup)).active = hasGroups;
        button("reward_group_view", 93, () -> browse(this, draft.pack.rewardGroups()));
        button("back", 122, this::onClose);
    }

    private Button button(String key, int y, Runnable action) {
        return addRenderableWidget(QuestButton.themed(tr(key), button -> action.run())
                .bounds(left, top + y, panel, 18).build(QuestButton::new));
    }

    private void choose(Consumer<QuestBook.RewardGroup> action) {
        choose(this, draft.pack.rewardGroups(), action);
    }

    static void browse(Screen parent, List<QuestBook.RewardGroup> groups) {
        var client = Minecraft.getInstance();
        choose(parent, groups, group -> client.setScreen(new QuestRewardGroupPreview(client.screen, group)));
    }

    private static void choose(Screen parent, List<QuestBook.RewardGroup> groups, Consumer<QuestBook.RewardGroup> action) {
        Minecraft.getInstance().setScreen(new QuestLinkPicker<>(parent, tr("reward_groups"), groups,
                group -> tr("reward_group_summary", group.name(), group.items().size()),
                QuestBook.RewardGroup::name, action, tr("reward_group_name"), tr("reward_groups_empty")));
    }

    private void saveGroup() {
        minecraft.setScreen(new QuestEditorFields(this, tr("reward_group_save"), List.of(
                new QuestEditorFields.Field("reward_group_name", "", 80),
                new QuestEditorFields.Field("reward_group_overwrite", "false", 5, QuestEditorFields.Picker.TOGGLE)),
                values -> {
                    String name = values.getFirst().strip();
                    if (name.isEmpty() || name.codePoints().anyMatch(Character::isISOControl)) {
                        throw new IllegalArgumentException("reward_group_name");
                    }
                    var groups = new ArrayList<>(draft.pack.rewardGroups());
                    var existing = groups.stream().filter(group -> group.name().equalsIgnoreCase(name)).findFirst();
                    if (existing.isPresent() && !Boolean.parseBoolean(values.get(1))) {
                        throw new IllegalArgumentException("reward_group_overwrite");
                    }
                    if (existing.isEmpty() && groups.size() >= 128) throw new IllegalArgumentException("reward_group_limit");
                    groups.removeIf(group -> group.name().equalsIgnoreCase(name));
                    var items = node.rewards.stream().map(reward -> copyReward(reward, "")).toList();
                    groups.add(new QuestBook.RewardGroup(name, items, existing.map(QuestBook.RewardGroup::sourceId).orElse("")));
                    draft.pack = draft.pack.withRewardGroups(groups);
                }, null));
    }

    private void applyGroup(QuestBook.RewardGroup group) {
        minecraft.setScreen(new QuestEditorFields(this, Component.literal(group.name()), List.of(
                new QuestEditorFields.Field("reward_group_mode", "true", 5, QuestEditorFields.Picker.REWARD_MODE),
                new QuestEditorFields.Field("reward_group_replace", "false", 5, QuestEditorFields.Picker.TOGGLE)),
                values -> {
                    if (!node.rewards.isEmpty() && !Boolean.parseBoolean(values.get(1))) {
                        throw new IllegalArgumentException("reward_group_replace");
                    }
                    var mode = Boolean.parseBoolean(values.getFirst()) ? QuestBook.RewardMode.CHOICE : QuestBook.RewardMode.WEIGHTED;
                    var rules = node.rules;
                    node.rules = new QuestBook.Rules(rules.hidden(), rules.sequential(), rules.minimumDependencies(),
                            mode, false, rules.shape(), rules.nodeSize(), rules.repeatSeconds(), rules.excludeFromBulk(),
                            rules.frameStyle(), rules.visibility());
                    node.rewards.clear();
                    group.items().stream().map(reward -> copyReward(reward, UUID.randomUUID().toString())).forEach(node.rewards::add);
                }, null));
    }

    private void removeGroup(QuestBook.RewardGroup group) {
        minecraft.setScreen(new QuestConfirmScreen(confirmed -> {
            if (confirmed) {
                draft.pack = draft.pack.withRewardGroups(draft.pack.rewardGroups().stream().filter(entry -> entry != group).toList());
            }
            minecraft.setScreen(this);
        }, tr("reward_group_remove"), tr("reward_group_delete", group.name())));
    }

    private static QuestBook.Reward copyReward(QuestBook.Reward reward, String id) {
        return new QuestBook.Reward(reward.item(), reward.count(), reward.weight(), id, false, reward.components());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        drawDialog(graphics, parent, left - 8, top, left + panel + 8, top + 149, partialTick);
        graphics.drawString(font, title, left, top + 9, ACCENT.value());
        super.render(graphics, mouseX, mouseY, partialTick);
        finishDialog(graphics, mouseX, mouseY);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
