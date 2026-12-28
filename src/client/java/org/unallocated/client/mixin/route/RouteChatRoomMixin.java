package org.unallocated.client.mixin.route;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.unallocated.client.route.RouteClient;

/** The lines of the chat end where the story's own texts begin. Older ones are still there, by scrolling. */
@Mixin(ChatComponent.class)
abstract class RouteChatRoomMixin {
    @ModifyReturnValue(method = "getHeight()I", at = @At("RETURN"))
    private int unallocated$room(int height) { return RouteClient.chatHeight(height); }
    @ModifyReturnValue(method = "getWidth()I", at = @At("RETURN"))
    private int unallocated$width(int width) { return RouteClient.chatWidth(width); }
}
