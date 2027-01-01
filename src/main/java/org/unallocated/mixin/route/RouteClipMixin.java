package org.unallocated.mixin.route;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.unallocated.content.Clip;

/** Each tick the game asks whether a player goes through everything, and whether they can be standing on it. Somebody out of the textures does and cannot. */
@Mixin(Player.class)
abstract class RouteClipMixin {
    @ModifyExpressionValue(method = "tick", at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isSpectator()Z", ordinal = 0), @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isSpectator()Z", ordinal = 1)})
    private boolean unallocated$through(boolean spectator) { return spectator || Clip.on((Player) (Object) this); }
}
