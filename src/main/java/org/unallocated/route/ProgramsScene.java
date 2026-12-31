package org.unallocated.route;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import org.unallocated.audio.AudioSounds;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.route.RouteState.Traveler;

/** The second visit: its programs can be switched off, itself among them, and something nobody listed switches it on again. */
final class ProgramsScene extends Scene {
    private static final int WAKES = 1200, SAVING = 90;
    ProgramsScene(Route route) { super(route); }

    private boolean off() { return state.off.contains(Console.PID); }
    @Override void tick(ServerPlayer p, Traveler t) {
        if (!off() || t.taken >= 0) return;
        if (t.pending <= 0) t.pending = WAKES / 2; // came back to a world left like this
        if (--t.pending == 60) { Say.line(p, "shell.unallocated.watchman.wakes", Say.LEAK); Say.sound(p.level(), p.blockPosition().above(12), UnallocatedContent.TERMINAL, 2, 0.5F); }
        if (t.pending > 1) return;
        t.pending = 0; state.off.remove(Console.PID); state.off.add(Console.DOOR); state.setDirty(); // the cabin opens whichever way this ended
        Say.speak(p, "Reclaimer", "shell.unallocated.watchman.who", Say.LEAK); route.caught(p);
    }
    /** Switches one program off. */
    void kill(ServerPlayer p, int number) {
        if (state.off.contains(number)) { Say.line(p, "shell.unallocated.kill.already", Say.GREY); return; }
        if (number == Console.RETURN) { Say.line(p, "shell.unallocated.kill.used", Say.GREY); return; }
        state.off.add(number); state.setDirty(); route.traveler(p).stepTicks = 0;
        if (number != Console.PID) {
            Say.line(p, "shell.unallocated.off", Say.WHITE, Console.name(number)); Bodies.fall(p.level(), number); Say.sound(p.level(), p.blockPosition().above(10), UnallocatedContent.THREAD_SNAP, 2.5F, 0.5F);
            // The others stop what they are doing and look, longer each time.
            route.stare = route.time + 40 + 50 * state.off.size(); if (number == Console.DOOR) { Say.tell(p, "shell.unallocated.off.door", Say.GREY); route.town.openCabin(); } return;
        }
        AudioSounds.stop(p); route.music(p, ""); p.removeEffect(MobEffects.DARKNESS); route.traveler(p).pending = WAKES; Say.screen(p, "GAMMA", 60, -0.4);
        route.learn(p, RouteState.OPTIONS); Say.line(p, "shell.unallocated.off.it", Say.YELLOW); options(p);
    }
    void options(ServerPlayer p) { for (String order : new String[] {"limite", "medir"}) p.sendSystemMessage(Say.text("shell.unallocated.help." + order, Say.WHITE).append(Say.text("shell.unallocated.new", Say.YELLOW))); }
    /** Any order, given while it is off, is being saved when the watchman switches it on. */
    boolean order(ServerPlayer p, String line) {
        if (!off() || !Console.isOrder(line)) return false;
        Say.gap(p); Say.line(p, "shell.unallocated.saving", Say.WHITE); Traveler t = route.traveler(p); t.pending = Math.min(t.pending, SAVING); return true;
    }
    /** Her last minute is heard while it is read: a breath, steps, her heart, the blow, and it starts again. */
    void tape(ServerPlayer p) {
        int[] at = {0, 30, 80, 125, 180, 220, 285};
        for (int i = 0; i < at.length; i++) {
            int line = i; Runnable say = () -> {
                if (route.traveler(p).taken >= 0 || !p.isAlive()) return; Say.line(p, "shell.unallocated.tape." + line, line == 2 || line == 4 ? Say.LEAK : line == 0 || line == 6 ? Say.GREY : Say.WHITE); var here = p.blockPosition();
                switch (line) { case 1 -> Say.sound(p.level(), here.offset(3, 0, 0), UnallocatedContent.HEARTBEAT, 1, 1.2F); case 2, 4 -> Say.sound(p.level(), here.above(6), UnallocatedContent.RECLAIMER_CLICK, 1.6F, 0.6F);
                    case 3 -> { for (int k = 0; k < 6; k++) { int n = k; route.later(k * 6, () -> p.level().playSound(null, here.offset(-4 + n, 0, 3), SoundEvents.WOOD_STEP, SoundSource.PLAYERS, 1.2F, 1)); } Say.sound(p.level(), here, UnallocatedContent.HEARTBEAT, 1.2F, 1.5F); }
                    case 6 -> Say.sound(p.level(), here, UnallocatedContent.GLITCH, 1.5F, 0.6F); default -> { } }
                if (line == 5) route.later(34, () -> Say.sound(p.level(), here.offset(0, 0, -3), UnallocatedContent.THREAD_SNAP, 2, 0.4F)); if (line == 6) route.learn(p, RouteState.TAPE);
            };
            if (at[i] == 0) say.run(); else route.later(at[i], say);
        }
    }
}
