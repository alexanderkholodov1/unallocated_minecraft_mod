package org.unallocated.route;

import java.util.ArrayList;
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
 * The end of the last visit. Nothing will switch it on again, so it comes down to the arena and fights for it: it takes the console away and shoots, it throws
 * its artefacts, and when it has none left its mask stays open. Losing is impossible until then: whoever is hit or caught goes on from there. An arrow in the
 * mouth stuns it and frees the console; only that has a clock, always on screen, and the first time it runs out it costs a stage and not the game. Once the
 * order is in there is no hurry any more: it answers, for as long as somebody wants to ask.
 */
final class Showdown {
    static final int COUNTDOWN = 120 * 20, SHORTER = 75 * 20, WORDS = 6, VOLLEYS = 9, STRINGS = 5;
    /** Everybody's fear was measured. The player's is the lowest, so any limit up to it has been reached by all of them. */
    static final int LOWEST = 83;
    static final double SIZE = 0.85;
    /** The sand of the arena, out to the first step of its stands. */
    static final double SAND = 14;
    private final Route route; private final RouteState s; private final RandomSource random = RandomSource.create(); private final Endings endings;
    private final List<Shot> shots = new ArrayList<>(); private ServerBossEvent bar; private int rest, next, aiming, hits, clock, struck, told; private boolean announced, asking;
    /** Topics it has been asked about, and how often. */
    private final java.util.Map<String, Integer> asked = new java.util.LinkedHashMap<>();
    private static final class Shot { final ThreadEntity body; Vec3 at; final Vec3 speed; int age; Shot(ThreadEntity body, Vec3 at, Vec3 speed) { this.body = body; this.at = at; this.speed = speed; } }
    private ReclaimerPose.Mode mode = ReclaimerPose.Mode.HANG;

    Showdown(Route route) { this.route = route; s = route.state; endings = new Endings(route); }

