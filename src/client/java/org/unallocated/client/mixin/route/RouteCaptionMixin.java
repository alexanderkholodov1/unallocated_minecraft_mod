package org.unallocated.client.mixin.route;

import net.minecraft.client.gui.components.SubtitleOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.unallocated.client.route.RouteClient;

/** The captions of sounds go down from the top right corner: at the bottom right they lie over the ends of the chat lines. */
@Mixin(SubtitleOverlay.class)
abstract class RouteCaptionMixin {
    @ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2fStack;translate(FF)Lorg/joml/Matrix3x2f;"), index = 1)
    private float unallocated$up(float y) { return RouteClient.captionY(y); }
}
