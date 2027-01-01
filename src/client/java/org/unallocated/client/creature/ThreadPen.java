package org.unallocated.client.creature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * Draws thread. Never a box: three fibres wound round one another, each a ribbon that always faces the eye, thin enough to be thread close by and never so
 * thin that it vanishes far off. It hangs with its own weight, it shivers, and what is felt through it runs along it as light.
 */
public final class ThreadPen {
    private static final int LIGHT = 0xF000F0;
    /** The three fibres: the deep one, the one that catches the light, and the dark one that gives it body. */
    private static final int[] FIBRES = {0xB01226, 0xE2384A, 0x5A0712};
    private final PoseStack.Pose pose; private final VertexConsumer out; private final Vector3f eye; private final float age;
    /** What the next strands are like: thickness in blocks, light running along them (0 none), how much of them there is, from their start. */
    public float thick = 0.013F, pulse, drawn = 1; public int seed;

    /** @param eye the camera, from the origin of the pose */
    public ThreadPen(PoseStack.Pose pose, VertexConsumer out, Vector3f eye, float age) { this.pose = pose; this.out = out; this.eye = eye; this.age = age; }

    /** From one point to another. @param sag how far the middle hangs, in blocks. */
    public void strand(Vector3f a, Vector3f b, float sag) {
        float length = a.distance(b); if (length < 0.01F) return;
        int n = Mth.clamp((int) (length * 2.2F) + 4, 6, 44); float tight = 1 / (1 + sag * 3), shiver = 0.012F * tight + 0.004F * Math.min(6, length) * tight;
        Vector3f along = new Vector3f(b).sub(a).normalize(), side = along.cross(Math.abs(along.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), new Vector3f()).normalize(), up = side.cross(along, new Vector3f());
        Vector3f[] line = new Vector3f[n + 1];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n * drawn, belly = Mth.sin(t * Mth.PI), wave = Mth.sin(age * 0.55F + t * 9 + seed * 1.7F) * shiver * belly, other = Mth.sin(age * 0.37F + t * 6 + seed) * shiver * belly;
            line[i] = new Vector3f(b).sub(a).mul(t).add(a).add(0, -sag * 4 * t * (1 - t), 0).add(side.x * wave + up.x * other, side.y * wave + up.y * other, side.z * wave + up.z * other);
        }
        wound(line, length);
    }
    /** Through all these points: an outline, a loop, a stitch. */
    public void path(Vector3f... line) {
        float length = 0; for (int i = 1; i < line.length; i++) length += line[i].distance(line[i - 1]); if (length > 0.001F) wound(line, length);
    }
    /** A few turns of thread round a limb, close to it all the way round. @param side one of the limb's own sides @param half half its width */
    public void loop(Vector3f middle, Vector3f axis, Vector3f side, float half, int turns) {
        Vector3f up = side.cross(axis, new Vector3f()).normalize(); Vector3f[] line = new Vector3f[turns * 12 + 1];
        for (int i = 0; i < line.length; i++) { float r = i / 12F * Mth.TWO_PI, wide = half * 1.09F, c = Mth.clamp(Mth.cos(r) * half * 1.42F, -wide, wide), s = Mth.clamp(Mth.sin(r) * half * 1.42F, -wide, wide), along = (i / (float) (line.length - 1) - 0.5F) * turns * 0.032F + 0.012F * Mth.sin(r * 2 + seed); line[i] = new Vector3f(middle).add(side.x * c + up.x * s + axis.x * along, side.y * c + up.y * s + axis.y * along, side.z * c + up.z * s + axis.z * along); }
        path(line);
    }
    private void wound(Vector3f[] line, float length) {
        for (int f = 0; f < FIBRES.length; f++) {
            Vector3f before = null; Vector3f[] edge = null; float gone = 0;
            for (int i = 0; i < line.length; i++) {
                Vector3f here = line[i], way = new Vector3f(line[Math.min(i + 1, line.length - 1)]).sub(line[Math.max(i - 1, 0)]); if (way.lengthSquared() < 1e-9F) way.set(0, 1, 0); way.normalize();
                Vector3f look = new Vector3f(eye).sub(here); float far = look.length(); Vector3f across = way.cross(look, new Vector3f()); if (across.lengthSquared() < 1e-9F) across.set(1, 0, 0); across.normalize();
                float wide = Math.max(thick, far * 0.0019F) * (f == 1 ? 0.62F : 1), turn = gone * 7F + f * Mth.TWO_PI / 3 + seed, off = Mth.sin(turn) * wide * 0.75F, deep = Mth.cos(turn) * thick * 0.6F; look.div(Math.max(0.001F, far));
                Vector3f at = new Vector3f(here).add(across.x * off + look.x * deep, across.y * off + look.y * deep, across.z * off + look.z * deep);
                Vector3f[] now = {new Vector3f(at).fma(-wide / 2, across), new Vector3f(at).fma(wide / 2, across)};
                if (before != null) { int c0 = colour(f, gone, length), c1 = colour(f, gone + here.distance(before), length); quad(edge[0], edge[1], now[1], now[0], c0, c1, gone, look); }
                if (before != null) gone += here.distance(before); before = here; edge = now;
            }
        }
    }
    private int colour(int fibre, float at, float length) {
        int c = FIBRES[fibre]; float shade = 0.86F + 0.14F * Mth.sin(at * 11 + seed + fibre * 2); float r = (c >> 16 & 255) * shade, g = (c >> 8 & 255) * shade, b = (c & 255) * shade;
        // What was felt goes up it, a stretch at a time.
        if (pulse > 0) { float where = Mth.positiveModulo(at / 5F - age * 0.14F + seed * 0.31F, 1F), lit = Math.max(0, 1 - Math.abs(where - 0.5F) * 9) * pulse; r += (255 - r) * lit; g += (170 - g) * lit; b += (150 - b) * lit; }
        return 0xFF000000 | Mth.clamp((int) r, 0, 255) << 16 | Mth.clamp((int) g, 0, 255) << 8 | Mth.clamp((int) b, 0, 255);
    }
    private void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int from, int to, float at, Vector3f look) {
        float v0 = at * 0.5F, v1 = v0 + 0.25F; corner(a, from, 0, v0, look); corner(b, from, 1, v0, look); corner(c, to, 1, v1, look); corner(d, to, 0, v1, look);
        corner(d, to, 0, v1, look); corner(c, to, 1, v1, look); corner(b, from, 1, v0, look); corner(a, from, 0, v0, look);
    }
    private void corner(Vector3f p, int colour, float u, float v, Vector3f look) {
        out.addVertex(pose, p.x, p.y, p.z).setColor(colour).setUv(u, Mth.positiveModulo(v, 1F)).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(pose, 0, 1, 0);
    }
}
