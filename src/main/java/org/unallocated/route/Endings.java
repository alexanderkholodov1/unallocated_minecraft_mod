package org.unallocated.route;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.unallocated.audio.AudioSounds;
import org.unallocated.content.ArtifactEntity;
import org.unallocated.content.ArtifactPose;
import org.unallocated.content.ReclaimerPose;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.route.RouteState.Fight;

/**
 * The four ways it ends, played out before the closing text, round whoever gave the order and wherever they stand: nobody is taken anywhere. Each is a list
 * of beats: one thing happens, and the next one waits until it has been read or seen. How far the list got is saved, so closing the game loses nothing.
 */
final class Endings {
    /** @param hold ticks to look at it, on top of what its words take to read */
    private record Beat(int hold, Runnable what) {}
    private static final int WHITE = 0xFFFFFF, WIDE = 44;
    /** It comes to whoever called it and stops this far from them. */
    private static final double NEAR = 11;
    private final Route route; private final RouteState s; private final RandomSource random = RandomSource.create();
    private List<Beat> beats; private List<ServerPlayer> players = List.of(); private int hold, stuck, gone, risen, spread; private boolean comes, home, fades, heals, whitens;
    private ReclaimerPose.Mode mode = ReclaimerPose.Mode.SLUMP;
    Endings(Route route) { this.route = route; s = route.state; }
    private ServerLevel world() { return route.pocket(); }

    void tick(List<ServerPlayer> all) {
        players = all; if (all.isEmpty()) return; company(all.getFirst());
        if (beats == null) { beats = new ArrayList<>(); route.fight.closeBar(); switch (s.fight) { case COMPLETE -> complete(); case KILLED -> killed(); case POISON -> poison(); default -> consumed(); } }
        around(); if (hold > 0) { hold--; return; }
        if (!all.stream().allMatch(Say::read) && ++stuck < 600) return;
        stuck = 0; if (s.count >= beats.size()) { route.finish(all, s.fight.name()); return; }
        Beat next = beats.get(s.count++); s.setDirty(); hold = next.hold; next.what.run();
    }
    private void then(int hold, Runnable what) { beats.add(new Beat(hold, what)); }
    private void says(int hold, String key, Object... args) { then(hold, () -> { for (ServerPlayer p : players) Say.tell(p, Component.literal("<Reclaimer> ").append(Component.translatable(key, args)).withColor(Say.ITS), null); }); }
    private void voice(int hold, String who, String key) { then(hold, () -> { for (ServerPlayer p : players) Say.voice(p, who, key, WHITE); }); }
    private void leaves(int hold, String who) { then(hold, () -> { for (ServerPlayer p : players) { FakeRoster.remove(p, who); Say.tell(p, Component.translatable("multiplayer.player.left", who).withColor(Say.YELLOW), null); } }); }
    /** The name was in use, and it is free: whoever it belongs to can come in. */
    private void joins(int hold, String who) { then(hold, () -> { for (ServerPlayer p : players) { FakeRoster.add(p, who, 60); Say.tell(p, Component.translatable("multiplayer.player.joined", who).withColor(Say.YELLOW), null); } }); }
    private void quiet() { for (ServerPlayer p : players) AudioSounds.stop(p); }
    private void sound(net.minecraft.sounds.SoundEvent what, float volume, float pitch) { Say.sound(world(), BlockPos.containing(s.x, s.y + 4, s.z), what, volume, pitch); }

