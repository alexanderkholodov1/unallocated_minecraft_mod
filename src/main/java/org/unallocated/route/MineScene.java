package org.unallocated.route;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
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
import org.unallocated.audio.AudioSounds;
import org.unallocated.bait.SpyglassBait;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.map.MineShape;
import org.unallocated.route.RouteState.Traveler;

/**
 * The mine: a stretch that repeats and says nothing about it, somebody digging in it, the floor that gives way, and the fall into the copy. On the second
 * visit the same rock has buried that way and opened the boarded drift.
 */
final class MineScene extends Scene {
    /** One turn of what was recorded of Kai: three strokes, his line, a cut. */
    static final int TURN = 132;
    /** Time to read the note he leaves after closing it, and what somebody who does not pick it up is given. */
    private static final int AFTER_NOTE = 30, NO_NOTE = 500;
    MineScene(Route route) { super(route); }

    /** Blocks walked into the repeating stretch, laps included. Turning round takes the laps off the way back, never off this. */
    static double along(ServerPlayer p, Traveler t) { return p.getX() - MineShape.START_X + t.wraps * MineShape.PERIOD; }

    @Override void tick(ServerPlayer p, Traveler t) {
        if (!t.mine && p.getY() < state.place("mine.mouth").getY() - 2 && state.place("mine.inside").closerToCenterThan(p.position(), 9)) { t.mine = true; route.read(p, t); SpyglassBait.clear(p, "mine"); state.setDirty(); }
        if (t.falling > 0) { falling(p, t); return; }
        if (into(p, "drift.shaft", 1.6, 7)) { if (!t.camp) { t.camp = true; Books.give(p, Books.programs()); } fall(p, t); return; }
        boolean here = route.inStretch(p, MineShape.START_X), near = route.inStretch(p, MineShape.START_X - 34);
        if (route.time % 20 == 0) bodies.carts(server.overworld(), route.anyIn(MineShape.START_X - 34));
        if (state.visit > 1) return;
        if (near && t.kai < 2) digging(p, t);
        if (!here) {
            t.crack = -1; if (t.wraps > 0 && t.kai < 2 && !t.leaving && p.getX() < MineShape.START_X - 3 && near) { t.leaving = true; Say.bar(p, "route.unallocated.loop.out"); }
            if (!near) t.leaving = false; return;
        }
        if (state.hole != null) {
            if (p.getY() < MineShape.START_Y - 1.5) { fall(p, t); return; }
            if (p.onGround() && route.time % 9 == 0) under(p); return;
        }
        repeat(p, t); kai(p, t);
        // It already knows the way: whoever comes back does not walk it round again.
        if (t.deaths > 0 && t.crack < 0 && p.onGround()) t.crack = 0;
        if (t.crack < 0) return;
        BlockPos under = p.blockPosition().below();
        if (t.crack % 4 == 0) { p.level().playSound(null, under, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.4F, 0.5F + t.crack * 0.02F); p.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), p.getX(), p.getY(), p.getZ(), 16, 0.8, 0.1, 0.8, 0.05); }
        if (++t.crack > 24) { breakFloor(p); t.crack = -1; }
    }

    // ------------------------------------------------------------------ the lap
    private void repeat(ServerPlayer p, Traveler t) {
        double before = along(p, t);
        // On: from the third copy to the same spot of the second. Back: from any copy to the same spot of the first, so that one turn is enough to leave.
        if (p.getX() >= MineShape.WRAP_X) shift(p, t, -1);
        else if (p.getX() > MineShape.START_X + MineShape.PERIOD + 2 && p.getKnownMovement().x < -0.02) { if (++t.trap > 24) { shift(p, t, -(int) ((p.getX() - MineShape.START_X) / MineShape.PERIOD)); t.trap = 0; } }
        else if (p.getKnownMovement().x > 0.02) t.trap = 0;
        if (!t.cart && before >= Loop.THIRD) { t.cart = true; Say.bar(p, "route.unallocated.loop.again"); }
    }
    private static void shift(ServerPlayer p, Traveler t, int copies) {
        if (copies == 0) return; t.wraps -= copies; p.teleportRelative(copies * MineShape.PERIOD, 0, 0); UnallocatedMod.LOGGER.info("UNALLOCATED mine lap={} shift={}", t.wraps, copies);
    }

    // ------------------------------------------------------------------ Kai
    private int beat() { return Math.floorMod(route.time, TURN); }
    /** Somebody digs further on, always behind the next bend, a little nearer to the ear with every lap. */
    private void digging(ServerPlayer p, Traveler t) {
        int beat = beat(); if (beat != 10 && beat != 24 && beat != 38) return;
        for (int copy = 0; copy < MineShape.COPIES; copy++) {
            BlockPos at = MineShape.kai(copy); boolean there = route.loop(p, t) == Loop.KAI; if (there ? !at.closerToCenterThan(p.position(), 21) && at.getX() < p.getX() : at.getX() < p.getX() + 6) continue;
            p.level().playSound(null, at.relative(net.minecraft.core.Direction.NORTH), SoundEvents.STONE_HIT, SoundSource.BLOCKS, 1.4F + Math.min(4, t.wraps) * 0.7F, 0.62F); return;
        }
    }
    private void kai(ServerPlayer p, Traveler t) {
        boolean there = t.kai < 2 && route.loop(p, t) == Loop.KAI; bodies.kais(server.overworld(), there, beat(), p);
        if (there) {
            int copy = Math.clamp(Math.round((p.getX() - MineShape.START_X - MineShape.KAI) / MineShape.PERIOD), 0, MineShape.COPIES - 1); if (!bodies.kaiIn(copy)) return;
            BlockPos at = MineShape.kai(copy); double far = Math.sqrt(at.distToCenterSqr(p.position()));
            if (t.kai == 0 && far < 13) { t.kai = 1; state.setDirty(); Say.bar(p, "route.unallocated.kai.met"); }
            if (far < 14 && beat() == 52 && !Say.busy(p)) { t.heard++; Say.speak(p, "Kai", t.heard < 3 ? "route.unallocated.kai" : "route.unallocated.kai.cut", Say.GREY); }
            if (beat() == 96 && far < 14) p.level().playSound(null, at, UnallocatedContent.GLITCH, SoundSource.HOSTILE, 0.8F, 0.8F);
            // Whoever stays to listen sees it break by itself.
            if (t.heard >= 3 && far < 8 && beat() == 78) touched(p, t);
            return;
        }
        if (t.kai < 2) return;
        t.gone++; if (t.note && !Say.busy(p)) t.noted++;
        if (t.crack < 0 && p.onGround() && (t.noted > AFTER_NOTE || t.gone > NO_NOTE)) t.crack = 0;
    }
    /** He screams, comes apart, and what the program knows of him is left on the floor. */
    void touched(ServerPlayer p, Traveler t) {
        if (t.kai >= 2) return;
        t.kai = 2; t.gone = 0; Say.hush(p); bodies.breakKais(server.overworld()); Say.scare(p); Say.sound(p.level(), p.blockPosition(), UnallocatedContent.SHRIEK, 1.2F, 0.9F); state.setDirty(); route.papers(server.getPlayerList().getPlayers());
        UnallocatedMod.LOGGER.info("UNALLOCATED mine Kai is gone, lap={}", t.wraps);
    }

    // ------------------------------------------------------------------ the floor
    /** The floor that broke keeps going under whoever is on it. */
    private void under(ServerPlayer p) {
        open(p.position().add(p.getKnownMovement().multiply(6, 0, 6))); p.level().playSound(null, p.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.6F, 0.5F);
    }
    /** In every copy of the stretch, so that it is still there whichever way anyone comes back. */
    private void open(Vec3 at) {
        int u = Math.floorMod((int) Math.floor(at.x) - MineShape.START_X, MineShape.PERIOD), z = (int) Math.floor(at.z); ServerLevel level = server.overworld(); if (state.hole == null) { state.hole = new BlockPos(MineShape.START_X + u, MineShape.START_Y, z); state.setDirty(); }
        for (int copy = 0; copy < MineShape.COPIES; copy++) for (int y = -14; y <= 1; y++) for (int x = -3; x <= 3; x++) for (int c = -3; c <= 3; c++) if (Math.hypot(x, c) < 2.9) level.setBlock(new BlockPos(MineShape.START_X + u + copy * MineShape.PERIOD + x, MineShape.START_Y + y, z + c), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
    private void breakFloor(ServerPlayer p) {
        open(p.position().add(p.getKnownMovement().multiply(6, 0, 6)));
        p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1, 0.5F); AudioSounds.play(p, "muffle", p.position()); UnallocatedMod.LOGGER.info("UNALLOCATED mine floor breaks at {}", state.hole.toShortString());
    }
    /** Whether somebody is inside a shaft of the living world, this far below its mouth. */
    private boolean into(ServerPlayer p, String shaft, double wide, int deep) {
        BlockPos at = state.places.get(shaft); return at != null && Math.abs(p.getX() - at.getX() - 1) < wide && Math.abs(p.getZ() - at.getZ() - 1) < wide && p.getY() < at.getY() - deep && p.getY() > at.getY() - 40;
    }
    boolean intoTrap(ServerPlayer p) { return into(p, "cabin.trap", 1.8, 6); }
    /** Everything goes black, and the ground comes. */
    void fall(ServerPlayer p, Traveler t) { t.falling = 1; Say.hush(p); Say.cover(p, 0, 5, 38, 40); }
    /** Nobody sees the bottom. Under the mine lies the same mine, whole: they come to on the floor they fell through. */
    void falling(ServerPlayer p, Traveler t) {
        p.fallDistance = 0; if (++t.falling < 14) return;
        t.falling = 0; t.fell = true; t.crack = -1; state.setDirty(); ServerLevel pocket = pocket();
        if (state.visit == 1) {
            double u = Math.floorMod((int) Math.floor(p.getX()) - MineShape.START_X, MineShape.PERIOD); BlockPos floor = MineShape.along(Math.max(u, 4)); for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) pocket.getChunk((floor.getX() >> 4) + i, (floor.getZ() >> 4) + j);
            p.teleport(new TeleportTransition(pocket, Vec3.atBottomCenterOf(floor), Vec3.ZERO, p.getYRot(), 25, Set.of(), TeleportTransition.DO_NOTHING));
        }
        route.landed(p, t); p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_BIG_FALL, SoundSource.PLAYERS, 1, 0.7F);
    }

    // ------------------------------------------------------------------ the second visit
    /** The floor that gave way brought down the way it was on, and the boards of the drift with it. */
    void collapse() {
        if (state.opened) return; state.opened = true; state.setDirty(); ServerLevel level = server.overworld(); BlockPos buried = place("mine.buried"), boards = place("drift.boards");
        for (BlockPos at : BlockPos.betweenClosed(buried.offset(-5, -2, -5), buried.offset(5, 6, 5))) {
            BlockState now = level.getBlockState(at); if (now.isSolidRender() || Math.sqrt(at.distSqr(buried)) > 5.4) continue; int pick = Math.floorMod(at.getX() * 31 + at.getY() * 17 + at.getZ() * 7, 5);
            level.setBlock(at, (pick == 0 ? Blocks.GRAVEL : pick < 3 ? Blocks.COBBLESTONE : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        level.setBlock(boards.offset(-1, 1, 0), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        // One of them is still nailed on, from the inside.
        for (int k = 0; k < 3; k++) for (int dz = -1; dz <= 1; dz++) if (k != 2 || dz != 1) level.setBlock(boards.offset(0, k, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(boards.offset(1, 0, -1), Blocks.SPRUCE_SLAB.defaultBlockState(), Block.UPDATE_CLIENTS);
        UnallocatedMod.LOGGER.info("UNALLOCATED mine drift open at {}", boards.toShortString());
    }
}
