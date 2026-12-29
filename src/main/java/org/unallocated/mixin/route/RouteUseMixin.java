package org.unallocated.mixin.route;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.unallocated.route.Route;

@Mixin(ServerPlayerGameMode.class)
abstract class RouteUseMixin {
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final protected ServerPlayer player;

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void unallocated$block(ServerPlayer p, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> ci) {
        if (hand == InteractionHand.MAIN_HAND) Route.used(p, hit.getBlockPos());
    }
    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void unallocated$keep(net.minecraft.core.BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
        if (!Route.protectedAt(player, pos)) return;
        player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("route.unallocated.protected")); ci.setReturnValue(false);
    }
}