    // ------------------------------------------------------------------ what is there while the beats go by
    private void around() {
        if (home || players.stream().noneMatch(p -> p.level() == world())) { home = true; return; }
        ServerPlayer p = players.getFirst(); route.fight.lie(Showdown.STRINGS); if (route.fight.holds(p) && !route.fall.on(p)) { p.setNoGravity(true); route.fall.rope(p); Fall.push(p, route.fight.face(p).subtract(p.position()).scale(0.3)); }
        if (s.fight == Fight.POISON && whitens) { spread++; whiten(p); } if (heals) { spread++; heal(p); }
        double dx = p.getX() - s.x, dz = p.getZ() - s.z, far = Math.max(0.1, Math.hypot(dx, dz)), floor = Bodies.ground(world(), s.x, s.z, s.y); s.y += Math.clamp(floor - s.y, -0.4, 0.4);
        boolean walks = comes && far > NEAR; if (walks) { double step = Math.min(0.32, far - NEAR); s.x += dx / far * step; s.z += dz / far * step; }
        if (gone < 100) {
            boolean shakes = mode == ReclaimerPose.Mode.SELF; var giant = route.bodies.giant(world(), s.x + (shakes ? random.nextGaussian() * 0.03 : 0), s.y, s.z + (shakes ? random.nextGaussian() * 0.03 : 0), Showdown.SIZE, walks ? ReclaimerPose.Mode.WALK : mode); if (mode != ReclaimerPose.Mode.SLUMP) Bodies.face(giant, p);
            if (fades && ++gone > 0) giant.fade(gone / 100F); if (shakes && s.ticks % 17 == 0) sound(random.nextBoolean() ? UnallocatedContent.RECLAIMER_CLICK : UnallocatedContent.RECLAIMER_WHISPER, 1.6F, 0.5F + random.nextFloat());
        } else route.bodies.clearGiant();
        if (s.fight == Fight.COMPLETE) let(); else if (s.fight == Fight.KILLED || s.fight == Fight.CONSUMED) again(p);
        for (ServerPlayer each : players) if (each.getY() < s.place("arena").getY() - 28 && !route.fall.on(each)) { BlockPos plaza = s.place("arena"); route.fall.back(each, route.traveler(each), new Vec3(plaza.getX() + 0.5, plaza.getY() + 1, plaza.getZ() - 8.5), 11, q -> { }); }
    }
    /** One more of them gets up from where it fell. */
    private void rise(int which) {
        risen = Math.max(risen, which); var q = route.fight.fallen.get(Showdown.ORDER[which - 1]); if (q == null || q.phase != Showdown.Puppet.DOWN) return;
        q.phase = Showdown.Puppet.UP; q.since = 0; q.body.tied(ArtifactEntity.FREE); q.body.act(ArtifactPose.Act.RISE); Say.sound(world(), q.body.blockPosition(), UnallocatedContent.THREAD_VIBRATE, 2, 0.9F + which * 0.12F);
    }
    /** On its feet at last, with nothing holding it; it looks at its hands, and there is less and less of it. */
    private void let() {
        for (var q : route.fight.fallen.values()) if (q.phase == Showdown.Puppet.UP) {
            q.since++; if (q.since > 60) Bodies.place(q.body, q.x, q.y += 0.012, q.z, q.body.getYRot(), 0); if (q.since == 96) q.body.seen(false);
            if (q.since > 60 && q.since < 110 && q.since % 3 == 0) world().sendParticles(ParticleTypes.END_ROD, q.x, q.y + 1, q.z, 3, 0.25, 0.6, 0.25, 0.01);
        }
    }
    /** Nobody erased them: they get up, walk back to where they were, and go on from the beginning. */
    private void again(ServerPlayer p) {
        for (var q : route.fight.fallen.values()) if (q.phase == Showdown.Puppet.UP) {
            q.since++; if (q.since < 64) continue; BlockPos spot = s.places.getOrDefault(q.id + ".spot", s.place("arena")); Tape tape = Tape.ALL.get(q.id);
            if (tape != null && q.arrived) {
                int time = q.since; var f = tape.frame(time); double x = spot.getX() + 0.5 + f.x(), z = spot.getZ() + 0.5 + f.z(); q.body.seen(!f.cut()); q.body.act(f.act()); Bodies.place(q.body, x, Bodies.ground(world(), x, z, spot.getY()) + f.lift(), z, f.yaw(), f.pitch());
                if (q.id.equals("kai") && f.act() == ArtifactPose.Act.DIG && time % 14 == 0) Say.sound(world(), q.body.blockPosition(), SoundEvents.STONE_HIT, 1.6F, 0.62F); continue;
            }
            // Theirs walks round the arena, as they did, and does not stop.
            BlockPos plaza = s.place("arena"); double angle = Math.atan2(q.z - plaza.getZ() - 0.5, q.x - plaza.getX() - 0.5) + 0.25, tx = spot.getX() + 0.5, tz = spot.getZ() + 0.5; if (tape != null) { var f = tape.frame(0); tx += f.x(); tz += f.z(); } else { tx = plaza.getX() + 0.5 + Math.cos(angle) * 9; tz = plaza.getZ() + 0.5 + Math.sin(angle) * 9; }
            double dx = tx - q.x, dz = tz - q.z, far = Math.hypot(dx, dz); if (tape != null && far < 0.4) { q.arrived = true; q.since = 64 / tape.length() * tape.length() + tape.length(); continue; }
            double step = Math.min(0.13, far); q.x += dx / Math.max(0.01, far) * step; q.z += dz / Math.max(0.01, far) * step; q.y = Bodies.ground(world(), q.x, q.z, q.y); q.body.act(ArtifactPose.Act.WALK); Bodies.place(q.body, q.x, q.y, q.z, (float) Math.toDegrees(Math.atan2(-dx, dz)), 0);
        }
    }

