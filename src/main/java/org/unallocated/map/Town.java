package org.unallocated.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.unallocated.route.Books;

/** ValleCraft as its players left it: a spawn plaza, streets of claimed houses, stalls, an arena, farms, two towers. */
final class Town {
    static final int PLAZA_X = -50, PLAZA_Z = 800, PLAZA_R = 21;
    /** Plaza gate, Noor's house and the foot of the mountain, in the order a player meets them. */
    static final double[][] LANTERN_ROAD = {{-32, 800}, {-18, 803}, {-4, 810}, {12, 812}, {28, 814}, {44, 816}, {58, 814}};
    static final int NOOR_X = 23, NOOR_Z = 800, NOOR_W = 11, NOOR_D = 9;
    private static final double[][][] STREETS = {
        {{-50, 781}, {-46, 766}, {-34, 752}, {-26, 736}}, {{-50, 819}, {-54, 836}, {-48, 856}, {-34, 872}, {-12, 878}},
        {{-69, 797}, {-86, 790}, {-104, 778}, {-112, 760}}, {{-34, 752}, {-14, 756}, {4, 764}, {18, 776}}};
    private static final String[] OWNERS = {"Zuri", "Kai", "luna_w", "Mateo_07", "xDarko", "Pingu", "ailin", "TomasGG", "nico.b", "Vale", "Rocket",
        "sofi_mc", "Andru", "el_topo", "mika", "Juanjo", "Kiwi", "Dani_R", "Frida", "Chispa", "omar", "Tati", "Bruno", "lia", "Gato", "Renata", "Ivo", "Noa"};
    private record Palette(Block wall, Block post, Block floor, Block roof, Block roofSlab, Block fence, Block door) {}
    private static final Palette[] PALETTES = {
        new Palette(Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.OAK_FENCE, Blocks.OAK_DOOR),
        new Palette(Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE), Blocks.DARK_OAK_LOG, Blocks.OAK_PLANKS, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_DOOR),
        new Palette(Blocks.COBBLESTONE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_DOOR),
        new Palette(Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.BIRCH_PLANKS, Blocks.COBBLED_DEEPSLATE_STAIRS, Blocks.COBBLED_DEEPSLATE_SLAB, Blocks.BIRCH_FENCE, Blocks.BIRCH_DOOR),
        new Palette(Blocks.BIRCH_PLANKS, Blocks.SPRUCE_LOG, Blocks.OAK_PLANKS, Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.OAK_FENCE, Blocks.SPRUCE_DOOR),
        new Palette(Blocks.STONE_BRICKS, Blocks.OAK_LOG, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.SPRUCE_FENCE, Blocks.OAK_DOOR)};

    private final Site site; private final Map<String, BlockPos> places;
    private final List<House> houses = new ArrayList<>();
    private record Cell(double h, double d) {}

    Town(Site site, Map<String, BlockPos> places) { this.site = site; this.places = places; }

    void build() {
        plazaGround();
        double plaza = plazaHeight(PLAZA_X + PLAZA_R, PLAZA_Z);
        road(LANTERN_ROAD, 2.1, true);
        for (double[][] street : STREETS) road(street, 1.6, false);
        // Noor's house stands beside the lantern road, with its door on the road.
        House noor = new House(NOOR_X, NOOR_Z, NOOR_W, NOOR_D, Direction.SOUTH, PALETTES[2], "Noor", 1, 0);
        noor.ground(); houses.add(noor);
        arena(-92, 836); farms(-22, 852); farms(-8, 852);
        int owner = 0;
        for (int s = 0; s < STREETS.length; s++) owner = claims(STREETS[s], owner);
        // Every column is in place; now everything that stands on them.
        for (House house : houses) house.raise();
        noor.furnishNoor();
        // The town has more sky than the woods around it, and nothing grows against its roads.
        for (int x = -118; x <= 62; x++) for (int z = 728; z <= 892; z++) {
            boolean beside = false; for (int i = -4; i <= 4 && !beside; i += 2) for (int j = -4; j <= 4 && !beside; j += 2) beside = !site.free(x + i, z + j);
            if (beside || Site.hash(x >> 2, 3, z >> 2) < 0.55) site.thin(x, z);
        }
        plazaBuildings();
        tower(-68, 782, 13, "tower.clock"); tower(-30, 820, 11, "tower.watch");
        double[] gate = LANTERN_ROAD[0];
        places.put("plaza", new BlockPos(PLAZA_X, (int) Math.round(plaza) + 1, PLAZA_Z));
        places.put("spawn", feet(-60, 800)); places.put("plaza.gate", feet((int) gate[0], (int) gate[1]));
        places.put("noor.house", feet(28, 811));
        places.put("self", feet(-4, 809)); places.put("self.road", feet(12, 812));
        int[][] souls = {{-44, 790}, {-20, 850}, {-58, 812}, {-42, 808}, {-52, 832}, {-38, 798}, {-84, 791}, {-17, 851}, {-24, 803}, {-92, 836}, {-36, 756}, {-60, 794}, {-6, 757}, {-46, 858}};
        for (int i = 0; i < souls.length; i++) places.put("soul." + i, feet(souls[i][0], souls[i][1]));
        int n = 0; for (House house : houses) if (house != noor && house.wear < 3) {
            places.put("bed." + n, new BlockPos(house.x(house.w - 2, house.d - 3), house.base + 1, house.z(house.w - 2, house.d - 3)));
            // The way in, for the arrow: the spot in front of the door and the walls.
            places.put("home." + n + ".step", feet(house.x(house.w / 2, -2), house.z(house.w / 2, -2)));
            BlockPos a = new BlockPos(house.x(0, 0), house.base, house.z(0, 0)), b = new BlockPos(house.x(house.w - 1, house.d - 1), house.base, house.z(house.w - 1, house.d - 1));
            places.put("home." + n + ".low", BlockPos.min(a, b)); places.put("home." + n++ + ".high", BlockPos.max(a, b));
        }
        org.unallocated.UnallocatedMod.LOGGER.info("UNALLOCATED map houses={}", houses.size());
    }
    /** Feet position on whatever stands on a column now. */
    private BlockPos feet(int x, int z) {
        int y = site.ground(x, z) + 8;
        while (site.get(x, y, z).getCollisionShape(site.level, new BlockPos(x, y, z)).isEmpty()) y--;
        return new BlockPos(x, y + 1, z);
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
            Block top = d > PLAZA_R - 2 ? Site.pick(x, 1, z, Blocks.COBBLESTONE, Blocks.GRAVEL, Blocks.GRASS_BLOCK, Blocks.MOSSY_COBBLESTONE)
                : (int) ring % 7 == 0 ? Site.pick(x, 2, z, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.ANDESITE)
                : Site.pick(x, 3, z, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.COBBLESTONE);
            site.column(x, z, h, top, Blocks.STONE_BRICK_SLAB);
        }
    }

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

    private void road(double[][] points, double half, boolean lanterns) {
        List<double[]> line = trace(points); double[] raw = new double[line.size()], h = new double[line.size()];
        for (int i = 0; i < raw.length; i++) raw[i] = site.soft(line.get(i)[0], line.get(i)[1], 4);
        for (int i = 0; i < raw.length; i++) {
            double sum = 0; int n = 0;
            for (int j = Math.max(0, i - 12); j <= Math.min(raw.length - 1, i + 12); j++) { sum += raw[j]; n++; }
            h[i] = sum / n;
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
            site.column(x, z, c.h, Site.pick(x, 5, z, Blocks.DIRT_PATH, Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.DIRT_PATH, Blocks.COBBLESTONE), Blocks.COBBLESTONE_SLAB);
        }
        for (var e : cells.entrySet()) {
            int x = (int) (e.getKey() >> 32), z = e.getKey().intValue(); Cell c = e.getValue();
            if (c.d > half) site.shoulder(x, z, c.h, (c.d - half) / (7.5 - half));
        }
        int gap = lanterns ? 18 : 34;
        for (int i = 8; i + 2 < raw.length; i += gap) {
            double[] p = line.get(i), q = line.get(i + 2); double len = Math.hypot(q[0] - p[0], q[1] - p[1]);
            int side = (i / gap) % 2 == 0 ? 1 : -1;
            int x = (int) Math.floor(p[0] - (q[1] - p[1]) / len * side * (half + 1.6)), z = (int) Math.floor(p[1] + (q[0] - p[0]) / len * side * (half + 1.6));
            if (!site.free(x, z)) continue;
            site.take(x, z); int y = (int) Math.floor(h[i] + 0.25);
            site.column(x, z, h[i], Blocks.COBBLESTONE, null);
            site.set(x, y + 1, z, Blocks.COBBLESTONE_WALL); site.set(x, y + 2, z, Blocks.OAK_FENCE); site.set(x, y + 3, z, Blocks.OAK_FENCE);
            if (lanterns || Site.hash(x, 0, z) > 0.45) site.set(x, y + 4, z, Blocks.LANTERN);
        }
    }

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
            House house = new House(cx - sx / 2, cz - sz / 2, w, d, front, PALETTES[seed / 11 % PALETTES.length], OWNERS[owner % OWNERS.length], seed / 13 % 3 == 0 ? 2 : 1, seed / 17 % 5);
            if (owner >= OWNERS.length || !house.fits()) continue;
            house.ground(); houses.add(house); owner++;
        }
        return owner;
    }

    /** A gabled house seen from its door: {@code u} runs along the front, {@code v} goes inwards. */
    private final class House {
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
                for (int y = 1; y <= 5; y++) put(1, y, d - 2, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front));
                put(3, 5, 2, Blocks.CRAFTING_TABLE); put(w - 2, 7, d / 2, Blocks.AIR);
            }
            bed(w - 2, d - 3, wear >= 3 ? Blocks.BED.pick(DyeColor.BROWN) : Site.hash(x0, 7, z0) > 0.5 ? Blocks.BED.pick(DyeColor.LIGHT_BLUE) : Blocks.BED.pick(DyeColor.LIME));
            put(1, 1, 1, wear >= 3 ? Blocks.COBWEB : Blocks.FURNACE); put(2, 1, 1, Blocks.CRAFTING_TABLE);
            if (wear < 3) { put(door, 3, d - 2, Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front)); put(w - 2, 1, 1, Blocks.BARREL); }
            else for (int k = 0; k < 4; k++) { int u = 1 + (int) (Site.hash(k, x0, z0) * (w - 2)), v = 1 + (int) (Site.hash(z0, k, x0) * (d - 2)); put(u, 1, v, k % 2 == 0 ? Blocks.COBWEB : p.roofSlab); }
            int sx = x(door + 2, -2), sz = z(door + 2, -2);
            if (!owner.equals("Noor") && site.get(sx, feetY(sx, sz), sz).isAir()) site.post(sx, feetY(sx, sz), sz, front, "map.unallocated.claim", owner, "", wear == 4 ? "map.unallocated.claim.lost" : wear == 3 ? "map.unallocated.claim.expired" : "");
        }
        int feetY(int x, int z) { return feet(x, z).getY(); }
        void bed(int u, int v, Block bed) {
            BlockState state = bed.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, back);
            put(u, 1, v, state.setValue(BlockStateProperties.BED_PART, BedPart.FOOT)); put(u, 1, v + 1, state.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
        }
        void furnishNoor() {
            int m = w / 2;
            BlockState lectern = Blocks.LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front).setValue(LecternBlock.HAS_BOOK, true);
            put(m, 1, 4, lectern); BlockPos at = new BlockPos(x(m, 4), base + 1, z(m, 4)); places.put("noor.diary", at);
            site.later(() -> { if (site.level.getBlockEntity(at) instanceof LecternBlockEntity book) book.setBook(Books.diary()); });
            for (int u = m - 1; u <= m + 1; u++) for (int v = 1; v <= 3; v++) put(u, 1, v, Blocks.CARPET.pick(DyeColor.RED));
            put(m, 4, 4, Blocks.OAK_PLANKS); put(m, 3, 4, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
            for (int y = 1; y <= 3; y++) { put(1, y, d - 2, Blocks.BOOKSHELF); put(2, y, d - 2, Blocks.BOOKSHELF); }
            put(w - 2, 1, 3, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, along.getOpposite()));
            // The candles she did not take down the mine.
            BlockPos left = new BlockPos(x(w - 2, 3), base + 1, z(w - 2, 3)); site.later(() -> { if (site.level.getBlockEntity(left) instanceof ChestBlockEntity chest) chest.setItem(13, new ItemStack(Items.CANDLE, 3)); });
            put(w - 2, 1, 1, Blocks.BOOKSHELF);
            put(1, 1, 3, Blocks.CARTOGRAPHY_TABLE); put(1, 1, 4, Blocks.CANDLE);
            site.wallSign(x(m + 1, -1), base + 2, z(m + 1, -1), front, "", "NOOR", "", "");
            // She left the door open: whoever follows the arrow walks in without knowing how a door is opened.
            for (int y = 1; y <= 2; y++) put(m, y, 0, site.get(x(m, 0), base + y, z(m, 0)).setValue(BlockStateProperties.OPEN, true));
            places.put("noor.bed", new BlockPos(x(w - 2, d - 3), base + 1, z(w - 2, d - 3)));
        }
    }
    private static Block horizontal(Block post, Direction along) { return post; }

    // ------------------------------------------------------------------ plaza
    private void plazaBuildings() {
        int py = feet(PLAZA_X + 6, PLAZA_Z).getY() - 1;
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            double r = Math.hypot(x, z); if (r > 4.4) continue;
            for (int y = py - 2; y <= py; y++) site.set(PLAZA_X + x, y, PLAZA_Z + z, Blocks.STONE_BRICKS);
            site.set(PLAZA_X + x, py + 1, PLAZA_Z + z, r > 3.3 ? Blocks.STONE_BRICKS : Blocks.WATER);
            for (int y = py + 2; y < py + 6; y++) site.set(PLAZA_X + x, y, PLAZA_Z + z, Blocks.AIR);
        }
        for (int y = 1; y <= 5; y++) site.set(PLAZA_X, py + y, PLAZA_Z, y == 5 ? Blocks.SEA_LANTERN : y == 4 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICK_WALL);
        portal(-50, 784, Direction.SOUTH, Blocks.STAINED_GLASS.pick(DyeColor.LIGHT_BLUE), "map.unallocated.minigames");
        portal(-61, 787, Direction.SOUTH, Blocks.STAINED_GLASS.pick(DyeColor.YELLOW), "map.unallocated.plots");
        portal(-39, 787, Direction.SOUTH, Blocks.STAINED_GLASS.pick(DyeColor.MAGENTA), "map.unallocated.creative");
        Block[] cloth = {Blocks.WOOL.pick(DyeColor.RED), Blocks.WOOL.pick(DyeColor.BLUE), Blocks.WOOL.pick(DyeColor.LIME), Blocks.WOOL.pick(DyeColor.YELLOW), Blocks.WOOL.pick(DyeColor.WHITE)};
        for (int i = 0; i < 5; i++) stall(-64 + i * 6, 815 - Math.abs(i - 2), cloth[i], "map.unallocated.stall." + i);
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5 + 0.31; int x = PLAZA_X + (int) Math.round(Math.cos(a) * 18), z = PLAZA_Z + (int) Math.round(Math.sin(a) * 18);
            BlockPos f = feet(x, z); if (f.getY() > py + 3) continue;
            for (int y = 0; y < 3; y++) site.set(x, f.getY() + y, z, y == 0 ? Blocks.STONE_BRICK_WALL : Blocks.OAK_FENCE);
            site.set(x, f.getY() + 3, z, Blocks.LANTERN);
        }
        // Over the way out: the only sign anyone needs. The lantern road starts under it.
        for (int side = -1; side <= 1; side += 2) { BlockPos f = feet(-31, 800 + side * 4); for (int y = 0; y < 6; y++) site.set(-31, f.getY() + y, 800 + side * 4, Blocks.STRIPPED_OAK_LOG); }
        int beam = feet(-31, 796).getY(); int by = Math.max(feet(-31, 800).getY() + 4, beam - 1);
        for (int z = -4; z <= 4; z++) site.set(-31, by, 800 + z, z % 4 == 0 ? Blocks.STRIPPED_OAK_LOG : Blocks.OAK_PLANKS);
        site.wallSign(-32, by, 799, Direction.WEST, "map.unallocated.survival.0", "map.unallocated.survival.1", "map.unallocated.survival.2");
        site.wallSign(-32, by, 801, Direction.WEST, "map.unallocated.road.0", "map.unallocated.road.1", "map.unallocated.road.2");
        for (int z : new int[] {797, 803}) site.set(-31, by - 1, z, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        BlockPos rules = feet(-60, 806);
        for (int x = 0; x < 5; x++) for (int y = 0; y < 3; y++) site.set(-62 + x, rules.getY() + y, 808, y == 0 ? Blocks.STONE_BRICKS : Blocks.SPRUCE_PLANKS);
        for (int k = 0; k < 3; k++) site.wallSign(-61 + k, rules.getY() + 1, 807, Direction.NORTH, "map.unallocated.rules." + k + ".0", "map.unallocated.rules." + k + ".1", "map.unallocated.rules." + k + ".2", "map.unallocated.rules." + k + ".3");
    }
    private void portal(int x, int z, Direction out, Block glass, String name) {
        int y = feet(x, z).getY();
        for (int i = -3; i <= 3; i++) for (int j = -1; j < 7; j++) {
            boolean rim = Math.abs(i) == 3 || j <= 0 || j == 6;
            site.set(x + i, y + j, z, rim ? Site.pick(x + i, j, z, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS) : glass);
        }
        site.wallSign(x, y + 5, z + out.getStepZ(), out, "", name, "map.unallocated.closed", "");
    }
    private void stall(int x, int z, Block cloth, String goods) {
        int y = feet(x, z).getY();
        for (int i = 0; i < 4; i++) for (int j = 0; j < 3; j++) site.set(x + i, y + 3, z + j, (i + j) % 2 == 0 ? cloth : Blocks.WOOL.pick(DyeColor.WHITE));
        for (int k = 0; k < 3; k++) for (int i = 0; i < 4; i += 3) for (int j = 0; j < 3; j += 2) site.set(x + i, y + k, z + j, Blocks.SPRUCE_FENCE);
        for (int i = 0; i < 4; i++) site.set(x + i, y, z, i % 2 == 0 ? Blocks.BARREL : Blocks.SPRUCE_PLANKS);
        site.wallSign(x + 1, y, z - 1, Direction.NORTH, "", goods, "", "");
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
        site.set(x - 1, y + height + 1, z - 1, Blocks.LANTERN);
        places.put(name, new BlockPos(x - 1, y + height + 1, z)); places.put(name + ".door", new BlockPos(x, y + 1, z + 4 * door));
    }

    private void arena(int cx, int cz) {
        double h = site.soft(cx, cz, 12); int y = (int) Math.round(h);
        for (int x = cx - 22; x <= cx + 22; x++) for (int z = cz - 22; z <= cz + 22; z++) {
            double r = Math.hypot(x - cx, z - cz); if (r > 21 || !site.free(x, z)) continue;
            if (r > 14.5) { site.shoulder(x, z, y, (r - 14.5) / 6.5); continue; }
            site.take(x, z); site.column(x, z, y, r > 10 ? Blocks.STONE_BRICKS : Site.pick(x, 0, z, Blocks.SAND, Blocks.SAND, Blocks.RED_SAND, Blocks.COARSE_DIRT), null);
            boolean gate = Math.abs(z - cz) < 2;
            if (r > 10 && !gate) for (int k = 1; k <= (int) (r - 9); k++) if (Site.noise(x, y + k, z, 4) < 0.72) site.set(x, y + k, z, Site.pick(x, k, z, Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.MOSSY_STONE_BRICKS));
        }
        site.post(cx + 16, feet(cx + 16, cz + 3).getY(), cz + 3, Direction.EAST, "map.unallocated.arena", "", "", "");
        places.put("arena", new BlockPos(cx, y + 1, cz));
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
