package org.unallocated.map2;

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
        new Town(site, places).build(); log("town", start);
        new Cave(site, places).build(); log("mine", start);
        site.finish(); log("shapes", start);
        int blocks = new Pocket(site, pocket, new MineShape(places.get("mine.mouth").getY())).build(); log("pocket blocks=" + blocks, start);
        if (System.getProperty("unallocated.map.picture") != null) { picture(level, "town"); picture(pocket, "pocket"); }
        configure(server, places.get("spawn"));
        places.forEach((name, pos) -> UnallocatedMod.LOGGER.info("UNALLOCATED place {} = {}", name, pos.toShortString()));
        return places;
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
        server.getCommands().performPrefixedCommand(source, "time set 11000");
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
