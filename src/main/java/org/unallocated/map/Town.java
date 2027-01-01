package org.unallocated.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.unallocated.route.Books;

/** The server four friends built and left: a square, their houses, an arena, farms, two towers, all as they left it. */
final class Town {
    static final int PLAZA_X = -50, PLAZA_Z = 800, PLAZA_R = 21;
    /**
     * The only road that is still lit. From the plaza gate straight to Noor's door, so the house closes the view from the
     * first step; then round the house to the mine, and a path from the back of her house that joins it.
     */
    static final double[][][] LANTERN_ROADS = {{{-32, 800.5}, {-18, 800.5}, {-4, 800.5}, {10, 800.5}, {23, 800.5}},
        {{14, 801.5}, {19, 808}, {28, 812}, {38, 815}, {47, 815.5}, {58, 814}}, {{33, 800.5}, {39, 802}, {45, 808}, {48, 815}}};
    static final int NOOR_X = 24, NOOR_Z = 795, NOOR_W = 11, NOOR_D = 9;
    /** Every point of the lantern road, two to a block. */
    static List<double[]> lanternRoad() { List<double[]> all = new ArrayList<>(); for (double[][] part : LANTERN_ROADS) all.addAll(trace(part)); return all; }
    private static final int FOUNTAIN_Z = 792;
    /** The cabin Noor made for the four, far into the woods to the north-west, and the path to it, which goes on from where the street of the clock ends. */
    static final int CABIN_X = -135, CABIN_Z = 715, ARENA_X = -92, ARENA_Z = 836;
    private static final double[][] CABIN_PATH = {{-112, 760}, {-119, 745}, {-127, 733}, {-131.5, 724}}, ARENA_PATH = {{-62, 814}, {-66, 824}, {-69, 832}, {-71, 836}};
    /** Each goes somewhere: to the three houses, to the fields between the pens and the crops, to the far woods, and round to Noor's from behind. */
    private static final double[][][] STREETS = {
        {{-50, 781}, {-46, 766}, {-34, 752}, {-29, 743}}, {{-50, 819}, {-52, 834}, {-42, 846}, {-26, 847.5}, {2, 847.5}},
        {{-69, 797}, {-86, 790}, {-104, 778}, {-112, 760}}, {{-34, 752}, {-14, 756}, {4, 764}, {13, 776}, {15, 795}}};
    /** Whose houses stand along the streets, besides Noor's. The last one is the player's: its sign gets their name when they join. */
    private static final String[] OWNERS = {"Kai", "Zuri", ""};
    record Palette(Block wall, Block post, Block floor, Block roof, Block roofSlab, Block fence, Block door) {}
    private static final Palette[] PALETTES = {
        new Palette(Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.OAK_FENCE, Blocks.OAK_DOOR),
        new Palette(Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE), Blocks.DARK_OAK_LOG, Blocks.OAK_PLANKS, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_DOOR),
        new Palette(Blocks.COBBLESTONE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_DOOR),
        new Palette(Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.BIRCH_PLANKS, Blocks.COBBLED_DEEPSLATE_STAIRS, Blocks.COBBLED_DEEPSLATE_SLAB, Blocks.BIRCH_FENCE, Blocks.BIRCH_DOOR),
        new Palette(Blocks.BIRCH_PLANKS, Blocks.SPRUCE_LOG, Blocks.OAK_PLANKS, Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.OAK_FENCE, Blocks.SPRUCE_DOOR),
        new Palette(Blocks.STONE_BRICKS, Blocks.OAK_LOG, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.SPRUCE_FENCE, Blocks.OAK_DOOR)};

    private static final Palette NOOR_PALETTE = new Palette(Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE), Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS,
        Blocks.CUT_COPPER_STAIRS.waxed().oxidized(), Blocks.CUT_COPPER_SLAB.waxed().oxidized(), Blocks.SPRUCE_FENCE, Blocks.SPRUCE_DOOR);

    private final Site site; final Map<String, BlockPos> places; private final Lived lived;
    private final List<House> houses = new ArrayList<>();
    private record Cell(double h, double d) {}

    Town(Site site, Map<String, BlockPos> places) { this.site = site; this.places = places; lived = new Lived(site, this); }

    void build() {
        plazaGround();
        double plaza = plazaHeight(PLAZA_X + PLAZA_R, PLAZA_Z);
        // Noor's house stands at the end of the lantern road, with its door on it, and no other house looks like it.
        House noor = new House(NOOR_X, NOOR_Z, NOOR_W, NOOR_D, Direction.WEST, NOOR_PALETTE, "Noor", 1, 0);
        noor.ground(); houses.add(noor); site.take(noor.x(NOOR_W, 4), noor.z(NOOR_W, 4));
        road(LANTERN_ROADS[0], 2.1, true, Double.NaN, noor.base); double join = road(LANTERN_ROADS[1], 2.1, true, Double.NaN, Double.NaN).applyAsDouble(LANTERN_ROADS[2][3]); road(LANTERN_ROADS[2], 2.1, true, noor.base, join);
        for (double[][] street : STREETS) road(street, 1.6, false, Double.NaN, Double.NaN);
        House cabin = new House(CABIN_X, CABIN_Z, 7, 7, Direction.SOUTH, PALETTES[2], "cabin", 1, 0); cabin.ground(); houses.add(cabin); road(CABIN_PATH, 1.1, false, Double.NaN, cabin.base);
        arena(ARENA_X, ARENA_Z); road(ARENA_PATH, 1.4, false, Double.NaN, Double.NaN); farms(-22, 852); farms(-8, 852); lived.pens();
        int owner = 0;
        for (int s = 0; s < STREETS.length; s++) owner = claims(STREETS[s], owner);
        org.unallocated.UnallocatedMod.LOGGER.info("UNALLOCATED map relaxed={}", site.relax(-122, 57, 724, 896));
        // Every column is in place; now everything that stands on them.
        for (House house : houses) house.raise();
        noor.furnishNoor();
        cabin.furnishCabin();
        for (House house : houses) lived.house(house);
        // The town has more sky than the woods around it, and nothing grows against its roads.
        for (int x = -118; x <= 62; x++) for (int z = 728; z <= 892; z++) {
            boolean beside = false; for (int i = -4; i <= 4 && !beside; i += 2) for (int j = -4; j <= 4 && !beside; j += 2) beside = !site.free(x + i, z + j);
            if (beside || Site.hash(x >> 2, 3, z >> 2) < 0.55) site.thin(x, z);
        }
        // No trunk between a lantern and the next, nor between the gate and Noor's door.
        for (double[] p : lanternRoad()) for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) if (Math.hypot(x, z) <= 10) site.thin((int) Math.floor(p[0]) + x, (int) Math.floor(p[1]) + z);
        plazaBuildings();
        lived.square();
        tower(-68, 782, 13, "tower.clock"); tower(-30, 820, 11, "tower.watch");
        places.put("plaza", new BlockPos(PLAZA_X, (int) Math.round(plaza) + 1, PLAZA_Z));
        places.put("spawn", feet(-60, 800)); places.put("plaza.gate", feet(-32, 800));
        places.put("noor.house", feet(21, 800)); places.put("noor.back", feet(35, 800));
        places.put("self", feet(-4, 800)); places.put("self.road", feet(14, 800));
        // Where the three who are missing are found, in the damaged copy, on the way back from the mine.
        places.put("kai.spot", feet(24, 816)); places.put("zuri.spot", feet(8, 794)); places.put("noor.spot", feet(35, 803));
        places.put("stranger.spot", feet(-15, 793));
        int n = 0; for (House house : houses) if (house != noor && house != cabin && house.wear < 3) {
            places.put("bed." + n++, new BlockPos(house.x(house.w - 2, house.d - 3), house.base + 1, house.z(house.w - 2, house.d - 3)));
        }
        org.unallocated.UnallocatedMod.LOGGER.info("UNALLOCATED map houses={}", houses.size());
    }
    /** Feet position on whatever stands on a column now. */
    BlockPos feet(int x, int z) {
        int y = site.ground(x, z) + 8;
        while (site.get(x, y, z).getCollisionShape(site.level, new BlockPos(x, y, z)).isEmpty()) y--;
        return new BlockPos(x, y + 1, z);
    }

    // ------------------------------------------------------------------ what a newcomer needs, proved on the finished map
    /** How far to each side of the lantern road nobody may meet a bank or a hole, and how far off its lights must be seen. */
    private static final int CORRIDOR = 14; private static final double SIGHT = 26;
    static void check(ServerLevel level, Map<String, BlockPos> places, List<String> missing) {
        List<double[]> road = lanternRoad(); Map<Long, Integer> land = new HashMap<>();
        for (int x = PLAZA_X; x <= 56; x++) for (int z = 770; z <= 845; z++) {
            int px = x, pz = z; if (road.stream().noneMatch(p -> Math.hypot(px + 0.5 - p[0], pz + 0.5 - p[1]) <= CORRIDOR)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1; BlockState top = level.getBlockState(new BlockPos(x, y, z));
            if (top.is(BlockTags.DIRT) || top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.COARSE_DIRT) || top.is(Blocks.STONE) || top.is(Blocks.GRAVEL) || top.is(Blocks.SMOOTH_SANDSTONE) || top.is(Blocks.CUT_SANDSTONE) || top.is(Blocks.SANDSTONE)) land.put(Site.key(x, z), y);
            else if (top.is(Blocks.SMOOTH_SANDSTONE_SLAB)) land.put(Site.key(x, z), y - 1);
        }
        List<String> banks = new ArrayList<>();
        for (var e : land.entrySet()) {
            int x = (int) (e.getKey() >> 32), z = e.getKey().intValue(); Integer east = land.get(Site.key(x + 1, z)), south = land.get(Site.key(x, z + 1));
            if (east != null && Math.abs(east - e.getValue()) > 1 || south != null && Math.abs(south - e.getValue()) > 1) banks.add(x + " " + e.getValue() + " " + z);
        }
        if (!banks.isEmpty()) missing.add("banks two high beside the lantern road at " + banks.size() + " spots: " + banks.subList(0, Math.min(40, banks.size())));
        // From where the player appears and from every step of the avenue, Noor's door.
        BlockPos house = places.get("noor.house"), spawn = places.get("spawn"); Vec3 door = new Vec3(NOOR_X - 0.01, house.getY() + 1.6, 800.5);
        for (int x = spawn.getX(); x < NOOR_X - 1; x++) { Vec3 eye = eye(level, x + 0.5, 800.5, house.getY()); if (!sees(level, eye, door)) missing.add("Noor's door is not in sight from " + BlockPos.containing(eye).toShortString()); }
        // On the way to the mine there is always a lantern further on, or the frame of its mouth.
        for (int part = 1; part < LANTERN_ROADS.length; part++) {
            List<double[]> way = trace(LANTERN_ROADS[part]); double[] end = LANTERN_ROADS[1][LANTERN_ROADS[1].length - 1]; List<BlockPos> lights = new ArrayList<>();
            for (BlockPos p : BlockPos.betweenClosed(12, house.getY() - 6, 794, 62, house.getY() + 16, 826)) if (level.getBlockState(p).is(Blocks.LANTERN) || level.getBlockState(p).is(Blocks.WALL_TORCH)) lights.add(p.immutable());
            for (int i = 0; i + 6 < way.size(); i++) {
                double[] p = way.get(i); Vec3 eye = eye(level, p[0], p[1], house.getY()); double left = Math.hypot(end[0] - p[0], end[1] - p[1]);
                if (left > 6 && lights.stream().noneMatch(l -> Math.hypot(end[0] - l.getX(), end[1] - l.getZ()) < left - 3 && eye.distanceTo(Vec3.atCenterOf(l)) < SIGHT && sees(level, eye, Vec3.atCenterOf(l)))) missing.add("no lantern ahead from " + BlockPos.containing(eye).toShortString());
            }
        }
    }
    private static Vec3 eye(ServerLevel level, double x, double z, int near) {
        int y = near + 12; BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos((int) Math.floor(x), y, (int) Math.floor(z));
        while (y > near - 12) { BlockState s = level.getBlockState(p.setY(y)); if (s.is(Blocks.SMOOTH_SANDSTONE_SLAB)) return new Vec3(x, y + 2.12, z); if (s.isSolidRender() && !s.is(BlockTags.PLANKS) && !s.is(BlockTags.LOGS)) break; y--; }
        return new Vec3(x, y + 2.62, z);
    }
    private static boolean sees(ServerLevel level, Vec3 eye, Vec3 what) {
        var hit = level.clip(new ClipContext(eye, what, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(BlockPos.containing(what));
    }

    // ------------------------------------------------------------------ ground
    private double plazaHeight(int x, int z) { return site.soft(x, z, 10); }
    private void plazaGround() {
        for (int x = PLAZA_X - PLAZA_R - 9; x <= PLAZA_X + PLAZA_R + 9; x++) for (int z = PLAZA_Z - PLAZA_R - 9; z <= PLAZA_Z + PLAZA_R + 9; z++) {
            double d = Math.hypot(x - PLAZA_X, z - PLAZA_Z) + (Site.noise(x, 0, z, 6) - 0.5) * 3;
            if (d > PLAZA_R + 8) continue;
            double h = plazaHeight(x, z);
            if (d > PLAZA_R) { site.shoulder(x, z, h, (d - PLAZA_R) / 8); continue; }
            site.take(x, z);
            double ring = Math.hypot(x - PLAZA_X, z - PLAZA_Z);
            // The lantern road begins under the feet of whoever arrives.
            Block top = x > -64 && Math.abs(z - 800) <= 2 ? paving(x, z) : d > PLAZA_R - 2 ? Site.pick(x, 1, z, Blocks.COBBLESTONE, Blocks.GRAVEL, Blocks.GRASS_BLOCK, Blocks.MOSSY_COBBLESTONE)
                : (int) ring % 7 == 0 ? Site.pick(x, 2, z, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.ANDESITE)
                : Site.pick(x, 3, z, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.COBBLESTONE);
            site.column(x, z, h, top, x > -64 && Math.abs(z - 800) <= 2 ? Blocks.SMOOTH_SANDSTONE_SLAB : Blocks.STONE_BRICK_SLAB);
        }
    }
    /** Pale stone that only the lantern road has. */
    private static Block paving(int x, int z) { return Site.pick(x, 5, z, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.GRAVEL); }

    static List<double[]> trace(double[][] points) {
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i + 1 < points.length; i++) {
            double[] a = points[Math.max(0, i - 1)], b = points[i], c = points[i + 1], d = points[Math.min(points.length - 1, i + 2)];
            int n = (int) Math.ceil(Math.hypot(c[0] - b[0], c[1] - b[1]) * 2);
            for (int s = 0; s < n; s++) {
                double t = s / (double) n; double[] p = new double[2];
                for (int k = 0; k < 2; k++) p[k] = 0.5 * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t * t * t);
                out.add(p);
            }
        }
        return out;
    }

    /** @param start @param end the height of what the road leaves from and arrives at, or NaN where it follows the land. Returns its height near a point. */
    private java.util.function.ToDoubleFunction<double[]> road(double[][] points, double half, boolean lanterns, double start, double end) {
        List<double[]> line = trace(points); double[] raw = new double[line.size()], h = new double[line.size()];
        for (int i = 0; i < raw.length; i++) raw[i] = site.soft(line.get(i)[0], line.get(i)[1], 4);
        for (int i = 0; i < raw.length; i++) {
            double sum = 0; int n = 0;
            for (int j = Math.max(0, i - 12); j <= Math.min(raw.length - 1, i + 12); j++) { sum += raw[j]; n++; }
            h[i] = sum / n;
        }
        for (int i = 0; i < raw.length; i++) {
            double first = Math.clamp((i - 3) / 26.0, 0, 1), last = Math.clamp((raw.length - 4 - i) / 26.0, 0, 1);
            if (!Double.isNaN(start)) h[i] = start + (h[i] - start) * first; if (!Double.isNaN(end)) h[i] = end + (h[i] - end) * last;
        }
        Map<Long, Cell> cells = new HashMap<>();
        for (int i = 0; i < raw.length; i++) {
            int cx = (int) Math.floor(line.get(i)[0]), cz = (int) Math.floor(line.get(i)[1]);
            for (int x = cx - 8; x <= cx + 8; x++) for (int z = cz - 8; z <= cz + 8; z++) {
                double d = Math.hypot(x + 0.5 - line.get(i)[0], z + 0.5 - line.get(i)[1]); Cell old = cells.get(Site.key(x, z));
                if (d < 7.5 && (old == null || d < old.d)) cells.put(Site.key(x, z), new Cell(h[i], d));
            }
        }
        for (var e : cells.entrySet()) {
            int x = (int) (e.getKey() >> 32), z = e.getKey().intValue(); Cell c = e.getValue();
            if (!site.free(x, z) || c.d > half + (Site.noise(x, 0, z, 3) - 0.5) * 1.3) continue;
            site.take(x, z);
            site.column(x, z, c.h, lanterns ? paving(x, z) : Site.pick(x, 5, z, Blocks.DIRT_PATH, Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.DIRT_PATH, Blocks.COBBLESTONE), lanterns ? Blocks.SMOOTH_SANDSTONE_SLAB : Blocks.COBBLESTONE_SLAB);
        }
        for (var e : cells.entrySet()) {
            int x = (int) (e.getKey() >> 32), z = e.getKey().intValue(); Cell c = e.getValue();
            if (c.d > half) site.shoulder(x, z, c.h, (c.d - half) / (7.5 - half));
        }
        int gap = lanterns ? 18 : 34;
        // Lanterns stand in pairs, like an avenue. In every other street the lamps went out long ago: a post, and nothing on it.
        for (int i = 8; i + 2 < raw.length; i += gap) for (int side = -1; side <= 1; side += 2) {
            if (!lanterns && side != ((i / gap) % 2 == 0 ? 1 : -1)) continue;
            double[] p = line.get(i), q = line.get(i + 2); double len = Math.hypot(q[0] - p[0], q[1] - p[1]);
            int x = (int) Math.floor(p[0] - (q[1] - p[1]) / len * side * (half + 1.6)), z = (int) Math.floor(p[1] + (q[0] - p[0]) / len * side * (half + 1.6));
            if (!site.free(x, z)) continue;
            site.take(x, z); int y = (int) Math.floor(h[i] + 0.25);
            site.column(x, z, h[i], Blocks.COBBLESTONE, null);
            site.set(x, y + 1, z, Blocks.COBBLESTONE_WALL); site.set(x, y + 2, z, Blocks.OAK_FENCE); site.set(x, y + 3, z, Blocks.OAK_FENCE);
            site.set(x, y + 4, z, lanterns ? Blocks.LANTERN.defaultBlockState() : glow());
        }
        return at -> { int best = 0; for (int i = 1; i < h.length; i++) if (Math.hypot(line.get(i)[0] - at[0], line.get(i)[1] - at[1]) < Math.hypot(line.get(best)[0] - at[0], line.get(best)[1] - at[1])) best = i; return h[best]; };
    }

    /** Enough light to see the ground by, from nowhere: only the lantern road may look lit. */
    private static BlockState glow() { return Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL, 9); }

    // ------------------------------------------------------------------ houses
    private int claims(double[][] street, int owner) {
        List<double[]> line = trace(street);
        for (int i = 22; i + 4 < line.size(); i += 6) for (int side = -1; side <= 1; side += 2) {
            double[] p = line.get(i), q = line.get(i + 3); double dx = q[0] - p[0], dz = q[1] - p[1], len = Math.hypot(dx, dz);
            double nx = -dz / len * side, nz = dx / len * side;
            int seed = (int) (Site.hash((int) p[0], side, (int) p[1]) * 1e6);
            int w = 7 + seed % 5, d = 7 + seed / 7 % 4;
            Direction front = Math.abs(nx) > Math.abs(nz) ? (nx > 0 ? Direction.WEST : Direction.EAST) : (nz > 0 ? Direction.NORTH : Direction.SOUTH);
            double away = 5 + d / 2.0 + seed % 3; int cx = (int) Math.floor(p[0] + nx * away), cz = (int) Math.floor(p[1] + nz * away);
            boolean across = front.getAxis() == Direction.Axis.Z; int sx = across ? w : d, sz = across ? d : w;
            House house = new House(cx - sx / 2, cz - sz / 2, w, d, front, PALETTES[seed / 11 % PALETTES.length], OWNERS[owner % OWNERS.length], seed / 13 % 3 == 0 ? 2 : 1, 0);
            if (owner >= OWNERS.length || !house.fits()) continue;
            house.ground(); houses.add(house); owner++;
        }
        return owner;
    }

    /** A gabled house seen from its door: {@code u} runs along the front, {@code v} goes inwards. */
    final class House {
        final int x0, z0, w, d, floors, wear, base; final Direction front, back, along; final Palette p; final String owner;
        House(int x0, int z0, int w, int d, Direction front, Palette p, String owner, int floors, int wear) {
            this.x0 = x0; this.z0 = z0; this.w = w; this.d = d; this.front = front; this.p = p; this.owner = owner; this.floors = floors; this.wear = wear;
            back = front.getOpposite(); along = front.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
            double sum = 0; for (int u = 0; u < w; u++) for (int v = 0; v < d; v++) sum += site.ground(x(u, v), z(u, v));
            base = (int) Math.round(sum / (w * d));
        }
        int x(int u, int v) { return front.getAxis() == Direction.Axis.Z ? x0 + u : front == Direction.WEST ? x0 + v : x0 + d - 1 - v; }
        int z(int u, int v) { return front.getAxis() == Direction.Axis.X ? z0 + u : front == Direction.NORTH ? z0 + v : z0 + d - 1 - v; }
        boolean fits() {
            int low = 999, high = -999;
            for (int u = -3; u < w + 3; u++) for (int v = -3; v < d + 3; v++) {
                if (!site.free(x(u, v), z(u, v))) return false;
                int g = site.ground(x(u, v), z(u, v)); low = Math.min(low, g); high = Math.max(high, g);
            }
            return high - low <= 6 && low > 64;
        }
        void ground() {
            for (int u = 0; u < w; u++) for (int v = 0; v < d; v++) {
                int x = x(u, v), z = z(u, v); site.take(x, z); int natural = site.ground(x, z);
                site.column(x, z, base, p.floor, null);
                if (u == 0 || v == 0 || u == w - 1 || v == d - 1) for (int y = Math.min(natural, base) - 1; y < base; y++) site.set(x, y, z, Site.pick(x, y, z, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE));
            }
            for (int u = -6; u < w + 6; u++) for (int v = -6; v < d + 6; v++) {
                double out = Math.hypot(Math.max(0, Math.max(-u, u - w + 1)), Math.max(0, Math.max(-v, v - d + 1)));
                if (out > 0 && out < 6) site.shoulder(x(u, v), z(u, v), base, (out - 1) / 5);
            }
        }
        void put(int u, int y, int v, Block block) { put(u, y, v, block.defaultBlockState()); }
        void put(int u, int y, int v, BlockState state) { site.set(x(u, v), base + y, z(u, v), state); }
        private boolean lost(int u, int y, int v) { return wear >= 3 && y > 1 && Site.noise(x(u, v), base + y, z(u, v), 3.2) > (wear == 4 ? 0.60 : 0.70); }
        void raise() {
            int top = 4 * floors, door = w / 2;
            for (int y = 1; y <= top; y++) for (int u = 0; u < w; u++) for (int v = 0; v < d; v++) {
                boolean edge = u == 0 || v == 0 || u == w - 1 || v == d - 1, corner = (u == 0 || u == w - 1) && (v == 0 || v == d - 1);
                if (!edge) { put(u, y, v, y == 4 && floors == 2 ? p.floor : Blocks.AIR); continue; }
                if (lost(u, y, v)) { put(u, y, v, Blocks.AIR); continue; }
                boolean window = !corner && (y % 4 == 2 || y % 4 == 3 && w > 9) && ((v == 0 || v == d - 1) ? u % 3 == 1 && Math.abs(u - door) > 1 : v % 3 == 2 && v < d - 1);
                put(u, y, v, corner ? p.post : y % 4 == 0 && !corner ? p.post == Blocks.STONE_BRICKS ? p.wall : horizontal(p.post, v == 0 || v == d - 1 ? along : front) : window ? Blocks.GLASS_PANE.defaultBlockState().getBlock() : p.wall);
            }
            for (int i = 0; i <= (d + 1) / 2; i++) for (int u = -1; u <= w; u++) {
                int near = i - 1, far = d - i;
                if (near > far) break;
                if (near == far) { if (!lost(u, top + 1 + i, near)) put(u, top + 1 + i, near, p.roofSlab); continue; }
                BlockState up = p.roof.defaultBlockState();
                if (!lost(u, top + 1 + i, near)) put(u, top + 1 + i, near, up.setValue(BlockStateProperties.HORIZONTAL_FACING, back));
                if (!lost(u, top + 1 + i, far)) put(u, top + 1 + i, far, up.setValue(BlockStateProperties.HORIZONTAL_FACING, front));
                if (u == 0 || u == w - 1) for (int v = near + 1; v < far; v++) if (!lost(u, top + 1 + i, v)) put(u, top + 1 + i, v, p.wall);
            }
            put(door, 1, 0, Blocks.AIR); put(door, 2, 0, Blocks.AIR);
            if (wear < 3) for (int k = 0; k < 2; k++) put(door, 1 + k, 0, p.door.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, back)
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, k == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER));
            if (floors == 2) {
                // Real stairs along one wall, in sight from the door and walked down as easily as up. A ladder through a
                // hole in the corner was not found again from above, and whoever had climbed it stayed upstairs.
                for (int k = 0; k < 4; k++) {
                    int v = 2 + k;
                    for (int y = 1; y <= k; y++) put(1, y, v, p.floor);
                    put(1, k + 1, v, p.roof.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, back));
                    for (int y = k + 2; y <= 6; y++) put(1, y, v, Blocks.AIR);
                }
                put(3, 5, 2, Blocks.CRAFTING_TABLE); put(w - 2, 7, d / 2, Blocks.AIR);
            }
            bed(w - 2, d - 3, wear >= 3 ? Blocks.BED.pick(DyeColor.BROWN) : Site.hash(x0, 7, z0) > 0.5 ? Blocks.BED.pick(DyeColor.LIGHT_BLUE) : Blocks.BED.pick(DyeColor.LIME));
            if (floors == 1) { put(1, 1, 1, Blocks.FURNACE); put(2, 1, 1, Blocks.CRAFTING_TABLE); } // the foot of the stairs stays clear
            if (wear < 3) { put(door, 3, d - 2, Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front)); put(w - 2, 1, 1, Blocks.BARREL); }
            else for (int k = 0; k < 4; k++) { int u = 1 + (int) (Site.hash(k, x0, z0) * (w - 2)), v = 1 + (int) (Site.hash(z0, k, x0) * (d - 2)); put(u, 1, v, k % 2 == 0 ? Blocks.COBWEB : p.roofSlab); }
            if (owner.equals("Noor") || owner.equals("cabin")) return;
            if (floors == 1) beam(4, d / 2); // upstairs houses hang it from their floor
            put(door, 3, d / 2, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
            int sx = x(door + 2, -2), sz = z(door + 2, -2);
            if (site.get(sx, feetY(sx, sz), sz).isAir()) {
                BlockPos sign = new BlockPos(sx, feetY(sx, sz), sz);
                site.post(sx, sign.getY(), sz, front, "map.unallocated.claim", owner, "", "");
                if (owner.isEmpty()) places.put("you.sign", sign);
            }
            String who = owner.isEmpty() ? "you" : owner.toLowerCase(java.util.Locale.ROOT);
            BlockPos chest = new BlockPos(x(w - 3, 1), base + 1, z(w - 3, 1));
            places.put("house." + who, new BlockPos(x(door, d / 2), base + 1, z(door, d / 2)));
            places.put("window." + who, new BlockPos(x(-1, 2), base + 1, z(-1, 2)));
            if (floors == 2) kept(new BlockPos(x(w - 2, 2), base + 5, z(w - 2, 2)), back, 3, new ItemStack(Items.COOKIE, 4), 17, new ItemStack(Items.LEATHER_BOOTS), 22, new ItemStack(Items.OAK_SAPLING, 3));
            // Four people, four ways of playing: what they do is in what they keep, how they keep it, and how they write.
            BlockPos crate = new BlockPos(x(w - 2, 2), base + 1, z(w - 2, 2));
            switch (who) {
                case "kai" -> {
                    // He digs, sorts by weight, mends other people's machines, and falls asleep beside them.
                    kept(chest, back, 0, new ItemStack(Items.COBBLESTONE, 64), 1, new ItemStack(Items.COBBLESTONE, 64), 2, new ItemStack(Items.COBBLESTONE, 64), 9, new ItemStack(Items.COAL, 23), 10, new ItemStack(Items.RAW_IRON, 5), 18, new ItemStack(Items.REDSTONE, 31), 19, new ItemStack(Items.REPEATER, 6), 22, renamed(Items.IRON_PICKAXE, "item.unallocated.kai.pickaxe"), 25, new ItemStack(Items.BONE, 9));
                    put(w - 2, 1, 2, Blocks.SMITHING_TABLE); onTable("kai", crate, Books::kai); put(w - 2, 1, 3, Blocks.REDSTONE_BLOCK); put(w - 2, 2, 3, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
                    cellar(); paper(w - 3, "map.unallocated.zuri.here.0", "map.unallocated.zuri.here.1", "map.unallocated.zuri.here.2", "map.unallocated.zuri.here.3");
                }
                case "zuri" -> {
                    // She plays to win, and keeps whatever helps or proves it.
                    kept(chest, back, 2, new ItemStack(Items.ENDER_PEARL, 3), 4, new ItemStack(Items.TNT, 7), 7, new ItemStack(Items.SLIME_BALL, 12), 11, new ItemStack(Items.GOLDEN_APPLE), 15, new ItemStack(Items.ARROW, 41), 16, new ItemStack(Items.ARROW, 64), 24, new ItemStack(Items.BED.pick(DyeColor.LIGHT_BLUE)));
                    put(w - 2, 1, 2, Blocks.FLETCHING_TABLE); put(w - 2, 1, 3, Blocks.TARGET); onTable("zuri", crate, Books::farm); put(door, 1, d - 2, Blocks.GOLD_BLOCK); put(door - 1, 1, d - 2, Blocks.IRON_BLOCK); put(door + 1, 1, d - 2, Blocks.COPPER_BLOCK.weathering().unaffected()); put(door, 2, d - 2, Blocks.CAKE); put(door, 3, d - 2, Blocks.AIR);
                    paper(w - 3, "map.unallocated.zuri.list.0", "map.unallocated.zuri.list.1", "map.unallocated.zuri.list.2", "map.unallocated.zuri.list.3");
                    int hx = x(door - 2, -2), hz = z(door - 2, -2);
                    if (site.get(hx, feetY(hx, hz), hz).isAir()) site.post(hx, feetY(hx, hz), hz, front, "map.unallocated.zuri.0", "map.unallocated.zuri.1", "map.unallocated.zuri.2", "");
                }
                default -> {
                    // Nobody has lived here for a long time, and somebody has kept it for you.
                    ItemStack sword = new ItemStack(Items.IRON_SWORD); sword.setDamageValue(160);
                    kept(chest, back, 6, sword, 12, new ItemStack(Items.BREAD, 3)); table("home", door, Books::home); site.later(() -> site.level.getChunk(crate)); BlockPos map = crate; put(w - 2, 1, 2, tableTop()); onTable("map", map, () -> noorMap());
                }
            }
        }
        /** From the door to whatever street passes in front of it. */
        void path() {
            int door = w / 2; for (int u = door; u <= door + 1; u++) for (int v = -1; v > -13; v--) { int px = x(u, v), pz = z(u, v); if (!site.free(px, pz)) break; BlockPos at = feet(px, pz).below(); BlockState top = site.get(at.getX(), at.getY(), at.getZ()); if (top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.DIRT) || top.is(Blocks.COARSE_DIRT)) { site.set(at.getX(), at.getY(), at.getZ(), Blocks.DIRT_PATH); BlockState on = site.get(px, at.getY() + 1, pz); if (!on.isAir() && !on.isSolid()) site.set(px, at.getY() + 1, pz, Blocks.AIR); } }
        }
        /** A sign on the inside of the front wall, over the chest. */
        private void paper(int u, String... keys) { put(u, 2, 0, p.wall); site.wallSign(x(u, 1), base + 2, z(u, 1), back, keys); }
        /** A ceiling beam from wall to wall, so that nothing hangs from a block in mid air. */
        private void beam(int y, int v) {
            BlockState wood = p.post.defaultBlockState(); if (wood.hasProperty(BlockStateProperties.AXIS)) wood = wood.setValue(BlockStateProperties.AXIS, along.getAxis());
            for (int u = 1; u < w - 1; u++) if (site.get(x(u, v), base + y, z(u, v)).isAir()) put(u, y, v, wood);
        }
        private void table(String id, int door, java.util.function.Supplier<ItemStack> written) {
            put(door, 1, d - 2, tableTop());
            onTable(id, new BlockPos(x(door, d - 2), base + 1, z(door, d - 2)), written);
            put(door, 3, d - 2, Blocks.AIR);
        }
        int feetY(int x, int z) { return feet(x, z).getY(); }
        void bed(int u, int v, Block bed) {
            BlockState state = bed.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, back);
            put(u, 1, v, state.setValue(BlockStateProperties.BED_PART, BedPart.FOOT)); put(u, 1, v + 1, state.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
        }
        void furnishNoor() {
            int m = w / 2;
            put(m, 1, 4, tableTop()); BlockPos at = new BlockPos(x(m, 4), base + 1, z(m, 4)); places.put("noor.diary", at); onTable("diary", at, Books::diary);
            for (int u = m - 1; u <= m + 1; u++) for (int v = 1; v <= 3; v++) put(u, 1, v, Blocks.CARPET.pick(DyeColor.RED));
            // Seen from the plaza: light on both sides of the door and in the windows, her name over it, and a fire nobody tends.
            for (int u : new int[] {m - 3, m - 2, m + 2, m + 3}) for (int y = 2; y <= 3; y++) for (int v : new int[] {0, d - 1}) put(u, y, v, Blocks.GLASS_PANE);
            for (int v : new int[] {-1, d}) for (int side = -1; side <= 1; side += 2) put(m + side, 4, v, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
            beam(4, 4);
            for (int u = 2; u < w; u += w - 5) put(u, 3, 4, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
            for (int y = -2; y <= 11; y++) put(w, y, 4, Site.pick(w, y, 4, Blocks.BRICKS, Blocks.BRICKS, Blocks.GRANITE));
            put(w, 12, 4, Blocks.HAY_BLOCK); put(w, 13, 4, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, true).setValue(BlockStateProperties.SIGNAL_FIRE, true));
            // The way on is straight ahead of whoever reads: a way out towards the mine. It has no door: she left it so,
            // and nobody can shut it on themselves or catch on it.
            put(m, 1, d - 1, Blocks.AIR); put(m, 2, d - 1, Blocks.AIR);
            put(m, 3, d - 2, Blocks.AIR);
            put(m, 3, 4, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
            for (int y = 1; y <= 3; y++) put(1, y, d - 2, Blocks.BOOKSHELF); put(2, 1, d - 2, Blocks.BOOKSHELF);
            put(m + 2, 1, d - 2, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front));
            // What she takes down a mine, beside the way out.
            BlockPos left = new BlockPos(x(m + 2, d - 2), base + 1, z(m + 2, d - 2)); site.later(() -> { if (site.level.getBlockEntity(left) instanceof ChestBlockEntity chest) { chest.setItem(4, new ItemStack(Items.TORCH, 12)); chest.setItem(15, new ItemStack(Items.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE), 7)); chest.setItem(18, new ItemStack(Items.INK_SAC, 3)); chest.setItem(22, new ItemStack(Items.FEATHER, 2)); } });
            put(w - 2, 1, 1, Blocks.BOOKSHELF);
            put(1, 1, 3, Blocks.CARTOGRAPHY_TABLE); put(1, 1, 4, Blocks.CANDLE);
            site.wallSign(x(m, -1), base + 3, z(m, -1), front, "", "NOOR", "", "");
            places.put("noor.bed", new BlockPos(x(w - 2, d - 3), base + 1, z(w - 2, d - 3)));
        }
        /** One room with a place for each of the four, made by one of them for the day somebody came back. Dark until the third time anybody dies. */
        void furnishCabin() {
            int m = w / 2; put(m, 3, d - 2, Blocks.AIR); put(1, 1, 1, Blocks.AIR); put(2, 1, 1, Blocks.AIR); put(w - 2, 1, 1, Blocks.AIR);
            for (int u = m - 1; u <= m + 1; u++) put(u, 1, 3, tableTop()); places.put("table.last", new BlockPos(x(m, 3), base + 2, z(m, 3))); places.put("table.shears", new BlockPos(x(m + 1, 3), base + 2, z(m + 1, 3))); put(m - 1, 2, 3, Blocks.POTTED_POPPY);
            // A seat each, two to a side, in the colour each of them has everywhere.
            DyeColor[] of = {DyeColor.LIGHT_BLUE, DyeColor.ORANGE, DyeColor.RED, DyeColor.LIME}; int[][] at = {{m - 1, 2}, {m + 1, 2}, {m - 1, 4}, {m + 1, 4}};
            for (int i = 0; i < 4; i++) { put(at[i][0], 1, at[i][1], Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, at[i][1] < 3 ? front : back)); int u = i % 2 == 0 ? 1 : w - 2, v = i < 2 ? 1 : d - 2; if (u != w - 2 || v != d - 2) put(u, 1, v, Blocks.CARPET.pick(of[i])); }
            put(1, 1, 3, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, along)); put(1, 1, 4, Blocks.BOOKSHELF); put(1, 2, 4, Blocks.BOOKSHELF); put(1, 3, 4, Blocks.POTTED_FERN);
            beam(4, 3); put(m, 4, 3, Blocks.REDSTONE_LAMP); places.put("cabin.lamp", new BlockPos(x(m, 3), base + 4, z(m, 3)));
            for (int y = 0; y <= 8; y++) put(w, y, 3, Site.pick(w, y, 3, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE)); put(w, 9, 3, Blocks.HAY_BLOCK);
            put(w, 10, 3, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false).setValue(BlockStateProperties.SIGNAL_FIRE, true)); places.put("cabin.chimney", new BlockPos(x(w, 3), base + 10, z(w, 3)));
            // The tallest lantern she ever put up: it is to be seen from the town.
            int fx = x(-3, 3), fz = z(-3, 3), fy = feet(fx, fz).getY(); for (int y = 0; y < MAST; y++) site.set(fx, fy + y, fz, y < 2 ? Blocks.COBBLESTONE_WALL : Blocks.SPRUCE_FENCE);
            site.set(fx, fy + MAST, fz, Blocks.REDSTONE_LAMP); for (Direction side : Direction.Plane.HORIZONTAL) site.set(fx + side.getStepX(), fy + MAST, fz + side.getStepZ(), Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, side).setValue(BlockStateProperties.OPEN, true)); places.put("cabin.beacon", new BlockPos(fx, fy + MAST, fz));
            places.put("cabin.front", new BlockPos(x(m, -2), feetY(x(m, -2), z(m, -2)), z(m, -2))); places.put("cabin.inside", new BlockPos(x(m, 1), base + 1, z(m, 1))); places.put("cabin.path", feet(-113, 758));
        }
        private static final int MAST = 24;
        /** What he keeps under his house: the old computer everything runs on, as one builds it out of blocks. Its hatch opens by itself if he does not come in for some days. */
        void cellar() {
            int door = w / 2, v0 = d - 7, v1 = d - 2;
            for (int u = door - 4; u <= door + 4; u++) for (int v = v0 - 1; v <= v1 + 1; v++) for (int y = -6; y <= -1; y++) {
                boolean in = u > door - 4 && u < door + 4 && v >= v0 && v <= v1 && y > -6 && y < -2; if (y == -1 && !(u == door && Math.abs(v - v1) < 2)) continue; put(u, y, v, in ? Blocks.AIR : y == -6 ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS);
            }
            for (int y = -5; y <= -1; y++) put(door, y, v1, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front));
            put(door, 0, v1, Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HALF, net.minecraft.world.level.block.state.properties.Half.TOP).setValue(BlockStateProperties.HORIZONTAL_FACING, front));
            put(door + 1, 0, v1, Blocks.REDSTONE_LAMP); site.wallSign(x(door, v1), base + 2, z(door, v1), front, "map.unallocated.hatch.0", "map.unallocated.hatch.1", "map.unallocated.hatch.2", "map.unallocated.hatch.3");
            // The machine, on both sides: what blinks, what blows, and a switch nobody is to touch.
            for (int side = -1; side <= 1; side += 2) for (int v = v0; v < v1; v++) {
                int u = door + 3 * side; put(u, -5, v, Blocks.POLISHED_BLACKSTONE); put(u, -4, v, v % 2 == 0 ? Blocks.REDSTONE_LAMP.defaultBlockState().setValue(BlockStateProperties.LIT, true) : Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, side < 0 ? along : along.getOpposite())); put(u, -3, v, Blocks.POLISHED_BLACKSTONE);
            }
            for (int u = door - 1; u <= door + 1; u++) put(u, -5, v0, tableTop()); onTable("none", new BlockPos(x(door - 1, v0), base - 5, z(door - 1, v0)), () -> new ItemStack(Items.REDSTONE, 5)); places.put("table.room", new BlockPos(x(door, v0), base - 4, z(door, v0))); put(door, -5, v0 + 1, Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front));
            site.wallSign(x(door, v0), base - 3, z(door, v0), back, "map.unallocated.server.0", "map.unallocated.server.1", "map.unallocated.server.2", "map.unallocated.server.3");
            put(door - 2, -5, v0, Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, along)); put(door + 2, -5, v0, Blocks.COMPARATOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, along)); put(door + 2, -5, v1, Blocks.BARREL); put(door - 2, -5, v1, Blocks.BED.pick(DyeColor.LIGHT_BLUE).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, along.getOpposite()).setValue(BlockStateProperties.BED_PART, BedPart.HEAD)); put(door - 1, -5, v1, Blocks.BED.pick(DyeColor.LIGHT_BLUE).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, along.getOpposite()).setValue(BlockStateProperties.BED_PART, BedPart.FOOT));
            places.put("kai.iron", new BlockPos(x(door, v1), base, z(door, v1))); places.put("kai.lamp", new BlockPos(x(door + 1, v1), base, z(door + 1, v1))); places.put("kai.hatch", new BlockPos(x(door, v1 - 1), base + 1, z(door, v1 - 1))); places.put("kai.room", new BlockPos(x(door, v1 - 2), base - 5, z(door, v1 - 2)));
        }
    }
    private static Block horizontal(Block post, Direction along) { return post; }

    // ------------------------------------------------------------------ plaza
    private void plazaBuildings() {
        // Beside the way from the spawn to the gate, never on it.
        int py = feet(PLAZA_X + 6, FOUNTAIN_Z).getY() - 1;
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            double r = Math.hypot(x, z); if (r > 4.4) continue;
            for (int y = py - 2; y <= py; y++) site.set(PLAZA_X + x, y, FOUNTAIN_Z + z, Blocks.STONE_BRICKS);
            site.set(PLAZA_X + x, py + 1, FOUNTAIN_Z + z, r > 3.3 ? Blocks.STONE_BRICKS : Blocks.WATER);
            for (int y = py + 2; y < py + 6; y++) site.set(PLAZA_X + x, y, FOUNTAIN_Z + z, Blocks.AIR);
        }
        for (int y = 1; y <= 5; y++) site.set(PLAZA_X, py + y, FOUNTAIN_Z, y == 5 ? Blocks.SEA_LANTERN : y == 4 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICK_WALL);
        site.post(-47, feet(-47, 782).getY(), 782, Direction.SOUTH, "map.unallocated.houses.0", "map.unallocated.houses.1", "", "");
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5 + 0.31; int x = PLAZA_X + (int) Math.round(Math.cos(a) * 18), z = PLAZA_Z + (int) Math.round(Math.sin(a) * 18);
            BlockPos f = feet(x, z); if (f.getY() > py + 3) continue;
            for (int y = 0; y < 3; y++) site.set(x, f.getY() + y, z, y == 0 ? Blocks.STONE_BRICK_WALL : Blocks.OAK_FENCE);
            site.set(x, f.getY() + 3, z, x > PLAZA_X + 12 ? Blocks.LANTERN.defaultBlockState() : glow());
        }
        // Read from the spawn, on the side of the road where nothing is in the way of whoever walks past it.
        site.post(PLAZA_X - 5, feet(PLAZA_X - 5, 803).getY(), 803, Direction.WEST, "", "map.unallocated.road.0", "map.unallocated.road.ahead", "");
        // Over the way out: the lantern road starts under it.
        for (int side = -1; side <= 1; side += 2) { BlockPos f = feet(-31, 800 + side * 4); for (int y = 0; y < 6; y++) site.set(-31, f.getY() + y, 800 + side * 4, Blocks.STRIPPED_OAK_LOG); }
        int beam = feet(-31, 796).getY(); int by = Math.max(feet(-31, 800).getY() + 4, beam - 1);
        for (int z = -4; z <= 4; z++) site.set(-31, by, 800 + z, z % 4 == 0 ? Blocks.STRIPPED_OAK_LOG : Blocks.OAK_PLANKS);
        for (int z : new int[] {796, 804}) site.set(-31, feet(-31, z).getY(), z, Blocks.LANTERN);
        site.wallSign(-32, by, 801, Direction.WEST, "map.unallocated.road.0", "map.unallocated.road.1", "map.unallocated.road.2");
        for (int z : new int[] {797, 803}) site.set(-31, by - 1, z, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
    }
    /** A square tower with a ladder inside and a railed top: somewhere to stand above whatever walks below. */
    private void tower(int x, int z, int height, String name) {
        int y = feet(x, z).getY() - 1;
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) for (int k = -3; k <= height; k++) {
            boolean rim = Math.abs(i) == 2 || Math.abs(j) == 2; int px = x + i, pz = z + j;
            Block stone = Site.pick(px, k, pz, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS);
            site.set(px, y + k, pz, k <= 0 || rim || k == height ? stone : Blocks.AIR);
        }
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) if (Math.max(Math.abs(i), Math.abs(j)) == 3) {
            site.set(x + i, y + height, z + j, Blocks.SPRUCE_PLANKS);
            site.set(x + i, y + height + 1, z + j, Blocks.SPRUCE_FENCE);
        }
        for (int k = 1; k <= height; k++) site.set(x + 1, y + k, z, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        int door = z > PLAZA_Z ? -1 : 1; // towards the square: whoever comes running from it must see the way in
        for (int k = 1; k <= 3; k++) site.set(x, y + k, z + 2 * door, Blocks.AIR);
        for (int k : new int[] {height / 2, height - 3}) for (int s = -2; s <= 2; s += 4) { site.set(x, y + k, z + s, Blocks.AIR); site.set(x + s, y + k, z, s == 2 ? Blocks.STONE_BRICKS : Blocks.AIR); }
        // Lit all the way up: nobody climbs a black pipe to see what is there.
        for (int k = 2; k < height; k += 3) if (k != height / 2 && k != height - 3) site.set(x - 1, y + k, z, Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        site.set(x - 1, y + height + 1, z - 1, Blocks.LANTERN);
        String short_ = name.substring(name.indexOf('.') + 1);
        site.post(x + 2, feet(x + 2, z + 4 * door).getY(), z + 4 * door, door < 0 ? Direction.NORTH : Direction.SOUTH, "", "map.unallocated." + short_ + ".0", "map.unallocated." + short_ + ".1", "");
        BlockPos table = new BlockPos(x - 1, y + height + 1, z + 1);
        site.set(table.getX(), table.getY(), table.getZ(), tableTop());
        if (short_.equals("watch")) onTable("watch", table, Books::watch); else onTable("clock", table, () -> new ItemStack(Items.CLOCK));
        places.put(name, new BlockPos(x - 1, y + height + 1, z)); places.put(name + ".door", new BlockPos(x, y + 1, z + 4 * door));
    }

    private static BlockState tableTop() { return Blocks.SPRUCE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP); }
    /** Something lying flat on a table: a book to pick up, a clock left behind. */
    private void onTable(String id, BlockPos table, java.util.function.Supplier<ItemStack> what) {
        places.put("table." + id, table.above());
        site.later(() -> Books.lay(site.level, table.above(), what.get(), id));
    }
    /** As an anvil leaves it. */
    private static ItemStack renamed(Item item, String key) {
        ItemStack stack = new ItemStack(item); stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.translatable(key)); return stack;
    }
    /** A chest as somebody left it: slot, thing, slot, thing. */
    void kept(BlockPos at, Direction facing, Object... things) {
        site.set(at.getX(), at.getY(), at.getZ(), Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
        site.later(() -> { if (site.level.getBlockEntity(at) instanceof ChestBlockEntity chest) for (int i = 0; i < things.length; i += 2) chest.setItem((Integer) things[i], (ItemStack) things[i + 1]); });
    }
    /**
     * The animals of a survival server, and nothing left lying by accident: whatever died while the ground was being
     * made is cleared, the animals are in their pens, and nothing else lies about.
     */
    static void life(net.minecraft.server.level.ServerLevel level, java.util.Map<String, BlockPos> places) {
        for (var entity : com.google.common.collect.Lists.newArrayList(level.getAllEntities()))
            if (entity instanceof net.minecraft.world.entity.animal.Animal || entity instanceof net.minecraft.world.entity.item.ItemEntity) entity.discard();
        Lived.animals(level, places);
    }

    /** The map Noor drew of everything they had built. It is finished, so it does not change; the far cabin is on it, with a cross of hers, whoever looks for it or not. */
    private ItemStack noorMap() {
        ServerLevel level = site.level; int cx = -24, cz = 800; byte[] colors = new byte[128 * 128];
        for (int i = 0; i < 128; i++) for (int j = 0; j < 128; j++) {
            int x = cx - 128 + i * 2, z = cz - 128 + j * 2; level.getChunk(x >> 4, z >> 4); int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, north = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z - 2) - 1;
            BlockPos at = new BlockPos(x, y, z); var color = level.getBlockState(at).getMapColor(level, at); while (color == net.minecraft.world.level.material.MapColor.NONE && at.getY() > 50) { at = at.below(); color = level.getBlockState(at).getMapColor(level, at); }
            colors[i + j * 128] = color.getPackedId(y > north ? net.minecraft.world.level.material.MapColor.Brightness.HIGH : y < north ? net.minecraft.world.level.material.MapColor.Brightness.LOW : net.minecraft.world.level.material.MapColor.Brightness.NORMAL);
        }
        var tag = new net.minecraft.nbt.CompoundTag(); tag.putString("dimension", "minecraft:overworld"); tag.putInt("xCenter", cx); tag.putInt("zCenter", cz); tag.putByte("scale", (byte) 1); tag.putByteArray("colors", colors); tag.putBoolean("trackingPosition", true); tag.putBoolean("locked", true);
        var data = net.minecraft.world.level.saveddata.maps.MapItemSavedData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag).getOrThrow(); var id = level.getFreeMapId(); data.setDirty(); level.setMapData(id, data);
        ItemStack map = renamed(Items.FILLED_MAP, "item.unallocated.noor.map"); map.set(net.minecraft.core.component.DataComponents.MAP_ID, id);
        net.minecraft.world.level.saveddata.maps.MapItemSavedData.addTargetDecoration(map, new BlockPos(CABIN_X + 3, 90, CABIN_Z + 3), "cabin", net.minecraft.world.level.saveddata.maps.MapDecorationTypes.RED_X); return map;
    }
    /** Stands round sand, two gates, and on the south side the bench of whoever plays next: the score of two years, the prize, and the corner. */
    private void arena(int cx, int cz) {
        double h = site.soft(cx, cz, 12); int y = (int) Math.round(h);
        for (int x = cx - 29; x <= cx + 29; x++) for (int z = cz - 29; z <= cz + 29; z++) {
            double r = Math.hypot(x - cx, z - cz); if (r > 28 || !site.free(x, z)) continue;
            if (r > 20.5) { site.shoulder(x, z, y, (r - 20.5) / 7.5); continue; }
            site.take(x, z); boolean gate = Math.abs(z - cz) < 2, bench = Math.abs(x - cx) < 4 && z > cz + 13 && z < cz + 19;
            site.column(x, z, y, r > 15 ? bench ? Blocks.SPRUCE_PLANKS : Blocks.STONE_BRICKS : Site.pick(x, 0, z, Blocks.SAND, Blocks.SAND, Blocks.RED_SAND, Blocks.COARSE_DIRT), null);
            int high = Math.min(5, (int) (r - 14)); if (r > 15 && !gate && !bench) for (int k = 1; k <= high; k++) site.set(x, y + k, z, k == high ? Blocks.STONE_BRICK_SLAB : Blocks.STONE_BRICKS);
        }
        // Its walls stand square, whatever the stands do round it.
        for (int k = 1; k <= 4; k++) { for (int x = cx - 4; x <= cx + 4; x++) site.set(x, y + k, cz + 19, Blocks.STONE_BRICKS); for (int z = cz + 15; z <= cz + 19; z++) for (int side = -4; side <= 4; side += 8) site.set(cx + side, y + k, z, Blocks.STONE_BRICKS); }
        places.put("arena", new BlockPos(cx, y + 1, cz)); places.put("arena.bench", new BlockPos(cx, y + 1, cz + 14)); places.put("arena.corner", new BlockPos(cx + 3, y + 1, cz + 18)); places.put("arena.chest", new BlockPos(cx - 3, y + 1, cz + 15));
        kept(places.get("arena.chest"), Direction.EAST, 8, new ItemStack(Items.ARROW, 16), 13, Lived.trophy(site.level), 21, new ItemStack(Items.LEATHER_HELMET));
        for (int x = cx - 2; x <= cx; x++) site.set(x, y + 1, cz + 18, tableTop()); onTable("score", new BlockPos(cx - 2, y + 1, cz + 18), Books::score); places.put("table.trick", new BlockPos(cx, y + 2, cz + 18));
        site.wallSign(cx - 1, y + 3, cz + 18, Direction.NORTH, "map.unallocated.score.0", "map.unallocated.score.1", "map.unallocated.score.2", "map.unallocated.score.3");
        site.set(cx - 3, y + 1, cz + 17, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST)); site.set(cx - 3, y + 3, cz + 18, Blocks.LANTERN.defaultBlockState()); site.set(cx - 3, y + 2, cz + 18, Blocks.OAK_FENCE); site.set(cx - 3, y + 1, cz + 18, Blocks.OAK_FENCE);
        site.post(cx + 19, feet(cx + 22, cz + 3).getY(), cz + 3, Direction.EAST, "map.unallocated.arena.0", "map.unallocated.arena.1", "map.unallocated.arena.2", "map.unallocated.arena.3");
        // Each has a seat of their own in the stands, over the north side, with a name on it.
        String[] who = {"Kai", "Zuri", "Noor", ""}; DyeColor[] of = {DyeColor.LIGHT_BLUE, DyeColor.ORANGE, DyeColor.RED, DyeColor.LIME};
        for (int i = 0; i < 4; i++) { int x = cx - 5 + i * 3, z = cz - (int) Math.round(Math.sqrt(16.6 * 16.6 - (x - cx) * (x - cx))); int top = feet(x, z).getY() - 1; site.set(x, top, z, Blocks.WOOL.pick(of[i])); }
        for (int side = -1; side <= 1; side += 2) for (int k = -12; k <= 12; k += 24) { int x = cx + side * 9, z = cz + (int) (k * 1.0); int top = feet(x, z).getY(); site.set(x, top, z, Blocks.OAK_FENCE); site.set(x, top + 1, z, Blocks.LANTERN); }
    }
    private void farms(int x0, int z0) {
        int h = (int) Math.round(site.soft(x0 + 5, z0 + 4, 6));
        for (int x = -5; x < 16; x++) for (int z = -5; z < 14; z++) {
            int px = x0 + x, pz = z0 + z; if (!site.free(px, pz)) continue;
            double out = Math.hypot(Math.max(0, Math.max(-x, x - 10)), Math.max(0, Math.max(-z, z - 8)));
            if (out > 0) { if (out < 5) site.shoulder(px, pz, h, out / 5); continue; }
            site.take(px, pz); boolean rim = x == 0 || z == 0 || x == 10 || z == 8, ditch = x == 5 && !rim;
            site.column(px, pz, h, rim ? Blocks.COARSE_DIRT : ditch ? Blocks.WATER : Blocks.FARMLAND, null);
            if (rim) { if (!(z == 0 && x == 5)) site.set(px, h + 1, pz, Blocks.OAK_FENCE); }
            else if (!ditch && Site.hash(px, 3, pz) > 0.35) site.set(px, h + 1, pz, (x < 5 ? Blocks.WHEAT : Blocks.CARROTS).defaultBlockState().setValue(BlockStateProperties.AGE_7, 2 + (int) (Site.hash(px, 4, pz) * 6)));
        }
    }
}
