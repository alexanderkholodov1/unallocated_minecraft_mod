package org.unallocated.smoke;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.unallocated.client.ending.EndingScreen;
import org.unallocated.client.route.RouteClient;
import org.unallocated.route.Route;

/**
 * Plays the shipped world to each ending and, at every step, does what breaks stories: quits and comes back, falls into
 * the void, types nonsense, walks away, stands still. After each one there must be a goal on screen, and the right one.
 * Distances are covered with server teleports (the map itself is walked while it is authored); everything else goes
 * through the real chat, screens and mouse.
 */
final class RouteSmokeTest {
    private static final Logger LOG = LoggerFactory.getLogger("unallocated-smoke");
    private static String prefix = ""; private static int shot;
    private RouteSmokeTest() {}

    static void run(ClientGameTestContext context) {
        for (String ending : System.getProperty("unallocated.route.endings", "COMPLETE,POISON,CONSUMED").split(",")) {
            prefix = "route-" + ending.toLowerCase(java.util.Locale.ROOT); shot = 0; start(context);
            switch (ending) { case "COMPLETE" -> freed(context); case "POISON" -> poisoned(context); default -> late(context); }
            context.waitFor(client -> client.gui.screen() instanceof EndingScreen, 1600); context.waitTicks(80); shot(context, "text");
            EndingSmoke.returnToTitle(context); context.waitForScreen(TitleScreen.class);
            LOG.info("UNALLOCATED route: ending {} reached", ending);
        }
    }

