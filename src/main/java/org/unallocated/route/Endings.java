package org.unallocated.route;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.unallocated.audio.AudioSounds;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.route.RouteState.Fight;

/**
 * The four ways it ends, played out in the game before the closing text. Each is a list of beats: one thing happens, and the next one waits until it has been
 * read or seen. How far the list got is saved, so closing the game in the middle loses nothing.
 */
final class Endings {
    /** @param hold ticks to look at it, on top of what its words take to read */
    private record Beat(int hold, Runnable what) {}
    private static final int WHITE = 0xFFFFFF;
    private final Route route; private final RouteState s; private final RandomSource random = RandomSource.create();
    private List<Beat> beats; private List<ServerPlayer> players = List.of(); private int hold, stuck, erased; private boolean placed, dawned, sinking, digging, room;
    Endings(Route route) { this.route = route; s = route.state; }
    private ServerLevel world() { return route.pocket(); }

    void tick(List<ServerPlayer> all) {
        players = all; if (all.isEmpty()) return;
        if (beats == null) { beats = new ArrayList<>(); route.fight.closeBar(); switch (s.fight) { case COMPLETE -> complete(); case KILLED -> killed(); case POISON -> poison(); default -> consumed(); } }
        around(); if (hold > 0) { hold--; return; }
        if (!all.stream().allMatch(Say::read) && ++stuck < 600) return;
        stuck = 0; if (s.count >= beats.size()) { route.finish(all, s.fight.name()); return; }
        Beat next = beats.get(s.count++); s.setDirty(); hold = next.hold; next.what.run();
    }
    private void then(int hold, Runnable what) { beats.add(new Beat(hold, what)); }
    private void says(int hold, String key, Object... args) { then(hold, () -> { for (ServerPlayer p : players) Say.tell(p, Component.literal("<Reclaimer> ").append(Component.translatable(key, args)).withColor(Say.LEAK), null); }); }
    private void voice(int hold, String who, String key) { then(hold, () -> { for (ServerPlayer p : players) Say.voice(p, who, key, WHITE); }); }
    private void leaves(int hold, String who) { then(hold, () -> { for (ServerPlayer p : players) { FakeRoster.remove(p, who); Say.tell(p, Component.translatable("multiplayer.player.left", who).withColor(Say.YELLOW), null); } }); }
    private void cover(int color, int in, int stay, int out) { for (ServerPlayer p : players) Say.cover(p, color, in, stay, out); }
    private void sound(net.minecraft.sounds.SoundEvent what, float volume, float pitch) { Say.sound(world(), BlockPos.containing(s.x, s.y + 4, s.z), what, volume, pitch); }

