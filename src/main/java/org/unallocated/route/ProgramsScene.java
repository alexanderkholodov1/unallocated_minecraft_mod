package org.unallocated.route;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import org.unallocated.audio.AudioSounds;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.route.RouteState.Traveler;

/** The second visit: its programs can be switched off, itself among them, and something nobody listed switches it on again. */
final class ProgramsScene extends Scene {
    private static final int WAKES = 1200, SAVING = 60;
    ProgramsScene(Route route) { super(route); }

    private boolean off() { return state.off.contains(Console.PID); }
    @Override void tick(ServerPlayer p, Traveler t) {
        if (!off() || t.taken >= 0) return;
        if (t.pending <= 0) t.pending = WAKES / 2; // came back to a world left like this
        if (--t.pending == 40) { Say.line(p, "shell.unallocated.watchman.wakes", Say.RED); Say.sound(p.level(), p.blockPosition().above(12), UnallocatedContent.TERMINAL, 2, 0.5F); }
        if (t.pending > 1) return;
        t.pending = 0; state.off.remove(Console.PID); state.off.add(Console.DOOR); state.setDirty(); // the cabin opens whichever way this ended
        Showdown.speak(java.util.List.of(p), Say.RED, "shell.unallocated.watchman.who"); route.caught(p);
    }
    /** Switches one program off. */
    void kill(ServerPlayer p, int number) {
        if (state.off.contains(number)) { Say.line(p, "shell.unallocated.kill.already", Say.GREY); return; }
        if (number == Console.RETURN) { Say.line(p, "shell.unallocated.kill.used", Say.RED); return; }
        state.off.add(number); state.setDirty(); route.traveler(p).stepTicks = 0;
        Say.sound(p.level(), p.blockPosition().above(10), UnallocatedContent.THREAD_SNAP, 2.5F, 0.5F);
        if (number != Console.PID) {
            Say.line(p, "shell.unallocated.off", Say.WHITE, Console.name(number)); if (number == Console.DOOR) Say.line(p, "shell.unallocated.off.door", Say.GREY); return;
        }
        AudioSounds.stop(p); p.removeEffect(MobEffects.DARKNESS); route.traveler(p).pending = WAKES;
        route.learn(p, RouteState.OPTIONS); Say.line(p, "shell.unallocated.off.it", Say.YELLOW); options(p);
    }
    void options(ServerPlayer p) { Say.line(p, "shell.unallocated.help.limite", Say.WHITE); Say.line(p, "shell.unallocated.help.medir", Say.WHITE); }
    /** Any order, given while it is off, is being saved when the watchman switches it on. */
    boolean order(ServerPlayer p, String line) {
        if (!off() || !Console.isOrder(line)) return false;
        Say.line(p, "shell.unallocated.saving", Say.WHITE); Traveler t = route.traveler(p); t.pending = Math.min(t.pending, SAVING); return true;
    }
}
