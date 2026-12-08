package org.dseelis.sc_qeusts.client.ui;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public final class QuestText {
    public static Component parse(String text) {
        MutableComponent result = Component.empty();
        Style style = Style.EMPTY;
        int start = 0;
        for (int i = 0; i + 1 < text.length(); i++) {
            char marker = text.charAt(i);
            if (marker != '&' && marker != '§') {
                continue;
            }
            if (marker == '&' && text.charAt(i + 1) == '&') {
                result.append(Component.literal(text.substring(start, i + 1)).setStyle(style));
                start = i + 2;
                i++;
                continue;
            }
            ChatFormatting formatting = ChatFormatting.getByCode(text.charAt(i + 1));
            if (formatting == null) {
                continue;
            }
            if (i > start) {
                result.append(Component.literal(text.substring(start, i)).setStyle(style));
            }
            style = formatting == ChatFormatting.RESET ? Style.EMPTY : style.applyLegacyFormat(formatting);
            start = i + 2;
            i++;
        }
        if (start < text.length()) {
            result.append(Component.literal(text.substring(start)).setStyle(style));
        }
        return result;
    }
}
