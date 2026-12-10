package org.dseelis.sc_qeusts.client.editor;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import org.dseelis.sc_qeusts.client.ui.QuestButton;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;

import static org.dseelis.sc_qeusts.client.editor.QuestEditorScreen.tr;
import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestColorPicker extends QuestUiScreen {
    private final Screen parent;
    private final Consumer<String> apply;
    private final float[] hsv;
    private int cx;
    private int cy;
    private int radius;
    private int dragging;

    public QuestColorPicker(Screen parent, String hex, Consumer<String> apply) {
        super(tr("color_wheel"));
        this.parent = parent;
        this.apply = apply;
        int rgb = hex.matches("(?i)[0-9a-f]{6}") ? Integer.parseInt(hex, 16) : 0xFFFFFF;
        hsv = java.awt.Color.RGBtoHSB(rgb >> 16, rgb >> 8 & 255, rgb & 255, null);
    }

    @Override
    protected void init() {
        cx = width / 2 - 12;
        cy = height / 2 - 8;
        radius = Math.max(16, Math.min(52, (Math.min(width, height) - 55) / 2));
        int y = cy + radius + 11;
        addRenderableWidget(Button.builder(tr("back"), button -> onClose())
                .bounds(cx - 70, y, 68, 18).build(QuestButton::new));
        addRenderableWidget(Button.builder(tr("apply"), button -> {
            apply.accept("%06X".formatted(color(hsv[0], hsv[1], hsv[2]) & 0xFFFFFF));
            onClose();
        }).bounds(cx + 2, y, 68, 18).build(QuestButton::new));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawDialog(graphics, parent, cx - 81, cy - radius - 23, cx + 88, cy + radius + 35, partialTick);
        graphics.text(font, title, cx - 72, cy - radius - 16, ACCENT.value());
        for (int y = -radius; y < radius; y += 3) {
            for (int x = -radius; x < radius; x += 3) {
                double saturation = Math.hypot(x, y) / radius;
                if (saturation <= 1) graphics.fill(cx + x, cy + y, cx + x + 3, cy + y + 3,
                        color(hue(x, y), (float) saturation, 1));
            }
        }
        for (int y = 0; y < radius * 2; y++) {
            graphics.fill(cx + radius + 8, cy - radius + y, cx + radius + 20, cy - radius + y + 1,
                    color(hsv[0], hsv[1], 1 - y / (float) (2 * radius)));
        }
        int x = cx + (int) Math.round(Math.cos(hsv[0] * Math.TAU) * hsv[1] * radius);
        int y = cy + (int) Math.round(Math.sin(hsv[0] * Math.TAU) * hsv[1] * radius);
        graphics.outline(x - 3, y - 3, 7, 7, 0xFFFFFFFF);
        int valueY = cy - radius + Math.round((1 - hsv[2]) * (2 * radius - 1));
        graphics.outline(cx + radius + 7, valueY - 1, 14, 3, 0xFFFFFFFF);
        graphics.fill(cx + 52, cy - radius - 17, cx + 72, cy - radius - 6, color(hsv[0], hsv[1], hsv[2]));
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    private static int color(float hue, float saturation, float value) {
        return java.awt.Color.HSBtoRGB(hue, saturation, value);
    }

    private static float hue(double x, double y) {
        return (float) ((Math.atan2(y, x) / Math.TAU + 1) % 1);
    }

    private void pick(double x, double y) {
        if (dragging == 1) {
            hsv[0] = hue(x - cx, y - cy);
            hsv[1] = (float) Math.min(1, Math.hypot(x - cx, y - cy) / radius);
        } else {
            hsv[2] = (float) Math.clamp((cy + radius - y) / (2 * radius), 0, 1);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        if (button == 0) {
            if (Math.hypot(x - cx, y - cy) <= radius) dragging = 1;
            else if (x >= cx + radius + 7 && x <= cx + radius + 21 && Math.abs(y - cy) <= radius) dragging = 2;
            if (dragging != 0) {
                pick(x, y);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double x = event.x();
        double y = event.y();
        int button = event.button();
        if (button == 0 && dragging != 0) {
            pick(x, y);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        int button = event.button();
        if (button == 0 && dragging != 0) {
            dragging = 0;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
