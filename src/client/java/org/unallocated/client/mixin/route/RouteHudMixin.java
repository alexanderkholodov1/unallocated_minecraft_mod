package org.unallocated.client.mixin.route;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unallocated.client.route.RouteClient;

@Mixin(Hud.class)
abstract class RouteHudMixin {
    @Shadow private int titleTime, titleFadeInTime, titleStayTime, titleFadeOutTime, overlayMessageTime;
    @Shadow private Component title, subtitle, overlayMessageString;

    // The story's titles and remarks last as long as their words take to read, never less than the game would give them.
    @Inject(method = "setTitle", at = @At("RETURN"))
    private void unallocated$titleTime(Component text, CallbackInfo ci) {
        if (!RouteClient.inSession()) return;
        int needed = RouteClient.readingTicks(200, title, subtitle);
        if (needed > titleStayTime) { titleStayTime = needed; titleTime = titleFadeInTime + titleStayTime + titleFadeOutTime; }
    }

    @Inject(method = "setOverlayMessage", at = @At("RETURN"))
    private void unallocated$remarkTime(Component text, boolean animate, CallbackInfo ci) {
        if (RouteClient.inSession()) overlayMessageTime = Math.max(overlayMessageTime, RouteClient.readingTicks(160, overlayMessageString));
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void unallocated$route(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) { RouteClient.overlay(graphics); }
}
