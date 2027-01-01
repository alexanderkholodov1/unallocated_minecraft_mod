package org.unallocated.content;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.unallocated.route.Route;

/**
 * A thread of Reclaimer's. Most are what it feels the world with: it has no eyes in there, so one hangs from the sky every few steps and tells it what touches
 * it. Another goes round somebody and carries them, and others are shot. Only who is joined to its console sees the ones that feel.
 */
public final class ThreadEntity extends Mob {
    private static final EntityDataAccessor<Vector3fc> SKY = SynchedEntityData.defineId(ThreadEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> SHAPE = SynchedEntityData.defineId(ThreadEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LOOSE = SynchedEntityData.defineId(ThreadEntity.class, EntityDataSerializers.BOOLEAN);
    /** One that feels; one round a body, that carries it; one that is shot. */
    public static final int SENSOR = 0, TETHER = 1, BOLT = 2;
    /** Set by the screen of somebody who is joined to the console: the only one that sees the threads that feel. */
    public static volatile boolean clientPuppet;
    private int cool, life; private int fell = -1;

    public ThreadEntity(EntityType<? extends ThreadEntity> type, Level level) { super(type, level); setNoAi(true); setNoGravity(true); setSilent(true); }
    public static AttributeSupplier.Builder createAttributes() { return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) { super.defineSynchedData(builder); builder.define(SKY, new Vector3f(0, 90, 0)); builder.define(SHAPE, SENSOR); builder.define(LOOSE, false); }

    /** Where it ends, from here. */
    public Vector3fc sky() { return entityData.get(SKY); }
    public void sky(double x, double y, double z) { entityData.set(SKY, new Vector3f((float) x, (float) y, (float) z)); }
    public int shape() { return entityData.get(SHAPE); }
    public void shape(int shape) { entityData.set(SHAPE, shape); }
    /** Nothing holds it up there any more: it comes down in its own length, and is gone. */
    public void drop() { entityData.set(LOOSE, true); life = 70; }
    public boolean loose() { return entityData.get(LOOSE); }
    /** Ticks since it began to fall. */
    public int falling() { return fell < 0 ? 0 : tickCount - fell; }
    public boolean watches() { return shape() == SENSOR; }

    @Override public void tick() {
        super.tick(); setYRot(0F); setYBodyRot(0F); setYHeadRot(0F); setXRot(0F); setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        if (level().isClientSide()) { if (loose() && fell < 0) fell = tickCount; return; }
        if (life > 0 && --life == 0 || shape() == BOLT && tickCount > 120) { discard(); return; }
        if (watches() && !loose() && tickCount % 4 == 0 && --cool <= 0) sense((ServerLevel) level());
    }
    /** Somebody brushes against it, and it is felt a long way up. */
    private void sense(ServerLevel server) {
        for (ServerPlayer player : server.players()) {
            if (!Route.dead(player) || player.isShiftKeyDown() || Math.abs(player.getY() - getY()) > 2 || Math.hypot(player.getX() - getX(), player.getZ() - getZ()) > 0.9) continue;
            cool = 15; Route.touched(player); server.playSound(null, blockPosition(), UnallocatedContent.THREAD_VIBRATE, SoundSource.HOSTILE, 1.6F, 0.6F); server.playSound(null, player.blockPosition().above(12), UnallocatedContent.THREAD_VIBRATE, SoundSource.HOSTILE, 1.2F, 1.5F); return;
        }
    }
    @Override public boolean isPickable() { return watches() && (!level().isClientSide() || clientPuppet); }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override public boolean canBeCollidedWith(Entity other) { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (!(source.getEntity() instanceof ServerPlayer player) || !Route.dead(player) || !watches() || loose()) return false;
        if (player.getMainHandItem().is(Items.SHEARS)) {
            level.playSound(null, blockPosition(), UnallocatedContent.THREAD_SNAP, SoundSource.BLOCKS, 1.2F, 0.9F + random.nextFloat() * 0.2F); for (String tag : entityTags()) if (tag.startsWith("unallocated.thread.")) player.addTag("cut." + tag.substring("unallocated.thread.".length())); drop();
        } else { level.playSound(null, blockPosition(), UnallocatedContent.THREAD_VIBRATE, SoundSource.BLOCKS, 1.0F, 0.8F); Route.touched(player); }
        return false;
    }
}
