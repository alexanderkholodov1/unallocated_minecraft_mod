package org.unallocated.client.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.unallocated.client.route.Leak;
import org.unallocated.client.route.Pages;
import org.unallocated.contract.ContractSubmission;

/** Static, silent agreement; warnings are visible without opening the optional data list. */
public final class ContractScreen extends Screen {
    private final Screen next;
    private boolean reading;
    private final long opened = System.nanoTime() / 1_000_000;
    private int page;
    private List<FormattedCharSequence> dataLines = List.of();
    private int linesPerPage;

    public ContractScreen(Screen next) {
        super(text("title"));
        this.next = next;
    }

    private static Component text(String key) {
        return Component.translatable("contract.unallocated." + key);
    }

    private float scale = 1;
    private int block, left, top, body;

    /** Everything is one block in the middle of the window, and it grows with it. */
    @Override
    protected void init() {
        scale = Pages.scale();
        block = Math.min(width - 40, (int) (400 * scale)); left = (width - block) / 2; int words = (int) (block / scale);
        if (reading) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            for (String key : List.of("uses.current", "uses.local", "uses.absent", "uses.future", "uses.lore")) {
                if (!lines.isEmpty()) lines.add(FormattedCharSequence.EMPTY);
                lines.addAll(font.split(text(key), words));
            }
            dataLines = List.copyOf(lines);
            linesPerPage = Math.max(1, (int) ((height - 120 - 24 * scale) / (12 * scale)));
            page = Math.min(page, pageCount() - 1); body = Math.min(dataLines.size(), linesPerPage);
        } else body = font.split(text("warnings"), words).size() + 1 + font.split(text("body"), words).size() + 2;
        int tall = (int) ((24 + body * 12) * scale) + 60; top = Math.max(12, (height - tall) / 2); int y = top + (int) ((24 + body * 12) * scale) + 8;
        if (reading) {
            int third = (block - 8) / 3;
            boolean pages = pageCount() > 1; // on one page there is nowhere to turn to
            if (pages) { var previous = addRenderableWidget(new ContractButton(left, y, third, text("previous"), button -> changePage(-1))); previous.active = page > 0; }
            addRenderableWidget(new ContractButton(pages ? left + third + 4 : left, y, pages ? third : block, text("back"), button -> showAgreement()));
            if (pages) { var forward = addRenderableWidget(new ContractButton(left + 2 * (third + 4), y, third, text("next"), button -> changePage(1))); forward.active = page + 1 < pageCount(); }
        } else addRenderableWidget(new ContractButton(left, y, block, text("read"), button -> { reading = true; rebuildWidgets(); }));
        addRenderableWidget(new ContractButton(left, y + 26, block, text("accept"), button -> accept()));
    }

    private int pageCount() {
        return Math.max(1, (dataLines.size() + linesPerPage - 1) / linesPerPage);
    }

    private void changePage(int delta) {
        page += delta;
        rebuildWidgets();
    }

    private void showAgreement() {
        reading = false;
        rebuildWidgets();
    }

    private void accept() {
        ContractClient.accept(new ContractSubmission(ContractSubmission.Method.CLICKED, ""), next);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return reading;
    }

    @Override
    public void onClose() {
        // Escape only leaves the optional list. It never fabricates acceptance.
        if (reading) showAgreement();
    }

    @Override
    public Component getNarrationMessage() {
        if (reading) {
            return text("uses.title").copy().append(". ").append(text("uses.current")).append(". ")
                    .append(text("uses.local")).append(". ").append(text("uses.absent")).append(". ")
                    .append(text("uses.future")).append(". ").append(text("uses.lore"));
        }
        return getTitle().copy().append(". ").append(text("warnings")).append(". ").append(text("body"));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xFF111519);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int words = (int) (block / scale); float line = 12 * scale, y = top + 24 * scale;
        Pages.lines(graphics, font, font.split(reading ? text("uses.title") : getTitle(), words), left, top, scale, 0xFFE3DED2);
        if (reading) {
            Pages.lines(graphics, font, dataLines.subList(page * linesPerPage, Math.min(dataLines.size(), (page + 1) * linesPerPage)), left, y, scale, 0xFFE3DED2);
            if (pageCount() > 1) graphics.text(font, Component.literal((page + 1) + " / " + pageCount()), left + block + 6, top, 0xFFB6B6AF, false);
            return;
        }
        var warnings = font.split(text("warnings"), words); Pages.lines(graphics, font, warnings, left, y, scale, 0xFFFFCD89); y += (warnings.size() + 1) * line;
        var agreed = font.split(text("body"), words); Pages.lines(graphics, font, agreed, left, y, scale, 0xFFE3DED2); y += (agreed.size() + 0.5F) * line;
        // Once there has been time to read what is asked, a line that is not part of it shows through now and then, and is gone.
        long since = System.nanoTime() / 1_000_000 - opened - 300L * (text("body").getString() + " " + text("warnings").getString()).split("\\s+").length; if (since < 0) return;
        long beat = since % 7000; if (beat < 3000 || beat > 6200) return; // long enough to be read once it settles
        String leak = Leak.text(text("leak").getString(), beat - 3000);
        Pages.lines(graphics, font, font.split(Component.literal(leak), words), left + (beat / 90 % 7 == 0 ? 4 : 0), y, scale, 0xFF000000 | Leak.COLOR);
    }

    private static final class ContractButton extends Button.Plain {
        private ContractButton(int x, int y, int width, Component label, Button.OnPress action) {
            super(x, y, width, 20, label, action, Supplier::get);
        }
    }
}
