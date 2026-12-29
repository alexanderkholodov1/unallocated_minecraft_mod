package org.unallocated.route;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.unallocated.audio.AudioSounds;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.route.RouteState.Fight;
import org.unallocated.route.RouteState.Traveler;

/**
 * From the moment it comes down until the ending. Losing is impossible while it hunts: a capture or a fall puts the
 * player back in the square and leaves it further away and slower to return. Only the countdown that runs while it is
 * stopped can end the game, and it is announced, always visible, and never runs while it is awake.
 *
 * <p>Balance in blocks per second: a player walks 4.3 and sprints 5.6; it charges at 5.0 when it lands, then walks 2.6 to 3.2. A thread takes 2.5 s to
 * fall on the spot it marks. A capture gives at least 8 s of rest.
 */
final class Showdown {
    static final int CORE = 32, COUNTDOWN = 150 * 20, NOTICE = 20 * 20, EACH_CAPTURE = 20 * 20, SLEEP = 40 * 20, FIRST_SLEEP = 50 * 20, CHARGE = 12 * 20;
    /** How far away it has to be for {@code kill} to work: typing always costs a run first. A person needs about 3 s to type it, standing still: 9 blocks. */
    static final double EARSHOT = 8;
    private static final double SIZE = 7;
    private final Route route; private final RouteState s; private final RandomSource random = RandomSource.create();
    private final List<Lash> lashes = new ArrayList<>(); private ServerBossEvent bar; private int rest, nextLash = 160, clock, struck, told, said;
    private record Lash(Vec3 at, int when) {}

    Showdown(Route route) { this.route = route; s = route.state; }

    private ServerLevel world() { return route.pocket(); }
    private void enter(Fight next) { s.fight = next; s.ticks = 0; lashes.clear(); s.setDirty(); }

    /** The first command at the third depth: it stops listening and comes down. */
    void call(ServerPlayer p) {
        if (s.fight != Fight.NONE) return;
        double a = random.nextDouble() * Math.PI * 2; gather(p);
        BlockPos plaza = s.place("plaza"); s.x = plaza.getX() + Math.cos(a) * 24; s.z = plaza.getZ() + Math.sin(a) * 24; s.y = plaza.getY() + 46;
        enter(Fight.LANDING);
        Say.title(p, Component.literal(s.knows(RouteState.NOOR) ? "RECLAIMER" : "reclaim").withColor(Say.RED), Component.empty(), 60); // the rest goes in the chat: a second line would lie over what ps has just answered
        told = said = 0; speak(List.of(p), Say.RED, "fight.unallocated.typing"); Say.line(p, "fight.unallocated.comes", Say.RED); AudioSounds.play(p, "threads", p.position());
        Say.sound(world(), p.blockPosition().above(20), UnallocatedContent.RECLAIMER_ROAR, 4, 0.5F);
    }
    /** The fight happens under the sky, in the square. Anyone inside the mine or far away is pulled there. */
    private void gather(ServerPlayer p) {
        BlockPos plaza = s.place("plaza");
        if (p.level() == world() && Math.hypot(p.getX() - plaza.getX(), p.getZ() - plaza.getZ()) < CORE - 2 && world().canSeeSky(p.blockPosition().above())) return;
        Say.cover(p, 0x300000, 2, 14, 16); toSquare(p); Say.line(p, "fight.unallocated.dragged", Say.RED);
    }
    /** Back on the paving, on the side furthest from it, facing it. */
    void toSquare(ServerPlayer p) {
        BlockPos plaza = s.place("plaza"); double dx = plaza.getX() - s.x, dz = plaza.getZ() - s.z, len = Math.max(1, Math.hypot(dx, dz));
        double x = plaza.getX() + 0.5 + dx / len * 13, z = plaza.getZ() + 0.5 + dz / len * 13, y = Bodies.ground(world(), x, z, plaza.getY() + 1);
        Say.move(p, world(), x, y, z, (float) Math.toDegrees(Math.atan2(dx, -dz)), 0);
    }

