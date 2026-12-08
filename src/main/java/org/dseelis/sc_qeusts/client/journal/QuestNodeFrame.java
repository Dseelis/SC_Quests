package org.dseelis.sc_qeusts.client.journal;

import org.dseelis.sc_qeusts.Sc_qeusts;
import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.quest.QuestBook;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public final class QuestNodeFrame {
    private static final Map<QuestBook.Shape, ResourceLocation> STEAM_TEXTURES = Map.of(
            QuestBook.Shape.SQUARE, texture("square"),
            QuestBook.Shape.ROUNDED_SQUARE, texture("rsquare"),
            QuestBook.Shape.ROUND, texture("circle"),
            QuestBook.Shape.DIAMOND, texture("diamond"),
            QuestBook.Shape.HEXAGON, texture("hexagon"));

    private QuestNodeFrame() {}

    public static void draw(GuiGraphics graphics, int x, int y, int radius, QuestBook.Shape shape,
                     QuestBook.FrameStyle style, int outline, int fill, boolean locked) {
        boolean textured = style == QuestBook.FrameStyle.STEAM_CORE
                || style == QuestBook.FrameStyle.THEME && QuestClient.THEME.preset.get().canonical() == QuestTheme.Preset.GRUVEBOX;
        if (textured) {
            if (locked) graphics.setColor(0.65f, 0.65f, 0.65f, 1);
            boolean drawn = QuestTheme.drawTexture(graphics, STEAM_TEXTURES.get(shape),
                    x - radius, y - radius, 2 * radius + 1);
            if (locked) graphics.setColor(1, 1, 1, 1);
            if (drawn) return;
        }
        if (shape == QuestBook.Shape.SQUARE) {
            graphics.fill(x - radius, y - radius, x + radius + 1, y + radius + 1, outline);
            graphics.fill(x - radius + 1, y - radius + 1, x + radius, y + radius, fill);
            return;
        }
        for (int dy = -radius; dy <= radius; dy++) {
            int outer = halfWidth(shape, radius, dy);
            graphics.fill(x - outer, y + dy, x + outer + 1, y + dy + 1, outline);
            if (Math.abs(dy) < radius && outer > 1) {
                int inner = Math.min(outer - 1, Math.min(halfWidth(shape, radius, dy - 1), halfWidth(shape, radius, dy + 1)));
                graphics.fill(x - inner, y + dy, x + inner + 1, y + dy + 1, fill);
            }
        }
    }

    public static void highlight(GuiGraphics graphics, int x, int y, int radius, int color) {
        int minX = x - radius - 2;
        int minY = y - radius - 2;
        int maxX = x + radius + 2;
        int maxY = y + radius + 2;
        for (int side : new int[]{minY, maxY}) {
            graphics.fill(minX, side, minX + 5, side + 1, color);
            graphics.fill(maxX - 4, side, maxX + 1, side + 1, color);
        }
        for (int side : new int[]{minX, maxX}) {
            graphics.fill(side, minY + 1, side + 1, minY + 5, color);
            graphics.fill(side, maxY - 4, side + 1, maxY, color);
        }
    }

    private static int halfWidth(QuestBook.Shape shape, int radius, int dy) {
        int height = Math.abs(dy);
        return switch (shape) {
            case SQUARE -> radius;
            case ROUND -> (int) Math.sqrt(radius * radius - height * height);
            case DIAMOND -> radius - height;
            case HEXAGON -> radius - Math.max(0, 2 * height - radius);
            case ROUNDED_SQUARE -> {
                int corner = Math.max(2, radius / 3);
                int bend = Math.max(0, height - (radius - corner));
                yield radius - corner + (int) Math.sqrt(corner * corner - bend * bend);
            }
        };
    }

    private static ResourceLocation texture(String name) {
        return Sc_qeusts.id("textures/gui/quest_frames/" + name + ".png");
    }
}
