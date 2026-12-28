package org.unallocated.route;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;


/** What ValleCraft gives everyone who joins, like any public server. */
final class Welcome {
    private Welcome() {}
    private static List<String> arrival(MinecraftServer server) {
        try { return Files.readAllLines(server.getWorldPath(LevelResource.ROOT).resolve("unallocated-arrival.txt")); } catch (IOException e) { return List.of("", "", ""); }
    }
    static void first(MinecraftServer server, ServerPlayer p) {
        boolean kit = false; for (int i = 0; i < p.getInventory().getContainerSize(); i++) kit |= p.getInventory().getItem(i).is(Items.SPYGLASS);
        if (kit) return;
        p.getInventory().add(named(Items.NETHER_STAR, "item.unallocated.selector")); p.getInventory().add(named(Items.SPYGLASS, "item.unallocated.spyglass"));
        p.getInventory().add(Books.book("ValleCraft", "Staff", "book.unallocated.rules.", 2));
        boolean returning = arrival(server).size() > 2 && arrival(server).get(2).equals("returning");
        Say.title(p, Component.literal("ValleCraft Network"), Component.translatable("welcome.unallocated.back", p.getGameProfile().name()), 60);
        Say.line(p, "welcome.unallocated.0", Say.CYAN); Say.line(p, "welcome.unallocated.1", Say.CYAN);
        if (returning) { FakeRoster.echo(p); Say.line(p, "welcome.unallocated.returning", Say.CYAN, p.getGameProfile().name()); }
    }
    private static ItemStack named(net.minecraft.world.item.Item item, String key) { ItemStack stack = new ItemStack(item); stack.set(DataComponents.ITEM_NAME, Component.translatable(key)); return stack; }
    static void selector(ServerPlayer p) {
        Say.line(p, "welcome.unallocated.survival", Say.GREEN); Say.line(p, "welcome.unallocated.offline", Say.GREY, Component.translatable("map.unallocated.minigames"));
        Say.line(p, "welcome.unallocated.offline", Say.GREY, Component.translatable("map.unallocated.plots")); Say.raw(p, "UNALLOCATED", Say.RED);
    }
    /** The board on the right, which in the corrupted copy no longer agrees with itself. */
    /** Everyone has left: the count says so. */
    static void alone(MinecraftServer server) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "scoreboard players display name row1 vc {translate:\"score.unallocated.online_alone\"}");
    }
    static void sidebar(MinecraftServer server, ServerPlayer p, boolean corrupted) {
        String[] rows = corrupted ? new String[] {"score.unallocated.mode", "score.unallocated.online_heap", "score.unallocated.rank_subject", "score.unallocated.address"}
            : new String[] {"score.unallocated.mode", "score.unallocated.online", arrival(server).getFirst().equals("former") ? "score.unallocated.rank_helper" : "score.unallocated.rank", "score.unallocated.address"};
        var source = server.createCommandSourceStack().withSuppressedOutput(); var commands = server.getCommands();
        commands.performPrefixedCommand(source, "scoreboard objectives add vc dummy");
        commands.performPrefixedCommand(source, "scoreboard objectives modify vc displayname {translate:\"" + (corrupted ? "score.unallocated.heap_title" : "score.unallocated.title") + "\"}");
        commands.performPrefixedCommand(source, "scoreboard objectives modify vc numberformat blank"); commands.performPrefixedCommand(source, "scoreboard objectives setdisplay sidebar vc");
        for (int i = 0; i < rows.length; i++) {
            commands.performPrefixedCommand(source, "scoreboard players set row" + i + " vc " + (rows.length - i));
            commands.performPrefixedCommand(source, "scoreboard players display name row" + i + " vc {translate:\"" + rows[i] + "\"}");
        }
    }
}
