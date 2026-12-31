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
 * The third visit, from the talk to the one order that ends it. It measures, then it throws its recordings, then, with their threads cut, it is blind and goes
 * to noise. Losing is impossible until then: a capture or a fall gives the square back, in the same stage, and whoever fails a stage often gets it slower.
 * Only the silence has a clock, it is always on screen, and the first time it runs out it costs a stage and not the game.
 *
 * <p>Balance in blocks per second: a player walks 4.3 and sprints 5.6; it charges at 5.0 at first, then walks 2.6 to 3.2. A blow takes 2.5 s to
 * fall on the spot it marks. A capture gives at least 8 s of rest.
 */
final class Showdown {
    static final int CORE = 32, COUNTDOWN = 120 * 20, SHORTER = 75 * 20, CHARGE = 12 * 20, WORDS = 5, BLOWS = 6, STRINGS = 5;
    /** Everybody's fear was measured. The player's is the lowest, so any limit up to it lets all of them out. */
    static final int LOWEST = 83;
    /** How far away it has to be for {@code kill} to work: a person needs about 3 s to type it, standing still. */
    static final double EARSHOT = 8;
    static final double SIZE = 7;
    private final Route route; private final RouteState s; private final RandomSource random = RandomSource.create(); private final Endings endings;
    private final List<Lash> lashes = new ArrayList<>(); private ServerBossEvent bar; private int rest, nextLash = 160, clock, struck, told, said, answering; private boolean announced;
    /** Topics it has been asked about, and how often. */
    private final java.util.Map<String, Integer> asked = new java.util.LinkedHashMap<>();
    private record Lash(Vec3 at, int when) {}

    Showdown(Route route) { this.route = route; s = route.state; endings = new Endings(route); }

