package org.unallocated.client.mixin.route;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.unallocated.client.route.RouteClient;

/** Chat lines of the story stay twice as long: several arrive at once and a slow reader is still on the first. */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$AlphaCalculator")
interface RouteChatFadeMixin {
    @ModifyConstant(method = "lambda$timeBased$0", constant = @Constant(doubleValue = 200.0))
    private static double unallocated$longer(double ticks) { return RouteClient.inSession() ? 2 * ticks : ticks; }
}
