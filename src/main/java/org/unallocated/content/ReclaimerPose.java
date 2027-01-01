package org.unallocated.content;

import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * How Reclaimer carries itself. Its feet are put down on the ground and stay there until the body has gone too far for them; everything else follows from
 * where they are. All lengths are eighths of a block, x to its left, y downwards from its feet, z behind it: the space its model is drawn in.
 */
public final class ReclaimerPose {
    /** Head down from its threads, still; the same, with its face open; the same, working its puppets; on its feet; holding somebody up to its face; switched off; with its hands on its own face; on its feet, a thread drawn between its hands like the string of a bow; on its feet, bent down to the ground, its face at the height of whoever talks to it. */
    public enum Mode { HANG, LUNGE, WORK, WALK, GRAB, SLUMP, SELF, AIM, LISTEN }
    public static final int LEGS = 6, LIMBS = 8, HEIGHT = 0, LEAN = 1, ROLL = 2, NECK = 3, OPEN = 4, TILT = 5, SWAY = 6, LIMP = 7, VALUES = 8;
    /** Somebody lifted to its face hangs here. */
    public static final float FACE_Y = -101, FACE_Z = -47;
    public final Vector3f[] tip = new Vector3f[LIMBS], tipBefore = new Vector3f[LIMBS]; public final float[] now = new float[VALUES], before = new float[VALUES]; private final float[] speed = new float[VALUES];
    private final Vector3f[] from = new Vector3f[LIMBS], to = new Vector3f[LIMBS]; private final int[] step = new int[LIMBS]; private boolean fresh = true; private Mode was = Mode.HANG;
    /** Feet that came down in this tick. */
    public int landed;
    public ReclaimerPose() { for (int i = 0; i < LIMBS; i++) { tip[i] = new Vector3f(); tipBefore[i] = new Vector3f(); from[i] = new Vector3f(); to[i] = new Vector3f(); } }

    /** Height of the ground under a point of this space. */
    public interface Ground { float at(float x, float z); }

