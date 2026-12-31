package org.unallocated.client.mixin.interfacefx;

import java.util.Random;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The death screen is the ordinary one, with one button too many that looks like a fault: "I agree". It flickers in late
 * and does not sit straight. Respawn brings the player back to life; the odd button leaves them dead.
 */
@Mixin(DeathScreen.class)
abstract class InterfaceDeathPuppetMixin extends Screen {
    @Shadow @Final private LocalPlayer player;
    @Unique private Button unallocated$stay;
    @Unique private int unallocated$age;
    @Unique private final Random unallocated$random = new Random();

    protected InterfaceDeathPuppetMixin(Component title) { super(title); }

    @Unique private static boolean unallocated$session() {
        var act = org.unallocated.client.core.ClientSession.act();
        return act != org.unallocated.core.Act.CONTRACT && act != org.unallocated.core.Act.EPILOGUE;
    }

    @Inject(require = 0, method = "init()V", at = @At("TAIL"))
    private void interface$stayDead(CallbackInfo info) {
        if (!unallocated$session() || !org.unallocated.client.route.RouteClient.consent()) return;
        unallocated$age = 0;
        unallocated$stay = addRenderableWidget(Button.builder(Component.translatable("death.unallocated.glitch"), button -> {
                button.active = false;
                player.connection.sendCommand("unallocated puppet"); // the server brings the body back itself
            }).bounds(width / 2 - 100, height / 4 + 120, 200, 20).build());
        unallocated$stay.active = false;
        unallocated$stay.visible = false;
    }

    @Inject(require = 0, method = "tick()V", at = @At("TAIL"))
    private void interface$fault(CallbackInfo info) {
        if (unallocated$stay == null || !unallocated$session()) return;
        unallocated$age++;
        // It arrives late, stuttering in like a frame that did not load, and every so often it slips out of line.
        unallocated$stay.visible = unallocated$age >= 40 || unallocated$age >= 25 && unallocated$random.nextInt(3) != 0;
        unallocated$stay.active = unallocated$age >= 25;
        int slip = unallocated$age % 60 < 4 ? unallocated$random.nextInt(9) - 4 : 0;
        unallocated$stay.setPosition(width / 2 - 93 + slip, height / 4 + 122);
    }
}
