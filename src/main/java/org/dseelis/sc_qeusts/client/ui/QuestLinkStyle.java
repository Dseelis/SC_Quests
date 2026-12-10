package org.dseelis.sc_qeusts.client.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public final class QuestLinkStyle {
    private static final int ARROW_SPACING = 12;
    private static final int FLOW_SPACING = 36;
    private static final int FLOW_LENGTH = 8;

    public enum Style {
        LINE, ARROWS, FLOW;

        public Component label() {
            return Component.translatable("config.sc_qeusts.link_style." + name().toLowerCase(Locale.ROOT));
        }
    }

    private QuestLinkStyle() {}

    public static void draw(GuiGraphicsExtractor graphics, Style style, int x1, int y1, int x2, int y2, int color) {
        int middle = (x1 + x2) / 2;
        int first = Math.abs(middle - x1);
        int vertical = Math.abs(y2 - y1);
        int phase = style == Style.FLOW ? (int) Math.floorMod(System.nanoTime() / 22_000_000L, FLOW_SPACING) : 0;
        segment(graphics, style, false, y1, x1, middle, color, phase);
        segment(graphics, style, true, middle, y1, y2, color, phase - first);
        segment(graphics, style, false, y2, middle, x2, color, phase - first - vertical);
    }

    private static void segment(GuiGraphicsExtractor graphics, Style style, boolean vertical, int cross, int from, int to,
                                int color, int phase) {
        int limit = vertical ? graphics.guiHeight() : graphics.guiWidth();
        int across = vertical ? graphics.guiWidth() : graphics.guiHeight();
        if (cross < -2 || cross > across + 2) return;
        int sign = Integer.compare(to, from);
        int length = Math.abs(to - from);
        if (style == Style.LINE || style == Style.FLOW) {
            stroke(graphics, vertical, cross, from, to, color);
        }
        if (sign == 0 || style == Style.LINE) return;

        // Work only on the visible part, even for long links crossing the screen.
        int near = Math.max(0, sign > 0 ? -from - 9 : from - limit - 9);
        int far = Math.min(length, sign > 0 ? limit - from + 9 : from + 9);
        if (near > far) return;
        if (style == Style.ARROWS) {
            if (length < 5) {
                stroke(graphics, vertical, cross, from, to, color);
                return;
            }
            int origin = Math.min(ARROW_SPACING / 2, length - 1);
            int first = near + Math.floorMod(origin - near, ARROW_SPACING);
            for (int distance = first; distance <= far; distance += ARROW_SPACING) {
                int tip = from + sign * distance;
                stroke(graphics, vertical, cross, tip, tip, color);
                int arm = Math.min(2, distance);
                for (int step = 1; step <= arm; step++) {
                    int along = tip - sign * step;
                    stroke(graphics, vertical, cross - step, along, along, color);
                    stroke(graphics, vertical, cross + step, along, along, color);
                }
            }
        } else {
            int first = near - FLOW_LENGTH + Math.floorMod(phase - near + FLOW_LENGTH, FLOW_SPACING);
            int highlight = emphasize(color);
            for (int distance = first; distance <= far; distance += FLOW_SPACING) {
                int start = Math.max(0, distance);
                int end = Math.min(length, distance + FLOW_LENGTH - 1);
                if (start <= end) {
                    stroke(graphics, vertical, cross, from + sign * start, from + sign * end, highlight);
                }
            }
        }
    }

    private static void stroke(GuiGraphicsExtractor graphics, boolean vertical, int cross, int from, int to, int color) {
        int low = Math.min(from, to);
        int high = Math.max(from, to) + 1;
        if (vertical) graphics.fill(cross, low, cross + 1, high, color);
        else graphics.fill(low, cross, high, cross + 1, color);
    }

    private static int emphasize(int color) {
        int red = color >> 16 & 255;
        int green = color >> 8 & 255;
        int blue = color & 255;
        return 0xFF000000 | ((red + 255) / 2) << 16 | ((green + 255) / 2) << 8 | (blue + 255) / 2;
    }
}
