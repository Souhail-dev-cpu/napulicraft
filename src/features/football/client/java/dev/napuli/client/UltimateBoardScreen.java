package dev.napuli.client;

import dev.napuli.CompanionBoard;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

final class UltimateBoardScreen extends NapoliScreen {
    private final CompanionBoard board;
    private final boolean home;
    private int page;
    private int pages;

    UltimateBoardScreen(CompanionBoard board) {
        super(board.title());
        this.board = board;
        this.home = board.page().equals("ultimate/home");
    }

    @Override protected Component subtitle() {
        return home ? board.entries().getFirst().detail() : Component.empty();
    }

    @Override protected void init() {
        layout(540, 270);
        var entries = board.entries();
        String back = home ? "calcio" : entries.getLast().command();
        int start = home ? 1 : 0;
        int end = home ? entries.size() : entries.size() - 1;
        int columns = home && panelWidth >= 340 ? 2 : 1;
        int gridTop = top + (home ? 44 : 32);
        int gridHeight = Math.max(0, bottom - 42 - gridTop);
        int rows = Math.max(1, Math.min(6, (gridHeight + 5) / 34));
        int rowHeight = Math.max(1, Math.min(40, (gridHeight - (rows - 1) * 5) / rows));
        int perPage = rows * columns;
        pages = Math.max(1, (end - start + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        int cardWidth = (panelWidth - 24 - (columns - 1) * 7) / columns;
        int first = start + page * perPage;
        for (int i = first; i < Math.min(end, first + perPage); i++) {
            var item = entries.get(i);
            int slot = i - first;
            int x = left + 12 + slot % columns * (cardWidth + 7);
            int y = gridTop + slot / columns * (rowHeight + 5);
            card(x, y, cardWidth, rowHeight, item.title(), item.detail(), !item.command().isEmpty(),
                    () -> command(item.command()));
        }

        int footer = bottom - 26;
        if (pages > 1) {
            button(left + 12, footer, 22, Component.literal("‹"), () -> turn(-1)).active = page > 0;
            button(left + 38, footer, 22, Component.literal("›"), () -> turn(1)).active = page + 1 < pages;
        }
        int buttonWidth = Math.min(88, (panelWidth - 26) / 3);
        button(left + panelWidth - 16 - buttonWidth * 2, footer, buttonWidth,
                Component.literal("Indietro"), () -> command(back));
        button(left + panelWidth - 12 - buttonWidth, footer, buttonWidth,
                Component.translatable("gui.done"), this::onClose);
    }

    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        if (pages > 1) g.text(font, (page + 1) + " / " + pages, left + 67, bottom - 19, MUTED, false);
    }

    private void turn(int delta) {
        page += delta;
        rebuildWidgets();
    }

    private void command(String command) {
        if (minecraft.getConnection() != null) minecraft.getConnection().sendCommand(command);
    }
}
