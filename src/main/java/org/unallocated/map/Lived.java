package org.unallocated.map;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import org.unallocated.content.UnallocatedContent;

/**
 * What four people leave around themselves in two years of playing: where they sat together, what each was in the middle of, the animals they kept. Whatever a
 * note or a sign speaks of stands here: Zuri's jumps, Noor's garden, Kai's dog. Only things with an owner and a use are placed.
 */
public final class Lived {
    /** Tag of the dog that waits for Kai. */
    public static final String DOG = "unallocated.dog";
    private static final int PIGS_X = -22, HENS_X = -8, PENS_Z = 836, SHEEP_X = 6, SHEEP_Z = 838;
    private final Site site; private final Town town;
    Lived(Site site, Town town) { this.site = site; this.town = town; }

    // ------------------------------------------------------------------ before the land is eased
    /** Fenced ground for the animals, so that they are not in the wheat. */
    void pens() { pen(PIGS_X, PENS_Z, 9, 7); pen(HENS_X, PENS_Z, 9, 7); pen(SHEEP_X, SHEEP_Z, 9, 7); }
    private void pen(int x0, int z0, int w, int d) {
        int h = (int) Math.round(site.soft(x0 + w / 2.0, z0 + d / 2.0, 4));
        for (int x = -4; x < w + 4; x++) for (int z = -4; z < d + 4; z++) {
            int px = x0 + x, pz = z0 + z; if (!site.free(px, pz)) continue;
            double out = Math.hypot(Math.max(0, Math.max(-x, x - w + 1)), Math.max(0, Math.max(-z, z - d + 1)));
            if (out > 0) { if (out < 4) site.shoulder(px, pz, h, out / 4); continue; }
            site.take(px, pz); boolean rim = x == 0 || z == 0 || x == w - 1 || z == d - 1;
            site.column(px, pz, h, rim ? Blocks.GRASS_BLOCK : Site.pick(px, 4, pz, Blocks.GRASS_BLOCK, Blocks.GRASS_BLOCK, Blocks.COARSE_DIRT, Blocks.DIRT_PATH), null);
            if (rim) site.set(px, h + 1, pz, z == 0 && x == w / 2 ? Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH) : Blocks.OAK_FENCE.defaultBlockState());
        }
        site.set(x0 + 1, h + 1, z0 + d - 2, Blocks.HAY_BLOCK); site.set(x0 + 2, h + 1, z0 + d - 2, Blocks.COMPOSTER);
    }

    // ------------------------------------------------------------------ the square
    /** Where they met: a fire with a seat for each, the board where they left word, and Zuri's stall. All of it to the south, off the way to Noor's. */
    void square() {
        int cx = Town.PLAZA_X, cz = 814, y = town.feet(cx, cz).getY();
        site.set(cx, y, cz, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
        for (Direction d : Direction.Plane.HORIZONTAL) seat(cx + 2 * d.getStepX(), cz + 2 * d.getStepZ(), d);
        BlockPos crate = town.feet(cx + 2, cz + 2); site.set(crate.getX(), crate.getY(), crate.getZ(), Blocks.BARREL);
        for (int z : new int[] {792, 793}) seat(-38, z, Direction.EAST);
        // The board faces whoever comes from the spawn.
        int bx = -40, by = town.feet(bx, 808).getY();
        for (int z = 806; z <= 810; z++) {
            for (int k = 0; k <= 2; k++) site.set(bx, by + k, z, z == 806 || z == 810 ? Blocks.SPRUCE_LOG : Blocks.SPRUCE_PLANKS);
            site.set(bx, by + 3, z, Blocks.OAK_SLAB);
        }
        String[] who = {"sunday", "roof", "days"}; int[][] where = {{809, 2}, {808, 1}, {807, 2}};
        for (int i = 0; i < who.length; i++) { String key = "map.unallocated.board." + who[i] + "."; site.wallSign(bx - 1, by + where[i][1], where[i][0], Direction.WEST, key + 0, key + 1, key + 2, key + 3); }
        // What grew too much is given away.
        int sx = -61, sz = 810, sy = town.feet(sx + 1, sz).getY();
        for (int x = 0; x <= 2; x++) for (int z = 0; z <= 2; z++) {
            if (x != 1 && z != 1) for (int k = 0; k < 3; k++) site.set(sx + x, sy + k, sz + z, Blocks.OAK_FENCE);
            site.set(sx + x, sy + 3, sz + z, Blocks.WOOL.pick(x % 2 == 0 ? DyeColor.ORANGE : DyeColor.WHITE));
        }
        town.kept(new BlockPos(sx + 1, sy, sz), Direction.NORTH, 1, new ItemStack(Items.CARROT, 12), 4, new ItemStack(Items.BREAD, 3), 9, new ItemStack(Items.CARROT, 7), 16, new ItemStack(Items.WHEAT, 5));
        site.wallSign(sx + 1, sy + 3, sz - 1, Direction.NORTH, "map.unallocated.stall.0", "map.unallocated.stall.1", "map.unallocated.stall.2", "");
        tree(-36, 813); tree(-63, 789);
    }
    /** A stair to sit on, its back to that side. */
    private void seat(int x, int z, Direction back) { BlockPos at = town.feet(x, z); site.set(x, at.getY(), z, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, back)); }
    /** Planted by somebody, in a square of earth of its own. */
    private void tree(int x, int z) {
        BlockPos at = town.feet(x, z); int y = at.getY(); BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) site.set(x + dx, y - 1, z + dz, dx == 0 && dz == 0 ? Blocks.DIRT : Blocks.GRASS_BLOCK);
        for (int k = 2; k <= 5; k++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int r = k < 4 ? 2 : 1; if (Math.abs(dx) > r || Math.abs(dz) > r || Math.abs(dx) == r && Math.abs(dz) == r && (k > 4 || Site.hash(x + dx, k, z + dz) < 0.6)) continue; site.set(x + dx, y + k, z + dz, leaves);
        }
        for (int k = 0; k <= 4; k++) site.set(x, y + k, z, Blocks.OAK_LOG);
    }

    // ------------------------------------------------------------------ each house
    void house(Town.House h) {
        switch (h.owner) { case "Kai" -> kai(h); case "Zuri" -> zuri(h); case "Noor" -> noor(h); case "cabin" -> { } default -> yours(h); } if (!h.owner.equals("Noor") && !h.owner.equals("cabin")) h.path();
    }
    /** Even ground in front of or beside a house, for something to stand on; false where a road runs. */
    private boolean flat(Town.House h, int u, int v, Block top) {
        int x = h.x(u, v), z = h.z(u, v); if (!site.free(x, z)) return false; site.take(x, z); site.column(x, z, h.base, top, null); return true;
    }
    private void put(Town.House h, int u, int v, Block... pile) { if (flat(h, u, v, Blocks.COARSE_DIRT)) for (int k = 0; k < pile.length; k++) h.put(u, 1 + k, v, pile[k]); }

    /** He digs, smelts, and mends machines. His dog has a house before he has a kitchen. */
    private void kai(Town.House h) {
        put(h, -2, -1, Blocks.COBBLESTONE, Blocks.COBBLESTONE); put(h, -3, -1, Blocks.COBBLESTONE); put(h, -2, 0, Blocks.COBBLESTONE, Blocks.COBBLESTONE, Blocks.COBBLESTONE); put(h, -3, 0, Blocks.CHEST);
        int w = h.w; BlockState roof = Blocks.SPRUCE_SLAB.defaultBlockState();
        if (flat(h, w + 1, 0, Blocks.COARSE_DIRT)) {
            for (int u = w; u <= w + 2; u++) for (int v = 0; v <= 1; v++) { flat(h, u, v, Blocks.COARSE_DIRT); if (u != w + 1 || v == 1) h.put(u, 1, v, Blocks.OAK_PLANKS); h.put(u, 2, v, roof); }
            h.put(w + 1, 1, 0, Blocks.CARPET.pick(DyeColor.RED)); flat(h, w + 2, -1, Blocks.GRASS_BLOCK);
            site.wallSign(h.x(w + 2, -1), h.base + 1, h.z(w + 2, -1), h.front, "map.unallocated.dog.0", "map.unallocated.dog.1", "map.unallocated.dog.2", "");
        }
        if (h.floors < 2) return; // upstairs, the smithy: he makes what the others ask him for
        h.put(w - 2, 5, 3, lit(Blocks.BLAST_FURNACE, h.front)); h.put(w - 2, 5, 4, Blocks.ANVIL.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, h.back)); h.put(w - 2, 5, h.d - 2, Blocks.COAL_BLOCK); h.put(w - 3, 5, h.d - 2, Blocks.RAW_IRON_BLOCK); h.put(3, 6, 2, Blocks.LANTERN);
    }
    /** She cannot stand at a door: a target, a slime pad, and a way up to her roof with a record to beat. */
    private void zuri(Town.House h) {
        int door = h.w / 2; put(h, door - 5, -3, Blocks.HAY_BLOCK, Blocks.TARGET);
        for (int u = -4; u <= -3; u++) for (int v = 1; v <= 2; v++) if (flat(h, u, v, Blocks.SLIME_BLOCK)) h.put(u, 0, v, Blocks.SLIME_BLOCK);
        int[][] jumps = {{1, 0, 1}, {3, 2, 2}, {1, 4, 3}}; for (int[] j : jumps) if (flat(h, h.w + j[0], j[1], Blocks.GRASS_BLOCK)) for (int k = 1; k <= j[2]; k++) h.put(h.w + j[0], k, j[1], k == j[2] ? Blocks.CONCRETE.pick(DyeColor.ORANGE) : Blocks.DARK_OAK_LOG);
        if (flat(h, h.w + 1, -1, Blocks.GRASS_BLOCK)) site.post(h.x(h.w + 1, -1), h.base + 1, h.z(h.w + 1, -1), h.front, "map.unallocated.jumps.0", "map.unallocated.jumps.1", "map.unallocated.jumps.2", "map.unallocated.jumps.3");
    }
    /** Nobody lives here, and it is not abandoned: the grass has grown, and somebody has brought flowers and a cake. */
    private void yours(Town.House h) {
        int door = h.w / 2;
        for (int u = -2; u < h.w + 2; u++) for (int v = -3; v <= -1; v++) { double some = Site.hash(h.x(u, v), 9, h.z(u, v)); if (some > 0.62 || Math.abs(u - door) < 2 || u == door + 2 || !site.free(h.x(u, v), h.z(u, v))) continue; BlockPos at = town.feet(h.x(u, v), h.z(u, v)); if (site.get(at.getX(), at.getY() - 1, at.getZ()).is(Blocks.GRASS_BLOCK) && site.get(at.getX(), at.getY(), at.getZ()).isAir()) site.set(at.getX(), at.getY(), at.getZ(), some < 0.4 ? Blocks.SHORT_GRASS : Blocks.FERN); }
        for (int side = -1; side <= 1; side += 2) put(h, door + side, -1, side < 0 ? Blocks.POTTED_CORNFLOWER : Blocks.POTTED_WHITE_TULIP);
        h.put(door + 1, 1, h.d - 2, Blocks.BARREL); h.put(door + 1, 2, h.d - 2, Blocks.CANDLE_CAKE); h.put(door - 1, 1, h.d - 2, Blocks.POTTED_OXEYE_DAISY);
    }
    /** Flowers on both sides of her door, a hive, and rows of carrots for whoever passes. */
    private void noor(Town.House h) {
        int m = h.w / 2; for (int side = -1; side <= 1; side += 2) { BlockPos at = town.feet(h.x(m + 3 * side, -1), h.z(m + 3 * side, -1)); if (site.get(at.getX(), at.getY(), at.getZ()).isAir()) site.set(at.getX(), at.getY(), at.getZ(), side < 0 ? Blocks.POTTED_ALLIUM : Blocks.POTTED_AZURE_BLUET); }
        BlockState soil = Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7);
        for (int v = 1; v <= 3; v++) for (int u = -6; u <= -3; u++) if (flat(h, u, v, Blocks.FARMLAND)) { if (u == -5 && v == 2) { h.put(u, 0, v, Blocks.WATER.defaultBlockState()); continue; } h.put(u, 0, v, soil); h.put(u, 1, v, Blocks.CARROTS.defaultBlockState().setValue(BlockStateProperties.AGE_7, v % 2 == 0 ? 7 : 5)); }
        for (int v = 5; v <= 7; v++) if (flat(h, -3, v, Blocks.GRASS_BLOCK)) { if (v == 6) { h.put(-3, 1, v, Blocks.BEEHIVE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, h.front)); town.places.put("life.hive", new BlockPos(h.x(-3, v), h.base + 1, h.z(-3, v))); } else h.put(-3, 1, v, v == 5 ? Blocks.POPPY : Blocks.CORNFLOWER); }
    }
    private static BlockState lit(Block furnace, Direction facing) { return furnace.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(BlockStateProperties.LIT, true); }

    // ------------------------------------------------------------------ in the copy
    /**
     * What the recordings still touch there: the block Kai sets for ever, the front of his house that Zuri knocks at, standing where no house is, and the piece
     * of wall Noor walks against. Copied on their own and put down in the wrong place, as everything else.
     */
    static void leftovers(ServerLevel pocket, Map<String, BlockPos> places) {
        // The seats round the fire did not come over: people have to run here.
        for (BlockPos at : BlockPos.betweenClosed(Town.PLAZA_X - 3, 80, 811, Town.PLAZA_X + 3, 98, 817)) if (pocket.getBlockState(at).is(Blocks.SPRUCE_STAIRS) || pocket.getBlockState(at).is(Blocks.BARREL)) pocket.setBlock(at, Blocks.AIR.defaultBlockState(), Site.FLAGS);
        BlockPos kai = places.get("kai.spot"), zuri = places.get("zuri.spot"), noor = places.get("noor.spot");
        on(pocket, kai.north(), Blocks.COBBLESTONE.defaultBlockState()); on(pocket, kai.offset(1, 0, -1), Blocks.COBBLESTONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState());
        // No lamp stands where one of them walks: it would climb it.
        for (BlockPos who : new BlockPos[] {kai, zuri, noor}) for (BlockPos at : BlockPos.betweenClosed(who.offset(-7, -2, -4), who.offset(7, 7, 4))) {
            BlockState is = pocket.getBlockState(at); if (is.is(Blocks.SOUL_LANTERN) && !is.getValue(BlockStateProperties.HANGING)) for (BlockPos post = at.immutable(); pocket.getBlockState(post).is(Blocks.SOUL_LANTERN) || pocket.getBlockState(post).is(net.minecraft.tags.BlockTags.FENCES) || pocket.getBlockState(post).is(net.minecraft.tags.BlockTags.WALLS); post = post.below()) pocket.setBlock(post, Blocks.AIR.defaultBlockState(), Site.FLAGS);
        }
        // Two walls of a corner that is not there, and a doorstep with nobody's house behind it.
        BlockState brick = Blocks.STONE_BRICKS.defaultBlockState();
        for (int k = -2; k <= 1; k++) for (BlockPos at : new BlockPos[] {zuri.offset(-3, 0, k), zuri.offset(k - 1, 0, -2)}) { int y = top(pocket, at), high = k == -2 || k == -1 ? 3 : 2; for (int up = 0; up < high; up++) pocket.setBlock(new BlockPos(at.getX(), y + up, at.getZ()), brick, Site.FLAGS); }
        BlockState post = Blocks.OAK_LOG.defaultBlockState(); BlockPos sill = noor.offset(0, 0, 3); int y = top(pocket, sill);
        for (int dx = -1; dx <= 1; dx++) for (int k = 0; k < 3; k++) if (dx != 0 || k == 2) pocket.setBlock(new BlockPos(sill.getX() + dx, y + k, sill.getZ()), post, Site.FLAGS);
        for (int dx = -2; dx <= 2; dx++) if (dx != 0) { BlockPos at = noor.offset(dx, 0, 2); int f = top(pocket, at); if (pocket.getBlockState(new BlockPos(at.getX(), f - 1, at.getZ())).is(Blocks.GRASS_BLOCK)) pocket.setBlock(new BlockPos(at.getX(), f, at.getZ()), Blocks.POPPY.defaultBlockState(), Site.FLAGS); }
    }
    /** Named on an anvil and enchanted, as a prize is. */
    public static ItemStack trophy(ServerLevel level) {
        ItemStack bow = new ItemStack(Items.BOW); bow.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.translatable("item.unallocated.arena.bow")); bow.setDamageValue(21);
        bow.enchant(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.PUNCH), 1); return bow;
    }
    private static void on(ServerLevel level, BlockPos near, BlockState... pile) { int y = top(level, near); for (int k = 0; k < pile.length; k++) level.setBlock(new BlockPos(near.getX(), y + k, near.getZ()), pile[k], Site.FLAGS); }
    /** The first free block over the ground near that height. */
    private static int top(ServerLevel level, BlockPos near) {
        int y = near.getY() + 3; while (y > near.getY() - 5 && level.getBlockState(new BlockPos(near.getX(), y - 1, near.getZ())).getCollisionShape(level, near).isEmpty()) y--;
        return y;
    }

    // ------------------------------------------------------------------ animals
    static void animals(ServerLevel level, Map<String, BlockPos> places) {
        DyeColor[] wool = {DyeColor.WHITE, DyeColor.WHITE, DyeColor.BLACK};
        for (int i = 0; i < 3; i++) {
            put(level, EntityTypes.PIG.create(level, EntitySpawnReason.STRUCTURE), PIGS_X + 3 + 2 * i, PENS_Z + 2 + i % 2 * 2, i); put(level, EntityTypes.CHICKEN.create(level, EntitySpawnReason.STRUCTURE), HENS_X + 3 + 2 * i, PENS_Z + 2 + i % 2 * 2, i);
            var sheep = EntityTypes.SHEEP.create(level, EntitySpawnReason.STRUCTURE); if (sheep != null) sheep.setColor(wool[i]); put(level, sheep, SHEEP_X + 3 + 2 * i, SHEEP_Z + 2 + i % 2 * 2, i);
        }
        BlockPos hive = places.get("life.hive");
        if (hive != null) for (int i = 0; i < 2; i++) {
            var bee = EntityTypes.BEE.create(level, EntitySpawnReason.STRUCTURE); if (bee == null) continue; bee.setHivePos(hive);
            bee.snapTo(hive.getX() + 0.5 - i, hive.getY() + 2, hive.getZ() + 0.5 + i, 0, 0); bee.setPersistenceRequired(); level.addFreshEntity(bee);
        }
        BlockPos mouth = places.get("mine.mouth"); dog(level, mouth.getX() - 1.5, mouth.getY(), mouth.getZ() + 2.4, -90);
    }
    private static void put(ServerLevel level, Animal animal, int x, int z, int i) {
        if (animal == null) return; int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        animal.snapTo(x + 0.5, y, z + 0.5, i * 120, 0); animal.setPersistenceRequired(); level.addFreshEntity(animal);
    }
    /** Kai's dog, sitting where Kai went in. It does not leave, and nothing can happen to it. There is one: any other goes. */
    public static void dog(ServerLevel level, double x, double y, double z, float yaw) {
        for (Entity other : com.google.common.collect.Lists.newArrayList(level.getAllEntities())) if (other.entityTags().contains(DOG)) other.discard();
        var dog = EntityTypes.WOLF.create(level, EntitySpawnReason.STRUCTURE); if (dog == null) return;
        BlockPos.MutableBlockPos under = new BlockPos.MutableBlockPos((int) Math.floor(x), (int) Math.floor(y) + 1, (int) Math.floor(z)); double floor = y;
        for (int i = 0; i < 5; i++, under.move(0, -1, 0)) { var shape = level.getBlockState(under).getCollisionShape(level, under); if (!shape.isEmpty()) { floor = under.getY() + shape.max(Direction.Axis.Y); break; } }
        dog.setTame(true, false); dog.setOrderedToSit(true); dog.setInSittingPose(true); dog.setCustomName(Component.translatable("entity.unallocated.dog")); dog.setPermanentlyInvulnerable(true); dog.setPersistenceRequired(); dog.addTag(DOG);
        dog.snapTo(x, floor, z, yaw, 0); dog.setYHeadRot(yaw); dog.setYBodyRot(yaw); level.addFreshEntity(dog);
    }
}