    // ------------------------------------------------------------------ it finishes
    private void complete() {
        then(50, () -> { quiet(); mode = ReclaimerPose.Mode.LISTEN; comes = true; sound(UnallocatedContent.RECLAIMER_BREATH, 3, 0.6F); }); arrives();
        says(20, "scene.unallocated.complete.0", s.limit); says(30, "scene.unallocated.complete.1"); says(40, "scene.unallocated.complete.2"); says(20, "scene.unallocated.complete.3");
        for (int i = 1; i <= Showdown.STRINGS; i++) { int which = i; then(i < Showdown.STRINGS ? 30 : 120, () -> rise(which)); }
        says(30, "scene.unallocated.complete.4");
        leaves(14, "Kai"); leaves(14, "Zuri"); leaves(50, "Noor");
        says(40, "scene.unallocated.after.0"); says(40, "scene.unallocated.after.1");
        then(110, () -> { comes = false; mode = ReclaimerPose.Mode.SLUMP; fades = true; sound(UnallocatedContent.THREAD_SNAP, 3, 0.5F); });
        // What it copied badly comes right, from where it lay outwards; the day comes with it.
        then(WIDE * 2 + 10, () -> { spread = 0; heals = true; for (ServerPlayer p : players) route.music(p, "complete"); }); then(60, () -> { route.command("time set 300"); for (ServerPlayer p : players) Say.cover(p, WHITE, 40, 400, 1); });
        then(300, () -> { heals = false; home = true; route.bodies.clear(); route.fight.clearPuppets(); Bodies.clearThreads(world()); for (ServerPlayer p : players) { route.wake(p); route.fall.home(p); } });
        then(80, () -> { });
        // It is the three of them, in their own server, for the first time in days.
        joins(0, "Zuri"); then(50, () -> comes("zuri", -32, false)); voice(20, "Zuri", "scene.unallocated.back.0"); joins(20, "Kai"); voice(20, "Kai", "scene.unallocated.back.1"); joins(0, "Noor"); then(60, () -> comes("noor", 28, false)); voice(24, "Noor", "scene.unallocated.back.2"); voice(30, "Zuri", "scene.unallocated.back.3"); voice(70, "Kai", "scene.unallocated.back.4"); then(280, () -> comes("kai", 2, true));
    }
    // ------------------------------------------------------------------ whoever comes back
    /** One of the three, and not what was kept of them. @param angle where beside the player they end, seen from them, once and for all */
    private static final class Friend { final ArtifactEntity body; final double angle; int here, since; double x, y, z; Friend(ArtifactEntity body, double angle) { this.body = body; this.angle = angle; x = body.getX(); y = body.getY(); z = body.getZ(); } }
    private final java.util.Map<String, Friend> friends = new java.util.LinkedHashMap<>();
    /** @param behind from behind them, heard before seen; otherwise they appear where they had left the game, a few steps away */
    private void comes(String who, double angle, boolean behind) {
        ServerPlayer p = players.getFirst(); ServerLevel level = (ServerLevel) p.level(); double to = Math.toRadians(p.getYRot() + angle); Vec3 at = null;
        for (int i = 0; i < 40 && at == null; i++) {
            double a = to + (behind ? Math.PI : 0) + (i % 2 == 0 ? 1 : -1) * (i / 2) * 0.16, far = behind ? 9 : 7.5; double x = p.getX() - Math.sin(a) * far, z = p.getZ() + Math.cos(a) * far, y = Bodies.ground(level, x, z, p.getY());
            if (Math.abs(y - p.getY()) < 1.6 && level.noCollision(new net.minecraft.world.phys.AABB(x - 0.4, y + 0.1, z - 0.4, x + 0.4, y + 1.8, z + 0.4))) at = new Vec3(x, y, z);
        }
        if (at == null) return; // no room where they are: then they are only heard
        var body = Bodies.artifact(level, ArtifactEntity.WHOLE + who, Component.literal(Tape.ALL.get(who).name()), "", Bodies.carries(who), at.x, at.y, at.z); friends.put(who, new Friend(body, to)); Bodies.face(body, p);
    }
    /** They come up to them and stay by them, wherever they go. */
    private void company(ServerPlayer p) {
        for (var each : friends.entrySet()) {
            Friend f = each.getValue(); double tx = p.getX() - Math.sin(f.angle) * 3.2, tz = p.getZ() + Math.cos(f.angle) * 3.2, dx = tx - f.x, dz = tz - f.z, far = Math.hypot(dx, dz); f.since++;
            if (far > (f.here > 0 ? 3 : 0.35)) {
                f.here = 0; if (Math.hypot(p.getX() - f.x - dx * 0.4, p.getZ() - f.z - dz * 0.4) < 1.4) { double side = dx * (f.z - p.getZ()) - dz * (f.x - p.getX()) > 0 ? 1 : -1; double turned = dx; dx = dx * 0.5 - dz * side; dz = dz * 0.5 + turned * side; } // round them, not through them
                double step = Math.min(far, each.getKey().equals("zuri") || far > 8 ? 0.26 : 0.17), len = Math.max(0.01, Math.hypot(dx, dz)); f.x += dx / len * step; f.z += dz / len * step; f.y += Math.clamp(Bodies.ground((ServerLevel) p.level(), f.x, f.z, f.y) - f.y, -0.5, 0.5);
                f.body.act(ArtifactPose.Act.WALK); Bodies.place(f.body, f.x, f.y, f.z, (float) Math.toDegrees(Math.atan2(-dx, dz)), 0); if (f.since % 6 == 0) Say.sound((ServerLevel) p.level(), f.body.blockPosition(), SoundEvents.SAND_STEP, 0.5F, 1); continue;
            }
            // Zuri greets as people greet in this game.
            f.here++; boolean down = each.getKey().equals("zuri") ? f.here < 64 && f.here / 4 % 2 == 1 : f.here > 12 && f.here < 26 && f.here / 5 % 2 == 0; f.body.act(down ? ArtifactPose.Act.CROUCH : ArtifactPose.Act.STAND); Bodies.face(f.body, p);
        }
    }
    /** Nothing is said until it is there to say it, or until it has had time enough. */
    private void arrives() { for (int i = 0; i < 12; i++) then(0, () -> { ServerPlayer p = players.getFirst(); if (Math.hypot(p.getX() - s.x, p.getZ() - s.z) > NEAR + 1) hold = 20; }); }
    /** Every block round the arena becomes what it is in the town. */
    private void heal(ServerPlayer p) {
        ServerLevel town = world().getServer().overworld(); BlockPos middle = BlockPos.containing(s.x, s.place("arena").getY(), s.z); double from = (spread - 1) * 0.5, to = spread * 0.5; int wide = Math.min(WIDE, (int) to + 1), shown = 0;
        for (int dx = -wide; dx <= wide; dx++) for (int dz = -wide; dz <= wide; dz++) {
            double far = Math.hypot(dx, dz) + Endings.rough(dx, dz) * 2; if (far < from || far >= to || far > WIDE) continue; boolean changed = false;
            for (int y = -5; y < 34; y++) {
                BlockPos at = middle.offset(dx, y, dz); BlockState is = world().getBlockState(at), was = town.getBlockState(at); if (is == was || within(at)) continue;
                world().setBlock(at, was, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); changed = true;
            }
            if (changed && shown++ < 12) world().sendParticles(ParticleTypes.END_ROD, middle.getX() + dx + 0.5, middle.getY() + 1.4, middle.getZ() + dz + 0.5, 1, 0.3, 0.5, 0.3, 0.01);
        }
        if (spread % 12 == 0) Say.sound(world(), p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, 1, 0.7F + spread / 120F);
    }
    private static double rough(int x, int z) { return (Math.floorMod(x * 73 + z * 151, 17) - 8) / 8.0; }
    /** Never into anybody. */
    private boolean within(BlockPos at) { for (ServerPlayer p : players) if (p.getBoundingBox().inflate(0.05).intersects(at.getX(), at.getY(), at.getZ(), at.getX() + 1, at.getY() + 1, at.getZ() + 1)) return true; return false; }

