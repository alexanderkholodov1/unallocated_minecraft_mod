package org.unallocated.client.mixin.route;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unallocated.client.route.ChatRoom;
import org.unallocated.client.route.RouteClient;

@Mixin(Hud.class)
abstract class RouteHudMixin {
    @Shadow private int titleTime, titleFadeInTime, titleStayTime, titleFadeOutTime, overlayMessageTime;
    @Shadow private Component title, subtitle, overlayMessageString;

    // The story's titles and remarks last as long as their words take to read, never less than the game would give them.
    @Inject(method = "setTitle", at = @At("RETURN"))
    private void unallocated$titleTime(Component text, CallbackInfo ci) {
        if (!RouteClient.inSession()) return;
        int needed = RouteClient.readingTicks(200, title, subtitle);
        if (needed > titleStayTime) { titleStayTime = needed; titleTime = titleFadeInTime + titleStayTime + titleFadeOutTime; }
    }

    @Inject(method = "setOverlayMessage", at = @At("RETURN"))
    private void unallocated$remarkTime(Component text, boolean animate, CallbackInfo ci) {
        if (RouteClient.inSession()) overlayMessageTime = Math.max(overlayMessageTime, RouteClient.readingTicks(160, overlayMessageString));
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void unallocated$route(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        // A title is 4 times the size of the text, over the middle of the screen; its second line is twice the size, under it.
        int middle = unallocated$titleY(), under = title == null || titleTime <= 0 ? 0 : subtitle == null || subtitle.getString().isEmpty() ? middle - 3 : middle + 29;
        RouteClient.overlay(graphics, Math.max(under, overlayMessageString == null || overlayMessageTime <= 0 ? 0 : unallocated$remarkY() + 7));
    }

    // On a small screen the panel reaches the middle: the title goes under it.
    @ModifyArg(method = "extractTitle", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2fStack;translate(FF)Lorg/joml/Matrix3x2f;"), index = 1)
    private float unallocated$title(float y) { return RouteClient.inSession() ? unallocated$titleY() : y; }
    @Unique private int unallocated$titleY() { return Math.max(net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2, RouteClient.panelBottom() + 43); }

    // The server's board has no place of its own on a narrow screen, and the console needs the whole width.
    @Inject(method = "extractScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void unallocated$board(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) { if (RouteClient.inSession() && ChatRoom.narrow(graphics.guiWidth())) ci.cancel(); }

    // A remark goes just under the middle of the screen: where the game puts it, it lies over the last chat lines.
    @ModifyArg(method = "extractOverlayMessage", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2fStack;translate(FF)Lorg/joml/Matrix3x2f;"), index = 1)
    private float unallocated$remark(float y) { return RouteClient.inSession() ? unallocated$remarkY() : y; }
    @Unique private int unallocated$remarkY() {
        // Dead, the lower half is the console's: a remark goes to the top so that no file is cut short.
        if (RouteClient.dead() && (title == null || titleTime <= 0)) return Math.max(RouteClient.panelBottom() + 10, 30);
        return title != null && titleTime > 0 ? unallocated$titleY() + 38 : Math.max(net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2 + 20, RouteClient.panelBottom() + 8);
    }
}
