package org.dseelis.sc_qeusts.client.journal;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor.ABGR32;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import org.dseelis.sc_qeusts.network.QuestClientPackets;
import org.dseelis.sc_qeusts.client.editor.QuestEditorFields;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestConfirmScreen;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.network.TerritoryNetwork;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;
import static org.dseelis.sc_qeusts.network.TerritoryNetwork.*;

public final class TeamTerritoryScreen extends QuestUiScreen {
    private static final int MAP_TOP = 49;
    private static final int SAMPLES = 4;
    private final TeamScreen parent;
    private final Map<Long, Tile> claims = new HashMap<>();
    private final LinkedHashMap<Long, int[]> terrain = new LinkedHashMap<>();
    private View view;
    private ResourceLocation dimension;
    private ChunkPos selected;
    private ChunkPos selectionStart;
    private boolean selecting;
    private int centerX;
    private int centerZ;
    private int mapLeft;
    private int mapTop;
    private int cells;
    private int cellSize;
    private int zoom = 1;
    private int ticks = 10;
    private int feedbackTicks;
    private Component feedback;
    private boolean needsView = true;
    private boolean panning;
    private double offsetX;
    private double offsetY;
    private Button claim;
    private Button force;
    private Button transfer;
    private Button access;
    private List<TerritoryLabels.Label> labels;

