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
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.unallocated.UnallocatedMod;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.map.MineShape;
import org.unallocated.route.RouteState.Traveler;

/**
 * Everything that moves the player without their feet, and never behind a screen: the falls into the copy, which go on on the other side of the dark, and the
 * threads that take hold of somebody, carry them and let them go.
 */
final class Fall {
    /** How far under the mouth of a shaft one world becomes the other, how long the dark takes to close, and the longest a slow computer is waited for. */
    private static final int DARK = 6, PATIENCE = 200;
    /** Over the roof of the copied cabin: high enough to see where all the threads go, and to see the roof come. */
    private static final int SKY = 46;
    private final Route route; private final RouteState state;
    private final Map<UUID, Drop> drops = new HashMap<>(); private final Map<UUID, Haul> hauls = new HashMap<>();
    private static final class Drop { int waited; boolean arrived, loose; double speed, side, front; Vec3 at; }
    /** @param speed blocks a tick at most */
    private static final class Haul { final ArrayDeque<Vec3> way = new ArrayDeque<>(); double speed; int ticks, still; Vec3 last = Vec3.ZERO; Consumer<ServerPlayer> then; }
    Fall(Route route) { this.route = route; state = route.state; }

    // ------------------------------------------------------------------ down into the copy
    boolean on(ServerPlayer p) { return hauls.containsKey(p.getUUID()); }
    /** The shaft is already dark; the last of the light goes, and the wind stays. */
    void begin(ServerPlayer p, Traveler t) {
        if (t.falling > 0) return; t.falling = 1; Say.hush(p); Say.cover(p, 0, DARK, 2 * PATIENCE, 1);
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(UnallocatedContent.WIND), SoundSource.PLAYERS, p.getX(), p.getY() + 1, p.getZ(), 0.5F, 0.8F, 0));
    }
    void tick(ServerPlayer p, Traveler t) {
        p.fallDistance = 0; Drop d = drops.get(p.getUUID());
        if (d == null) { if (++t.falling > DARK) cross(p, t); return; }
        if (!d.loose) {
            // Nobody misses a moment of it: the fall waits until there is something on the screen to see.
            p.setDeltaMovement(Vec3.ZERO); if (!d.arrived && ++d.waited < PATIENCE) return;
            d.loose = true; p.setNoGravity(false); push(p, new Vec3(0, -d.speed, 0)); Say.cover(p, 0, 0, 1, 8); UnallocatedMod.LOGGER.info("UNALLOCATED fall goes on after {} ticks", d.waited); return;
        }
        Vec3 off = new Vec3(p.getX() - d.at.x, 0, p.getZ() - d.at.z); if (off.length() > 1.1 && p.getY() > d.at.y + 4) push(p, new Vec3(-off.x * 0.12, p.getDeltaMovement().y - 0.08, -off.z * 0.12));
        if (p.getY() < d.at.y - 6) p.teleportTo(p.level(), d.at.x, d.at.y + 1, d.at.z, Set.of(), p.getYRot(), p.getXRot(), true); // through a floor that should have been there
        if (!p.onGround() && ++t.falling < 400) return;
        t.falling = 0; drops.remove(p.getUUID()); state.setDirty(); p.connection.send(new ClientboundStopSoundPacket(UnallocatedContent.WIND.location(), SoundSource.PLAYERS));
        ServerLevel level = p.level(); BlockState floor = level.getBlockState(p.getOnPos()); level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_BIG_FALL, SoundSource.PLAYERS, 1, 0.7F);
        if (!floor.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor), p.getX(), p.getY() + 0.1, p.getZ(), 60, 0.9, 0.05, 0.9, 0.15); Say.screen(p, "FOV", 14, -0.6);
        route.landed(p, t);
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
    void forget(ServerPlayer p) { drops.remove(p.getUUID()); hauls.remove(p.getUUID()); release(p); p.setNoGravity(false); }

    /** The same shaft goes on in the copy: over the same gallery, over the same camp, and, the third time, over its whole sky. */
    private void cross(ServerPlayer p, Traveler t) {
        ServerLevel copy = route.pocket(); Drop d = new Drop(); double x, z, top; d.speed = Math.clamp(-p.getDeltaMovement().y, 0.45, 0.8);
        if (state.visit == 1) {
            BlockPos hole = state.hole != null ? state.hole : MineShape.along(8); int u = hole.getX() - MineShape.START_X; BlockPos at = u < 4 ? MineShape.along(4) : hole;
            top = MineShape.START_Y + 20; shaft(copy, at, 2.9, MineShape.START_Y + 2, (int) top); x = at.getX() + 0.5; z = at.getZ() + 0.5;
            d.side = Math.clamp(MineShape.START_X + Math.floorMod((int) Math.floor(p.getX()) - MineShape.START_X, MineShape.PERIOD) - at.getX(), -1, 1); d.front = Math.clamp(p.getZ() - z, -1, 1);
        } else if (state.visit == 2) {
            BlockPos at = state.place("drift.shaft"); copy.getChunk(at); int roof = Math.min(at.getY() + 17, copy.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) - 1); top = roof; x = at.getX() + 1; z = at.getZ() + 1;
            well(copy, at, at.getY() + 2, roof, Blocks.STONE); d.side = d.front = 0;
        } else {
            BlockPos at = state.place("cabin.trap"); int roof = at.getY() + 2; for (int y = roof; y < at.getY() + 14; y++) for (int i = -1; i <= 2; i++) for (int j = -1; j <= 2; j++) if ((i + j + y) % 5 != 0 || i >= 0 && i < 2 && j >= 0 && j < 2) set(copy, at.offset(i, y - at.getY(), j), Blocks.AIR);
            top = at.getY() + 10 + SKY; x = at.getX() + 1; z = at.getZ() + 1; well(copy, at.atY((int) top - 9), (int) top - 9, (int) top, Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.BLACK));
        }
        d.at = new Vec3(x, state.visit == 1 ? MineShape.START_Y : state.place(state.visit == 2 ? "drift.shaft" : "cabin.trap").getY(), z); drops.put(p.getUUID(), d);
        t.fell = true; t.crack = -1; if (state.visit > 1) t.dead = t.out = true; state.setDirty();
        CompoundTag tag = new CompoundTag(); tag.putString("to", copy.dimension().identifier().toString()); Say.effect(p, "crossing", tag, 0);
        p.setNoGravity(true); p.teleport(new TeleportTransition(copy, new Vec3(x + d.side, top - 3, z + d.front), Vec3.ZERO, p.getYRot(), p.getXRot(), Set.of(), TeleportTransition.DO_NOTHING));
    }
    /** A round hole through whatever is over a gallery, walled where there was nothing. */
    private static void shaft(ServerLevel level, BlockPos at, double r, int from, int to) {
        for (int y = from; y <= to; y++) for (int i = -5; i <= 5; i++) for (int j = -5; j <= 5; j++) {
            double far = Math.hypot(i, j); BlockPos here = new BlockPos(at.getX() + i, y, at.getZ() + j);
            if (far < r && y < to) set(level, here, Blocks.AIR); else if (far < r + 1.6 && y > from + 2 && level.isEmptyBlock(here)) set(level, here, Blocks.STONE);
        }
    }
    /** The square shafts, two by two, from their north-west corner. */
    private static void well(ServerLevel level, BlockPos at, int from, int to, Block wall) {
        for (int y = from; y <= to; y++) for (int i = -1; i <= 2; i++) for (int j = -1; j <= 2; j++) {
            BlockPos here = new BlockPos(at.getX() + i, y, at.getZ() + j); boolean in = i >= 0 && i < 2 && j >= 0 && j < 2;
            if (in && y < to) set(level, here, Blocks.AIR); else if (level.isEmptyBlock(here) && (y > from + 1 || in)) set(level, here, wall);
        }
    }
    private static void set(ServerLevel level, BlockPos at, Block what) { level.setBlock(at, what.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }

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
