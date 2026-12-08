package org.dseelis.sc_qeusts.mixin;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ServerLevel;
import org.dseelis.sc_qeusts.server.QuestTerritory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/LongSet;isEmpty()Z", remap = false))
    private boolean scQuests$hasNoForcedChunks(LongSet vanillaChunks) {
        return vanillaChunks.isEmpty() && !QuestTerritory.hasLoadedChunks((ServerLevel) (Object) this);
    }
}
