package org.unallocated.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;

/**
 * The geometry of the mine of the four, shared by the authoring code and the story. One natural gallery goes down into the
 * mountain and ends in a stretch that repeats: {@link #COPIES} identical copies, {@link #PERIOD} blocks apart, whose
 * bends hide each end from the other. Walking from the third copy puts you back in the second, at the same spot, so the
 * mine never ends and nothing on screen changes.
 */
public final class MineShape {
    public static final int PERIOD = 40, COPIES = 4, START_X = 112, START_Y = 70, START_Z = 866;
    /** Past this x (in the middle of the third copy) a walker goes back one period. */
    public static final double WRAP_X = START_X + 2.5 * PERIOD;
    public static final int SHAFT_DEPTH = 30;
    /** From the mouth, at the foot of the mountain, to the repeating stretch: x, y above the floor, z, radius. */
    private static final double[][] WAY = {
        {58, 0, 814, 2.6}, {64, -1.5, 814, 2.6}, {76, -7, 818, 2.8}, {86, -11, 827, 3.2}, {90, -15, 838, 3.0}, {84, -19, 848, 4.6},
        {80, -23, 858, 3.0}, {86, -27, 867, 2.7}, {97, -29, 869, 3.6}, {106, -32, 864, 2.6}};

    /** One point of the gallery: feet height {@code y} (may be fractional) and half-width {@code r}. */
    public record Sample(double x, double y, double z, double r) {}

    private final List<Sample> samples = new ArrayList<>();
    private final Map<Long, List<Sample>> cells = new HashMap<>();

    /** @param mouthY ground height (feet) at the mouth */
    public MineShape(double mouthY) {
        List<double[]> points = new ArrayList<>();
        double drop = (START_Y - mouthY) / WAY[WAY.length - 1][1];
        for (double[] p : WAY) points.add(new double[] {p[0], mouthY + p[1] * drop, p[2], p[3]});
        points.add(new double[] {START_X, START_Y, START_Z, 2.5});
        points.add(new double[] {START_X + 5, START_Y, START_Z + offset(5), 2.5});
        for (int i = 0; i + 2 < points.size(); i++) {
            double[] a = points.get(Math.max(0, i - 1)), b = points.get(i), c = points.get(i + 1), d = points.get(i + 2);
            int steps = (int) Math.ceil(Math.hypot(c[0] - b[0], c[2] - b[2]) * 2);
            for (int s = 0; s < steps; s++) {
                double t = s / (double) steps; double[] v = new double[4];
                for (int k = 0; k < 4; k++) v[k] = k == 1 ? b[1] + (c[1] - b[1]) * t : spline(a[k], b[k], c[k], d[k], t);
                samples.add(new Sample(v[0], v[1], v[2], v[3]));
            }
        }
        for (int i = 0; i < PERIOD * COPIES * 2; i++) {
            double u = i / 2.0;
            samples.add(new Sample(START_X + u, START_Y, START_Z + offset(u), 2.5 + 0.35 * Math.sin(4 * Math.PI * u / PERIOD)));
        }
        for (Sample s : samples) cells.computeIfAbsent(key((int) Math.floor(s.x) >> 3, (int) Math.floor(s.z) >> 3), k -> new ArrayList<>()).add(s);
    }

    /** Sideways displacement of the repeating stretch at distance {@code u} from its start. */
    public static double offset(double u) { return 7 * Math.sin(2 * Math.PI * u / PERIOD); }
    /** The middle of the repeating stretch, so many blocks from its start. */
    public static BlockPos along(double u) { return BlockPos.containing(START_X + u, START_Y, START_Z + offset(u)); }
    /** How far into each copy lies the overturned cart, the one thing to recognise, and where Kai digs, behind the next bend. */
    public static final double CART = 21.5, KAI = 33.5;
    /** The cart in the copy where it is nearest. */
    public static BlockPos cart(double x) {
        int copy = Math.clamp(Math.round((x - START_X - CART) / PERIOD), 0, COPIES - 1);
        return new BlockPos(START_X + copy * PERIOD + (int) CART, START_Y, (int) Math.floor(START_Z + offset(CART)) + 2);
    }
    /** Where Kai stands in a copy: against the rock on the inner side of the bend. */
    public static BlockPos kai(int copy) { return new BlockPos(START_X + copy * PERIOD + (int) KAI, START_Y, (int) Math.floor(START_Z + offset(KAI)) - 1); }
    private static double spline(double a, double b, double c, double d, double t) {
        return 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
    }
    private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }

    public List<Sample> samples() { return samples; }

    /** The closest point of the gallery to a column, or null when it is more than eight blocks away. */
    public Sample nearest(double x, double y, double z) {
        Sample best = null; double bestD = 1e9;
        int cx = (int) Math.floor(x) >> 3, cz = (int) Math.floor(z) >> 3;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (Sample s : cells.getOrDefault(key(cx + i, cz + j), List.of())) {
            double dy = (y - s.y) * 0.6, d = (x - s.x) * (x - s.x) + (z - s.z) * (z - s.z) + dy * dy;
            if (d < bestD) { bestD = d; best = s; }
        }
        return best;
    }

    /** The x that decides this block's texture: equal in every copy of the repeating stretch. */
    public static int canonical(int x) { return x < START_X ? x : START_X + Math.floorMod(x - START_X, PERIOD); }
}
