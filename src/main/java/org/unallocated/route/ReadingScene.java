package org.unallocated.route;

import net.minecraft.server.level.ServerPlayer;
import org.unallocated.route.RouteState.Traveler;

/** The second visit: three files read in peace. With the last one it notices that somebody is reading and does nothing; what it does nothing about is the new commands. */
final class ReadingScene extends Scene {
    /** How long the new commands are on screen before it comes: long enough to see that they exist. */
    private static final int SEEN = 70;
    ReadingScene(Route route) { super(route); }

    @Override void tick(ServerPlayer p, Traveler t) {
        if (t.taken >= 0 || state.knows(RouteState.NOTICED) || !state.knows(RouteState.README, RouteState.STEPS, RouteState.LOG) || Say.busy(p) || t.pending-- > 0) return;
        t.pending = 0; route.learn(p, RouteState.NOTICED);
        Say.tell(p, Say.text("shell.unallocated.noticed", Say.LEAK), () -> { Say.sound(p.level(), p.blockPosition(), org.unallocated.content.UnallocatedContent.GLITCH, 1.2F, 0.6F); route.tremble(p); });
        Say.tell(p, "shell.unallocated.newer", Say.WHITE);
    }
    /** The list with two more lines in it, and then it is over. */
    void shown(ServerPlayer p) { route.later(SEEN, () -> route.caught(p)); }
}
