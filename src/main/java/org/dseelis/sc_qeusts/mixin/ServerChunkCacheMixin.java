package org.dseelis.sc_qeusts.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.dseelis.sc_qeusts.server.QuestTerritory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
    @Shadow @Final ServerLevel level;

    @Redirect(method = "tickChunks", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ChunkMap;anyPlayerCloseEnoughForSpawning(Lnet/minecraft/world/level/ChunkPos;)Z"))
    private boolean scQuests$shouldTickClaim(ChunkMap chunks, ChunkPos pos) {
        return ((ChunkMapInvoker) chunks).scQuests$hasNearbyPlayer(pos) || QuestTerritory.isLoaded(level, pos);
    }
}
