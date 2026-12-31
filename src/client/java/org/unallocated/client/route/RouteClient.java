package org.unallocated.client.route;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.unallocated.client.core.ClientSession;
import org.unallocated.client.creature.ReviveScreen;
import org.unallocated.client.ending.EndingClient;
import org.unallocated.client.interfacefx.InterfaceEffects;
import org.unallocated.client.interfacefx.InterfaceTexts;
import org.unallocated.content.ThreadEntity;
import org.unallocated.core.Act;
import org.unallocated.core.network.CorePayloads.EffectPayload;
import org.unallocated.route.ReadingTime;

/** What the route draws on this screen: the objective of a player who is lost, the dead player's view, covers and scares. */
public final class RouteClient {
    private static CompoundTag objective = new CompoundTag();
    private static long shownAt, coverAt; private static int coverColor, coverIn, coverHold, coverOut;
    private static boolean dead, reviveAsked, consent;
    private RouteClient() {}

    public static boolean dead() { return dead; }
    private static String crossing = "";
    /** What a change of world is drawn as: the colour that was covering the screen. */
    public static int dark() { return 0xFF000000 | (coverAt == 0 ? 0 : coverColor); }
    private static boolean agreed;
    /** Whether the button too many has been pressed in this world. */
    public static boolean agreed() { return agreed; }
    public static void agree() { agreed = true; }
    /** Whether this death has the button too many. */
    public static boolean consent() { return consent; }
    /** True inside a running story: changes of world are drawn as plain darkness. */
    public static boolean inSession() { return ClientSession.act() != Act.CONTRACT && ClientSession.act() != Act.EPILOGUE; }
    /** Language key of the goal on screen, or an empty string. For tests. */
    public static String goal() { return objective.getStringOr("goal", ""); }
    public static String command() { return objective.getStringOr("command", ""); }

    /** How long a text of the story needs on screen, in ticks. */
    public static int readingTicks(int most, Component... texts) { return Math.min(most, ReadingTime.ticks(java.util.Arrays.stream(texts).map(t -> t == null ? "" : t.getString()).toArray(String[]::new))); }

    // ------------------------------------------------------------------ room for every text
    private static int textBottom, panelBottom;
    public static int panelBottom() { return panelBottom; }
    /** Whether the chat is being read as a console, or as somebody who answers: it gets the room. */
    private static boolean console() { return dead && (!fighting() || goal().endsWith(".talk") || goal().endsWith(".silence")); }
    private static boolean fighting() { return objective.getBooleanOr("fighting", false); }
    /** The chat gets what the panel, a title, a remark or the buttons of the death screen leave free, as they were in the last frame. */
    public static int chatHeight(int wanted) {
        if (!inSession()) return wanted; Minecraft client = Minecraft.getInstance();
        return ChatRoom.height(wanted, console(), client.getWindow().getGuiScaledHeight(), textBottom, client.options.chatScale().get());
    }
    /** A bed here is only a bed, but the game's own screen would show old console lines over it. */
    public static boolean lying() { return inSession(); }
    public static int chatWidth(int wanted) { return inSession() ? ChatRoom.width(wanted, console(), Minecraft.getInstance().getWindow().getGuiScaledWidth()) : wanted; }
    /** How many times longer than usual a chat line stays. */
    public static int chatStay() { return !inSession() ? 1 : console() ? 6 : 2; }
    /** Top right, going down, under the fight's bar when there is one. */
    public static float captionY(float y) { return inSession() ? Minecraft.getInstance().getWindow().getGuiScaledHeight() - 35 - y + (fighting() ? 30 : 10) : y; }

