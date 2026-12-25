package org.unallocated.creature.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.unallocated.route.Bodies;

@Mixin(Entity.class)
abstract class CreatureSaveMixin {
    @Inject(method = "shouldBeSaved", at = @At("HEAD"), cancellable = true)
    private void unallocated$neverSaveCreature(CallbackInfoReturnable<Boolean> result) {
        if (((Entity) (Object) this).entityTags().contains(Bodies.TAG)) result.setReturnValue(false);
    }
}
