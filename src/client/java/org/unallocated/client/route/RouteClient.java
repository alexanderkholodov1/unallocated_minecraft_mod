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

/** What the route draws on this screen: the objective that never leaves, the dead player's view, covers and scares. */
public final class RouteClient {
    private static CompoundTag objective = new CompoundTag();
    private static long shownAt, coverAt; private static int coverColor, coverIn, coverHold, coverOut;
    private static boolean dead, reviveAsked;
    private RouteClient() {}

    public static boolean dead() { return dead; }
    /** True inside a running story: changes of world are drawn as plain darkness. */
    public static boolean inSession() { return ClientSession.act() != Act.CONTRACT && ClientSession.act() != Act.EPILOGUE; }
    /** Language key of the goal on screen, or an empty string. For tests. */
    public static String goal() { return objective.getStringOr("goal", ""); }
    public static String command() { return objective.getStringOr("command", ""); }

    /** How long a text of the story needs on screen, in ticks: a second and a half to notice it, then about 75 words a minute. */
    public static int readingTicks(int most, Component... texts) {
        int words = 0;
        for (Component text : texts) if (text != null && !text.getString().isBlank()) words += text.getString().strip().split("\\s+").length;
        return Math.min(most, 30 + 16 * words);
    }

    public static void initialize() {
        ClientSession.onEffect(RouteClient::effect);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { objective = new CompoundTag(); coverAt = 0; setDead(false); });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean asked = reviveAsked; reviveAsked = false;
            if (asked && dead && client.player != null && client.gui.screen() == null && !objective.getBooleanOr("locked", false)) client.gui.setScreen(new ReviveScreen());
        });
    }
    public static void key(int key) { if (key == InputConstants.KEY_R && Minecraft.getInstance().gui.screen() == null) reviveAsked = true; }
    private static void setDead(boolean on) {
        dead = on; ThreadEntity.clientPuppet = on; Minecraft client = Minecraft.getInstance();
        if (!on && client.gui.screen() instanceof ReviveScreen) client.gui.setScreen(null);
    }
    private static void effect(EffectPayload payload) {
        Minecraft client = Minecraft.getInstance(); CompoundTag data = payload.args();
        switch (payload.effectId()) {
            case "route.objective" -> { if (!data.getStringOr("goal", "").equals(goal())) shownAt = System.nanoTime(); objective = data; }
            case "route.dead" -> setDead(data.getBooleanOr("on", false));
            case "route.cover" -> cover(data.getIntOr("color", 0), data.getIntOr("in", 1), data.getIntOr("hold", 5), data.getIntOr("out", 10));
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
    public static void overlay(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance(); if (client.level == null) return;
        if (dead) vignette(g);
        if (inSession() && client.player != null && !(client.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen) && !(client.gui.screen() instanceof ChatScreen)) panel(g, client, 0x90000000);
        if (coverAt == 0) return;
        double t = (System.nanoTime() - coverAt) / 50_000_000.0;
        if (t >= coverIn + coverHold + coverOut) { coverAt = 0; return; }
        double alpha = t < coverIn ? t / coverIn : t < coverIn + coverHold ? 1 : 1 - (t - coverIn - coverHold) / Math.max(1, coverOut);
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | coverColor);
    }
    public static void overChat(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance(); if (client.level == null || client.player == null || !inSession()) return;
        g.nextStratum(); panel(g, client, 0xF0100406);
    }
    private static void vignette(GuiGraphicsExtractor g) {
        int w = g.guiWidth(), h = g.guiHeight();
        for (int i = 0; i < 10; i++) {
            int color = (int) (0x60 * (1 - i / 10F)) << 24 | 0x3A0006, a = i * 3, b = a + 3;
            g.fill(0, a, w, b, color); g.fill(0, h - b, w, h - a, color); g.fill(a, 0, b, h, color); g.fill(w - b, 0, w - a, h, color);
        }
    }
    /** Top left, where no chat, boss bar or board is drawn. The text comes from the language file, the way from here. */
    private static void panel(GuiGraphicsExtractor g, Minecraft client, int back) {
        String goal = goal(); if (goal.isEmpty()) return;
        Font font = client.font; int help = objective.getIntOr("help", 0), width = Math.min(210, g.guiWidth() / 3 + 20);
        record Row(FormattedCharSequence text, int color) {}
        List<Row> rows = new ArrayList<>();
        java.util.function.BiConsumer<Component, Integer> add = (text, color) -> { for (var line : font.split((FormattedText) text, width - 12)) rows.add(new Row(line, color)); };
        long age = (System.nanoTime() - shownAt) / 1_000_000;
        add.accept(Component.translatable(goal), age < 2500 && age / 250 % 2 == 0 ? 0xFFFFFFFF : 0xFFFFE27A);
        int[] at = objective.getIntArray("at").orElse(new int[0]);
        if (at.length == 3) {
            double dx = at[0] + 0.5 - client.player.getX(), dz = at[2] + 0.5 - client.player.getZ(); int far = (int) Math.round(Math.hypot(dx, dz)) + objective.getIntOr("rest", 0); // the arrow leads along the way, the metres count all of it
            double turn = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx, dz)) - client.player.getYRot());
            String[] arrows = {"⬆", "⬈", "➡", "⬊", "⬇", "⬋", "⬅", "⬉"};
            add.accept(Component.literal(arrows[Math.floorMod((int) Math.round(turn / 45), 8)] + "  ").append(Component.translatable("route.unallocated.metres", far)), 0xFF7FD6FF);
        }
        for (int i = 1; i <= help; i++) add.accept(Component.translatable(goal + ".help" + i, Component.keybind("key.chat"), Component.keybind("key.use"), Component.keybind("key.sneak")), 0xFFC8C4BB);
        if (!command().isEmpty() && help > 0) add.accept(Component.translatable("route.unallocated.type", Component.keybind("key.chat"), Component.literal(command()).withColor(0xFFFF55)), 0xFFC8C4BB);
        var facts = objective.getListOrEmpty("facts");
        for (int i = 0; i < facts.size(); i++) add.accept(Component.translatable("fact.unallocated." + facts.getStringOr(i, "")), 0xFF9BE39B);
        if (dead) add.accept(Component.translatable(objective.getBooleanOr("locked", false) ? "puppet.unallocated.no_return" : "puppet.unallocated.revive_hint"), 0xFFE07070);
        int top = objective.getBooleanOr("locked", false) ? 24 : 4, h = rows.size() * 10 + 6; g.fill(4, top, 4 + width, top + h, back); g.fill(4, top, 6, top + h, dead ? 0xFFB01020 : 0xFFFFE27A);
        for (int i = 0; i < rows.size(); i++) g.text(font, rows.get(i).text, 11, top + 4 + i * 10, rows.get(i).color, true);
    }
}
