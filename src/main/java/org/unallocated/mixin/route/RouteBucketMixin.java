package org.unallocated.mixin.route;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.unallocated.route.Route;

/** Nor is water or lava taken or poured there. */
@Mixin(BucketItem.class)
abstract class RouteBucketMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void unallocated$pour(Level level, Player who, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
        if (who instanceof ServerPlayer player && Route.protectedAt(player, player.blockPosition())) ci.setReturnValue(InteractionResult.FAIL);
    }
}
