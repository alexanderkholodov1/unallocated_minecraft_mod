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
    /** Wound round a line from one point to the other. */
    private static void helix(ThreadPen pen, Vector3f a, Vector3f b, float from, float to, float turns) { helix(pen, a, b, from, from, to, to, turns); }
    private static void helix(ThreadPen pen, Vector3f a, Vector3f b, float fromX, float fromZ, float toX, float toZ, float turns) {
        int n = Math.max(4, (int) (turns * 11)); Vector3f[] line = new Vector3f[n + 1]; for (int i = 0; i <= n; i++) { float k = i / (float) n, w = k * turns * Mth.TWO_PI; line[i] = new Vector3f(a).lerp(b, k).add(Mth.cos(w) * Mth.lerp(k, fromX, toX), 0, Mth.sin(w) * Mth.lerp(k, fromZ, toZ)); } pen.path(line);
    }
    static void draw(ThreadPen pen, int shape, Vector3f sky, float age, float falling, int seed) {
        switch (shape) {
            case ThreadEntity.SNARE -> {
                // Held open and waiting: the same turns that go round whoever is carried off.
                for (int i = 0; i < 4; i++) {
                    float a = i * 1.57F + random(seed + i), r = i == 0 ? 0 : 0.75F + 0.5F * random(seed + i + 1), swing = Mth.sin(age * 0.05F + i * 2) * 0.1F, low = falling > 0 ? Math.max(0.05F, 1.1F - falling * 0.1F) : 0.75F + 0.9F * random(seed + i + 2), x = Mth.cos(a) * r + swing, z = Mth.sin(a) * r + swing * 0.7F, wide = i == 0 ? 0.42F : 0.24F;
                    pen.seed = seed * 5 + i; helix(pen, new Vector3f(x, low, z), new Vector3f(x, low + 0.09F, z), wide, wide * 0.96F, 3); for (int k = 0; k < 3; k++) { pen.seed = seed * 5 + i * 3 + k; float b = k * 2.09F + i; Vector3f knot = new Vector3f(x, low + 0.75F, z); pen.path(new Vector3f(x + Mth.cos(b) * wide, low + 0.06F, z + Mth.sin(b) * wide), knot); } up(pen, new Vector3f(x, low + 0.75F, z), sky, 2, falling);
                }
            }
            case ThreadEntity.STEPS -> {
                float way = seed * 0.7F, c = Mth.cos(way), s = Mth.sin(way); Vector3f last = null; pen.seed = seed;
                for (int i = 0; i < 6; i++) {
                    float side = (i % 2 == 0 ? 1 : -1) * 0.16F, along = (i - 2.5F) * 0.62F; Vector3f[] sole = new Vector3f[15];
                    for (int k = 0; k < sole.length; k++) { float b = k / 14F * Mth.TWO_PI, l = 0.17F * Mth.cos(b), w = (0.075F + 0.02F * Mth.cos(b)) * Mth.sin(b); sole[k] = new Vector3f(c * (along + l) - s * (side + w), 0.025F, s * (along + l) + c * (side + w)); } pen.path(sole);
                    for (int k = -1; k <= 1; k++) pen.path(new Vector3f(c * (along + k * 0.09F) - s * (side - 0.09F), 0.045F, s * (along + k * 0.09F) + c * (side - 0.09F)), new Vector3f(c * (along + k * 0.09F + 0.03F) - s * (side + 0.09F), 0.045F, s * (along + k * 0.09F + 0.03F) + c * (side + 0.09F)));
                    Vector3f heel = new Vector3f(c * along - s * side, 0.03F, s * along + c * side); if (last != null) pen.path(last, new Vector3f(last).lerp(heel, 0.5F).add(0, 0.05F, 0), heel); last = heel;
                }
                up(pen, last, sky, 1, falling); pen.seed++; up(pen, new Vector3f(-c * 1.5F, 0.03F, -s * 1.5F), sky, 1, falling);
            }
            case ThreadEntity.FIGURE -> figure(pen, sky, age, falling, seed);
            case ThreadEntity.DOOR -> {
                pen.seed = seed; List<Vector3f> zig = new ArrayList<>(), zag = new ArrayList<>(); for (int i = 0; i <= 8; i++) { float y = 0.12F + i * 0.235F; zig.add(new Vector3f(i % 2 == 0 ? -0.58F : 0.58F, y, 0.03F * Mth.sin(age * 0.3F + i))); zag.add(new Vector3f(i % 2 == 0 ? 0.58F : -0.58F, y + 0.05F, 0.04F)); } pen.path(zig.toArray(Vector3f[]::new)); pen.seed++; pen.path(zag.toArray(Vector3f[]::new));
                for (int i = 0; i < 4; i++) { pen.seed = seed + 5 + i; up(pen, new Vector3f(-0.55F + 0.37F * i, 2.02F, 0), sky, 2, falling); }
            }
            case ThreadEntity.TETHER -> {
                for (int i = 0; i < 3; i++) { pen.seed = seed + i; Vector3f[] turn = new Vector3f[17]; for (int k = 0; k < turn.length; k++) { float b = k / 16F * Mth.TWO_PI; turn[k] = new Vector3f(Mth.cos(b) * 0.3F, 0.95F + 0.09F * i + 0.05F * Mth.sin(b + i), Mth.sin(b) * 0.3F); } pen.path(turn); float a = i * 2.1F; pen.pulse = 1; pen.strand(new Vector3f(Mth.cos(a) * 0.3F, 1.05F, Mth.sin(a) * 0.3F), new Vector3f(sky).add(Mth.cos(a), 0, Mth.sin(a)), 0); }
            }
            case ThreadEntity.SCRAPS -> { for (int i = 0; i < 3; i++) { pen.seed = seed * 3 + i; lie(pen, new Vector3f(0.5F * random(pen.seed), 0, 0.5F * random(pen.seed + 5)), 0.35F + 0.2F * i); } }
            default -> {
                // It sews its mark on the ground first, all the way round, and then it comes.
                float k = Mth.clamp(age / (ThreadEntity.WARNING - 8), 0, 1), r = 1.65F; boolean struck = age >= ThreadEntity.WARNING; pen.thick = 0.03F; int n = Math.max(2, (int) (40 * k));
                for (int ring = 0; ring < 2; ring++) { pen.seed = seed + ring; Vector3f[] line = new Vector3f[n]; for (int i = 0; i < n; i++) { float a = i / 39F * Mth.TWO_PI + ring * Mth.PI, w = (r - 0.12F * (i % 2)) * (1 - 0.18F * ring); line[i] = new Vector3f(Mth.cos(a) * w, 0.05F + 0.03F * (i % 2), Mth.sin(a) * w); } pen.path(line); }
                for (int i = 0; i < (int) (6 * k); i++) { float a = i * Mth.PI / 3; pen.path(new Vector3f(Mth.cos(a) * r * 0.8F, 0.06F, Mth.sin(a) * r * 0.8F), new Vector3f(Mth.cos(a) * r * 0.35F, 0.09F, Mth.sin(a) * r * 0.35F)); }
                float after = Math.max(0, age - ThreadEntity.WARNING) / ThreadEntity.AFTER; for (int i = 0; i < 3; i++) {
                    pen.seed = seed + 10 + i; float high = struck ? 6 * after * after : 5.5F + 9 * (1 - k) + Mth.sin(age * 0.4F + i) * 0.4F, wide = struck ? 0.12F : 0.7F; Vector3f tip = new Vector3f(Mth.cos(age * 0.2F + i * 2.1F) * wide, high, Mth.sin(age * 0.2F + i * 2.1F) * wide); pen.pulse = 1; pen.strand(tip, new Vector3f(sky).add(i, 0, -i), struck ? 0 : 1.5F);
                }
            }
        }
    }
    /** Somebody stood here: their outline in thread, round nothing. */
    private static void figure(ThreadPen pen, Vector3f sky, float age, float falling, int seed) {
        float down = falling > 0 ? Math.max(0.04F, 1 - falling * falling / 220F) : 1, turn = seed * 0.9F, c = Mth.cos(turn), s = Mth.sin(turn), sway = Mth.sin(age * 0.04F) * 0.05F; pen.seed = seed;
        // A thread wound where a body was: the trunk, the head and each limb, and nothing inside.
        Vector3f[] p = new Vector3f[14]; float[][] own = {{0, 0.78F, 0}, {0, 1.12F, 0}, {0, 1.42F, 0}, {0, 1.5F, 0}, {0, 1.7F, 0}, {0, 1.92F, 0}, {-0.29F, 1.36F, 0}, {-0.36F, 0.98F, 0.02F}, {-0.34F, 0.64F, 0.1F}, {0.29F, 1.36F, 0}, {0.35F, 0.98F, 0.02F}, {0.36F, 0.64F, 0.08F}, {0.02F, 0.8F, 0}, {0, 0, 0}};
        for (int i = 0; i < p.length; i++) { float x = own[i][0] + sway * own[i][1], z = own[i][2]; p[i] = new Vector3f(x * c - z * s, own[i][1] * down, x * s + z * c); }
        helix(pen, p[0], p[1], 0.17F, 0.12F, 0.19F, 0.13F, 6); pen.seed++; helix(pen, p[1], p[2], 0.19F, 0.13F, 0.25F, 0.13F, 6); pen.seed++; helix(pen, p[3], p[4], 0.07F, 0.07F, 0.21F, 0.21F, 4); pen.seed++; helix(pen, p[4], p[5], 0.21F, 0.21F, 0.08F, 0.08F, 4);
        for (int side = 0; side < 2; side++) {
            int a = 6 + side * 3; pen.seed = seed + 10 + side; helix(pen, p[a], p[a + 1], 0.075F, 0.065F, 6); helix(pen, p[a + 1], p[a + 2], 0.065F, 0.05F, 6); float x = side == 0 ? -0.1F : 0.1F, bent = side == 0 ? -0.03F : 0.05F;
            Vector3f hip = new Vector3f((x + sway * 0.7F) * c, 0.76F * down, (x + sway * 0.7F) * s), knee = new Vector3f((x + sway * 0.4F) * c - bent * s, 0.4F * down, (x + sway * 0.4F) * s + bent * c), foot = new Vector3f(x * 1.2F * c, 0.02F, x * 1.2F * s); helix(pen, hip, knee, 0.085F, 0.07F, 6); helix(pen, knee, foot, 0.07F, 0.06F, 6); up(pen, p[a + 2], sky, 1, falling);
        }
        pen.seed = seed + 40; up(pen, p[5], sky, 1, falling);
    }
}
