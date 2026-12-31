package org.unallocated.content;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Reclaimer's body. The story moves it on the server, where it does nothing by itself; on the screen it puts down its feet, breathes, clicks, looks and
 * screams by what it is doing. All of its sounds are ours, and every one of them comes from something it is seen to do.
 */
public final class ReclaimerEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(ReclaimerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> FADE = SynchedEntityData.defineId(ReclaimerEntity.class, EntityDataSerializers.FLOAT);
    public final ReclaimerPose pose = new ReclaimerPose();
    private Vec3 last; private float lastYaw; private int nextClick = 40, nextBreath = 20, nextWhisper = 100; private boolean open;

    public ReclaimerEntity(EntityType<? extends ReclaimerEntity> type, Level level) { super(type, level); }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 300.0).add(Attributes.MOVEMENT_SPEED, 0.3F).add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64.0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) { super.defineSynchedData(builder); builder.define(MODE, 0); builder.define(FADE, 0F); }
    public ReclaimerPose.Mode mode() { return ReclaimerPose.Mode.values()[Mth.clamp(entityData.get(MODE), 0, ReclaimerPose.Mode.values().length - 1)]; }
    /** How much of it has been erased, up to 1. */
    public float fade() { return entityData.get(FADE); }
    public void fade(float fade) { entityData.set(FADE, fade); }
    public void mode(ReclaimerPose.Mode mode) { entityData.set(MODE, mode.ordinal()); }

    /** A point of its own space, in the world: what its hands hold is tied there. */
    public static Vec3 world(Vec3 at, float yaw, float scale, Vector3f own) {
        double a = Math.toRadians(180 - yaw), x = -own.x / 8 * scale, y = -own.y / 8 * scale, z = own.z / 8 * scale; return at.add(x * Math.cos(a) + z * Math.sin(a), y, -x * Math.sin(a) + z * Math.cos(a));
    }
    /** The other way round, for something seen from its feet. */
    private Vector3f own(double x, double y, double z) {
        double a = Math.toRadians(yBodyRot - 180), k = 8 / getScale(); return new Vector3f((float) (-(x * Math.cos(a) + z * Math.sin(a)) * k), (float) (-y * k), (float) ((-x * Math.sin(a) + z * Math.cos(a)) * k));
    }
    private float ground(float x, float z) {
        Vec3 at = world(position(), yBodyRot, getScale(), new Vector3f(x, 0, z)); BlockPos.MutableBlockPos p = BlockPos.containing(at.x, at.y + 5, at.z).mutable();
        for (int i = 0; i < 16; i++, p.move(0, -1, 0)) { var shape = level().getBlockState(p).getCollisionShape(level(), p); if (!shape.isEmpty()) return (float) (-(p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) - getY()) * 8 / getScale()); }
        return 24;
    }

    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override public boolean removeWhenFarAway(double distance) { return false; }

    @Override public void tick() {
        super.tick(); if (!level().isClientSide()) return;
        Vec3 now = position(), moved = last == null ? Vec3.ZERO : now.subtract(last); if (moved.lengthSqr() > 64) moved = Vec3.ZERO; last = now; float turned = Mth.wrapDegrees(yBodyRot - lastYaw) * Mth.DEG_TO_RAD; lastYaw = yBodyRot;
        Player near = level().getNearestPlayer(this, 80); float down = 0.5F;
        if (near != null) { boolean hangs = mode().ordinal() <= ReclaimerPose.Mode.WORK.ordinal(); double high = (hangs ? 4.2 : 12) * getScale(); down = (float) Math.atan2(getY() + high - near.getEyeY(), Math.max(2, Math.hypot(near.getX() - getX(), near.getZ() - getZ()) - (hangs ? 0 : 3))); }
        Vector3f gone = own(moved.x, 0, moved.z); pose.tick(mode(), (int) (level().getGameTime() % 1_000_000), gone.x, gone.z, turned, down, this::ground);
        voice(near);
    }
    private void voice(Player near) {
        if (mode() == ReclaimerPose.Mode.SLUMP) return;
        for (int i = 0; i < pose.landed; i++) {
            play(UnallocatedContent.RECLAIMER_STEP, 1.6F, 0.5F + random.nextFloat() * 0.2F); Vec3 at = world(position(), yBodyRot, getScale(), pose.tip[random.nextInt(ReclaimerPose.LEGS)]); var under = level().getBlockState(BlockPos.containing(at).below());
            if (!under.isAir()) for (int k = 0; k < 14; k++) level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, under), at.x + random.nextGaussian() * 0.5, at.y + 0.1, at.z + random.nextGaussian() * 0.5, 0, 0.15, 0);
        }
        boolean opens = pose.now[ReclaimerPose.OPEN] > 0.5F; if (opens && !open) play(UnallocatedContent.RECLAIMER_ROAR, 2.2F, 0.7F + random.nextFloat() * 0.15F); open = opens;
        if (--nextClick <= 0) { play(UnallocatedContent.RECLAIMER_CLICK, 1, 0.6F + random.nextFloat() * 0.3F); nextClick = 60 + random.nextInt(100); }
        if (--nextBreath <= 0) { play(UnallocatedContent.RECLAIMER_BREATH, 0.9F, 0.7F + random.nextFloat() * 0.1F); nextBreath = 90; }
        if (near != null && near.distanceTo(this) < 9 && --nextWhisper <= 0) { play(UnallocatedContent.RECLAIMER_WHISPER, 0.7F, 0.75F + random.nextFloat() * 0.2F); nextWhisper = 160 + random.nextInt(160); }
    }
    private void play(SoundEvent sound, float volume, float pitch) { level().playLocalSound(getX(), getY() + 5 * getScale(), getZ(), sound, SoundSource.HOSTILE, volume, pitch, false); }
}
