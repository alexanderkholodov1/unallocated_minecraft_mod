package org.unallocated.client.mixin.route;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.unallocated.client.route.RouteClient;

/** Chat lines of the story stay longer, because several arrive at once: twice as long, and those of the console a minute, time to read its longest file. */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$AlphaCalculator")
interface RouteChatFadeMixin {
    @ModifyConstant(method = "lambda$timeBased$0", constant = @Constant(doubleValue = 200.0))
    private static double unallocated$longer(double ticks) { return ticks * RouteClient.chatStay(); }
}
