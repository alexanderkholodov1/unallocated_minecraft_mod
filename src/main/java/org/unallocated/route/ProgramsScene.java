package org.unallocated.route;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import org.unallocated.audio.AudioSounds;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.route.RouteState.Traveler;

/**
 * The third and the last visit, at the console: its processes. On the third it can be switched off itself, for as long as it takes to read who made it, and then
 * something nobody has named switches it on again. On the last one that something has a name.
 */
final class ProgramsScene extends Scene {
    /** From the last line of the card to somebody starting it again. */
    private static final int AFTER = 100;
    ProgramsScene(Route route) { super(route); }

    private boolean off() { return state.off.contains(Console.PID); }
    @Override void tick(ServerPlayer p, Traveler t) {
        // Nothing is counted before the card has been opened: whoever takes an hour to find it has an hour.
        if (state.visit != 3 || !off() || t.taken >= 0 || !state.knows(RouteState.STUDIO)) return;
        if (t.pending <= 0) t.pending = AFTER; if (Say.busy(p)) return;
        if (--t.pending == 80) { Say.line(p, "shell.unallocated.watchman.sees", Say.LEAK); Say.sound(p.level(), p.blockPosition().above(12), UnallocatedContent.TERMINAL, 2, 0.5F); }
        if (t.pending == 30) { Say.line(p, "shell.unallocated.watchman.starts", Say.LEAK); Say.sound(p.level(), p.blockPosition().above(12), UnallocatedContent.TERMINAL, 2, 0.8F); }
        if (t.pending == 20) Say.sound(p.level(), p.blockPosition().above(6), UnallocatedContent.ON, 3, 1);
        if (t.pending > 1) return;
        t.pending = 0; state.off.remove(Console.PID); state.setDirty(); route.caught(p);
    }
    /** The card is on screen: the time a slow reader needs for all of it starts now. */
    void reading(ServerPlayer p, String... lines) { Traveler t = route.traveler(p); if (state.visit == 3 && off()) t.pending = Math.max(t.pending, ReadingTime.ticks(lines) + AFTER); }

    /** They have gone on to something else. */
    void read(ServerPlayer p) { Traveler t = route.traveler(p); if (off()) t.pending = Math.min(t.pending, AFTER); }

    void kill(ServerPlayer p, int number) {
        if (state.off.contains(number)) { Say.line(p, "shell.unallocated.kill.already", Say.GREY); return; }
        if (number == Console.WATCHMAN && state.visit < 4) { Say.line(p, "shell.unallocated.kill.denied", Say.GREY); return; }
        // Services that hang on others are stopped in order: first the one that is using it.
        if (number == Console.PID && !state.off.contains(Console.DOOR)) { Say.line(p, "shell.unallocated.kill.first", Say.GREY, Console.DOOR); return; }
        route.traveler(p).stepTicks = 0;
        if (number == Console.PID && state.visit > 3) { Say.line(p, "shell.unallocated.off", Say.WHITE, Console.name(number)); Say.sound(p.level(), p.blockPosition().above(6), UnallocatedContent.OFF, 2, 1.6F); Say.tell(p, Say.text("shell.unallocated.watchman.again", Say.LEAK), () -> Say.sound(p.level(), p.blockPosition().above(6), UnallocatedContent.ON, 2.5F, 1.2F)); return; }
        state.off.add(number); state.setDirty(); Say.line(p, "shell.unallocated.off", Say.WHITE, Console.name(number)); Say.sound(p.level(), p.blockPosition().above(10), UnallocatedContent.TERMINAL, 1.5F, 0.6F);
        if (number == Console.WATCHMAN) { route.later(50, () -> route.fight.begin(p)); return; }
        // The others stop what they are doing and look, longer each time.
        if (number != Console.PID) { route.stare = route.time + 40 + 50 * state.off.size(); if (number == Console.DOOR) Say.tell(p, "shell.unallocated.off.door", Say.GREY); return; }
        AudioSounds.stop(p); route.music(p, ""); Say.sound(p.level(), p.blockPosition().above(6), UnallocatedContent.OFF, 3, 1); p.removeEffect(MobEffects.DARKNESS); Say.screen(p, "GAMMA", 60, -0.4); Say.tell(p, "shell.unallocated.off.it", Say.WHITE);
    }
    /** All the words of a text, as they will be read. */
    static String plain(String key) { return Component.translatable(key).getString(); }
}
