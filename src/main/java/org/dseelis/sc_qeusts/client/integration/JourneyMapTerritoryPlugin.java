package org.dseelis.sc_qeusts.client.integration;

import com.mojang.logging.LogUtils;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.display.Context;
import journeymap.api.v2.client.display.DisplayType;
import journeymap.api.v2.client.display.PolygonOverlay;
import journeymap.api.v2.client.model.ShapeProperties;
import journeymap.api.v2.client.util.PolygonHelper;
import journeymap.api.v2.common.JourneyMapPlugin;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import org.dseelis.sc_qeusts.Sc_qeusts;
import org.dseelis.sc_qeusts.client.journal.TerritoryLabels;
import org.dseelis.sc_qeusts.network.TerritoryNetwork;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;

import static org.dseelis.sc_qeusts.network.TerritoryNetwork.MAP_RADIUS;

@JourneyMapPlugin(apiVersion = "2.0.0")
public final class JourneyMapTerritoryPlugin implements IClientPlugin, TerritoryOverlay.Display {
    private static final Logger LOGGER = LogUtils.getLogger();
    private record Style(String team, boolean own, boolean forced, String label) {}
    private record Entry(Style style, PolygonOverlay polygon) {}

    private final Map<Long, Entry> drawn = new HashMap<>();
    private IClientAPI api;
    private Identifier dimension;

    @Override
    public void initialize(IClientAPI api) {
        this.api = api;
        TerritoryOverlay.register(this);
    }

    @Override
    public String getModId() { return Sc_qeusts.MODID; }

    @Override
    public TerritoryOverlay.Area visibleArea() {
        if (!api.playerAccepts(getModId(), DisplayType.Polygon)) return null;
        var state = api.getUIState(Context.UI.Fullscreen);
        if (state == null || !state.active) state = api.getUIState(Context.UI.Minimap);
        if (state == null || !state.active || state.dimension == null || state.mapCenter == null) return null;
        var center = ChunkPos.containing(state.mapCenter);
        return new TerritoryOverlay.Area(state.dimension.identifier(), center.x(), center.z());
    }

    @Override
    public void update(TerritoryNetwork.View view) {
        if (!view.limits().enabled()) {
            clear();
            return;
        }
        if (!view.dimension().equals(dimension)) {
            clear();
            dimension = view.dimension();
        }
        int minX = view.x() - MAP_RADIUS;
        int minZ = view.z() - MAP_RADIUS;
        var labels = new HashMap<Long, String>();
        for (var label : TerritoryLabels.collect(view.tiles(), minX, minZ, 2 * MAP_RADIUS + 1)) {
            labels.put(ChunkPos.pack(minX + label.column(), minZ + label.row()), label.team());
        }
        var updated = new HashMap<Long, Style>();
        for (var tile : view.tiles()) {
            long chunk = ChunkPos.pack(tile.x(), tile.z());
            updated.put(chunk, new Style(tile.team(), tile.team().equals(view.team()),
                    tile.forced() && view.limits().forceEnabled(), labels.get(chunk)));
        }
        drawn.entrySet().removeIf(entry -> {
            if (entry.getValue().style().equals(updated.get(entry.getKey()))) return false;
            api.remove(entry.getValue().polygon());
            return true;
        });
        updated.forEach((chunk, style) -> {
            if (!drawn.containsKey(chunk)) draw(ChunkPos.unpack(chunk), style);
        });
    }

    private void draw(ChunkPos pos, Style style) {
        int color = style.own() ? 0x50BCA4 : 0xC36567;
        var shape = new ShapeProperties().setFillColor(color).setFillOpacity(0.32f)
                .setStrokeColor(style.forced() ? 0xFFD26B : color).setStrokeOpacity(0.9f).setStrokeWidth(1f);
        var polygon = new PolygonOverlay(getModId(), ResourceKey.create(Registries.DIMENSION, dimension),
                shape, PolygonHelper.createChunkPolygon(pos.x(), 64, pos.z()));
        polygon.setActiveUIs(Context.UI.Fullscreen, Context.UI.Minimap);
        polygon.setLabel(style.label());
        polygon.setOverlayGroupName(Component.translatable("screen.sc_qeusts.territory.title").getString());
        polygon.setTitle(Component.translatable(style.forced() ? "screen.sc_qeusts.territory.forced_tile"
                : "screen.sc_qeusts.territory.claimed_tile", pos.x(), pos.z(), style.team()).getString());
        try {
            api.show(polygon);
            drawn.put(pos.pack(), new Entry(style, polygon));
        } catch (Exception exception) {
            LOGGER.debug("Could not display chunk {} in JourneyMap", pos, exception);
        }
    }

    @Override
    public void clear() {
        drawn.values().forEach(entry -> api.remove(entry.polygon()));
        drawn.clear();
        dimension = null;
    }
}
