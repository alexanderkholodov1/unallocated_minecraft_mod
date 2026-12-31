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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.unallocated.audio.AudioSounds;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.route.RouteState.Fight;

/**
 * The third visit, from the talk to the one order that ends it. Losing is impossible until then: a capture or a fall gives the square back, in the same stage.
 * Only the silence has a clock, it is always on screen, and the first time it runs out it costs a stage and not the game.
 *
 * <p>Balance in blocks per second: a player walks 4.3 and sprints 5.6; it charges at 5.0 at first, then walks 2.6 to 3.2. A blow takes 2.5 s to
 * fall on the spot it marks. A capture gives at least 8 s of rest.
 */
final class Showdown {
    static final int CORE = 32, COUNTDOWN = 90 * 20, SHORTER = 60 * 20, NOTICE = 20 * 20, CHARGE = 12 * 20, WORDS = 4, BLOWS = 5, STRINGS = 5;
    /** Everybody's fear was measured. The player's is the lowest, so any limit up to it lets all of them out. */
    static final int LOWEST = 83;
    /** How far away it has to be for {@code kill} to work: a person needs about 3 s to type it, standing still. */
    static final double EARSHOT = 8;
    static final double SIZE = 7;
    private final Route route; private final RouteState s; private final RandomSource random = RandomSource.create(); private final Endings endings;
    private final List<Lash> lashes = new ArrayList<>(); private ServerBossEvent bar; private int rest, nextLash = 160, clock, struck, told, said;
    private record Lash(Vec3 at, int when) {}

    Showdown(Route route) { this.route = route; s = route.state; endings = new Endings(route); }

    private ServerLevel world() { return route.pocket(); }
    private void enter(Fight next) { s.fight = next; s.ticks = s.count = 0; lashes.clear(); closeBar(); s.setDirty(); org.unallocated.UnallocatedMod.LOGGER.info("UNALLOCATED stage={}", next); }

    // ------------------------------------------------------------------ the talk
    /** It waits over the square and does not attack. */
    void begin(ServerPlayer p) {
        BlockPos plaza = s.place("plaza"); s.x = plaza.getX() + 0.5; s.z = plaza.getZ() + 0.5; s.y = Bodies.ground(world(), s.x, s.z, plaza.getY() + 1); told = said = 0; rest = 0;
        enter(Fight.TALK); Say.cover(p, 0, 1, 10, 24); toSquare(p); route.shears(p); speak(List.of(p), Say.RED, "talk.unallocated.open");
    }
    void talk(ServerPlayer p, String raw, String line) {
        Say.raw(p, "<" + p.getGameProfile().name() + "> " + raw, Say.WHITE);
        if (Console.command(line.split(" ")[0]).equals("kill")) { Say.line(p, "shell.unallocated.kill.felt", Say.RED); s.ticks = 0; return; }
        if (s.count >= WORDS) { if (s.ticks > 80) answered(); return; }
        speak(List.of(p), Say.RED, "talk.unallocated.any." + s.count % 3); s.count++; s.ticks = 0; s.setDirty();
    }
    private void answered() { if (s.count == WORDS) { s.count++; s.ticks = 0; s.setDirty(); } }
    private void talking(List<ServerPlayer> prey) {
        body(); String name = prey.getFirst().getGameProfile().name();
        if (s.count < WORDS) { if (s.ticks > 1200) { s.count = WORDS; s.ticks = 0; } return; }
        if (s.count == WORDS) { if (s.ticks == 80) speak(prey, Say.RED, "talk.unallocated.ask"); if (s.ticks > 700) answered(); return; }
        if (s.ticks == 20) speak(prey, Say.RED, "talk.unallocated.measured", name, LOWEST);
        if (s.ticks == 80) speak(prey, Say.RED, "talk.unallocated.short");
        if (s.ticks < 140) return;
        enter(Fight.MEASURE); rest = 30; Say.sound(world(), BlockPos.containing(s.x, s.y, s.z), UnallocatedContent.RECLAIMER_ROAR, 5, 0.45F);
        for (ServerPlayer p : prey) AudioSounds.play(p, "threads", p.position());
    }

