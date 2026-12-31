package org.unallocated.map;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;
import org.unallocated.UnallocatedMod;
import org.unallocated.content.UnallocatedContent;

/** Authors the shipped world once, on a server made for it. Ordinary worlds are never touched. */
public final class Builder {
    public static final ResourceKey<Level> POCKET = ResourceKey.create(Registries.DIMENSION, UnallocatedContent.id("pocket"));
    private Builder() {}

    /** Builds everything and returns the named places the story needs, with their real heights. */
    public static Map<String, BlockPos> build(MinecraftServer server) {
        ServerLevel level = server.overworld(), pocket = server.getLevel(POCKET);
        if (pocket == null) throw new IllegalStateException("Missing dimension " + POCKET);
        long start = System.currentTimeMillis();
        Map<String, BlockPos> places = new LinkedHashMap<>(); Site site = new Site(level);
        int sealed = site.seal(-150, 130, 690, 910); log("sealed=" + sealed, start);
        new Town(site, places).build(); log("town", start);
        new Cave(site, places).build(); log("mine", start);
        site.finish(); log("shapes", start);
        // Fill the odd pit a player could drop into and not jump out of.
        for (int round = 0; round < 8; round++) {
            var pits = town(level, places).traps(places.get("spawn")); if (pits.isEmpty()) break;
            for (BlockPos pit : pits) site.set(pit.getX(), pit.getY(), pit.getZ(), net.minecraft.world.level.block.Blocks.COARSE_DIRT);
            log("pits=" + pits.size() + " first=" + pits.get(0).toShortString(), start);
        }
        int blocks = new Pocket(site, pocket, new MineShape(places.get("mine.mouth").getY()), places.get("drift.boards").getY()).build(); Lived.leftovers(pocket, places); log("pocket blocks=" + blocks, start);
        if (System.getProperty("unallocated.map.picture") != null) { picture(level, "town"); picture(pocket, "pocket"); }
        // In the corrupted copy a hollow with no way out falls into the void, which always gives the player back.
        for (int round = 0; round < 6; round++) {
            var hollows = under(pocket).traps(places.get("spawn")); if (hollows.isEmpty()) break;
            for (BlockPos p : hollows) for (int y = 2; y > -30; y--) pocket.setBlock(p.above(y), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Site.FLAGS);
            log("hollows=" + hollows.size(), start);
        }
        check(level, pocket, places); log("walked", start);
        Town.life(level, places); log("life", start);
        panes(level);
        configure(server, places.get("spawn"));
        places.forEach((name, pos) -> UnallocatedMod.LOGGER.info("UNALLOCATED place {} = {}", name, pos.toShortString()));
        return places;
    }
    /** A pane joined to nothing, or on one side only, reads as broken glass: the log says where. */
    private static void panes(ServerLevel level) {
        int lone = 0; var where = new java.util.ArrayList<String>();
        for (BlockPos p : BlockPos.betweenClosed(-150, 80, 690, 130, 125, 910)) {
            var state = level.getBlockState(p); if (!state.is(net.minecraft.world.level.block.Blocks.GLASS_PANE)) continue;
            int joined = 0; for (var side : net.minecraft.world.level.block.CrossCollisionBlock.PROPERTY_BY_DIRECTION.values()) if (state.getValue(side)) joined++;
            if (joined < 2) { lone++; if (where.size() < 8) where.add(p.toShortString() + " (" + joined + ")"); }
        }
        UnallocatedMod.LOGGER.info("UNALLOCATED map lone panes={} {}", lone, where);
    }
    static Walk under(ServerLevel pocket) {
        return new Walk(pocket, -150, 280, 690, 910).from(new BlockPos(MineShape.START_X + 30, MineShape.START_Y, (int) (MineShape.START_Z + MineShape.offset(30))));
    }
    static Walk town(ServerLevel level, Map<String, BlockPos> places) { return new Walk(level, -145, 128, 695, 905).from(places.get("spawn")); }
    /** The map does not ship unless a player can walk the whole story in it. */
    private static void check(ServerLevel level, ServerLevel pocket, Map<String, BlockPos> places) {
        var above = new LinkedHashMap<>(places); above.keySet().removeIf(name -> name.startsWith("life.") || name.startsWith("soul.") || name.endsWith(".sign") || name.equals("self") || name.startsWith("table.") || name.startsWith("window.") || name.startsWith("ritual.") || name.startsWith("drift.") && !name.equals("drift.front") || name.startsWith("cabin.") && !name.equals("cabin.front") || name.equals("mine.buried"));
        above.put("mine.loop", new BlockPos(MineShape.START_X + 14, MineShape.START_Y, (int) (MineShape.START_Z + MineShape.offset(14))));
        Walk town = town(level, places);
        Walk below = under(pocket);
        var under = new LinkedHashMap<String, BlockPos>(); for (String name : java.util.List.of("mine.end", "mine.mouth", "self", "self.road", "drift.front", "kai.spot", "zuri.spot", "noor.spot", "cabin.front", "plaza.gate", "spawn", "tower.clock", "tower.watch")) under.put(name, places.get(name));
        var missing = new java.util.ArrayList<String>(); town.unreachable(above).forEach(n -> missing.add("above " + n)); below.unreachable(under).forEach(n -> missing.add("below " + n));
        var easy = new LinkedHashMap<String, BlockPos>(); for (String name : java.util.List.of("noor.house", "noor.diary", "noor.bed", "mine.mouth", "mine.inside", "mine.end")) easy.put(name, places.get(name));
        new Walk(level, -145, 128, 695, 905).noJump().from(places.get("spawn")).unreachable(easy).forEach(n -> missing.add("without jumping " + n));
        arrow(town, below, places, missing); Town.check(level, places, missing);
        MineShape mine = new MineShape(places.get("mine.mouth").getY()); Cave.check(level, mine, "above", missing); Cave.check(pocket, mine, "below", missing);
        UnallocatedMod.LOGGER.info("UNALLOCATED walk above={} below={}", town.size(), below.size());
        if (!missing.isEmpty() && Boolean.getBoolean("unallocated.map.lenient")) UnallocatedMod.LOGGER.error("UNALLOCATED map would not ship: {}", missing); // to look at what is wrong
        else if (!missing.isEmpty()) throw new IllegalStateException("Cannot be reached on foot: " + missing);
    }
    /** The arrow on screen can be followed from anywhere it is likely to be read. */
    private static void arrow(Walk town, Walk below, Map<String, BlockPos> places, java.util.List<String> missing) {
        Way way = new Way(places); BlockPos house = places.get("noor.house"), diary = places.get("noor.diary"), inside = places.get("mine.inside"), mouth = places.get("mine.mouth");
        java.util.function.BiConsumer<String, String> tell = (name, stop) -> { if (stop != null && !missing.contains("arrow to " + name + " " + stop)) missing.add("arrow to " + name + " " + stop); };
        Vec3 spawn = Vec3.atBottomCenterOf(places.get("spawn"));
        // From every single spot of the first walk: the plaza, the sides of the lantern road and round Noor's house.
        var road = Town.lanternRoad();
        java.util.function.Predicate<BlockPos> firstWalk = p -> Math.abs(p.getY() - house.getY()) <= 9 && (Math.hypot(p.getX() - Town.PLAZA_X, p.getZ() - Town.PLAZA_Z) <= Town.PLAZA_R
            || Math.abs(p.getX() - diary.getX()) <= 17 && Math.abs(p.getZ() - diary.getZ()) <= 15 || road.stream().anyMatch(r -> Math.hypot(p.getX() - r[0], p.getZ() - r[1]) <= 10));
        for (var goal : java.util.Map.of("house", house, "diary", diary, "mine", inside).entrySet()) {
            var strays = town.strays(way, goal.getValue(), true, firstWalk);
            if (!strays.isEmpty()) missing.add("arrow to " + goal.getKey() + " fails from " + strays.size() + " spots: " + strays.subList(0, Math.min(60, strays.size())));
        }
        // The same ground in the rotten copy, where people come out of the mine and look for who is left.
        var lost = below.strays(way, places.get("self"), true, p -> firstWalk.test(p) && p.getX() > places.get("plaza.gate").getX());
        if (!lost.isEmpty()) missing.add("arrow to self fails from " + lost.size() + " spots: " + lost.subList(0, Math.min(60, lost.size())));
        for (double z = -6; z <= 6; z += 2) tell.accept("house", town.follow(way, spawn.add(0, 0, z), house, true));
        // All round Noor's house and inside it.
        for (int x = -8; x <= 18; x += 2) for (int z = -14; z <= 14; z += 2) { Vec3 near = Vec3.atBottomCenterOf(house.offset(x, 0, z)); tell.accept("diary", town.follow(way, near, diary, true)); tell.accept("mine", town.follow(way, near, inside, true)); }
        // The bed it points to, from every spot of the first walk.
        BlockPos hers = places.get("noor.bed");
        var astray = town.strays(way, hers, true, firstWalk);
        if (!astray.isEmpty()) missing.add("arrow to the bed fails from " + astray.size() + " spots: " + astray.subList(0, Math.min(60, astray.size())));
        for (var s : new MineShape(mouth.getY()).samples()) {
            tell.accept("way out", below.follow(way, new Vec3(s.x(), s.y(), s.z()), mouth, false));
            if (s.x() < MineShape.WRAP_X - MineShape.PERIOD) tell.accept("way on", below.follow(way, new Vec3(s.x(), s.y(), s.z()), MineShape.along(1.5 * MineShape.PERIOD), true));
            if (s.x() < inside.getX()) tell.accept("mine", town.follow(way, new Vec3(s.x(), s.y(), s.z()), inside, true));
        }
        for (double side = -1; side <= 1; side += 0.5) for (var walk : java.util.List.of(new Object[] {"house", town, spawn, house}, new Object[] {"diary", town, Vec3.atBottomCenterOf(house), diary},
 new Object[] {"Noor's bed", town, Vec3.atBottomCenterOf(house), hers}, new Object[] {"mine", town, Vec3.atBottomCenterOf(places.get("noor.back")), inside}, new Object[] {"self", below, Vec3.atBottomCenterOf(mouth), places.get("self")})) {
            var swings = ((Walk) walk[1]).swings(way, ((Vec3) walk[2]).add(0, 0, side), (BlockPos) walk[3], true);
            if (!swings.isEmpty()) missing.add("arrow to " + walk[0] + " swings about: " + swings.subList(0, Math.min(12, swings.size())));
        }
    }
    private static void log(String part, long start) { UnallocatedMod.LOGGER.info("UNALLOCATED map {} t={}s", part, (System.currentTimeMillis() - start) / 1000); }