    public TeamTerritoryScreen(TeamScreen parent) {
        super(tr("title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (minecraft.player != null && dimension == null) centerOnPlayer();
        layout();
        addRenderableWidget(QuestButton.themed(Component.literal("×"), button -> onClose())
                .bounds(width - 29, 9, 21, 18).tooltip(Tooltip.create(tr("close")))
                .build(builder -> new QuestButton(builder, QuestTheme.Icon.CLOSE, true)));
        addRenderableWidget(QuestButton.themed(tr("center"), button -> centerOnPlayer())
                .bounds(width - 134, 9, 101, 18)
                .build(builder -> new QuestButton(builder, Items.COMPASS.getDefaultInstance())));
        access = addRenderableWidget(QuestButton.themed(tr("access"), button -> openAccess())
                .bounds(width - 231, 9, 93, 18)
                .build(builder -> new QuestButton(builder, Items.SHIELD.getDefaultInstance())));
        int footer = height - 25;
        int buttonWidth = (width - 28) / 3;
        claim = addRenderableWidget(QuestButton.themed(tr("claim"), button -> {
            if (selectionArea() != null) claimSelection();
            else if (selected != null) change(selectedTile() == null ? Action.CLAIM : Action.RELEASE);
        }).bounds(8, footer, buttonWidth, 18).build(QuestButton::new));
        force = addRenderableWidget(QuestButton.themed(tr("force"), button -> {
            Tile tile = selectedTile();
            if (tile != null) change(tile.forced() ? Action.UNFORCE : Action.FORCE);
        }).bounds(12 + buttonWidth, footer, buttonWidth, 18).build(QuestButton::new));
        transfer = addRenderableWidget(QuestButton.themed(tr("transfer"), button -> openTransfer())
                .bounds(16 + 2 * buttonWidth, footer, buttonWidth, 18)
                .build(builder -> new QuestButton(builder, Items.LEAD.getDefaultInstance())));
        updateButtons();
    }

    private void layout() {
        int available = Math.max(12, Math.min(width - 16, height - MAP_TOP - 47));
        cellSize = Math.max(5, available / (2 * MAP_RADIUS + 1)) + zoom * 3;
        cells = Math.max(1, Math.min(MAP_RADIUS * 2 + 1, available / cellSize));
        if (cells % 2 == 0) cells--;
        labels = null;
        mapLeft = (width - cells * cellSize) / 2;
        mapTop = MAP_TOP + Math.max(0, (available - cells * cellSize) / 2);
    }

    private void centerOnPlayer() {
        if (minecraft.player == null) return;
        var player = minecraft.player;
        ResourceLocation current = player.level().dimension().location();
        if (!current.equals(dimension)) {
            dimension = current;
            view = null;
            terrain.clear();
            claims.clear();
            selected = null;
            selectionStart = null;
            selecting = false;
        }
        setCenter(player.chunkPosition().x, player.chunkPosition().z);
    }

    private void setCenter(int x, int z) {
        labels = null;
        centerX = Math.clamp(x, -MAX_CHUNK_COORDINATE, MAX_CHUNK_COORDINATE);
        centerZ = Math.clamp(z, -MAX_CHUNK_COORDINATE, MAX_CHUNK_COORDINATE);
        needsView = true;
    }

    private void send(Action action, int x, int z, String team) {
        if (dimension != null && minecraft.getConnection() != null) {
            QuestClientPackets.send(new Request(action, dimension, x, z, team));
        }
    }

    private void change(Action action) {
        if (selected == null) return;
        send(action, selected.x, selected.z, "");
        needsView = true;
    }

    @Override
    public void tick() {
        if (minecraft.player != null && !minecraft.player.level().dimension().location().equals(dimension)) centerOnPlayer();
        ticks++;
        if (feedbackTicks > 0 && --feedbackTicks == 0) feedback = null;
        if ((needsView && ticks >= 10) || ticks >= 20) {
            ticks = 0;
            needsView = false;
            send(Action.VIEW, centerX, centerZ, "");
        }
    }

    public void receive(View updated) {
        if (!updated.dimension().equals(dimension)) return;
        if (view == null || !view.tiles().equals(updated.tiles())) labels = null;
        view = updated;
        claims.clear();
        updated.tiles().forEach(tile -> claims.put(ChunkPos.asLong(tile.x(), tile.z()), tile));
        updateButtons();
    }

    public void receive(TerritoryNetwork.Notice notice) {
        feedback = tr("result." + notice.key());
        feedbackTicks = 60;
    }

    private boolean inView(ChunkPos pos) {
        return view != null && Math.abs(pos.x - view.x()) <= MAP_RADIUS && Math.abs(pos.z - view.z()) <= MAP_RADIUS;
    }

    private Tile selectedTile() {
        return selected == null ? null : claims.get(selected.toLong());
    }

    private void openAccess() {
        Tile tile = selectedTile();
        String team = view.operator() && tile != null ? tile.team() : view.team();
        minecraft.setScreen(new TeamTerritoryAccessScreen(this, team));
    }

    private void openTransfer() {
        if (view == null || !view.operator() || selected == null || selectedTile() == null) return;
        var position = selected;
        minecraft.setScreen(QuestEditorFields.singleText(this, tr("target_team"), "name", 24, name -> {
            send(Action.TRANSFER, position.x, position.z, name);
            needsView = true;
        }));
    }

    private ClaimArea selectionArea() {
        if (selectionStart == null || selected == null || selectionStart.equals(selected)) return null;
        return new ClaimArea(Math.min(selectionStart.x, selected.x), Math.min(selectionStart.z, selected.z),
                Math.max(selectionStart.x, selected.x), Math.max(selectionStart.z, selected.z));
    }

    private boolean canClaim(ChunkPos pos) {
        return minecraft.level != null && inView(pos) && !claims.containsKey(pos.toLong())
                && minecraft.level.getWorldBorder().isWithinBounds(pos);
    }

    private int availableIn(ClaimArea area) {
        int available = 0;
        for (int z = area.minZ(); z <= area.maxZ(); z++) {
            for (int x = area.minX(); x <= area.maxX(); x++) {
                if (canClaim(new ChunkPos(x, z))) available++;
            }
        }
        return available;
    }

    private void claimSelection() {
        var area = selectionArea();
        if (area == null || !area.valid() || dimension == null || view == null) return;
        var request = new BatchClaim(dimension, area, "");
        int available = availableIn(area);
        int total = (area.maxX() - area.minX() + 1) * (area.maxZ() - area.minZ() + 1);
        Component message = view.operator() ? tr("claim_selection_confirm_operator", available, total)
                : tr("claim_selection_confirm", available, total, view.claimed() + available, view.limits().claims());
        minecraft.setScreen(new QuestConfirmScreen(confirmed -> {
            minecraft.setScreen(this);
            if (confirmed && minecraft.getConnection() != null) {
                QuestClientPackets.send(request);
                needsView = true;
            }
        }, tr("claim_selection", available), message));
    }

    private void updateButtons() {
        if (claim == null) return;
        boolean enabled = view != null && view.limits().enabled();
        boolean operator = enabled && view.operator();
        boolean owner = enabled && view.owner();
        var tile = selectedTile();
        boolean hasTarget = selected != null && inView(selected);
        boolean canChange = hasTarget && (operator || owner && (tile == null || tile.team().equals(view.team())));
        transfer.visible = operator;
        transfer.active = operator && hasTarget && tile != null;
        access.active = enabled && (!view.team().isEmpty() || operator && tile != null);
        claim.active = canChange && (tile != null || !view.team().isEmpty());
        force.active = canChange && tile != null && (tile.forced() || view.limits().forceEnabled());
        claim.setMessage(tr(tile == null ? "claim" : "release"));
        var area = selectionArea();
        if (area != null) {
            boolean ready = enabled && area.valid() && inView(selectionStart) && inView(selected);
            int available = ready ? availableIn(area) : 0;
            boolean ownerHasRoom = owner && available <= view.limits().claims() - view.claimed();
            claim.active = available > 0 && (operator && !view.team().isEmpty() || ownerHasRoom);
            claim.setMessage(tr("claim_selection", available));
            force.active = false;
            transfer.active = false;
        }
        force.setMessage(tr(tile != null && tile.forced() ? "unforce" : "force"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        drawBackground(graphics);
        graphics.drawString(font, QuestScreen.fitText(font, title, Math.max(0, width - 245)), 8, 14, ACCENT.value());
        Component summary = view == null ? tr("loading") : !view.limits().enabled() ? tr("result.claims_disabled")
                : view.operator() ? tr("operator") : view.team().isEmpty() ? tr("no_team")
                : view.limits().forceEnabled()
                        ? tr("summary", view.claimed(), view.limits().claims(), view.forced(), view.limits().force())
                        : tr("summary_force_off", view.claimed(), view.limits().claims());
        if (view != null && view.limits().enabled() && !view.team().isEmpty()) {
            summary = tr("team_summary", view.team(), summary);
        }
        graphics.drawString(font, QuestScreen.fitText(font, summary, width - 16), 8, 34, TEXT.value());
        ChunkPos hovered = chunkAt(mouseX, mouseY);
        drawMap(graphics, hovered);
        ChunkPos inspected = hovered == null ? selected : hovered;
        Component hint = tr("controls");
        if (inspected != null) {
            Tile tile = claims.get(inspected.toLong());
            hint = tile == null ? tr("coordinates", inspected.x, inspected.z)
                    : tr(tile.forced() && view.limits().forceEnabled() ? "forced_tile" : "claimed_tile", inspected.x, inspected.z, tile.team());
        }
        graphics.drawString(font, QuestScreen.fitText(font, feedback == null ? hint : feedback, width - 16),
                8, height - 39, feedback == null ? MUTED.value() : ACCENT.value());
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @SuppressWarnings("deprecation")
    private void drawMap(GuiGraphics graphics, ChunkPos hovered) {
        if (minecraft.level == null || minecraft.player == null) return;
        ChunkPos player = minecraft.player.chunkPosition();
        ClaimArea area = selectionArea();
        graphics.drawManaged(() -> {
            int half = cells / 2;
            for (int row = 0; row < cells; row++) {
                for (int column = 0; column < cells; column++) {
                    var pos = new ChunkPos(centerX + column - half, centerZ + row - half);
                    int x = mapLeft + column * cellSize;
                    int y = mapTop + row * cellSize;
                    paintTerrain(graphics, pos, x, y);
                    Tile tile = claims.get(pos.toLong());
                    if (tile != null) {
                        boolean own = tile.team().equals(view.team());
                        graphics.fill(x, y, x + cellSize, y + cellSize, own ? 0x8050BCA4 : 0x80C36567);
                        if (tile.forced() && view.limits().forceEnabled()) graphics.fill(x + 1, y + 1, x + 4, y + 4, 0xFFFFD26B);
                    }
                    graphics.renderOutline(x, y, cellSize, cellSize, 0x70354042);
                    if (pos.equals(player)) {
                        int mid = cellSize / 2;
                        graphics.fill(x + mid - 1, y + mid - 1, x + mid + 2, y + mid + 2, 0xFFFFFFFF);
                    }
                    if (area != null && area.contains(pos.x, pos.z)) {
                        graphics.renderOutline(x, y, cellSize, cellSize, canClaim(pos) ? NODE_SELECTED.value() : MUTED.value());
                    }
                    if (pos.equals(selected) || pos.equals(hovered)) {
                        graphics.renderOutline(x, y, cellSize, cellSize, pos.equals(selected) ? NODE_SELECTED.value() : ACCENT.value());
                    }
                }
            }
        });
        drawTerritoryLabels(graphics);
    }

    private void drawTerritoryLabels(GuiGraphics graphics) {
        int edge = cells * cellSize;
        int maxWidth = Math.min(116, edge - 6);
        int labelHeight = font.lineHeight + 4;
        if (claims.isEmpty() || maxWidth < 12 || edge < labelHeight) return;
        if (labels == null) labels = TerritoryLabels.collect(claims.values(), centerX - cells / 2, centerZ - cells / 2, cells);
        var occupied = new ArrayList<ScreenRectangle>();
        for (var label : labels) {
            var name = QuestScreen.fitText(font, Component.literal(label.team()), maxWidth);
            int labelWidth = font.width(name) + 6;
            int x = Math.clamp(mapLeft + label.column() * cellSize + (cellSize - labelWidth) / 2,
                    mapLeft, mapLeft + edge - labelWidth);
            int y = Math.clamp(mapTop + label.row() * cellSize + (cellSize - labelHeight) / 2,
                    mapTop, mapTop + edge - labelHeight);
            var bounds = new ScreenRectangle(x, y, labelWidth, labelHeight);
            if (occupied.stream().anyMatch(bounds::overlaps)) continue;
            occupied.add(bounds);
            graphics.fill(bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), NODE_LABEL_BACKGROUND.value());
            graphics.drawString(font, name, x + 3, y + 2, TEXT.value());
        }
    }

    private void paintTerrain(GuiGraphics graphics, ChunkPos pos, int x, int y) {
        int[] colors = terrain.get(pos.toLong());
        if (colors == null) {
            var chunk = minecraft.level.getChunkSource().getChunk(pos.x, pos.z, ChunkStatus.FULL, false);
            if (chunk == null) {
                graphics.fill(x, y, x + cellSize, y + cellSize, MAP.value());
                return;
            }
            colors = new int[SAMPLES * SAMPLES];
            var cursor = new BlockPos.MutableBlockPos();
            for (int z = 0; z < SAMPLES; z++) {
                for (int column = 0; column < SAMPLES; column++) {
                    int bx = column * 4 + 2;
                    int bz = z * 4 + 2;
                    int by = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz);
                    cursor.set(pos.getMinBlockX() + bx, by, pos.getMinBlockZ() + bz);
                    var block = chunk.getBlockState(cursor);
                    var color = block.getMapColor(minecraft.level, cursor);
                    colors[z * SAMPLES + column] = color == MapColor.NONE ? MAP.value()
                            : argb(color.calculateRGBColor(MapColor.Brightness.NORMAL));
                }
            }
            if (terrain.size() >= 1024) terrain.pollFirstEntry();
            terrain.put(pos.toLong(), colors);
        }
        for (int z = 0; z < SAMPLES; z++) {
            for (int column = 0; column < SAMPLES; column++) {
                graphics.fill(x + column * cellSize / SAMPLES, y + z * cellSize / SAMPLES,
                        x + (column + 1) * cellSize / SAMPLES, y + (z + 1) * cellSize / SAMPLES,
                        colors[z * SAMPLES + column]);
            }
        }
    }

    private static int argb(int nativeMapColor) {
        return net.minecraft.util.FastColor.ARGB32.color(ABGR32.alpha(nativeMapColor),
                ABGR32.red(nativeMapColor), ABGR32.green(nativeMapColor), ABGR32.blue(nativeMapColor));
    }

    private ChunkPos chunkAt(double x, double y) {
        if (x < mapLeft || y < mapTop || x >= mapLeft + cells * cellSize || y >= mapTop + cells * cellSize) return null;
        return new ChunkPos(centerX + ((int) x - mapLeft) / cellSize - cells / 2,
                centerZ + ((int) y - mapTop) / cellSize - cells / 2);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        ChunkPos clicked = chunkAt(x, y);
        if (clicked != null && button == 0) {
            selected = clicked;
            selectionStart = clicked;
            selecting = parent.supportsBatchClaims();
            setFocused(null);
            updateButtons();
            return true;
        }
        if (clicked != null && (button == 1 || button == 2)) {
            panning = true;
            offsetX = 0;
            offsetY = 0;
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (selecting && button == 0) {
            var current = chunkAt(x, y);
            if (current != null && !current.equals(selected)) {
                selected = current;
                updateButtons();
            }
            return true;
        }
        if (!panning || button == 0) return super.mouseDragged(x, y, button, dx, dy);
        offsetX -= dx;
        offsetY -= dy;
        int chunksX = (int) (offsetX / cellSize);
        int chunksZ = (int) (offsetY / cellSize);
        offsetX -= chunksX * cellSize;
        offsetY -= chunksZ * cellSize;
        if (chunksX != 0 || chunksZ != 0) {
            setCenter(centerX + chunksX, centerZ + chunksZ);
            updateButtons();
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (selecting && button == 0) {
            selecting = false;
            return true;
        }
        if (panning && button != 0) {
            panning = false;
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (chunkAt(x, y) == null || vertical == 0) return super.mouseScrolled(x, y, horizontal, vertical);
        zoom = Math.clamp(zoom + (vertical > 0 ? 1 : -1), 0, 5);
        layout();
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() { minecraft.setScreen(parent); }

    static Component tr(String key, Object... args) {
        return Component.translatable("screen.sc_qeusts.territory." + key, args);
    }
}
