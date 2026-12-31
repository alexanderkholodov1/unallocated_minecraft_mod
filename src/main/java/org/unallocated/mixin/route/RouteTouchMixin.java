package org.unallocated.mixin.route;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.unallocated.route.Route;

/** A hand on one of the story's bodies, whichever button it was. */
@Mixin(Player.class)
abstract class RouteTouchMixin {
    @Inject(method = "interactOn", at = @At("HEAD"), cancellable = true)
    private void unallocated$reach(Entity entity, InteractionHand hand, Vec3 where, CallbackInfoReturnable<InteractionResult> ci) {
        if ((Object) this instanceof ServerPlayer p && (hand != InteractionHand.MAIN_HAND ? entity.entityTags().contains(org.unallocated.route.Bodies.TAG) : Route.touch(p, entity))) ci.setReturnValue(InteractionResult.SUCCESS_SERVER);
    }
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void unallocated$hit(Entity entity, CallbackInfo ci) { if ((Object) this instanceof ServerPlayer p && Route.touch(p, entity)) ci.cancel(); }
}