    /** How high its trunk is in each of them, where the threads of the others come out of it. */
    public static float trunk(Mode mode) { return switch (mode) { case WALK -> -58; case GRAB -> -46; case SLUMP -> -18; case SELF -> -24; case AIM -> -64; case LISTEN -> -24; default -> -96; }; }
    /** Where the hand that works a puppet is. The server ties the threads there and the screen draws the hand there. */
    public static Vector3f hand(int i, float time) { float s = i == 0 ? -1 : 1; return new Vector3f(s * (50 + 7 * Mth.sin(time * 0.07F + i * 2)), -46 + 9 * Mth.sin(time * 0.11F + i * 1.3F), -20 + 7 * Mth.cos(time * 0.05F + i)); }
    private static Vector3f home(int i, float ahead) {
        float s = i % 2 == 0 ? -1 : 1; if (i >= LEGS) return new Vector3f(s * 24, 0, -50 - ahead * 20);
        float a = (i / 2 == 0 ? 42 : i / 2 == 1 ? 95 : 146) * Mth.DEG_TO_RAD, r = i / 2 == 1 ? 68 : 62; return new Vector3f(s * Mth.sin(a) * r, 0, -Mth.cos(a) * r - ahead * 14 + 4);
    }
    /**
     * One tick. @param moved how far the body has gone since the last one, and @param turned how much it has turned, seen from it @param down angle down to whoever it looks at
     */
    public void tick(Mode mode, int time, float movedX, float movedZ, float turned, float down, Ground ground) {
        System.arraycopy(now, 0, before, 0, VALUES); landed = 0; float t = time, pace = Mth.sqrt(movedX * movedX + movedZ * movedZ); boolean stands = mode == Mode.WALK || mode == Mode.GRAB || mode == Mode.AIM || mode == Mode.LISTEN, hangs = mode.ordinal() <= Mode.WORK.ordinal();
        float lean, height, neck, open; switch (mode) {
            case WALK -> { height = -50; lean = 0.42F + Math.min(0.3F, pace * 0.12F); neck = Mth.clamp(down, 0.1F, 1.25F) - lean; open = Mth.sin(t * 0.021F) > 0.86F || pace > 1.7F ? 1 : 0; }
            case GRAB -> { height = -36; lean = 0.34F; neck = 0.12F - lean; open = 1; }
            case SLUMP -> { height = -15; lean = 1.38F; neck = 0.35F; open = 0.35F; }
            case AIM -> { height = -58; lean = 0.16F; neck = Mth.clamp(down, 0.1F, 1.25F) - lean; open = 1; }
            case LISTEN -> { height = -24; lean = 1.85F; neck = -1.75F; open = Mth.sin(t * 0.021F) > 0.9F ? 1 : 0; }
            case SELF -> { height = -16; lean = 1.72F; neck = -0.95F; open = 0; }
            default -> { height = -104; lean = 0; neck = Mth.clamp(-down, -1.3F, 0.9F); open = mode == Mode.LUNGE || mode == Mode.WORK && Mth.sin(t * 0.03F) > 0.8F ? 1 : 0; }
        }
        float[] aim = {height + (mode == Mode.SLUMP ? 0 : 1.6F * Mth.sin(t * 0.06F)), lean, hangs ? Mth.PI : 0, neck, open, 0.12F * Mth.sin(t * 0.031F) + (ArtifactPose.hash((int) (t / 34)) % 5 == 0 && mode != Mode.SLUMP ? 0.5F : 0), hangs ? Mth.sin(t * 0.027F) * 0.07F : 0, mode == Mode.SLUMP ? 1 : 0};
        float[] pull = {0.05F, 0.05F, 0.05F, 0.12F, 0.3F, 0.25F, 0.05F, 0.1F}; float drag = mode == Mode.SLUMP ? 0.8F : 0.74F;
        for (int i = 0; i < VALUES; i++) { speed[i] = (speed[i] + (aim[i] - now[i]) * pull[i]) * drag; now[i] += speed[i]; if (fresh) { now[i] = before[i] = aim[i]; speed[i] = 0; } }
        for (int i = 0; i < LIMBS; i++) {
            tipBefore[i].set(tip[i]); boolean arm = i >= LEGS; float s = i % 2 == 0 ? -1 : 1; Vector3f want = home(i, Math.min(1, pace * 0.5F));
            if (hangs) {
                float a = (i / 2) * 1.05F + 0.55F; want.set(s * Mth.sin(a) * 54, -158 + 9 * Mth.sin(t * 0.04F + i), -Mth.cos(a) * 54); if (arm) want.set(mode == Mode.WORK ? hand(i - LEGS, t) : new Vector3f(s * (25 + 3 * Mth.sin(t * 0.05F + i)), -14 + 4 * Mth.sin(t * 0.043F + i * 2), -26 + 4 * Mth.cos(t * 0.037F + i)));
            } else if (mode == Mode.SLUMP) { if (arm) want.set(s * 34, -3, -62); else { float a = (i / 2 == 0 ? 50 : i / 2 == 1 ? 90 : 130) * Mth.DEG_TO_RAD; want.set(s * Mth.sin(a) * 30, -4, -Mth.cos(a) * 34); } }
            else if (arm && mode == Mode.GRAB) want.set(s * 17, FACE_Y + 13, FACE_Z + 6); else if (arm && mode == Mode.AIM) want.set(i == LEGS ? new Vector3f(-9, -62, -74) : new Vector3f(20 + Mth.sin(t * 1.9F) * 0.8F, -78 + Mth.cos(t * 2.3F) * 0.8F, -6)); else if (arm && mode == Mode.SELF) want.set(s * 9 + 1.5F * Mth.sin(t * 1.7F + i), -17 + 1.5F * Mth.cos(t * 1.3F), -70);
            boolean planted = (stands || mode == Mode.SELF) && !(arm && mode != Mode.WALK && mode != Mode.LISTEN);
            if (fresh) { tip[i].set(want); if (planted) tip[i].y = ground.at(want.x, want.z) - (arm ? 4 : 0); tipBefore[i].set(tip[i]); step[i] = 0; continue; }
            if (!planted) { step[i] = 0; tip[i].lerp(want, mode == Mode.WORK && arm && was == Mode.WORK ? 0.45F : 0.14F); continue; }
            // What is on the ground stays there while the body goes on.
            float c = Mth.cos(turned), n = Mth.sin(turned); for (Vector3f v : new Vector3f[] {tip[i], from[i], to[i]}) { v.x -= movedX; v.z -= movedZ; v.set(v.x * c - v.z * n, v.y, v.x * n + v.z * c); }
            if (step[i] > 0) {
                float k = step[i]++ / 6F; if (k >= 1) { tip[i].set(to[i]); step[i] = 0; landed++; } else { tip[i].set(from[i]).lerp(to[i], k * k * (3 - 2 * k)); tip[i].y -= Mth.sin(k * Mth.PI) * (arm ? 12 : 22); }
            } else {
                want.y = ground.at(want.x, want.z) - (arm ? 4 : 0); float off = tip[i].distance(want); int group = arm ? 2 + i % 2 : (i / 2 + i) % 2; boolean free = true; for (int j = 0; j < LIMBS; j++) if (step[j] > 0 && (j >= LEGS ? 2 + j % 2 : (j / 2 + j) % 2) != group && (j >= LEGS) == arm) free = false;
                if (off > (arm ? 17 : 15) && free || off > 44) { from[i].set(tip[i]); to[i].set(want).add(movedX * 7, 0, movedZ * 7); to[i].y = ground.at(to[i].x, to[i].z) - (arm ? 4 : 0); step[i] = 1; }
            }
        }
        was = mode; fresh = false;
    }
    public float at(int value, float partial) { return Mth.lerp(partial, before[value], now[value]); }
    public Vector3f tip(int limb, float partial) { return new Vector3f(tipBefore[limb]).lerp(tip[limb], partial); }
}
