package org.unallocated.mixin.route;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.unallocated.route.Books;
import org.unallocated.route.Route;

/** A book or a thing lying on a table: a right click picks it up, and nothing knocks it off. */
@Mixin(ItemFrame.class)
abstract class TableThingMixin {
    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void unallocated$pickUp(Player player, InteractionHand hand, Vec3 where, CallbackInfoReturnable<InteractionResult> ci) {
        ItemFrame frame = (ItemFrame) (Object) this;
        if (!(player instanceof ServerPlayer p) || !frame.entityTags().contains(Books.TABLE_TAG)) return;
        if (hand == InteractionHand.MAIN_HAND) Route.pickUp(p, frame);
        ci.setReturnValue(InteractionResult.SUCCESS_SERVER);
    }
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void unallocated$keep(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        ItemFrame frame = (ItemFrame) (Object) this;
        if (!frame.entityTags().contains(Books.TABLE_TAG)) return;
        // Hitting it is as good as reaching for it.
        if (source.getEntity() instanceof ServerPlayer p) Route.pickUp(p, frame);
        ci.setReturnValue(false);
    }
}
