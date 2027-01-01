package org.unallocated.client.mixin.interfacefx;

import java.util.Random;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The death screen is the ordinary one. The first time the damaged copy kills, one more button tries to load in it: "I agree", the one from the agreement. It
 * comes in broken, holds for a moment, tears into strips and is gone. It never works, and nothing on screen says what it was.
 */
@Mixin(DeathScreen.class)
abstract class InterfaceDeathPuppetMixin extends Screen {
    /** Ticks: when its first frames show, when it is whole, when it begins to tear, and when nothing is left of it. */
    @Unique private static final int FIRST = 26, WHOLE = 44, TEARS = 74, GONE = 104;
    @Unique private Button unallocated$extra;
    @Unique private int unallocated$age;
    @Unique private final Random unallocated$random = new Random();

    protected InterfaceDeathPuppetMixin(Component title) { super(title); }

    @Inject(require = 0, method = "init()V", at = @At("TAIL"))
    private void interface$extra(CallbackInfo info) {
        unallocated$extra = null; if (!org.unallocated.client.route.RouteClient.inSession() || !org.unallocated.client.route.RouteClient.consent() || unallocated$age > GONE) return;
        unallocated$extra = addRenderableWidget(Button.builder(Component.translatable("death.unallocated.glitch"), button -> { }).bounds(width / 2 - 100, height / 4 + 120, 200, 20).build());
        unallocated$extra.active = false; unallocated$extra.visible = false;
    }
    @Inject(require = 0, method = "tick()V", at = @At("TAIL"))
    private void interface$fault(CallbackInfo info) {
        if (unallocated$extra == null) return; int age = ++unallocated$age;
        // Whole, it looks as if it could be pressed. It only looks so: nothing is listening.
        unallocated$extra.visible = age >= FIRST && age < GONE && (age >= WHOLE && age < TEARS || unallocated$random.nextInt(3) != 0);
        int slip = age < WHOLE || age >= TEARS ? unallocated$random.nextInt(13) - 6 : age % 11 < 2 ? 2 : 0; unallocated$extra.setPosition(width / 2 - 97 + slip, height / 4 + 120);
        unallocated$extra.setMessage(Component.literal(org.unallocated.client.route.Leak.text(Component.translatable("death.unallocated.glitch").getString(), age < WHOLE ? 200 : age < TEARS ? 100_000 : 250)));
        if (age == FIRST || age == TEARS) minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(org.unallocated.content.UnallocatedContent.GLITCH, age == FIRST ? 1.1F : 0.7F, 0.6F));
        if (age >= GONE) { removeWidget(unallocated$extra); unallocated$extra = null; }
    }
    /** What tears it: strips of it out of their place, in the two colours a broken picture leaves, and holes. */
    @Inject(require = 0, method = "extractRenderState", at = @At("TAIL"))
    private void interface$tear(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (unallocated$extra == null || !unallocated$extra.visible) return; int age = unallocated$age, x = unallocated$extra.getX(), y = unallocated$extra.getY(); if (age >= WHOLE && age < TEARS && age % 11 > 1) return;
        float torn = age < WHOLE ? 1 - (age - FIRST) / (float) (WHOLE - FIRST) : age < TEARS ? 0.15F : (age - TEARS) / (float) (GONE - TEARS);
        for (int row = 0; row < 10; row++) {
            if (unallocated$random.nextFloat() > torn * 0.9F + 0.1F) continue; int off = (int) ((unallocated$random.nextInt(61) - 30) * (0.3F + torn)), at = y + row * 2, from = x + unallocated$random.nextInt(140), wide = 20 + unallocated$random.nextInt(70);
            g.fill(from, at, from + wide, at + 2, 0xFF1A0406); g.fill(from + off, at, from + off + wide / 2, at + 2, unallocated$random.nextBoolean() ? 0xB0FF2030 : 0xB020E0FF); if (row % 3 == 0) g.fill(x + off, at, x + off + 200, at + 1, 0x60C8C8C8);
        }
    }
}
