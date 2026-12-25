package org.unallocated.ending;

import java.util.List;
import net.minecraft.server.MinecraftServer;
import org.unallocated.UnallocatedMod;
import org.unallocated.core.CoreRuntime;

/** Saves the finished session and closes the server. The client tells the ending on its own screen. */
public final class EndingController {
    private EndingController() {}
    public static void close(MinecraftServer server, String ending) {
        var core = CoreRuntime.get(server); if (core.state().finished()) return;
        core.state().addFlag("ending." + ending); core.close();
        // Everything is on disk before the disconnect can tear the world down.
        server.saveEverything(false, true, true); UnallocatedMod.LOGGER.info("UNALLOCATED ending={}", ending);
        for (var player : List.copyOf(server.getPlayerList().getPlayers())) player.connection.disconnect(EndingText.reason());
        if (server.isDedicatedServer()) server.halt(false);
    }
}
