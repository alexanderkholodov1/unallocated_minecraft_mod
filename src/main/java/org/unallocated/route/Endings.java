package org.unallocated.route;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.unallocated.audio.AudioSounds;
import org.unallocated.content.UnallocatedContent;

/** The four ways it ends, played out in the game before the closing text. One thing happens at a time. */
final class Endings {
    private final Route route; private final RouteState s; private final RandomSource random = RandomSource.create();
    Endings(Route route) { this.route = route; s = route.state; }
    private ServerLevel world() { return route.pocket(); }
    void tick(List<ServerPlayer> players) {
        if (s.ticks == 1) route.fight.closeBar();
        switch (s.fight) { case COMPLETE -> complete(players); case KILLED -> killed(players); case POISON -> poison(players); default -> consumed(players); }
    }
    /** Cut off in the middle of a word. They can leave; nobody has erased what was recorded of them. */
    private void killed(List<ServerPlayer> players) {
        int t = s.ticks; if (t == 1) kneelBeforeThem(players);
        if (t == 40) Showdown.speak(players, Say.RED, "scene.unallocated.killed.0");
        if (t == 90) { route.bodies.clearGiant(); Bodies.clearThreads(world()); for (ServerPlayer p : players) AudioSounds.stop(p); }
        if (t == 170) for (ServerPlayer p : players) p.sendSystemMessage(Component.literal("<Noor> ").append(Component.translatable("scene.unallocated.killed.1")).withColor(0xFFFFFF));
        leave(players, t, 240, 40, false);
        if (t == 360) for (ServerPlayer p : players) Say.cover(p, 0, 20, 30, 40);
        if (t == 385) dawn(players);
        if (t == 480) for (ServerPlayer p : players) p.sendSystemMessage(Component.literal("<Kai> ").append(Component.translatable("route.unallocated.kai")).withColor(Say.GREY));
        if (t > 430 && t % 14 == 0) for (ServerPlayer p : players) p.level().playSound(null, p.blockPosition().offset(14, 0, 4), SoundEvents.STONE_HIT, net.minecraft.sounds.SoundSource.BLOCKS, 1.4F, 0.7F);
        if (t == 600) route.finish(players, "KILLED");
    }
    private void dawn(List<ServerPlayer> players) {
        BlockPos spawn = s.place("spawn"); var server = world().getServer(); server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 23200");
        for (ServerPlayer p : players) { route.wake(p); Say.move(p, server.overworld(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, -90, 0); }
    }
    private static final int[] FREED = {40, 110, 180, 250, 320}, AFTER = {700, 760};
    private void complete(List<ServerPlayer> players) {
        int t = s.ticks;
        if (t == 1) kneelBeforeThem(players);
        // The three it took step out of it, one with each thing it says, and stand in front of you.
        if (t < 405 && t >= FREED[0] && !players.isEmpty()) route.bodies.stand(world(), players.getFirst(), Math.min(3, 1 + (t - FREED[0]) / 60));
        for (int i = 0; i < FREED.length; i++) if (t == FREED[i]) Showdown.speak(players, Say.WHITE, "scene.unallocated.complete." + i, s.limit);
        for (int i = 0; i < AFTER.length; i++) if (t == AFTER[i]) Showdown.speak(players, 0xFFFFFF, "scene.unallocated.after." + i);
        if (t == 1) for (ServerPlayer p : players) { AudioSounds.stop(p); p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, net.minecraft.sounds.SoundSource.MASTER, 1, 1); }
        if (t < 400) {
            // It kneels into the ground and comes apart into its own threads, while the others go out one by one.
            if (t > 40) s.y -= 0.025; route.bodies.giant(world(), s.x, s.y, s.z, Showdown.SIZE).setDeltaMovement(Vec3.ZERO); route.bodies.turnGiant(route.bodies.giant().getYRot(), Math.min(60, t * 0.3F));
            if (t % 4 == 0) world().sendParticles(new DustParticleOptions(t > 260 ? 0xE8E8E8 : 0x8A1020, 2), s.x, s.y + 5, s.z, 40, 2.5, 5, 2.5, 0.02);
            if (t % 50 == 0) { Say.sound(world(), BlockPos.containing(s.x, s.y + 4, s.z), UnallocatedContent.THREAD_SNAP, 2, 1.6F); var threads = world().getEntities(UnallocatedContent.THREAD_ENTITY, e -> true); for (int i = 0; i < threads.size() / 2; i++) threads.get(i).discard(); }
        }
        if (t == 370) for (ServerPlayer p : players) Say.cover(p, 0xFFFFFF, 30, 40, 60);
        if (t == 405) {
            route.bodies.clear(); Bodies.clearThreads(world()); BlockPos spawn = s.place("spawn"); var server = world().getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 23200");
            for (ServerPlayer p : players) { route.wake(p); Say.move(p, server.overworld(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, -90, 0); }
        }
        if (t == 430) for (ServerPlayer p : players) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.MUSIC_DISC_CAT.value(), net.minecraft.sounds.SoundSource.RECORDS, 4, 1);
            Say.title(p, Component.translatable("scene.unallocated.dawn"), Component.empty(), 50);
        }
        // Your friends go one by one.
        leave(players, t, 500, 60, true);
        if (t == 860) route.finish(players, "COMPLETE");
    }
    private static void leave(List<ServerPlayer> players, int t, int from, int apart, boolean words) {
        String[] friends = {"Kai", "Zuri", "Noor"};
        for (int i = 0; words && i < friends.length; i++) if (t == from + i * apart - 40) for (ServerPlayer p : players) p.sendSystemMessage(Component.literal("<" + friends[i] + "> ").append(Component.translatable("scene.unallocated.leaves." + i)).withColor(0xFFFFFF));
        for (int i = 0; i < friends.length; i++) if (t == from + i * apart) for (ServerPlayer p : players) {
            FakeRoster.remove(p, friends[i]); p.sendSystemMessage(Component.translatable("multiplayer.player.left", friends[i]).withColor(Say.YELLOW));
        }
    }
    /** Wherever it was stopped, the end happens in the middle of the square and in front of the eyes. */
    private void kneelBeforeThem(List<ServerPlayer> players) {
        BlockPos plaza = s.place("plaza");
        s.x = plaza.getX() + 0.5; s.z = plaza.getZ() + 0.5; s.y = Bodies.ground(world(), s.x, s.z, plaza.getY() + 1);
        // From the road in, where nothing stands between: the stall and the bed are to one side.
        double west = plaza.getX() - 12.5; int beside = 0;
        for (ServerPlayer p : players) { double z = s.z + 1.5 * (beside++); Say.move(p, world(), west, Bodies.ground(world(), west, z, plaza.getY() + 1), z, -90, -12); }
        var giant = route.bodies.giant(world(), s.x, s.y, s.z, Showdown.SIZE); if (!players.isEmpty()) Bodies.face(giant, players.getFirst());
        route.bodies.clearFaces();
    }
    private void poison(List<ServerPlayer> players) {
        int t = s.ticks;
        if (t == 1) for (ServerPlayer p : players) { AudioSounds.stop(p); Say.screen(p, "GAMMA", 50, 1); }
        if (t == 36) for (ServerPlayer p : players) Say.cover(p, 0xFFFFFF, 30, 40, 40);
        if (t == 70) {
            route.bodies.clear(); Bodies.clearThreads(world());
            for (int x = -10; x <= 10; x++) for (int y = 199; y <= 215; y++) for (int z = -10; z <= 10; z++) {
                boolean rim = Math.abs(x) == 10 || Math.abs(z) == 10 || y == 199 || y == 215;
                world().setBlock(new BlockPos(x, y, z), (!rim ? Blocks.AIR : y == 215 ? Blocks.SEA_LANTERN : Blocks.CONCRETE.pick(DyeColor.WHITE)).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            s.x = 0.5; s.y = 200; s.z = -1.5;
            for (ServerPlayer p : players) { route.wake(p); p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 2400, 0, true, false)); Say.move(p, world(), 0.5, 200, 8.5, 180, 0); }
        }
        if (t >= 70) {
            // Lucid enough to look for itself, too broken to find anything.
            var giant = route.bodies.giant(world(), s.x + random.nextGaussian() * 0.12, 200, s.z + random.nextGaussian() * 0.12, 2.2);
            if (t % 3 == 0) route.bodies.turnGiant(random.nextInt(360) - 180, random.nextInt(120) - 60);
            if (t % 9 == 0) world().sendParticles(new DustParticleOptions(0x8A1020, 1.5F), giant.getX(), 203, giant.getZ(), 20, 1.5, 2, 1.5, 0.05);
            if (t % 13 == 0) Say.sound(world(), giant.blockPosition(), random.nextBoolean() ? UnallocatedContent.RECLAIMER_CLICK : UnallocatedContent.RECLAIMER_WHISPER, 1.6F, 0.5F + random.nextFloat());
        }
        for (int i = 0; i < 5; i++) if (t == 130 + i * 55) for (ServerPlayer p : players) Say.line(p, "scene.unallocated.poison.log." + i, Say.GREY);
        // With nobody left that it can measure, it has no use for them: they are seen leaving, as in the other ending.
        leave(players, t, 385, 22, false);
        for (int i = 0; i < 3; i++) if (t == 470 + i * 90) Showdown.speak(players, Say.RED, "scene.unallocated.poison." + i);
        if (t == 760) for (ServerPlayer p : players) Say.cover(p, 0xFFFFFF, 40, 40, 1);
        if (t == 800) route.finish(players, "POISON");
    }
    private void consumed(List<ServerPlayer> players) {
        int t = s.ticks; ServerPlayer p = players.stream().filter(q -> q.level() == world()).findFirst().orElse(null); if (p == null) return;
        if (t == 1) { s.x = p.getX(); s.z = p.getZ(); s.y = p.getY() + 16; Say.line(p, "shell.unallocated.watchman.wakes", Say.RED); Say.line(p, "scene.unallocated.stayed", Say.RED, p.getGameProfile().name()); }
        if (t > 50) { s.x += (p.getX() - s.x) * 0.3; s.z += (p.getZ() - s.z) * 0.3; s.y = Math.max(p.getY() + 1, s.y - 0.6); } Bodies.face(route.bodies.giant(world(), s.x, s.y, s.z, Showdown.SIZE), p);
        if (t == 84) for (ServerPlayer each : players) { Say.scare(each); Say.cover(each, 0x300000, 2, 80, 10); }
        if (t == 130) route.finish(players, "CONSUMED");
    }
}
