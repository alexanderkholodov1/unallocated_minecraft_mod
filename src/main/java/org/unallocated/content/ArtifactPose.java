package org.unallocated.content;

import net.minecraft.util.Mth;

/**
 * How an artifact holds itself. Every joint is a weight on a spring: a routine pulls it about sharply, a thread lifts it and lets it swing, and when the
 * thread is cut nothing holds it. Angles in radians, lifts in model pixels; the figure looks towards -z and y grows downwards.
 */
public final class ArtifactPose {
    /** What it is doing. The first ones are what was kept of a person; the last ones are what is done to it. */
    public enum Act { STAND, WALK, DIG, CHOP, KNOCK, SOW, WRITE, BUMP, SIT, BUILD, CROUCH, FALL, STARE, HUNG, REACH, DOWN, RISE }
    public static final int TILT_X = 0, TILT_Y = 1, TILT_Z = 2, LIFT = 3, WAIST_X = 4, CHEST_X = 5, CHEST_Y = 6, CHEST_Z = 7, HEAD_X = 8, HEAD_Y = 9, HEAD_Z = 10,
        ARM = 11, LEG = 19, JOINTS = 27;
    /** From {@link #ARM}, right then left: shoulder x, y, z and elbow; from {@link #LEG}: hip x, z, knee x and how far the elbow bends sideways. */
    public static final int SHOULDER_X = 0, SHOULDER_Y = 1, SHOULDER_Z = 2, ELBOW_X = 3, HIP_X = 0, HIP_Z = 1, KNEE_X = 2, ELBOW_Z = 3;
    public final float[] now = new float[JOINTS], before = new float[JOINTS]; private final float[] speed = new float[JOINTS], to = new float[JOINTS]; private boolean fresh = true;

    /** One tick. @param since ticks in this act @param stride how far it has walked, in steps @param ahead and @param side how fast it is carried, seen from it */
    public void tick(Act act, int since, float stride, float pace, float ahead, float side, float up, int seed, int age) {
        System.arraycopy(now, 0, before, 0, JOINTS); java.util.Arrays.fill(to, 0); aim(act, since, stride, pace, ahead, side, up, seed, age);
        float pull = switch (act) { case HUNG -> 0.10F; case REACH -> 0.22F; case DOWN -> 0.16F; case RISE -> 0.06F; case DIG, CHOP, KNOCK -> 0.55F; default -> 0.35F; };
        float drag = switch (act) { case HUNG -> 0.86F; case REACH -> 0.72F; case DOWN -> 0.62F; case RISE -> 0.6F; default -> 0.5F; };
        for (int i = 0; i < JOINTS; i++) { speed[i] = (speed[i] + (to[i] - now[i]) * pull) * drag; now[i] += speed[i]; if (fresh) { now[i] = before[i] = to[i]; speed[i] = 0; } }
        fresh = false;
    }
    public void at(float partial, float[] out) { for (int i = 0; i < JOINTS; i++) out[i] = Mth.lerp(partial, before[i], now[i]); }

