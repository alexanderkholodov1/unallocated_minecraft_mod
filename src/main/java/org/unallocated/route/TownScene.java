package org.unallocated.route;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.unallocated.bait.SpyglassBait;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.map.MineShape;
import org.unallocated.route.RouteState.Fight;
import org.unallocated.route.RouteState.Traveler;

/** The living town, each time somebody is in it: who watches from the trees, the window, the steps of nobody, the far cabin, and the corner that lets people out. */
final class TownScene extends Scene {
    TownScene(Route route) { super(route); }

    @Override void tick(ServerPlayer p, Traveler t) {
        if (!t.away && state.visit == 1 && !place("plaza").closerToCenterThan(p.position(), 27)) { t.away = true; state.setDirty(); }
        if (!state.off.contains(Console.FIGURE)) watch(p, t);
        window(p, t);
        if (state.visit == 1 && route.time % 2 == 0) trace(p, t);
        if (!state.off.contains(Console.DOOR)) putOut(p, t); if (state.visit > 1) corner(p, t);
        glass(p, t); rim(p);
        if (route.time % 20 == 0) lost(p, t);
        boolean calm = t.away && t.falling == 0 && !route.inStretch(p, MineShape.START_X - 60) && !route.underground(p);
        if (calm && !state.off.contains(Console.STEPS)) passing(p, t);
    }
    private int onRim; private boolean climbed;
    /**
     * The open door of the hatch has an edge a person can stand on, against the wall. Whoever walks straight at it ends there and does not fall in: they go down, as they
     * meant to. Whoever climbs out ends there too, with the hole before them: they step off it where they are looking.
     */
    private void rim(ServerPlayer p) {
        BlockPos door = place("kai.iron"), at = p.blockPosition(); if (at.getX() != door.getX() || at.getZ() != door.getZ()) { onRim = 0; climbed = false; return; }
        if (p.getY() < door.getY() - 0.5) climbed = true; var is = p.level().getBlockState(door);
        if (!p.onGround() || at.getY() != door.getY() + 1 || !is.is(Blocks.IRON_TRAPDOOR) || !is.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) { onRim = 0; return; }
        if (++onRim < 3) return; Vec3 panel = is.getCollisionShape(p.level(), door).bounds().getCenter(), away = new Vec3(Math.abs(panel.x - 0.5) > 0.1 ? 0.5 - panel.x : 0, 0, Math.abs(panel.z - 0.5) > 0.1 ? 0.5 - panel.z : 0).normalize();
        if (climbed && p.getLookAngle().dot(away) < 0.2) return;
        double far = climbed ? 0.9 : 0.1; p.teleportTo(p.level(), door.getX() + 0.5 + away.x * far, door.getY() + (climbed ? 1 : 0.7), door.getZ() + 0.5 + away.z * far, java.util.Set.of(), p.getYRot(), p.getXRot(), false); onRim = 0;
    }
    /** The last of their own walk along the road, for the copy to play back. */
    private static void trace(ServerPlayer p, Traveler t) {
        if (Math.abs(p.getX() + 4) > 16 || Math.abs(p.getZ() - 800.5) > 7 || !p.onGround() || p.isPassenger()) return;
        var last = t.trail.peekLast(); if (last != null && Math.hypot(last.x() - p.getX(), last.z() - p.getZ()) > 3) t.trail.clear(); // another walk
        if (last != null && last.x() == p.getX() && last.z() == p.getZ() && Math.abs(last.yaw() - p.getYRot()) < 2) return;
        t.trail.add(new RouteState.Trace(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.isCrouching())); if (t.trail.size() > 160) t.trail.poll();
    }
    /** It opens by itself when its owner has not come in for some days: a clock of redstone under his house. */
    void openRoom() {
        ServerLevel level = server.overworld(); BlockPos door = place("kai.iron"); var open = net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;
        for (BlockPos half : new BlockPos[] {door, door.above()}) { var state = level.getBlockState(half); if (state.hasProperty(open)) level.setBlock(half, state.setValue(open, true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
        BlockPos lamp = place("kai.lamp"); var lit = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT; var state = level.getBlockState(lamp); if (state.hasProperty(lit)) level.setBlock(lamp, state.setValue(lit, true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
    /** Seen over the trees from the town, now that somebody can be in there. */
    void lightCabin() {
        ServerLevel level = server.overworld(); var lit = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
        for (String name : new String[] {"cabin.lamp", "cabin.chimney", "cabin.beacon"}) { BlockPos at = place(name); var state = level.getBlockState(at); if (state.hasProperty(lit)) level.setBlock(at, state.setValue(lit, true), Block.UPDATE_ALL); }
    }
    /** One of its processes reads where people are, and whoever is at the far cabin is suddenly not there. */
    private void putOut(ServerPlayer p, Traveler t) {
        if (t.falling > 0 || !place("cabin.front").closerToCenterThan(p.position(), 7.5)) { t.near = 0; return; }
        if (++t.near == 4) { Say.sound(p.level(), p.blockPosition(), UnallocatedContent.VANISH, 1.4F, 1); Say.screen(p, "FOV", 10, -0.9); }
        if (t.near < 12) return;
        t.near = 0; BlockPos back = place("cabin.path"); p.teleportTo(p.level(), back.getX() + 0.5, back.getY(), back.getZ() + 0.5, java.util.Set.of(), p.getYRot(), p.getXRot(), true); Say.sound(p.level(), back, UnallocatedContent.VANISH, 1, 0.8F);
        if (!t.rite) { t.rite = true; Say.bar(p, "route.unallocated.cabin.out"); } else Say.bar(p, "route.unallocated.cabin.again");
    }
    /** Crouched in that corner, pushing into it. The wall does not give: the floor does. */
    private void corner(ServerPlayer p, Traveler t) {
        if (t.falling > 0) return; // the mine, which is asked after the town, carries everybody who falls
        boolean knows = switch (state.visit) { case 2 -> t.trick; case 3 -> t.room; default -> t.last && t.shears; }; if (!knows || Say.busy(p)) return;
        BlockPos at = place("arena.corner"); if (!p.isCrouching() || Math.abs(p.getX() - at.getX() - 0.5) > 0.75 || Math.abs(p.getZ() - at.getZ() - 0.5) > 0.75 || Math.abs(p.getY() - at.getY()) > 1) { t.corner = 0; return; }
        if (++t.corner % 8 == 1) { Say.sound(p.level(), at, UnallocatedContent.SLIP, 0.5F + t.corner * 0.03F, 0.8F + t.corner * 0.01F); Say.screen(p, "FOV", 7, t.corner % 16 == 1 ? 0.25 : -0.25); }
        if (t.corner > 32) { t.corner = 0; route.fall.begin(p, t); }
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
        // Once in a stay, and far: it is only the same person again the second time.
        if (!t.diary || t.sights >= 1 || t.falling > 0 || state.fight != Fight.NONE || route.time % 10 != 0 || route.time < t.sighted + 3600) return;
        BlockPos house = state.place("noor.house"); if (house.closerToCenterThan(p.position(), 32) || p.getY() < house.getY() - 3 || route.inStretch(p, MineShape.START_X - 30)) return;
        ServerLevel level = p.level();
        for (int i = 0; i < 24; i++) {
            Vec3 way = Vec3.directionFromRotation(0, p.getYRot() + p.getRandom().nextInt(31) - 15).scale(48 + p.getRandom().nextInt(12));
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