    private ServerLevel world() { return route.pocket(); }
    /** How far shears reach while threads are to be cut: a little more than a hand does, because what hangs from them swings. */
    private static final double REACH = 4.5;
    private void enter(Fight to) {
        for (ServerPlayer p : route.dead()) { var reach = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE); if (reach != null) reach.setBaseValue(to == Fight.PUPPETS ? REACH : 3); }
        s.fight = to; s.ticks = s.count = 0; clearShots(); next = 40; aiming = 0; high = s.y; announced = false; closeBar(); s.setDirty(); org.unallocated.UnallocatedMod.LOGGER.info("UNALLOCATED stage={}", to);
    }

    // ------------------------------------------------------------------ it comes down
    /** How high it hangs to begin with, and how long it takes to come down. */
    private static final int HIGH = 44, DOWN = 110;
    /** The one that used to switch it on again is gone. It knows, and it is there. */
    void begin(ServerPlayer p) {
        if (s.fight != Fight.NONE) return; middle(); aside(p); gather(); told = rest = hits = 0; asking = false; asked.clear(); enter(Fight.SHOTS); Bodies.dropThreads(world()); // it needs them all here now
        for (ServerPlayer each : route.dead()) { Say.hush(each); route.tremble(each); AudioSounds.play(each, "threads", each.position()); Say.line(each, "shell.unallocated.taken", Say.LEAK); }
        route.shears(p); stock(p); Say.sound(world(), BlockPos.containing(s.x, s.y + 20, s.z), UnallocatedContent.RECLAIMER_ROAR, 6, 0.4F);
    }
    private BlockPos arena() { return s.place("arena"); }
    private void middle() { BlockPos at = arena(); s.x = at.getX() + 0.5; s.z = at.getZ() + 0.5; s.y = Bodies.ground(world(), s.x, s.z, at.getY()); }
    /** On the other side of the sand from them, so that it is seen whole and there is room to run. */
    private void aside(ServerPlayer p) { double dx = p.getX() - s.x, dz = p.getZ() - s.z, far = Math.hypot(dx, dz); if (far < 1) { dx = 1; dz = 0; far = 1; } s.x -= dx / far * 6; s.z -= dz / far * 6; s.y = Bodies.ground(world(), s.x, s.z, arena().getY()); }
    private static Component reclaimer(String key, Object... args) { return Component.literal("<Reclaimer> ").append(Component.translatable(key, args)).withColor(Say.ITS); }
    private static void says(List<ServerPlayer> players, String key, Object... args) { for (ServerPlayer p : players) Say.tell(p, reclaimer(key, args), null); }

    /** Sand that holds, on the side where they are. */
    private Vec3 firm(ServerPlayer p) {
        BlockPos at = arena(); double dx = p.getX() - at.getX(), dz = p.getZ() - at.getZ(), len = Math.max(1, Math.hypot(dx, dz)), r = Math.min(SAND - 3, len), x = at.getX() + 0.5 + dx / len * r, z = at.getZ() + 0.5 + dz / len * r; return new Vec3(x, Bodies.ground(world(), x, z, at.getY()), z);
    }
    /** "I'm stuck", and nothing else: back on the sand, on the side furthest from it, facing it. */
    void toSquare(ServerPlayer p) {
        BlockPos at = arena(); double dx = at.getX() + 0.5 - s.x, dz = at.getZ() + 0.5 - s.z, len = Math.hypot(dx, dz), back = SAND - 3; if (len < 1) { dx = 1; dz = 0; len = 1; }
        double x = at.getX() + 0.5 + dx / len * back, z = at.getZ() + 0.5 + dz / len * back; Say.move(p, world(), x, Bodies.ground(world(), x, z, at.getY()), z, (float) Math.toDegrees(Math.atan2(dx, -dz)), -8);
    }

    // ------------------------------------------------------------------ what the player does to it
    /** One of its artefacts under the shears. @param what the body that was reached, or null for the nearest */
    void cut(ServerPlayer p, net.minecraft.world.entity.Entity what) {
        if (s.fight != Fight.PUPPETS || puppet == null || puppet.phase == Puppet.TAKE || what != null && puppet.body != what) return;
        if (what != null && !p.getMainHandItem().is(net.minecraft.world.item.Items.SHEARS)) { if (clock > handsAt) { handsAt = clock + 100; Say.bar(p, "fight.unallocated.tip.hands"); } return; }
        Puppet q = puppet; puppet = null; q.fall(); fallen.put(q.id, q); s.count++; s.setDirty(); pause = 50; Say.sound(world(), q.body.blockPosition(), UnallocatedContent.THREAD_SNAP, 3, 0.8F);
        if (s.count >= STRINGS) { enter(Fight.MOUTH); rest = 60; says(route.dead(), "fight.unallocated.none"); }
    }
    private int handsAt;
    void choices(ServerPlayer p) { for (String way : new String[] {"limite", "kill", "medir"}) { Say.line(p, "fight.unallocated.choose." + way, Say.YELLOW); Say.line(p, "fight.unallocated.choose." + way + ".what", Say.WHITE); } }
    /** The one order, however it is written. Returns false when the line is something else. */
    boolean order(ServerPlayer p, String line) {
        String command = Console.command(line.split(" ")[0]); int number = Console.number(line);
        if (command.equals("kill") || command.isEmpty() && number >= Console.PID) {
            if (number == Console.WATCHMAN || number < 0 && line.contains("vigil")) { Say.line(p, "shell.unallocated.kill.already", Say.GREY); return true; }
            if (number == Console.PID || Console.named(line)) { decide(Fight.KILLED); return true; } return false;
        }
        if (!Console.isOrder(line)) return false;
        if (Console.named(line)) { decide(Fight.POISON); return true; }
        if (command.equals("medir")) { Say.line(p, "shell.unallocated.medir.wrong", Say.GREY); return true; }
        if (number < 0) { Say.line(p, "shell.unallocated.limite.which", Say.GREY); return true; }
        if (number > LOWEST) { Say.line(p, number > 100 ? "shell.unallocated.limite.nobody" : "shell.unallocated.limite.you", Say.WHITE, LOWEST); return true; }
        s.limit = number; decide(Fight.COMPLETE); return true;
    }
    /** It is in, and it cannot be taken back. Before it takes effect there is time. */
    private void decide(Fight ending) {
        s.order = ending; enter(Fight.ASK); asked.clear(); asking = false; for (ServerPlayer p : route.dead()) { Say.hush(p); Say.line(p, "shell.unallocated.order.in", Say.WHITE); }
        says(route.dead(), "talk.unallocated.open"); for (ServerPlayer p : route.dead()) Say.tell(p, Component.empty(), () -> offer(p));
    }
    private void close() { Fight ending = s.order == Fight.NONE ? Fight.CONSUMED : s.order; route.dead().forEach(Say::hush); enter(ending); }
    /** Building and tests: straight to a stage. */
    void jump(ServerPlayer p, Fight stage) { if (stage == Fight.STUN) stun(); else if (stage == Fight.ASK) { s.limit = LOWEST; decide(Fight.COMPLETE); } else { enter(stage); if (stage == Fight.SHOTS) s.ticks = DOWN; } }

    // ------------------------------------------------------------------ every tick
    void tick(List<ServerPlayer> players) {
        if (s.fight == Fight.NONE) return;
        clock++;
        if (route.ending()) { s.ticks++; s.setDirty(); endings.tick(players); return; }
        List<ServerPlayer> prey = players.stream().filter(p -> p.isAlive() && p.level() == world() && route.traveler(p).dead).toList();
        if (prey.isEmpty()) return; // nobody to hunt: everything waits
        s.ticks++; s.setDirty(); for (ServerPlayer each : prey) if (each.getY() < arena().getY() - 20 && !route.fall.on(each)) route.fall.back(each, route.traveler(each), firm(each), 11, q -> { });
        ServerPlayer p = prey.stream().min(java.util.Comparator.comparingDouble(q -> Math.hypot(q.getX() - s.x, q.getZ() - s.z))).get();
        if (held > 0) holding(prey); fly(prey);
        switch (s.fight) { case SHOTS -> shooting(p, prey); case PUPPETS -> strings(p); case MOUTH -> mouth(p, prey); case STUN -> stunned(prey); default -> asking(prey); }
        if (s.fight.compareTo(Fight.STUN) < 0) { show(prey); if (s.ticks % 24 == 0) for (ServerPlayer each : prey) Say.sound(world(), each.blockPosition(), UnallocatedContent.HEARTBEAT, 0.8F, 1.15F); }
    }
    private double floor() { return Bodies.ground(world(), s.x, s.z, world().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(s.x), (int) Math.floor(s.z)) + 1); }
    private void body() {
        var giant = route.bodies.giant(world(), s.x, s.y, s.z, SIZE, held > 0 || caught != null ? ReclaimerPose.Mode.GRAB : mode); ServerPlayer near = (ServerPlayer) world().getNearestPlayer(giant, 120);
        if (near != null && mode != ReclaimerPose.Mode.SLUMP) Bodies.face(giant, near);
        // It has them all on its own threads from the moment it comes down for somebody.
        double high = -ReclaimerPose.trunk(giant.mode()) / 8 * SIZE; hub = hub == 0 ? high : hub + (high - hub) * 0.12; route.bodies.hub = new Vec3(s.x, s.y + hub, s.z); double come = s.fight == Fight.NONE ? 0 : s.fight != Fight.SHOTS ? 1 : Math.min(1, s.ticks / (double) DOWN); route.bodies.down = come * come * (3 - 2 * come);
    }
    private double hub;
    /** Out of its hands, while it lifts them to its face. */
    @Nullable Vec3 grip(ServerPlayer p) { return !p.getUUID().equals(caught) || route.bodies.giant() == null ? null : ReclaimerEntity.world(new Vec3(s.x, s.y, s.z), route.bodies.giant().getYRot(), (float) SIZE, new org.joml.Vector3f(0, ReclaimerPose.FACE_Y - 16, ReclaimerPose.FACE_Z + 10)); }

    // ------------------------------------------------------------------ it shoots
    /** It shoots from this far, and steps back from whoever gets closer: under its legs there is nothing to see and nowhere to go. */
    private static final double RANGE = 12.5;
    /** Down it comes, and then it walks about the sand after them, stops, draws, and shoots where they are. */
    private void shooting(ServerPlayer p, List<ServerPlayer> prey) {
        yours(p); double floor = Bodies.ground(world(), s.x, s.z, arena().getY() + 1);
        if (s.ticks <= DOWN) {
            double left = 1 - s.ticks / (double) DOWN; mode = ReclaimerPose.Mode.HANG; s.y = floor + HIGH * left * left; body(); s.y = floor; if (s.ticks < DOWN) return;
            Say.sound(world(), BlockPos.containing(s.x, s.y, s.z), SoundEvents.GENERIC_EXPLODE.value(), 2, 0.4F); world().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, s.x, s.y + 0.5, s.z, 80, 5, 0.3, 5, 0.02);
            for (ServerPlayer each : prey) { Say.screen(each, "FOV", 14, -0.6); says(List.of(each), "fight.unallocated.open.0"); says(List.of(each), "fight.unallocated.open.1"); } next = 130; return;
        }
        double dx = p.getX() - s.x, dz = p.getZ() - s.z, far = Math.max(0.01, Math.hypot(dx, dz)); mode = aiming > 0 ? ReclaimerPose.Mode.AIM : ReclaimerPose.Mode.WALK; if (rest > 0) rest--;
        if (rest == 0 && aiming == 0 && (far > RANGE || far < RANGE - 2)) { double step = far > RANGE ? Math.min(0.09, far - RANGE) : -0.07, x = s.x + dx / far * step, z = s.z + dz / far * step; if (Math.hypot(x - arena().getX() - 0.5, z - arena().getZ() - 0.5) < SAND - 6) { s.x = x; s.z = z; } }
        s.y += Math.clamp(floor - s.y, -0.4, 0.4); body(); if (rest == 0 && far < 4 && p.getY() - s.y < 5) { capture(p); return; }
        if (rest == 0) volley(p, s.count < 2 ? 1 : s.count < 6 ? 3 : 5, Math.max(36, 70 - s.count * 4), 0.5 + s.count * 0.02);
        if (s.count >= VOLLEYS && shots.isEmpty()) { enter(Fight.PUPPETS); for (ServerPlayer each : prey) route.tremble(each); }
    }
    /** It draws for a second, with a line to where it will go, and lets fly: as many as that, spread to both sides. */
    private void volley(ServerPlayer p, int many, int every, double speed) {
        if (held > 0) return; if (aiming == 0) { if (--next <= 0 && s.count < VOLLEYS) { aiming = 24; Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.DRAW, 3, 1); } return; }
        Vec3 from = muzzle(p), to = p.position().add(0, 0.9, 0); if (aiming % 4 == 0) for (int i = 1; i < 12; i++) { Vec3 at = from.lerp(to, i / 12.0); world().sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xD01020, 0.7F), at.x, at.y, at.z, 1, 0, 0, 0, 0); }
        if (--aiming > 0) return; next = every; s.count++; double yaw = Math.atan2(to.z - from.z, to.x - from.x), flat = Math.hypot(to.x - from.x, to.z - from.z), down = (to.y - from.y) / Math.max(1, flat);
        for (int i = 0; i < many; i++) { double a = yaw + (i - (many - 1) / 2.0) * 0.3; shoot(from, new Vec3(Math.cos(a), down, Math.sin(a)).normalize().scale(speed)); } Say.sound(world(), BlockPos.containing(from), UnallocatedContent.SHOT, 3, 1);
    }
    private Vec3 muzzle(ServerPlayer p) { double dx = p.getX() - s.x, dz = p.getZ() - s.z, far = Math.max(1, Math.hypot(dx, dz)); return new Vec3(s.x + dx / far * 2.5, s.y + (s.fight == Fight.MOUTH ? 3.2 : 5), s.z + dz / far * 2.5); }
    private void shoot(Vec3 from, Vec3 speed) { ThreadEntity body = Bodies.thread(world(), ThreadEntity.BOLT, from.x, from.y, from.z, from.subtract(speed.scale(3))); if (body != null) shots.add(new Shot(body, from, speed)); }
    private void fly(List<ServerPlayer> prey) {
        // Whoever is hit may be caught, and then there are no shots any more.
        for (Shot shot : List.copyOf(shots)) {
            if (!shots.contains(shot)) continue; Vec3 to = shot.at.add(shot.speed); shot.age++; var hit = world().clip(new net.minecraft.world.level.ClipContext(shot.at, to, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, shot.body)); boolean wall = hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS; if (wall) to = hit.getLocation();
            for (ServerPlayer p : prey) if (clock > struck && held == 0 && p.getBoundingBox().inflate(0.35).clip(shot.at, to).isPresent()) { struck(p, shot.speed); wall = true; }
            shot.at = to; shot.body.snapTo(to.x, to.y, to.z, 0, 0); Vec3 hub = route.bodies.hub == null ? to.subtract(shot.speed.scale(4)) : route.bodies.hub, back = shot.speed.normalize().scale(-Math.min(7, to.distanceTo(hub))); shot.body.sky(back.x, back.y, back.z);
            if (!wall && shot.age < 90) continue; shots.remove(shot); shot.body.discard(); var ground = world().getBlockState(BlockPos.containing(to.add(shot.speed.normalize().scale(0.3)))); if (!ground.isAir()) world().sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground), to.x, to.y, to.z, 18, 0.2, 0.2, 0.2, 0.1); Say.sound(world(), BlockPos.containing(to), UnallocatedContent.HIT, 1.2F, 1);
        }
    }
    /** It throws them back and turns the world for a moment. Every fourth one, it has them. */
    private void struck(ServerPlayer p, Vec3 way) {
        struck = clock + 30; Fall.push(p, new Vec3(way.x * 1.4, 0.38, way.z * 1.4)); Say.screen(p, "FOV", 14, -0.8); Say.sound(world(), p.blockPosition(), SoundEvents.PLAYER_HURT, 1, 0.8F); p.connection.send(new net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket(p)); if (++hits % 4 == 0) capture(p);
    }
    void clearShots() { for (Shot shot : shots) shot.body.discard(); shots.clear(); }

    // ------------------------------------------------------------------ its mask stays open
    private static final int OPEN = 80, SHUT = 60;
    /** With nothing left to throw it hangs over the sand with its face open, shuts it, shoots, and opens it again. What goes in there reaches it. */
    private void mouth(ServerPlayer p, List<ServerPlayer> prey) {
        lie(STRINGS); BlockPos at = arena(); double floor = Bodies.ground(world(), at.getX() + 0.5, at.getZ() + 0.5, at.getY() + 1); s.x += (at.getX() + 0.5 - s.x) * 0.05; s.z += (at.getZ() + 0.5 - s.z) * 0.05; s.y += Math.clamp(floor - s.y, -0.25, 0.25);
        int beat = s.ticks % (OPEN + SHUT); boolean open = beat < OPEN && s.ticks > 40; mode = open ? ReclaimerPose.Mode.LUNGE : ReclaimerPose.Mode.HANG; body(); if (s.ticks % 40 == 0) stock(p);
        if (open && (beat == 0 || s.ticks == 41)) Say.sound(world(), BlockPos.containing(s.x, s.y + 3, s.z), UnallocatedContent.OPEN, 3.5F, 1); if (beat == OPEN && s.ticks > 41) Say.sound(world(), BlockPos.containing(s.x, s.y + 3, s.z), UnallocatedContent.SHUT, 3, 1); if (rest > 0) rest--; else if (!open) { s.count = Math.min(s.count, VOLLEYS - 1); volley(p, 3, 40, 0.6); } else aiming = 0;
        for (var arrow : world().getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class), new net.minecraft.world.phys.AABB(s.x - 7, s.y - 1, s.z - 7, s.x + 7, s.y + 12, s.z + 7), a -> !a.isRemoved())) {
            Vec3 from = arrow.position(), to = from.add(arrow.getDeltaMovement()); if (arrow.getDeltaMovement().length() < 0.4) continue; double near = 99; for (int i = 0; i <= 8; i++) { Vec3 q = from.lerp(to, i / 8.0); if (q.y > s.y + 0.4 && q.y < s.y + 7) near = Math.min(near, Math.hypot(q.x - s.x, q.z - s.z)); }
            if (near > 2.6) continue; arrow.discard(); if (open) { stun(); return; } Say.sound(world(), BlockPos.containing(from), SoundEvents.SHIELD_BLOCK.value(), 1.5F, 0.8F); for (ServerPlayer each : prey) Say.bar(each, "fight.unallocated.tip.shut");
        }
    }
    /** The champion's bow lies where it always did, and there is always an arrow for it. */
    private void stock(ServerPlayer p) {
        var carried = p.containerMenu.getCarried(); boolean bow = carried.is(net.minecraft.world.item.Items.BOW), arrows = carried.is(net.minecraft.world.item.Items.ARROW); for (int i = 0; i < p.getInventory().getContainerSize(); i++) { var item = p.getInventory().getItem(i); bow |= item.is(net.minecraft.world.item.Items.BOW); arrows |= item.is(net.minecraft.world.item.Items.ARROW); }
        if (bow && arrows || !(world().getBlockEntity(s.place("arena.chest")) instanceof net.minecraft.world.Container chest)) return;
        for (int i = 0; i < chest.getContainerSize(); i++) { var item = chest.getItem(i); bow |= item.is(net.minecraft.world.item.Items.BOW); arrows |= item.is(net.minecraft.world.item.Items.ARROW); }
        // Nobody is left without a way on for not having picked it up before.
        if (!bow) p.getInventory().add(org.unallocated.map.Lived.trophy(world())); if (!arrows) p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW, 16));
    }

    // ------------------------------------------------------------------ stunned
    /** The scream lasts this long before the weight of it comes down: it is in the sound. */
    private static final int REELS = 31;
    /** So much of it comes down that whoever stands where it falls is thrown clear. */
    private void clear(List<ServerPlayer> prey) {
        for (ServerPlayer p : prey) { double dx = p.getX() - s.x, dz = p.getZ() - s.z, far = Math.hypot(dx, dz); if (far > 11) continue; if (far < 0.5) { dx = 1; dz = 0; far = 1; } Fall.push(p, new Vec3(dx / far * 1.25, 0.42, dz / far * 1.25)); Say.screen(p, "FOV", 14, -0.5); }
    }
    private void stun() {
        enter(Fight.STUN); s.countdown = s.wakes == 0 ? COUNTDOWN : SHORTER; mode = ReclaimerPose.Mode.SELF; Say.sound(world(), BlockPos.containing(s.x, s.y + 4, s.z), UnallocatedContent.STUN, 5, 1);
        for (ServerPlayer each : route.dead()) { Say.hush(each); AudioSounds.stop(each); route.music(each, ""); each.removeEffect(MobEffects.DARKNESS); Say.untitle(each); Say.screen(each, "FOV", 20, -1); }
    }
    /** It let go of the console. The three orders are on screen, and the clock waits until they have been read. */
    private void stunned(List<ServerPlayer> prey) {
        // Its hands go to its face first. Then whatever held it up lets go.
        mode = s.ticks < REELS ? ReclaimerPose.Mode.SELF : ReclaimerPose.Mode.SLUMP; if (s.ticks == REELS) world().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, s.x, s.y + 0.5, s.z, 120, 6, 0.4, 6, 0.03); s.y += Math.clamp(floor() - s.y, -0.6, 0.45); lie(STRINGS); body(); if (s.ticks == REELS - 7 || s.ticks == REELS + 9) clear(prey); if (s.ticks < REELS + 20) return; int whole = s.wakes == 0 ? COUNTDOWN : SHORTER;
        if (s.count == 0) {
            if (!announced) { announced = true; for (ServerPlayer p : prey) { Say.line(p, "shell.unallocated.free", Say.WHITE); if (s.wakes > 0) Say.tell(p, "fight.unallocated.last", Say.WHITE); Say.tell(p, Component.empty(), () -> choices(p)); } return; }
            if (!prey.stream().allMatch(Say::read) && s.ticks < 1600) return; s.count = 1; s.setDirty();
        }
        s.countdown--; HoldClock left = new HoldClock(s.countdown, whole); if (bar == null) bar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS); for (ServerPlayer p : prey) bar.addPlayer(p);
        bar.setProgress(left.share()); bar.setColor(left.seconds() <= 20 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW); bar.setName(Component.translatable("fight.unallocated.left", left.seconds()));
        if (left.ticks() <= 20 * 20 && left.ticks() % 20 == 0) for (ServerPlayer p : prey) p.level().playSound(null, p.blockPosition(), UnallocatedContent.TERMINAL, net.minecraft.sounds.SoundSource.MASTER, 0.7F, 0.6F);
        if (left.ticks() > 0) return; if (s.wakes++ > 0) { enter(Fight.CONSUMED); return; }
        enter(Fight.MOUTH); rest = 90; for (ServerPlayer p : prey) { Say.tell(p, "fight.unallocated.woke", Say.WHITE); AudioSounds.play(p, "threads", p.position()); }
    }

    // ------------------------------------------------------------------ what it is asked
    private int nod;
    /** Things to ask that have not been asked: clicked, they are written for whoever is writing. */
    private void offer(ServerPlayer p) {
        var line = Component.empty(); int n = 0;
        for (String topic : Talk.OFFERED) if (!asked.containsKey(topic) && n++ < 3) {
            var words = Component.translatable("talk.unallocated.ask." + topic); String plain = words.getString().equals("talk.unallocated.ask." + topic) ? topic : words.getString();
            line.append(n > 1 ? "\n" : "").append(Component.literal("[").append(words).append("]").withStyle(style -> style.withColor(Say.YELLOW).withClickEvent(new net.minecraft.network.chat.ClickEvent.SuggestCommand(plain))));
        }
        // Nobody has to ask anything: the way out of the talk is always offered.
        var bye = Component.translatable("talk.unallocated.bye");
        line.append(n > 0 ? "\n" : "").append(Component.literal("[").append(bye).append("]").withStyle(style -> style.withColor(Say.GREY).withClickEvent(new net.minecraft.network.chat.ClickEvent.SuggestCommand("adiós"))));
        Say.offer(p, line);
    }
    void talk(ServerPlayer p, String raw, String line) {
        Say.raw(p, "<" + p.getGameProfile().name() + "> " + raw, 0xFFFFFF); Say.catchUp(p); if (s.count > WORDS) return;
        if (asking) { s.count = WORDS + 1; s.ticks = 0; says(List.of(p), "talk.unallocated.heard"); return; }
        String topic = Talk.topic(line); if (topic.equals("done")) { question(); return; }
        int before = asked.merge(topic, 1, Integer::sum) - 1; String key = topic.isEmpty() ? "talk.unallocated.any." + before % 3 : "talk.unallocated." + topic + "." + Math.min(1, before); s.count++; s.setDirty(); int now = s.count;
        // It takes a moment, and its body does too.
        route.later(26, () -> { if (s.fight != Fight.ASK) return; nod = 30; Say.sound(world(), BlockPos.containing(s.x, s.y + 6, s.z), UnallocatedContent.SPEAKS, 2, 1); Say.catchUp(p); Say.tell(p, reclaimer(key), null); if (now >= WORDS) question(); else if (now == s.count) offer(p); });
    }
    /** And then it asks: the one thing it has not been able to work out. */
    private void question() { if (asking) return; asking = true; says(route.dead(), "talk.unallocated.ask"); }
    /** It bends down to them, as far away as its own neck is long, and listens. Nobody is hurried: it ends when they have no more to say. */
    private void asking(List<ServerPlayer> prey) {
        lie(STRINGS); mode = s.ticks < 60 ? ReclaimerPose.Mode.SLUMP : ReclaimerPose.Mode.LISTEN; if (nod > 0) nod--; double low = Math.sin(nod / 30.0 * Math.PI) * 0.35;
        ServerPlayer p = prey.getFirst(); double dx = p.getX() - s.x, dz = p.getZ() - s.z, far = Math.max(0.01, Math.hypot(dx, dz)), step = s.ticks < 60 ? 0 : far < 9.5 ? -0.05 : far > 12 ? 0.07 : 0, x = s.x + dx / far * step, z = s.z + dz / far * step; if (Math.hypot(x - arena().getX() - 0.5, z - arena().getZ() - 0.5) < SAND - 4) { s.x = x; s.z = z; }
        s.y += Math.clamp(floor() - s.y, -0.4, 0.4); s.y -= low; body(); s.y += low;
        if (s.count > WORDS && s.ticks > 60 && prey.stream().allMatch(Say::read)) close();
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
    /** How long it takes to climb over the sand, and how high it hangs there. */
    private static final int CLIMB = 80; private static final double OVER = 13;
    private @Nullable Puppet puppet; final Map<String, Puppet> fallen = new java.util.LinkedHashMap<>(); private int pause; private double high; private @Nullable ArtifactEntity mine;

    /** For the last visit they repeat themselves round the arena, where whoever arrives walks among them. Their old places are kept. */
    private void gather() {
        if (s.places.containsKey("you.spot")) return; double[] round = {0.75, 2.3, -0.75, -2.3, 3.6}; BlockPos plaza = arena();
        for (int i = 0; i < ORDER.length; i++) {
            BlockPos was = s.places.get(ORDER[i] + ".spot"); if (was != null) s.places.put(ORDER[i] + ".home", was); BlockPos at = null;
            for (int tries = 0; at == null || tries < 60 && !(open(at) && apart(at, i)); tries++) { double a = round[i] + tries * 0.11, r = 9 + tries % 4; at = BlockPos.containing(plaza.getX() + Math.cos(a) * r, plaza.getY(), plaza.getZ() + Math.sin(a) * r); at = at.atY((int) Math.round(Bodies.ground(world(), at.getX() + 0.5, at.getZ() + 0.5, plaza.getY()))); }
            s.places.put(ORDER[i] + ".spot", at);
        }
        s.setDirty();
    }
    /** Each back to its own place in the copy. */
    void ungather() { for (String who : ORDER) { BlockPos home = s.places.remove(who + ".home"); if (home != null) s.places.put(who + ".spot", home); } s.places.remove("you.spot"); s.setDirty(); }
    /** Room for each to do what it does. */
    private boolean apart(BlockPos at, int before) { for (int i = 0; i < before; i++) if (s.place(ORDER[i] + ".spot").distSqr(at) < 25) return false; return true; }
    private boolean open(BlockPos at) { for (BlockPos near : BlockPos.betweenClosed(at.offset(-2, 0, -2), at.offset(2, 2, 2))) if (!world().isEmptyBlock(near)) return false; return world().getBlockState(at.below()).isSolidRender(); }
    /** Their own artifact is there from the start. It does nothing. It only looks at them. */
    private void yours(ServerPlayer p) {
        if (mine == null || mine.isRemoved()) { BlockPos at = s.place("you.spot"); mine = Bodies.artifact(world(), Bodies.own(p), p.getName(), "you", null, at.getX() + 0.5, at.getY(), at.getZ() + 0.5); mine.act(ArtifactPose.Act.STARE); }
        Bodies.face(mine, p); route.bodies.tie(mine);
    }
    private Vec3 hand(int i) { var giant = route.bodies.giant(); return ReclaimerEntity.world(new Vec3(s.x, s.y, s.z), giant == null ? 0 : giant.getYRot(), (float) SIZE, ReclaimerPose.hand(i, world().getGameTime() % 1_000_000)); }
    /** It hangs over the sand and works them with its own hands, one at a time; the last one is the player's own. */
    private void strings(ServerPlayer p) {
        BlockPos plaza = arena(); double floor = Bodies.ground(world(), plaza.getX() + 0.5, plaza.getZ() + 0.5, plaza.getY()), up = Math.min(1, s.ticks / (double) CLIMB); up = up * up * (3 - 2 * up);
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
                var who = route.dead(); if (who.isEmpty()) return; ArtifactEntity body = id.equals("you") ? mine : route.bodies.take(id); if (id.equals("you")) mine = null; BlockPos at = s.places.getOrDefault(id + ".spot", arena()); if (body == null || body.isRemoved()) body = id.equals("you") ? Bodies.artifact(world(), Bodies.own(who.getFirst()), who.getFirst().getName(), id, null, at.getX() + 0.5, at.getY(), at.getZ() + 0.5) : Bodies.kept(world(), id, at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                q = new Puppet(id, body, 0); q.fall(); fallen.put(id, q);
            }
            if (q.phase != Puppet.DOWN) continue; double floor = Bodies.ground(world(), q.x, q.z, q.y, 40); q.down = Math.min(1.2, q.down + 0.08); q.y = Math.max(floor, q.y - q.down); if (q.y <= floor) q.down = 0; Bodies.place(q.body, q.x, q.y, q.z, q.body.getYRot(), 0);
        }
    }
    void clearPuppets() { if (puppet != null) puppet.body.discard(); puppet = null; for (Puppet q : fallen.values()) q.body.discard(); fallen.clear(); if (mine != null) mine.discard(); mine = null; route.bodies.giveBack(); route.bodies.hub = null; }

    /** What it has left, over the fight. */
    private void show(List<ServerPlayer> prey) {
        if (s.fight == Fight.SHOTS && s.ticks < DOWN) return; if (bar == null) bar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10); for (ServerPlayer each : prey) bar.addPlayer(each);
        if (s.ticks % 5 == 0) switch (s.fight) {
            case SHOTS -> { bar.setName(Component.translatable("fight.unallocated.bar")); bar.setProgress(Math.clamp(1 - s.count / (float) VOLLEYS, 0, 1)); }
            case PUPPETS -> { bar.setName(Component.translatable("fight.unallocated.bar.puppets", STRINGS - s.count)); bar.setProgress(Math.clamp(1 - s.count / (float) STRINGS, 0, 1)); }
            default -> { bar.setColor(BossEvent.BossBarColor.WHITE); bar.setName(Component.translatable("fight.unallocated.bar.mouth")); bar.setProgress(1); }
        }
        // One thing at a time, each when it is of use.
        if (s.fight == Fight.SHOTS && s.ticks > DOWN + 60) tip(prey, 1, "fight.unallocated.tip.shots"); if (s.fight == Fight.MOUTH && s.ticks > 90) tip(prey, 8, "fight.unallocated.tip.mouth");
    }
    private void tip(List<ServerPlayer> prey, int bit, String key) { if ((told & bit) != 0) return; told |= bit; for (ServerPlayer p : prey) Say.bar(p, key); }
    /** How long it looks at whoever it has caught, and who that is. */
    private static final int LOOK = 52; private int held; private java.util.UUID caught;
    /** Where the eyes of somebody lifted to its face are. */
    Vec3 face(ServerPlayer p) { double yaw = Math.toDegrees(Math.atan2(-(p.getX() - s.x), p.getZ() - s.z)); return ReclaimerEntity.world(new Vec3(s.x, s.y, s.z), (float) yaw, (float) SIZE, new org.joml.Vector3f(0, ReclaimerPose.FACE_Y, ReclaimerPose.FACE_Z)).subtract(0, 1.5, 0); }
    /** For good, this time. */
    void keep(ServerPlayer p) { caught = p.getUUID(); held = 1; }
    boolean holds(ServerPlayer p) { return held > 0 && p.getUUID().equals(caught); }
    /** A thread takes them off the ground and up to its face. It looks, it says what it sees, and it lets them drop. */
    private void capture(ServerPlayer p) {
        if (held > 0 || route.fall.on(p)) return; s.captures++; rest = 400; clearShots(); aiming = 0; caught = p.getUUID(); Say.hush(p); p.sendOverlayMessage(Component.empty()); Say.sound(world(), p.blockPosition(), UnallocatedContent.FOUND, 2, 1);
        route.fall.haul(p, List.of(p.position().add(0, 3, 0), face(p)), 0.7, q -> { held = LOOK; q.setNoGravity(true); Say.sound(world(), q.blockPosition(), UnallocatedContent.RECLAIMER_BREATH, 2, 0.6F); });
    }
    private void holding(List<ServerPlayer> prey) {
        held--; ServerPlayer p = prey.stream().filter(q -> q.getUUID().equals(caught)).findFirst().orElse(null); if (p == null) { held = 0; caught = null; return; }
        route.fall.rope(p);
        if (held == LOOK - 14) says(List.of(p), "fight.unallocated.captured");
        if (held > 0) { Fall.push(p, face(p).subtract(p.position()).scale(0.3)); return; }
        double dx = p.getX() - s.x, dz = p.getZ() - s.z, len = Math.max(0.5, Math.hypot(dx, dz)); BlockPos plaza = arena();
        // Always towards the sand, wherever it stands.
        if (Math.hypot(p.getX() - plaza.getX(), p.getZ() - plaza.getZ()) > 8) { dx = plaza.getX() + 0.5 - p.getX(); dz = plaza.getZ() + 0.5 - p.getZ(); len = Math.max(0.5, Math.hypot(dx, dz)); }
        caught = null; route.fall.release(p); p.setNoGravity(false); Fall.push(p, new Vec3(dx / len * 0.9, 0.3, dz / len * 0.9)); rest = 110 + 30 * s.captures; Say.sound(world(), p.blockPosition(), UnallocatedContent.THREAD_SNAP, 2, 0.7F);
    }
    void closeBar() { if (bar != null) bar.removeAllPlayers(); bar = null; }
    void leave(ServerPlayer p) { if (bar != null) bar.removePlayer(p); }
}
