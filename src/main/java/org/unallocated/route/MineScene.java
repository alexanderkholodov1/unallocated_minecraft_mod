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
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.unallocated.UnallocatedMod;
import org.unallocated.audio.AudioSounds;
import org.unallocated.bait.SpyglassBait;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.map.MineShape;
import org.unallocated.route.RouteState.Traveler;

/** The mine: the stretch that repeats, the floor that gives way and the fall into the copy. */
final class MineScene extends Scene {
    MineScene(Route route) { super(route); }

    @Override void tick(ServerPlayer p, Traveler t) {
        if (!t.mine && p.getY() < state.place("mine.mouth").getY() - 2 && state.place("mine.inside").closerToCenterThan(p.position(), 9)) {
            t.mine = true; route.read(p, t); SpyglassBait.clear(p, "mine"); Say.sound(p.level(), p.blockPosition().below(12), UnallocatedContent.RECLAIMER_WHISPER, 0.8F, 0.6F); state.setDirty();
        }
        if (t.falling > 0) { falling(p, t); return; }
        if (state.visit == 1 && route.time % 5 == 0) early(p, t);
        if (!route.inStretch(p, MineShape.START_X)) { t.best = -1e9; t.looped = t.gazed = 0; if (t.crack >= 0) t.crack = -1; return; }
        if (state.hole != null && p.getY() < MineShape.START_Y - 1.5) { t.falling = 1; return; }
        if (p.getX() >= MineShape.WRAP_X) {
            t.wraps++; state.setDirty(); p.teleportRelative(-MineShape.PERIOD, 0, 0);
            UnallocatedMod.LOGGER.info("UNALLOCATED mine wrap={}", t.wraps); return;
        }
        if (state.hole != null) { if (p.onGround() && route.time % 9 == 0) under(p); return; }
        // It already knows the way: whoever comes back does not walk it round again.
        if (state.visit > 1 || t.deaths > 0) { if (t.crack < 0 && p.onGround()) t.crack = 0; }
        else round(p, t);
        if (t.crack >= 0) {
            BlockPos under = p.blockPosition().below();
            if (t.crack % 4 == 0) { p.level().playSound(null, under, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.4F, 0.5F + t.crack * 0.02F); p.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), p.getX(), p.getY(), p.getZ(), 16, 0.8, 0.1, 0.8, 0.05); }
            if (++t.crack > 14) { breakFloor(p); t.crack = -1; }
        }
    }
    /** The floor that broke keeps going under whoever is on it. */
    private void under(ServerPlayer p) {
        Vec3 ahead = p.position().add(p.getKnownMovement().multiply(6, 0, 6)); int u = Math.floorMod((int) Math.floor(ahead.x) - MineShape.START_X, MineShape.PERIOD);
        for (int copy = 0; copy < MineShape.COPIES; copy++) dig(server.overworld(), new BlockPos(MineShape.START_X + u + copy * MineShape.PERIOD, MineShape.START_Y, (int) Math.floor(ahead.z)), -MineShape.SHAFT_DEPTH, 1);
        p.level().playSound(null, p.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.6F, 0.5F);
    }
    /** Having recognised the candles is what opens it: turning back, or stopping beside them. Someone who only ever walks on gets there too, later. */
    private void round(ServerPlayer p, Traveler t) {
        double along = p.getX() + t.wraps * MineShape.PERIOD, before = t.best - MineShape.START_X; t.best = Math.max(t.best, along); double now = t.best - MineShape.START_X;
        if (before > 0) {
            // Only after a couple of laps: whoever is paying attention has seen it for themselves by then.
            if (before < Loop.THIRD && now >= Loop.THIRD) Say.bar(p, "route.unallocated.loop.again");
            if (before < Loop.OPENS - 14 && now >= Loop.OPENS - 14) Say.bar(p, "route.unallocated.loop.same");
        }
        if (Route.loop(t) != Loop.NEW) {
            BlockPos candles = MineShape.candles(p.getX()); Vec3 flame = Vec3.atCenterOf(candles), to = flame.subtract(p.getEyePosition());
            // They call: a blue fire over them and a whisper from them. No block changes, so every copy stays the same.
            if (route.time % 2 == 0) p.level().sendParticles(p, ParticleTypes.SOUL_FIRE_FLAME, false, false, flame.x, flame.y + 0.35, flame.z, 2, 0.12, 0.25, 0.12, 0.02);
            // The voice comes from further on in the dark, not from the flames.
            if (t.looped % 100 == 0) Say.sound(p.level(), p.blockPosition().offset(18, -2, 0), UnallocatedContent.RECLAIMER_WHISPER, 1.6F, 0.7F);
            // Once, a candle appears where they have just been, and nobody put it there.
            if (++t.looped == 80) strayCandle(p);
            t.gazed = to.length() < 3 || to.length() < 6 && to.normalize().dot(p.getLookAngle()) > 0.93 ? t.gazed + 1 : 0; // walking past takes a second and a half
            if (t.crack < 0 && p.onGround() && (t.best - along > 5 || t.gazed >= 50 || now >= Loop.OPENS)) t.crack = 0;
        }
    }
    /** A candle a few steps back, in every copy of the stretch, with the sound of being set down. */
    private void strayCandle(ServerPlayer p) {
        ServerLevel level = p.level(); Vec3 back = Vec3.directionFromRotation(0, p.getYRot()).scale(-4);
        for (int drop = 2; drop >= -2; drop--) {
            BlockPos at = BlockPos.containing(p.position().add(back)).above(drop);
            var lit = Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true);
            if (!level.getBlockState(at).isAir() || !lit.canSurvive(level, at)) continue;
            light(level, at, lit); level.playSound(null, at, SoundEvents.CANDLE_PLACE, SoundSource.BLOCKS, 2, 0.8F); Say.bar(p, "route.unallocated.loop.candle"); return;
        }
    }
    /** In the repeating stretch whatever is set down is in every copy. */
    void light(ServerLevel level, BlockPos at, net.minecraft.world.level.block.state.BlockState lit) {
        if (level == server.overworld() && at.getX() >= MineShape.START_X && at.getX() < MineShape.START_X + MineShape.PERIOD * MineShape.COPIES && Math.abs(at.getZ() - MineShape.START_Z) < 14 && at.getY() < Route.STRETCH_TOP) {
            int u = Math.floorMod(at.getX() - MineShape.START_X, MineShape.PERIOD);
            for (int copy = 0; copy < MineShape.COPIES; copy++) level.setBlock(new BlockPos(MineShape.START_X + u + copy * MineShape.PERIOD, at.getY(), at.getZ()), lit, Block.UPDATE_ALL);
        } else level.setBlock(at, lit, Block.UPDATE_ALL);
    }
    /** Turning back before anything has repeated opens nothing. The mine answers, and the objective says to go on, until they do. */
    private void early(ServerPlayer p, Traveler t) {
        boolean down = route.step(p, t) == Step.END && t.wraps == 0 && !(route.inStretch(p, MineShape.START_X) && Route.loop(t) != Loop.NEW); int here = down ? route.way().underground(p.position()) : -1;
        if (!down) t.deepest = 0; else if (here < 0) return;
        t.deepest = Math.max(t.deepest, here); boolean early = down && here < t.deepest - (t.early ? 2 : 12);
        if (early != t.early) { t.early = early; if (early) { t.knock = route.time; Say.bar(p, "route.unallocated.early"); } if (down) route.show(p, t, Step.END, true); }
        // Three knocks on the rock, once, from the side the way goes on.
        if (early && route.time - t.knock < 30 && (route.time - t.knock) % 10 == 0 && t.arrow != null) p.level().playSound(null, t.arrow.at(), SoundEvents.STONE_HIT, SoundSource.BLOCKS, 1.6F, 0.5F);
    }
    /** Opens the same shaft in every copy of the stretch, so it is still there whichever way anyone comes back. */
    private void breakFloor(ServerPlayer p) {
        Vec3 ahead = p.position().add(p.getKnownMovement().multiply(6, 0, 6)); ServerLevel level = server.overworld();
        double u = Math.floorMod((int) Math.floor(ahead.x) - MineShape.START_X, MineShape.PERIOD) + 0.5; int z = (int) Math.floor(ahead.z);
        state.hole = new BlockPos(MineShape.START_X + (int) u, MineShape.START_Y, z); state.setDirty();
        for (int copy = 0; copy < MineShape.COPIES; copy++) dig(level, state.hole.offset(copy * MineShape.PERIOD, 0, 0), -MineShape.SHAFT_DEPTH, 1);
        // The same shaft continues above the corrupted gallery, ready before anyone gets there.
        ServerLevel pocket = pocket(); for (int x = -2; x <= 2; x++) for (int c = -2; c <= 2; c++) pocket.getChunk((state.hole.getX() >> 4) + x, (z >> 4) + c);
        for (int y = 3; y < 34; y++) for (int x = -4; x <= 4; x++) for (int c = -4; c <= 4; c++) if (Math.hypot(x, c) < 4.2 && (y > 5 || pocket.isEmptyBlock(state.hole.offset(x, y, c)) && Math.hypot(x, c) > 3)) pocket.setBlock(state.hole.offset(x, y, c), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        dig(pocket, state.hole, 1, 32);
        level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1, 0.5F); AudioSounds.play(p, "muffle", p.position());
        UnallocatedMod.LOGGER.info("UNALLOCATED mine floor breaks at {}", state.hole.toShortString());
    }
    private static void dig(ServerLevel level, BlockPos hole, int from, int to) {
        for (int y = from; y <= to; y++) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (Math.hypot(x, z) < 2.9) level.setBlock(hole.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
    /** The two worlds meet in the dark of the shaft: same place, same speed, same look. */
    void falling(ServerPlayer p, Traveler t) {
        t.falling++; p.fallDistance = 0;
        if (p.level() == server.overworld()) {
            if (p.getY() > MineShape.START_Y - 17 && t.falling < 100) { if (p.onGround() && p.getY() > MineShape.START_Y - 2) t.falling = 0; return; }
            double x = MineShape.START_X + (((p.getX() - MineShape.START_X) % MineShape.PERIOD) + MineShape.PERIOD) % MineShape.PERIOD;
            x = Math.clamp(x, state.hole.getX() - 1.2, state.hole.getX() + 2.2); double z = Math.clamp(p.getZ(), state.hole.getZ() - 1.2, state.hole.getZ() + 2.2);
            Vec3 speed = new Vec3(0, Math.min(-1.1, p.getDeltaMovement().y), 0); t.settle = 0;
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) pocket().getChunk((state.hole.getX() >> 4) + i, (state.hole.getZ() >> 4) + j);
            dig(pocket(), state.hole, 1, 32); // filled again after the last fall
            p.teleport(new TeleportTransition(pocket(), new Vec3(x, MineShape.START_Y + 27, z), speed, p.getYRot(), p.getXRot(), Set.of(), TeleportTransition.DO_NOTHING));
            return;
        }
        t.settle = p.onGround() ? t.settle + 1 : 0;
        if (t.settle < 3 && t.falling < 400) return;
        t.falling = 0; t.fell = true; state.setDirty();
        // No tunnel is left to look back up.
        for (int y = 6; y <= 32; y++) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (Math.hypot(x, z) < 2.9) pocket().setBlock(state.hole.offset(x, y, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_BIG_FALL, SoundSource.PLAYERS, 1, 0.7F); Say.cover(p, 0, 1, 4, 24);
        route.landed(p, t);
    }
}
