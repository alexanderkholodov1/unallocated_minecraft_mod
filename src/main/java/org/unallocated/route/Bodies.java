package org.unallocated.route;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.unallocated.content.ArtifactEntity;
import org.unallocated.content.ArtifactPose;
import org.unallocated.content.ReclaimerPose;
import net.minecraft.world.phys.Vec3;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.AABB;
import org.unallocated.content.ReclaimerEntity;
import org.unallocated.content.ThreadEntity;
import org.unallocated.content.UnallocatedContent;

/**
 * The bodies the story moves by hand: the artifacts, the one that wears your skin, and Reclaimer. They are
 * never saved and never think; where they stand always follows from {@link RouteState}, so a reload cannot lose one.
 */
public final class Bodies {
    public static final String TAG = "unallocated.body";
    private ArtifactEntity self; private ReclaimerEntity giant;
    private final Map<String, ArtifactEntity> tapes = new HashMap<>(); private final Map<Integer, ArtifactEntity> kais = new HashMap<>(); private final Map<Integer, Entity> carts = new HashMap<>();
    /** Artifacts that were touched, and the tick at which each starts again. */
    private final Map<String, Integer> broken = new HashMap<>();

    // ------------------------------------------------------------------ artifacts
    /** Each plays what was recorded of it, where it was recorded. @param stare somebody they have all turned to look at, or null */
    void tapes(ServerLevel level, Map<String, BlockPos> places, int time, boolean show, ServerPlayer stare) {
        for (var each : Tape.ALL.entrySet()) {
            String id = each.getKey(); BlockPos at = places.get(id + ".spot"); if (at == null || taken.contains(id)) continue;
            if (!show || !level.hasNearbyAlivePlayer(at.getX(), at.getY(), at.getZ(), 90)) { drop(id); continue; }
            ArtifactEntity body = tape(level, id, at); boolean gone = broken.getOrDefault(id, 0) > time; tie(body);
            if (stare != null && !gone) { body.seen(true); body.act(ArtifactPose.Act.STARE); face(body, stare); continue; }
            play(body, level, at, each.getValue(), gone ? 0 : time, gone);
        }
    }
    /** A thread hangs straight down out of the sky, wherever it is. */
    static Vec3 sky(double x, double y, double z) { return new Vec3(x, y + 95, z); }
    /** Once Reclaimer has come down, what holds them comes out of it: where from, and how far it has come down, from 0 to 1. */
    @Nullable Vec3 hub; double down;
    void tie(ArtifactEntity body) { Vec3 end = sky(body.getX(), body.getY(), body.getZ()); if (hub != null) end = end.lerp(hub, down); body.hand(end.x, end.y, end.z); body.tied(ArtifactEntity.SLACK); }
    private ArtifactEntity tape(ServerLevel level, String id, BlockPos at) {
        ArtifactEntity body = tapes.get(id); if (body != null && !body.isRemoved() && body.level() == level) return body;
        body = kept(level, id, at.getX() + 0.5, at.getY(), at.getZ() + 0.5); tapes.put(id, body); return body;
    }
    /** What was kept of one of them, with their name over it and what they always carried in its hand. */
    static ArtifactEntity kept(ServerLevel level, String id, double x, double y, double z) {
        Tape tape = Tape.ALL.get(id); return artifact(level, tape.skin(), Component.literal(tape.name()), id, carries(id), x, y, z);
    }
    static net.minecraft.world.item.Item carries(String id) { return switch (id) { case "kai" -> Items.IRON_PICKAXE; case "zuri" -> Items.WHEAT_SEEDS; case "noor" -> Items.FEATHER; case "stranger" -> Items.IRON_AXE; default -> Items.AIR; }; }
    /** @param skin one of ours, or that of a player */
    static ArtifactEntity artifact(ServerLevel level, String skin, @Nullable Component name, String id, @Nullable net.minecraft.world.item.Item holds, double x, double y, double z) {
        ArtifactEntity body = UnallocatedContent.ARTIFACT.create(level, EntitySpawnReason.TRIGGERED); body.skin(skin); prepare(body); if (name != null) { body.setCustomName(name); body.setCustomNameVisible(true); } if (!id.isEmpty()) body.addTag("unallocated.tape." + id);
        if (holds != null) body.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(holds)); place(body, x, y, z, 0, 0); level.addFreshEntity(body); return body;
    }
    static String own(ServerPlayer p) { return ArtifactEntity.OWN + p.getGameProfile().name(); }
    private static void play(ArtifactEntity body, ServerLevel level, BlockPos at, Tape tape, int time, boolean gone) {
        var f = tape.frame(time); double x = at.getX() + 0.5 + f.x(), z = at.getZ() + 0.5 + f.z();
        body.seen(!gone && !f.cut()); body.act(f.act()); place(body, x, ground(level, x, z, at.getY()) + f.lift(), z, f.yaw(), f.pitch());
    }
    private void drop(String id) { ArtifactEntity body = tapes.remove(id); if (body != null) body.discard(); }
    /** Falls apart for a moment and then starts from the beginning. */
    void shatter(ServerLevel level, String id, int until) { ArtifactEntity body = tapes.get(id); if (body != null) sparks(level, body); broken.put(id, until); }
    static void sparks(ServerLevel level, Entity body) {
        level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xD64545, 1.3F), body.getX(), body.getY() + 1, body.getZ(), 60, 0.3, 0.6, 0.3, 0.02);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, body.getX(), body.getY() + 1, body.getZ(), 14, 0.2, 0.5, 0.2, 0.01);
    }
    @Nullable ArtifactEntity artifact(String id) { return tapes.get(id); }
    /** Taken from its routine: from here on somebody else moves it. */
    @Nullable ArtifactEntity take(String id) { taken.add(id); return tapes.remove(id); }
    private final java.util.Set<String> taken = new java.util.HashSet<>();
    void giveBack() { taken.clear(); }

    // ------------------------------------------------------------------ the mine
    /** The same overturned cart in every copy of the stretch. */
    void carts(ServerLevel level, boolean show) {
        for (int copy = 0; copy < org.unallocated.map.MineShape.COPIES; copy++) {
            Entity cart = carts.get(copy); if (!show) { if (cart != null) cart.discard(); carts.remove(copy); continue; }
            BlockPos at = org.unallocated.map.MineShape.cart(org.unallocated.map.MineShape.START_X).offset(copy * org.unallocated.map.MineShape.PERIOD, 0, 0);
            if (cart != null && !cart.isRemoved() || !level.isPositionEntityTicking(at)) continue;
            cart = EntityTypes.MINECART.create(level, EntitySpawnReason.TRIGGERED); prepare(cart); cart.snapTo(at.getX() + 0.5, at.getY() + 0.35, at.getZ() + 0.5, 35, 112); level.addFreshEntity(cart); carts.put(copy, cart);
        }
    }
    /** Kai, digging the same three strokes in every copy: whichever one is in sight, it is the same moment. */
    void kais(ServerLevel level, boolean show, int beat, ServerPlayer near) {
        for (int copy = 0; copy < org.unallocated.map.MineShape.COPIES; copy++) {
            ArtifactEntity body = kais.get(copy); if (!show) { if (body != null) body.discard(); kais.remove(copy); continue; }
            BlockPos at = org.unallocated.map.MineShape.kai(copy);
            if (body == null || body.isRemoved()) {
                if (!level.isPositionEntityTicking(at) || near.tickCount > 100 && sees(level, near, at)) continue; // never in front of somebody, except of whoever has just joined
                body = artifact(level, "soul_2", Component.literal("Kai"), "mine", Items.IRON_PICKAXE, at.getX() + 0.5, at.getY(), at.getZ() + 0.5); kais.put(copy, body);
            }
            boolean cut = beat < 4 || beat >= 96 && beat < 99; float yaw = beat < 48 ? 180 : beat < 96 ? 150 : 180; // he straightens up to say it, and is back at the first stroke
            body.seen(!cut); body.act(beat < 46 ? ArtifactPose.Act.DIG : ArtifactPose.Act.STAND); place(body, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        }
    }
    /** Whether he is there to be heard in that copy. */
    boolean kaiIn(int copy) { ArtifactEntity body = kais.get(copy); return body != null && !body.isRemoved(); }
    private static boolean sees(ServerLevel level, ServerPlayer p, BlockPos at) {
        if (!at.closerToCenterThan(p.position(), 48)) return false;
        for (double up : new double[] {0.3, 1, 1.7}) {
            var to = new net.minecraft.world.phys.Vec3(at.getX() + 0.5, at.getY() + up, at.getZ() + 0.5);
            if (level.clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), to, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) return true;
        }
        return false;
    }
    void breakKais(ServerLevel level) { for (var body : kais.values()) { sparks(level, body); body.discard(); } kais.clear(); }

    // ------------------------------------------------------------------ anywhere
    /** Walking height near {@code y}: the floor of that place, not a roof above it. */
    static double ground(ServerLevel level, double x, double z, double y) { return ground(level, x, z, y, 6); }
    /** @param deep how many blocks down to look, for what falls from high up */
    static double ground(ServerLevel level, double x, double z, double y, int deep) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos((int) Math.floor(x), (int) Math.floor(y) + 2, (int) Math.floor(z));
        for (int i = 0; i < deep; i++, p.move(0, -1, 0)) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty()) return p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
        }
        return y;
    }

    // ------------------------------------------------------------------ the face at the window
    private ArtifactEntity peek; private int peekTicks;
    /** For a moment someone stands outside a window of the house they are in, looking. */
    void peek(ServerLevel level, BlockPos at, BlockPos inside, ServerPlayer seen) {
        // Close to the glass, so that the frame does not hide the face: a step from where they stand towards the wall.
        int dx = inside.getX() - at.getX(), dz = inside.getZ() - at.getZ(); boolean alongX = Math.abs(dx) >= Math.abs(dz);
        double x = at.getX() + 0.5 + (alongX ? Math.signum(dx) * 0.55 : 0), z = at.getZ() + 0.5 + (alongX ? 0 : Math.signum(dz) * 0.55);
        clearPeek(); peek = artifact(level, "soul_" + (1 + level.getRandom().nextInt(5)), null, "", null, x, at.getY(), z); peek.act(ArtifactPose.Act.STARE); face(peek, seen); peekTicks = 40;
    }
    /** It is gone soon, and at once if they walk up to it. */
    void peeking(ServerPlayer player) { if (peek != null && (--peekTicks <= 0 || peek.level() != player.level() || peek.distanceToSqr(player) < 5)) clearPeek(); }
    private void clearPeek() { if (peek != null) peek.discard(); peek = null; }

    // ------------------------------------------------------------------ the one that looks like you
    ArtifactEntity self(ServerLevel level, ServerPlayer player, BlockPos at, float yaw) {
        if (self != null && !self.isRemoved() && self.level() == level) return self; if (self != null) self.discard();
        self = artifact(level, own(player), Component.translatable("death.unallocated.copy"), "", null, at.getX() + 0.5, at.getY(), at.getZ() + 0.5); self.setCustomNameVisible(false); place(self, self.getX(), self.getY(), self.getZ(), yaw, 0); return self;
    }
    /** It walks where the player walked, looking where they looked. */
    void retrace(ServerLevel level, List<RouteState.Trace> trail, int time) {
        if (self == null || trail.isEmpty()) return;
        var at = trail.get(Math.floorMod(time / 2, trail.size())); boolean cut = Math.floorMod(time / 2, trail.size()) < 2;
        var next = trail.get(Math.floorMod(time / 2 + 1, trail.size())); hide(self, cut); self.act(at.crouched() ? ArtifactPose.Act.CROUCH : Math.hypot(next.x() - at.x(), next.z() - at.z()) > 0.02 ? ArtifactPose.Act.WALK : ArtifactPose.Act.STAND); place(self, at.x(), ground(level, at.x(), at.z(), at.y()), at.z(), at.yaw(), at.pitch());
    }
    /** Without a name over it: whoever sees it knows it. */
    private static void hide(ArtifactEntity body, boolean hidden) { body.seen(!hidden); body.setCustomNameVisible(false); }
    /** It turns to face you, and then it comes. */
    void approach(ServerPlayer player, double speed) {
        if (self == null) return;
        hide(self, false); self.act(speed > 0 ? ArtifactPose.Act.WALK : ArtifactPose.Act.STARE);
        double dx = player.getX() - self.getX(), dz = player.getZ() - self.getZ(), far = Math.max(0.01, Math.hypot(dx, dz)), step = Math.min(speed, far);
        double x = self.getX() + dx / far * step, z = self.getZ() + dz / far * step;
        place(self, x, ground((ServerLevel) self.level(), x, z, self.getY()), z, self.getYRot(), self.getXRot()); face(self, player);
    }
    void clearSelf() { if (self != null) self.discard(); self = null; }

    private static void prepare(Entity body) {
        body.addTag(TAG); body.setNoGravity(true); body.setPermanentlyInvulnerable(true); body.setSilent(true);
        if (body instanceof Mob mob) mob.setNoAi(true);
    }
    static void place(Entity body, double x, double y, double z, float yaw, float pitch) {
        body.snapTo(x, y, z, yaw, pitch);
        if (body instanceof LivingEntity living) { living.setYHeadRot(yaw); living.setYBodyRot(yaw); }
    }
    static void face(Entity body, Entity who) {
        double dx = who.getX() - body.getX(), dz = who.getZ() - body.getZ(), dy = who.getEyeY() - body.getEyeY();
        place(body, body.getX(), body.getY(), body.getZ(), (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
    }

    // ------------------------------------------------------------------ the Reclaimer
    ReclaimerEntity giant(ServerLevel level, double x, double y, double z, double scale, ReclaimerPose.Mode mode) {
        if (giant == null || giant.isRemoved() || giant.level() != level) {
            if (giant != null) giant.discard(); giant = UnallocatedContent.RECLAIMER.create(level, EntitySpawnReason.TRIGGERED); prepare(giant); giant.setSilent(false);
            giant.getAttribute(Attributes.SCALE).setBaseValue(scale); giant.mode(mode); place(giant, x, y, z, 0, 0); level.addFreshEntity(giant);
        }
        giant.mode(mode); float yaw = giant.getYRot(), pitch = giant.getXRot(); place(giant, x, y, z, yaw, pitch); return giant;
    }
    void turnGiant(float yaw, float pitch) { if (giant != null) place(giant, giant.getX(), giant.getY(), giant.getZ(), yaw, pitch); }
    ReclaimerEntity giant() { return giant; }
    void clearGiant() { if (giant != null) giant.discard(); giant = null; }
    void clear() { for (String id : Tape.ALL.keySet()) drop(id); kais.values().forEach(Entity::discard); kais.clear(); carts.values().forEach(Entity::discard); carts.clear(); clearSelf(); clearGiant(); clearPeek(); }

    // ------------------------------------------------------------------ threads
    /** One of its programs at work: where, what its thread looks like there, and which program, or 0 for what it recorded. */
    private record Watch(String place, int shape, int program) {}
    /** Each marks something the player has lived through: steps, somebody among the trees, a door that would not open, whoever repeats. */
    private static List<Watch> watches(Map<String, BlockPos> places) {
        List<Watch> all = new ArrayList<>(List.of(new Watch("mine.mouth", ThreadEntity.SNARE, Console.RETURN), new Watch("cabin.door", ThreadEntity.DOOR, Console.DOOR)));
        for (String name : places.keySet()) if (name.startsWith("heard.")) all.add(new Watch(name, ThreadEntity.STEPS, Console.STEPS)); else if (name.startsWith("stood.")) all.add(new Watch(name, ThreadEntity.FIGURE, Console.FIGURE));
        // Whoever heard and saw nothing still finds one of each.
        if (!places.containsKey("heard.0")) all.add(new Watch("noor.back", ThreadEntity.STEPS, Console.STEPS)); if (!places.containsKey("stood.0")) all.add(new Watch("plaza.gate", ThreadEntity.FIGURE, Console.FIGURE));
        return all;
    }
    static void threads(ServerLevel level, ServerPlayer player, Map<String, BlockPos> places, java.util.Set<Integer> off) {
        var near = level.getEntities(UnallocatedContent.THREAD_ENTITY, AABB.ofSize(player.position(), 140, 200, 140), e -> true);
        for (Watch watch : watches(places)) {
            BlockPos at = places.get(watch.place); if (at == null || off.contains(watch.program) || !at.closerToCenterThan(player.position(), 60)) continue;
            String tag = "unallocated.thread." + watch.place; if (player.entityTags().contains("cut." + watch.place) || near.stream().anyMatch(t -> t.entityTags().contains(tag))) continue;
            double y = ground(level, at.getX() + 0.5, at.getZ() + 0.5, at.getY()); Vec3 sky = sky(at.getX() + 0.5, y, at.getZ() + 0.5); var thread = thread(level, watch.shape, at.getX() + 0.5, y, at.getZ() + 0.5, sky); if (thread == null) return;
            thread.addTag(tag); thread.addTag("unallocated.program." + watch.program);
        }
    }
    static @Nullable ThreadEntity thread(ServerLevel level, int shape, double x, double y, double z, Vec3 sky) {
        ThreadEntity thread = UnallocatedContent.THREAD_ENTITY.create(level, EntitySpawnReason.TRIGGERED); if (thread == null) return null;
        thread.addTag(TAG); thread.shape(shape); thread.sky(sky.x - x, sky.y - y, sky.z - z); thread.snapTo(x, y, z, 0, 0); level.addFreshEntity(thread); return thread;
    }
    /** What she cut lies on the floor of her cabin, for whoever comes to see. */
    static void scraps(ServerLevel level, BlockPos at) {
        if (!level.isPositionEntityTicking(at) || !level.getEntities(UnallocatedContent.THREAD_ENTITY, AABB.ofSize(Vec3.atCenterOf(at), 12, 8, 12), e -> true).isEmpty()) return;
        for (int i = 0; i < 2; i++) thread(level, ThreadEntity.SCRAPS, at.getX() + (i == 0 ? -0.6 : 1.7), at.getY(), at.getZ() + (i == 0 ? 0.3 : 0.9), Vec3.atCenterOf(at));
    }
    /** A program was switched off: its threads come down out of the sky. */
    static void fall(ServerLevel level, int program) {
        for (var thread : new ArrayList<>(level.getEntities(UnallocatedContent.THREAD_ENTITY, e -> e.entityTags().contains("unallocated.program." + program) && !e.loose()))) { level.playSound(null, thread.blockPosition(), UnallocatedContent.THREAD_SNAP, net.minecraft.sounds.SoundSource.HOSTILE, 3, 0.6F); thread.drop(); }
    }
    static void dropThreads(ServerLevel level) { for (var t : new ArrayList<>(level.getEntities(UnallocatedContent.THREAD_ENTITY, e -> !e.loose()))) t.drop(); }
    static void clearThreads(ServerLevel level) { for (var t : new ArrayList<>(level.getEntities(UnallocatedContent.THREAD_ENTITY, e -> true))) t.discard(); }
}
