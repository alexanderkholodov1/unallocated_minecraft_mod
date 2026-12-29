package org.unallocated.client.mixin.smokewindow;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** On somebody's own computer the test plays in a window that is never shown (-PsmokeHidden). Test code only. */
@Mixin(Window.class)
abstract class HiddenWindowMixin {
    private static final long SDL_WINDOW_HIDDEN = 0x8L;
    @ModifyConstant(method = "createWindow", constant = @Constant(longValue = 8224L))
    private long unallocated$hidden(long flags) { return Boolean.getBoolean("unallocated.smoke.hidden") ? flags | SDL_WINDOW_HIDDEN : flags; }
    @Inject(method = "isFocused", at = @At("HEAD"), cancellable = true)
    private void unallocated$focused(CallbackInfoReturnable<Boolean> ci) { if (Boolean.getBoolean("unallocated.smoke.hidden")) ci.setReturnValue(true); }
}
