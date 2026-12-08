package org.dseelis.sc_qeusts.client.integration;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.client.journal.TeamTerritoryAccessScreen;
import org.dseelis.sc_qeusts.client.journal.TeamTerritoryScreen;
import org.dseelis.sc_qeusts.network.TerritoryNetwork;

public final class TerritoryOverlay {
    public record Area(Identifier dimension, int x, int z) {}

    public interface Display {
        Area visibleArea();
        void update(TerritoryNetwork.View view);
        void clear();
    }

    private static volatile Display display;
    private static Area requested;
    private static int ticks;

    public static void register(Display integration) {
        display = integration;
    }

    public static void tick() {
        var overlay = display;
        if (overlay == null) return;
        var client = Minecraft.getInstance();
        if (client.player == null || client.getConnection() == null || !QuestClient.JOURNEYMAP_TERRITORY.get()) {
            clear();
            return;
        }
        if (client.screen instanceof TeamTerritoryScreen || client.screen instanceof TeamTerritoryAccessScreen) {
            clear();
            return;
        }
        ticks++;
        if (ticks % 10 != 0) return;
        Area area = overlay.visibleArea();
        if (area == null || !area.dimension().equals(client.player.level().dimension().identifier())) {
            clear();
            return;
        }
        if (!area.equals(requested) || ticks >= 60) {
            if (requested != null && !requested.dimension().equals(area.dimension())) overlay.clear();
            requested = area;
            ticks = 0;
            ClientPacketDistributor.sendToServer(new TerritoryNetwork.Request(TerritoryNetwork.Action.OVERLAY,
                    area.dimension(), area.x(), area.z(), ""));
        }
    }

    public static void receive(TerritoryNetwork.View view) {
        var overlay = display;
        if (overlay != null && QuestClient.JOURNEYMAP_TERRITORY.get()
                && new Area(view.dimension(), view.x(), view.z()).equals(requested)) {
            overlay.update(view);
        }
    }

    public static void clear() {
        var overlay = display;
        if (overlay != null && requested != null) overlay.clear();
        requested = null;
        ticks = 0;
    }
}
