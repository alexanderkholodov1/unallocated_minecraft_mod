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

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void unallocated$block(ServerPlayer p, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> ci) {
        if (hand == InteractionHand.MAIN_HAND && Route.used(p, hit.getBlockPos())) ci.setReturnValue(InteractionResult.SUCCESS_SERVER);
    }
    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void unallocated$keep(net.minecraft.core.BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
        if (!Route.protectedAt(player, pos)) return;
        // The client has already taken it away on its side: the block, what hangs on it and what it says all go back.
        for (net.minecraft.core.BlockPos at : net.minecraft.core.BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(player.level(), at));
            var entity = player.level().getBlockEntity(at); if (entity != null && entity.getUpdatePacket() != null) player.connection.send(entity.getUpdatePacket());
        }
        player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("route.unallocated.protected")); ci.setReturnValue(false);
    }
}
