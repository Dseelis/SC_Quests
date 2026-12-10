package org.dseelis.sc_qeusts.client.journal;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.dseelis.sc_qeusts.network.QuestClientPackets;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.network.TerritoryNetwork;

import java.util.EnumMap;
import java.util.Map;

import static org.dseelis.sc_qeusts.client.journal.TeamTerritoryScreen.tr;
import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class TeamTerritoryAccessScreen extends QuestUiScreen {
    private final TeamTerritoryScreen parent;
    private final String team;
    private final Map<TerritoryNetwork.Permission, Button> controls = new EnumMap<>(TerritoryNetwork.Permission.class);
    private final Map<TerritoryNetwork.Permission, Button> locks = new EnumMap<>(TerritoryNetwork.Permission.class);
    private TerritoryNetwork.Access access;
    private Component feedback;
    private int ticks = 20;
    private int left;
    private int top;
    private int panelHeight;
    private int panel;

    public TeamTerritoryAccessScreen(TeamTerritoryScreen parent, String team) {
        super(tr("access"));
        this.parent = parent;
        this.team = team;
    }

    @Override
    protected void init() {
        panel = Math.min(width - 24, 320);
        left = (width - panel) / 2;
        panelHeight = 68 + TerritoryNetwork.Permission.values().length * 22;
        top = (height - panelHeight) / 2;
        controls.clear();
        locks.clear();
        addRenderableWidget(QuestButton.themed(Component.literal("×"), button -> onClose())
                .bounds(left + panel - 18, top + 5, 18, 18).tooltip(Tooltip.create(tr("close")))
                .build(builder -> new QuestButton(builder, QuestTheme.Icon.CLOSE, true)));
        for (var permission : TerritoryNetwork.Permission.values()) {
            int y = top + 40 + permission.ordinal() * 22;
            controls.put(permission, addRenderableWidget(QuestButton.themed(tr("permission_" + permission.key()), button -> {
                if (access != null) send(permission.ordinal(), (access.allowed() & permission.mask()) == 0, false);
            }).bounds(left, y, panel, 18).build(QuestButton::new)));
            locks.put(permission, addRenderableWidget(QuestButton.themed(tr("lock_permission"), button -> {
                if (access != null) send(permission.ordinal(), (access.teamLocks() & permission.mask()) == 0, true);
            }).bounds(left + panel - 99, y, 99, 18).build(QuestButton::new)));
        }
        updateButtons();
    }

    @Override
    public void tick() {
        if (++ticks >= 20) {
            ticks = 0;
            send(-1, false, false);
        }
    }

    private void send(int permission, boolean value, boolean lock) {
        if (minecraft.getConnection() != null) {
            QuestClientPackets.send(new TerritoryNetwork.AccessRequest(team, permission, value, lock));
        }
    }

    public void receive(TerritoryNetwork.Access access) {
        this.access = access;
        updateButtons();
    }

    public void receive(TerritoryNetwork.Notice notice) {
        feedback = tr("result." + notice.key());
    }

    private void updateButtons() {
        controls.forEach((permission, button) -> {
            boolean serverLocked = access != null && (access.locked() & permission.mask()) != 0;
            boolean teamLocked = access != null && (access.teamLocks() & permission.mask()) != 0;
            boolean allowed = access != null && (access.allowed() & permission.mask()) != 0;
            boolean operator = access != null && access.operator() && !access.team().isEmpty();
            Component label = tr("permission_" + permission.key());
            button.setWidth(operator ? panel - 103 : panel);
            button.setMessage(tr("permission_state", label, tr(allowed ? "allowed" : "denied")));
            button.setTooltip(Tooltip.create(serverLocked ? tr("locked") : teamLocked ? tr("operator_locked") : label));
            button.active = access != null && access.canManage() && !serverLocked && (operator || !teamLocked);
            var lock = locks.get(permission);
            lock.visible = operator;
            lock.active = operator && !serverLocked;
            lock.setMessage(tr(teamLocked ? "unlock_permission" : "lock_permission"));
            lock.setTooltip(Tooltip.create(serverLocked ? tr("locked") : lock.getMessage()));
        });
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float partialTick) {
        drawDialog(graphics, parent, left - 8, top, left + panel + 8, top + panelHeight, partialTick);
        graphics.drawString(font, QuestScreen.fitText(font, title, panel - 23), left, top + 9, ACCENT.value());
        Component info = access == null ? tr("loading") : access.team().isEmpty() ? tr("result.no_team")
                : tr("visitor_rules", access.team());
        graphics.drawString(font, QuestScreen.fitText(font, info, panel), left, top + 27, MUTED.value());
        if (feedback != null) graphics.drawString(font, QuestScreen.fitText(font, feedback, panel), left, top + panelHeight - 21, ACCENT.value());
        super.render(graphics, x, y, partialTick);
        finishDialog(graphics, x, y);
    }

    @Override
    public void onClose() { minecraft.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
