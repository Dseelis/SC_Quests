package org.dseelis.sc_qeusts.client.journal;

import org.dseelis.sc_qeusts.client.ui.QuestText;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.quest.QuestBook;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

public final class QuestMapMarkers {
    private QuestMapMarkers() {}

    public static int radius(QuestBook.Marker marker, double zoom) {
        return Mth.clamp((int) Math.round(marker.size() * zoom / 2), 4, 180);
    }

    public static int textHeight(Font font, QuestBook.Marker marker, double zoom) {
        int lines = font.split(QuestText.parse(marker.value()), marker.size()).size();
        return Math.max(4, (int) Math.ceil(lines * font.lineHeight * zoom / 2));
    }

    public static void render(GuiGraphicsExtractor graphics, Font font, QuestBook.Marker marker, QuestBook.Quest linked,
                       int x, int y, double zoom, int linkColor, boolean locked) {
        int radius = radius(marker, zoom);
        int tint = 0xFF000000 | marker.tint();
        switch (marker.kind()) {
            case TEXT -> {
                var lines = font.split(QuestText.parse(marker.value()), marker.size());
                graphics.pose().pushMatrix();
                graphics.pose().translate(x, y);
                graphics.pose().scale((float) zoom, (float) zoom);
                int start = -(lines.size() * font.lineHeight) / 2;
                for (int i = 0; i < lines.size(); i++) {
                    var line = lines.get(i);
                    graphics.text(font, line, -font.width(line) / 2, start + i * font.lineHeight, tint, false);
                }
                graphics.pose().popMatrix();
            }
            case IMAGE -> {
                int size = radius * 2;
                QuestTheme.drawFittedTexture(graphics, Identifier.parse(marker.value()), x - radius, y - radius, size, tint);
            }
            case LINK -> {
                if (linked != null) {
                    QuestNodeFrame.draw(graphics, x, y, Math.max(9, radius), linked.rules().shape(), linked.rules().frameStyle(),
                            linkColor, locked ? QuestTheme.Color.NODE_LOCKED_BACKGROUND.value() : QuestTheme.Color.NODE_BACKGROUND.value(),
                            locked);
                    drawNodeIcon(graphics, linked.icon(), linked.iconSize(), x, y, radius, zoom);
                    graphics.centeredText(font, "↗", x + Math.max(9, radius) - 3, y - 7, tint);
                }
            }
        }
    }

    public static void drawNodeIcon(GuiGraphicsExtractor graphics, String icon, int iconSize, int x, int y, int radius, double zoom) {
        int size = iconSize == 0 ? Mth.clamp(radius * 2 - 12, 8, 56) : Mth.clamp((int) Math.round(iconSize * zoom), 1, 96);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(size / 16f, size / 16f);
        drawQuestIcon(graphics, icon, -8, -8);
        graphics.pose().popMatrix();
    }

    public static void drawQuestIcon(GuiGraphicsExtractor graphics, String icon, int x, int y) {
        if (!QuestBook.CHECKMARK_ICON.equals(icon)) {
            graphics.item(QuestScreen.iconStack(icon), x, y);
            return;
        }
        int color = QuestTheme.Color.BUTTON_TEXT.value();
        for (int step = 0; step < 4; step++) {
            graphics.fill(x + 2 + step, y + 7 + step, x + 4 + step, y + 9 + step, color);
        }
        for (int step = 0; step < 8; step++) {
            graphics.fill(x + 5 + step, y + 10 - step, x + 7 + step, y + 12 - step, color);
        }
    }

    public static final class NodeLabels {
        private final double zoom;
        private final List<Label> labels = new ArrayList<>();
        private final List<ScreenRectangle> occupied = new ArrayList<>();

        public NodeLabels(double zoom) {
            this.zoom = zoom;
        }

        public void add(Component text, int x, int y, int radius, int color, boolean selected) {
            if (zoom < 1) return;
            labels.add(new Label(text, x, y + radius + 5, color, selected));
            occupied.add(new ScreenRectangle(x - radius, y - radius, radius * 2 + 1, radius * 2 + 4));
        }

        public void draw(GuiGraphicsExtractor graphics, Font font, int percent) {
            if (labels.isEmpty()) return;
            float scale = percent / 100f;
            int width = Math.max(12, (int) (Math.min(120, 55 * zoom) / scale));
            int maxLines = zoom < 1.15 ? 1 : zoom < 1.6 ? 2 : 3;
            labels.sort((a, b) -> Boolean.compare(b.selected(), a.selected()));
            for (Label label : labels) {
                var lines = wrap(font, label.text(), width, maxLines);
                if (lines.isEmpty()) continue;
                var visual = Language.getInstance().getVisualOrder(lines);
                int widest = visual.stream().mapToInt(font::width).max().orElse(0);
                int screenWidth = (int) Math.ceil(widest * scale) + 4;
                int screenHeight = (int) Math.ceil(lines.size() * font.lineHeight * scale) + 2;
                var bounds = new ScreenRectangle(label.x() - screenWidth / 2, label.y() - 1, screenWidth, screenHeight);
                if (occupied.stream().anyMatch(bounds::overlaps)) continue;
                occupied.add(bounds);

                graphics.fill(bounds.left(), bounds.top(), bounds.right(), bounds.bottom(),
                        QuestTheme.Color.NODE_LABEL_BACKGROUND.value());
                graphics.pose().pushMatrix();
                graphics.pose().translate(label.x(), label.y());
                graphics.pose().scale(scale, scale);
                for (int i = 0; i < visual.size(); i++) {
                    var line = visual.get(i);
                    graphics.text(font, line, -font.width(line) / 2, i * font.lineHeight, label.color(), false);
                }
                graphics.pose().popMatrix();
            }
        }

        private static List<FormattedText> wrap(Font font, Component text, int width, int maxLines) {
            var splitter = font.getSplitter();
            var lines = splitter.splitLines(text, width, Style.EMPTY);
            if (lines.size() <= maxLines) return lines;
            var visible = new ArrayList<>(lines.subList(0, maxLines));
            FormattedText last = splitter.headByWidth(visible.getLast(), width - font.width("…"), Style.EMPTY);
            visible.set(maxLines - 1, FormattedText.composite(last, FormattedText.of("…")));
            return visible;
        }

        private record Label(Component text, int x, int y, int color, boolean selected) {}
    }
}
