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
import java.util.Map;
import org.jetbrains.annotations.Nullable;
import org.unallocated.content.ArtifactEntity;
import org.unallocated.content.ArtifactPose;
import org.unallocated.content.ReclaimerEntity;
import org.unallocated.content.ReclaimerPose;
import org.unallocated.content.ThreadEntity;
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
    static final double SIZE = 0.85;
    private final Route route; private final RouteState s; private final RandomSource random = RandomSource.create(); private final Endings endings;
    private final List<Lash> lashes = new ArrayList<>(); private ServerBossEvent bar; private int rest, nextLash = 160, clock, struck, told, said, answering; private boolean announced;
    /** Topics it has been asked about, and how often. */
    private final java.util.Map<String, Integer> asked = new java.util.LinkedHashMap<>();
    private record Lash(Vec3 at, int when) {}
    private ReclaimerPose.Mode mode = ReclaimerPose.Mode.HANG;

    Showdown(Route route) { this.route = route; s = route.state; endings = new Endings(route); }

    private ServerLevel world() { return route.pocket(); }
    /** How far shears reach while threads are to be cut: a little more than a hand does, because what hangs from them swings. */
    private static final double REACH = 4.5;
    private void enter(Fight next) {
        // What breaks from here on is scenery: it leaves nothing on the ground or in the hands.
        if (next == Fight.MEASURE || next == Fight.PUPPETS || next == Fight.BLIND) for (String rule : new String[] {"block_drops", "entity_drops"}) route.command("gamerule " + rule + " false");
        for (ServerPlayer p : route.dead()) { var reach = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE); if (reach != null) reach.setBaseValue(next == Fight.PUPPETS ? REACH : 3); }
        s.fight = next; s.ticks = s.count = 0; lashes.clear(); ear = null; high = s.y; announced = false; closeBar(); s.setDirty(); org.unallocated.UnallocatedMod.LOGGER.info("UNALLOCATED stage={}", next); }

    // ------------------------------------------------------------------ the talk
    /** It waits over the square and does not attack. */
    void begin(ServerPlayer p) {
        middle(); told = said = answering = rest = 0; asked.clear(); enter(Fight.TALK); Bodies.dropThreads(world()); // it needs them all here now
        route.shears(p);
        Say.sound(world(), BlockPos.containing(s.x, s.y + 20, s.z), UnallocatedContent.RECLAIMER_ROAR, 6, 0.4F); route.tremble(p);
    }
    private void middle() { BlockPos plaza = s.place("plaza"); s.x = plaza.getX() + 0.5; s.z = plaza.getZ() + 0.5; s.y = Bodies.ground(world(), s.x, s.z, plaza.getY() + 1); }
    /** How high it hangs until somebody comes, and how long it takes to come down to them. */
    private static final int HIGH = 44, DOWN = 110;
    /** From the cabin on it is there to be seen, over the square, where all the threads end. */
    void approach(ServerPlayer p) {
        middle(); gather(); yours(p); mode = ReclaimerPose.Mode.HANG; double floor = s.y; s.y = floor + HIGH + Math.sin(route.time * 0.03) * 1.5; body(); s.y = floor;
        if (Math.hypot(p.getX() - s.x, p.getZ() - s.z) < 19 && Math.abs(p.getY() - floor) < 10 && !Say.busy(p)) begin(p);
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
        Say.raw(p, "<" + p.getGameProfile().name() + "> " + raw, 0xFFFFFF); s.ticks = Math.min(s.ticks, DOWN + 31);
        if (Console.command(line.split(" ")[0]).equals("kill") && Console.number(line) >= 0) { Say.tell(p, "shell.unallocated.kill.felt", Say.LEAK); return; }
        Say.catchUp(p);
        if (s.count == 0 && s.ticks < DOWN) return;
        if (s.count >= WORDS) { if (answering > 0 && s.count == WORDS) { says(List.of(p), "talk.unallocated.heard"); answered(); } return; } // an answer counts from the moment its question is on screen
        String topic = Talk.topic(line); int before = asked.merge(topic, 1, Integer::sum) - 1; String key = topic.isEmpty() ? "talk.unallocated.any." + before % 3 : "talk.unallocated." + topic + "." + Math.min(1, before);
        s.count++; s.setDirty(); int now = s.count;
        // It takes a moment, and its body does too.
        route.later(26, () -> { if (s.fight != Fight.TALK) return; nod = 30; Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.RECLAIMER_CLICK, 1.6F, 0.5F); Say.catchUp(p); Say.tell(p, reclaimer(key), null); if (now < WORDS && now == s.count) offer(p); });
    }
    private int nod;
    private void answered() { if (s.count == WORDS) { s.count++; s.ticks = 0; s.setDirty(); } }
    private void talking(List<ServerPlayer> prey) {
        mode = ReclaimerPose.Mode.HANG; yours(prey.getFirst()); if (nod > 0) nod--; double low = Math.sin(nod / 30.0 * Math.PI) * 1.2, left = s.count > 0 ? 0 : Math.max(0, 1 - s.ticks / (double) DOWN); low -= HIGH * left * left; s.y -= low; body(); s.y += low; ServerPlayer one = prey.getFirst(); String name = one.getGameProfile().name();
        if (s.count == 0 && s.ticks == DOWN) { Say.sound(world(), BlockPos.containing(s.x, s.y, s.z), SoundEvents.GENERIC_EXPLODE.value(), 2, 0.4F); world().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, s.x, s.y + 0.5, s.z, 80, 5, 0.3, 5, 0.02); for (ServerPlayer p : prey) Say.screen(p, "FOV", 14, -0.6); }
        if (s.count == 0 && s.ticks == DOWN + 30) for (ServerPlayer p : prey) { Say.tell(p, reclaimer("talk.unallocated.open"), null); offer(p); }
        if (s.count < WORDS) { if (s.ticks > 1600 && Say.read(one)) { s.count = WORDS; s.ticks = 0; } return; }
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

    /** Paving that never breaks, on the side of the square where they are. */
    private Vec3 firm(ServerPlayer p) {
        BlockPos plaza = s.place("plaza"); double dx = p.getX() - plaza.getX(), dz = p.getZ() - plaza.getZ(), len = Math.max(1, Math.hypot(dx, dz)), r = Math.min(20, len), x = plaza.getX() + 0.5 + dx / len * r, z = plaza.getZ() + 0.5 + dz / len * r;
        return new Vec3(x, Bodies.ground(world(), x, z, plaza.getY() + 1), z);
    }
    /** "I'm stuck", and nothing else: back on the paving, on the side furthest from it, facing it. */
    void toSquare(ServerPlayer p) {
        BlockPos plaza = s.place("plaza"); double dx = plaza.getX() + 0.5 - s.x, dz = plaza.getZ() + 0.5 - s.z, len = Math.hypot(dx, dz), back = 13; float up = 0;
        // When it sits in the middle they stand on the road, where nothing is between, far enough to see its face.
        if (len < 4) { dx = -1; dz = 0; len = 1; back = 15; up = -10; }
        double x = plaza.getX() + 0.5 + dx / len * back, z = plaza.getZ() + 0.5 + dz / len * back, y = Bodies.ground(world(), x, z, plaza.getY() + 1);
        Say.move(p, world(), x, y, z, (float) Math.toDegrees(Math.atan2(dx, -dz)), up);
    }

    // ------------------------------------------------------------------ what the player does to it
    /** One of its artifacts, or the threads it hangs from, under the shears. @param what the body that was reached, or null for the nearest */
    void cut(ServerPlayer p, net.minecraft.world.entity.Entity what) {
        if (s.fight != Fight.PUPPETS || puppet == null || puppet.phase == Puppet.TAKE || what != null && puppet.body != what) return;
        if (what != null && !p.getMainHandItem().is(net.minecraft.world.item.Items.SHEARS)) { if (clock > handsAt) { handsAt = clock + 100; Say.bar(p, "fight.unallocated.tip.hands"); } return; }
        Puppet q = puppet; puppet = null; q.fall(); fallen.put(q.id, q); s.count++; s.setDirty(); pause = 50; Say.sound(world(), q.body.blockPosition(), UnallocatedContent.THREAD_SNAP, 3, 0.8F);
        // The same thread held whoever it was taken from: they can write again, and it is them.
        if (!q.id.equals("you")) Say.voice(p, Tape.ALL.get(q.id).name(), "fight.unallocated.free." + q.id, Say.WHITE);
        if (s.count >= STRINGS) { enter(Fight.BLIND); rest = 60; }
    }
    private int handsAt;
    void kill(ServerPlayer p, int number) {
        if (number == Console.WATCHMAN || s.fight != Fight.BLIND) { Say.line(p, "shell.unallocated.kill.felt", Say.LEAK); return; } // the threads still tell the watchman
        if (rest <= 40 && p.getY() - s.y < 5 && Math.hypot(p.getX() - s.x, p.getZ() - s.z) < EARSHOT) { Say.line(p, "shell.unallocated.kill.near", Say.GREY); return; }
        stop();
    }
    private void stop() {
        enter(Fight.SILENCE); s.countdown = s.wakes == 0 ? COUNTDOWN : SHORTER; mode = ReclaimerPose.Mode.SLUMP; Bodies.dropThreads(world());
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
        for (ServerPlayer each : prey) if (each.getY() < s.place("plaza").getY() - 28 && !route.fall.on(each)) route.fall.back(each, route.traveler(each), firm(each), 11, q -> { });
        if (held > 0) holding(prey);
        switch (s.fight) {
            case TALK -> talking(prey);
            case SILENCE -> silence(prey);
            case BLIND -> { blind(p, prey); measure(p, prey); }
            case PUPPETS -> { strings(p); measure(p, prey); }
            default -> { yours(p); hunt(p, prey); if (s.fight == Fight.MEASURE) measure(p, prey); }
        }
    }
    private double floor() { return Bodies.ground(world(), s.x, s.z, world().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(s.x), (int) Math.floor(s.z)) + 1); }
    private void body() {
        var giant = route.bodies.giant(world(), s.x, s.y, s.z, SIZE, held > 0 || caught != null ? ReclaimerPose.Mode.GRAB : mode); ServerPlayer near = (ServerPlayer) world().getNearestPlayer(giant, 120);
        if (near != null && mode != ReclaimerPose.Mode.SLUMP) Bodies.face(giant, near);
        // It has them all on its own threads from the moment it comes down for somebody.
        double high = -ReclaimerPose.trunk(giant.mode()) / 8 * SIZE; hub = hub == 0 ? high : hub + (high - hub) * 0.12; route.bodies.hub = new Vec3(s.x, s.y + hub, s.z); double come = s.fight == Fight.NONE ? 0 : s.fight != Fight.TALK || s.count > 0 ? 1 : Math.min(1, s.ticks / (double) DOWN); route.bodies.down = come * come * (3 - 2 * come);
    }
    private double hub;
    /** Out of its hands, while it lifts them to its face. */
    @Nullable Vec3 grip(ServerPlayer p) { return !p.getUUID().equals(caught) || route.bodies.giant() == null ? null : ReclaimerEntity.world(new Vec3(s.x, s.y, s.z), route.bodies.giant().getYRot(), (float) SIZE, new org.joml.Vector3f(0, ReclaimerPose.FACE_Y - 16, ReclaimerPose.FACE_Z + 10)); }

    private void hunt(ServerPlayer p, List<ServerPlayer> prey) {
        double dx = p.getX() - s.x, dz = p.getZ() - s.z, dist = Math.max(0.01, Math.hypot(dx, dz)), plaza = s.place("plaza").getY();
        double floor = floor(); if (floor > plaza - 14) s.y += Math.clamp(floor - s.y, -0.6, 0.45);
        double speed = Math.min(0.16, 0.13 + s.ticks / 36000.0) * Math.max(0.6, 1 - s.captures * 0.08);
        if (s.fight == Fight.MEASURE && s.captures == 0 && s.ticks < CHARGE) speed = 0.25;
        boolean above = p.getY() - s.y >= 5; // under a tower it stops where its face can be seen
        if (rest > 0) rest--; else if (dist > (above ? 9 : 3)) { s.x += dx / dist * Math.min(speed, dist); s.z += dz / dist * Math.min(speed, dist); }
        mode = ReclaimerPose.Mode.WALK; body();
        if (rest == 0 && dist < 5 && !above) { capture(p); return; }
        if (--nextLash <= 0) {
            tip(prey, 1, "fight.unallocated.tip.red"); Vec3 on = new Vec3(p.getX(), Bodies.ground(world(), p.getX(), p.getZ(), p.getY()), p.getZ()); lashes.add(new Lash(on, clock + ThreadEntity.WARNING)); Bodies.thread(world(), ThreadEntity.LASH, on.x, on.y, on.z, route.bodies.hub); nextLash = above ? 100 : 150 + 20 * s.captures;
             Say.sound(world(), p.blockPosition(), UnallocatedContent.THREAD_VIBRATE, 2, 0.6F);
        }
        if (!lashes.isEmpty()) for (var lash : world().getEntities(UnallocatedContent.THREAD_ENTITY, e -> e.shape() == ThreadEntity.LASH)) lash.sky(route.bodies.hub.x - lash.getX(), route.bodies.hub.y - lash.getY(), route.bodies.hub.z - lash.getZ());
        for (Iterator<Lash> it = lashes.iterator(); it.hasNext();) {
            Lash l = it.next();
            if (clock < l.when) continue;
            it.remove(); var ground = world().getBlockState(BlockPos.containing(l.at).below()); if (!ground.isAir()) world().sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground), l.at.x, l.at.y + 0.2, l.at.z, 70, 0.8, 0.2, 0.8, 0.2);
            Say.sound(world(), BlockPos.containing(l.at), UnallocatedContent.THREAD_SNAP, 2.5F, 0.5F);
            boolean hit = false;
            for (ServerPlayer each : prey) if (each.position().distanceTo(l.at) < 1.7 && clock > struck) {
                hit = true;
                // A thread hurts by throwing you, never by ending anything: up on a tower it throws you off.
                struck = clock + 40; double a = random.nextDouble() * Math.PI * 2; each.push(Math.cos(a) * 1.1, 0.55, Math.sin(a) * 1.1);
                each.connection.send(new ClientboundSetEntityMotionPacket(each)); Say.screen(each, "FOV", 12, -0.8);
            }
            if (!hit && s.fight == Fight.MEASURE && ++s.count >= BLOWS) { enter(Fight.PUPPETS); for (ServerPlayer each : prey) route.tremble(each); return; }
        }
        crumble();
        if (s.ticks % 24 == 0) for (ServerPlayer each : prey) Say.sound(world(), each.blockPosition(), UnallocatedContent.HEARTBEAT, 0.9F, (float) Math.clamp(1.5 - dist / 60, 0.8, 1.5));
        if (s.ticks % 900 == 870) Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.RECLAIMER_ROAR, 4, 0.7F);
    }
    // ------------------------------------------------------------------ the puppets
    /** An artifact taken off its routine by threads: carried over, swung at somebody, left hanging there for a moment, and carried off again until they are cut. */
    static final class Puppet {
        static final int TAKE = 0, CARRY = 1, SWOOP = 2, HANG = 3, DOWN = 4, UP = 5;
        final String id; final ArtifactEntity body; final int hand; int phase, since; double x, y, z, down; Vec3 from, to; boolean hit, arrived;
        Puppet(String id, ArtifactEntity body, int hand) { this.id = id; this.body = body; this.hand = hand; x = body.getX(); y = body.getY(); z = body.getZ(); }
        void fall() { phase = DOWN; since = 0; body.setCustomNameVisible(false); body.tied(ArtifactEntity.CUT); body.act(ArtifactPose.Act.DOWN); }
    }
    static final String[] ORDER = {"stranger", "noor", "zuri", "kai", "you"};
    /** How long it takes to climb over the square, and how high it hangs there. */
    private static final int CLIMB = 80; private static final double OVER = 13;
    private @Nullable Puppet puppet; final Map<String, Puppet> fallen = new java.util.LinkedHashMap<>(); private int pause; private double high; private @Nullable ArtifactEntity mine;

    /** For the last visit they repeat themselves round the square, where whoever arrives walks among them. Their old places are kept. */
    private void gather() {
        if (s.places.containsKey("you.spot")) return; double[] round = {0.75, 2.3, -0.75, -2.3, 3.6}; BlockPos plaza = s.place("plaza");
        for (int i = 0; i < ORDER.length; i++) {
            BlockPos was = s.places.get(ORDER[i] + ".spot"); if (was != null) s.places.put(ORDER[i] + ".home", was); BlockPos at = null;
            for (int tries = 0; at == null || tries < 60 && !(open(at) && apart(at, i)); tries++) { double a = round[i] + tries * 0.11, r = 13 + tries % 4; at = BlockPos.containing(plaza.getX() + Math.cos(a) * r, plaza.getY() + 1, plaza.getZ() + Math.sin(a) * r); at = at.atY((int) Math.round(Bodies.ground(world(), at.getX() + 0.5, at.getZ() + 0.5, plaza.getY() + 1))); }
            s.places.put(ORDER[i] + ".spot", at);
        }
        s.setDirty();
    }
    /** Room for each to do what it does. */
    private boolean apart(BlockPos at, int before) { for (int i = 0; i < before; i++) if (s.place(ORDER[i] + ".spot").distSqr(at) < 49) return false; return true; }
    private boolean open(BlockPos at) { for (BlockPos near : BlockPos.betweenClosed(at.offset(-2, 0, -2), at.offset(2, 2, 2))) if (!world().isEmptyBlock(near)) return false; return world().getBlockState(at.below()).isSolidRender(); }
    /** Their own artifact is there from the start. It does nothing. It only looks at them. */
    private void yours(ServerPlayer p) {
        if (mine == null || mine.isRemoved()) { BlockPos at = s.place("you.spot"); mine = Bodies.artifact(world(), Bodies.own(p), p.getName(), "you", null, at.getX() + 0.5, at.getY(), at.getZ() + 0.5); mine.act(ArtifactPose.Act.STARE); }
        Bodies.face(mine, p); route.bodies.tie(mine);
    }
    private Vec3 hand(int i) { var giant = route.bodies.giant(); return ReclaimerEntity.world(new Vec3(s.x, s.y, s.z), giant == null ? 0 : giant.getYRot(), (float) SIZE, ReclaimerPose.hand(i, world().getGameTime() % 1_000_000)); }
    /** It hangs over the square and works them with its own hands, one at a time; the last one is the player's own. */
    private void strings(ServerPlayer p) {
        BlockPos plaza = s.place("plaza"); double floor = Bodies.ground(world(), plaza.getX() + 0.5, plaza.getZ() + 0.5, plaza.getY() + 1), up = Math.min(1, s.ticks / (double) CLIMB); up = up * up * (3 - 2 * up);
        s.x += (plaza.getX() + 0.5 - s.x) * 0.05; s.z += (plaza.getZ() + 0.5 - s.z) * 0.05; s.y = high + (floor + OVER - high) * up; mode = ReclaimerPose.Mode.WORK; body(); lie(s.count); if (s.count < STRINGS - 1) yours(p);
        if (s.ticks % 24 == 0) Say.sound(world(), p.blockPosition(), UnallocatedContent.HEARTBEAT, 0.8F, 1.1F);
        if (puppet == null) { if (pause > 0) pause--; else if (s.ticks > CLIMB && Say.read(p)) take(p, ORDER[s.count]); return; }
        Puppet q = puppet; q.since++; Vec3 hand = hand(q.hand); q.body.hand(hand.x, hand.y, hand.z); double sway = Math.sin(clock * 0.09), near = Math.toDegrees(Math.atan2(-(p.getX() - q.x), p.getZ() - q.z));
        switch (q.phase) {
            case Puppet.TAKE -> {
                // The threads come down to it first, and only then it stops being anybody.
                if (q.since == 30) { q.body.act(ArtifactPose.Act.HUNG); q.body.tied(ArtifactEntity.TAUT); Say.sound(world(), q.body.blockPosition(), UnallocatedContent.THREAD_VIBRATE, 3, 0.7F); }
                if (q.since > 30) q.y += 0.02 + 0.004 * (q.since - 30); if (q.since > 62) { go(q, Puppet.CARRY); tip(List.of(p), 4, "fight.unallocated.tip.threads"); }
            }
            case Puppet.CARRY -> {
                if (q.since == 1) { q.from = new Vec3(q.x, q.y, q.z); q.hit = false; q.body.act(ArtifactPose.Act.HUNG); }
                double k = Math.min(1, q.since / 56.0), e = k * k * (3 - 2 * k); Vec3 over = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(8)).add(sway * 1.5, 5.5, 0); q.x = q.from.x + (over.x - q.from.x) * e; q.y = q.from.y + (over.y - q.from.y) * e + Math.sin(k * Math.PI) * 2; q.z = q.from.z + (over.z - q.from.z) * e;
                if (q.since == 44) Say.sound(world(), BlockPos.containing(q.x, q.y, q.z), UnallocatedContent.THREAD_VIBRATE, 2, 1.4F); if (q.since >= 62) { go(q, Puppet.SWOOP); q.body.act(ArtifactPose.Act.REACH); }
            }
            case Puppet.SWOOP -> {
                if (q.since < 12) q.to = p.position(); Vec3 way = q.to.subtract(q.x, q.y, q.z); double far = way.length(), step = Math.min(Math.min(0.62, 0.1 + q.since * 0.05), far); if (far > 0.01) { q.x += way.x / far * step; q.y += way.y / far * step; q.z += way.z / far * step; }
                if (!q.hit && p.position().distanceTo(new Vec3(q.x, q.y, q.z)) < 1.6) { q.hit = true; Say.sound(world(), p.blockPosition(), UnallocatedContent.SHRIEK, 0.8F, 1.1F); double a = Math.atan2(p.getZ() - q.z, p.getX() - q.x); Fall.push(p, new Vec3(Math.cos(a) * 0.9, 0.35, Math.sin(a) * 0.9)); Say.screen(p, "FOV", 10, -0.7); }
                if (far < 0.6 || q.since > 60) { go(q, Puppet.HANG); q.body.act(ArtifactPose.Act.HUNG); }
            }
            case Puppet.HANG -> { double ground = Bodies.ground(world(), q.x, q.z, q.to.y); q.y += Math.clamp(ground + 0.75 + sway * 0.18 - q.y, -0.25, 0.25); q.x += Math.cos(clock * 0.05) * 0.02; q.z += Math.sin(clock * 0.07) * 0.02; if (q.since > 130 + 30 * s.captures) go(q, Puppet.CARRY); }
            default -> { }
        }
        if (q.phase != Puppet.TAKE || q.since > 30) Bodies.place(q.body, q.x, q.y, q.z, q.phase == Puppet.TAKE ? q.body.getYRot() : (float) near, 0);
    }
    private static void go(Puppet q, int phase) { q.phase = phase; q.since = 0; }
    private void take(ServerPlayer p, String id) {
        ArtifactEntity body = id.equals("you") ? mine : route.bodies.take(id); if (body == null || body.isRemoved()) { BlockPos at = s.place(id + ".spot"); body = id.equals("you") ? Bodies.artifact(world(), Bodies.own(p), p.getName(), id, null, at.getX() + 0.5, at.getY(), at.getZ() + 0.5) : Bodies.kept(world(), id, at.getX() + 0.5, at.getY(), at.getZ() + 0.5); }
        if (id.equals("you")) mine = null; body.seen(true); body.act(ArtifactPose.Act.STARE); body.tied(ArtifactEntity.TAKEN); puppet = new Puppet(id, body, s.count % 2); Vec3 hand = hand(puppet.hand); body.hand(hand.x, hand.y, hand.z);
        Say.sound(world(), body.blockPosition(), UnallocatedContent.THREAD_VIBRATE, 3, 0.9F);
    }
    /** So many of them have been cut down. They fall, and stay where they fell. */
    void lie(int many) {
        for (int i = 0; i < Math.min(many, ORDER.length); i++) {
            String id = ORDER[i]; Puppet q = fallen.get(id);
            if (q == null || q.body.isRemoved()) { // the game was closed since
                var who = route.dead(); if (who.isEmpty()) return; ArtifactEntity body = id.equals("you") ? mine : route.bodies.take(id); if (id.equals("you")) mine = null; BlockPos at = s.places.getOrDefault(id + ".spot", s.place("plaza.gate")); if (body == null || body.isRemoved()) body = id.equals("you") ? Bodies.artifact(world(), Bodies.own(who.getFirst()), who.getFirst().getName(), id, null, at.getX() + 0.5, at.getY(), at.getZ() + 0.5) : Bodies.kept(world(), id, at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                q = new Puppet(id, body, 0); q.fall(); fallen.put(id, q);
            }
            if (q.phase != Puppet.DOWN) continue; double floor = Bodies.ground(world(), q.x, q.z, q.y, 40); q.down = Math.min(1.2, q.down + 0.08); q.y = Math.max(floor, q.y - q.down); if (q.y <= floor) q.down = 0; Bodies.place(q.body, q.x, q.y, q.z, q.body.getYRot(), 0);
        }
    }
    void clearPuppets() { if (puppet != null) puppet.body.discard(); puppet = null; for (Puppet q : fallen.values()) q.body.discard(); fallen.clear(); if (mine != null) mine.discard(); mine = null; route.bodies.giveBack(); route.bodies.hub = null; }

    // ------------------------------------------------------------------ blind
    /** Where the last noise came from. */
    private Vec3 ear; private int heardAt;
    /** Running and walking call it; crouching or standing still does not. With nothing to go to it gropes about, and whatever it touches comes down. */
    private void blind(ServerPlayer p, List<ServerPlayer> prey) {
        lie(STRINGS); double under = floor(); BlockPos middle = s.place("plaza"); if (s.y - under > 1 && s.ticks < 60) {
            // Its threads were what held it up there.
            mode = ReclaimerPose.Mode.SLUMP; s.y = Math.max(under, high - 0.045 * s.ticks * s.ticks); body(); if (s.y > under) return;
            Say.sound(world(), BlockPos.containing(s.x, s.y, s.z), SoundEvents.GENERIC_EXPLODE.value(), 4, 0.4F); world().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, s.x, s.y + 0.5, s.z, 120, 6, 0.4, 6, 0.03); for (ServerPlayer each : prey) Say.screen(each, "FOV", 20, -1); rest = 110; says(prey, "fight.unallocated.blind"); return;
        }
        mode = rest > 50 && s.ticks < 200 ? ReclaimerPose.Mode.SLUMP : ReclaimerPose.Mode.WALK;
        for (ServerPlayer each : prey) { Vec3 moved = each.getKnownMovement(); if (moved.horizontalDistance() > 0.08 && !each.isCrouching()) { ear = each.position(); heardAt = clock; } }
        if (ear == null || clock - heardAt > 120 && Math.hypot(ear.x - s.x, ear.z - s.z) < 4) { BlockPos plaza = s.place("plaza"); double a = random.nextDouble() * Math.PI * 2; ear = new Vec3(plaza.getX() + Math.cos(a) * 24, plaza.getY(), plaza.getZ() + Math.sin(a) * 24); heardAt = clock; Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.RECLAIMER_CLICK, 3, 0.4F); }
        double dx = ear.x - s.x, dz = ear.z - s.z, far = Math.max(0.01, Math.hypot(dx, dz)), speed = 0.17 * Math.max(0.55, 1 - s.captures * 0.1); s.y += Math.clamp(floor() - s.y, -0.6, 0.45);
        if (rest > 0) rest--; else if (far > 1) { s.x += dx / far * Math.min(speed, far); s.z += dz / far * Math.min(speed, far); }
        body(); if (rest == 0 && far > 1) Bodies.place(route.bodies.giant(), s.x, s.y, s.z, (float) Math.toDegrees(Math.atan2(-dx, dz)), 20);
        double dist = Math.hypot(p.getX() - s.x, p.getZ() - s.z); if (rest == 0 && dist < 4.5 && p.getY() - s.y < 5) { capture(p); return; }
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
        fear = (int) Math.clamp(40 + s.captures * 8 + s.ticks / 160.0 + Math.max(0, 40 - far) * 1.1, 20, LOWEST);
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
        if (s.fight == Fight.BLIND && s.ticks % 420 == 300) says(prey, "fight.unallocated.blind.again");
    }
    private int fear = 40;
    private void tip(List<ServerPlayer> prey, int bit, String key) {
        if ((told & bit) != 0) return;
        told |= bit; for (ServerPlayer p : prey) Say.bar(p, key);
    }
    /** How long it looks at whoever it has caught, and who that is. */
    private static final int LOOK = 52; private int held; private java.util.UUID caught;
    /** Where the eyes of somebody lifted to its face are. */
    Vec3 face(ServerPlayer p) { double yaw = Math.toDegrees(Math.atan2(-(p.getX() - s.x), p.getZ() - s.z)); return ReclaimerEntity.world(new Vec3(s.x, s.y, s.z), (float) yaw, (float) SIZE, new org.joml.Vector3f(0, ReclaimerPose.FACE_Y, ReclaimerPose.FACE_Z)).subtract(0, 1.5, 0); }
    /** For good, this time. */
    void keep(ServerPlayer p) { caught = p.getUUID(); held = 1; }
    boolean holds(ServerPlayer p) { return held > 0 && p.getUUID().equals(caught); }
    /** A thread takes them off the ground and up to its face. It looks, it says the number, and it lets them drop. */
    private void capture(ServerPlayer p) {
        if (held > 0 || route.fall.on(p)) return; s.captures++; rest = 400; lashes.clear(); ear = null; caught = p.getUUID(); Say.hush(p); p.sendOverlayMessage(Component.empty()); Say.sound(world(), p.blockPosition(), UnallocatedContent.FOUND, 2, 1);
        route.fall.haul(p, List.of(p.position().add(0, 3, 0), face(p)), 0.7, q -> { held = LOOK; q.setNoGravity(true); Say.sound(world(), q.blockPosition(), UnallocatedContent.RECLAIMER_BREATH, 2, 0.6F); });
    }
    private void holding(List<ServerPlayer> prey) {
        held--; ServerPlayer p = prey.stream().filter(q -> q.getUUID().equals(caught)).findFirst().orElse(null); if (p == null) { held = 0; caught = null; return; }
        route.fall.rope(p);
        if (held == LOOK - 14) says(List.of(p), "fight.unallocated.captured", fear);
        if (held > 0) { Fall.push(p, face(p).subtract(p.position()).scale(0.3)); return; }
        double dx = p.getX() - s.x, dz = p.getZ() - s.z, len = Math.max(0.5, Math.hypot(dx, dz)); BlockPos plaza = s.place("plaza");
        // Always towards the paving, wherever it stands.
        if (Math.hypot(p.getX() - plaza.getX(), p.getZ() - plaza.getZ()) > 14) { dx = plaza.getX() + 0.5 - p.getX(); dz = plaza.getZ() + 0.5 - p.getZ(); len = Math.max(0.5, Math.hypot(dx, dz)); }
        caught = null; route.fall.release(p); p.setNoGravity(false); Fall.push(p, new Vec3(dx / len * 1.25, 0.35, dz / len * 1.25)); rest = 110 + 30 * s.captures; Say.sound(world(), p.blockPosition(), UnallocatedContent.THREAD_SNAP, 2, 0.7F);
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
    /** It is off and the watchman gropes for it. There is one thing left to decide, and Noor says so. The clock waits until that has been read. */
    private void silence(List<ServerPlayer> prey) {
        mode = ReclaimerPose.Mode.SLUMP; s.y += Math.clamp(floor() - s.y, -0.6, 0.45); lie(STRINGS); body(); int whole = s.wakes == 0 ? COUNTDOWN : SHORTER;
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
        if (s.wakes > 0) Say.tell(p, "fight.unallocated.last", Say.WHITE); else Say.voice(p, "Noor", "fight.unallocated.real", 0xFFFFFF);
        Say.tell(p, Component.empty(), () -> choices(p));
    }
    void closeBar() { if (bar != null) bar.removeAllPlayers(); bar = null; }
    void leave(ServerPlayer p) { if (bar != null) bar.removePlayer(p); }
}
