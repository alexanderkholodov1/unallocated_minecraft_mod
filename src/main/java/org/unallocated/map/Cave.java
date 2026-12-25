package org.unallocated.map;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Digs Noor's mine out of the mountain. Texture depends only on the canonical position, so repeated copies are equal. */
final class Cave {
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
        entrance(); props();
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
        for (int k = 0; k < 3; k++) {
            int x = 59 + k * 4; var s = shape.nearest(x, mouth, 814); int z = (int) Math.floor(s.z()), y = (int) Math.floor(s.y() + 0.25);
            frame(x, y, z, 3);
        }
        for (int x = 54; x <= 64; x++) for (int z = 811; z <= 817; z++) for (int y = mouth; y < mouth + 4; y++)
            if (Math.abs(z - 814) < 3 && x < 62) { BlockState b = site.get(x, y, z); if (!b.isAir() && !b.is(Blocks.SPRUCE_LOG) && !b.is(Blocks.SPRUCE_PLANKS) && !b.is(Blocks.LANTERN)) site.set(x, y, z, Blocks.AIR); }
        for (int x = 54; x < 60; x++) for (int z = 812; z <= 816; z++) if (site.get(x, mouth - 1, z).isAir()) site.set(x, mouth - 1, z, Blocks.COARSE_DIRT);
        site.wallSign(58, mouth + 3, 814, Direction.WEST, "map.unallocated.mine.0", "map.unallocated.mine.1", "map.unallocated.mine.2");
    }
    private void frame(int x, int y, int z, int half) {
        for (int side = -half; side <= half; side += 2 * half) for (int k = 0; k < 3; k++) site.set(x, y + k, z + side, Blocks.SPRUCE_LOG);
        for (int j = -half; j <= half; j++) site.set(x, y + 3, z + j, Blocks.SPRUCE_PLANKS);
        site.set(x, y + 2, z - half + 1, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
    }

    /** What a miner leaves behind. In the repeating stretch every copy has exactly the same things in the same places. */
    private void props() {
        var samples = shape.samples(); double walked = 0;
        for (int i = 1; i < samples.size() && samples.get(i).x() < MineShape.START_X; i++) {
            var a = samples.get(i - 1); var b = samples.get(i); double before = walked; walked += Math.hypot(b.x() - a.x(), b.z() - a.z());
            if ((int) (before / 11) != (int) (walked / 11) && walked > 8) lantern(samples, i, (int) (walked / 11) % 2 == 0);
            // Never a stretch of plain black: the rock glows a little where no lantern reaches.
            if ((int) (before / 4) != (int) (walked / 4)) lichen((int) Math.floor(b.x()), (int) Math.round(b.y()), (int) Math.floor(b.z()));
            if ((int) (before / 17) != (int) (walked / 17) && walked > 40) wall(b, a, (int) (walked / 17) % 2 == 1, 0.9, Blocks.COBWEB);
        }
        for (int copy = 0; copy < MineShape.COPIES; copy++) {
            int x0 = MineShape.START_X + copy * MineShape.PERIOD, y = MineShape.START_Y;
            int zA = (int) Math.floor(MineShape.START_Z + MineShape.offset(9.5));
            site.set(x0 + 9, y, zA - 2, Blocks.LANTERN);
            int zB = (int) Math.floor(MineShape.START_Z + MineShape.offset(20.5));
            site.set(x0 + 20, y, zB + 2, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false));
            site.set(x0 + 21, y, zB + 1, Blocks.BARREL);
            // Someone left candles burning on it: this corner is what the player has to recognise.
            site.set(x0 + 21, y + 1, zB + 1, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 4).setValue(BlockStateProperties.LIT, true));
            // Between lanterns the rock itself glows a little, so a wall is always seen as a wall.
            for (int dx : new int[] {3, 15, 25, 37}) lichen(x0 + dx, y, (int) Math.floor(MineShape.START_Z + MineShape.offset(dx + 0.5)) + (dx % 2 == 0 ? 1 : -1));
            site.post(x0 + 19, y, zB - 2, Direction.WEST, "", "|||| |||| ||||", "|||| ||", "");
            int zC = (int) Math.floor(MineShape.START_Z + MineShape.offset(31.5));
            site.set(x0 + 31, y, zC + 2, Blocks.LANTERN); site.set(x0 + 32, y + 2, zC - 1, Blocks.COBWEB);
        }
    }
    private void lichen(int x, int y, int z) {
        for (int k = 2; k >= -2; k--) if (site.get(x, y + k, z).isAir() && site.get(x, y + k - 1, z).isSolidRender()) { site.set(x, y + k, z, Blocks.GLOW_LICHEN.defaultBlockState().setValue(BlockStateProperties.DOWN, true)); return; }
    }
    /** One lantern beside the way, as near to the wished spot as there is flat rock to stand on. */
    private void lantern(java.util.List<MineShape.Sample> samples, int i, boolean left) {
        // The repeating stretch has only its own light, or its first copy would look different from the others.
        if (samples.get(i).x() > MineShape.START_X - 15) return;
        for (int near = 0; near < 16; near++) {
            int at = i + (near % 2 == 0 ? -near / 2 : (near + 1) / 2); // half a block further on, half a block back, and so on
            for (int side = 0; side < 2; side++) for (double in = 0.9; samples.get(at).r() - in > 1.2; in += 0.5) if (wall(samples.get(at), samples.get(at - 1), left == (side == 0), in, Blocks.LANTERN)) return;
        }
        throw new IllegalStateException("No place for a lantern at " + samples.get(i));
    }
    private boolean wall(MineShape.Sample at, MineShape.Sample before, boolean left, double in, Block block) {
        double dx = at.x() - before.x(), dz = at.z() - before.z(), len = Math.max(0.01, Math.hypot(dx, dz)); int side = left ? 1 : -1;
        int x = (int) Math.floor(at.x() - dz / len * side * (at.r() - in)), z = (int) Math.floor(at.z() + dx / len * side * (at.r() - in));
        int y = (int) Math.floor(at.y() + 0.25);
        for (int k = 3; k >= -2; k--) if (site.get(x, y + k, z).isAir() && site.get(x, y + k - 1, z).isSolidRender()) { site.set(x, y + k, z, block); return true; }
        return false;
    }
}
