package org.unallocated.smoke;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.unallocated.client.ending.EndingScreen;
import org.unallocated.client.route.RouteClient;
import org.unallocated.map.MineShape;
import org.unallocated.route.Route;

/**
 * Plays the shipped world to each ending and, at every step, does what breaks stories: quits and comes back, falls into
 * the void, types nonsense, walks away, stands still. After each one the step must be the right one.
 * Distances are covered with server teleports (the map itself is walked while it is authored); everything else goes
 * through the real chat, screens and mouse.
 */
final class RouteSmokeTest {
    private static final Logger LOG = LoggerFactory.getLogger("unallocated-smoke");
    private static String prefix = ""; private static int shot;
    private RouteSmokeTest() {}

    /** As a given person sees it: their language and the room their screen gives the interface. */
    private static void look(ClientGameTestContext context) {
        String lang = System.getProperty("unallocated.smoke.lang"), screen = System.getProperty("unallocated.smoke.screen");
        if (screen != null) {
            int[] size = java.util.Arrays.stream(screen.split("[x@]")).mapToInt(Integer::parseInt).toArray();
            context.getInput().resizeWindow(size[0], size[1]); context.runOnClient(client -> { client.options.guiScale().set(size[2]); client.resizeGui(); });
        }
        if (lang != null) { context.runOnClient(client -> { client.options.languageCode = lang; client.getLanguageManager().setSelected(lang); client.reloadResourcePacks(); }); context.waitTicks(100); }
    }

    static void run(ClientGameTestContext context) {
        look(context);
        for (String ending : System.getProperty("unallocated.route.endings", "COMPLETE,KILLED,POISON,CONSUMED").split(",")) {
            prefix = "route-" + ending.toLowerCase(java.util.Locale.ROOT); shot = 0; start(context);
            switch (ending) { case "COMPLETE" -> { first(context); later(context); } case "LATER" -> { go(context, "town2"); later(context); } case "TALK" -> { go(context, "talk"); end(context); } case "KILLED" -> killed(context); case "POISON" -> poisoned(context); default -> late(context); }
            context.waitFor(client -> client.gui.screen() instanceof EndingScreen, 5000); context.waitTicks(80); shot(context, "text"); EndingSmoke.readToTheEnd(context); context.waitTicks(5); shot(context, "credits");
            EndingSmoke.returnToTitle(context); context.waitForScreen(TitleScreen.class);
            LOG.info("UNALLOCATED route: ending {} reached", ending);
        }
    }

