package org.unallocated.route;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.unallocated.UnallocatedMod;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.map.MineShape;
import org.unallocated.route.RouteState.Traveler;

/**
 * Everything that moves the player without their feet, and never behind a screen: the falls out of the textures, which go on in the damaged copy, and the
 * threads that take hold of somebody, carry them and let them go.
 */
final class Fall {
    /** Under the last block of the world, where there is nothing to see: here one world becomes the other. How long a slow computer is waited for. */
    private static final int UNDER = -84, PATIENCE = 200;
    /** Over the copied arena: high enough to see where all the threads go, and to see the ground come. Over the copied gallery: through the rock, as it went. */
    private static final int SKY = 60, ROCK = 34;
    private final Route route; private final RouteState state;
    private final Map<UUID, Drop> drops = new HashMap<>(); private final Map<UUID, Haul> hauls = new HashMap<>();
    private static final class Drop { int waited; boolean arrived, loose, rock, again; double speed; Vec3 at; }
    /** @param speed blocks a tick at most */
    private static final class Haul { final ArrayDeque<Vec3> way = new ArrayDeque<>(); double speed; int ticks, still; Vec3 last = Vec3.ZERO; Consumer<ServerPlayer> then; }
    Fall(Route route) { this.route = route; state = route.state; }

    // ------------------------------------------------------------------ down into the copy
    boolean on(ServerPlayer p) { return hauls.containsKey(p.getUUID()); }
    /** The floor is still there and no longer holds anybody: feet, knees and eyes go through it, and the world is seen from below. */
    void begin(ServerPlayer p, Traveler t) {
        if (t.falling > 0) return; t.falling = 1; Say.hush(p); clip(p, true); push(p, new Vec3(p.getKnownMovement().x * 0.5, -0.08, p.getKnownMovement().z * 0.5));
        Say.sound(p.level(), p.blockPosition(), UnallocatedContent.THROUGH, 1.8F, 1); Say.screen(p, "FOV", 16, 0.8); UnallocatedMod.LOGGER.info("UNALLOCATED out of the textures at {}", p.blockPosition().toShortString());
        route.music(p, "fall");
    }
    private static void clip(ServerPlayer p, boolean on) { org.unallocated.content.Clip.set(p, on); CompoundTag tag = new CompoundTag(); tag.putBoolean("on", on); Say.effect(p, "clip", tag, 0); }
    void tick(ServerPlayer p, Traveler t) {
        p.fallDistance = 0; Drop d = drops.get(p.getUUID());
        if (d == null) {
            // Slowly at first, so that it is seen: the eyes pass through the floor.
            if (++t.falling < 26) push(p, new Vec3(0, -0.06 - t.falling * 0.006, 0)); else if (t.falling % 10 == 0 && p.getKnownMovement().y > -0.3) push(p, new Vec3(0, -1, 0));
            if (p.getY() < UNDER || t.falling > 400) cross(p, t); return;
        }
        if (!d.loose) {
            // Nobody misses a moment of it: the fall waits until there is something on the screen to see.
            p.setDeltaMovement(Vec3.ZERO); if (!d.arrived && ++d.waited < PATIENCE) return;
            d.loose = true; p.setNoGravity(false); push(p, new Vec3(0, -d.speed, 0)); Say.cover(p, 0, 0, 1, 8); Say.sound(p.level(), p.blockPosition(), UnallocatedContent.GLITCH, 1.4F, 0.8F); UnallocatedMod.LOGGER.info("UNALLOCATED fall goes on after {} ticks", d.waited); return;
        }
        if (d.rock) {
            if (p.getY() > d.at.y + 5 && ++t.falling < 400) { push(p, new Vec3((d.at.x - p.getX()) * 0.1, -d.speed, (d.at.z - p.getZ()) * 0.1)); return; }
            // With the eyes still in the rock over the gallery, so that nothing is seen of it, and with room for a screen that is a moment behind: whole again, a step over the floor.
            d.rock = false; clip(p, false); p.teleportTo(p.level(), d.at.x, d.at.y + 1.2, d.at.z, Set.of(), p.getYRot(), p.getXRot(), true); return; // let go at rest: three ticks late it is still over the floor
        }
        Vec3 off = new Vec3(p.getX() - d.at.x, 0, p.getZ() - d.at.z); if (off.length() > 1.1 && p.getY() > d.at.y + 4) push(p, new Vec3(-off.x * 0.12, p.getDeltaMovement().y - 0.08, -off.z * 0.12));
        if (p.getY() < d.at.y - 6) p.teleportTo(p.level(), d.at.x, d.at.y + 1, d.at.z, Set.of(), p.getYRot(), p.getXRot(), true); // through a floor that should have been there
        if (!p.onGround() && ++t.falling < 400) return;
        t.falling = 0; drops.remove(p.getUUID()); state.setDirty(); Say.sound(p.level(), p.blockPosition(), UnallocatedContent.LAND, 1.6F, 1);
        ServerLevel level = p.level(); BlockState floor = level.getBlockState(p.getOnPos()); level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_BIG_FALL, SoundSource.PLAYERS, 1, 0.7F);
        if (!floor.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor), p.getX(), p.getY() + 0.1, p.getZ(), 60, 0.9, 0.05, 0.9, 0.15); Say.screen(p, "FOV", 14, -0.6);
        if (!d.again) route.landed(p, t);
    }
    /** Off the edge of the copy the same thing happens: nothing below, and out of the sky again, over firm ground. */
    void again(ServerPlayer p, Traveler t, Vec3 firm) {
        Drop d = new Drop(); d.at = firm; d.speed = 0.7; d.arrived = d.loose = d.again = true; drops.put(p.getUUID(), d); t.falling = 1; t.fallen0.clear();
        p.teleportTo(p.level(), firm.x, firm.y + 46, firm.z, Set.of(), p.getYRot(), p.getXRot(), true); push(p, new Vec3(0, -d.speed, 0)); Say.sound(p.level(), p.blockPosition(), UnallocatedContent.GLITCH, 1.4F, 0.7F); Say.screen(p, "FOV", 16, 0.8);
    }
    /** The screen of that player shows the other world. */
    void arrived(ServerPlayer p) { Drop d = drops.get(p.getUUID()); if (d != null) d.arrived = true; if (returned.remove(p.getUUID())) Say.cover(p, 0xFFFFFF, 0, 6, 70); }
    private final Set<UUID> returned = new java.util.HashSet<>();
    /** The copy has become the town again: the same spot, the same look, and it is the town. */
    void home(ServerPlayer p) {
        ServerLevel town = route.server.overworld(); double y = p.getY(); town.getChunk(p.blockPosition()); for (int i = 0; i < 30 && !town.noCollision(p, p.getBoundingBox().move(0, y - p.getY(), 0)); i++) y += 0.5;
        returned.add(p.getUUID()); CompoundTag tag = new CompoundTag(); tag.putString("to", town.dimension().identifier().toString()); Say.effect(p, "crossing", tag, 0); p.fallDistance = 0;
        p.teleport(new TeleportTransition(town, new Vec3(p.getX(), y, p.getZ()), Vec3.ZERO, p.getYRot(), p.getXRot(), Set.of(), TeleportTransition.DO_NOTHING));
        // Nobody digs in the mine any more: his dog has stopped waiting at its mouth and is the first to come.
        Vec3 by = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(5)); org.unallocated.map.Lived.dog(town, by.x, Bodies.ground(town, by.x, by.z, state.place("plaza").getY() + 1), by.z, p.getYRot() + 180);
    }
    void forget(ServerPlayer p) { clip(p, false); drops.remove(p.getUUID()); hauls.remove(p.getUUID()); release(p); p.setNoGravity(false); }

    /**
     * There is nothing down here, and a game puts whoever gets this far back where they were. It puts them back in the wrong world: the first time over the same
     * gallery, which is still the one place they know; afterwards over the arena, out of its sky.
     */
    private void cross(ServerPlayer p, Traveler t) {
        ServerLevel copy = route.pocket(); Drop d = new Drop(); BlockPos at; d.rock = state.visit == 1; d.speed = d.rock ? 0.9 : 0.7;
        if (d.rock) at = whole(copy, Math.clamp(Math.floorMod((int) Math.floor(p.getX()) - MineShape.START_X, MineShape.PERIOD), 4, MineShape.PERIOD - 2)); else at = state.place("arena");
        d.at = Vec3.atBottomCenterOf(at); drops.put(p.getUUID(), d); copy.getChunk(at);
        t.fell = true; t.crack = -1; if (state.visit > 1) t.dead = t.out = true; state.setDirty(); if (!d.rock) clip(p, false); Say.cover(p, 0, 3, 2 * PATIENCE, 1);
        CompoundTag tag = new CompoundTag(); tag.putString("to", copy.dimension().identifier().toString()); Say.effect(p, "crossing", tag, 0);
        p.setNoGravity(true); p.teleport(new TeleportTransition(copy, d.at.add(0, d.rock ? ROCK : SKY, 0), Vec3.ZERO, p.getYRot(), p.getXRot(), Set.of(), TeleportTransition.DO_NOTHING));
    }

    /** The nearest step of the copied gallery that still has its floor and nothing on it: what was copied has holes. */
    private static BlockPos whole(ServerLevel copy, int along) {
        for (int i = 0; i < MineShape.PERIOD * 2; i++) {
            int k = along + (i % 2 == 0 ? i / 2 : -(i + 1) / 2); if (k < 4 || k > MineShape.PERIOD - 2) continue; BlockPos at = MineShape.along(k); copy.getChunk(at); boolean free = true; for (int up = 0; up < 3; up++) free &= copy.getBlockState(at.above(up)).getCollisionShape(copy, at.above(up)).isEmpty();
            if (free && copy.getBlockState(at.below()).isCollisionShapeFullBlock(copy, at.below())) return at;
        }
        return MineShape.along(along);
    }

    // ------------------------------------------------------------------ carried
    static void push(ServerPlayer p, Vec3 how) { p.setDeltaMovement(how); p.connection.send(new ClientboundSetEntityMotionPacket(p.getId(), how)); }
    /** Along these points and then let go. A thread is seen to do it. */
    void haul(ServerPlayer p, List<Vec3> way, double speed, Consumer<ServerPlayer> then) {
        Haul h = new Haul(); h.way.addAll(way); h.speed = speed; h.then = then; hauls.put(p.getUUID(), h); p.setNoGravity(true); Say.sound(p.level(), p.blockPosition().above(6), UnallocatedContent.THREAD_VIBRATE, 2, 0.8F);
    }
    void hauling(ServerPlayer p) {
        Haul h = hauls.get(p.getUUID()); if (h == null) return; p.fallDistance = 0; h.ticks++; rope(p);
        Vec3 now = p.position(); h.still = now.distanceTo(h.last) < 0.05 ? h.still + 1 : 0; h.last = now;
        while (!h.way.isEmpty() && h.way.peek().distanceTo(now) < Math.max(0.7, h.speed)) h.way.poll();
        // Something is in the way and stays there: it is pulled past it.
        if (h.still > 14 && !h.way.isEmpty()) { Vec3 next = h.way.poll(); p.teleportTo(p.level(), next.x, next.y, next.z, Set.of(), p.getYRot(), p.getXRot(), false); h.still = 0; return; }
        if (h.way.isEmpty() || h.ticks > 400) { hauls.remove(p.getUUID()); p.setNoGravity(false); push(p, Vec3.ZERO); h.then.accept(p); if (!route.fight.holds(p) && !hauls.containsKey(p.getUUID())) release(p); return; }
        Vec3 to = h.way.peek().subtract(now); push(p, to.normalize().scale(Math.min(h.speed * Math.min(1, h.ticks / 8.0), to.length())));
    }
    private final Map<UUID, org.unallocated.content.ThreadEntity> ropes = new HashMap<>();
    /** The thread that has hold of them: down from the sky, or out of Reclaimer's hands when it is there to do it. */
    void rope(ServerPlayer p) {
        Vec3 end = route.fight.grip(p); if (end == null) end = Bodies.sky(p.getX(), p.getY(), p.getZ()); var rope = ropes.get(p.getUUID());
        if (rope == null || rope.isRemoved() || rope.level() != p.level()) { rope = Bodies.thread(p.level(), org.unallocated.content.ThreadEntity.TETHER, p.getX(), p.getY(), p.getZ(), end); if (rope == null) return; ropes.put(p.getUUID(), rope); }
        rope.snapTo(p.getX(), p.getY(), p.getZ(), 0, 0); rope.sky(end.x - p.getX(), end.y - p.getY(), end.z - p.getZ());
    }
    void release(ServerPlayer p) { var rope = ropes.remove(p.getUUID()); if (rope != null) rope.discard(); }
    /** The way somebody fell, to go back up by. */
    void remember(ServerPlayer p, Traveler t) {
        if (p.onGround()) { t.fallen0.clear(); return; } if (p.getDeltaMovement().y < 0.1 && route.time % 2 == 0) { t.fallen0.add(p.position()); if (t.fallen0.size() > 90) t.fallen0.removeFirst(); }
    }
    /** Out of the void by the way they fell into it, and over firm ground again. */
    void back(ServerPlayer p, Traveler t, Vec3 firm, double over, Consumer<ServerPlayer> then) {
        List<Vec3> way = new ArrayList<>(t.fallen0.reversed()); t.fallen0.clear(); Vec3 rim = way.isEmpty() ? p.position() : way.getLast(); double high = Math.max(firm.y, rim.y) + over;
        way.add(new Vec3(rim.x, high, rim.z)); way.add(new Vec3(firm.x, high, firm.z)); haul(p, way, 1.3, then);
    }
}
