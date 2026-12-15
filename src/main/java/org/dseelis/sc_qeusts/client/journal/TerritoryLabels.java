package org.dseelis.sc_qeusts.client.journal;

import org.dseelis.sc_qeusts.network.TerritoryNetwork.Tile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class TerritoryLabels {
    public record Label(String team, int column, int row, int size) {}

    private TerritoryLabels() {}

    public static List<Label> collect(Iterable<Tile> tiles, int minX, int minZ, int cells) {
        var owners = new String[cells * cells];
        for (var tile : tiles) {
            int column = tile.x() - minX;
            int row = tile.z() - minZ;
            if (column >= 0 && column < cells && row >= 0 && row < cells && !tile.team().isBlank()) {
                owners[row * cells + column] = tile.team();
            }
        }
        var labels = new ArrayList<Label>();
        var region = new int[owners.length];
        for (int start = 0; start < owners.length; start++) {
            String team = owners[start];
            if (team == null) continue;
            int count = 0;
            count = visit(owners, region, count, start, team);
            int sumX = 0;
            int sumZ = 0;
            for (int head = 0; head < count; head++) {
                int cell = region[head];
                int column = cell % cells;
                int row = cell / cells;
                sumX += column;
                sumZ += row;
                if (column > 0) count = visit(owners, region, count, cell - 1, team);
                if (column < cells - 1) count = visit(owners, region, count, cell + 1, team);
                if (row > 0) count = visit(owners, region, count, cell - cells, team);
                if (row < cells - 1) count = visit(owners, region, count, cell + cells, team);
            }
            double centerX = sumX / (double) count;
            double centerZ = sumZ / (double) count;
            int anchor = start;
            double closest = Double.MAX_VALUE;
            for (int i = 0; i < count; i++) {
                int cell = region[i];
                double dx = cell % cells - centerX;
                double dz = cell / cells - centerZ;
                double distance = dx * dx + dz * dz;
                if (distance < closest) {
                    closest = distance;
                    anchor = cell;
                }
            }
            labels.add(new Label(team, anchor % cells, anchor / cells, count));
        }
        labels.sort(Comparator.comparingInt(Label::size).reversed());
        return labels;
    }

    private static int visit(String[] owners, int[] region, int count, int cell, String team) {
        if (!team.equals(owners[cell])) return count;
        owners[cell] = null;
        region[count] = cell;
        return count + 1;
    }
}
