package org.unallocated.client.mixin.route;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.unallocated.client.route.Leak;

/** A line of the chat that comes from the program stutters. */
@Mixin(ChatComponent.class)
abstract class RouteLeakMixin {
    @ModifyExpressionValue(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
    private List<FormattedCharSequence> unallocated$leak(List<FormattedCharSequence> lines) { return lines.stream().map(Leak::line).toList(); }
}