    /** Back on the paving, on the side furthest from it, facing it. */
    void toSquare(ServerPlayer p) {
        BlockPos plaza = s.place("plaza"); double dx = plaza.getX() - s.x, dz = plaza.getZ() - s.z, len = Math.max(1, Math.hypot(dx, dz));
        double x = plaza.getX() + 0.5 + dx / len * 13, z = plaza.getZ() + 0.5 + dz / len * 13, y = Bodies.ground(world(), x, z, plaza.getY() + 1);
        Say.move(p, world(), x, y, z, (float) Math.toDegrees(Math.atan2(dx, -dz)), 0);
    }

    // ------------------------------------------------------------------ what the player does to it
    /** A thread was cut. Only while it pulls the strings does that take something from it. */
    void cut(ServerPlayer p) {
        if (s.fight != Fight.PUPPETS) { if (s.fight == Fight.NONE || s.fight == Fight.MEASURE) Say.line(p, "route.unallocated.cut", Say.RED); return; }
        s.count++; s.setDirty(); Say.line(p, "fight.unallocated.cut", Say.YELLOW, Math.max(0, STRINGS - s.count)); if (s.count < STRINGS) return;
        enter(Fight.BLIND); rest = 60; speak(List.of(p), Say.RED, "fight.unallocated.blind"); Say.line(p, "fight.unallocated.blind.under", Say.YELLOW);
    }
    void kill(ServerPlayer p, int number) {
        if (number == Console.WATCHMAN || s.fight != Fight.BLIND) { Say.line(p, "shell.unallocated.kill.felt", Say.RED); return; } // the threads still tell the watchman
        if (rest <= 40 && p.getY() - s.y < 5 && Math.hypot(p.getX() - s.x, p.getZ() - s.z) < EARSHOT) { Say.line(p, "shell.unallocated.kill.near", Say.RED); return; }
        stop();
    }
    private void stop() {
        enter(Fight.SILENCE); s.countdown = s.wakes == 0 ? COUNTDOWN : SHORTER;
        Say.sound(world(), BlockPos.containing(s.x, s.y + 4, s.z), UnallocatedContent.RECLAIMER_CLICK, 3, 0.3F);
        for (ServerPlayer each : route.dead()) { AudioSounds.stop(each); each.removeEffect(MobEffects.DARKNESS); Say.untitle(each); Say.line(each, "fight.unallocated.stopped", Say.YELLOW); if (s.wakes > 0) Say.line(each, "fight.unallocated.last", Say.RED); }
    }
    void choices(ServerPlayer p) { for (String way : new String[] {"limite", "kill", "medir"}) Say.line(p, "fight.unallocated.choose." + way, Say.WHITE); }
    /** The one order, however it is written. Returns false when the line is something else. */
    boolean order(ServerPlayer p, String line) {
        String command = Console.command(line.split(" ")[0]); int number = Console.number(line);
        if (command.equals("kill") || command.isEmpty() && number >= Console.PID) {
            if (number == Console.WATCHMAN || number < 0 && line.contains("vigil")) { close(Fight.KILLED); return true; }
            if (number == Console.PID || Console.named(line)) { Say.line(p, "shell.unallocated.kill.already", Say.GREY); choices(p); return true; }
            return false;
        }
        if (!Console.isOrder(line)) return false;
        if (Console.named(line)) { close(Fight.POISON); return true; }
        if (command.equals("medir")) { Say.line(p, "shell.unallocated.medir.wrong", Say.RED); return true; }
        if (number < 0) { Say.line(p, "shell.unallocated.limite.which", Say.RED); return true; }
        if (number > LOWEST) { Say.line(p, number > 100 ? "shell.unallocated.limite.nobody" : "shell.unallocated.limite.you", Say.RED, LOWEST); return true; }
        s.limit = number; close(Fight.COMPLETE); return true;
    }
    private void close(Fight ending) { enter(ending); }
    /** Building and tests: straight to a stage. */
    void jump(ServerPlayer p, Fight stage) { if (stage == Fight.SILENCE) stop(); else if (stage != Fight.TALK) enter(stage); }

