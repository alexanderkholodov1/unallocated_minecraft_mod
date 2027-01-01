package org.unallocated.content;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.Entity;

/**
 * Who has fallen out of the textures: nothing in the world stops them, and they see it from inside and from below, as somebody does in any game whose floor
 * has failed. Kept on both sides, because each moves the player by itself; the server tells the client.
 */
public final class Clip {
    private static final Set<UUID> THROUGH = ConcurrentHashMap.newKeySet();
    private Clip() {}
    public static boolean on(Entity who) { return !THROUGH.isEmpty() && THROUGH.contains(who.getUUID()); }
    public static void set(Entity who, boolean on) { if (on) THROUGH.add(who.getUUID()); else THROUGH.remove(who.getUUID()); who.noPhysics = on; }
    public static void clear() { THROUGH.clear(); }
}