    private void arm(int hand, float x, float y, float z, float elbow, float sideways) { int i = ARM + 4 * hand; to[i] = x; to[i + 1] = y; to[i + 2] = z; to[i + 3] = elbow; to[LEG + 4 * hand + ELBOW_Z] = sideways; }
    private void leg(int foot, float x, float z, float knee) { int i = LEG + 4 * foot; to[i] = x; to[i + 1] = z; to[i + 2] = knee; }
    private void crouch() { to[LIFT] = 3.6F; leg(0, -0.95F, 0.06F, 1.5F); leg(1, -0.35F, -0.06F, 1.2F); to[WAIST_X] = 0.35F; to[CHEST_X] = 0.25F; }
    private void walk(float stride, float pace, float bent) {
        float s = stride * Mth.PI, swing = Mth.clamp(pace * 6, 0.25F, 1);
        for (int i = 0; i < 2; i++) { float p = s + i * Mth.PI; leg(i, Mth.cos(p) * 0.62F * swing, 0, Math.max(0, -Mth.sin(p)) * 0.95F * swing + 0.06F); arm(i, -Mth.cos(p) * 0.5F * swing + bent, 0, i == 0 ? 0.06F : -0.06F, -0.28F - Math.max(0, Mth.cos(p)) * 0.3F * swing, 0); }
        to[CHEST_Y] = Mth.cos(s) * 0.1F * swing; to[WAIST_X] = 0.05F; to[LIFT] = -Math.abs(Mth.sin(s)) * 0.7F * swing + 0.3F;
    }
    private void aim(Act act, int since, float stride, float pace, float ahead, float side, float up, int seed, int age) {
        float t = age + seed * 13F, breath = Mth.sin(t * 0.07F) * 0.03F;
        switch (act) {
            case STAND -> { arm(0, breath, 0, 0.07F, -0.12F, 0); arm(1, -breath, 0, -0.07F, -0.12F, 0); leg(0, 0, 0.03F, 0.03F); leg(1, 0, -0.03F, 0.03F); to[CHEST_X] = breath; }
            case STARE -> { arm(0, 0, 0, 0.03F, 0, 0); arm(1, 0, 0, -0.03F, 0, 0); to[HEAD_Z] = Mth.clamp(since / 30F, 0, 1) * 0.34F; }
            case WALK -> walk(stride, pace, 0);
            case BUMP -> { walk(age / 7F, 0.2F, -0.15F); to[WAIST_X] = 0.12F; to[HEAD_X] = 0.12F * Math.abs(Mth.sin(age * 0.35F)); }
            case DIG -> {
                // Up over the shoulder slowly, down hard, and a moment in the rock.
                int c = since % 14; float raised = c < 7 ? c / 7F : c < 9 ? 1 - (c - 7) / 2F : 0; arm(0, -0.75F - 1.75F * raised, -0.2F, 0.05F, -0.35F - 0.75F * raised, 0); arm(1, -0.95F - 1.5F * raised, 0.45F, 0.1F, -0.5F - 0.55F * raised, 0);
                to[WAIST_X] = 0.3F - 0.34F * raised; to[CHEST_X] = 0.12F - 0.2F * raised; leg(0, 0.35F, 0.05F, 0.1F); leg(1, -0.4F, -0.05F, 0.35F); to[LIFT] = 0.7F; to[HEAD_X] = 0.1F + 0.2F * raised;
            }
            case CHOP -> {
                int c = since % 16; float back = c < 8 ? c / 8F : c < 10 ? 1 - (c - 8) / 2F : 0; to[CHEST_Y] = 0.95F * back - 0.35F; to[WAIST_X] = 0.12F; arm(0, -1.25F - 0.25F * back, -0.35F, 0.25F * back, -0.35F - 0.6F * back, 0); arm(1, -1.2F, 0.7F - 0.4F * back, 0, -0.35F, 0);
                leg(0, 0.28F, 0.14F, 0.12F); leg(1, -0.28F, -0.14F, 0.2F); to[LIFT] = 0.5F;
            }
            case KNOCK -> { int c = since % 36; float hit = c < 18 ? Math.max(0, Mth.sin(c / 18F * Mth.PI * 6)) : 0; arm(0, -1.45F, -0.1F, 0, -1.15F + 0.55F * hit, 0); arm(1, 0, 0, -0.07F, -0.15F, 0); to[WAIST_X] = 0.06F; to[HEAD_Y] = c > 22 ? 0.35F : 0; to[HEAD_Z] = c > 22 ? 0.12F : 0; }
            case SOW -> { int c = since % 40; if (c < 22) { crouch(); arm(0, -0.75F + 0.35F * Mth.sin(c * 0.5F), -0.2F, 0, -0.15F, 0); arm(1, -0.35F, 0, -0.1F, -1.0F, 0); to[HEAD_X] = 0.15F; } else walk(stride, Math.max(0.1F, pace), 0); }
            case WRITE -> { arm(0, -0.85F, -0.42F + 0.08F * Mth.sin(age * 0.5F), 0, -0.75F + 0.06F * Mth.sin(age * 0.9F), 0); arm(1, -0.7F, 0.5F, 0, -0.95F, 0); to[WAIST_X] = 0.2F; to[CHEST_X] = 0.16F; to[HEAD_X] = 0.18F; to[LIFT] = 0.2F; leg(0, -0.2F, 0.03F, 0.05F); leg(1, -0.2F, -0.03F, 0.05F); }
            case BUILD -> { crouch(); float put = since < 12 ? since / 12F : Math.max(0, 1 - (since - 12) / 8F); arm(0, -0.5F - 0.7F * put, -0.1F, 0, -0.7F + 0.5F * put, 0); arm(1, -0.6F, 0.2F, 0, -0.6F, 0); }
            case CROUCH -> { crouch(); arm(0, -0.5F, 0, 0, -0.5F, 0); arm(1, -0.5F, 0, 0, -0.5F, 0); }
            case SIT -> { to[LIFT] = 9.6F; leg(0, -1.42F, 0.14F, 0.75F + breath); leg(1, -1.5F, -0.12F, 0.95F); to[WAIST_X] = 0.16F; to[CHEST_X] = 0.3F; arm(0, -0.85F, -0.2F, 0, -0.35F, 0); arm(1, -0.8F, 0.25F, 0, -0.4F, 0); to[HEAD_X] = 0.3F + breath * 2; }
            case FALL -> { float flail = since * 0.9F; arm(0, -2.6F + 0.4F * Mth.sin(flail), 0, 0.5F, -0.3F, 0); arm(1, -2.5F + 0.4F * Mth.cos(flail), 0, -0.5F, -0.3F, 0); leg(0, 0.4F * Mth.sin(flail), 0.1F, 0.5F); leg(1, -0.4F * Mth.sin(flail), -0.1F, 0.6F); to[HEAD_X] = -0.4F; }
            case HUNG -> hung(t, ahead, side, up, seed);
            case REACH -> {
                float claw = Mth.sin(age * 1.1F) * 0.12F; arm(0, -1.95F + claw, 0.12F, 0.12F, 0.25F, 0); arm(1, -1.9F - claw, -0.12F, -0.12F, 0.3F, 0); to[TILT_X] = 0.5F; to[HEAD_X] = -0.75F; to[HEAD_Z] = 0.25F * Mth.sin(age * 0.8F); leg(0, 0.45F, 0.05F, 0.8F); leg(1, 0.25F, -0.05F, 0.55F);
            }
            case DOWN -> {
                // The knees first, then the rest, and it lies as it fell.
                if (since < 7) { to[LIFT] = 6; leg(0, -0.6F, 0.15F, 2.0F); leg(1, -0.4F, -0.1F, 1.9F); arm(0, 0.2F, 0, 0.35F, -0.2F, 0); arm(1, 0.1F, 0, -0.3F, -0.3F, 0); to[HEAD_X] = 0.8F; }
                else { to[LIFT] = 10.2F; to[TILT_X] = 1.5F; to[TILT_Z] = 0.12F; leg(0, 0.1F, 0.25F, 0.35F); leg(1, -0.35F, -0.1F, 0.8F); arm(0, -2.3F, 0, 0.5F, -0.7F, 0); arm(1, 0.25F, 0, -0.75F, -0.5F, 0); to[HEAD_Y] = 0.9F; to[HEAD_X] = -0.15F; }
            }
            case RISE -> { if (since < 40) { to[LIFT] = 9.6F; leg(0, -1.42F, 0.14F, 0.75F); leg(1, -1.5F, -0.12F, 0.95F); to[WAIST_X] = 0.1F; arm(0, 0.5F, 0, 0.3F, -0.1F, 0); arm(1, 0.5F, 0, -0.3F, -0.1F, 0); to[HEAD_X] = 0.35F; }
                // On its feet it looks at its own hands.
                else { float look = Mth.clamp((since - 60) / 20F, 0, 1) * Mth.clamp((130 - since) / 20F, 0, 1); arm(0, -0.75F * look, -0.3F * look, 0.06F, -0.8F * look - 0.1F, 0); arm(1, -0.75F * look, 0.3F * look, -0.06F, -0.8F * look - 0.1F, 0); to[HEAD_X] = 0.55F * look; } }
        }
    }
    /** From the wrists, the elbows, the knees and the crown. The head lolls, the elbows go up first, what is below a thread dangles, and now and then one of them is tugged. */
    private void hung(float t, float ahead, float side, float up, int seed) {
        float slow = Mth.sin(t * 0.045F), other = Mth.sin(t * 0.061F + 2); int beat = Mth.floor(t / 26F); int limb = Math.floorMod(hash(beat * 31 + seed), 5); float tug = Math.floorMod(Mth.floor(t), 26) < 7 ? 1 : 0;
        to[TILT_X] = Mth.clamp(ahead * 2.4F, -0.9F, 0.9F) + 0.1F * slow; to[TILT_Z] = Mth.clamp(-side * 2.4F, -0.8F, 0.8F) + 0.07F * other; to[TILT_Y] = 0.22F * slow; to[LIFT] = -Mth.clamp(up * 3, -3, 3);
        to[WAIST_X] = 0.12F; to[CHEST_X] = 0.18F; to[CHEST_Z] = 0.1F * other; to[HEAD_X] = 0.62F - (limb == 4 ? tug * 0.9F : 0); to[HEAD_Z] = 0.42F * (slow > 0 ? 1 : -1); to[HEAD_Y] = 0.3F * other;
        float right = 0.5F + 0.5F * slow, left = 1 - right;
        arm(0, -0.25F, 0, 1.42F + 0.3F * right + (limb == 0 ? tug * 0.6F : 0), 0, Mth.lerp(right, -1.35F, 0.75F) + (limb == 0 ? tug * 1.2F : 0)); arm(1, -0.25F, 0, -1.42F - 0.3F * left - (limb == 1 ? tug * 0.6F : 0), 0, -Mth.lerp(left, -1.35F, 0.75F) - (limb == 1 ? tug * 1.2F : 0));
        leg(0, -0.42F - 0.35F * left - (limb == 2 ? tug * 0.8F : 0), 0.1F, 0.75F + 0.4F * left + (limb == 2 ? tug * 0.7F : 0)); leg(1, -0.3F - 0.35F * right - (limb == 3 ? tug * 0.8F : 0), -0.1F, 0.6F + 0.4F * right + (limb == 3 ? tug * 0.7F : 0));
    }
    static int hash(int n) { int h = n * 0x27d4eb2d; h ^= h >>> 15; h *= 0x2c1b3c6d; return h ^ h >>> 12; }
}
