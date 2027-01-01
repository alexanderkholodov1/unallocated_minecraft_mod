package org.unallocated.content;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * A piece of what somebody did, with their shape. The story moves it, and nothing else does: it does not think, it is not saved, and on the server it does
 * not even live. What the screen adds is its body, which bends, swings and falls by {@link ArtifactPose}.
 */
public final class ArtifactEntity extends Mob {
    private static final EntityDataAccessor<String> SKIN = SynchedEntityData.defineId(ArtifactEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(ArtifactEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TIED = SynchedEntityData.defineId(ArtifactEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SEEN = SynchedEntityData.defineId(ArtifactEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Vector3fc> HAND = SynchedEntityData.defineId(ArtifactEntity.class, EntityDataSerializers.VECTOR3);
    /** Whether threads hold it: none; slack ones, up into the sky; ones coming down to take it; taut ones, to the {@link #hand} that works them; cut ones. */
    public static final int FREE = 0, SLACK = 1, TAKEN = 2, TAUT = 3, CUT = 4;
    /** What an artifact of the player wears instead of a name of ours: their own skin. */
    public static final String OWN = "own:";
    /** Somebody who is really there: their skin has no holes, and no frame of them is missing. */
    public static final String WHOLE = "friend_";
    public boolean whole() { return skin().startsWith(WHOLE); }

    public final ArtifactPose pose = new ArtifactPose();
    private Vec3 last; private int changed, tied; private float stride, strideBefore, pace, ahead, side, up, solid = 1, solidBefore = 1; private int act = -1, how = -1;

    public ArtifactEntity(EntityType<? extends ArtifactEntity> type, Level level) { super(type, level); setNoAi(true); setNoGravity(true); setSilent(true); }
    public static AttributeSupplier.Builder createAttributes() { return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.KNOCKBACK_RESISTANCE, 1); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder); builder.define(SKIN, "soul_1"); builder.define(ACT, 0); builder.define(TIED, FREE); builder.define(SEEN, true); builder.define(HAND, new Vector3f());
    }
    public String skin() { return entityData.get(SKIN); }
    public void skin(String skin) { entityData.set(SKIN, skin); }
    public ArtifactPose.Act act() { return ArtifactPose.Act.values()[Mth.clamp(entityData.get(ACT), 0, ArtifactPose.Act.values().length - 1)]; }
    public void act(ArtifactPose.Act act) { entityData.set(ACT, act.ordinal()); }
    public int tied() { return entityData.get(TIED); }
    public void tied(int tied) { entityData.set(TIED, tied); }
    public boolean seen() { return entityData.get(SEEN); }
    public void seen(boolean seen) { entityData.set(SEEN, seen); setCustomNameVisible(seen && hasCustomName()); }
    /** Where the threads that hold it end. */
    public Vector3fc hand() { return entityData.get(HAND); }
    public void hand(double x, double y, double z) { entityData.set(HAND, new Vector3f((float) x, (float) y, (float) z)); }

    // What the screen needs, between one tick and the next.
    public float stride(float partial) { return Mth.lerp(partial, strideBefore, stride); }
    /** 0 where it is not, 1 where it is whole; in between it comes apart into dots. */
    public float solid(float partial) { return Mth.lerp(partial, solidBefore, solid); }
    /** Ticks since the threads changed. */
    public int tiedFor() { return tickCount - tied; }

    @Override public void tick() {
        if (!level().isClientSide()) { tickCount++; return; }
        super.tick();
        Vec3 now = position(), moved = last == null ? Vec3.ZERO : now.subtract(last); if (moved.lengthSqr() > 9) moved = Vec3.ZERO; last = now;
        if (act != entityData.get(ACT)) { act = entityData.get(ACT); changed = tickCount; } if (how != tied()) { how = tied(); tied = tickCount; }
        float yaw = yBodyRot * Mth.DEG_TO_RAD, forward = (float) (-Mth.sin(yaw) * moved.x + Mth.cos(yaw) * moved.z), across = (float) (Mth.cos(yaw) * moved.x + Mth.sin(yaw) * moved.z);
        ahead += (forward - ahead) * 0.3F; side += (across - side) * 0.3F; up += ((float) moved.y - up) * 0.3F; pace += ((float) moved.horizontalDistance() - pace) * 0.4F; strideBefore = stride; stride += (float) moved.horizontalDistance() / 1.18F;
        solidBefore = solid; solid = Mth.clamp(solid + (seen() ? 0.14F : -0.2F), 0, 1);
        pose.tick(act(), tickCount - changed, stride, pace, ahead, side, up, getId(), tickCount, whole());
    }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPickable() { return seen(); }
}