    public static void initialize() {
        ClientSession.onEffect(RouteClient::effect);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { objective = new CompoundTag(); coverAt = 0; agreed = false; setDead(false); });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // The fall waits for this: the other world is here and nothing covers it.
            if (!crossing.isEmpty() && client.level != null && client.player != null && client.gui.screen() == null && client.level.dimension().identifier().toString().equals(crossing)) { crossing = ""; client.getConnection().sendCommand("unallocated arrived"); }
            boolean asked = reviveAsked; reviveAsked = false;
            if (asked && dead && client.player != null && client.gui.screen() == null && !objective.getBooleanOr("locked", false)) client.gui.setScreen(new ReviveScreen());
        });
    }
    public static void key(int key) { if (key == InputConstants.KEY_R && Minecraft.getInstance().gui.screen() == null) reviveAsked = true; }
    private static void setDead(boolean on) {
        Minecraft client = Minecraft.getInstance();
        if (on && !dead) client.gui.hud.getChat().clearMessages(false); // the console starts clean: lines stay longer in it, and old ones would come back
        dead = on; ThreadEntity.clientPuppet = on;
        if (!on && client.gui.screen() instanceof ReviveScreen) client.gui.setScreen(null);
    }
    private static void effect(EffectPayload payload) {
        Minecraft client = Minecraft.getInstance(); CompoundTag data = payload.args();
        switch (payload.effectId()) {
            case "route.objective" -> {
                // It flashes when it first comes on screen and when what it says changes.
                if (!data.getStringOr("goal", "").equals(goal()) || data.getIntOr("help", 0) != objective.getIntOr("help", 0)) shownAt = System.nanoTime();
                objective = data;
            }
            case "route.dead" -> setDead(data.getBooleanOr("on", false));
            case "route.consent" -> consent = data.getBooleanOr("on", false);
            case "route.cover" -> cover(data.getIntOr("color", 0), data.getIntOr("in", 1), data.getIntOr("hold", 5), data.getIntOr("out", 10));
            case "route.crossing" -> crossing = data.getStringOr("to", "");
            case "route.wipe" -> client.gui.hud.getChat().clearMessages(false);
            case "route.scare" -> { if (client.gui.screen() instanceof ChatScreen) client.gui.setScreen(null); cover(0x400000, 0, 3, 9); }
            case "route.ending" -> EndingClient.story(data.getStringOr("id", "CONSUMED"));
            case "route.interface" -> {
                var effect = InterfaceEffects.Effect.valueOf(data.getStringOr("effect", "F3"));
                InterfaceEffects.trigger(new InterfaceEffects.Request(effect, Math.min(InterfaceEffects.maxTicks(effect), payload.durationTicks()), 0, data.getDoubleOr("strength", 0), InterfaceTexts.LeakLanguage.parse("en"), 0, null, null, null));
            }
            default -> { }
        }
    }
    private static void cover(int color, int in, int hold, int out) { coverColor = color; coverIn = in; coverHold = hold; coverOut = out; coverAt = System.nanoTime(); }

    // ------------------------------------------------------------------ drawing
    /** @param under where a title or a remark now on screen ends, or 0 */
    public static void overlay(GuiGraphicsExtractor g, int under) {
        Minecraft client = Minecraft.getInstance(); textBottom = panelBottom = 0; if (client.level == null) return;
        if (dead) vignette(g);
        if (inSession() && client.player != null) {
            boolean died = client.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen; Panel panel = died ? null : panel(g, client);
            panelBottom = panel == null ? 0 : panel.bottom();
            textBottom = Math.max(under, Math.max(panelBottom, died || client.gui.screen() instanceof ReviveScreen ? g.guiHeight() / 4 + 120 : 0));
            if (panel != null && !(client.gui.screen() instanceof ChatScreen)) draw(g, client, panel, 0x90000000);
        }
        if (coverAt == 0) return;
        double t = (System.nanoTime() - coverAt) / 50_000_000.0;
        if (t >= coverIn + coverHold + coverOut) { coverAt = 0; return; }
        double alpha = t < coverIn ? t / coverIn : t < coverIn + coverHold ? 1 : 1 - (t - coverIn - coverHold) / Math.max(1, coverOut);
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | coverColor);
    }
    public static void overChat(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance(); if (client.level == null || client.player == null || !inSession()) return;
        Panel panel = panel(g, client); if (panel == null) return;
        g.nextStratum(); draw(g, client, panel, 0xF0100406);
    }
    private static void vignette(GuiGraphicsExtractor g) {
        int w = g.guiWidth(), h = g.guiHeight();
        for (int i = 0; i < 10; i++) {
            int color = (int) (0x30 * (1 - i / 10F)) << 24 | 0x3A0006, a = i * 3, b = a + 3;
            g.fill(0, a, w, b, color); g.fill(0, h - b, w, h - a, color); g.fill(a, 0, b, h, color); g.fill(w - b, 0, w - a, h, color);
        }
    }
    private record Row(FormattedCharSequence text, int color) {}
    private record Panel(List<Row> rows, int top, int width) { int bottom() { return top + rows.size() * 10 + 6; } }
    /** Top left, and the chat ends under it. The text comes from the language file, the way from here. A console needs the height, so there the panel is wide and low. */
    private static Panel panel(GuiGraphicsExtractor g, Minecraft client) {
        String goal = goal(); if (goal.isEmpty()) return null;
        int help = objective.getIntOr("help", 0); if (help == 0 && (!dead || objective.getBooleanOr("locked", false))) return null; // nothing to read while the player is getting somewhere
        Font font = client.font; int narrow = Math.min(210, g.guiWidth() / 3 + 20), width = dead ? Math.max(narrow, Math.min(320, g.guiWidth() - 200)) : narrow;
        List<Row> rows = new ArrayList<>();
        java.util.function.BiConsumer<Component, Integer> add = (text, color) -> { for (var line : font.split((FormattedText) text, width - 12)) rows.add(new Row(line, color)); };
        long age = (System.nanoTime() - shownAt) / 1_000_000;
        if (help > 0) add.accept(Component.translatable(goal), age < 2500 && age / 250 % 2 == 0 ? 0xFFFFFFFF : 0xFFFFE27A);
        int[] at = objective.getIntArray("at").orElse(new int[0]);
        if (at.length == 3) {
            double dx = at[0] + 0.5 - client.player.getX(), dz = at[2] + 0.5 - client.player.getZ(); int rest = objective.getIntOr("rest", 0);
            var height = ArrowHeight.of(Math.hypot(dx, dz), at[1] - client.player.getY(), rest); int far = (int) Math.round(Math.hypot(dx, dz)) + height.climb() + rest; // the arrow leads along the way, the metres count all of it
            double turn = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx, dz)) - client.player.getYRot());
            String[] arrows = {"⬆", "⬈", "➡", "⬊", "⬇", "⬋", "⬅", "⬉"};
            // Over or under the goal no direction means anything, and "0 m" sends nobody anywhere.
            var text = Component.literal(height.turns() ? arrows[Math.floorMod((int) Math.round(turn / 45), 8)] + "  " : "");
            add.accept(text.append(Component.translatable("route.unallocated.metres" + height.key(), far)), 0xFF7FD6FF);
        }
        for (int i = 1; i < help; i++) add.accept(Component.translatable(goal + ".help" + i, Component.keybind("key.chat"), Component.keybind("key.use"), Component.keybind("key.sneak")), 0xFFC8C4BB);
        if (!command().isEmpty()) add.accept(Component.translatable("route.unallocated.type", Component.keybind("key.chat"), Component.literal(command()).withColor(0xFFFF55)), 0xFFC8C4BB);
        if (dead && !objective.getBooleanOr("locked", false)) add.accept(Component.translatable("puppet.unallocated.revive_hint"), 0xFFE07070);
        int longest = rows.stream().mapToInt(row -> font.width(row.text)).max().orElse(0);
        return new Panel(rows, fighting() ? 24 : 4, dead ? Math.min(width, longest + 13) : width);
    }
    private static void draw(GuiGraphicsExtractor g, Minecraft client, Panel panel, int back) {
        int top = panel.top; g.fill(4, top, 4 + panel.width, panel.bottom(), back); g.fill(4, top, 6, panel.bottom(), dead ? 0xFFB01020 : 0xFFFFE27A);
        for (int i = 0; i < panel.rows.size(); i++) g.text(client.font, panel.rows.get(i).text, 11, top + 4 + i * 10, panel.rows.get(i).color, true);
    }
}
