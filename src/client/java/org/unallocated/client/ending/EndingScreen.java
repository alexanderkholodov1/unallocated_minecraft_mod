package org.unallocated.client.ending;

import net.minecraft.client.resources.sounds.SoundInstance;

import com.mojang.blaze3d.platform.InputConstants;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.unallocated.client.route.Pages;

/** The closing, told like the message at the beginning: on black, one card at a time and at the player's own pace, and then who made it. */
public final class EndingScreen extends Screen {
    private static final double CHARS_PER_TICK = 1.6;
    private static final URI FOLLOW = URI.create("https://github.com/alexanderkholodov1");
    private static final int CREDITS = 8;
    private final Component heading, back;
    private final List<String> cards = new ArrayList<>();
    /** From this card on it is about the ending that was reached, so its name is over the text. */
    private final int own;
    private int card; private double shown;
    private boolean done;
    /** The closing piece while it plays; it starts again for as long as this screen is read. */
    private SoundInstance piece;
    private final String ending;

    /** @param message cards, one to a line; the last two are the ending's own and the one about the others */
    public EndingScreen(Component heading, Component message, Component back, String ending) {
        super(heading);
        this.ending = ending; this.heading = heading; this.back = back;
        for (String part : message.getString().split("\n")) if (!part.isBlank()) cards.add(part.strip());
        if (cards.isEmpty()) cards.add("");
        own = Math.max(0, cards.size() - 2);
    }

    @Override
    protected void init() {
        clearWidgets();         if (!done) return;
        int w = 200, y = height - 34;
        addRenderableWidget(Button.builder(Component.translatable("credits.unallocated.follow"), ConfirmLinkScreen.confirmLink(this, FOLLOW)).bounds(width / 2 - w - 4, y, w, 20).build());
        addRenderableWidget(Button.builder(back, b -> { minecraft.getSoundManager().stop(); minecraft.gui.setScreen(new TitleScreen()); }).bounds(width / 2 + 4, y, w, 20).build());
    }

    /** True once every card has been read and the return button is shown. */
    public boolean finished() { return done; }

    @Override
    public void tick() {
        if (!done) shown += CHARS_PER_TICK;
        // From the ticks and not from the making of the screen: leaving the world stops every sound right after that.
        if (piece == null || !minecraft.getSoundManager().isActive(piece)) piece = Pages.sound("music." + ending.toLowerCase(java.util.Locale.ROOT), 0.8F, 1);
        minecraft.getMusicManager().stopPlaying(); // the title-screen music must not start over the ending
    }

    private void advance() {
        if (shown < cards.get(card).length()) { shown = cards.get(card).length(); return; }
        if (card + 1 < cards.size()) { card++; shown = 0; return; }
        done = true; init();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!done) { advance(); return true; }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!done && (event.key() == InputConstants.KEY_SPACE || event.key() == InputConstants.KEY_RETURN)) { advance(); return true; }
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
        float scale = Pages.scale(); if (done) { credits(graphics, scale); return; }
        if (card >= own) Pages.centered(graphics, font, heading.getVisualOrderText(), width, 30 * scale, scale, 0xFFC8303C);
        String full = cards.get(card); var whole = font.split(Component.literal(full), (int) (Math.min(380 * scale, width - 60) / scale)); int left = (int) shown;
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (var line : whole) {
            var some = new StringBuilder(); line.accept((at, style, letter) -> { some.appendCodePoint(letter); return true; });
            lines.add(Component.literal(some.substring(0, Math.clamp(left, 0, some.length()))).getVisualOrderText()); left -= some.length() + 1;
        }
        Pages.lines(graphics, font, lines, (width - whole.stream().mapToInt(font::width).max().orElse(0) * scale) / 2, height / 2F - whole.size() * Pages.LINE * scale / 2, scale, 0xFFD8D4CB);
        if (shown >= full.length()) Pages.centered(graphics, font, Component.translatable("intro.unallocated.next").getVisualOrderText(), width, height - 34, 1, 0xFF6E6A63);
        graphics.text(font, Component.literal((card + 1) + "/" + cards.size()), width - 40, height - 34, 0xFF4A4A4A, false);
    }
    private void credits(GuiGraphicsExtractor graphics, float scale) {
        float y = Math.max(16, (height - 50 - (CREDITS * 18 + 24) * scale) / 2);
        for (int i = 0; i < CREDITS; i++) {
            boolean title = i == 0, small = i == CREDITS - 1; float size = title ? scale * 2 : scale;
            for (var line : font.split(Component.translatable("credits.unallocated." + i), (int) ((width - 40) / size))) { Pages.centered(graphics, font, line, width, y, size, title ? 0xFFC8303C : small ? 0xFF6E6A63 : 0xFFD8D4CB); y += Pages.LINE * size; }
            y += 6 * scale;
        }
    }
}
