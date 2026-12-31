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
                button.active = false; org.unallocated.client.route.RouteClient.agree();
                player.connection.sendCommand("unallocated puppet"); // the server brings the body back itself
            }).bounds(width / 2 - 100, height / 4 + 120, 200, 20).build());
        unallocated$stay.active = false;
        unallocated$stay.visible = false;
    }

    /** What the button leans on, and then what anybody would think of it. Once it has been pressed, it is missed. */
    @Inject(require = 0, method = "extractRenderState", at = @At("TAIL"))
    private void interface$why(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (!unallocated$session()) return; int middle = width / 2, y = height / 4 + 148;
        if (unallocated$stay == null) { if (org.unallocated.client.route.RouteClient.agreed()) graphics.centeredText(font, Component.translatable("death.unallocated.gone"), middle, y - 18, 0xFFA8A29A); return; }
        if (!unallocated$stay.visible) return;
        String leak = org.unallocated.client.route.Leak.text(Component.translatable("death.unallocated.still").getString(), Math.max(0, unallocated$age - 40) * 50L);
        // Over the red of a death nothing red can be read: it gets a dark ground of its own.
        var said = font.split(Component.literal(leak), Math.min(width - 40, 320)); var thought = unallocated$age > 90 ? font.split(Component.translatable("death.unallocated.remark"), Math.min(width - 40, 320)) : java.util.List.<net.minecraft.util.FormattedCharSequence>of();
        int wide = java.util.stream.Stream.concat(said.stream(), thought.stream()).mapToInt(font::width).max().orElse(0) / 2 + 6, tall = said.size() * 11 + (thought.isEmpty() ? 0 : thought.size() * 11 + 6);
        graphics.fill(middle - wide, y - 4, middle + wide, y + tall + 2, 0xD0080506);
        for (var line : said) { graphics.centeredText(font, line, middle, y, 0xFF000000 | org.unallocated.client.route.Leak.COLOR); y += 11; }
        for (var line : thought) { graphics.centeredText(font, line, middle, y + 6, 0xFFE8E4DA); y += 11; }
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
