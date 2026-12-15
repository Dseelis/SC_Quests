package org.dseelis.sc_qeusts.client.journal;

import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.client.editor.QuestColorPicker;
import org.dseelis.sc_qeusts.client.picker.QuestItemPicker;
import org.dseelis.sc_qeusts.client.picker.QuestLinkPicker;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestConfirmScreen;
import org.dseelis.sc_qeusts.client.ui.QuestEditBox;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.network.QuestNetwork;
import org.dseelis.sc_qeusts.server.QuestTeams;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.util.Mth;

import org.lwjgl.glfw.GLFW;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class TeamScreen extends QuestUiScreen {
    private static final int ROW_HEIGHT = 21;
    private static final int SUGGESTION_HEIGHT = 18;
    private static final int MAX_SUGGESTIONS = 6;
    private final QuestScreen journal;
    private int panelTop;
    private int panelBottom;
    private QuestTeams.View team;
    private String draft = "";
    private Component notice;
    private int refreshTicks;
    private int offset;
    private int left;
    private int right;
    private int listTop;
    private int listBottom;
    private int visibleRows;
    private EditBox inviteField;
    private int selectedSuggestion = -1;
    private boolean suggestionsDismissed;

    TeamScreen(QuestScreen journal) {
        super(tr("title"));
        this.journal = journal;
    }

    @Override
    protected void init() {
        QuestTeams.View current = journal.teamView();
        if (team != null && current != null
                && (!Objects.equals(team.name(), current.name()) || team.canInvite() != current.canInvite())) {
            draft = "";
            offset = 0;
        }
        team = current;
        inviteField = null;
        selectedSuggestion = -1;
        int panelWidth = Math.min(370, width - 20);
        left = (width - panelWidth) / 2;
        right = left + panelWidth;
        int panelHeight = Math.min(250, height - 12);
        panelTop = (height - panelHeight) / 2;
        panelBottom = panelTop + panelHeight;
        listTop = panelTop + 58;
        listBottom = panelBottom - 58;
        visibleRows = Math.max(1, (listBottom - listTop) / ROW_HEIGHT);
        offset = Mth.clamp(offset, 0, maxOffset());

        addRenderableWidget(Button.builder(Component.literal("×"), button -> onClose())
                .bounds(right - 18, panelTop + 5, 18, 18)
                .tooltip(Tooltip.create(Component.translatable("gui.cancel")))
                .build(builder -> new QuestButton(builder, QuestTheme.Icon.CLOSE, true)));
        var territory = addRenderableWidget(Button.builder(TeamTerritoryScreen.tr("title"), button ->
                        minecraft.setScreen(new TeamTerritoryScreen(this)))
                .bounds(right - 122, panelTop + 5, 100, 18)
                .build(builder -> new QuestButton(builder, Items.MAP.getDefaultInstance())));
        territory.active = team != null && team.territoryAvailable();
        if (team != null && !territory.active) {
            territory.setTooltip(Tooltip.create(TeamTerritoryScreen.tr("result.claims_disabled")));
        }
        if (team == null) {
            return;
        }

        if (team.name() == null) {
            for (int index = offset; index < Math.min(offset + visibleRows, team.invitations().size()); index++) {
                String invitation = team.invitations().get(index);
                addRenderableWidget(Button.builder(tr("join", invitation),
                                button -> send(QuestNetwork.Action.TEAM_JOIN, invitation))
                        .bounds(left + 5, listTop + (index - offset) * ROW_HEIGHT, panelWidth - 10, 18).build(QuestButton::new));
            }
            addInput(QuestNetwork.Action.TEAM_CREATE, tr("name"), tr("create"), QuestTeams.MAX_NAME_LENGTH);
        } else {
            if (team.canInvite()) {
                addInput(QuestNetwork.Action.TEAM_INVITE, tr("player_name"), tr("invite"), 16);
                if (team.territoryAvailable() && team.trustedPlayers() != null) {
                    addRenderableWidget(Button.builder(tr("trust"), button -> openTrusted())
                            .bounds(left + 52, panelBottom - 54, Math.min(106, Math.max(0, panelWidth - 174)), 18)
                            .build(QuestButton::new));
                }
                addRenderableWidget(Button.builder(tr("color"), button ->
                                minecraft.setScreen(new QuestColorPicker(this, "%06X".formatted(teamColor() & 0xFFFFFF),
                                        hex -> send(QuestNetwork.Action.TEAM_COLOR, hex))))
                        .bounds(right - 108, panelTop + 33, 50, 18).build(QuestButton::new));
                addRenderableWidget(Button.builder(tr("icon"), button ->
                                minecraft.setScreen(new QuestItemPicker(this, team.icon() == null ? "" : team.icon(),
                                        false, icon -> send(QuestNetwork.Action.TEAM_ICON, icon))))
                        .bounds(right - 55, panelTop + 33, 50, 18).build(QuestButton::new));
            }
            addRenderableWidget(Button.builder(tr("leave"), button -> confirmLeave())
                    .bounds(right - 119, panelBottom - 54, 114, 18).build(QuestButton::new));
        }
        if (maxOffset() > 0) {
            var up = addRenderableWidget(Button.builder(Component.literal("↑"), button -> scroll(-1))
                    .bounds(left + 5, panelBottom - 54, 18, 18).build(builder -> new QuestButton(builder, QuestTheme.Icon.ARROW_UP, true)));
            var down = addRenderableWidget(Button.builder(Component.literal("↓"), button -> scroll(1))
                    .bounds(left + 27, panelBottom - 54, 18, 18).build(builder -> new QuestButton(builder, QuestTheme.Icon.ARROW_DOWN, true)));
            up.active = offset > 0;
            down.active = offset < maxOffset();
        }
    }

    private void addInput(QuestNetwork.Action action, Component hint, Component label, int maxLength) {
        int buttonWidth = Math.min(105, Math.max(70, font.width(label) + 12));
        int buttonX = right - 5 - buttonWidth;
        int y = panelBottom - 33;
        EditBox field = new QuestEditBox(font, left + 5, y, buttonX - left - 10, 18, hint);
        field.setMaxLength(maxLength);
        field.setHint(hint);
        field.setValue(draft);
        Button submit = addRenderableWidget(Button.builder(label, button -> send(action, draft.strip()))
                .bounds(buttonX, y, buttonWidth, 18).build(QuestButton::new));
        submit.active = !draft.isBlank();
        field.setResponder(value -> {
            draft = value;
            submit.active = !draft.isBlank();
            selectedSuggestion = -1;
            suggestionsDismissed = false;
        });
        addRenderableWidget(field);
        if (action == QuestNetwork.Action.TEAM_INVITE) {
            inviteField = field;
            setInitialFocus(field);
        }
    }

    private List<PlayerInfo> suggestions() {
        if (inviteField == null || !inviteField.isFocused() || suggestionsDismissed || draft.isBlank()) {
            return List.of();
        }
        var connection = minecraft.getConnection();
        if (connection == null || minecraft.player == null) {
            return List.of();
        }
        String query = draft.strip().toLowerCase(Locale.ROOT);
        int limit = Mth.clamp((inviteField.getY() - listTop) / SUGGESTION_HEIGHT, 0, MAX_SUGGESTIONS);
        return connection.getListedOnlinePlayers().stream()
                .filter(entry -> !entry.getProfile().id().equals(minecraft.player.getUUID()))
                .filter(entry -> team.members().stream().noneMatch(member -> member.name().equalsIgnoreCase(entry.getProfile().name())))
                .filter(entry -> inviteMatch(entry, query) >= 0)
                .sorted(Comparator.<PlayerInfo>comparingInt(entry -> inviteMatch(entry, query))
                        .thenComparing(entry -> entry.getProfile().name(), String.CASE_INSENSITIVE_ORDER))
                .limit(limit).toList();
    }

    private static int inviteMatch(PlayerInfo entry, String query) {
        String name = entry.getProfile().name().toLowerCase(Locale.ROOT);
        int position = name.indexOf(query);
        return name.equals(query) ? 0 : position < 0 ? -1 : position + 1;
    }

    private int suggestionTop(int count) {
        return inviteField.getY() - 2 - count * SUGGESTION_HEIGHT;
    }

    private void fillInvitation(PlayerInfo player) {
        inviteField.setValue(player.getProfile().name());
        inviteField.moveCursorToEnd(false);
        setFocused(inviteField);
        suggestionsDismissed = true;
    }

    private void drawSuggestions(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        var players = suggestions();
        if (players.isEmpty()) {
            return;
        }
        int x = inviteField.getX();
        int right = x + inviteField.getWidth();
        int top = suggestionTop(players.size());
        graphics.nextStratum();
        graphics.fill(x - 1, top - 1, right + 1, inviteField.getY() - 1, MENU_BORDER.value());
        for (int i = 0; i < players.size(); i++) {
            var player = players.get(i);
            int y = top + i * SUGGESTION_HEIGHT;
            boolean hover = mouseX >= x && mouseX < right && mouseY >= y && mouseY < y + SUGGESTION_HEIGHT;
            graphics.fill(x, y, right, y + SUGGESTION_HEIGHT, hover || i == selectedSuggestion ? MENU_HOVER.value() : MENU.value());
            PlayerFaceExtractor.extractRenderState(graphics, player.getSkin(), x + 4, y + 3, 12);
            graphics.text(font, truncated(Component.literal(player.getProfile().name()), right - x - 26),
                    x + 21, y + 5, TEXT.value());
        }
    }

    private void openTrusted() {
        if (team == null || team.trustedPlayers() == null) return;
        var entries = new java.util.ArrayList<>(team.trustedPlayers());
        entries.addFirst(new QuestTeams.TrustedPlayer(null, ""));
        minecraft.setScreen(new QuestLinkPicker<>(this, tr("trust"), entries,
                entry -> entry.id() == null ? tr("trust_add") : tr("trust_remove", entry.name()),
                QuestTeams.TrustedPlayer::name, entry -> {
                    if (entry.id() == null) {
                        openTrustPicker();
                        return;
                    }
                    minecraft.setScreen(new QuestConfirmScreen(confirmed -> {
                        minecraft.setScreen(this);
                        if (confirmed) send(QuestNetwork.Action.TEAM_UNTRUST, entry.id().toString());
                    }, tr("trust"), tr("trust_remove_confirm", entry.name())));
                }, tr("player_name"), tr("trust_empty")));
    }

    private void openTrustPicker() {
        if (minecraft.getConnection() == null || team == null) return;
        var players = minecraft.getConnection().getOnlinePlayers().stream()
                .map(entry -> entry.getProfile().name())
                .filter(name -> team.members().stream().noneMatch(member -> member.name().equalsIgnoreCase(name)))
                .filter(name -> team.trustedPlayers().stream().noneMatch(member -> member.name().equalsIgnoreCase(name)))
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        minecraft.setScreen(new QuestLinkPicker<>(this, tr("trust_add"), players, Component::literal,
                name -> name.toLowerCase(java.util.Locale.ROOT), name -> send(QuestNetwork.Action.TEAM_TRUST, name),
                tr("player_name"), tr("trust_empty")));
    }

    private int teamColor() {
        return team.color() == null ? ACCENT.value() : 0xFF000000 | team.color();
    }

    boolean supportsBatchClaims() {
        return team != null && Boolean.TRUE.equals(team.batchClaims());
    }

    public void update() {
        if (!Objects.equals(team, journal.teamView())) {
            rebuildWidgets();
        }
    }

    public void notice(String key) {
        notice = tr("notice." + key);
        if (key.equals("invited")) {
            draft = "";
            rebuildWidgets();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawDialog(graphics, journal, left - 6, panelTop, right + 6, panelBottom, partialTick);
        graphics.text(font, truncated(title, right - left - 132), left + 5, panelTop + 10, ACCENT.value());
        graphics.fill(left, panelTop + 26, right, panelTop + 27, BORDER.value());
        graphics.fill(left, panelTop + 30, right, Math.max(listTop, listBottom), PANEL.value());

        if (team == null) {
            graphics.text(font, tr("loading"), left + 5, panelTop + 40, MUTED.value());
        } else if (team.name() == null) {
            graphics.text(font, tr("invitations"), left + 5, panelTop + 40, ACCENT.value());
            if (team.invitations().isEmpty()) {
                graphics.text(font, tr("no_invitations"), left + 5, listTop + 4, MUTED.value());
            }
        } else {
            int titleLeft = left + 5;
            if (team.icon() != null) {
                graphics.item(QuestScreen.iconStack(team.icon()), titleLeft, panelTop + 35);
                titleLeft += 19;
            }
            int titleRight = right - (team.canInvite() ? 112 : 5);
            graphics.text(font, truncated(tr("named", team.name()), Math.max(0, titleRight - titleLeft)),
                    titleLeft, panelTop + 40, teamColor());
            for (int index = offset; index < Math.min(offset + visibleRows, team.members().size()); index++) {
                QuestTeams.Member member = team.members().get(index);
                int y = listTop + (index - offset) * ROW_HEIGHT;
                graphics.fill(left + 5, y, right - 5, y + 18, LIST_ROW.value());
                Component name = member.owner() ? tr("owner", member.name()) : Component.literal(member.name());
                graphics.text(font, name, left + 11, y + 5, TEXT.value());
            }
        }
        if (notice != null) {
            graphics.text(font, truncated(notice, right - left - 10), left + 5, panelBottom - 11, MUTED.value());
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        drawSuggestions(graphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            var players = suggestions();
            if (!players.isEmpty()) {
                int top = suggestionTop(players.size());
                if (x >= inviteField.getX() && x < inviteField.getRight() && y >= top && y < inviteField.getY() - 2) {
                    fillInvitation(players.get(((int) y - top) / SUGGESTION_HEIGHT));
                    return true;
                }
            }
            if (inviteField != null) {
                suggestionsDismissed = !inviteField.isMouseOver(x, y);
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        var players = suggestions();
        if (!players.isEmpty()) {
            switch (keyCode) {
                case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_UP -> {
                    int step = keyCode == GLFW.GLFW_KEY_DOWN ? 1 : -1;
                    selectedSuggestion = selectedSuggestion < 0 ? (step > 0 ? 0 : players.size() - 1)
                            : Math.floorMod(selectedSuggestion + step, players.size());
                    return true;
                }
                case GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                    if (keyCode != GLFW.GLFW_KEY_TAB || !event.hasShiftDown()) {
                        fillInvitation(players.get(Mth.clamp(selectedSuggestion, 0, players.size() - 1)));
                        return true;
                    }
                }
                case GLFW.GLFW_KEY_ESCAPE -> {
                    suggestionsDismissed = true;
                    return true;
                }
            }
        }
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                && inviteField != null && inviteField.isFocused() && !draft.isBlank()) {
            send(QuestNetwork.Action.TEAM_INVITE, draft.strip());
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && x >= left && x < right && y >= listTop && y < listBottom && maxOffset() > 0) {
            scroll(vertical < 0 ? 1 : -1);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public void tick() {
        if (++refreshTicks >= 20) {
            refreshTicks = 0;
            QuestClient.send(QuestNetwork.Action.REFRESH, "", "");
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(journal);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void confirmLeave() {
        Component warning = tr(team.members().size() == 1 ? "disband_warning" : "leave_warning");
        minecraft.setScreen(new QuestConfirmScreen(confirmed -> {
            minecraft.setScreen(this);
            if (confirmed) {
                send(QuestNetwork.Action.TEAM_LEAVE, "");
            }
        }, tr("leave"), warning));
    }

    private void send(QuestNetwork.Action action, String value) {
        notice = null;
        QuestClient.send(action, value, "");
    }

    private void scroll(int step) {
        offset = Mth.clamp(offset + step, 0, maxOffset());
        rebuildWidgets();
    }

    private int maxOffset() {
        if (team == null) {
            return 0;
        }
        int size = team.name() == null ? team.invitations().size() : team.members().size();
        return Math.max(0, size - visibleRows);
    }

    private Component truncated(Component text, int limit) {
        if (font.width(text) <= limit) {
            return text;
        }
        return Component.literal(font.plainSubstrByWidth(text.getString(), limit - font.width("…")) + "…");
    }

    static Component tr(String key, Object... args) {
        return Component.translatable("screen.sc_qeusts.team." + key, args);
    }
}
