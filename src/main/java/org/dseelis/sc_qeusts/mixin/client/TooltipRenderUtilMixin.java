package org.dseelis.sc_qeusts.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestUiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(TooltipRenderUtil.class)
abstract class TooltipRenderUtilMixin {
    @ModifyConstant(method = "renderTooltipBackground", constant = @Constant(intValue = 0xF0100010))
    private static int scQuests$tooltipBackground(int original) {
        return Minecraft.getInstance().screen instanceof QuestUiScreen ? QuestTheme.Color.TOOLTIP_BACKGROUND.value() : original;
    }

    @ModifyConstant(method = "renderTooltipBackground", constant = {
            @Constant(intValue = 0x505000FF), @Constant(intValue = 0x5028007F)
    })
    private static int scQuests$tooltipBorder(int original) {
        return Minecraft.getInstance().screen instanceof QuestUiScreen ? QuestTheme.Color.TOOLTIP_BORDER.value() : original;
    }
}
