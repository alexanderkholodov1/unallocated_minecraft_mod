package org.unallocated.mixin.route;

import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unallocated.route.Route;

/** Whatever a dead player types reaches the console, with or without a slash. Only the mod's own buttons pass. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class RouteChatMixin {
    @Shadow public ServerPlayer player;
    @Inject(method = "broadcastChatMessage", at = @At("HEAD"), cancellable = true)
    private void unallocated$chat(PlayerChatMessage message, CallbackInfo ci) { if (Route.chat(player, message.signedContent())) ci.cancel(); }
    @Inject(method = "performUnsignedChatCommand", at = @At("HEAD"), cancellable = true)
    private void unallocated$command(String command, CallbackInfo ci) { if (!command.startsWith("unallocated") && Route.dead(player) && Route.chat(player, command)) ci.cancel(); }
}