    // ------------------------------------------------------------------ what the player types
    /** Why {@code kill} does nothing yet, or null when it works. From up on a tower, or just after a capture, it always works. */
    String refusal(ServerPlayer p) {
        if (rest > 40 || p.getY() - s.y >= 5) return null;
        if (Math.hypot(p.getX() - s.x, p.getZ() - s.z) < EARSHOT) return "shell.unallocated.kill.near";
        return s.fight == Fight.HUNT && s.captures == 0 && s.ticks < CHARGE ? "shell.unallocated.kill.watching" : null;
    }
    void stop(ServerPlayer p) {
        s.stops++;
        if (s.fight == Fight.HUNT) { enter(Fight.HELD); s.countdown = COUNTDOWN + s.captures * EACH_CAPTURE; }
        s.awake = false; s.held = 0; lashes.clear(); s.known.add(RouteState.STOP); s.setDirty();
        Say.line(p, "fight.unallocated.sig.stop", Say.YELLOW, Console.PID);
        Say.sound(world(), BlockPos.containing(s.x, s.y + 4, s.z), UnallocatedContent.RECLAIMER_CLICK, 3, 0.3F);
        for (ServerPlayer each : route.dead()) { AudioSounds.stop(each); each.removeEffect(MobEffects.DARKNESS); Say.untitle(each); Say.line(each, "fight.unallocated.stopped.under", Say.YELLOW); choices(each); } // nothing in the middle of the screen: there are two lines to read and one to type
    }
    /** The two ways out, by what each one means: the number and the name are what was read in its files. */
    void choices(ServerPlayer p) {
        Say.line(p, "fight.unallocated.choose", Say.WHITE);
        Say.line(p, "fight.unallocated.choose.complete", Say.GREEN);
        Say.line(p, "fight.unallocated.choose.poison", Say.RED);
    }
    /** Either answer, however it is written. */
    boolean answer(ServerPlayer p, String line) {
        // "kill reclaim" is turning it off again, not writing its name among those it measures.
        if (Console.command(line.split(" ")[0]).equals("kill")) return false;
        if (line.matches("(.*\\D)?82(\\D.*)?")) { enter(Fight.COMPLETE); Say.line(p, "fight.unallocated.sig.order", Say.GREEN); }
        else if (java.util.Arrays.stream(line.split("[^a-z]+")).anyMatch(w -> w.length() >= 7 && Console.distance(w, "reclaimer") <= 2)) { enter(Fight.POISON); Say.line(p, "fight.unallocated.sig.name", Say.RED); }
        else return false;
        closeBar(); return true;
    }