    private static void configure(MinecraftServer server, BlockPos spawn) {
        var rules = server.getGameRules();
        rules.set(GameRules.SPAWN_MOBS, false, server); rules.set(GameRules.ADVANCE_TIME, false, server);
        rules.set(GameRules.ADVANCE_WEATHER, false, server); rules.set(GameRules.KEEP_INVENTORY, true, server);
        rules.set(GameRules.RESPAWN_RADIUS, 0, server);
        if (server instanceof DedicatedServer dedicated) { dedicated.setDifficulty(Difficulty.NORMAL); dedicated.setGameMode(GameType.SURVIVAL); }
        else { server.setDifficulty(Difficulty.NORMAL, true); server.setDefaultGameType(GameType.SURVIVAL); }
        server.setRespawnData(LevelData.RespawnData.of(Level.OVERWORLD, spawn, -90, 0));
        var source = server.createCommandSourceStack();
        server.getCommands().performPrefixedCommand(source, "time set 12300");
        server.getCommands().performPrefixedCommand(source, "weather clear");
    }

    /** Authoring aid: writes what each world looks like from above as "color,height" rows. */
    private static void picture(ServerLevel level, String name) {
        var rows = new java.util.ArrayList<String>();
        for (int z = 690; z <= 920; z++) {
            var row = new StringBuilder();
            for (int x = -150; x <= 130; x++) {
                level.getChunk(x >> 4, z >> 4);
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) - 1; BlockPos pos = new BlockPos(x, y, z);
                row.append(y < level.getMinY() ? "0:0" : level.getBlockState(pos).getMapColor(level, pos).col + ":" + y).append(' ');
            }
            rows.add(row.toString());
        }
        try { java.nio.file.Files.write(java.nio.file.Path.of("map-" + name + ".txt"), rows); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
}
