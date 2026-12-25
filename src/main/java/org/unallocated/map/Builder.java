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
        int blocks = new Pocket(site, pocket, new MineShape(places.get("mine.mouth").getY())).build(); log("pocket blocks=" + blocks, start);
        if (System.getProperty("unallocated.map.picture") != null) { picture(level, "town"); picture(pocket, "pocket"); }
        // In the corrupted copy a hollow with no way out falls into the void, which always gives the player back.
        for (int round = 0; round < 6; round++) {
            var hollows = under(pocket).traps(places.get("spawn")); if (hollows.isEmpty()) break;
            for (BlockPos p : hollows) for (int y = 2; y > -30; y--) pocket.setBlock(p.above(y), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Site.FLAGS);
            log("hollows=" + hollows.size(), start);
        }
        check(level, pocket, places); log("walked", start);
        configure(server, places.get("spawn"));
        places.forEach((name, pos) -> UnallocatedMod.LOGGER.info("UNALLOCATED place {} = {}", name, pos.toShortString()));
        return places;
    }
    private static Walk under(ServerLevel pocket) {
        return new Walk(pocket, -150, 280, 690, 910).from(new BlockPos(MineShape.START_X + 30, MineShape.START_Y, (int) (MineShape.START_Z + MineShape.offset(30))));
    }
    private static Walk town(ServerLevel level, Map<String, BlockPos> places) { return new Walk(level, -145, 128, 695, 905).from(places.get("spawn")); }
    /** The map does not ship unless a player can walk the whole story in it. */
    private static void check(ServerLevel level, ServerLevel pocket, Map<String, BlockPos> places) {
        var above = new LinkedHashMap<>(places); above.keySet().removeIf(name -> name.startsWith("soul.") || name.equals("self"));
        above.put("mine.loop", new BlockPos(MineShape.START_X + 14, MineShape.START_Y, (int) (MineShape.START_Z + MineShape.offset(14))));
        Walk town = town(level, places);
        Walk below = under(pocket);
        var under = new LinkedHashMap<String, BlockPos>(); for (String name : java.util.List.of("mine.end", "mine.mouth", "self", "self.road", "plaza.gate", "spawn", "tower.clock", "tower.watch")) under.put(name, places.get(name));
        var missing = new java.util.ArrayList<String>(); town.unreachable(above).forEach(n -> missing.add("above " + n)); below.unreachable(under).forEach(n -> missing.add("below " + n));
        var easy = new LinkedHashMap<String, BlockPos>(); for (String name : java.util.List.of("noor.house", "noor.diary", "mine.mouth", "mine.inside", "mine.end")) easy.put(name, places.get(name));
        new Walk(level, -145, 128, 695, 905).noJump().from(places.get("spawn")).unreachable(easy).forEach(n -> missing.add("without jumping " + n));
        UnallocatedMod.LOGGER.info("UNALLOCATED walk above={} below={}", town.size(), below.size());
        if (!missing.isEmpty()) throw new IllegalStateException("Cannot be reached on foot: " + missing);
    }
    private static void log(String part, long start) { UnallocatedMod.LOGGER.info("UNALLOCATED map {} t={}s", part, (System.currentTimeMillis() - start) / 1000); }

    private static void configure(MinecraftServer server, BlockPos spawn) {
        var rules = server.getGameRules();
        rules.set(GameRules.SPAWN_MOBS, false, server); rules.set(GameRules.ADVANCE_TIME, false, server);
        rules.set(GameRules.ADVANCE_WEATHER, false, server); rules.set(GameRules.KEEP_INVENTORY, true, server);
        rules.set(GameRules.RESPAWN_RADIUS, 0, server);
        if (server instanceof DedicatedServer dedicated) { dedicated.setDifficulty(Difficulty.NORMAL); dedicated.setGameMode(GameType.ADVENTURE); }
        else { server.setDifficulty(Difficulty.NORMAL, true); server.setDefaultGameType(GameType.ADVENTURE); }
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
