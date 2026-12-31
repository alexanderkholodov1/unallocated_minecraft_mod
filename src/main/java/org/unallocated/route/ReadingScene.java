package org.unallocated.route;

import net.minecraft.server.level.ServerPlayer;
import org.unallocated.route.RouteState.Traveler;

/** The first visit, dead: three files read in peace. Only then does it notice, and the next thing done brings it. */
final class ReadingScene extends Scene {
    /** Time to finish the last file, and what somebody who then does nothing is given. */
    private static final int AFTER = 240, PATIENCE = 900;
    ReadingScene(Route route) { super(route); }

    private boolean read() { return state.knows(RouteState.README, RouteState.ORDERS, RouteState.LOG); }
    @Override void tick(ServerPlayer p, Traveler t) {
        if (t.taken >= 0 || !read()) return;
        t.wait++;
        if (!state.knows(RouteState.NOTICED)) {
            if (t.wait < AFTER) return;
            t.wait = 0; route.learn(p, RouteState.NOTICED); Say.tell(p, Say.text("shell.unallocated.noticed", Say.LEAK, p.getGameProfile().name()), () -> { Say.sound(p.level(), p.blockPosition(), org.unallocated.content.UnallocatedContent.GLITCH, 1.4F, 0.6F); route.tremble(p); });
        } else if (t.wait > PATIENCE) route.caught(p);
    }
}