    // ------------------------------------------------------------------ the three walks
    /** The whole story, interrupted at every step, breaking what it can and typing nonsense, and ends by letting it finish. */
    private static void first(ClientGameTestContext context) {
        goal(context, "road"); shot(context, "arrival"); reload(context, "road");
        cmd(context, "tp @p 0 95 400"); context.waitTicks(400); goal(context, "road"); // lost in the woods, brought back
        unbreakable(context); yourName(context);
        cmd(context, "tp @p 14.5 94 800.5"); goal(context, "diary"); reload(context, "diary");
        readDiary(context); shot(context, "diary"); context.getInput().pressKey(InputConstants.KEY_ESCAPE); goal(context, "mine"); figure(context); reload(context, "mine"); stuck(context, "mine");
        descend(context, true); goal(context, "out"); reload(context, "out");
        cmd(context, "tp @p 57 102.5 814.5 90 0"); goal(context, "who"); context.waitTicks(40); shot(context, "copy"); reload(context, "who"); abyss(context, "who"); stuck(context, "who");
        cmd(context, "tp @p 28 95 815 90 0"); context.waitTicks(100); shot(context, "kai"); context.waitTicks(130); shot(context, "kai-later"); cmd(context, "tp @p 14 95 794.5 90 0"); context.waitTicks(90); shot(context, "zuri"); cmd(context, "tp @p 39 95 805 135 0"); context.waitTicks(90); shot(context, "noor"); cmd(context, "tp @p -22 95 793.5 -90 0"); context.waitTicks(60); shot(context, "stranger"); goal(context, "who");
        approach(context); stay(context, true); goal(context, "files"); context.waitTicks(40); shot(context, "dead");
        for (String nonsense : new String[] {"hola", "ps", "kill 7331", "limite 3", "cat nada.txt", "/help", "cat", "????", "137"}) type(context, nonsense);
        goal(context, "files"); chatShot(context, "console"); reload(context, "files"); abyss(context, "files");
        type(context, "cat registro.log"); chatShot(context, "log"); type(context, "leer ordenes"); chatShot(context, "orders"); goal(context, "files"); type(context, "leeme"); chatShot(context, "readme");
        goal(context, "noticed"); chatShot(context, "noticed"); reload(context, "noticed"); type(context, "help"); context.waitTicks(20); shot(context, "found");
        dies(context); shot(context, "death-by-it"); only(context, false); back(context);
    }
    /** The town again: another way down, straight into the copy, connected; and then the third time, to the end. "LATER" starts here, "TALK" at the talk. */
    private static void later(ClientGameTestContext context) {
        goal(context, "gallery"); shot(context, "town-2"); reload(context, "gallery"); context.waitTicks(200); shot(context, "rumble"); camp(context); drop(context, "drift.shaft", "programs"); shot(context, "copy-2"); reload(context, "programs"); abyss(context, "programs"); stuck(context, "programs");
        type(context, "help"); chatShot(context, "help-new"); type(context, "ps"); chatShot(context, "ps"); type(context, "cat zuri.rec"); context.waitTicks(320); chatShot(context, "tape");
        type(context, "kill 101"); context.waitTicks(20); shot(context, "thread-falls"); type(context, "kill 104"); type(context, "kill 9"); type(context, "kill 103"); chatShot(context, "off"); type(context, "limite 5"); goal(context, "programs");
        type(context, "kill 7331"); goal(context, "options"); chatShot(context, "options"); reload(context, "options"); type(context, "limite 50"); dies(context); only(context, false); back(context);
        goal(context, "cabin"); context.waitTicks(230); shot(context, "town-3"); reload(context, "cabin"); cabin(context); drop(context, "cabin.trap", "square"); context.waitTicks(60); shot(context, "copy-3"); reload(context, "square"); stuck(context, "square");
        var plaza = place(context, "plaza"); cmd(context, "tp @p " + (plaza.getX() - 24) + " " + (plaza.getY() + 1) + " " + (plaza.getZ() + 0.5) + " -90 -20"); context.waitTicks(30); shot(context, "it-hangs"); cmd(context, "tp @p " + (plaza.getX() - 13) + " " + (plaza.getY() + 1) + " " + (plaza.getZ() + 0.5) + " -90 -10");
        end(context);
    }
    private static void end(ClientGameTestContext context) {
        goal(context, "talk"); shot(context, "talk"); reload(context, "talk");
        for (String word : new String[] {"quien eres", "kill 7331", "donde esta kai", "por que", "por que huiste del estudio", "sufres?"}) { type(context, word); context.waitTicks(80); } chatShot(context, "asked"); context.waitTicks(200); type(context, "mucho"); shot(context, "answered");
        context.waitFor(client -> RouteClient.goal().equals("route.unallocated.measure"), 1500); shot(context, "measure"); reload(context, "measure"); dodge(context); goal(context, "puppets"); reload(context, "puppets"); abyss(context, "puppets"); context.waitTicks(150); shot(context, "puppets"); context.waitTicks(40); shot(context, "puppet-near");
        type(context, "kill 7331"); goal(context, "puppets"); cut(context); goal(context, "blind"); reload(context, "blind"); halt(context); context.waitTicks(400); shot(context, "silence"); reload(context, "silence"); stuck(context, "silence");
        for (String wrong : new String[] {"hola", "137", "limite 84", "limite", "medir kai", "kill 101"}) type(context, wrong); goal(context, "silence"); chatShot(context, "refused"); type(context, "límite 83");
        for (int i = 0; i < 16; i++) { context.waitTicks(100); shot(context, "finishes"); }
    }
    /** Refuses the button first, goes back to life with the key, and later switches the watchman off as well. */
    private static void killed(ClientGameTestContext context) {
        goal(context, "road"); descend(context, false); cmd(context, "tp @p 57 102.5 814.5 90 0"); goal(context, "who"); approach(context); dies(context); only(context, true); back(context);
        goal(context, "mine"); shot(context, "alive-again"); type(context, "help"); goal(context, "mine"); cmd(context, "tp @p 150.5 70 866.5 -90 0"); fallen(context); goal(context, "out"); cmd(context, "tp @p 57 102.5 814.5 90 0"); goal(context, "who"); approach(context); stay(context, false); goal(context, "files");
        type(context, "cat ordenes.txt"); context.getInput().pressKey(InputConstants.KEY_R); context.waitTicks(10); context.clickScreenButton("death.unallocated.consent"); goal(context, "mine");
        go(context, "blind"); goal(context, "blind"); halt(context); type(context, "kill 7332"); for (int i = 0; i < 9; i++) { context.waitTicks(100); shot(context, "cut-off"); }
    }
    /** Does nothing at all where something is expected: nobody is left standing in a scene that does not move. */
    private static void poisoned(ClientGameTestContext context) {
        go(context, "console"); goal(context, "files"); for (String file : new String[] {"leeme.txt", "ordenes.txt", "registro.log"}) type(context, "cat " + file);
        goal(context, "noticed"); dies(context); back(context); goal(context, "gallery");
        go(context, "copy2"); goal(context, "programs"); type(context, "kill reclaimer"); goal(context, "options"); dies(context); back(context); goal(context, "cabin");
        go(context, "talk"); goal(context, "talk"); context.waitFor(client -> RouteClient.goal().equals("route.unallocated.measure"), 2600);
        go(context, "silence"); goal(context, "silence"); type(context, "medir reclaimer"); for (int i = 0; i < 10; i++) { context.waitTicks(100); shot(context, "measures-itself"); }
    }
    /** Stands still in the fight and never decides: the first time costs a stage, the second is the end. */
    private static void late(ClientGameTestContext context) {
        go(context, "measure"); goal(context, "measure"); context.waitTicks(900); shot(context, "caught"); if (number(context, "captures=") < 1) throw new AssertionError("Standing still was never punished: " + report(context));
        go(context, "silence"); goal(context, "silence"); context.waitTicks(700); shot(context, "countdown"); int left = number(context, "countdown="); context.waitTicks(30); if (number(context, "countdown=") >= left) throw new AssertionError("The countdown does not run");
        onServer(context, server -> { set(server, "countdown", 100); return null; }); goal(context, "blind"); halt(context); context.waitTicks(300); chatShot(context, "last-time"); context.waitTicks(300);
        onServer(context, server -> { set(server, "countdown", 200); return null; }); context.waitTicks(150); shot(context, "last-seconds"); for (int i = 0; i < 5; i++) { context.waitTicks(90); shot(context, "stays"); }
    }

