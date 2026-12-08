package org.dseelis.sc_qeusts.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.dseelis.sc_qeusts.server.QuestTerritory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(BlockItem.class)
abstract class BlockItemMixin {
    @Shadow
    protected abstract boolean placeBlock(BlockPlaceContext context, BlockState state);

    @Redirect(method = "place", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/BlockItem;placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean scQuests$checkPlacement(BlockItem item, BlockPlaceContext context, BlockState state) {
        if (context.getPlayer() instanceof ServerPlayer player) {
            var pos = context.getClickedPos();
            if (!QuestTerritory.canPlace(player, pos) || state.getBlock() instanceof BedBlock
                    && !QuestTerritory.canPlace(player, pos.relative(state.getValue(BedBlock.FACING)))) {
                return false;
            }
        }
        return placeBlock(context, state);
    }
}
