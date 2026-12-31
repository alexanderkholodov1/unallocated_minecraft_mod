package org.unallocated.route;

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
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.AABB;
import org.unallocated.content.ReclaimerEntity;
import org.unallocated.content.ThreadEntity;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.mixin.bait.BaitMannequinInvoker;

/**
 * The bodies the story moves by hand: the recordings, the one that wears your skin, and the Reclaimer. They are
 * never saved and never think; where they stand always follows from {@link RouteState}, so a reload cannot lose one.
 */
public final class Bodies {
    public static final String TAG = "unallocated.body";
    private Mannequin self; private ReclaimerEntity giant; private final Mannequin[] faces = new Mannequin[3];
    private final Map<String, Mannequin> tapes = new HashMap<>(); private final Map<Integer, Mannequin> kais = new HashMap<>(); private final Map<Integer, Entity> carts = new HashMap<>();
    /** Recordings that were touched, and the tick at which each starts again. */
    private final Map<String, Integer> broken = new HashMap<>();

    // ------------------------------------------------------------------ recordings
    /** Each plays what was recorded of it, where it was recorded. @param stare somebody they have all turned to look at, or null */
    void tapes(ServerLevel level, Map<String, BlockPos> places, int time, boolean show, ServerPlayer stare) {
        for (var each : Tape.ALL.entrySet()) {
            String id = each.getKey(); BlockPos at = places.get(id + ".spot"); if (at == null) continue;
            if (!show || !level.hasNearbyAlivePlayer(at.getX(), at.getY(), at.getZ(), 90)) { drop(id); continue; }
            Mannequin body = tape(level, id, at); boolean gone = broken.getOrDefault(id, 0) > time;
            if (stare != null && !gone) { body.setInvisible(false); body.setCustomNameVisible(true); body.setPose(Pose.STANDING); face(body, stare); continue; }
            play(body, level, at, each.getValue(), gone ? 0 : time, gone);
        }
    }
    private Mannequin tape(ServerLevel level, String id, BlockPos at) {
        Mannequin body = tapes.get(id); if (body != null && !body.isRemoved() && body.level() == level) return body;
        body = recorded(level, id, at); tapes.put(id, body); return body;
    }
    private static Mannequin recorded(ServerLevel level, String id, BlockPos at) {
        Tape tape = Tape.ALL.get(id); Mannequin body = figure(level, null, tape.skin(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        body.setCustomName(net.minecraft.network.chat.Component.literal(tape.name())); body.setCustomNameVisible(true); body.addTag("unallocated.tape." + id); return body;
    }
    private static void play(Mannequin body, ServerLevel level, BlockPos at, Tape tape, int time, boolean gone) {
        var f = tape.frame(time); double x = at.getX() + 0.5 + f.x(), z = at.getZ() + 0.5 + f.z(); boolean seen = !gone && !f.cut();
        body.setInvisible(!seen); body.setCustomNameVisible(seen); body.setPose(f.crouch() ? Pose.CROUCHING : Pose.STANDING);
        place(body, x, ground(level, x, z, at.getY()) + f.lift(), z, f.yaw(), f.pitch());
        if (f.swing() && seen) body.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
    }
    private void drop(String id) { Mannequin body = tapes.remove(id); if (body != null) body.discard(); }
    /** Falls apart for a moment and then starts from the beginning. */
    void shatter(ServerLevel level, String id, int until) { Mannequin body = tapes.get(id); if (body != null) sparks(level, body); broken.put(id, until); }
    static void sparks(ServerLevel level, Entity body) {
        level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xD64545, 1.3F), body.getX(), body.getY() + 1, body.getZ(), 60, 0.3, 0.6, 0.3, 0.02);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, body.getX(), body.getY() + 1, body.getZ(), 14, 0.2, 0.5, 0.2, 0.01);
    }
    Mannequin recording(String id) { return tapes.get(id); }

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
            Mannequin body = kais.get(copy); if (!show) { if (body != null) body.discard(); kais.remove(copy); continue; }
            BlockPos at = org.unallocated.map.MineShape.kai(copy);
            if (body == null || body.isRemoved()) {
                if (!level.isPositionEntityTicking(at) || near.tickCount > 100 && sees(level, near, at)) continue; // never in front of somebody, except of whoever has just joined
                body = figure(level, null, "soul_2", at.getX() + 0.5, at.getY(), at.getZ() + 0.5); body.setCustomName(net.minecraft.network.chat.Component.literal("Kai")); body.setCustomNameVisible(true); body.addTag("unallocated.tape.mine"); kais.put(copy, body);
            }
            boolean cut = beat < 4 || beat >= 96 && beat < 99; float yaw = beat < 48 ? 180 : beat < 96 ? 150 : 180; // he straightens up to say it, and is back at the first stroke
            body.setInvisible(cut); body.setCustomNameVisible(!cut); place(body, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, beat < 48 ? 35 : 0);
            if (!cut && (beat == 10 || beat == 24 || beat == 38)) body.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
        }
    }
    /** Whether he is there to be heard in that copy. */
    boolean kaiIn(int copy) { Mannequin body = kais.get(copy); return body != null && !body.isRemoved(); }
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
    static double ground(ServerLevel level, double x, double z, double y) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos((int) Math.floor(x), (int) Math.floor(y) + 2, (int) Math.floor(z));
        for (int i = 0; i < 6; i++, p.move(0, -1, 0)) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty()) return p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
        }
        return y;
    }

    /** The three faces it wears. Its body is far wider than any ring round its middle, so they hang between it and
     *  whoever it looks at, where nothing of it can hide them, and sway there. */
    void faces(ServerLevel level, double x, double y, double z, net.minecraft.world.entity.player.Player seen, int time) {
        double dx = seen == null ? 1 : seen.getX() - x, dz = seen == null ? 0 : seen.getZ() - z;
        double ahead = Math.clamp(Math.hypot(dx, dz) * 0.65, 4, 10), to = Math.atan2(dz, dx);
        for (int i = 0; i < 3; i++) {
            double a = to + (i - 1) * 0.6 + Math.sin(time * 0.05 + i * 2) * 0.12, px = x + Math.cos(a) * ahead, pz = z + Math.sin(a) * ahead;
            double py = y + (i == 1 ? 8 : 6) + Math.sin(time * 0.08 + i * 2) * 0.6 - 1.6 * FACE;
            if (faces[i] == null || faces[i].isRemoved() || faces[i].level() != level) {
                if (faces[i] != null) faces[i].discard();
                faces[i] = head(level, i, px, py, pz);
            }
            place(faces[i], px, py, pz, (float) Math.toDegrees(Math.atan2(x - px, pz - z)), 10);
        }
    }
    private static final double FACE = 4;
    /** An unseen body wearing a head: the head is all there is to see. A story body is never ticked, and it is the
     *  tick that tells a screen what a body came to wear, so it is dressed and hidden before it enters the world. */
    private static Mannequin head(ServerLevel level, int i, double x, double y, double z) {
        Mannequin body = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.TRIGGERED);
        dress(body, null, "soul_" + (2 + i)); prepare(body);
        var worn = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
        worn.set(net.minecraft.core.component.DataComponents.PROFILE, skin(null, "soul_" + (2 + i)));
        body.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, worn);
        body.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.INVISIBILITY, -1, 0, false, false));
        body.getAttribute(Attributes.SCALE).setBaseValue(FACE); place(body, x, y, z, 0, 0); level.addFreshEntity(body); return body;
    }
    // ------------------------------------------------------------------ the recordings, called to the square
    private static final String[] ROW = {"stranger", "kai", "zuri", "noor", "you"};
    private final Mannequin[] row = new Mannequin[ROW.length];
    /** All five stand still in front of the player, between them and it; from the first on, so many have been erased. */
    void row(ServerLevel level, ServerPlayer player, int erased) {
        for (int i = 0; i < ROW.length; i++) {
            if (i < erased) { if (row[i] != null) { level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, row[i].getX(), row[i].getY() + 1, row[i].getZ(), 40, 0.25, 0.7, 0.25, 0.03); row[i].discard(); row[i] = null; } continue; }
            if (row[i] != null && !row[i].isRemoved()) continue;
            double yaw = Math.toRadians(-90), fx = -Math.sin(yaw), fz = Math.cos(yaw), side = (i - 2) * 1.7, x = player.getX() + fx * 5.5 - fz * side, z = player.getZ() + fz * 5.5 + fx * side;
            BlockPos at = BlockPos.containing(x, player.getY(), z);
            if (i < 4) row[i] = recorded(level, ROW[i], at); else { row[i] = figure(level, player, null, x, player.getY(), z); row[i].setCustomName(player.getName()); row[i].setCustomNameVisible(true); }
            place(row[i], x, ground(level, x, z, player.getY()), z, 90, 0); face(row[i], player);
        }
    }
    void clearRow() { for (int i = 0; i < row.length; i++) { if (row[i] != null) row[i].discard(); row[i] = null; } }

    // ------------------------------------------------------------------ the face at the window
    private Mannequin peek; private int peekTicks;
    /** For a moment someone stands outside a window of the house they are in, looking. */
    void peek(ServerLevel level, BlockPos at, BlockPos inside, ServerPlayer seen) {
        // Close to the glass, so that the frame does not hide the face: a step from where they stand towards the wall.
        int dx = inside.getX() - at.getX(), dz = inside.getZ() - at.getZ(); boolean alongX = Math.abs(dx) >= Math.abs(dz);
        double x = at.getX() + 0.5 + (alongX ? Math.signum(dx) * 0.55 : 0), z = at.getZ() + 0.5 + (alongX ? 0 : Math.signum(dz) * 0.55);
        clearPeek(); peek = figure(level, null, "soul_" + (1 + level.getRandom().nextInt(5)), x, at.getY(), z); face(peek, seen); peekTicks = 40;
    }
    /** It is gone soon, and at once if they walk up to it. */
    void peeking(ServerPlayer player) { if (peek != null && (--peekTicks <= 0 || peek.level() != player.level() || peek.distanceToSqr(player) < 5)) clearPeek(); }
    private void clearPeek() { if (peek != null) peek.discard(); peek = null; }

    // ------------------------------------------------------------------ the one that looks like you
    Mannequin self(ServerLevel level, ServerPlayer player, BlockPos at, float yaw) {
        if (self != null && !self.isRemoved() && self.level() == level) return self;
        if (self != null) self.discard();
        self = figure(level, player, null, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw);
        self.setCustomName(net.minecraft.network.chat.Component.translatable("death.unallocated.copy"));
        return self;
    }
    /** It walks where the player walked, looking where they looked. */
    void retrace(ServerLevel level, List<RouteState.Trace> trail, int time) {
        if (self == null || trail.isEmpty()) return;
        var at = trail.get(Math.floorMod(time / 2, trail.size())); boolean cut = Math.floorMod(time / 2, trail.size()) < 2;
        self.setInvisible(cut); self.setPose(at.crouched() ? Pose.CROUCHING : Pose.STANDING); place(self, at.x(), ground(level, at.x(), at.z(), at.y()), at.z(), at.yaw(), at.pitch());
    }
    /** It turns to face you, and then it comes. */
    void approach(ServerPlayer player, double speed) {
        if (self == null) return;
        self.setInvisible(false); self.setPose(Pose.STANDING);
        double dx = player.getX() - self.getX(), dz = player.getZ() - self.getZ(), far = Math.max(0.01, Math.hypot(dx, dz)), step = Math.min(speed, far);
        double x = self.getX() + dx / far * step, z = self.getZ() + dz / far * step;
        place(self, x, ground((ServerLevel) self.level(), x, z, self.getY()), z, self.getYRot(), self.getXRot()); face(self, player);
    }
    void clearSelf() { if (self != null) self.discard(); self = null; }

    static Mannequin figure(ServerLevel level, ServerPlayer owner, String soul, double x, double y, double z) { return figure(level, owner, soul, x, y, z, 0); }
    private static Mannequin figure(ServerLevel level, ServerPlayer owner, String soul, double x, double y, double z, float yaw) {
        Mannequin body = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.TRIGGERED);
        dress(body, owner, soul); prepare(body); place(body, x, y, z, yaw, 0); level.addFreshEntity(body); return body;
    }
    private static void dress(Mannequin body, ServerPlayer owner, String soul) {
        var wardrobe = (BaitMannequinInvoker) (Object) body;
        wardrobe.unallocated$setProfile(skin(owner, soul)); wardrobe.unallocated$setImmovable(true); wardrobe.unallocated$setHideDescription(true);
    }
    private static ResolvableProfile skin(ServerPlayer owner, String soul) {
        ResolvableProfile profile = owner != null ? ResolvableProfile.createResolved(owner.getGameProfile()) : ResolvableProfile.createUnresolved("subject");
        if (soul != null) {
            var json = ResolvableProfile.CODEC.encodeStart(JsonOps.INSTANCE, profile).getOrThrow().getAsJsonObject();
            json.addProperty("texture", "unallocated:entity/soul/" + soul);
            profile = ResolvableProfile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        }
        return profile;
    }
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
    ReclaimerEntity giant(ServerLevel level, double x, double y, double z, double scale) {
        if (giant == null || giant.isRemoved() || giant.level() != level) {
            if (giant != null) giant.discard();
            giant = UnallocatedContent.RECLAIMER.create(level, EntitySpawnReason.TRIGGERED); prepare(giant); giant.setSilent(false);
            giant.getAttribute(Attributes.SCALE).setBaseValue(scale); place(giant, x, y, z, 0, 0); level.addFreshEntity(giant);
        }
        float yaw = giant.getYRot(), pitch = giant.getXRot(); place(giant, x, y, z, yaw, pitch); return giant;
    }
    void turnGiant(float yaw, float pitch) { if (giant != null) place(giant, giant.getX(), giant.getY(), giant.getZ(), yaw, pitch); }
    ReclaimerEntity giant() { return giant; }
    void clearGiant() { if (giant != null) giant.discard(); giant = null; clearFaces(); }
    void clearFaces() { for (int i = 0; i < 3; i++) { if (faces[i] != null) faces[i].discard(); faces[i] = null; } }
    void clear() { for (String id : Tape.ALL.keySet()) drop(id); kais.values().forEach(Entity::discard); kais.clear(); carts.values().forEach(Entity::discard); carts.clear(); clearRow(); clearSelf(); clearGiant(); clearPeek(); }

    // ------------------------------------------------------------------ threads
    /** One of its programs at work: where, what its thread looks like there, and which program, or 0 for what it recorded. */
    private record Watch(String place, int shape, int program) {}
    /** Each marks something the player has lived through: steps, somebody among the trees, a door that would not open, whoever repeats. */
    private static List<Watch> watches(Map<String, BlockPos> places) {
        List<Watch> all = new ArrayList<>(List.of(new Watch("kai.spot", ThreadEntity.STRAND, 0), new Watch("zuri.spot", ThreadEntity.STRAND, 0), new Watch("noor.spot", ThreadEntity.STRAND, 0), new Watch("stranger.spot", ThreadEntity.STRAND, 0),
            new Watch("mine.mouth", ThreadEntity.STRAND, Console.RETURN), new Watch("cabin.front", ThreadEntity.STRAND, Console.DOOR)));
        for (String name : places.keySet()) if (name.startsWith("heard.")) all.add(new Watch(name, ThreadEntity.RING, Console.STEPS)); else if (name.startsWith("stood.")) all.add(new Watch(name, ThreadEntity.BODY, Console.FIGURE));
        // Whoever heard and saw nothing still finds one of each.
        if (!places.containsKey("heard.0")) all.add(new Watch("noor.back", ThreadEntity.RING, Console.STEPS)); if (!places.containsKey("stood.0")) all.add(new Watch("plaza.gate", ThreadEntity.BODY, Console.FIGURE));
        return all;
    }
    static void threads(ServerLevel level, ServerPlayer player, Map<String, BlockPos> places, java.util.Set<Integer> off) {
        var near = level.getEntities(UnallocatedContent.THREAD_ENTITY, AABB.ofSize(player.position(), 140, 200, 140), e -> true);
        for (Watch watch : watches(places)) {
            BlockPos at = places.get(watch.place); if (at == null || off.contains(watch.program) || !at.closerToCenterThan(player.position(), 60)) continue;
            String tag = "unallocated.thread." + watch.place; if (player.entityTags().contains("cut." + watch.place) || near.stream().anyMatch(t -> t.entityTags().contains(tag))) continue;
            BlockPos top = at.offset(watch.shape == ThreadEntity.STRAND ? 1 : 0, 0, watch.shape == ThreadEntity.STRAND ? 1 : 0); double y = ground(level, top.getX() + 0.5, top.getZ() + 0.5, at.getY());
            var thread = thread(level, watch.shape, top.getX() + 0.5, y + (watch.shape == ThreadEntity.STRAND ? 1.2 : 0.1), top.getZ() + 0.5); if (thread == null) return;
            thread.addTag(tag); thread.addTag("unallocated.program." + watch.program);
        }
    }
    static ThreadEntity thread(ServerLevel level, int shape, double x, double y, double z) {
        ThreadEntity thread = UnallocatedContent.THREAD_ENTITY.create(level, EntitySpawnReason.TRIGGERED); if (thread == null) return null;
        thread.addTag(TAG); thread.shape(shape); thread.stretch(0, 2, 0); thread.snapTo(x, y, z, 0, 0); level.addFreshEntity(thread); return thread;
    }
    /** A program was switched off: its threads come down from the sky. */
    static void fall(ServerLevel level, int program) {
        for (var thread : new ArrayList<>(level.getEntities(UnallocatedContent.THREAD_ENTITY, e -> e.entityTags().contains("unallocated.program." + program)))) {
            for (int y = 0; y < 50; y++) level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFF1020, 1.6F), thread.getX(), thread.getY() + y, thread.getZ(), 2, 0.3 + y * 0.02, 0.4, 0.3 + y * 0.02, 0);
            level.playSound(null, thread.blockPosition(), UnallocatedContent.THREAD_SNAP, net.minecraft.sounds.SoundSource.HOSTILE, 3, 0.6F); thread.discard();
        }
    }
    static void clearThreads(ServerLevel level) { for (var t : new ArrayList<>(level.getEntities(UnallocatedContent.THREAD_ENTITY, e -> true))) t.discard(); }
}
