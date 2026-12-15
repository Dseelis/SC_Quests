package org.dseelis.sc_qeusts.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import org.dseelis.sc_qeusts.client.journal.QuestScreen;
import org.dseelis.sc_qeusts.client.journal.QuestMapMarkers;

import static org.dseelis.sc_qeusts.client.ui.QuestTheme.Color.*;

public final class QuestCompletionToast implements Toast {
    private static final int WIDTH = 188;
    private static final int HEIGHT = 32;
    private static final int DURATION_MS = 5000;

    private final Component title;
    private final String icon;

    public QuestCompletionToast(Component title, String icon) {
        this.title = title;
        this.icon = icon;
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public int height() {
        return HEIGHT;
    }

    @Override
    public Visibility render(GuiGraphics graphics, ToastComponent toasts, long time) {
        double duration = DURATION_MS * toasts.getNotificationDisplayTimeMultiplier();
        if (duration <= 0) return Visibility.HIDE;

        var font = toasts.getMinecraft().font;
        int completion = NODE_COMPLETED.value();
        int right = width() - 2;
        int bottom = height() - 2;
        graphics.fill(0, 0, right, bottom, NOTICE.value());
        graphics.renderOutline(0, 0, right, bottom, MENU_BORDER.value());
        graphics.fill(1, 1, 3, bottom - 1, completion);
        graphics.fill(7, 4, 29, 26, NODE_BACKGROUND.value());
        graphics.renderOutline(7, 4, 22, 22, MENU_BORDER.value());
        QuestMapMarkers.drawQuestIcon(graphics, icon, 10, 7);
        graphics.drawString(font, QuestScreen.fitText(font, QuestScreen.tr("completed_toast"), right - 42), 35, 5, completion, false);
        graphics.drawString(font, QuestScreen.fitText(font, title, right - 42), 35, 16, TEXT.value(), false);

        int bar = (int) Math.round((right - 4) * Math.clamp(1 - time / duration, 0, 1));
        if (bar > 0) graphics.fill(3, bottom - 2, 3 + bar, bottom - 1, completion);
        return time < duration ? Visibility.SHOW : Visibility.HIDE;
    }
}
