package org.unallocated.client.mixin.route;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.unallocated.content.Clip;

/** From inside a wall the game draws nothing of what is behind it, unless whoever looks may be there. */
@Mixin(Camera.class)
abstract class RouteClipViewMixin {
    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"))
    private boolean unallocated$see(boolean spectator) { return spectator || Clip.on(Minecraft.getInstance().player); }
}
