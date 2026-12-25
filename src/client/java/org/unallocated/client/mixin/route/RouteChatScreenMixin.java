package org.unallocated.client.mixin.route;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unallocated.client.route.RouteClient;

/** An open chat reaches the top of the screen. The goal is what the player is typing for, so it goes over the old lines. */
@Mixin(ChatScreen.class)
abstract class RouteChatScreenMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void unallocated$goal(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) { RouteClient.overChat(graphics); }
}
