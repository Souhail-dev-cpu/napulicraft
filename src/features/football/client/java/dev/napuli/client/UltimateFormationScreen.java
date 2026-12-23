package dev.napuli.client;

import dev.napuli.CompanionBoard;
import dev.napuli.FootballLineup;
import java.util.ArrayList;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

final class UltimateFormationScreen extends NapoliScreen {
    private static final int LAWN = 0xff173c35, STRIPE = 0xff1d473e, LINE = 0xff59877a;
    private static final double[] HEIGHTS = {.89, .72, .39, .39, .1, .72, .72, .72, .555, .22, .22};
    private final CompanionBoard board;
    private int x, y, pitchWidth, pitchHeight;
    private boolean showBench;

    UltimateFormationScreen(CompanionBoard board) {
        super(board.title());
        this.board = board;
    }

    @Override protected Component subtitle() {
        return Component.literal(showBench ? "Panchina · migliori riserve disponibili" : "4-3-3 · Intesa: stesso club, campionato o paese estero. Ogni punto vale +1 OVR");
    }

    @Override protected void init() {
        layout(552, 300);
        x = left + 12;
        y = top + 42;
        pitchWidth = panelWidth - 24;
        pitchHeight = Math.max(10, bottom - 39 - y);
        int footer = bottom - 27;
        var entries = board.entries();
        int slotCount = FootballLineup.SIZE;
        var actions = new ArrayList<CompanionBoard.Entry>();
        var reserves = new ArrayList<CompanionBoard.Entry>();
        for (int i = slotCount; i < entries.size() - 1; i++) {
            var entry = entries.get(i);
            if (entry.command().isEmpty()) reserves.add(entry);
            else actions.add(entry);
        }
        if (showBench) {
            int columns = pitchWidth >= 280 ? 2 : 1;
            int rows = (reserves.size() + columns - 1) / columns;
            int itemHeight = Math.max(1, Math.min(38, pitchHeight / Math.max(1, rows)));
            int cellWidth = (pitchWidth - (columns - 1) * 5) / columns;
            for (int i = 0; i < reserves.size(); i++) {
                var item = reserves.get(i);
                int px = x + (i % columns) * (cellWidth + 5);
                var title = itemHeight >= 28 ? item.title() : item.title().copy().append(" · ").append(item.detail());
                card(px, y + (i / columns) * itemHeight, cellWidth, Math.max(1, itemHeight - 2),
                        title, item.detail(), false, () -> {});
            }
        } else if (pitchHeight >= 72) {
            int width = Math.min(88, Math.max(32, pitchWidth / 5));
            int height = pitchHeight >= 118 ? 23 : 17;
            for (int slot = 0; slot < slotCount; slot++) {
                var position = FootballLineup.position(slot);
                var entry = entries.get(slot);
                int px = x + Math.round((float) (pitchWidth * (.50 + position.lane() * .45))) - width / 2;
                int py = y + Math.round((float) (pitchHeight * HEIGHTS[slot])) - height / 2;
                starter(entry, px, py, width, height);

            }
        }

        int actionCount = actions.size() + 1 + (reserves.isEmpty() ? 0 : 1);
        int cell = (pitchWidth - (actionCount - 1) * 4) / actionCount;
        int fx = x;
        for (var action : actions) {
            String label = action.title().getString().equals("Ritira la rosa pubblicata") ? "Ritira" : action.title().getString();
            if (label.equals("Pubblica") || label.equals("Aggiorna")) label += " rosa";
            button(fx, footer, cell, Component.literal(label), () -> command(action.command()));
            fx += cell + 4;
        }
        if (!reserves.isEmpty()) {
            button(fx, footer, cell, Component.literal(showBench ? "Titolari" : "Panchina"), () -> {
                showBench = !showBench;
                rebuildWidgets();
            });
            fx += cell + 4;
        }
        button(fx, footer, cell, Component.literal("Indietro"), () -> command(entries.getLast().command()));
    }

    private void starter(CompanionBoard.Entry entry, int px, int py, int width, int height) {
        String[] details = entry.detail().getString().split(" · ", 3);
        String code = details[0];
        String rating = details.length > 1 ? details[1].replace(" OVR", "") : "";
        String surname = entry.title().getString();
        surname = surname.substring(surname.lastIndexOf(' ') + 1);
        String playerName = surname;
        int known = entry.detail().getString().lastIndexOf("Intesa ");
        int knows = known < 0 ? -1 : entry.detail().getString().charAt(known + 7) - '0';
        var message = entry.title().copy().append(" · ").append(entry.detail());
        var tile = new Button(px, py, width, height, message, clicked -> command(entry.command()), entryText -> entryText.get()) {
            @Override protected void extractContents(GuiGraphicsExtractor g) {
                int x = getX(), y = getY();
                g.fill(x + 1, y + 2, x + getWidth() + 1, y + getHeight() + 1, 0x55101a22);
                g.fill(x, y, x + getWidth(), y + getHeight(), active && (isHovered() || isFocused()) ? HOVER : 0xff152b32);
                if (active && (isHovered() || isFocused())) border(g, x, y, getWidth(), getHeight(), ACCENT);
                // chemistry: three lights under the card
                if (knows >= 0) for (int i = 0; i < 3; i++) g.fill(x + getWidth() / 2 - 8 + i * 6, y + 5, x + getWidth() / 2 - 4 + i * 6, y + 9, i < knows ? knows == 3 ? SUCCESS : GOLD : 0xff3a555e);
                if (getHeight() >= 20) {
                    g.text(font, rating, x + 4, y + 3, GOLD, false);
                    g.text(font, code, x + getWidth() - font.width(code) - 4, y + 3, ACCENT, false);
                    String name = fit(font, playerName, getWidth() - 8);
                    g.text(font, name, x + (getWidth() - font.width(name)) / 2, y + 13, TEXT, false);
                } else {
                    String name = fit(font, code + " " + playerName, getWidth() - 7);
                    g.text(font, name, x + (getWidth() - font.width(name)) / 2, y + 5, TEXT, false);
                }
            }
        };
        tile.active = !entry.command().isEmpty();
        tile.setTooltip(Tooltip.create(entry.title().copy().append("\n").append(entry.detail())));
        addRenderableWidget(tile);
    }

    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        if (showBench || pitchHeight < 72) return;
        g.fill(x, y, x + pitchWidth, y + pitchHeight, LAWN);
        for (int i = 0; i < 8; i += 2) {
            int start = y + pitchHeight * i / 8;
            g.fill(x, start, x + pitchWidth, y + pitchHeight * (i + 1) / 8, STRIPE);
        }
        border(g, x, y, pitchWidth, pitchHeight, LINE);
        g.fill(x + 1, y + pitchHeight / 2, x + pitchWidth - 1, y + pitchHeight / 2 + 1, LINE);
        int box = pitchWidth / 3, depth = pitchHeight / 6;
        border(g, x + (pitchWidth - box) / 2, y, box, depth, LINE);
        border(g, x + (pitchWidth - box) / 2, y + pitchHeight - depth, box, depth, LINE);
        int centerX = x + pitchWidth / 2, centerY = y + pitchHeight / 2;
        for (int i = 0; i < 40; i++) {
            double angle = i * Math.PI / 20;
            int cx = centerX + (int) Math.round(Math.cos(angle) * 12);
            int cy = centerY + (int) Math.round(Math.sin(angle) * 12);
            g.fill(cx, cy, cx + 1, cy + 1, LINE);
        }
    }

    private void command(String command) {
        if (!command.isEmpty() && minecraft.getConnection() != null) minecraft.getConnection().sendCommand(command);
    }
}
