package org.dseelis.sc_qeusts.client.journal;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FastColor.ABGR32;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestEditBox;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.dseelis.sc_qeusts.network.TerritoryNetwork;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;
import static org.dseelis.sc_qeusts.network.TerritoryNetwork.*;

public final class TeamTerritoryScreen extends QuestUiScreen {
    private static final int MAP_TOP = 49;
    private static final int SAMPLES = 4;
    private final TeamScreen parent;
    private final Map<Long, Tile> claims = new HashMap<>();
    private final LinkedHashMap<Long, int[]> terrain = new LinkedHashMap<>();
    private View view;
    private Identifier dimension;
    private ChunkPos selected;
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
    private EditBox targetTeam;
    private String target = "";

    public TeamTerritoryScreen(TeamScreen parent) {
        super(tr("title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (minecraft.player != null && dimension == null) centerOnPlayer();
        layout();
        addRenderableWidget(Button.builder(Component.literal("×"), button -> onClose())
                .bounds(width - 29, 9, 21, 18).tooltip(Tooltip.create(tr("close")))
                .build(builder -> new QuestButton(builder, QuestTheme.Icon.CLOSE, true)));
        addRenderableWidget(Button.builder(tr("center"), button -> centerOnPlayer())
                .bounds(width - 134, 9, 101, 18).build(QuestButton::new));
        access = addRenderableWidget(Button.builder(tr("access"), button -> openAccess())
                .bounds(width - 231, 9, 93, 18).build(QuestButton::new));
        int footer = height - 25;
        int buttonWidth = (width - 28) / 3;
        claim = addRenderableWidget(Button.builder(tr("claim"), button -> {
            if (selected != null) change(selectedTile() == null ? Action.CLAIM : Action.RELEASE);
        }).bounds(8, footer, buttonWidth, 18).build(QuestButton::new));
        force = addRenderableWidget(Button.builder(tr("force"), button -> {
            Tile tile = selectedTile();
            if (tile != null) change(tile.forced() ? Action.UNFORCE : Action.FORCE);
        }).bounds(12 + buttonWidth, footer, buttonWidth, 18).build(QuestButton::new));
        transfer = addRenderableWidget(Button.builder(tr("transfer"), button -> change(Action.TRANSFER))
                .bounds(16 + 2 * buttonWidth, footer, buttonWidth, 18).build(QuestButton::new));
        targetTeam = addRenderableWidget(new QuestEditBox(font, 8, height - 48, width - 16, 17, tr("target_team")));
        targetTeam.setMaxLength(24);
        targetTeam.setHint(tr("target_team"));
        targetTeam.setValue(target);
        targetTeam.setResponder(text -> {
            target = text;
            updateButtons();
        });
        updateButtons();
    }

    private void layout() {
        int available = Math.max(12, Math.min(width - 16, height - MAP_TOP - 68));
        cellSize = Math.max(5, available / (2 * MAP_RADIUS + 1)) + zoom * 3;
        cells = Math.max(1, Math.min(MAP_RADIUS * 2 + 1, available / cellSize));
        if (cells % 2 == 0) cells--;
        mapLeft = (width - cells * cellSize) / 2;
        mapTop = MAP_TOP + Math.max(0, (available - cells * cellSize) / 2);
    }

    private void centerOnPlayer() {
        if (minecraft.player == null) return;
        var player = minecraft.player;
        Identifier current = player.level().dimension().identifier();
        if (!current.equals(dimension)) {
            dimension = current;
            view = null;
            terrain.clear();
            claims.clear();
            selected = null;
        }
        setCenter(player.chunkPosition().x(), player.chunkPosition().z());
    }

    private void setCenter(int x, int z) {
        centerX = Math.clamp(x, -MAX_CHUNK_COORDINATE, MAX_CHUNK_COORDINATE);
        centerZ = Math.clamp(z, -MAX_CHUNK_COORDINATE, MAX_CHUNK_COORDINATE);
        needsView = true;
    }

    private void send(Action action, int x, int z, String team) {
        if (dimension != null && minecraft.getConnection() != null) {
            PacketDistributor.sendToServer(new Request(action, dimension, x, z, team));
        }
    }

    private void change(Action action) {
        if (selected == null) return;
        send(action, selected.x(), selected.z(), target);
        needsView = true;
    }

    @Override
    public void tick() {
        if (minecraft.player != null && !minecraft.player.level().dimension().identifier().equals(dimension)) centerOnPlayer();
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
        view = updated;
        claims.clear();
        updated.tiles().forEach(tile -> claims.put(ChunkPos.pack(tile.x(), tile.z()), tile));
        updateButtons();
    }

    public void receive(TerritoryNetwork.Notice notice) {
        feedback = tr("result." + notice.key());
        feedbackTicks = 60;
    }

    private boolean inView(ChunkPos pos) {
        return view != null && Math.abs(pos.x() - view.x()) <= MAP_RADIUS && Math.abs(pos.z() - view.z()) <= MAP_RADIUS;
    }

    private Tile selectedTile() {
        return selected == null ? null : claims.get(selected.pack());
    }

    private void openAccess() {
        Tile tile = selectedTile();
        String team = view.operator() && !target.isBlank() ? target.strip()
                : view.operator() && tile != null ? tile.team() : view.team();
        minecraft.setScreen(new TeamTerritoryAccessScreen(this, team));
    }

    private void updateButtons() {
        if (claim == null || targetTeam == null) return;
        boolean operator = view != null && view.operator();
        boolean owner = view != null && view.owner();
        var tile = selectedTile();
        boolean hasTarget = selected != null && inView(selected);
        boolean canChange = hasTarget && (operator || owner && (tile == null || tile.team().equals(view.team())));
        targetTeam.visible = operator;
        targetTeam.active = operator;
        if (!operator && getFocused() == targetTeam) setFocused(null);
        transfer.visible = operator;
        transfer.active = operator && view.limits().enabled() && hasTarget && tile != null && !target.isBlank();
        access.active = view != null && (!view.team().isEmpty() || operator && (!target.isBlank() || tile != null));
        claim.active = canChange && (tile != null || view.limits().enabled() && (!view.team().isEmpty() || operator && !target.isBlank()));
        force.active = canChange && tile != null && (tile.forced() || view.limits().forceEnabled());
        claim.setMessage(tr(tile == null ? "claim" : "release"));
        force.setMessage(tr(tile != null && tile.forced() ? "unforce" : "force"));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawBackground(graphics);
        graphics.text(font, QuestScreen.fitText(font, title, Math.max(0, width - 245)), 8, 14, ACCENT.value());
        Component summary = view == null ? tr("loading") : !view.limits().enabled() ? tr("result.claims_disabled")
                : view.operator() ? tr("operator") : view.team().isEmpty() ? tr("no_team")
                : view.limits().forceEnabled()
                        ? tr("summary", view.claimed(), view.limits().claims(), view.forced(), view.limits().force())
                        : tr("summary_force_off", view.claimed(), view.limits().claims());
        graphics.text(font, QuestScreen.fitText(font, summary, width - 16), 8, 34, TEXT.value());
        ChunkPos hovered = chunkAt(mouseX, mouseY);
        drawMap(graphics, hovered);
        ChunkPos inspected = hovered == null ? selected : hovered;
        Component hint = tr("controls");
        if (inspected != null) {
            Tile tile = claims.get(inspected.pack());
            hint = tile == null ? tr("coordinates", inspected.x(), inspected.z())
                    : tr(tile.forced() && view.limits().forceEnabled() ? "forced_tile" : "claimed_tile", inspected.x(), inspected.z(), tile.team());
        }
        graphics.text(font, QuestScreen.fitText(font, feedback == null ? hint : feedback, width - 16),
                8, height - 61, feedback == null ? MUTED.value() : ACCENT.value());
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @SuppressWarnings("deprecation")
    private void drawMap(GuiGraphicsExtractor graphics, ChunkPos hovered) {
        if (minecraft.level == null || minecraft.player == null) return;
        ChunkPos player = minecraft.player.chunkPosition();
        int half = cells / 2;
        for (int row = 0; row < cells; row++) {
            for (int column = 0; column < cells; column++) {
                var pos = new ChunkPos(centerX + column - half, centerZ + row - half);
                int x = mapLeft + column * cellSize;
                int y = mapTop + row * cellSize;
                paintTerrain(graphics, pos, x, y);
                Tile tile = claims.get(pos.pack());
                if (tile != null) {
                    boolean own = tile.team().equals(view.team());
                    graphics.fill(x, y, x + cellSize, y + cellSize, own ? 0x8050BCA4 : 0x80C36567);
                    if (tile.forced() && view.limits().forceEnabled()) graphics.fill(x + 1, y + 1, x + 4, y + 4, 0xFFFFD26B);
                }
                graphics.outline(x, y, cellSize, cellSize, 0x70354042);
                if (pos.equals(player)) {
                    int mid = cellSize / 2;
                    graphics.fill(x + mid - 1, y + mid - 1, x + mid + 2, y + mid + 2, 0xFFFFFFFF);
                }
                if (pos.equals(selected) || pos.equals(hovered)) {
                    graphics.outline(x, y, cellSize, cellSize, pos.equals(selected) ? NODE_SELECTED.value() : ACCENT.value());
                }
            }
        }
    }

    private void paintTerrain(GuiGraphicsExtractor graphics, ChunkPos pos, int x, int y) {
        int[] colors = terrain.get(pos.pack());
        if (colors == null) {
            var chunk = minecraft.level.getChunkSource().getChunk(pos.x(), pos.z(), ChunkStatus.FULL, false);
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
            terrain.put(pos.pack(), colors);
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
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        ChunkPos clicked = chunkAt(x, y);
        if (clicked != null && button == 0) {
            selected = clicked;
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
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        int button = event.button();
        if (!panning || button == 0) return super.mouseDragged(event, dx, dy);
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
    public boolean mouseReleased(MouseButtonEvent event) {
        int button = event.button();
        if (panning && button != 0) {
            panning = false;
            return true;
        }
        return super.mouseReleased(event);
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
