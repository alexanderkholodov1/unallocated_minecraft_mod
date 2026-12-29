package org.unallocated.client.mixin.interfacefx;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * With the GUI scale left on Auto, text on a large window came out too big. The scale is then held so that the screen is
 * at least 400 interface pixels high. A scale the player chose is left alone, and nothing is written to their options.
 */
@Mixin(Window.class)
abstract class GuiScaleMixin {
    @Inject(method = "calculateScale", at = @At("RETURN"), cancellable = true)
    private void unallocated$smaller(int chosen, boolean unicode, CallbackInfoReturnable<Integer> ci) {
        if (chosen != 0) return;
        int most = Math.max(2, ((Window) (Object) this).getHeight() / 400);
        if (unicode && most % 2 != 0) most++;
        if (ci.getReturnValueI() > most) ci.setReturnValue(most);
    }
}
