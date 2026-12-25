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
    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void unallocated$block(ServerPlayer p, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> ci) {
        if (hand == InteractionHand.MAIN_HAND) Route.used(p, hit.getBlockPos());
    }
    @Inject(method = "useItem", at = @At("HEAD"))
    private void unallocated$item(ServerPlayer p, Level level, ItemStack stack, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) { Route.compass(p, stack); }
}
