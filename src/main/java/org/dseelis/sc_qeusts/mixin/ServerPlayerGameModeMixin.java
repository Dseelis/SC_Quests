package org.dseelis.sc_qeusts.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.dseelis.sc_qeusts.server.QuestTerritory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {
    @Redirect(method = "useItemOn", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/state/BlockState;useItemOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/ItemInteractionResult;"))
    private ItemInteractionResult scQuests$checkItemInteraction(BlockState state, ItemStack stack, Level level,
                                                               Player player, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && !QuestTerritory.canUse(serverPlayer, hit.getBlockPos())) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        return state.useItemOn(stack, level, player, hand, hit);
    }

    @Redirect(method = "useItemOn", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/state/BlockState;useWithoutItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult scQuests$checkInteraction(BlockState state, Level level, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && !QuestTerritory.canUse(serverPlayer, hit.getBlockPos())) {
            return InteractionResult.PASS;
        }
        return state.useWithoutItem(level, player, hit);
    }
}
