package org.unallocated.route;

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
        for (var body : p.level().getEntities(org.unallocated.content.UnallocatedContent.ARTIFACT, p.getBoundingBox().inflate(64), e -> e.entityTags().contains(Bodies.TAG))) {
            Vec3 to = body.getEyePosition().subtract(0, 0.4, 0).subtract(eye); if (to.normalize().dot(look) < 0.995 || !p.hasLineOfSight(body)) continue; // anywhere on them, not one point
            String name = body.entityTags().stream().filter(tag -> tag.startsWith("unallocated.tape.")).map(tag -> tag.substring("unallocated.tape.".length())).findFirst().orElse(""); if (!Tape.ALL.containsKey(name)) continue;
            if (!name.equals(t.spied)) { t.spied = name; Say.bar(p, "spy.unallocated." + name); }
            return;
        }
        t.spied = "";
    }
    /** Minutes of nothing before somebody is heard walking, and between one time and the next; and how often in one stay. */
    private static final int CALM = 4200, APART = 6000, OFTEN = 3;
    /** Steps of nobody, a few times and far apart, and only from where the player cannot see that there is nobody: behind a wall, among the trees. */
    void passing(ServerPlayer p, Traveler t) {
        if (t.steps == 0) t.steps = route.time + CALM + p.getRandom().nextInt(1200);
        int k = route.time - t.steps; if (k < 0 || t.stepped >= OFTEN) return;
        if (k == 0) {
            for (int i = 0; i < 24; i++) {
                double a = p.getRandom().nextDouble() * Math.PI * 2, far = 5 + p.getRandom().nextInt(5); BlockPos at = BlockPos.containing(p.getX() + Math.cos(a) * far, p.getY(), p.getZ() + Math.sin(a) * far);
                at = BlockPos.containing(at.getX(), Bodies.ground(p.level(), at.getX(), at.getZ(), p.getY()), at.getZ()); if (!p.level().getBlockState(at).isAir() || !hidden(p, at)) continue;
                state.places.put("heard." + t.stepped, at); state.setDirty(); return;
            }
            t.steps = route.time + 100; return; // everything here is in the open: not now
        }
        if (k >= 42) { t.stepped++; t.steps = route.time + APART + p.getRandom().nextInt(2400); return; }
        BlockPos at = state.places.get("heard." + t.stepped); if (k % 6 != 0 || at == null) return;
        BlockPos now = at.offset(k / 6 - 3, 0, 0); if (!hidden(p, now)) now = at; var below = p.level().getBlockState(at.below());
        if (k == 6) org.unallocated.UnallocatedMod.LOGGER.info("UNALLOCATED steps heard from {} by a player at {}, hidden={}", now.toShortString(), p.blockPosition().toShortString(), hidden(p, now));
        p.level().playSound(null, now, below.getSoundType().getStepSound(), SoundSource.PLAYERS, 1, 0.85F);
    }
    private static boolean hidden(ServerPlayer p, BlockPos at) {
        for (double y : new double[] {0.2, 1.6}) { Vec3 to = Vec3.atBottomCenterOf(at).add(0, y, 0); if (p.level().clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), to, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) return false; }
        return true;
    }
}