    // ------------------------------------------------------------------ it is cut off
    private void killed() {
        then(30, () -> { mode = ReclaimerPose.Mode.LISTEN; sound(UnallocatedContent.RECLAIMER_BREATH, 3, 0.5F); }); says(4, "scene.unallocated.killed.0");
        then(110, () -> { mode = ReclaimerPose.Mode.SLUMP; quiet(); Bodies.dropThreads(world()); sound(UnallocatedContent.THREAD_SNAP, 4, 0.4F); });
        joins(16, "Kai"); joins(16, "Zuri"); joins(30, "Noor"); voice(20, "Noor", "scene.unallocated.killed.1"); voice(30, "Zuri", "scene.unallocated.killed.2");
        // What was switched off is gone, and behind it is what it never erased: each of them is in the list twice.
        then(90, () -> fades = true);
        for (int i = 1; i <= Showdown.STRINGS; i++) { int which = i; then(i < Showdown.STRINGS ? 34 : 420, () -> rise(which)); }
    }
    // ------------------------------------------------------------------ it measures itself
    private void poison() {
        then(20, () -> { quiet(); mode = ReclaimerPose.Mode.LISTEN; comes = true; sound(UnallocatedContent.RECLAIMER_BREATH, 3, 0.6F); }); line(30, 0); arrives(); line(10, 1); leaves(6, "Kai"); leaves(6, "Zuri"); leaves(40, "Noor");
        line(30, 2); then(WIDE * 2, () -> { mode = ReclaimerPose.Mode.SELF; comes = false; spread = 0; whitens = true; sound(UnallocatedContent.RECLAIMER_ROAR, 3, 0.5F); for (ServerPlayer p : players) { p.removeAllEffects(); p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0, true, false)); p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 2400, 0, true, false)); } });
        for (int i = 3; i <= 6; i++) line(i < 6 ? 14 : 50, i); says(70, "scene.unallocated.poison.0"); says(50, "scene.unallocated.poison.1"); then(50, () -> { for (ServerPlayer p : players) Say.cover(p, WHITE, 40, 40, 1); });
    }
    private void line(int hold, int n) { then(hold, () -> { for (ServerPlayer p : players) Say.tell(p, "scene.unallocated.poison.log." + n, Say.LEAK); }); }
    private BlockPos centre;
    /** It has no use for anything else now: the copy goes white round the two of them, from its hands outwards, until there is a floor, four walls and a light. */
    private void whiten(ServerPlayer p) {
        if (centre == null) { double x = (s.x + p.getX()) / 2, z = (s.z + p.getZ()) / 2; centre = BlockPos.containing(x, s.y - 1, z); for (var q : route.fight.fallen.values()) q.body.seen(false); }
        int wall = 20, top = 22; double from = (spread - 1) * 0.5, to = spread * 0.5; BlockState white = Blocks.CONCRETE.pick(DyeColor.WHITE).defaultBlockState(), light = Blocks.SEA_LANTERN.defaultBlockState();
        for (int dx = -wall; dx <= wall; dx++) for (int dz = -wall; dz <= wall; dz++) {
            double far = Math.hypot(centre.getX() + dx - s.x, centre.getZ() + dz - s.z); if (far < from || far >= to) continue; boolean rim = Math.max(Math.abs(dx), Math.abs(dz)) == wall;
            for (int y = 0; y <= top; y++) { BlockPos at = centre.offset(dx, y, dz); BlockState now = y == top ? light : y == 0 || rim ? white : Blocks.AIR.defaultBlockState(); if (world().getBlockState(at) != now && (now.isAir() || !within(at))) world().setBlock(at, now, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
        }
        if (spread % 8 == 0 && spread < WIDE * 2) Say.sound(world(), BlockPos.containing(s.x, s.y, s.z), UnallocatedContent.THREAD_VIBRATE, 2, 0.5F + spread / 90F);
    }
    // ------------------------------------------------------------------ nobody decided
    private void consumed() {
        then(30, () -> { for (ServerPlayer p : players) Say.tell(p, "scene.unallocated.wakes", Say.LEAK); });
        then(40, () -> { mode = ReclaimerPose.Mode.WALK; comes = true; sound(UnallocatedContent.RECLAIMER_ROAR, 4, 0.4F); for (ServerPlayer p : players) route.tremble(p); }); arrives();
        // From up there they see what stays down there: four others, and one with their own face.
        then(20, () -> { mode = ReclaimerPose.Mode.GRAB; comes = false; route.fight.keep(players.getFirst()); for (ServerPlayer p : players) route.fall.haul(p, List.of(p.position().add(0, 3, 0), route.fight.face(p)), 0.6, q -> q.setNoGravity(true)); });
        for (int i = 1; i <= Showdown.STRINGS; i++) { int which = i; then(which < Showdown.STRINGS ? 8 : 30, () -> rise(which)); }
        then(90, () -> { for (ServerPlayer p : players) Say.tell(p, "scene.unallocated.stayed", Say.LEAK, p.getGameProfile().name()); });
        then(50, () -> { for (ServerPlayer p : players) Say.tell(p, "scene.unallocated.missing", Say.LEAK); });
        then(24, () -> { for (ServerPlayer p : players) { Say.scare(p); Say.cover(p, 0x200000, 2, 80, 10); } });
    }
}
