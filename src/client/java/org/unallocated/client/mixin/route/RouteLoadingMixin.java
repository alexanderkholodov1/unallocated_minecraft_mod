package org.unallocated.client.mixin.route;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unallocated.client.route.RouteClient;

/** Inside the story one world becomes another in the dark: no loading text, no bar, only the shaft. */
@Mixin(LevelLoadingScreen.class)
abstract class RouteLoadingMixin {
    @Inject(method = {"extractRenderState", "extractBackground"}, at = @At("HEAD"), cancellable = true)
    private void unallocated$dark(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!RouteClient.inSession()) return;
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), RouteClient.dark()); ci.cancel();
    }
}