    // ------------------------------------------------------------------ every tick
    void tick(List<ServerPlayer> players) {
        if (s.fight == Fight.NONE) return;
        clock++;
        switch (s.fight) {
            case COMPLETE -> { s.ticks++; complete(players); s.setDirty(); return; }
            case POISON -> { s.ticks++; poison(players); s.setDirty(); return; }
            case CONSUMED -> { s.ticks++; consumed(players); s.setDirty(); return; }
            default -> { }
        }
        List<ServerPlayer> prey = players.stream().filter(p -> p.isAlive() && p.level() == world() && route.traveler(p).dead).toList();
        if (prey.isEmpty()) return; // nobody to hunt: everything waits
        s.ticks++; s.setDirty();
        ServerPlayer p = prey.stream().min(java.util.Comparator.comparingDouble(q -> Math.hypot(q.getX() - s.x, q.getZ() - s.z))).get();
        for (ServerPlayer each : prey) if (each.getY() < s.place("plaza").getY() - 28) { Say.cover(each, 0, 2, 8, 12); toSquare(each); Say.line(each, "fight.unallocated.void", Say.RED); }
        if (s.fight == Fight.HELD && !s.awake) { held(prey); return; }
        if (s.fight == Fight.LANDING) { land(prey); return; }
        hunt(p, prey); if (s.fight == Fight.HELD) showBar(prey); else measure(p, prey);
    }
    private void land(List<ServerPlayer> prey) {
        double floor = floor(); s.y = Math.max(floor, s.y - (s.y - floor > 12 ? 0.7 : 0.35)); body();
        if (s.ticks % 14 == 0) Say.sound(world(), BlockPos.containing(s.x, s.y, s.z), UnallocatedContent.THREAD_VIBRATE, 3, 0.4F + s.ticks / 200F);
        if (s.y > floor) return;
        for (ServerPlayer p : prey) { p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 60, 0, true, false)); AudioSounds.play(p, "ambient", p.position()); }
        Say.sound(world(), BlockPos.containing(s.x, s.y, s.z), UnallocatedContent.RECLAIMER_ROAR, 5, 0.45F);
        world().sendParticles(ParticleTypes.EXPLOSION, s.x, s.y + 1, s.z, 12, 3, 0.5, 3, 0); enter(Fight.HUNT); rest = 40;
    }
    private double floor() { return Bodies.ground(world(), s.x, s.z, world().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(s.x), (int) Math.floor(s.z)) + 1); }
    private void body() {
        var giant = route.bodies.giant(world(), s.x, s.y, s.z, SIZE); ServerPlayer near = (ServerPlayer) world().getNearestPlayer(giant, 120);
        if (near != null) Bodies.face(giant, near);
        route.bodies.faces(world(), s.x, s.y, s.z, near, clock);
    }

    private void hunt(ServerPlayer p, List<ServerPlayer> prey) {
        double dx = p.getX() - s.x, dz = p.getZ() - s.z, dist = Math.max(0.01, Math.hypot(dx, dz)), plaza = s.place("plaza").getY();
        double floor = floor(); if (floor > plaza - 14) s.y += Math.clamp(floor - s.y, -0.6, 0.45);
        double speed = Math.min(0.16, 0.13 + s.ticks / 36000.0) * Math.max(0.6, 1 - s.captures * 0.08);
        if (s.fight == Fight.HUNT && s.captures == 0 && s.ticks < CHARGE) speed = 0.25;
        boolean above = p.getY() - s.y >= 5; // under a tower it stops where its face can be seen
        if (rest > 0) rest--; else if (dist > (above ? 7 : 3)) { s.x += dx / dist * Math.min(speed, dist); s.z += dz / dist * Math.min(speed, dist); }
        body();
        if (rest == 0 && dist < 4 && !above) { capture(p); return; }
        if (--nextLash <= 0) {
            tip(prey, 1, "fight.unallocated.tip.red"); lashes.add(new Lash(p.position(), clock + 50)); nextLash = above ? 100 : 170; Say.sound(world(), p.blockPosition(), UnallocatedContent.THREAD_VIBRATE, 2, 0.6F);
        }
        for (Iterator<Lash> it = lashes.iterator(); it.hasNext();) {
            Lash l = it.next();
            if (clock % 2 == 0) {
                world().sendParticles(new DustParticleOptions(0xFF1020, 1.6F), l.at.x, l.at.y + 0.1, l.at.z, 14, 0.8, 0.02, 0.8, 0);
                for (int y = 1; y < 26; y += 3) world().sendParticles(new DustParticleOptions(0x8A1020, 1.0F), l.at.x, l.at.y + y, l.at.z, 1, 0.05, 0.3, 0.05, 0);
            }
            if (clock < l.when) continue;
            it.remove(); world().sendParticles(ParticleTypes.EXPLOSION, l.at.x, l.at.y + 0.5, l.at.z, 3, 0.5, 0.5, 0.5, 0);
            Say.sound(world(), BlockPos.containing(l.at), UnallocatedContent.THREAD_SNAP, 2.5F, 0.5F);
            for (ServerPlayer each : prey) if (each.position().distanceTo(l.at) < 1.7 && clock > struck) {
                // A thread hurts by throwing you, never by ending anything: up on a tower it throws you off.
                struck = clock + 40; double a = random.nextDouble() * Math.PI * 2; each.push(Math.cos(a) * 1.1, 0.55, Math.sin(a) * 1.1);
                each.connection.send(new ClientboundSetEntityMotionPacket(each)); Say.cover(each, 0x550000, 1, 3, 8);
            }
        }
        crumble();
        if (s.ticks % 24 == 0) for (ServerPlayer each : prey) Say.sound(world(), each.blockPosition(), UnallocatedContent.HEARTBEAT, 0.9F, (float) Math.clamp(1.5 - dist / 60, 0.8, 1.5));
        if (s.ticks % 900 == 870) Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.RECLAIMER_ROAR, 4, 0.7F);
    }
    /** While it hunts, what it is doing is on screen: it measures, and the number climbs as it comes closer. */
    private void measure(ServerPlayer p, List<ServerPlayer> prey) {
        double far = Math.hypot(p.getX() - s.x, p.getZ() - s.z);
        int fear = (int) Math.clamp(40 + s.captures * 12 + s.ticks / 120.0 + Math.max(0, 40 - far) * 1.6, 20, 136);
        if (bar == null) bar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        for (ServerPlayer each : prey) bar.addPlayer(each);
        if (s.ticks % 5 == 0) { bar.setColor(BossEvent.BossBarColor.RED); bar.setName(Component.translatable("fight.unallocated.bar", fear)); bar.setProgress(Math.clamp(fear / 137F, 0, 1)); }
        // One thing at a time, each when it is of use.
        if (far < 11) { tip(prey, 2, "fight.unallocated.tip.near"); if (s.ticks % 60 == 0) for (ServerPlayer each : prey) { Say.screen(each, "FOV", 20, random.nextBoolean() ? 3 : -3); Say.screen(each, "SENSITIVITY", 20, random.nextBoolean() ? 2 : -2); } }
        if (s.ticks > 300) tip(prey, 4, "fight.unallocated.tip.kill");
        if (s.captures > 0) tip(prey, 8, "fight.unallocated.tip.tower");
        // It talks while it hunts, worse every time.
        if (s.ticks % 360 == 200) speak(prey, Say.RED, "fight.unallocated.says." + Math.min(3, said++));
    }
    private void tip(List<ServerPlayer> prey, int bit, String key) {
        if ((told & bit) != 0) return;
        told |= bit; for (ServerPlayer p : prey) Say.line(p, key, Say.YELLOW);
    }
    private void capture(ServerPlayer p) {
        s.captures++; rest = 160 + 40 * s.captures; lashes.clear(); if (s.fight == Fight.HELD) s.countdown += EACH_CAPTURE;
        Say.scare(p); Say.cover(p, 0x300000, 1, 16, 16);
        BlockPos plaza = s.place("plaza"); double a = random.nextDouble() * Math.PI * 2;
        s.x = plaza.getX() + Math.cos(a) * 27; s.z = plaza.getZ() + Math.sin(a) * 27; s.y = floor(); toSquare(p); body();
        Say.line(p, s.fight == Fight.HELD ? "fight.unallocated.captured.time" : "fight.unallocated.captured", Say.RED);
    }
    /** The world comes down around the square, never in it, and never the two towers. */
    private void crumble() {
        BlockPos plaza = s.place("plaza");
        for (int i = 0; i < 2; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = CORE + 1 + random.nextDouble() * 34; int x = plaza.getX() + (int) (Math.cos(a) * r), z = plaza.getZ() + (int) (Math.sin(a) * r);
            int top = world().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1; if (top < 40) continue;
            for (int y = top; y > 40 && y > top - 26; y--) {
                BlockPos pos = new BlockPos(x, y, z); var state = world().getBlockState(pos); if (state.isAir()) continue;
                if (y == top && state.isSolidRender()) FallingBlockEntity.fall(world(), pos, state); else world().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            world().sendParticles(ParticleTypes.LARGE_SMOKE, x + 0.5, top + 1, z + 0.5, 6, 0.4, 0.6, 0.4, 0.02);
            if (random.nextInt(5) == 0) world().playSound(null, new BlockPos(x, top, z), SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.BLOCKS, 0.7F, 0.5F);
        }
    }

    private void held(List<ServerPlayer> prey) {
        s.held++; body();
        if (s.held % 70 == 0) Say.sound(world(), BlockPos.containing(s.x, s.y + 4, s.z), UnallocatedContent.RECLAIMER_BREATH, 2.5F, 0.6F);
        if (s.ticks > NOTICE) s.countdown--;
        HoldClock clock = holding(); int left = clock.forGood();
        if (clock.again() == 80) Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.RECLAIMER_ROAR, 3, 0.5F);
        if (left <= 20 * 20 && left % 20 == 0) for (ServerPlayer p : prey) p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), net.minecraft.sounds.SoundSource.MASTER, 1, 0.8F);
        if (left <= 0) { closeBar(); enter(Fight.CONSUMED); return; }
        if (clock.again() == 0) {
            s.awake = true; rest = 50; nextLash = 120;
            for (ServerPlayer p : prey) { Say.title(p, Component.translatable("fight.unallocated.woke").withColor(Say.RED), Component.empty(), 60); Say.line(p, "fight.unallocated.sig.wake", Say.RED, Console.PID); Say.line(p, "fight.unallocated.woke.under", Say.RED); AudioSounds.play(p, "threads", p.position()); }
        }
        showBar(prey);
    }
    private HoldClock holding() { return new HoldClock(s.countdown, s.held, s.stops <= 1 ? FIRST_SLEEP : SLEEP, NOTICE - s.ticks); }
    /** The bar empties when the time to type is over, and its text gives that moment first. */
    private void showBar(List<ServerPlayer> prey) {
        if (bar == null) bar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
        for (ServerPlayer p : prey) bar.addPlayer(p);
        HoldClock clock = holding(); int left = HoldClock.seconds(clock.forGood());
        if (s.awake) {
            bar.setName(Component.translatable("fight.unallocated.paused", left)); bar.setColor(BossEvent.BossBarColor.PURPLE);
            bar.setProgress(Math.clamp(s.countdown / (float) (COUNTDOWN + s.captures * EACH_CAPTURE), 0, 1)); return;
        }
        boolean last = clock.again() < 0; bar.setProgress(clock.share()); bar.setColor(last ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW);
        bar.setName(last ? Component.translatable("fight.unallocated.left", left) : Component.translatable("fight.unallocated.again", HoldClock.seconds(clock.again()), left));
    }
    void closeBar() { if (bar != null) bar.removeAllPlayers(); bar = null; }
    void leave(ServerPlayer p) { if (bar != null) bar.removePlayer(p); }

    // ------------------------------------------------------------------ the three endings
    private static void speak(List<ServerPlayer> players, int color, String key) { for (ServerPlayer p : players) p.sendSystemMessage(Component.literal("<Reclaimer> ").append(Component.translatable(key)).withColor(color)); }
    private static final int[] FREED = {40, 120, 200, 280}, AFTER = {620, 680};
    private void complete(List<ServerPlayer> players) {
        int t = s.ticks;
        if (t == 1) kneelBeforeThem(players);
        // The three it took step out of it, one with each thing it says, and stand in front of you.
        if (t < 405 && t >= FREED[0] && !players.isEmpty()) route.bodies.stand(world(), players.getFirst(), Math.min(3, 1 + (t - FREED[0]) / 60));
        for (int i = 0; i < FREED.length; i++) if (t == FREED[i]) speak(players, Say.WHITE, "scene.unallocated.complete." + i);
        for (int i = 0; i < AFTER.length; i++) if (t == AFTER[i]) speak(players, 0xFFFFFF, "scene.unallocated.after." + i);
        if (t == 1) for (ServerPlayer p : players) { AudioSounds.stop(p); p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, net.minecraft.sounds.SoundSource.MASTER, 1, 1); }
        if (t < 400) {
            // It kneels into the ground and comes apart into its own threads, while the others go out one by one.
            if (t > 40) s.y -= 0.025; route.bodies.giant(world(), s.x, s.y, s.z, SIZE).setDeltaMovement(Vec3.ZERO); route.bodies.turnGiant(route.bodies.giant().getYRot(), Math.min(60, t * 0.3F));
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
        leave(players, t, 470, 45);
        if (t == 780) route.finish(players, "COMPLETE");
    }
    private static void leave(List<ServerPlayer> players, int t, int from, int apart) {
        String[] friends = {"Kai", "Zuri", "Noor"};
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
        var giant = route.bodies.giant(world(), s.x, s.y, s.z, SIZE); if (!players.isEmpty()) Bodies.face(giant, players.getFirst());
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
        leave(players, t, 385, 22);
        for (int i = 0; i < 3; i++) if (t == 470 + i * 90) speak(players, Say.RED, "scene.unallocated.poison." + i);
        if (t == 760) for (ServerPlayer p : players) Say.cover(p, 0xFFFFFF, 40, 40, 1);
        if (t == 800) route.finish(players, "POISON");
    }
    private void consumed(List<ServerPlayer> players) {
        int t = s.ticks; ServerPlayer p = players.stream().filter(q -> q.level() == world()).findFirst().orElse(null); if (p == null) return;
        if (t == 1) { s.x = p.getX(); s.z = p.getZ(); s.y = p.getY() + 16; Say.line(p, "fight.unallocated.sig.restart", Say.RED); }
        s.x += (p.getX() - s.x) * 0.3; s.z += (p.getZ() - s.z) * 0.3; s.y = Math.max(p.getY() + 1, s.y - 0.6); body();
        if (t == 24) for (ServerPlayer each : players) { Say.scare(each); Say.cover(each, 0x300000, 2, 80, 10); }
        if (t == 70) route.finish(players, "CONSUMED");
    }
}
