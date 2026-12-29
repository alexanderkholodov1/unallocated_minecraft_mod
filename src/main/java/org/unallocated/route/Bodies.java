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
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.unallocated.content.ReclaimerEntity;
import org.unallocated.content.UnallocatedContent;
import org.unallocated.mixin.bait.BaitMannequinInvoker;

/**
 * The bodies the story moves by hand: the fallen souls, the one that wears your skin, and the Reclaimer. They are
 * never saved and never think; where they stand always follows from {@link RouteState}, so a reload cannot lose one.
 */
public final class Bodies {
    public static final String TAG = "unallocated.body";
    private static final int LOOP = 180;
    private static final String[] NAMES = {"walk", "dig", "build", "dance", "door", "jump"};
    private final Map<Integer, Mannequin> souls = new HashMap<>();
    private Mannequin self; private ReclaimerEntity giant; private final Mannequin[] faces = new Mannequin[3];
    private final Map<String, Mannequin> named = new HashMap<>();

    // ------------------------------------------------------------------ souls
    /** Each soul repeats what was recorded of it, cut and all: at the end it is back at the start with no way between. */
    void souls(ServerLevel level, List<BlockPos> anchors, int time, boolean frozen, boolean gone) {
        for (int i = 0; i < anchors.size(); i++) {
            Mannequin soul = souls.get(i); BlockPos at = anchors.get(i);
            boolean near = !gone && level.hasNearbyAlivePlayer(at.getX(), at.getY(), at.getZ(), 90);
            if (!near) { if (soul != null) { soul.discard(); souls.remove(i); } continue; }
            if (soul == null || soul.isRemoved()) { soul = figure(level, null, "soul_" + (1 + i % 5), at.getX() + 0.5, at.getY(), at.getZ() + 0.5); souls.put(i, soul); }
            if (frozen) continue;
            int t = Math.floorMod(time + i * 37, LOOP); String act = NAMES[i % NAMES.length]; double turn = i * 2.4;
            double x = at.getX() + 0.5, z = at.getZ() + 0.5; float yaw = (float) Math.toDegrees(turn), pitch = 0; double lift = 0;
            boolean crouch = false, swing = false;
            switch (act) {
                case "walk" -> { double a = t / (double) LOOP * Math.PI * 1.7 + turn; x += Math.cos(a) * 3.4; z += Math.sin(a) * 3.4; yaw = (float) Math.toDegrees(a); }
                case "dig" -> { pitch = 55; swing = t % 7 == 0 && t < 120; yaw += t > 120 ? 40 : 0; }
                case "build" -> { double step = (t / 24) * 0.8; x += Math.cos(turn) * step; z += Math.sin(turn) * step; pitch = 60; crouch = true; swing = t % 24 == 10; yaw += 90; }
                case "dance" -> { yaw += t * 14; crouch = t / 5 % 2 == 0; }
                case "door" -> { double walk = t < 50 ? t * 0.07 : t < 110 ? 3.5 : Math.max(0, 3.5 - (t - 110) * 0.07); x -= Math.sin(turn) * walk; z += Math.cos(turn) * walk; swing = t > 55 && t < 105 && t % 9 == 0; yaw += t >= 110 ? 180 : t > 60 ? Math.sin(t * 0.2) * 40 : 0; }
                default -> { lift = Math.max(0, Math.sin(t % 14 / 14.0 * Math.PI)) * 1.1; yaw += (t / 28) * 30; }
            }
            double y = ground(level, x, z, at.getY()) + lift;
            place(soul, x, y, z, yaw, pitch); soul.setPose(crouch ? Pose.CROUCHING : Pose.STANDING);
            if (swing) soul.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
        }
    }
    /** Walking height near {@code y}: the floor of that place, not a roof above it. */
    static double ground(ServerLevel level, double x, double z, double y) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos((int) Math.floor(x), (int) Math.floor(y) + 2, (int) Math.floor(z));
        for (int i = 0; i < 6; i++, p.move(0, -1, 0)) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty()) return p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
        }
        return y;
    }

    /** Each one repeats one thing: Kai digs where he always dug, Zuri walks looking for him, Noor is about to go. */
    void friends(ServerLevel level, Map<String, BlockPos> places, int time, boolean gone) {
        for (String name : new String[] {"Kai", "Zuri", "Noor"}) {
            BlockPos at = places.get(name.toLowerCase(java.util.Locale.ROOT) + ".spot"); Mannequin friend = named.get(name);
            if (at == null || gone || !level.hasNearbyAlivePlayer(at.getX(), at.getY(), at.getZ(), 90)) { if (friend != null) { friend.discard(); named.remove(name); } continue; }
            if (friend == null || friend.isRemoved()) {
                friend = figure(level, null, name.equals("Kai") ? "soul_2" : name.equals("Zuri") ? "soul_3" : "soul_4", at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                friend.setCustomName(net.minecraft.network.chat.Component.literal(name)); friend.setCustomNameVisible(true); named.put(name, friend);
            }
            double x = at.getX() + 0.5, z = at.getZ() + 0.5; float yaw = 0, pitch = 55;
            if (name.equals("Kai")) { if (time % 7 == 0) friend.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true); }
            // Noor stands behind her own house, forever about to go.
            else if (name.equals("Noor")) { yaw = 90; pitch = 0; }
            else { double a = time % 200 / 200.0 * Math.PI * 2; x += Math.cos(a) * 3; z += Math.sin(a) * 3; yaw = (float) Math.toDegrees(a); pitch = 0; }
            place(friend, x, ground(level, x, z, at.getY()), z, yaw, pitch);
        }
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
    /** Them, their own size, a few steps in front of the player and looking at them. */
    void stand(ServerLevel level, ServerPlayer player, int count) {
        String[] names = {"Kai", "Zuri", "Noor"}; double yaw = Math.toRadians(player.getYRot()), fx = -Math.sin(yaw), fz = Math.cos(yaw);
        for (int i = 0; i < count; i++) {
            if (faces[i] != null && !faces[i].isRemoved()) continue;
            double side = (i - 1) * 2.2, px = player.getX() + fx * 6 - fz * side, pz = player.getZ() + fz * 6 + fx * side, py = ground(level, px, pz, player.getY());
            faces[i] = portrait(level, i, names[i], px, py, pz, 1); face(faces[i], player);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, px, py + 1, pz, 30, 0.3, 0.8, 0.3, 0.02);
        }
    }
    private static Mannequin portrait(ServerLevel level, int i, String name, double x, double y, double z, double scale) {
        Mannequin face = figure(level, null, "soul_" + (2 + i), x, y, z);
        face.setCustomName(net.minecraft.network.chat.Component.literal(name)); face.setCustomNameVisible(true);
        face.getAttribute(Attributes.SCALE).setBaseValue(scale); return face;
    }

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
    /** It turns to face you, and then it comes. */
    void approach(ServerPlayer player, double speed) {
        if (self == null) return;
        double dx = player.getX() - self.getX(), dz = player.getZ() - self.getZ(), far = Math.max(0.01, Math.hypot(dx, dz)), step = Math.min(speed, far);
        double x = self.getX() + dx / far * step, z = self.getZ() + dz / far * step;
        place(self, x, ground((ServerLevel) self.level(), x, z, self.getY()), z, self.getYRot(), self.getXRot()); face(self, player);
    }
    void clearSelf() { if (self != null) self.discard(); self = null; }

    private static Mannequin figure(ServerLevel level, ServerPlayer owner, String soul, double x, double y, double z) { return figure(level, owner, soul, x, y, z, 0); }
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
    private static void place(Entity body, double x, double y, double z, float yaw, float pitch) {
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
    void clear() { souls.values().forEach(Entity::discard); souls.clear(); named.values().forEach(Entity::discard); named.clear(); clearSelf(); clearGiant(); clearPeek(); }

    // ------------------------------------------------------------------ threads
    /** Where its programs do something: her door, her diary, the mine, the friends who repeat, the one with your face. */
    private static final String[] WATCHED = {"noor.house", "noor.back", "noor.bed", "mine.mouth", "kai.spot", "zuri.spot", "noor.spot", "self", "plaza.gate", "plaza", "ritual.1"};
    /** A thread stands at each of those places and runs up into the sky. A cut one stays cut for this visit. */
    static void threads(ServerLevel level, ServerPlayer player, Map<String, BlockPos> places) {
        var near = level.getEntities(UnallocatedContent.THREAD_ENTITY, AABB.ofSize(player.position(), 140, 200, 140), e -> true);
        for (String place : WATCHED) {
            BlockPos at = places.get(place); if (at == null || !at.closerToCenterThan(player.position(), 56)) continue;
            String tag = "unallocated.thread." + place; if (player.entityTags().contains("cut." + place) || near.stream().anyMatch(t -> t.entityTags().contains(tag))) continue;
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.offset(1, 0, 1)); if (top.getY() < 40) continue;
            var thread = UnallocatedContent.THREAD_ENTITY.create(level, EntitySpawnReason.TRIGGERED); if (thread == null) return;
            thread.addTag(TAG); thread.addTag(tag); thread.stretch(0, 90, 0);
            // The knot hangs at the height of a hand; the rest goes up out of sight.
            thread.snapTo(top.getX() + 0.5, top.getY() + 1.2, top.getZ() + 0.5, 0, 0); level.addFreshEntity(thread);
        }
    }
    static void clearThreads(ServerLevel level) { for (var t : new ArrayList<>(level.getEntities(UnallocatedContent.THREAD_ENTITY, e -> true))) t.discard(); }
}
