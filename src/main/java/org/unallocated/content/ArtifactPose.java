package org.unallocated.content;

import net.minecraft.util.Mth;

/**
 * How an artifact holds itself. While it repeats what a player did it moves exactly as a player does in the game: stiff legs, one arm that swings. Now and
 * then, for a moment, it does something no player can. Once threads carry it every joint is a weight on a spring, and when they are cut nothing holds it. Angles in radians, lifts in model pixels; the figure looks towards -z and y grows downwards.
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
    public void tick(Act act, int since, float stride, float pace, float ahead, float side, float up, int seed, int age, boolean whole) {
        System.arraycopy(now, 0, before, 0, JOINTS); java.util.Arrays.fill(to, 0); aim(act, since, stride, pace, ahead, side, up, seed, age);
        float pull = switch (act) { case HUNG -> 0.10F; case REACH -> 0.22F; case DOWN -> 0.16F; case RISE -> 0.06F; default -> 0.35F; };
        float drag = switch (act) { case HUNG -> 0.86F; case REACH -> 0.72F; case DOWN -> 0.62F; case RISE -> 0.6F; default -> 0.5F; };
        if (act.ordinal() < Act.STARE.ordinal()) { if (!whole) wrong(seed, age); for (int i = 0; i < JOINTS; i++) { now[i] = to[i]; speed[i] = 0; if (fresh) before[i] = to[i]; } fresh = false; return; }
        for (int i = 0; i < JOINTS; i++) { speed[i] = (speed[i] + (to[i] - now[i]) * pull) * drag; now[i] += speed[i]; if (fresh) { now[i] = before[i] = to[i]; speed[i] = 0; } }
        fresh = false;
    }
    public void at(float partial, float[] out) { for (int i = 0; i < JOINTS; i++) out[i] = Mth.lerp(partial, before[i], now[i]); }

    private void arm(int hand, float x, float y, float z, float elbow, float sideways) { int i = ARM + 4 * hand; to[i] = x; to[i + 1] = y; to[i + 2] = z; to[i + 3] = elbow; to[LEG + 4 * hand + ELBOW_Z] = sideways; }
    private void leg(int foot, float x, float z, float knee) { int i = LEG + 4 * foot; to[i] = x; to[i + 1] = z; to[i + 2] = knee; }
    /** Seldom, and for less than a second: a head on one side, or looking where no neck goes. */
    private void wrong(int seed, int age) {
        int beat = Math.floorMod(age + seed * 53, 260), which = Math.floorMod(hash((age + seed * 53) / 260 + seed), 3); if (beat > 15) return;
        if (which == 0) to[HEAD_Z] = 0.75F; else if (which == 1) { to[HEAD_Z] = -0.55F; to[HEAD_Y] = 1.9F; } else to[HEAD_X] = -1.1F;
    }
    private void crouch() { to[LIFT] = 2.2F; to[WAIST_X] = 0.5F; leg(0, 0, 0, 0); leg(1, 0, 0, 0); arm(0, 0.4F, 0, 0, 0, 0); arm(1, 0.4F, 0, 0, 0, 0); }
    private void walk(float stride, float pace) {
        float s = stride * Mth.PI, swing = Mth.clamp(pace * 4, 0, 1);
        for (int i = 0; i < 2; i++) { float p = s + i * Mth.PI; leg(i, Mth.cos(p) * 1.4F * swing, 0, 0); arm(i, -Mth.cos(p) * swing, 0, 0, 0, 0); }
    }
    /** The blow of an arm, as the game draws it, over whatever the body is doing. @param t from 0 to 1 */
    private void swing(float t, float look) {
        float f = 1 - t; f = 1 - f * f * f * f; float down = Mth.sin(f * Mth.PI), turn = Mth.sin(Mth.sqrt(t) * Mth.TWO_PI) * 0.2F; to[CHEST_Y] = turn;
        to[ARM + SHOULDER_X] -= down * 1.2F + Mth.sin(t * Mth.PI) * -(look - 0.7F) * 0.75F; to[ARM + SHOULDER_Y] += turn * 2; to[ARM + SHOULDER_Z] -= Mth.sin(t * Mth.PI) * 0.4F;
    }
    private void still(float t) { float sway = Mth.cos(t * 0.09F) * 0.05F + 0.05F, bob = Mth.sin(t * 0.067F) * 0.05F; arm(0, bob, 0, sway, 0, 0); arm(1, -bob, 0, -sway, 0, 0); }
    private void aim(Act act, int since, float stride, float pace, float ahead, float side, float up, int seed, int age) {
        float t = age + seed * 13F, breath = Mth.sin(t * 0.07F) * 0.03F;
        switch (act) {
            case STAND, WRITE -> still(t);
            case STARE -> { arm(0, 0, 0, 0.03F, 0, 0); arm(1, 0, 0, -0.03F, 0, 0); to[HEAD_Z] = Mth.clamp(since / 30F, 0, 1) * 0.34F; }
            case WALK -> walk(stride, pace);
            case BUMP -> walk(age / 5F, 0.2F);
            case DIG, CHOP -> { still(t); swing(since % 6 / 6F, 0.35F); }
            case KNOCK -> { still(t); int c = since % 9; if (c < 6) swing(c / 6F, 0); }
            case SOW -> { int c = since % 12; if (pace > 0.02F) walk(stride, pace); else still(t); if (c < 6) swing(c / 6F, 0.9F); }
            case BUILD -> { still(t); int c = since % 20; if (c < 6) swing(c / 6F, 0.8F); }
            case CROUCH, SIT -> crouch();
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
    public static int mix(int n) { return hash(n); }
    static int hash(int n) { int h = n * 0x27d4eb2d; h ^= h >>> 15; h *= 0x2c1b3c6d; return h ^ h >>> 12; }
}
