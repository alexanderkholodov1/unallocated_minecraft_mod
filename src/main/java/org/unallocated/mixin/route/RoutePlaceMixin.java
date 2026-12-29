package org.unallocated.mixin.route;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.unallocated.route.Route;

/** Nothing is placed, tilled, stripped or set alight on the protected land, save a candle to mark the way. */
@Mixin(ItemStack.class)
abstract class RoutePlaceMixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void unallocated$use(UseOnContext context, CallbackInfoReturnable<InteractionResult> ci) {
        if (context.getPlayer() instanceof ServerPlayer player && Route.protectedAt(player, context.getClickedPos()))
            ci.setReturnValue(Route.candle(player, context.getClickedPos(), context.getClickedFace(), context.getItemInHand()) ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL);
    }
}
