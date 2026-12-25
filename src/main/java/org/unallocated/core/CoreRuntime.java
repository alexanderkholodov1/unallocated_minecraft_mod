package org.unallocated.core;

import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import org.unallocated.UnallocatedMod;
import org.unallocated.core.network.CoreNetworking;
import org.unallocated.debug.UnallocatedCommand;

/** Knows whether this world is an UNALLOCATED one and tells the client. The story itself lives in {@code route}. */
public final class CoreRuntime {
    private static final Map<MinecraftServer, CoreRuntime> SERVERS = new IdentityHashMap<>();
    private final MinecraftServer server; private final SessionState state; private final Features features = Features.load();

    private CoreRuntime(MinecraftServer server) { this.server = server; state = SessionState.get(server); }
    public static void initialize() {
        CoreNetworking.initialize(); UnallocatedCommand.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> SERVERS.put(server, new CoreRuntime(server)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { SERVERS.remove(server); CoreNetworking.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> { if (!server.getPlayerList().getPlayers().isEmpty()) get(server).state.tickClock(); });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> CoreNetworking.forget(handler.getPlayer()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var state = get(server).state; if (!state.armed()) return;
            if (!state.started()) { state.moveTo(Act.LOBBY); UnallocatedMod.LOGGER.info("UNALLOCATED session started"); }
            CoreNetworking.sync(handler.getPlayer(), state);
        });
    }
    public static CoreRuntime get(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("UNALLOCATED state requires the server thread");
        return SERVERS.computeIfAbsent(server, CoreRuntime::new);
    }
    public SessionState state() { return state; }
    public Features features() { return features; }
    /** Which part of the story is on, for the client. Never moves the story. */
    public void act(Act act) { if (state.active() && state.act() != act) { state.moveTo(act); CoreNetworking.sync(server, state); } }
    public void close() { state.moveTo(Act.EPILOGUE); state.finish(); CoreNetworking.sync(server, state); }
    /** Authoring only: from now on, joining this world starts the story. */
    public static void arm(MinecraftServer server) { SessionState.get(server).arm(); UnallocatedMod.LOGGER.info("UNALLOCATED session armed"); }
}