    // ------------------------------------------------------------------ every tick
    void tick(List<ServerPlayer> players) {
        if (s.fight == Fight.NONE) return;
        clock++;
        if (route.ending()) { s.ticks++; s.setDirty(); endings.tick(players); return; }
        List<ServerPlayer> prey = players.stream().filter(p -> p.isAlive() && p.level() == world() && route.traveler(p).dead).toList();
        if (prey.isEmpty()) return; // nobody to hunt: everything waits
        s.ticks++; s.setDirty();
        ServerPlayer p = prey.stream().min(java.util.Comparator.comparingDouble(q -> Math.hypot(q.getX() - s.x, q.getZ() - s.z))).get();
        for (ServerPlayer each : prey) if (each.getY() < s.place("plaza").getY() - 28) { Say.cover(each, 0, 2, 8, 12); toSquare(each); }
        switch (s.fight) {
            case TALK -> talking(prey);
            case SILENCE -> silence(prey);
            default -> { hunt(p, prey); if (s.fight == Fight.MEASURE || s.fight == Fight.PUPPETS || s.fight == Fight.BLIND) measure(p, prey); }
        }
    }
    private double floor() { return Bodies.ground(world(), s.x, s.z, world().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(s.x), (int) Math.floor(s.z)) + 1); }
    private void body() {
        var giant = route.bodies.giant(world(), s.x, s.y, s.z, SIZE); ServerPlayer near = (ServerPlayer) world().getNearestPlayer(giant, 120);
        if (near != null) Bodies.face(giant, near);
        if (s.fight != Fight.TALK && s.fight != Fight.SILENCE) route.bodies.faces(world(), s.x, s.y, s.z, near, clock); else route.bodies.clearFaces();
    }

    private void hunt(ServerPlayer p, List<ServerPlayer> prey) {
        double dx = p.getX() - s.x, dz = p.getZ() - s.z, dist = Math.max(0.01, Math.hypot(dx, dz)), plaza = s.place("plaza").getY();
        double floor = floor(); if (floor > plaza - 14) s.y += Math.clamp(floor - s.y, -0.6, 0.45);
        double speed = Math.min(0.16, 0.13 + s.ticks / 36000.0) * Math.max(0.6, 1 - s.captures * 0.08);
        if (s.fight == Fight.MEASURE && s.captures == 0 && s.ticks < CHARGE) speed = 0.25;
        if (s.fight == Fight.PUPPETS) speed *= 0.6; // it is busy with its strings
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
            boolean hit = false;
            for (ServerPlayer each : prey) if (each.position().distanceTo(l.at) < 1.7 && clock > struck) {
                hit = true;
                // A thread hurts by throwing you, never by ending anything: up on a tower it throws you off.
                struck = clock + 40; double a = random.nextDouble() * Math.PI * 2; each.push(Math.cos(a) * 1.1, 0.55, Math.sin(a) * 1.1);
                each.connection.send(new ClientboundSetEntityMotionPacket(each)); Say.cover(each, 0x550000, 1, 3, 8);
            }
            if (!hit && s.fight == Fight.MEASURE && ++s.count >= BLOWS) { enter(Fight.PUPPETS); rest = 60; for (ServerPlayer each : prey) Say.line(each, "fight.unallocated.puppets", Say.RED); return; }
        }
        crumble();
        if (s.ticks % 24 == 0) for (ServerPlayer each : prey) Say.sound(world(), each.blockPosition(), UnallocatedContent.HEARTBEAT, 0.9F, (float) Math.clamp(1.5 - dist / 60, 0.8, 1.5));
        if (s.ticks % 900 == 870) Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.RECLAIMER_ROAR, 4, 0.7F);
    }
    /** While it hunts, what it is doing is on screen: it measures, and the number climbs as it comes closer. */
    private void measure(ServerPlayer p, List<ServerPlayer> prey) {
        double far = Math.hypot(p.getX() - s.x, p.getZ() - s.z);
        int fear = (int) Math.clamp(40 + s.captures * 12 + s.ticks / 120.0 + Math.max(0, 40 - far) * 1.6, 20, 100);
        if (bar == null) bar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        for (ServerPlayer each : prey) bar.addPlayer(each);
        if (s.ticks % 5 == 0) { bar.setColor(BossEvent.BossBarColor.RED); bar.setName(Component.translatable("fight.unallocated.bar", fear)); bar.setProgress(Math.clamp(fear / 100F, 0, 1)); }
        // One thing at a time, each when it is of use.
        if (far < 11) { tip(prey, 2, "fight.unallocated.tip.near"); if (s.ticks % 60 == 0) for (ServerPlayer each : prey) { Say.screen(each, "FOV", 20, random.nextBoolean() ? 1 : -1); Say.screen(each, "SENSITIVITY", 20, random.nextBoolean() ? 1 : -1); } }
        if (s.fight == Fight.PUPPETS) tip(prey, 4, "fight.unallocated.tip.threads");
        if (s.fight == Fight.BLIND) tip(prey, 8, "fight.unallocated.tip.tower");
        // It talks while it hunts, worse every time.
        if (s.ticks % 360 == 200) speak(prey, Say.RED, "fight.unallocated.says." + Math.min(3, said++));
    }
    private void tip(List<ServerPlayer> prey, int bit, String key) {
        if ((told & bit) != 0) return;
        told |= bit; for (ServerPlayer p : prey) Say.line(p, key, Say.YELLOW);
    }
    private void capture(ServerPlayer p) {
        s.captures++; rest = 160 + 40 * s.captures; lashes.clear();
        Say.scare(p); Say.cover(p, 0x300000, 1, 16, 16);
        BlockPos plaza = s.place("plaza"); double a = random.nextDouble() * Math.PI * 2;
        s.x = plaza.getX() + Math.cos(a) * 27; s.z = plaza.getZ() + Math.sin(a) * 27; s.y = floor(); toSquare(p); body();
        Say.line(p, "fight.unallocated.captured", Say.RED);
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

    // ------------------------------------------------------------------ the silence
    /** It is off and the watchman gropes for it. The three real ones write for the first time, one after another, and then there is one thing to decide. */
    private void silence(List<ServerPlayer> prey) {
        body(); String[] friends = {"Noor", "Kai", "Zuri"};
        for (int i = 0; i < 3; i++) if (s.ticks == 60 + i * 90) for (ServerPlayer p : prey) p.sendSystemMessage(Component.literal("<" + friends[i] + "> ").append(Component.translatable("fight.unallocated.real." + i)).withColor(0xFFFFFF));
        if (s.ticks == 330) prey.forEach(this::choices);
        if (s.ticks > NOTICE) s.countdown--;
        HoldClock left = new HoldClock(s.countdown, NOTICE - s.ticks, s.wakes == 0 ? COUNTDOWN : SHORTER);
        if (bar == null) bar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
        for (ServerPlayer p : prey) bar.addPlayer(p);
        bar.setProgress(left.share()); bar.setColor(left.seconds() <= 20 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW); bar.setName(Component.translatable("fight.unallocated.left", left.seconds()));
        if (left.ticks() <= 20 * 20 && left.ticks() % 20 == 0) for (ServerPlayer p : prey) p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), net.minecraft.sounds.SoundSource.MASTER, 1, 0.8F);
        if (left.ticks() > 0) return;
        if (s.wakes++ > 0) { enter(Fight.CONSUMED); return; }
        enter(Fight.BLIND); rest = 60; for (ServerPlayer p : prey) { Say.line(p, "shell.unallocated.watchman.wakes", Say.RED); Say.line(p, "fight.unallocated.woke", Say.RED); AudioSounds.play(p, "threads", p.position()); }
    }
    void closeBar() { if (bar != null) bar.removeAllPlayers(); bar = null; }
    void leave(ServerPlayer p) { if (bar != null) bar.removePlayer(p); }
    static void speak(List<ServerPlayer> players, int color, String key, Object... args) { for (ServerPlayer p : players) p.sendSystemMessage(Component.literal("<Reclaimer> ").append(Component.translatable(key, args)).withColor(color)); }
}
