package org.unallocated.client.mixin.route;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unallocated.client.route.RouteClient;

/** The goal is what the player is typing for, so it stays on screen with the chat open, over the screen's shade. */
@Mixin(ChatScreen.class)
abstract class RouteChatScreenMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void unallocated$goal(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) { RouteClient.overChat(graphics); }
}
