package org.unallocated.route;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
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
        if (state.visit == 1 && route.time % 2 == 0) trace(p, t);
        if (state.visit == 2) rumble(p, t);
        if (state.visit == 3) cabin(p, t);
        glass(p, t);
        if (route.time % 20 == 0) lost(p, t);
        boolean calm = t.away && t.falling == 0 && !route.inStretch(p, MineShape.START_X - 60) && p.getY() > place("mine.mouth").getY() - 4;
        if (calm && !state.off.contains(Console.STEPS)) passing(p, t);
    }
    /** The last of their own walk along the road, for the copy to play back. */
    private static void trace(ServerPlayer p, Traveler t) {
        if (Math.abs(p.getX() + 4) > 16 || Math.abs(p.getZ() - 800.5) > 7 || !p.onGround() || p.isPassenger()) return;
        var last = t.trail.peekLast(); if (last != null && Math.hypot(last.x() - p.getX(), last.z() - p.getZ()) > 3) t.trail.clear(); // another walk
        if (last != null && last.x() == p.getX() && last.z() == p.getZ() && Math.abs(last.yaw() - p.getYRot()) < 2) return;
        t.trail.add(new RouteState.Trace(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.isCrouching())); if (t.trail.size() > 160) t.trail.poll();
    }
    /** Something comes down in the mine, and again every so often for whoever has gone the other way. */
    private void rumble(ServerPlayer p, Traveler t) {
        if (t.camp || ++t.rumble % 2400 != 180) return;
        route.mine.collapse(); Vec3 to = Vec3.atCenterOf(place("mine.mouth")).subtract(p.position()); BlockPos from = BlockPos.containing(p.position().add(to.normalize().scale(Math.min(20, to.length()))));
        p.level().playSound(null, from, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 3, 0.5F); route.later(12, () -> p.level().playSound(null, from, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 3, 0.5F)); Say.screen(p, "FOV", 12, 0.4);
        BlockPos mouth = place("mine.mouth"); p.level().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, mouth.getX(), mouth.getY() + 2, mouth.getZ() + 0.5, 60, 1.5, 1.5, 1.5, 0.01); Say.bar(p, "route.unallocated.rumble");
    }
    /** Nothing holds the door any more: there is a light in it, and smoke over it. */
    void openCabin() {
        ServerLevel level = server.overworld(); BlockPos door = place("cabin.door"), lamp = place("cabin.lamp"), chimney = place("cabin.chimney"); if (level.getBlockState(lamp).is(Blocks.LANTERN)) return;
        level.setBlock(lamp, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HANGING, true), Block.UPDATE_ALL);
        var fire = level.getBlockState(chimney); if (fire.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)) level.setBlock(chimney, fire.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true), Block.UPDATE_ALL);
        for (BlockPos half : new BlockPos[] {door, door.above()}) { var state = level.getBlockState(half); if (state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) level.setBlock(half, state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN, true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
    }
    /** With what she left in hand, the floor she never built opens. */
    private void cabin(ServerPlayer p, Traveler t) {
        if (t.falling > 0) return;
        if (++t.rumble == 200) { openCabin(); Say.bar(p, "route.unallocated.light"); }
        if (route.mine.intoTrap(p)) { route.fall.begin(p, t); return; }
        if (!t.last || !t.shears || Say.busy(p) || !place("cabin.inside").closerToCenterThan(p.position(), 9)) return;
        if (++t.trap != 40) return;
        BlockPos from = place("cabin.trap"), to = place("cabin.trap.far"); ServerLevel level = server.overworld();
        for (BlockPos at : BlockPos.betweenClosed(from, to)) { var hatch = level.getBlockState(at); if (hatch.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) level.setBlock(at, hatch.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN, true), Block.UPDATE_ALL); }
        level.playSound(null, from, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 1.2F, 0.6F); Say.bar(p, "route.unallocated.trap");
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
            if (SpyglassBait.stands(p, at)) { state.places.put("stood." + t.sights, at); t.sights++; t.sighted = route.time; state.setDirty(); return; }
        }
    }
    private static boolean trees(ServerLevel level, BlockPos at) {
        for (BlockPos near : BlockPos.betweenClosed(at.offset(-4, 1, -4), at.offset(4, 2, 4))) if (level.getBlockState(near).is(BlockTags.LOGS)) return true;
        return false;
    }
    /** The fourth candle: all four go out together, and something says a name. */
    boolean ritual(ServerPlayer p, Traveler t, BlockPos clicked) {
        BlockPos yours = state.places.get("ritual.3"); if (yours == null || t.rite || !clicked.equals(yours) && !clicked.equals(yours.above()) && !clicked.equals(yours.west())) return false;
        ServerLevel level = p.level(); var lit = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT; t.rite = true;
        level.setBlock(yours.above(), level.getBlockState(yours.above()).setValue(lit, true), Block.UPDATE_ALL); level.playSound(null, yours, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
        route.later(45, () -> {
            for (int i = 0; i < 4; i++) { BlockPos at = state.place("ritual." + i).above(); var candle = level.getBlockState(at); if (candle.hasProperty(lit)) level.setBlock(at, candle.setValue(lit, false), Block.UPDATE_ALL); level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 12, 0.1, 0.3, 0.1, 0.01); }
            level.playSound(null, yours, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1.5F, 0.7F); Say.sound(level, p.blockPosition().offset(-3, 0, 3), UnallocatedContent.RECLAIMER_WHISPER, 1.6F, 0.6F); p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, true, false));
            Say.tell(p, Component.literal(p.getGameProfile().name()).withColor(Say.LEAK), null);
        });
        return true;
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
