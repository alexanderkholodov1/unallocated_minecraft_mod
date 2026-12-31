package org.unallocated.map;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Digs the mine of the four out of the mountain: timber, torches, a track, and nothing that is there to be looked at. Texture depends only on the canonical position, so repeated copies are equal. */
final class Cave {
    /** Blocks of gallery from one torch to the next. */
    private static final double LIGHT = 7.5;
    private final Site site; private final Map<String, BlockPos> places; private final MineShape shape; private final int mouth;

    Cave(Site site, Map<String, BlockPos> places) {
        this.site = site; this.places = places;
        mouth = site.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 53, 814); // where the road leaves you
        shape = new MineShape(mouth);
    }

    void build() {
        int minX = 56, maxX = MineShape.START_X + MineShape.PERIOD * MineShape.COPIES + 6, minZ = 800, maxZ = 886;
        crag();
        // Solid rock all around first, so no natural cave, water or lava ever meets the gallery.
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            boolean deep = x >= MineShape.START_X - 2;
            for (int y = deep ? MineShape.START_Y - MineShape.SHAFT_DEPTH - 3 : 60; y <= mouth + 12; y++) {
                MineShape.Sample s = shape.nearest(x + 0.5, y, z + 0.5); if (s == null) continue;
                double side = Math.hypot(x + 0.5 - s.x(), z + 0.5 - s.z()), up = y - s.y();
                if (side > s.r() + 5 || up > 9 || up < (deep ? -MineShape.SHAFT_DEPTH - 3 : -6)) continue;
                if (y > site.ground(x, z) - (deep || x < 68 ? 0 : 1)) continue;
                carve(x, y, z, s, side, up);
            }
        }
        for (var s : shape.samples()) if (s.x() > 74 && site.ground((int) Math.floor(s.x()), (int) Math.floor(s.z())) < s.y() + 5.5)
            throw new IllegalStateException("The mine comes out of the mountain at " + s);
        entrance(); drift(); props();
        places.put("mine.mouth", new BlockPos(58, mouth, 814)); places.put("mine.inside", at(76, mouth - 4, 818));
        places.put("mine.end", new BlockPos(MineShape.START_X, MineShape.START_Y, MineShape.START_Z));
    }
    private BlockPos at(int x, int y, int z) { var s = shape.nearest(x, y, z); return BlockPos.containing(s.x(), Math.ceil(s.y() - 0.01), s.z()); }

    private void carve(int x, int y, int z, MineShape.Sample s, double side, double up) {
        int cx = MineShape.canonical(x);
        double rough = (Site.hash(cx, y, z) - 0.5) * 0.35 + (Site.hash(cx >> 1, y >> 1, z >> 1) - 0.5) * 0.5;
        double across = side / (s.r() + 0.35 + rough), height = (up - 0.8) / (s.r() * 0.95 + 0.3 + rough);
        int floor = (int) Math.floor(s.y() + 0.25); boolean half = s.y() + 0.25 - floor >= 0.5;
        boolean open = y >= floor && across * across + height * height < 1 && (y > floor || across < 0.93);
        if (open) {
            site.set(x, y, z, half && y == floor ? Blocks.COBBLESTONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM) : Blocks.AIR.defaultBlockState());
            return;
        }
        boolean floorBlock = y == floor - 1 && across < 1.2;
        double vein = Site.noise(cx * 1.0, y, z, 5), patch = Site.hash(cx, y, z);
        Block block = floorBlock ? (patch < 0.3 ? Blocks.GRAVEL : patch < 0.5 ? Blocks.COBBLESTONE : patch < 0.62 ? Blocks.COARSE_DIRT : Blocks.STONE)
            : vein > 0.68 ? Blocks.ANDESITE : vein < 0.28 ? Blocks.TUFF : patch < 0.018 ? Blocks.COAL_ORE : patch < 0.026 ? Blocks.IRON_ORE : patch < 0.07 ? Blocks.COBBLESTONE : Blocks.STONE;
        BlockState now = site.get(x, y, z);
        if (now.getBlock() != block) site.set(x, y, z, block);
    }

    /** The rock the mine goes into: a crag at the foot of the mountain, steep over the mouth and long behind it. */
    private void crag() {
        for (int x = 60; x <= 106; x++) for (int z = 790; z <= 842; z++) {
            double wave = Site.noise(x, 21, z, 9) - 0.5, side = (z - 815 + wave * 7) / 11, front = Math.clamp((x - 60.2 + wave * 3) / 4.5, 0, 1), rest = Math.clamp((104 - x) / 30.0, 0, 1);
            double high = 12.5 * front * front * (3 - 2 * front) * rest * rest * (3 - 2 * rest) * Math.exp(-side * side) + Site.noise(x, 5, z, 4) * 2 - 1.4;
            if (high < 1) continue;
            boolean grown = x > 70 && Site.noise(x, 8, z, 6) > 0.42;
            site.raise(x, z, site.ground(x, z) + (int) high, grown ? Blocks.GRASS_BLOCK : Site.pick(x, 6, z, Blocks.STONE, Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE, Blocks.COBBLESTONE));
        }
    }
    private void entrance() {
        int beam = mouth + 3;
        for (int k = 0; k < 3; k++) {
            int x = 59 + k * 4; var s = shape.nearest(x, mouth, 814); int z = (int) Math.floor(s.z()), y = (int) Math.floor(s.y() + 0.25);
            frame(x, y, z, 3);
            for (int side = -1; side <= 1; side += 2) site.set(x, y + 2, z + side * 2, Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, side < 0 ? Direction.SOUTH : Direction.NORTH));
            if (k > 0) continue;
            beam = y + 3; for (int side = -3; side <= 3; side += 6) site.set(x - 1, y + 2, z + side, Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        }
        for (int x = 54; x <= 64; x++) for (int z = 811; z <= 817; z++) for (int y = mouth; y < mouth + 4; y++)
            if (Math.abs(z - 814) < 3 && x < 62) { BlockState b = site.get(x, y, z); if (!b.isAir() && !b.is(Blocks.SPRUCE_LOG) && !b.is(Blocks.SPRUCE_PLANKS) && !b.is(Blocks.LANTERN) && !b.is(Blocks.WALL_TORCH)) site.set(x, y, z, Blocks.AIR); }
        for (int x = 54; x < 60; x++) for (int z = 812; z <= 816; z++) if (site.get(x, mouth - 1, z).isAir()) site.set(x, mouth - 1, z, Blocks.COARSE_DIRT);
        // One more pair of the road's lanterns, on both sides of the mouth: it is seen from Noor's back door on.
        for (int z = 809; z <= 819; z += 10) {
            int y = mouth + 6; while (!site.get(56, y, z).isSolidRender()) y--;
            site.set(56, y + 1, z, Blocks.COBBLESTONE_WALL); site.set(56, y + 2, z, Blocks.OAK_FENCE); site.set(56, y + 3, z, Blocks.OAK_FENCE); site.set(56, y + 4, z, Blocks.LANTERN);
        }
        // The four worked it together: their things wait by the mouth.
        stow(55, 811, Blocks.BARREL); stow(56, 811, Blocks.CRAFTING_TABLE); stow(55, 817, Blocks.CHEST); stow(56, 817, Blocks.STONECUTTER);
        site.wallSign(58, beam, 814, Direction.WEST, "map.unallocated.mine.0", "map.unallocated.mine.1", "map.unallocated.mine.2");
    }
    /** Stands a thing on whatever floor that column has near the mouth. */
    private void stow(int x, int z, Block what) {
        int y = mouth + 2; while (y > mouth - 4 && !site.get(x, y - 1, z).isSolidRender()) y--;
        if (site.get(x, y, z).isAir()) site.set(x, y, z, what);
    }
    private void frame(int x, int y, int z, int half) {
        for (int side = -half; side <= half; side += 2 * half) for (int k = 0; k < 3; k++) site.set(x, y + k, z + side, Blocks.SPRUCE_LOG);
        for (int j = -half; j <= half; j++) site.set(x, y + 3, z + j, Blocks.SPRUCE_PLANKS);
    }

    /** Where the mine turns, an older drift goes straight on: boarded up, with a sign. Behind the boards is where Zuri hid, and a shaft. */
    static final int DRIFT_Z = 816, BOARDS_X = 82, ROOM_X = 90, SHAFT_X = 99, SHAFT = 22;
    private void drift() {
        var s = shape.nearest(76, mouth - 7, 818); int y = (int) Math.floor(s.y() + 0.25), z = DRIFT_Z;
        for (int x = 77; x <= SHAFT_X + 3; x++) for (int dz = -5; dz <= 5; dz++) if (site.ground(x, z + dz) < y + 6) site.raise(x, z + dz, y + 7 + (int) (Site.noise(x, 3, z + dz, 5) * 3), Site.noise(x, 8, z + dz, 6) > 0.42 ? Blocks.GRASS_BLOCK : Blocks.STONE);
        hollow(77, SHAFT_X + 1, z - 1, z + 1, y, 3); hollow(ROOM_X, ROOM_X + 6, z - 3, z + 3, y, 4);
        for (int x = SHAFT_X; x <= SHAFT_X + 1; x++) for (int dz = -1; dz <= 0; dz++) for (int k = 1; k <= SHAFT; k++) site.set(x, y - k, z + dz, Blocks.AIR);
        for (int k = 1; k <= SHAFT; k++) site.set(SHAFT_X + 1, y - k, z, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        for (int x : new int[] {BOARDS_X + 1, ROOM_X - 1, ROOM_X + 7}) { for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 3; k++) site.set(x, y + k, z + side, Blocks.OAK_FENCE); for (int dz = -1; dz <= 1; dz++) site.set(x, y + 3, z + dz, Blocks.OAK_PLANKS); }
        for (int k = 0; k < 3; k++) for (int dz = -1; dz <= 1; dz++) site.set(BOARDS_X, y + k, z + dz, Blocks.SPRUCE_PLANKS);
        site.wallSign(BOARDS_X - 1, y + 1, z, Direction.WEST, "map.unallocated.boards.0", "map.unallocated.boards.1", "map.unallocated.boards.2");
        // Her camp: a bed, a line of torches, what she had left, and what she wrote on the crate beside it.
        site.set(ROOM_X + 1, y, z + 3, Blocks.BED.pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST).setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        site.set(ROOM_X + 2, y, z + 3, Blocks.BED.pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST).setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        for (int k = 0; k < 4; k++) site.set(ROOM_X + 1 + k, y, z - 3, Blocks.TORCH);
        for (int x : new int[] {85, 97}) site.set(x, y, z - 1, Blocks.TORCH);
        site.set(ROOM_X + 4, y, z + 3, Blocks.BARREL); site.set(ROOM_X + 5, y, z + 3, Blocks.COMPOSTER); site.set(ROOM_X + 6, y, z - 3, Blocks.HAY_BLOCK);
        BlockPos crate = new BlockPos(ROOM_X + 3, y, z + 2); site.set(crate.getX(), y, crate.getZ(), Blocks.BARREL);
        places.put("drift.boards", new BlockPos(BOARDS_X, y, z)); places.put("drift.front", new BlockPos(BOARDS_X - 2, y, z)); places.put("drift.room", new BlockPos(ROOM_X + 3, y, z)); places.put("drift.shaft", new BlockPos(SHAFT_X, y, z - 1)); places.put("table.programs", crate.above());
        // Where, on later visits, the old way down is found buried.
        var fallen = shape.nearest(89, mouth - 13, 833); places.put("mine.buried", BlockPos.containing(fallen.x(), fallen.y() + 0.25, fallen.z()));
    }
    /** A box of air in sound rock, whatever was there. */
    private void hollow(int x0, int x1, int z0, int z1, int y, int high) {
        for (int x = x0; x <= x1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) for (int k = -1; k <= high; k++) {
            boolean inside = z >= z0 && z <= z1 && k >= 0 && k < high; BlockState now = site.get(x, y + k, z);
            if (inside) site.set(x, y + k, z, Blocks.AIR);
            else if (!now.isSolidRender() && (x > BOARDS_X - 3 || k == -1)) site.set(x, y + k, z, k == -1 ? Site.pick(x, k, z, Blocks.STONE, Blocks.GRAVEL, Blocks.COBBLESTONE) : Site.pick(x, k, z, Blocks.STONE, Blocks.STONE, Blocks.ANDESITE));
        }
    }

    /** What a miner leaves behind. In the repeating stretch every copy has exactly the same things in the same places. */
    private void props() {
        var samples = shape.samples(); double walked = 0, total = 0;
        for (int i = 1; samples.get(i).x() < MineShape.START_X || i < 40; i++) total += Math.hypot(samples.get(i).x() - samples.get(i - 1).x(), samples.get(i).z() - samples.get(i - 1).z());
        for (int i = 1; i < samples.size() && samples.get(i).x() < MineShape.START_X; i++) {
            var a = samples.get(i - 1); var b = samples.get(i); double before = walked; walked += Math.hypot(b.x() - a.x(), b.z() - a.z());
            // Counted from the bottom, so the last one is as far from the first of the repeating stretch as those are from each other.
            int left = (int) ((total - walked + 4) / LIGHT); if (left != (int) ((total - before + 4) / LIGHT) && walked > 8) torch(samples, i, outside(samples, i));
            if (walked > 26 && (int) (before / 11) != (int) (walked / 11)) timber(samples, i);
        }
        track();
        for (int copy = 0; copy < MineShape.COPIES; copy++) {
            int first = samples.size() - 2 * MineShape.PERIOD * (MineShape.COPIES - copy);
            for (int u : new int[] {10, 30}) timber(samples, first + 2 * u);
            // A pair on the outside of each bend: always one in sight ahead and one behind.
            for (int u : new int[] {6, 13, 21, 28, 36}) torch(samples, first + 2 * u, outside(samples, first + 2 * u));
        }
    }
    /** Two posts and a beam, across the way. */
    private void timber(List<MineShape.Sample> samples, int i) {
        // Only where the gallery runs straight along one of the two axes: anywhere else a post would stand in the way.
        int at = -1; for (int near = 0; near < 14 && at < 0; near++) { int j = i + (near % 2 == 0 ? -near / 2 : (near + 1) / 2); if (j < 5 || j + 4 >= samples.size()) continue; var a = samples.get(j - 4); var c = samples.get(j + 4); double dx = Math.abs(c.x() - a.x()), dz = Math.abs(c.z() - a.z()); if (Math.min(dx, dz) < Math.max(dx, dz) * 0.3) at = j; }
        if (at < 0) return;
        var s = samples.get(at); boolean alongX = Math.abs(samples.get(at + 4).x() - samples.get(at - 4).x()) >= Math.abs(samples.get(at + 4).z() - samples.get(at - 4).z());
        int x = (int) Math.floor(s.x()), y = (int) Math.floor(s.y() + 0.25), z = (int) Math.floor(s.z());
        for (int way = -1; way <= 1; way += 2) {
            int side = 2; while (side < 4 && !site.get(x + (alongX ? 0 : way * (side + 1)), y + 1, z + (alongX ? way * (side + 1) : 0)).isSolidRender()) side++;
            for (int k = 0; k < 3; k++) site.set(x + (alongX ? 0 : way * side), y + k, z + (alongX ? way * side : 0), Blocks.OAK_FENCE);
            for (int j = 0; j <= side; j++) site.set(x + (alongX ? 0 : way * j), y + 3, z + (alongX ? way * j : 0), Blocks.OAK_PLANKS);
        }
    }
    /** An old track along the level stretch, with sleepers missing: the same in every copy. */
    private void track() {
        List<int[]> cells = new ArrayList<>();
        for (double u = 0; u < MineShape.PERIOD * MineShape.COPIES; u += 0.05) {
            int x = (int) Math.floor(MineShape.START_X + u), z = (int) Math.floor(MineShape.START_Z + MineShape.offset(u)); int[] last = cells.isEmpty() ? null : cells.getLast();
            if (last != null && last[0] == x && last[1] == z) continue;
            if (last != null && last[0] != x && last[1] != z) cells.add(new int[] {last[0], z});
            cells.add(new int[] {x, z});
        }
        for (int i = 1; i + 1 < cells.size(); i++) {
            int[] a = cells.get(i - 1), c = cells.get(i), b = cells.get(i + 1); if (Site.hash(MineShape.canonical(c[0]), 12, c[1]) < 0.14) continue;
            boolean west = a[0] < c[0] || b[0] < c[0], east = a[0] > c[0] || b[0] > c[0], north = a[1] < c[1] || b[1] < c[1], south = a[1] > c[1] || b[1] > c[1];
            RailShape shape = west && east ? RailShape.EAST_WEST : north && south ? RailShape.NORTH_SOUTH : south && east ? RailShape.SOUTH_EAST : south && west ? RailShape.SOUTH_WEST : north && west ? RailShape.NORTH_WEST : RailShape.NORTH_EAST;
            if (site.get(c[0], MineShape.START_Y, c[1]).isAir()) site.set(c[0], MineShape.START_Y, c[1], Blocks.RAIL.defaultBlockState().setValue(BlockStateProperties.RAIL_SHAPE, shape));
        }
    }
    /** Whether the outer side of the bend is on the left: from there a light is seen from further away. */
    private static boolean outside(List<MineShape.Sample> samples, int i) {
        var a = samples.get(Math.max(0, i - 6)); var b = samples.get(i); var c = samples.get(Math.min(samples.size() - 1, i + 6)); return (b.x() - a.x()) * (c.z() - b.z()) - (b.z() - a.z()) * (c.x() - b.x()) < 0;
    }
    /** One torch beside the way, as near to the wished spot as there is flat rock to stand on. */
    private void torch(java.util.List<MineShape.Sample> samples, int i, boolean left) {
        for (int near = 0; near < 16; near++) {
            int at = i + (near % 2 == 0 ? -near / 2 : (near + 1) / 2); // half a block further on, half a block back, and so on
            for (int side = 0; side < 2; side++) for (double in = 0.9; samples.get(at).r() - in > 1.2; in += 0.5) if (wall(samples.get(at), samples.get(at - 1), left == (side == 0), in, Blocks.TORCH)) return;
        }
        throw new IllegalStateException("No place for a torch at " + samples.get(i));
    }
    /** From anywhere in the gallery the next light is in sight, down and up, and the step back of one period cannot be seen. */
    static void check(ServerLevel level, MineShape shape, String world, List<String> missing) {
        var samples = shape.samples(); List<BlockPos> lights = new ArrayList<>(); List<Integer> where = new ArrayList<>(); var first = samples.getFirst();
        for (BlockPos p : BlockPos.betweenClosed(56, MineShape.START_Y - 2, 800, MineShape.START_X + MineShape.PERIOD * MineShape.COPIES, (int) first.y() + 6, 886)) {
            BlockState state = level.getBlockState(p); if (!state.is(Blocks.LANTERN) && !state.is(Blocks.SOUL_LANTERN) && !state.is(Blocks.TORCH) && !state.is(Blocks.WALL_TORCH)) continue;
            int best = 0; Vec3 at = Vec3.atCenterOf(p); for (int i = 0; i < samples.size(); i++) if (far(samples.get(i), at) < far(samples.get(best), at)) best = i;
            if (far(samples.get(best), at) < 36) { lights.add(p.immutable()); where.add(best); }
        }
        for (int i = 1; samples.get(i).x() <= MineShape.WRAP_X; i++) for (int side = -1; side <= 1; side++) {
            var s = samples.get(i); var b = samples.get(i - 1); double dx = s.x() - b.x(), dz = s.z() - b.z(), len = Math.max(0.01, Math.hypot(dx, dz)); boolean down = false, up = i < 16;
            Vec3 eye = new Vec3(s.x() - dz / len * side, s.y() + 1.62, s.z() + dx / len * side);
            for (int k = 0; k < lights.size() && !(down && up); k++) {
                int on = where.get(k) - i; if (Math.abs(on) < 4 || (on > 0 ? down : up) || eye.distanceTo(Vec3.atCenterOf(lights.get(k))) > 30) continue;
                var hit = level.clip(new ClipContext(eye, Vec3.atCenterOf(lights.get(k)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(lights.get(k))) { if (on > 0) down = true; else up = true; }
            }
            if (!down || !up) missing.add("no light in sight " + world + (down ? " going up from " : " going down from ") + BlockPos.containing(eye).toShortString());
        }
        if (!world.equals("above")) return;
        int here = (int) MineShape.WRAP_X - MineShape.PERIOD;
        for (BlockPos p : BlockPos.betweenClosed(here - 32, MineShape.START_Y - 2, MineShape.START_Z - 13, here + 32, MineShape.START_Y + 6, MineShape.START_Z + 13)) {
            var s = shape.nearest(p.getX() + 0.5, p.getY(), p.getZ() + 0.5); if (s == null || Math.hypot(p.getX() + 0.5 - s.x(), p.getZ() + 0.5 - s.z()) > s.r() + 3) continue;
            if (level.getBlockState(p) != level.getBlockState(p.east(MineShape.PERIOD))) missing.add("the repeating stretch differs at " + p.toShortString());
        }
    }
    private static double far(MineShape.Sample s, Vec3 p) { return p.distanceToSqr(s.x(), s.y(), s.z()); }

    private boolean wall(MineShape.Sample at, MineShape.Sample before, boolean left, double in, Block block) {
        double dx = at.x() - before.x(), dz = at.z() - before.z(), len = Math.max(0.01, Math.hypot(dx, dz)); int side = left ? 1 : -1;
        int x = (int) Math.floor(at.x() - dz / len * side * (at.r() - in)), z = (int) Math.floor(at.z() + dx / len * side * (at.r() - in));
        int y = (int) Math.floor(at.y() + 0.25);
        for (int k = 3; k >= -2; k--) if (site.get(x, y + k, z).isAir() && site.get(x, y + k - 1, z).isSolidRender()) { site.set(x, y + k, z, block); return true; }
        return false;
    }
}
