package org.dseelis.sc_qeusts.quest;

import net.minecraft.network.chat.Component;

public final class QuestDataException extends IllegalArgumentException {
    private final Component detail;

    public QuestDataException(String key, Object... args) {
        this(Component.translatable("screen.sc_qeusts.error." + key, args));
    }

    private QuestDataException(Component detail) {
        super(detail.getString());
        this.detail = detail;
    }

    public static Component detail(Throwable error) {
        if (error instanceof QuestDataException questError) return questError.detail;
        if (error instanceof com.mojang.brigadier.exceptions.CommandSyntaxException syntax
                && syntax.getRawMessage() instanceof Component component) return component;
        return Component.translatable("screen.sc_qeusts.error.invalid_data");
    }
}
