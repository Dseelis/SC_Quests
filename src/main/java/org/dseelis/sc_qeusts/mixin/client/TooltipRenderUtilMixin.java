package org.dseelis.sc_qeusts.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TooltipRenderUtil.class)
abstract class TooltipRenderUtilMixin {
    @Inject(method = "extractTooltipBackground", at = @At("HEAD"), cancellable = true)
    private static void scQuests$extractTooltipBackground(GuiGraphicsExtractor graphics, int x, int y,
                                                           int width, int height, Identifier style, CallbackInfo ci) {
        if (Minecraft.getInstance().screen instanceof QuestUiScreen) {
            int left = x - TooltipRenderUtil.PADDING_LEFT;
            int top = y - TooltipRenderUtil.PADDING_TOP;
            int right = x + width + TooltipRenderUtil.PADDING_RIGHT;
            int bottom = y + height + TooltipRenderUtil.PADDING_BOTTOM;
            graphics.fill(left, top, right, bottom, QuestTheme.Color.TOOLTIP_BACKGROUND.value());
            graphics.outline(left, top, right - left, bottom - top, QuestTheme.Color.TOOLTIP_BORDER.value());
            ci.cancel();
        }
    }
}
