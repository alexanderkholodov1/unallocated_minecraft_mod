package org.unallocated.client.mixin.route;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unallocated.client.route.RouteClient;

/** The key press itself, so that a tap shorter than a tick also counts. */
@Mixin(KeyboardHandler.class)
abstract class RouteKeyMixin {
    @Inject(method = "keyPress", at = @At("HEAD"))
    private void unallocated$revive(long window, int action, KeyEvent event, CallbackInfo ci) { if (action == 1) RouteClient.key(event.key()); }
}
