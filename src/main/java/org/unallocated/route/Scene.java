package org.unallocated.route;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.unallocated.route.RouteState.Traveler;

/** One part of the story. {@link Route} finds which one a player is in and hands them over; what a scene has to remember is in {@link RouteState}. */
abstract class Scene {
    final Route route; final RouteState state; final MinecraftServer server; final Bodies bodies;
    Scene(Route route) { this.route = route; state = route.state; server = route.server; bodies = route.bodies; }
    ServerLevel pocket() { return route.pocket(); }
    BlockPos place(String name) { return state.place(name); }

    /** Every tick a living player spends here. */
    abstract void tick(ServerPlayer p, Traveler t);

    /** What the spyglass rests on is told: who it is, and what they are doing. */
    void glass(ServerPlayer p, Traveler t) {
        if (!p.isScoping() || route.time % 5 != 0) return;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        for (var body : p.level().getEntities(net.minecraft.world.entity.EntityTypes.MANNEQUIN, p.getBoundingBox().inflate(64), e -> e.entityTags().contains(Bodies.TAG))) {
            Vec3 to = body.getEyePosition().subtract(0, 0.4, 0).subtract(eye); if (to.normalize().dot(look) < 0.995 || !p.hasLineOfSight(body)) continue; // anywhere on them, not one point
            String name = body.getCustomName() == null ? "soul" : body.getCustomName().getString().toLowerCase(java.util.Locale.ROOT);
            if (!List.of("kai", "zuri", "noor", "soul").contains(name)) continue;
            if (!name.equals(t.spied)) { t.spied = name; Say.bar(p, "spy.unallocated." + name); }
            return;
        }
        t.spied = "";
    }
    /** Steps of nobody: now and then someone walks past behind the player, and there is nobody there. */
    void passing(ServerPlayer p, Traveler t) {
        if (t.steps == 0) t.steps = route.time + 700 + p.getRandom().nextInt(500);
        int k = route.time - t.steps; if (k < 0) return;
        if (k >= 42) { t.steps = route.time + 1800 + p.getRandom().nextInt(900); return; }
        if (k % 6 != 0) return;
        Vec3 back = Vec3.directionFromRotation(0, p.getYRot()).scale(-4), side = new Vec3(-back.z, 0, back.x).scale(0.25);
        BlockPos at = BlockPos.containing(p.position().add(back).add(side.scale(k / 6 - 3)));
        var below = p.level().getBlockState(at.below()); if (below.isAir()) below = p.level().getBlockState(p.blockPosition().below());
        p.level().playSound(null, at, below.getSoundType().getStepSound(), SoundSource.PLAYERS, 0.9F, 0.85F);
    }
}
