package org.unallocated.client.mixin.route;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unallocated.client.ending.EndingClient;

/** The world is saved in the dark between the last scene and the typed ending, not over the title's landscape. */
@Mixin(GenericMessageScreen.class)
abstract class RouteSavingMixin extends Screen {
    @Unique private boolean unallocated$dark;
    protected RouteSavingMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void unallocated$quiet(CallbackInfo ci) {
        if (EndingClient.takeClosing()) unallocated$dark = true;
        if (unallocated$dark) clearWidgets();
    }
    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void unallocated$black(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (unallocated$dark) { graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xFF000000); ci.cancel(); }
    }
}
