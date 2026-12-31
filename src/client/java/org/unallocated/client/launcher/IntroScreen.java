package org.unallocated.client.launcher;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.unallocated.client.route.Leak;
import org.unallocated.client.route.Pages;

/**
 * Before the world: whose server it is and why you are joining (Noor's message), told slowly on black, then the server
 * as it appears in a multiplayer list. A player who knows nothing about the mod gets the context here.
 */
public final class IntroScreen extends Screen {
    public static final List<String> ARRIVALS = List.of("message");
    private static final int CARDS = 5;
    /** The last card is the one that says nobody answers: it comes out of the dark, after a silence. */
    private static final int SILENCE = 34, LEAKS = 30, LEAKED = 26;
    private final String arrival;
    private final boolean returning;
    private final Runnable join;
    private int card, age, listed;
    private double shown;
    private boolean list;

    public IntroScreen(String arrival, Runnable join) { this(arrival, false, join); }

    public IntroScreen(String arrival, boolean returning, Runnable join) {
        super(Component.translatable("intro.unallocated.title"));
        this.arrival = arrival;
        this.returning = returning;
        this.join = join;
    }

    private int cards() { return CARDS + (returning ? 1 : 0); }
    private boolean last() { return card == cards() - 1; }
    private String text() {
        if (returning && card == 0) return Component.translatable("intro.unallocated.returning").getString();
        return Component.translatable("intro.unallocated." + arrival + "." + (returning ? card - 1 : card)).getString();
    }

    @Override
    protected void init() {
        clearWidgets(); if (!list) return;
        int w = row(); addRenderableWidget(Button.builder(Component.translatable("intro.unallocated.join"), button -> join.run()).bounds((width - w) / 2, height / 2 + (int) (30 * Pages.scale()), w, 20).build());
    }
    private int row() { return Math.min((int) (305 * Pages.scale()), width - 40); }

    @Override
    public void tick() {
        if (list) { if (++listed == LEAKS) Pages.sound("fx.glitch", 0.5F, 0.7F); return; }
        age++; if (last() && age < SILENCE) return;
        String full = text(); if (shown >= full.length()) return;
        if (last() && shown == 0) Pages.sound("ui.heartbeat", 1, 0.7F);
        // It is told, not printed: a breath at the end of each sentence.
        char before = shown < 1 ? ' ' : full.charAt((int) shown - 1); shown += last() ? 0.7 : before == '.' || before == '?' || before == ':' ? 0.22 : 1.5;
    }

    private void advance() {
        if (last() && age < SILENCE) return;
        int length = text().length();
        if (shown < length) { shown = length; return; }
        if (!last()) { card++; shown = age = 0; return; }
        list = true; init();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!list) { advance(); return true; }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!list && (event.key() == InputConstants.KEY_SPACE || event.key() == InputConstants.KEY_RETURN)) { advance(); return true; }
        if (!list && event.key() == InputConstants.KEY_ESCAPE) { list = true; init(); return true; }
        return super.keyPressed(event);
    }

    @Override
    public boolean shouldCloseOnEsc() { return false; }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xFF050505);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        float scale = Pages.scale(); if (list) { serverRow(graphics, scale); return; }
        String full = text(); var whole = font.split(Component.literal(full), (int) (Math.min(360 * scale, width - 60) / scale)); // broken as the whole is, so no word jumps to the next line
        int left = (int) shown; float y = height / 2F - whole.size() * Pages.LINE * scale / 2, x = (width - whole.stream().mapToInt(font::width).max().orElse(0) * scale) / 2;
        var lines = new java.util.ArrayList<net.minecraft.util.FormattedCharSequence>();
        for (var line : whole) {
            var some = new StringBuilder(); line.accept((at, style, letter) -> { some.appendCodePoint(letter); return true; });
            lines.add(Component.literal(some.substring(0, Math.clamp(left, 0, some.length()))).getVisualOrderText()); left -= some.length() + 1;
        }
        Pages.lines(graphics, font, lines, x, y, scale, 0xFFD8D4CB);
        if (shown >= full.length()) Pages.centered(graphics, font, Component.translatable("intro.unallocated.next").getVisualOrderText(), width, height - 34, 1, 0xFF6E6A63);
    }

    /** The friends' server as a multiplayer list shows it: three of the four are on it. For a moment its line says something else. */
    private void serverRow(GuiGraphicsExtractor graphics, float scale) {
        int w = (int) (row() / scale); graphics.pose().pushMatrix(); graphics.pose().translate((width - row()) / 2F, height / 2F - 30 * scale); graphics.pose().scale(scale, scale);
        graphics.text(font, Component.translatable("intro.unallocated.list"), 0, -22, 0xFFFFFFFF, false);
        graphics.fill(-2, -2, w + 2, 36, 0xFF2B2B2B);
        graphics.fill(0, 0, 32, 32, 0xFF3C5A2E); graphics.fill(6, 6, 26, 26, 0xFF5C8A3F); graphics.fill(12, 12, 20, 20, 0xFF2A1A12);
        graphics.text(font, Component.translatable("intro.unallocated.motd.0"), 36, 1, 0xFFFFFFFF, false);
        int leaking = listed - LEAKS; boolean leaks = leaking >= 0 && leaking < LEAKED;
        if (leaks) graphics.text(font, Leak.text(Component.translatable("intro.unallocated.leak").getString(), leaking * 50L), 36 + (leaking % 5 == 0 ? 2 : 0), 12, 0xFF000000 | Leak.COLOR, false);
        else graphics.text(font, Component.translatable("intro.unallocated.motd.1"), 36, 12, 0xFFAAAAAA, false);
        graphics.text(font, "Kai, Zuri, Noor", 36, 22, 0xFF7F7F7F, false);
        graphics.text(font, "3/4", w - font.width("3/4") - 14, 1, 0xFFAAAAAA, false);
        for (int bar = 0; bar < 5; bar++) graphics.fill(w - 11 + bar * 2, 9 - 2 - bar * 2, w - 10 + bar * 2, 9, 0xFF55FF55);
        graphics.pose().popMatrix();
    }
}
