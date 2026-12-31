package org.unallocated.route;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.unallocated.bait.SpyglassBait;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.map.MineShape;
import org.unallocated.route.RouteState.Fight;
import org.unallocated.route.RouteState.Traveler;

/** The living town, on all three of its visits: who watches from the trees, the window, the stones, the steps of nobody. */
final class TownScene extends Scene {
    TownScene(Route route) { super(route); }

    @Override void tick(ServerPlayer p, Traveler t) {
        if (!t.away && state.visit == 1 && !place("plaza").closerToCenterThan(p.position(), 27)) { t.away = true; state.setDirty(); }
        if (!state.off.contains(Console.FIGURE)) watch(p, t);
        window(p, t);
        if (route.time % 10 == 0) ritual(p, t);
        glass(p, t);
        if (route.time % 20 == 0) lost(p, t);
        boolean calm = t.away && t.falling == 0 && !route.inStretch(p, MineShape.START_X - 30);
        if (calm && !state.off.contains(Console.STEPS)) passing(p, t);
    }
    /** Far from everything, or down some hole that is not the mine: the story quietly brings them back to the road. */
    private void lost(ServerPlayer p, Traveler t) {
        boolean lost = (p.getX() < -155 || p.getX() > 135 || p.getZ() < 685 || p.getZ() > 915) && !route.inStretch(p, MineShape.START_X) || p.getY() < 66 && !route.inStretch(p, MineShape.START_X - 30);
        t.lost = lost ? t.lost + 1 : 0;
        if (t.lost == 8) Say.bar(p, "route.unallocated.lost");
        if (t.lost > 14) { t.lost = 0; BlockPos back = place(t.diary ? "noor.house" : "spawn"); Say.cover(p, 0, 6, 12, 20); Say.move(p, server.overworld(), back.getX() + 0.5, back.getY(), back.getZ() + 0.5, -90, 0); }
    }
    /**
     * The one who wears your face. Only for somebody who has read about it, far off among trees, never by Noor's house,
     * each route.time somewhere else and minutes apart. Nothing says it is there: it is for whoever is looking.
     */
    private void watch(ServerPlayer p, Traveler t) {
        if (!t.diary || t.sights >= 3 || t.falling > 0 || state.fight != Fight.NONE || route.time % 10 != 0 || route.time < t.sighted + 3600) return;
        BlockPos house = state.place("noor.house"); if (house.closerToCenterThan(p.position(), 32) || p.getY() < house.getY() - 3 || route.inStretch(p, MineShape.START_X - 30)) return;
        ServerLevel level = p.level();
        for (int i = 0; i < 24; i++) {
            Vec3 way = Vec3.directionFromRotation(0, p.getYRot() + p.getRandom().nextInt(31) - 15).scale(28 + p.getRandom().nextInt(17));
            int x = (int) Math.floor(p.getX() + way.x), z = (int) Math.floor(p.getZ() + way.z); if (!level.hasChunk(x >> 4, z >> 4)) continue;
            BlockPos at = new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (house.closerThan(at, 36) || !level.getBlockState(at.below()).is(BlockTags.DIRT) && !level.getBlockState(at.below()).is(Blocks.GRASS_BLOCK) || !trees(level, at)) continue;
            if (SpyglassBait.stands(p, at)) { t.sights++; t.sighted = route.time; state.setDirty(); return; }
        }
    }
    private static boolean trees(ServerLevel level, BlockPos at) {
        for (BlockPos near : BlockPos.betweenClosed(at.offset(-4, 1, -4), at.offset(4, 2, 4))) if (level.getBlockState(near).is(BlockTags.LOGS)) return true;
        return false;
    }
    /** Three candles on the three stones: they go out together, and something says a name. */
    private void ritual(ServerPlayer p, Traveler t) {
        BlockPos first = state.places.get("ritual.0"); if (t.rite || first == null || !first.closerToCenterThan(p.position(), 14)) return;
        ServerLevel level = p.level();
        for (int i = 0; i < 3; i++) { var top = level.getBlockState(state.place("ritual." + i).above()); if (!top.is(Blocks.CANDLE) || !top.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)) return; }
        t.rite = true;
        for (int i = 0; i < 3; i++) { BlockPos at = state.place("ritual." + i).above(); level.setBlock(at, level.getBlockState(at).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, false), Block.UPDATE_ALL); level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 12, 0.1, 0.3, 0.1, 0.01); }
        Say.sound(level, p.blockPosition(), UnallocatedContent.RECLAIMER_WHISPER, 2, 0.5F); p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, true, false));
        Say.line(p, "route.unallocated.ritual", Say.RED); Say.raw(p, "<?> " + p.getGameProfile().name(), Say.GREY);
    }
    /** Inside one of the four's houses, once for each: a face at the window, for as long as it takes to turn. */
    private void window(ServerPlayer p, Traveler t) {
        bodies.peeking(p);
        if (!t.diary || t.dead || route.time % 5 != 0 || state.fight != Fight.NONE) return;
        for (String who : new String[] {"kai", "zuri", "you"}) {
            BlockPos house = state.places.get("house." + who), window = state.places.get("window." + who);
            if (house == null || window == null || p.entityTags().contains("faced." + who)) continue;
            if (Math.abs(p.getX() - house.getX() - 0.5) > 3 || Math.abs(p.getZ() - house.getZ() - 0.5) > 3 || Math.abs(p.getY() - house.getY()) > 1.5) continue;
            Vec3 there = Vec3.atBottomCenterOf(window).add(0, 1.6, 0).subtract(p.getEyePosition()).normalize(); if (p.getLookAngle().dot(there) < 0.75) continue;
            p.addTag("faced." + who); bodies.peek(p.level(), window, house, p); p.level().playSound(null, window, SoundEvents.WOOD_STEP, SoundSource.HOSTILE, 1.2F, 0.6F);
        }
    }
}