    // ------------------------------------------------------------------ pieces of a walk
    /** Types it again and again, as someone who does not run would: a capture leaves it far away, and then it works. */
    private static void halt(ClientGameTestContext context) {
        for (int i = 0; i < 40; i++) {
            type(context, "kill 7331"); context.waitTicks(20);
            if (context.computeOnClient(client -> RouteClient.goal()).equals("route.unallocated.silence")) return;
            context.waitTicks(20);
        }
        throw new AssertionError("It could not be stopped: " + report(context));
    }
    /** From one side of the square to the other, so that every blow lands where the player was. */
    private static void dodge(ClientGameTestContext context) {
        for (int i = 0; i < 80; i++) {
            if (!context.computeOnClient(client -> RouteClient.goal()).equals("route.unallocated.measure")) return;
            double a = i * 2.4; cmd(context, String.format(java.util.Locale.ROOT, "execute as @p at @s run tp @s %.1f ~ %.1f", place(context, "plaza").getX() + Math.cos(a) * 15, place(context, "plaza").getZ() + Math.sin(a) * 15)); context.waitTicks(20);
        }
        throw new AssertionError("The first stage never ended: " + report(context));
    }
    /** Every artifact it moves has its threads cut as soon as they hold it. */
    private static void cut(ClientGameTestContext context) {
        for (int i = 0; i < 60; i++) {
            if (context.computeOnClient(client -> RouteClient.goal()).equals("route.unallocated.blind")) return;
            context.waitTicks(40); onServer(context, server -> { Route.cut(server.getPlayerList().getPlayers().getFirst(), null); return null; });
        }
        throw new AssertionError("The puppets never ended: " + report(context));
    }
    private static void go(ClientGameTestContext context, String beat) { if (!onServer(context, server -> Route.go(server.getPlayerList().getPlayers().getFirst(), beat))) throw new AssertionError("No beat " + beat); context.waitTicks(30); }
    /** Down one of the two shafts. */
    private static void drop(ClientGameTestContext context, String shaft, String goal) { var at = place(context, shaft); cmd(context, "tp @p " + (at.getX() + 1) + " " + (at.getY() - 5) + " " + (at.getZ() + 1)); fallen(context); goal(context, goal); }
    /** Looks at something lying on a table and takes it with one click. */
    private static void take(ClientGameTestContext context, String table, String name) {
        var at = place(context, table); cmd(context, String.format(java.util.Locale.ROOT, "execute positioned %.1f %.1f %.1f run tp @p ~1.4 ~-0.95 ~ facing %.2f %.2f %.2f", at.getX() + 0.5, (double) at.getY(), at.getZ() + 0.5, at.getX() + 0.5, at.getY() + 0.05 - 1.62, at.getZ() + 0.5)); // "facing" is reckoned from the feet
        context.waitTicks(25); shot(context, name); context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT); context.waitTicks(20); shot(context, name + "-taken"); if (context.computeOnClient(client -> client.gui.screen() != null)) context.getInput().pressKey(InputConstants.KEY_ESCAPE); context.waitTicks(5);
    }
    private static void camp(ClientGameTestContext context) {
        var front = place(context, "drift.front"); cmd(context, "tp @p " + (front.getX() - 1.5) + " " + front.getY() + " " + (front.getZ() + 0.5) + " -90 5"); context.waitTicks(20); shot(context, "boards-open"); take(context, "table.programs", "camp"); goal(context, "shaft");
    }
    private static void cabin(ClientGameTestContext context) {
        var front = place(context, "cabin.front"); cmd(context, "tp @p " + (front.getX() + 0.5) + " " + front.getY() + " " + (front.getZ() - 5) + " 0 -5"); context.waitTicks(20); shot(context, "cabin"); take(context, "table.last", "pages"); take(context, "table.shears", "shears"); goal(context, "down"); context.waitTicks(80); shot(context, "trapdoor");
    }
    /** Whether this death screen offers the button too many. */
    private static void only(ClientGameTestContext context, boolean odd) {
        boolean there = context.computeOnClient(client -> client.gui.screen().children().stream().anyMatch(w -> w instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents c && c.getKey().equals("death.unallocated.glitch")));
        if (there != odd) throw new AssertionError("The button too many: " + there + ", expected " + odd);
    }
    private static net.minecraft.core.BlockPos place(ClientGameTestContext context, String name) { return onServer(context, server -> (net.minecraft.core.BlockPos) ((java.util.Map<?, ?>) get(server, "places")).get(name)); }
    private static void start(ClientGameTestContext context) {
        context.clickScreenButton("menu.unallocated.play"); context.waitTicks(5);
        if (context.computeOnClient(client -> client.gui.screen() instanceof ConfirmScreen)) context.clickScreenButton("menu.unallocated.continue.new");
        IntroSmoke.join(context); alive(context);
    }
    private static void alive(ClientGameTestContext context) { context.waitFor(client -> client.player != null && client.player.isAlive() && client.level != null && client.gui.screen() == null, 2400); context.waitTicks(30); }
    private static void descend(ClientGameTestContext context, boolean loop) {
        cmd(context, "tp @p 76.5 96 817.5"); goal(context, "end"); cmd(context, "tp @p 150.5 70 866.5 -90 0"); context.waitTicks(20);
        if (loop) {
            var front = place(context, "drift.front"); cmd(context, "tp @p " + (front.getX() - 1.5) + " " + front.getY() + " " + (front.getZ() + 0.5) + " -90 5"); context.waitTicks(20); shot(context, "boards");
            stand(context, MineShape.PERIOD + MineShape.CART - 5, MineShape.cart(MineShape.START_X + MineShape.PERIOD + MineShape.CART)); context.waitTicks(20); shot(context, "cart");
            for (int lap = 0; lap < 3; lap++) { cmd(context, "tp @p 206 70 872.2 -90 0"); context.waitTicks(10); cmd(context, "tp @p 212.4 70 866.5 -90 0"); context.waitTicks(20); double x = context.computeOnClient(client -> client.player.getX()); if (x > 180) throw new AssertionError("The mine did not repeat, x=" + x); }
            goal(context, "end.kai"); reload(context, "end.kai"); BlockPos kai = MineShape.kai(1); stand(context, MineShape.PERIOD + MineShape.KAI - 7, kai.above()); context.waitTicks(150); shot(context, "kai-mine");
            if (!onServer(context, server -> !server.overworld().getEntitiesOfClass(org.unallocated.content.ArtifactEntity.class, new net.minecraft.world.phys.AABB(kai).inflate(1.5)).isEmpty())) throw new AssertionError("Kai is not where he is heard");
            stand(context, MineShape.PERIOD + MineShape.KAI - 1, kai.above()); context.waitTicks(30); shot(context, "kai-close"); context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT); context.waitTicks(25); shot(context, "kai-gone");
            stand(context, MineShape.PERIOD + MineShape.KAI - 1, kai); context.waitTicks(10); shot(context, "note"); context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT); context.waitTicks(15); shot(context, "note-read"); context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        } else { cmd(context, "tp @p 182 70 860"); context.waitTicks(10); onServer(context, server -> { person(server, "kai", 2); person(server, "note", true); return null; }); }
        fallen(context); goal(context, "out"); if (!loop) return; context.waitTicks(80); shot(context, "landed");
        for (String look : new String[] {"90 0", "-90 0", "0 -80"}) { cmd(context, "execute as @p at @s run tp @s ~ ~ ~ " + look); context.waitTicks(8); shot(context, "landed-look"); }
    }
    /** Stands on the track of the repeating stretch, that far from its start, and looks at a block. */
    private static void stand(ClientGameTestContext context, double along, BlockPos look) { cmd(context, String.format(java.util.Locale.ROOT, "tp @p %.2f %d %.2f facing %.1f %.1f %.1f", MineShape.START_X + along, MineShape.START_Y, MineShape.START_Z + MineShape.offset(along) + 0.5, look.getX() + 0.5, look.getY() + 0.2 - 1.62, look.getZ() + 0.5)); } // "facing" is reckoned from the feet
    /** Something one player has done. */
    private static void person(MinecraftServer server, String name, Object value) {
        try { var who = ((java.util.Map<?, ?>) get(server, "travelers")).get(server.getPlayerList().getPlayers().getFirst().getUUID()); var f = who.getClass().getDeclaredField(name); f.setAccessible(true); f.set(who, value); } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static void fallen(ClientGameTestContext context) { context.waitFor(client -> client.level != null && client.level.dimension().identifier().getPath().equals("pocket"), 600); }
    /** Comes near the one in the road: it turns, it comes, and it kills. */
    private static void approach(ClientGameTestContext context) {
        cmd(context, "tp @p 7 94 800.5 90 0"); context.waitTicks(10); shot(context, "double"); cmd(context, "tp @p 5 94 800.5 90 0"); context.waitTicks(30); shot(context, "comes-for-you");
    }
    /** Death waits until what was typed could be read, and the odd button until it has flickered in. */
    private static void dies(ClientGameTestContext context) { context.waitFor(client -> client.gui.screen() instanceof DeathScreen, 3000); context.waitTicks(60); }
    private static void stay(ClientGameTestContext context, boolean capture) { dies(context); if (capture) shot(context, "death"); context.clickScreenButton("death.unallocated.glitch"); alive(context); upright(context); }
    /** Staying dead must not leave the eyes where a sleeper's or a corpse's were. */
    private static void upright(ClientGameTestContext context) {
        context.waitTicks(40);
        String body = context.computeOnClient(client -> client.player.getPose() + " eyes " + client.player.getEyeHeight());
        if (!body.startsWith("STANDING") || context.computeOnClient(client -> client.player.getEyeHeight()) < 1.6F) throw new AssertionError("The dead player is not standing: " + body);
        org.slf4j.LoggerFactory.getLogger("unallocated-smoke").info("UNALLOCATED smoke dead body={}", body);
    }
    private static void back(ClientGameTestContext context) { dies(context); context.clickScreenButton("deathScreen.respawn"); alive(context); }
    /** Her diary lies on the table: it is looked at and picked up with one click. */
    private static void readDiary(ClientGameTestContext context) {
        String look = onServer(context, server -> {
            try {
                var f = field("places"); var at = (net.minecraft.core.BlockPos) ((java.util.Map<?, ?>) f.get(state(server))).get("table.diary");
                return (at.getX() - 0.9) + " " + (at.getY() - 1) + " " + (at.getZ() + 0.5) + " -90 22";   // west of the table, looking down at it
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
        cmd(context, "tp @p " + look); context.waitTicks(20); shot(context, "table"); context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT); context.waitTicks(20);
        if (!context.computeOnClient(client -> client.player.getMainHandItem().is(net.minecraft.world.item.Items.WRITTEN_BOOK))) throw new AssertionError("The diary is not in hand: " + report(context));
    }
    /** Only after the diary, away from her house, somewhere among the trees: someone wearing their face. */
    private static void figure(ClientGameTestContext context) {
        for (int yaw = 0; yaw < 360; yaw += 20) {
            cmd(context, "tp @p -30 94 790 " + yaw + " 0"); context.waitTicks(30);
            if (onServer(context, server -> org.unallocated.bait.SpyglassBait.isActive(server.getPlayerList().getPlayers().getFirst()))) {
                shot(context, "figure-far");
                cmd(context, "execute as @p at @s run tp @s ~ ~ ~ facing entity @e[type=minecraft:mannequin,limit=1,sort=nearest] eyes"); context.waitTicks(10); shot(context, "figure");
                onServer(context, server -> org.unallocated.bait.SpyglassBait.clear(server.getPlayerList().getPlayers().getFirst(), "test")); return;
            }
        }
        throw new AssertionError("No figure in any direction: " + report(context));
    }
    /** The third house of the street carries the name of whoever joined. */
    private static void yourName(ClientGameTestContext context) {
        String sign = onServer(context, server -> {
            try {
                var f = Class.forName("org.unallocated.route.RouteState").getDeclaredField("places"); f.setAccessible(true);
                var at = (net.minecraft.core.BlockPos) ((java.util.Map<?, ?>) f.get(state(server))).get("you.sign");
                if (at == null) return "no sign";
                return ((net.minecraft.world.level.block.entity.SignBlockEntity) server.overworld().getBlockEntity(at)).getText(net.minecraft.world.level.block.entity.SignTextSlot.FRONT).getMessages(false).get(1).getString()
                    + "|" + server.getPlayerList().getPlayers().getFirst().getGameProfile().name();
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
        String[] both = sign.split("\\|"); if (both.length != 2 || !both[0].equals(both[1])) throw new AssertionError("The player's house does not say their name: " + sign);
        String front = onServer(context, server -> {
            try {
                var f = Class.forName("org.unallocated.route.RouteState").getDeclaredField("places"); f.setAccessible(true);
                var at = (net.minecraft.core.BlockPos) ((java.util.Map<?, ?>) f.get(state(server))).get("you.sign"); var block = server.overworld().getBlockState(at);
                // A sign on a post: it looks where its sixteenth of a turn says.
                double turn = Math.toRadians(block.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ROTATION_16) * 22.5);
                return (at.getX() + 0.5 - Math.sin(turn) * 2.5) + " " + at.getY() + " " + (at.getZ() + 0.5 + Math.cos(turn) * 2.5) + " facing " + (at.getX() + 0.5) + " " + (at.getY() + 0.8) + " " + (at.getZ() + 0.5);
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
        cmd(context, "tp @p " + front); context.waitTicks(10); shot(context, "your-house");
    }
    /** Survival, but the town stays: a whole minute of punching the ground takes nothing from it. */
    private static void unbreakable(ClientGameTestContext context) {
        cmd(context, "tp @p -50 100 800 0 90"); context.waitTicks(60);
        String before = context.computeOnClient(client -> client.level.getBlockState(client.player.blockPosition().below()).toString());
        context.getInput().holdMouseFor(InputConstants.MOUSE_BUTTON_LEFT, 120); context.waitTicks(10);
        String after = context.computeOnClient(client -> client.level.getBlockState(client.player.blockPosition().below()).toString());
        if (!before.equals(after)) throw new AssertionError("The protected ground broke: " + before + " -> " + after);
        // The one thing that can be put down: a torch to mark the way.
        cmd(context, "execute at @p align xyz run setblock ~ ~2 ~ minecraft:stone"); cmd(context, "execute at @p align xyz run tp @p ~0.5 ~3 ~0.5 0 90");
        cmd(context, "item replace entity @p weapon.mainhand with minecraft:torch 2"); context.waitTicks(30); context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT); context.waitTicks(20);
        shot(context, "torch");
        if (!context.computeOnClient(client -> client.level.getBlockState(client.player.blockPosition()).getBlock() == net.minecraft.world.level.block.Blocks.TORCH)) throw new AssertionError("The torch was not put down");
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