    // ------------------------------------------------------------------ what is there while the beats go by
    private void around() {
        if (room) { inside(); return; } if (dawned) { if (digging && s.ticks % 14 == 0) for (ServerPlayer p : players) p.level().playSound(null, p.blockPosition().offset(12, 0, 5), SoundEvents.STONE_HIT, SoundSource.BLOCKS, 1.4F, 0.62F); return; }
        if (players.stream().noneMatch(p -> p.level() == world())) { dawned = true; return; }
        if (!placed) { placed = true; before(); }
        if (s.fight == Fight.COMPLETE) {
            route.bodies.row(world(), players.getFirst(), erased); if (sinking) { s.y -= 0.045; if (s.ticks % 3 == 0) world().sendParticles(new DustParticleOptions(0xE8E8E8, 2), s.x, s.y + 6, s.z, 40, 2.5, 5, 2.5, 0.02); }
            route.bodies.giant(world(), s.x, s.y, s.z, Showdown.SIZE);
        } else if (s.fight == Fight.KILLED && s.count < 3) route.bodies.giant(world(), s.x, s.y, s.z, Showdown.SIZE);
        else if (s.fight == Fight.CONSUMED) { route.bodies.giant(world(), s.x, s.y, s.z, Showdown.SIZE); if (walk > 0) away(); }
    }
    /** Wherever it was stopped, the end happens in the middle of the square and in front of the eyes. */
    private void before() {
        BlockPos plaza = s.place("plaza"); s.x = plaza.getX() + 0.5; s.z = plaza.getZ() + 0.5; s.y = Bodies.ground(world(), s.x, s.z, plaza.getY() + 1); cover(0, 0, 6, 20);
        // From the road in, where nothing stands between: the stall and the bed are to one side.
        double west = plaza.getX() - 14.5; int beside = 0;
        for (ServerPlayer p : players) { double z = s.z + 1.5 * (beside++); Say.move(p, world(), west, Bodies.ground(world(), west, z, plaza.getY() + 1), z, -90, -8); }
        var giant = route.bodies.giant(world(), s.x, s.y, s.z, Showdown.SIZE); Bodies.face(giant, players.getFirst()); route.bodies.clearFaces();
    }
    private void dawn(String music) {
        BlockPos spawn = s.place("spawn"); var server = world().getServer(); route.command("time set 23200"); route.bodies.clear(); Bodies.clearThreads(world()); dawned = true;
        for (ServerPlayer p : players) { route.wake(p); Say.move(p, server.overworld(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, -90, 0); route.music(p, music); }
        // Where nobody digs any more, his dog has stopped waiting at the mine and is the first to come.
        if (s.fight == Fight.COMPLETE) org.unallocated.map.Lived.dog(server.overworld(), spawn.getX() + 5.5, spawn.getY(), spawn.getZ() + 1.8, 75);
    }

    // ------------------------------------------------------------------ it finishes
    private void complete() {
        then(50, () -> { for (ServerPlayer p : players) AudioSounds.stop(p); });
        says(20, "scene.unallocated.complete.0", s.limit); says(30, "scene.unallocated.complete.1"); says(40, "scene.unallocated.complete.2"); says(20, "scene.unallocated.complete.3");
        for (int i = 1; i <= 5; i++) { int gone = i; then(34, () -> { erased = gone; sound(UnallocatedContent.THREAD_VIBRATE, 2, 0.9F + gone * 0.12F); }); }
        says(30, "scene.unallocated.complete.4");
        voice(20, "Kai", "scene.unallocated.leaves.0"); leaves(30, "Kai"); voice(20, "Zuri", "scene.unallocated.leaves.1"); leaves(30, "Zuri"); voice(20, "Noor", "scene.unallocated.leaves.2"); leaves(50, "Noor");
        says(40, "scene.unallocated.after.0"); says(30, "scene.unallocated.after.1");
        then(120, () -> { sinking = true; Bodies.clearThreads(world()); sound(UnallocatedContent.THREAD_SNAP, 3, 0.5F); });
        then(45, () -> cover(WHITE, 40, 30, 70)); then(260, () -> dawn("complete"));
    }
    // ------------------------------------------------------------------ it is cut off
    private void killed() {
        then(40, () -> { }); says(6, "scene.unallocated.killed.0");
        then(110, () -> { route.bodies.clearGiant(); Bodies.clearThreads(world()); for (ServerPlayer p : players) AudioSounds.stop(p); cover(0, 0, 14, 10); });
        voice(20, "Noor", "scene.unallocated.killed.1"); leaves(10, "Kai"); leaves(10, "Zuri"); leaves(50, "Noor");
        then(35, () -> cover(0, 25, 30, 50)); then(150, () -> dawn("")); then(110, () -> digging = true);
        // Nobody is connected any more, and he says it all the same.
        then(110, () -> { for (ServerPlayer p : players) Say.voice(p, "Kai", "route.unallocated.kai", Say.GREY); });
    }
    // ------------------------------------------------------------------ it measures itself
    private void poison() {
        then(20, () -> { for (ServerPlayer p : players) AudioSounds.stop(p); }); line(30, 0); line(10, 1); leaves(6, "Kai"); leaves(6, "Zuri"); leaves(40, "Noor");
        then(40, () -> cover(WHITE, 30, 40, 40)); then(80, this::white);
        for (int i = 2; i <= 6; i++) line(i == 2 ? 50 : i < 6 ? 14 : 50, i); says(70, "scene.unallocated.poison.0"); says(50, "scene.unallocated.poison.1"); then(50, () -> cover(WHITE, 40, 40, 1));
    }
    private void line(int hold, int n) { then(hold, () -> { for (ServerPlayer p : players) Say.tell(p, "scene.unallocated.poison.log." + n, Say.LEAK); }); }
    private void white() {
        route.bodies.clear(); Bodies.clearThreads(world()); room = true;
        for (int x = -10; x <= 10; x++) for (int y = 199; y <= 215; y++) for (int z = -10; z <= 10; z++) {
            boolean rim = Math.abs(x) == 10 || Math.abs(z) == 10 || y == 199 || y == 215;
            world().setBlock(new BlockPos(x, y, z), (!rim ? Blocks.AIR : y == 215 ? Blocks.SEA_LANTERN : Blocks.CONCRETE.pick(DyeColor.WHITE)).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        s.x = 0.5; s.y = 200; s.z = -1.5; for (ServerPlayer p : players) { route.wake(p); p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 2400, 0, true, false)); Say.move(p, world(), 0.5, 200, 8.5, 180, 0); }
    }
    /** Lucid enough to look for itself, too broken to find anything. */
    private void inside() {
        var giant = route.bodies.giant(world(), s.x + random.nextGaussian() * 0.12, 200, s.z + random.nextGaussian() * 0.12, 2.2); int t = s.ticks;
        if (t % 3 == 0) route.bodies.turnGiant(random.nextInt(360) - 180, random.nextInt(120) - 60); if (t % 9 == 0) world().sendParticles(new DustParticleOptions(0x8A1020, 1.5F), giant.getX(), 203, giant.getZ(), 20, 1.5, 2, 1.5, 0.05);
        if (t % 13 == 0) Say.sound(world(), giant.blockPosition(), random.nextBoolean() ? UnallocatedContent.RECLAIMER_CLICK : UnallocatedContent.RECLAIMER_WHISPER, 1.6F, 0.5F + random.nextFloat());
    }
    // ------------------------------------------------------------------ nobody decided
    private int walk;
    private void consumed() {
        then(30, () -> { for (ServerPlayer p : players) Say.tell(p, "shell.unallocated.watchman.wakes", Say.LEAK); });
        then(40, () -> { sound(UnallocatedContent.RECLAIMER_ROAR, 4, 0.4F); for (ServerPlayer p : players) Say.tell(p, "scene.unallocated.stayed", Say.LEAK, p.getGameProfile().name()); });
        then(120, () -> { walk = 1; for (ServerPlayer p : players) Say.bar(p, "scene.unallocated.yours"); });
        then(50, () -> { for (ServerPlayer p : players) Say.tell(p, "scene.unallocated.missing", Say.LEAK); });
        then(24, () -> { for (ServerPlayer p : players) Say.scare(p); cover(0x200000, 2, 80, 10); });
    }
    /** What was just recorded of the player walks out of them and away. */
    private void away() {
        ServerPlayer p = players.getFirst(); var self = route.bodies.self(world(), p, p.blockPosition(), -90); double x = p.getX() + 1 + walk * 0.12, z = p.getZ() + 1.5;
        Bodies.place(self, x, Bodies.ground(world(), x, z, p.getY()), z, -90, 0); if (walk < 90) walk++;
    }
}
