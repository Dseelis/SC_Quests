package org.dseelis.sc_qeusts.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.dseelis.sc_qeusts.client.QuestClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Minecraft.class)
abstract class MinecraftScreenMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen scQuests$returnFromRecipeViewer(Screen requested) {
        return QuestClient.opening(requested, ((Minecraft) (Object) this).screen);
    }
}
