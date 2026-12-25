package org.unallocated.mixin.route;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.unallocated.route.Route;

/** Alive at the hub or dead where they fell: the choice on the death screen decides where the next body appears. */
@Mixin(ServerPlayer.class)
abstract class RouteRespawnMixin {
    @Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("HEAD"), cancellable = true)
    private void unallocated$where(boolean consume, TeleportTransition.PostTeleportTransition after, CallbackInfoReturnable<TeleportTransition> ci) {
        TeleportTransition to = Route.respawn((ServerPlayer) (Object) this); if (to != null) ci.setReturnValue(to);
    }
    /** Beds do not move the respawn point here, so they must not say they did. */
    @Inject(method = "setRespawnPosition", at = @At("HEAD"), cancellable = true)
    private void unallocated$bed(ServerPlayer.RespawnConfig config, boolean message, CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this; if (Route.of(self.level().getServer()) != null) ci.cancel();
    }
}
