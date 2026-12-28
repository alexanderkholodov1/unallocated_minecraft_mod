package org.unallocated.client.mixin.route;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.unallocated.client.route.RouteClient;

/** Lying down to go back to the other side shows the dark, not the chat with its "Leave Bed" button. */
@Mixin(Gui.class)
abstract class RouteBedMixin {
    @WrapWithCondition(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;openScreen(Lnet/minecraft/client/gui/components/ChatComponent$ChatMethod;Lnet/minecraft/client/gui/screens/ChatScreen$ChatConstructor;)V"))
    private boolean unallocated$dark(ChatComponent chat, ChatComponent.ChatMethod method, ChatScreen.ChatConstructor<?> screen) { return !RouteClient.lying(); }
}
