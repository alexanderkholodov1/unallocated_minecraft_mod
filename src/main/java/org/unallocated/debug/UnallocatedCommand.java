package org.unallocated.debug;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.unallocated.UnallocatedMod;
import org.unallocated.core.CoreRuntime;
import org.unallocated.route.Route;

/** What the death screen sends, and what authoring and tests need. A player never has to type any of these. */
public final class UnallocatedCommand {
    private UnallocatedCommand() {}
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(Commands.literal("unallocated")
            .then(Commands.literal("puppet").executes(c -> { Route.stay(c.getSource().getPlayerOrException()); return 1; }))
            .then(Commands.literal("stuck").executes(c -> { Route.stuck(c.getSource().getPlayerOrException()); return 1; }))
            .then(Commands.literal("arrived").executes(c -> { Route.arrived(c.getSource().getPlayerOrException()); return 1; }))
            .then(Commands.literal("revive").executes(c -> Route.revive(c.getSource().getPlayerOrException()) ? 1 : 0))
            .then(Commands.literal("author").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> {
                try { Route.author(c.getSource().getServer()); return 1; }
                catch (RuntimeException e) { UnallocatedMod.LOGGER.error("UNALLOCATED map authoring failed", e); c.getSource().sendFailure(Component.literal(String.valueOf(e))); return 0; }
            }))
            .then(Commands.literal("go").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).then(Commands.argument("beat", com.mojang.brigadier.arguments.StringArgumentType.word())
                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(Route.BEATS, b))
                .executes(c -> Route.go(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "beat")) ? 1 : 0)))
            .then(Commands.literal("status").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> {
                String report = CoreRuntime.get(c.getSource().getServer()).state().act() + " " + Route.report(c.getSource().getServer());
                UnallocatedMod.LOGGER.info("UNALLOCATED status {}", report); c.getSource().sendSuccess(() -> Component.literal(report), false); return 1;
            }))));
    }
}
