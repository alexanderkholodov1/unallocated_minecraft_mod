package org.unallocated.client.creature;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.unallocated.content.ThreadEntity;

/** Draws what Reclaimer does with its threads, each in the shape of what it does. */
public final class ThreadRenderer extends EntityRenderer<ThreadEntity, ThreadRenderState> {
    public ThreadRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ThreadRenderState createRenderState() { return new ThreadRenderState(); }
    @Override public boolean shouldRender(ThreadEntity e, Frustum culler, double x, double y, double z, float partial) { return (ThreadEntity.clientPuppet || !e.watches()) && super.shouldRender(e, culler, x, y, z, partial); }
    @Override protected AABB getBoundingBoxForCulling(ThreadEntity e, float partial) { var s = e.sky(); return e.getBoundingBox().inflate(4).expandTowards(s.x(), s.y(), s.z()); }
    @Override protected boolean shouldShowName(ThreadEntity e, double far) { return false; }
    @Override public void extractRenderState(ThreadEntity e, ThreadRenderState s, float partial) { super.extractRenderState(e, s, partial); s.sky.set(e.sky()); s.shape = e.shape(); s.seed = e.getId(); s.loose = e.loose(); s.falling = e.falling() + partial; }
    @Override public void submit(ThreadRenderState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
        Vector3f eye = new Vector3f((float) (camera.pos.x - s.x), (float) (camera.pos.y - s.y), (float) (camera.pos.z - s.z)), sky = new Vector3f(s.sky); int shape = s.shape, seed = s.seed; float age = s.ageInTicks, falling = s.loose ? s.falling : 0;
        out.submitCustomGeometry(stack, RenderTypes.entityCutout(ArtifactRenderer.THREAD), (pose, buffer) -> draw(new ThreadPen(pose, buffer, eye, age), shape, sky, age, falling, seed)); super.submit(s, stack, out, camera);
    }
    private static float random(int n) { return ArtifactRenderer.random(n); }
    /** One that goes up to where it is held, or that comes down in its own length once nobody holds it. */
    private static void up(ThreadPen pen, Vector3f from, Vector3f sky, float spread, float falling) {
        Vector3f end = new Vector3f(sky).add(random(pen.seed) * spread - spread / 2, 0, random(pen.seed + 7) * spread - spread / 2);
        if (falling <= 0) { pen.pulse = 0.55F; pen.strand(from, end, 0.25F + random(pen.seed + 3) * 0.6F); pen.pulse = 0; return; }
        float k = Math.max(0, 1 - falling * falling / 900F); Vector3f top = new Vector3f(from).lerp(end, Math.min(1, 0.24F * k)); if (k > 0) pen.strand(from, top, 1.5F * (1 - k));
        lie(pen, from, 0.25F + 1.6F * (1 - k)); // the rest of it, where it came down
    }
    private static void lie(ThreadPen pen, Vector3f from, float r) {
        int n = 60; Vector3f[] heap = new Vector3f[n]; for (int i = 0; i < n; i++) { float a = i * 0.42F + pen.seed, w = r * (0.55F + 0.45F * Mth.sin(i * 0.23F + pen.seed)); heap[i] = new Vector3f(from.x + Mth.cos(a) * w, 0.02F + 0.015F * (i % 3), from.z + Mth.sin(a) * w * 0.8F); } pen.path(heap);
    }
    static void draw(ThreadPen pen, int shape, Vector3f sky, float age, float falling, int seed) {
        switch (shape) {
            case ThreadEntity.SENSOR -> {
                // Straight down to a hand above the ground. Where it ends it is frayed, and the ends feel about.
                float low = falling > 0 ? 0.05F : 0.55F + 0.3F * random(seed); pen.seed = seed; Vector3f tip = new Vector3f(Mth.sin(age * 0.035F + seed) * 0.05F, low, Mth.cos(age * 0.029F + seed) * 0.05F); up(pen, tip, sky, 0, falling);
                if (falling <= 0) for (int i = 0; i < 4; i++) { pen.seed = seed + 20 + i; float a = i * Mth.HALF_PI + seed, w = 0.13F + 0.05F * Mth.sin(age * 0.08F + i * 2); pen.path(new Vector3f(tip).add(0, 0.12F, 0), new Vector3f(tip).add(Mth.cos(a) * w * 0.6F, -0.12F, Mth.sin(a) * w * 0.6F), new Vector3f(tip).add(Mth.cos(a) * w, -0.34F - 0.05F * i, Mth.sin(a) * w)); }
            }
            case ThreadEntity.TETHER -> {
                for (int i = 0; i < 3; i++) { pen.seed = seed + i; Vector3f[] turn = new Vector3f[17]; for (int k = 0; k < turn.length; k++) { float b = k / 16F * Mth.TWO_PI; turn[k] = new Vector3f(Mth.cos(b) * 0.3F, 0.95F + 0.09F * i + 0.05F * Mth.sin(b + i), Mth.sin(b) * 0.3F); } pen.path(turn); float a = i * 2.1F; pen.pulse = 1; pen.strand(new Vector3f(Mth.cos(a) * 0.3F, 1.05F, Mth.sin(a) * 0.3F), new Vector3f(sky).add(Mth.cos(a), 0, Mth.sin(a)), 0); }
            }
            default -> {
                // A needle as long as a forearm, and behind it the thread it was shot with.
                Vector3f back = new Vector3f(sky).normalize(), side = new Vector3f(back).cross(Math.abs(back.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)).normalize(), over = new Vector3f(back).cross(side); pen.thick = 0.055F;
                for (int i = 0; i < 3; i++) {
                    pen.seed = seed + i; Vector3f[] line = new Vector3f[14]; for (int k = 0; k < line.length; k++) { float u = k / 13F, a = u * 9 + i * 2.1F + age * 0.9F, w = 0.13F * Mth.sin(u * Mth.PI); line[k] = new Vector3f(back).mul(u * 1.3F - 0.5F).add(new Vector3f(side).mul(Mth.cos(a) * w)).add(new Vector3f(over).mul(Mth.sin(a) * w)); } pen.path(line);
                }
                pen.thick = 0.03F; pen.seed = seed + 9; pen.pulse = 1; pen.strand(new Vector3f(back).mul(0.8F), sky, 0.3F); pen.pulse = 0;
            }
        }
    }
}