    private ServerLevel world() { return route.pocket(); }
    /** How far shears reach while threads are to be cut: a little more than a hand does, because what hangs from them swings. */
    private static final double REACH = 4.5;
    private void enter(Fight next) {
        // What breaks from here on is scenery: it leaves nothing on the ground or in the hands.
        if (next == Fight.MEASURE || next == Fight.PUPPETS || next == Fight.BLIND) for (String rule : new String[] {"block_drops", "entity_drops"}) route.command("gamerule " + rule + " false");
        for (ServerPlayer p : route.dead()) { var reach = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE); if (reach != null) reach.setBaseValue(next == Fight.PUPPETS ? REACH : 3); }
        s.fight = next; s.ticks = s.count = 0; lashes.clear(); clearPuppets(); ear = null; announced = false; closeBar(); s.setDirty(); org.unallocated.UnallocatedMod.LOGGER.info("UNALLOCATED stage={}", next); }

    // ------------------------------------------------------------------ the talk
    /** It waits over the square and does not attack. */
    void begin(ServerPlayer p) {
        BlockPos plaza = s.place("plaza"); s.x = plaza.getX() + 0.5; s.z = plaza.getZ() + 0.5; s.y = Bodies.ground(world(), s.x, s.z, plaza.getY() + 1); told = said = answering = rest = 0; asked.clear();
        enter(Fight.TALK); Say.cover(p, 0, 1, 20, 30); toSquare(p); route.shears(p); Say.tell(p, reclaimer("talk.unallocated.open"), null); offer(p);
    }
    private static Component reclaimer(String key, Object... args) { return Component.literal("<Reclaimer> ").append(Component.translatable(key, args)).withColor(Say.LEAK); }
    private static void says(List<ServerPlayer> players, String key, Object... args) { for (ServerPlayer p : players) Say.tell(p, reclaimer(key, args), null); }
    /** Three things to ask that have not been asked: clicked, they are written for whoever is writing. */
    private void offer(ServerPlayer p) {
        var line = Component.empty(); int n = 0;
        for (String topic : Talk.OFFERED) if (!asked.containsKey(topic) && n++ < 3) {
            var words = Component.translatable("talk.unallocated.ask." + topic); String plain = words.getString().equals("talk.unallocated.ask." + topic) ? topic : words.getString();
            line.append(n > 1 ? "\n" : "").append(Component.literal("[").append(words).append("]").withStyle(style -> style.withColor(Say.YELLOW).withClickEvent(new net.minecraft.network.chat.ClickEvent.SuggestCommand(plain))));
        }
        if (n > 0) Say.offer(p, line);
    }
    void talk(ServerPlayer p, String raw, String line) {
        Say.raw(p, "<" + p.getGameProfile().name() + "> " + raw, 0xFFFFFF); s.ticks = Math.min(s.ticks, 1);
        if (Console.command(line.split(" ")[0]).equals("kill") && Console.number(line) >= 0) { Say.tell(p, "shell.unallocated.kill.felt", Say.LEAK); return; }
        Say.catchUp(p);
        if (s.count >= WORDS) { if (answering > 0) answered(); return; } // an answer counts from the moment its question is on screen
        String topic = Talk.topic(line); int before = asked.merge(topic, 1, Integer::sum) - 1; String key = topic.isEmpty() ? "talk.unallocated.any." + before % 3 : "talk.unallocated." + topic + "." + Math.min(1, before);
        s.count++; s.setDirty(); int now = s.count;
        // It takes a moment, and its body does too.
        route.later(26, () -> { if (s.fight != Fight.TALK) return; nod = 30; Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.RECLAIMER_CLICK, 1.6F, 0.5F); Say.catchUp(p); Say.tell(p, reclaimer(key), null); if (now < WORDS && now == s.count) offer(p); });
    }
    private int nod;
    private void answered() { if (s.count == WORDS) { s.count++; s.ticks = 0; s.setDirty(); } }
    private void talking(List<ServerPlayer> prey) {
        if (nod > 0) nod--; double low = Math.sin(nod / 30.0 * Math.PI) * 1.2; s.y -= low; body(); s.y += low; ServerPlayer one = prey.getFirst(); String name = one.getGameProfile().name();
        if (s.count < WORDS) { if (s.ticks > 1500 && Say.read(one)) { s.count = WORDS; s.ticks = 0; } return; }
        if (s.count == WORDS) {
            // Its own question waits until its last answer has been read.
            if (answering == 0 && s.ticks > 60 && Say.read(one)) { answering = 1; says(prey, "talk.unallocated.ask"); }
            else if (answering == 1 && Say.read(one)) { answering = 2; s.ticks = 2; } else if (answering == 2 && s.ticks > 700) answered(); else if (answering == 0 && s.ticks > 1200) answered();
            return;
        }
        if (s.ticks == 20) { says(prey, "talk.unallocated.measured", name, LOWEST); says(prey, "talk.unallocated.short"); }
        if (s.ticks < 60 || !Say.read(one) && s.ticks < 500) return;
        enter(Fight.MEASURE); rest = 50; Say.sound(world(), BlockPos.containing(s.x, s.y, s.z), UnallocatedContent.RECLAIMER_ROAR, 5, 0.45F);
        for (ServerPlayer p : prey) { AudioSounds.play(p, "threads", p.position()); route.tremble(p); }
    }

    /** Back on the paving, on the side furthest from it, facing it. */
    void toSquare(ServerPlayer p) {
        BlockPos plaza = s.place("plaza"); double dx = plaza.getX() + 0.5 - s.x, dz = plaza.getZ() + 0.5 - s.z, len = Math.hypot(dx, dz), back = 13; float up = 0;
        // When it sits in the middle they stand on the road, where nothing is between, far enough to see its face.
        if (len < 4) { dx = -1; dz = 0; len = 1; back = 15; up = -10; }
        double x = plaza.getX() + 0.5 + dx / len * back, z = plaza.getZ() + 0.5 + dz / len * back, y = Bodies.ground(world(), x, z, plaza.getY() + 1);
        Say.move(p, world(), x, y, z, (float) Math.toDegrees(Math.atan2(dx, -dz)), up);
    }

    // ------------------------------------------------------------------ what the player does to it
    /** One of its recordings, or the thread it hangs from, under the shears. @param what the body or the thread that was reached, or null for the nearest */
    void cut(ServerPlayer p, net.minecraft.world.entity.Entity what) {
        if (s.fight != Fight.PUPPETS) return;
        Puppet puppet = puppets.stream().filter(q -> q.phase < Puppet.DOWN && (what == null || q.body == what || q.thread == what)).findFirst().orElse(null); if (puppet == null) return;
        if (what != null && !p.getMainHandItem().is(net.minecraft.world.item.Items.SHEARS)) { if (clock > handsAt) { handsAt = clock + 100; Say.bar(p, "fight.unallocated.tip.hands"); } return; }
        puppet.phase = Puppet.DOWN; puppet.since = 0; puppet.thread.discard(); s.count++; s.setDirty();
        Say.sound(world(), puppet.body.blockPosition(), UnallocatedContent.THREAD_SNAP, 2, 0.8F); for (int y = 0; y < 30; y += 2) world().sendParticles(new DustParticleOptions(0xFF1020, 1.4F), puppet.x, puppet.y + 2 + y, puppet.z, 2, 0.1, 0.5, 0.1, 0);
        Say.tell(p, "fight.unallocated.cut", Say.WHITE, puppet.name); if (s.count == 3) says(List.of(p), "fight.unallocated.says.2");
        if (s.count < STRINGS) return;
        enter(Fight.BLIND); rest = 90; says(List.of(p), "fight.unallocated.blind"); Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.RECLAIMER_ROAR, 5, 0.35F);
    }
    private int handsAt;
    void kill(ServerPlayer p, int number) {
        if (number == Console.WATCHMAN || s.fight != Fight.BLIND) { Say.line(p, "shell.unallocated.kill.felt", Say.LEAK); return; } // the threads still tell the watchman
        if (rest <= 40 && p.getY() - s.y < 5 && Math.hypot(p.getX() - s.x, p.getZ() - s.z) < EARSHOT) { Say.line(p, "shell.unallocated.kill.near", Say.GREY); return; }
        stop();
    }
    private void stop() {
        enter(Fight.SILENCE); s.countdown = s.wakes == 0 ? COUNTDOWN : SHORTER;
        Say.sound(world(), BlockPos.containing(s.x, s.y + 4, s.z), UnallocatedContent.RECLAIMER_CLICK, 3, 0.3F);
        for (ServerPlayer each : route.dead()) { Say.hush(each); AudioSounds.stop(each); route.music(each, ""); each.removeEffect(MobEffects.DARKNESS); Say.untitle(each); }
    }
    void choices(ServerPlayer p) { for (String way : new String[] {"limite", "kill", "medir"}) { Say.line(p, "fight.unallocated.choose." + way, Say.YELLOW); Say.line(p, "fight.unallocated.choose." + way + ".what", Say.WHITE); } }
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
        if (command.equals("medir")) { Say.line(p, "shell.unallocated.medir.wrong", Say.GREY); return true; }
        if (number < 0) { Say.line(p, "shell.unallocated.limite.which", Say.GREY); return true; }
        if (number > LOWEST) { Say.line(p, number > 100 ? "shell.unallocated.limite.nobody" : "shell.unallocated.limite.you", Say.WHITE, LOWEST); return true; }
        s.limit = number; close(Fight.COMPLETE); return true;
    }
    private void close(Fight ending) { route.dead().forEach(Say::hush); enter(ending); }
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
            case BLIND -> { blind(p, prey); measure(p, prey); }
            default -> { hunt(p, prey); if (s.fight == Fight.PUPPETS) strings(p); if (s.fight == Fight.MEASURE || s.fight == Fight.PUPPETS) measure(p, prey); }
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
        if (s.fight == Fight.PUPPETS) speed *= 0.45; // it is busy with its strings
        boolean above = p.getY() - s.y >= 5; // under a tower it stops where its face can be seen
        if (rest > 0) rest--; else if (dist > (above ? 7 : 3)) { s.x += dx / dist * Math.min(speed, dist); s.z += dz / dist * Math.min(speed, dist); }
        body();
        if (rest == 0 && dist < 4 && !above) { capture(p); return; }
        if (--nextLash <= 0) {
            tip(prey, 1, "fight.unallocated.tip.red"); double miss = s.fight == Fight.PUPPETS ? s.count * 0.9 : 0; lashes.add(new Lash(p.position().add(random.nextGaussian() * miss, 0, random.nextGaussian() * miss), clock + 50)); nextLash = s.fight == Fight.PUPPETS ? 230 : above ? 100 : 150 + 20 * s.captures; // the fewer threads, the worse its aim
             Say.sound(world(), p.blockPosition(), UnallocatedContent.THREAD_VIBRATE, 2, 0.6F);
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
            if (!hit && s.fight == Fight.MEASURE && ++s.count >= BLOWS) { enter(Fight.PUPPETS); rest = 100; for (ServerPlayer each : prey) { route.tremble(each); Say.tell(each, "fight.unallocated.puppets", Say.WHITE); } return; }
        }
        crumble();
        if (s.ticks % 24 == 0) for (ServerPlayer each : prey) Say.sound(world(), each.blockPosition(), UnallocatedContent.HEARTBEAT, 0.9F, (float) Math.clamp(1.5 - dist / 60, 0.8, 1.5));
        if (s.ticks % 900 == 870) Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.RECLAIMER_ROAR, 4, 0.7F);
    }
    // ------------------------------------------------------------------ the puppets
    /** A recording pulled off its place by a thread: it comes over the roofs, drops on somebody, hangs there for a moment and is pulled up again. */
    private static final class Puppet {
        static final int OVER = 0, DROP = 1, HANG = 2, DOWN = 3;
        final String name; final net.minecraft.world.entity.decoration.Mannequin body; final org.unallocated.content.ThreadEntity thread; int phase, since; double x, y, z; Vec3 from, to; boolean hit;
        Puppet(String name, net.minecraft.world.entity.decoration.Mannequin body, org.unallocated.content.ThreadEntity thread) { this.name = name; this.body = body; this.thread = thread; }
    }
    private static final String[] ORDER = {"stranger", "noor", "zuri", "kai", "you"};
    private final List<Puppet> puppets = new ArrayList<>();
    private void clearPuppets() { for (Puppet q : puppets) { q.body.discard(); q.thread.discard(); } puppets.clear(); }
    /** One at a time, and two at once after the second; the last one is the player's own. */
    private void strings(ServerPlayer p) {
        long up = puppets.stream().filter(q -> q.phase < Puppet.DOWN).count(); int next = s.count + (int) up;
        if (next < STRINGS && up < (s.count >= 2 && next < STRINGS - 1 ? 2 : 1) && s.ticks > 60 && s.ticks % 50 == 0) call(p, ORDER[next]);
        tip(List.of(p), 4, "fight.unallocated.tip.threads");
        for (Puppet q : puppets) {
            q.since++;
            switch (q.phase) {
                case Puppet.OVER -> {
                    if (q.since == 1) { q.from = new Vec3(q.x, q.y, q.z); q.hit = false; }
                    Vec3 over = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(8)).add(0, 11, 0); double k = Math.min(1, q.since / 60.0); q.x = q.from.x + (over.x - q.from.x) * k; q.y = q.from.y + (over.y - q.from.y) * k; q.z = q.from.z + (over.z - q.from.z) * k;
                    if (q.since == 40) Say.sound(world(), BlockPos.containing(q.x, q.y, q.z), UnallocatedContent.THREAD_VIBRATE, 2, 1.4F); if (q.since >= 60) { q.phase = Puppet.DROP; q.since = 0; }
                }
                case Puppet.DROP -> {
                    if (q.since < 12) q.to = p.position(); Vec3 way = q.to.subtract(q.x, q.y, q.z); double far = way.length(), step = Math.min(0.55, far); if (far > 0.01) { q.x += way.x / far * step; q.y += way.y / far * step; q.z += way.z / far * step; }
                    if (!q.hit && p.position().distanceTo(new Vec3(q.x, q.y, q.z)) < 1.6) {
                        q.hit = true; Say.scare(p); double a = Math.atan2(p.getZ() - q.z, p.getX() - q.x); p.push(Math.cos(a) * 0.8, 0.35, Math.sin(a) * 0.8); p.connection.send(new ClientboundSetEntityMotionPacket(p));
                        if (!q.name.equals(p.getGameProfile().name())) Say.speak(p, q.name, "fight.unallocated.thrown." + key(q), Say.GREY);
                    }
                    if (far < 0.6 || q.since > 60) { q.phase = Puppet.HANG; q.since = 0; }
                }
                case Puppet.HANG -> { double floor = Bodies.ground(world(), q.x, q.z, q.to.y); q.y += Math.clamp(floor + 0.5 + Math.sin(clock * 0.12) * 0.15 - q.y, -0.3, 0.3); if (q.since > 110 + 40 * s.captures) { q.phase = Puppet.OVER; q.since = 0; } }
                default -> { double floor = Bodies.ground(world(), q.x, q.z, q.y); q.y = Math.max(floor, q.y - 0.5); if (q.since == 1) q.body.setPose(net.minecraft.world.entity.Pose.SLEEPING); }
            }
            if (q.phase == Puppet.DOWN) { Bodies.place(q.body, q.x, q.y + 0.1, q.z, q.body.getYRot(), 0); continue; }
            Bodies.place(q.body, q.x, q.y, q.z, 0, 0); Bodies.face(q.body, p); if (clock % 9 == 0) q.body.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true); q.thread.snapTo(q.x, q.y + 1.5, q.z, 0, 0);
        }
    }
    private String key(Puppet q) { for (String id : ORDER) if (Tape.ALL.containsKey(id) && Tape.ALL.get(id).name().equals(q.name)) return id; return "stranger"; }
    private void call(ServerPlayer p, String id) {
        BlockPos spot = s.places.getOrDefault(id.equals("you") ? "self" : id + ".spot", s.place("self")); Vec3 to = Vec3.atBottomCenterOf(spot).subtract(p.position()), at = p.position().add(new Vec3(to.x, 0, to.z).normalize().scale(Math.min(34, to.horizontalDistance()))).add(0, 20, 0);
        Tape tape = Tape.ALL.get(id); String name = tape == null ? p.getGameProfile().name() : tape.name(); var body = Bodies.figure(world(), tape == null ? p : null, tape == null ? null : tape.skin(), at.x, at.y, at.z);
        body.setCustomName(Component.literal(name)); body.setCustomNameVisible(true); body.addTag("unallocated.tape." + id); var thread = Bodies.thread(world(), org.unallocated.content.ThreadEntity.STRAND, at.x, at.y + 1.5, at.z);
        Puppet q = new Puppet(name, body, thread); q.x = at.x; q.y = at.y; q.z = at.z; puppets.add(q); Say.sound(world(), BlockPos.containing(p.position().add(at.subtract(p.position()).normalize().scale(12))), UnallocatedContent.THREAD_VIBRATE, 3, 0.7F);
    }

    // ------------------------------------------------------------------ blind
    /** Where the last noise came from. */
    private Vec3 ear; private int heardAt;
    /** Running and walking call it; crouching or standing still does not. With nothing to go to it gropes about, and whatever it touches comes down. */
    private void blind(ServerPlayer p, List<ServerPlayer> prey) {
        for (ServerPlayer each : prey) { Vec3 moved = each.getKnownMovement(); if (moved.horizontalDistance() > 0.08 && !each.isCrouching()) { ear = each.position(); heardAt = clock; } }
        if (ear == null || clock - heardAt > 120 && Math.hypot(ear.x - s.x, ear.z - s.z) < 4) { BlockPos plaza = s.place("plaza"); double a = random.nextDouble() * Math.PI * 2; ear = new Vec3(plaza.getX() + Math.cos(a) * 24, plaza.getY(), plaza.getZ() + Math.sin(a) * 24); heardAt = clock; Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.RECLAIMER_CLICK, 3, 0.4F); }
        double dx = ear.x - s.x, dz = ear.z - s.z, far = Math.max(0.01, Math.hypot(dx, dz)), speed = 0.17 * Math.max(0.55, 1 - s.captures * 0.1); s.y += Math.clamp(floor() - s.y, -0.6, 0.45);
        if (rest > 0) rest--; else if (far > 1) { s.x += dx / far * Math.min(speed, far); s.z += dz / far * Math.min(speed, far); }
        body(); if (rest == 0 && far > 1) Bodies.place(route.bodies.giant(), s.x, s.y, s.z, (float) Math.toDegrees(Math.atan2(-dx, dz)), 20);
        double dist = Math.hypot(p.getX() - s.x, p.getZ() - s.z); if (rest == 0 && dist < 3.6 && p.getY() - s.y < 5) { capture(p); return; }
        if (rest == 0 && clock % 6 == 0) smash(); crumble();
        if (s.ticks % 24 == 0) for (ServerPlayer each : prey) Say.sound(world(), each.blockPosition(), UnallocatedContent.HEARTBEAT, 0.9F, (float) Math.clamp(1.5 - dist / 60, 0.8, 1.5));
    }
    /** Houses and trees, never the ground, the square or the towers one can climb. */
    private void smash() {
        BlockPos plaza = s.place("plaza"); int broken = 0;
        for (int i = 0; i < 40 && broken < 8; i++) {
            BlockPos at = BlockPos.containing(s.x + random.nextInt(9) - 4, s.y + 1 + random.nextInt(10), s.z + random.nextInt(9) - 4); if (at.getY() <= plaza.getY() || world().isEmptyBlock(at)) continue;
            boolean tower = false; for (String name : new String[] {"tower.clock", "tower.watch"}) { BlockPos t = s.places.get(name); tower |= t != null && Math.abs(t.getX() - at.getX()) < 7 && Math.abs(t.getZ() - at.getZ()) < 7; } if (tower) continue;
            var state = world().getBlockState(at); broken++; if (state.isSolidRender()) FallingBlockEntity.fall(world(), at, state); else world().setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        if (broken > 2) world().playSound(null, BlockPos.containing(s.x, s.y + 3, s.z), SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.6F);
    }

    /** While it hunts, what it is doing is on screen: it measures, and the number climbs as it comes closer, never past what it will say the player reached. */
    private void measure(ServerPlayer p, List<ServerPlayer> prey) {
        double far = Math.hypot(p.getX() - s.x, p.getZ() - s.z);
        int fear = (int) Math.clamp(40 + s.captures * 8 + s.ticks / 160.0 + Math.max(0, 40 - far) * 1.1, 20, LOWEST);
        if (bar == null) bar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        for (ServerPlayer each : prey) bar.addPlayer(each);
        if (s.ticks % 5 == 0) switch (s.fight) {
            case PUPPETS -> { bar.setName(Component.translatable("fight.unallocated.bar.puppets", STRINGS - s.count)); bar.setProgress(Math.clamp(1 - s.count / (float) STRINGS, 0, 1)); }
            case BLIND -> { bar.setColor(BossEvent.BossBarColor.WHITE); bar.setName(Component.translatable("fight.unallocated.bar.blind")); bar.setProgress(1); }
            default -> { bar.setName(Component.translatable("fight.unallocated.bar", fear)); bar.setProgress(fear / 100F); }
        }
        // One thing at a time, each when it is of use.
        if (s.fight == Fight.MEASURE && far < 11) { tip(prey, 2, "fight.unallocated.tip.near"); if (s.ticks % 60 == 0) for (ServerPlayer each : prey) { Say.screen(each, "FOV", 20, random.nextBoolean() ? 1 : -1); Say.screen(each, "SENSITIVITY", 20, random.nextBoolean() ? 1 : -1); } }
        if (s.fight == Fight.BLIND) { tip(prey, 8, "fight.unallocated.tip.noise"); if (s.ticks > 200) tip(prey, 16, "fight.unallocated.tip.tower"); }
        // It talks while it hunts.
        if (s.fight == Fight.MEASURE && s.ticks % 360 == 200) says(prey, "fight.unallocated.says." + Math.min(1, said++)); if (s.fight == Fight.BLIND && s.ticks % 420 == 300) says(prey, "fight.unallocated.blind.again");
    }
    private void tip(List<ServerPlayer> prey, int bit, String key) {
        if ((told & bit) != 0) return;
        told |= bit; for (ServerPlayer p : prey) Say.bar(p, key);
    }
    private void capture(ServerPlayer p) {
        s.captures++; rest = 160 + 40 * s.captures; lashes.clear();
        Say.scare(p); Say.cover(p, 0x300000, 1, 16, 16);
        BlockPos plaza = s.place("plaza"); double a = random.nextDouble() * Math.PI * 2;
        s.x = plaza.getX() + Math.cos(a) * 27; s.z = plaza.getZ() + Math.sin(a) * 27; s.y = floor(); toSquare(p); body();
        Say.hush(p); says(List.of(p), "fight.unallocated.captured"); for (Puppet q : puppets) if (q.phase < Puppet.DOWN) { q.phase = Puppet.OVER; q.since = 0; } ear = null;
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
    /** It is off and the watchman gropes for it. The three real ones write for the first time, one after another, and then there is one thing to decide. The clock waits until that has been read. */
    private void silence(List<ServerPlayer> prey) {
        body(); int whole = s.wakes == 0 ? COUNTDOWN : SHORTER;
        if (s.count == 0) {
            if (!announced) { announced = true; for (ServerPlayer p : prey) announce(p); return; }
            if (!prey.stream().allMatch(Say::read) && s.ticks < 1600) return;
            s.count = 1; s.setDirty();
        }
        s.countdown--; HoldClock left = new HoldClock(s.countdown, whole);
        if (bar == null) bar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
        for (ServerPlayer p : prey) bar.addPlayer(p);
        bar.setProgress(left.share()); bar.setColor(left.seconds() <= 20 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW); bar.setName(Component.translatable("fight.unallocated.left", left.seconds()));
        if (left.ticks() <= 20 * 20 && left.ticks() % 20 == 0) for (ServerPlayer p : prey) p.level().playSound(null, p.blockPosition(), UnallocatedContent.TERMINAL, net.minecraft.sounds.SoundSource.MASTER, 0.7F, 0.6F);
        if (left.ticks() > 0) return;
        if (s.wakes++ > 0) { enter(Fight.CONSUMED); return; }
        enter(Fight.BLIND); rest = 90; for (ServerPlayer p : prey) { Say.tell(p, "shell.unallocated.watchman.wakes", Say.LEAK); Say.tell(p, "fight.unallocated.woke", Say.WHITE); AudioSounds.play(p, "threads", p.position()); }
    }
    private void announce(ServerPlayer p) {
        Say.tell(p, "fight.unallocated.stopped", Say.YELLOW); if (s.wakes > 0) Say.tell(p, "fight.unallocated.last", Say.WHITE);
        else { Say.voice(p, "Noor", "fight.unallocated.real.0", 0xFFFFFF); Say.voice(p, "Kai", "fight.unallocated.real.1", 0xFFFFFF); Say.voice(p, "Zuri", "fight.unallocated.real.2", 0xFFFFFF); }
        Say.tell(p, Component.empty(), () -> choices(p));
    }
    void closeBar() { if (bar != null) bar.removeAllPlayers(); bar = null; }
    void leave(ServerPlayer p) { if (bar != null) bar.removePlayer(p); }
}
