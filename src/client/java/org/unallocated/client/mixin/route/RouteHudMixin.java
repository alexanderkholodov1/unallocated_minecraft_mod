package org.unallocated.client.mixin.route;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unallocated.client.route.RouteClient;

@Mixin(Hud.class)
abstract class RouteHudMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void unallocated$route(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) { RouteClient.overlay(graphics); }
}
