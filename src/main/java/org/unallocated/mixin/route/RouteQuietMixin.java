package org.unallocated.mixin.route;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.unallocated.route.Route;

/** No "Sweet dreams" in the middle of a horror story: vanilla advancements are not awarded inside it. */
@Mixin(PlayerAdvancements.class)
abstract class RouteQuietMixin {
    @Shadow private ServerPlayer player;
    @Inject(method = "award", at = @At("HEAD"), cancellable = true)
    private void unallocated$quiet(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> ci) {
        if (player.level() != null && Route.of(player.level().getServer()) != null) ci.setReturnValue(false);
    }
}