    // ------------------------------------------------------------------ the three walks
    /** Stays dead every time, and is interrupted at every step. */
    private static void freed(ClientGameTestContext context) {
        goal(context, "road"); shot(context, "hub"); reload(context, "road");
        cmd(context, "tp @p 0 95 400"); context.waitTicks(400); goal(context, "road"); // lost in the woods, brought back
        cmd(context, "tp @p 14.5 94 800.5"); goal(context, "diary"); reload(context, "diary");
        cmd(context, "tp @p 26.9 93.1 800.5 -90 40"); context.waitTicks(10); context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT); context.waitTicks(20);
        shot(context, "diary"); context.getInput().pressKey(InputConstants.KEY_ESCAPE); goal(context, "mine"); reload(context, "mine"); stuck(context, "mine");
        descend(context, true); goal(context, "out"); reload(context, "out");
        cmd(context, "tp @p 57 102.5 814.5 90 0"); goal(context, "who"); shot(context, "corrupted"); reload(context, "who"); abyss(context, "who"); abyss(context, "who"); stuck(context, "who");
        approach(context); stay(context, true); goal(context, "pact"); context.waitTicks(40); shot(context, "threads");
        for (String nonsense : new String[] {"hola", "que hago", "kill 7331", "ps", "cat noor.txt", "/help", "cat", "????"}) type(context, nonsense);
        goal(context, "pact"); chatShot(context, "console"); reload(context, "pact"); abyss(context, "pact");
        type(context, "cat contract.txt"); type(context, "cat reclaim.cfg"); goal(context, "coming"); stay(context, false);
        goal(context, "name"); reload(context, "name"); type(context, "leer noor"); type(context, "cat reclaim.log"); stay(context, false);
        goal(context, "process"); reload(context, "process"); type(context, "ps"); goal(context, "stop"); chatShot(context, "comes");
        context.waitTicks(100); reload(context, "stop"); abyss(context, "stop"); stuck(context, "stop"); type(context, "kill 1104"); goal(context, "stop"); context.waitTicks(60);
        halt(context, "kill 7331"); shot(context, "held"); type(context, "set success_threshold 9"); goal(context, "decide"); reload(context, "decide");
        // The first stop is short: the watchdog turns it on again and it has to be stopped once more.
        context.waitFor(client -> RouteClient.goal().equals("route.unallocated.stop"), 1200); halt(context, "kill 7331"); if (number(context, "stops=") < 2) throw new AssertionError("It never woke up: " + report(context));
        type(context, "set success_threshold 0.82"); context.waitTicks(160); shot(context, "kneels"); context.waitTicks(330); shot(context, "dawn");
    }
    /** Agrees to come back alive after every death, skips the diary, returns by bed and by the hole. */
    private static void poisoned(ClientGameTestContext context) {
        goal(context, "road"); descend(context, false); cmd(context, "tp @p 57 102.5 814.5 90 0"); approach(context); agree(context); goal(context, "return"); shot(context, "alive-again"); reload(context, "return");
        type(context, "cat reclaim.cfg"); goal(context, "return");
        sleep(context);
        dies(context); agree(context); goal(context, "return");
        cmd(context, "tp @p 116.5 70 866.5"); context.waitTicks(20); cmd(context, "execute as @p at @s run tp @s 170.5 70 859"); context.waitTicks(5); fallAgain(context);
        stay(context, false); goal(context, "pact"); type(context, "cat reclaim"); type(context, "cat contract"); type(context, "cat log"); type(context, "cat noor"); goal(context, "process");
        // Back to life with the key and once more to the console: nothing already read is lost.
        context.getInput().pressKey(InputConstants.KEY_R); context.waitTicks(10); context.clickScreenButton("death.unallocated.consent"); goal(context, "return");
        sleep(context); stay(context, false);
        goal(context, "process"); type(context, "ps"); context.waitTicks(90); type(context, "kill reclaim"); context.waitTicks(10); goal(context, "stop"); halt(context, "kill reclaim");
        type(context, "echo reclaimer >> dataset"); context.waitTicks(230); shot(context, "white-room"); context.waitTicks(500); shot(context, "searching");
    }
    /** Never decides and never moves: caught many times, and only the countdown can end it. */
    private static void late(ClientGameTestContext context) {
        descend(context, false); cmd(context, "tp @p 57 102.5 814.5 90 0"); approach(context); stay(context, false);
        // Cutting threads is the other way down.
        for (int depth = 2; depth <= 3; depth++) { onServer(context, server -> { Route.cut(server.getPlayerList().getPlayers().getFirst()); return null; }); stay(context, false); }
        type(context, "ps"); goal(context, "stop"); context.waitTicks(900); goal(context, "stop"); shot(context, "caught");
        if (number(context, "captures=") < 1) throw new AssertionError("Standing still was never punished: " + report(context));
        halt(context, "kill 7331"); context.waitTicks(420); shot(context, "countdown");
        int left = number(context, "countdown="); context.waitTicks(30); if (number(context, "countdown=") >= left) throw new AssertionError("The countdown does not run");
        onServer(context, server -> { set(server, "countdown", 260); return null; }); context.waitTicks(200); shot(context, "last-seconds");
    }

    // ------------------------------------------------------------------ pieces of a walk
    /** Types it again and again, as someone who does not run would: a capture leaves it far away, and then it works. */
    private static void halt(ClientGameTestContext context, String command) {
        for (int i = 0; i < 40; i++) {
            type(context, command); context.waitTicks(20);
            if (context.computeOnClient(client -> RouteClient.goal()).equals("route.unallocated.decide")) return;
            context.waitTicks(20);
        }
        throw new AssertionError("It could not be stopped: " + report(context));
    }
    private static void start(ClientGameTestContext context) {
        context.clickScreenButton("menu.unallocated.play"); context.waitTicks(5);
        if (context.computeOnClient(client -> client.gui.screen() instanceof ConfirmScreen)) context.clickScreenButton("menu.unallocated.continue.new");
        IntroSmoke.join(context); alive(context);
    }
    private static void alive(ClientGameTestContext context) { context.waitFor(client -> client.player != null && client.player.isAlive() && client.level != null && client.gui.screen() == null, 2400); context.waitTicks(30); }
    private static void descend(ClientGameTestContext context, boolean loop) {
        cmd(context, "tp @p 76.5 96 817.5"); goal(context, "end"); cmd(context, "tp @p 150.5 70 866.5 -90 0"); context.waitTicks(20);
        if (loop) {
            cmd(context, "tp @p 206 70 872.2 90 0"); context.waitTicks(10); cmd(context, "tp @p 212.4 70 866.5 90 0"); context.waitTicks(20);
            double x = context.computeOnClient(client -> client.player.getX()); if (x > 180) throw new AssertionError("The mine did not repeat, x=" + x);
            cmd(context, "tp @p 184 70 860 90 0"); context.waitTicks(10); // staying beside the candles would open the floor
            shot(context, "mine"); reload(context, "end.back");
        } else { cmd(context, "tp @p 182 70 860"); context.waitTicks(10); }
        cmd(context, "tp @p 160.5 70 866.5"); fallen(context);
        goal(context, "out"); if (!loop) return; shot(context, "landed");
    }
    private static void fallen(ClientGameTestContext context) { context.waitFor(client -> client.level != null && client.level.dimension().identifier().getPath().equals("pocket"), 600); }
    private static void fallAgain(ClientGameTestContext context) {
        String hole = onServer(context, server -> { var at = (net.minecraft.core.BlockPos) get(server, "hole"); return at.getX() + ".5 71 " + at.getZ() + ".5"; });
        cmd(context, "tp @p " + hole); fallen(context); dies(context);
    }
    private static void approach(ClientGameTestContext context) {
        cmd(context, "tp @p 6 94 800.5 90 0"); context.waitTicks(40); shot(context, "double"); cmd(context, "tp @p -0.5 93 800.5 90 0"); context.waitTicks(12); shot(context, "turns");
    }
    /** Death waits until what was typed could be read. */
    private static void dies(ClientGameTestContext context) { context.waitFor(client -> client.gui.screen() instanceof DeathScreen, 3000); context.waitTicks(50); }
    private static void stay(ClientGameTestContext context, boolean capture) { dies(context); if (capture) shot(context, "death"); context.clickScreenButton("death.unallocated.not_yet"); alive(context); }
    private static void agree(ClientGameTestContext context) { dies(context); context.clickScreenButton("death.unallocated.consent"); alive(context); }
    /** A slow machine shows the house late: click only once the bed is really in front. */
    private static void sleep(ClientGameTestContext context) {
        cmd(context, "tp @p 30.5 93.1 802.4 0 45"); context.waitTicks(20); goal(context, "return.near");
        context.waitFor(client -> client.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit && client.level.getBlockState(hit.getBlockPos()).getBlock() instanceof net.minecraft.world.level.block.BedBlock, 400);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
    }
    /** Falling out of the world gives the player back with the same goal. */
    private static void abyss(ClientGameTestContext context, String goal) {
        cmd(context, "execute as @p at @s run tp @s ~ 30 600"); context.waitTicks(60);
        double y = context.computeOnClient(client -> client.player.getY()); if (y < 50) throw new AssertionError("The void kept the player at y=" + y); goal(context, goal);
    }
    /** Save, quit, come back through the button on the title screen. */
    private static void reload(ClientGameTestContext context, String goal) {
        context.runOnClient(client -> client.disconnect(new TitleScreen(), false)); context.waitForScreen(TitleScreen.class);
        context.waitFor(client -> client.getSingleplayerServer() == null && client.level == null, 1200);
        context.clickScreenButton("menu.unallocated.play"); context.waitForScreen(ConfirmScreen.class); context.clickScreenButton("menu.unallocated.continue.yes"); alive(context); goal(context, goal);
    }
    /** The button of the pause menu: open ground, same goal. */
    private static void stuck(ClientGameTestContext context, String goal) {
        context.getInput().pressKey(InputConstants.KEY_ESCAPE); context.waitTicks(5); context.clickScreenButton("pause.unallocated.stuck"); context.waitTicks(30); goal(context, goal);
    }
    private static void goal(ClientGameTestContext context, String step) {
        String key = step.isEmpty() ? "" : "route.unallocated." + step;
        try { context.waitFor(client -> RouteClient.goal().equals(key), 300); }
        catch (AssertionError failure) { shot(context, "wrong-goal"); throw new AssertionError("Expected goal [" + key + "], on screen [" + context.computeOnClient(client -> RouteClient.goal()) + "], " + report(context), failure); }
        LOG.info("UNALLOCATED route: {} goal={}", prefix, step);
    }

    private static void type(ClientGameTestContext context, String line) {
        context.getInput().pressKey(options -> options.keyChat); context.waitTicks(4); context.getInput().typeChars(line); context.waitTicks(2);
        context.getInput().pressKey(InputConstants.KEY_RETURN); context.waitTicks(14);
    }
    private static void chatShot(ClientGameTestContext context, String name) {
        context.getInput().pressKey(options -> options.keyChat); context.waitTicks(4); shot(context, name); context.getInput().pressKey(InputConstants.KEY_ESCAPE); context.waitTicks(3);
    }
    private static void shot(ClientGameTestContext context, String name) { context.takeScreenshot(String.format("%s-%02d-%s", prefix, ++shot, name)); }
    private static void cmd(ClientGameTestContext context, String command) {
        onServer(context, server -> { server.getCommands().performPrefixedCommand(server.getPlayerList().getPlayers().getFirst().createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS).withSuppressedOutput(), command); return null; });
    }
    private static String report(ClientGameTestContext context) { return onServer(context, Route::report); }
    private static int number(ClientGameTestContext context, String field) { String text = report(context); text = text.substring(text.indexOf(field) + field.length()); return Integer.parseInt(text.substring(0, text.indexOf(' '))); }
    private static java.lang.reflect.Field field(String name) throws ReflectiveOperationException { var f = Class.forName("org.unallocated.route.RouteState").getDeclaredField(name); f.setAccessible(true); return f; }
    private static Object state(MinecraftServer server) throws ReflectiveOperationException { var f = Route.class.getDeclaredField("state"); f.setAccessible(true); return f.get(Route.of(server)); }
    private static Object get(MinecraftServer server, String name) { try { return field(name).get(state(server)); } catch (ReflectiveOperationException e) { throw new AssertionError(e); } }
    private static void set(MinecraftServer server, String name, Object value) { try { field(name).set(state(server), value); } catch (ReflectiveOperationException e) { throw new AssertionError(e); } }
    /** The game is frozen between test steps: queue the task on the server, then let ticks run until it is done. */
    private static <T> T onServer(ClientGameTestContext context, Function<MinecraftServer, T> action) {
        MinecraftServer server = context.computeOnClient(Minecraft::getSingleplayerServer); if (server == null) throw new AssertionError("No integrated server");
        var result = new java.util.concurrent.atomic.AtomicReference<T>(); var error = new java.util.concurrent.atomic.AtomicReference<Throwable>(); var done = new java.util.concurrent.atomic.AtomicBoolean();
        server.execute(() -> { try { result.set(action.apply(server)); } catch (Throwable t) { error.set(t); } finally { done.set(true); } });
        context.waitFor(client -> done.get(), 200); if (error.get() != null) throw new AssertionError(error.get()); return result.get();
    }
}
