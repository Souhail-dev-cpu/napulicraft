package dev.napuli.client;

import dev.napuli.FootballBoards;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

final class FootballCalendarScreen extends NapoliScreen {
    private final FootballBoards.Calendar calendar;
    private int round, fixturePage, fixturePages;

    private FootballCalendarScreen(FootballBoards.Calendar calendar) {
        super(label("title"));
        this.calendar = calendar;
        this.round = calendar.preferredRound();
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(FootballBoards.Calendar.TYPE, (packet, context) ->
                context.client().gui.setScreen(new FootballCalendarScreen(packet)));
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("napuli.football.calendar." + key, args);
    }

    private String groupSuffix() { return calendar.group().isEmpty() ? "" : " " + calendar.group(); }

    private String commandPrefix() { return "calcio campionato " + calendar.division(); }

    @Override protected Component subtitle() {
        var context = label("season_day", calendar.season(), dev.napuli.Hud.date(calendar.today())).copy();
        if (calendar.group().length() == 2) context.append(calendar.group().equals("DL")
                ? " · Quartieri di Napoli" : " · Girone " + calendar.group().charAt(1));
        if (!calendar.club().isBlank()) context.append(" · ").append(calendar.club());
        return context;
    }

    @Override protected void init() {
        layout(550, 245);
        int tabWidth = (panelWidth - 36) / 4;
        for (int i = 0; i < 4; i++) {
            String league = String.valueOf((char) ('A' + i));
            boolean groups = league.equals("C") || league.equals("D");
            var tab = button(left + 12 + i * (tabWidth + 4), top + 38, tabWidth, 19,
                    label("division", league), () -> command("calcio campionato " + league + (groups ? " gironi" : ""), false));
            if (!groups && league.equals(calendar.division())) markSelected(tab);
        }

        button(left + 12, top + 66, 24, 20, Component.literal("‹"), () -> turn(-1)).active = round > 0;
        button(left + panelWidth - 36, top + 66, 24, 20, Component.literal("›"), () -> turn(1)).active = round + 1 < calendar.rounds().size();
        if (!calendar.rounds().isEmpty()) {
            var matches = calendar.rounds().get(round).matches();
            int columns = matches.size() >= 6 && panelWidth >= 380 ? 2 : 1;
            int rows = Math.max(1, Math.min((matches.size() + columns - 1) / columns, (panelHeight - 132) / 15));
            int perPage = rows * columns;
            fixturePages = Math.max(1, (matches.size() + perPage - 1) / perPage);
            fixturePage = Math.min(fixturePage, fixturePages - 1);
            int width = (panelWidth - 24 - (columns - 1) * 6) / columns;
            int first = fixturePage * perPage;
            int height = Math.max(13, matchHeight(rows) - 2);
            for (int i = first; i < Math.min(matches.size(), first + perPage); i++) {
                int slot = i - first;
                addMatch(matches.get(i), left + 12 + (slot % columns) * (width + 6),
                        top + 94 + (slot / columns) * (height + 2), width, height);
            }
            if (fixturePages > 1) {
                button(left + 40, top + 66, 19, 20, Component.literal("−"), () -> turnFixtures(-1)).active = fixturePage > 0;
                button(left + panelWidth - 59, top + 66, 19, 20, Component.literal("+"), () -> turnFixtures(1)).active = fixturePage + 1 < fixturePages;
            }
        }
        if (calendar.canRenew())
            button(left + panelWidth - 110, top + 5, 98, 18, label("renew"), () -> command("calcio nuova_stagione", true));

        int footer = bottom - 26;
        int cell = (panelWidth - 40) / 5;
        button(left + 12, footer, cell, 18, label("table"), () -> command(commandPrefix() + " classifica" + groupSuffix(), false));
        button(left + 16 + cell, footer, cell, 18, label("contracts"), () -> command(commandPrefix() + " contratti" + groupSuffix(), false));
        button(left + 20 + 2 * cell, footer, cell, 18, label("cards"), () -> command("calcio carte", false));
        button(left + 24 + 3 * cell, footer, cell, 18, label("sports"), () -> command("calcio sport", false));
        button(left + 28 + 4 * cell, footer, cell, 18, Component.translatable("gui.done"), this::onClose);
    }

    private int matchHeight(int count) { return Math.max(12, Math.min(29, (panelHeight - 132) / Math.max(1, count))); }

    private void addMatch(FootballBoards.Match match, int x, int y, int width, int h) {
        boolean playing = match.status() == FootballBoards.Status.PLAYING;
        var caption = label(playing ? "resume" : "play", match.home(), match.away());
        var row = new Button(x, y, width, h, caption,
                b -> command("calcio partita " + match.id(), true), s -> s.get()) {
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
                drawMatch(g, match, getX(), getY(), getWidth(), getHeight(), active && isHoveredOrFocused());
            }
        };
        row.active = match.playable();
        row.setTooltip(Tooltip.create(Component.literal(match.home() + " – " + match.away())
                .append(" · ").append(label(match.status().name().toLowerCase(Locale.ROOT)))));
        addRenderableWidget(row);
    }

    private void drawMatch(GuiGraphicsExtractor g, FootballBoards.Match match, int x, int y, int w, int h, boolean highlighted) {
        int end = x + w, mid = x + w / 2, at = y + Math.max(1, (h - 8) / 2);
        g.fill(x, y, end, y + h, highlighted ? HOVER : match.personal() ? 0xff234450 : SURFACE);
        g.fill(x, y + 2, x + 3, y + h - 2, 0xff000000 | match.homeColor());
        g.fill(end - 3, y + 2, end, y + h - 2, 0xff000000 | match.awayColor());
        int side = h >= 23 ? y + 4 : at;
        String home = fit(font, match.home(), w / 2 - 38);
        g.text(font, home, mid - 27 - font.width(home), side, TEXT, false);
        g.text(font, fit(font, match.away(), w / 2 - 38), mid + 27, side, TEXT, false);
        boolean result = match.status() == FootballBoards.Status.FINAL || match.status() == FootballBoards.Status.PLAYING;
        String score = result ? match.homeGoals() + " – " + match.awayGoals() : "·";
        g.fill(mid - 22, y + 2, mid + 22, y + h - 2, 0xff102630);
        g.text(font, score, mid - font.width(score) / 2, side, result ? GOLD : ACCENT, false);
        if (h >= 23) {
            String status = label(match.status().name().toLowerCase(Locale.ROOT)).getString();
            g.text(font, status, mid - font.width(status) / 2, y + 15, match.playable() ? ACCENT : MUTED, false);
            if (match.personal()) g.text(font, "◆", x + 8, side, ACCENT, false);
            if (match.playable()) g.text(font, "›", end - 11, side, ACCENT, false);
        }
        if (highlighted) border(g, x, y, w, h, ACCENT);
    }

    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        if (calendar.rounds().isEmpty()) {
            g.text(font, label("empty"), left + 12, top + 100, MUTED, false);
            return;
        }
        var day = calendar.rounds().get(round);
        String date = label("round_day", round + 1, calendar.rounds().size(), dev.napuli.Hud.date(day.day())).getString();
        String line = fit(font, date, panelWidth - 86);
        g.text(font, line, left + (panelWidth - font.width(line)) / 2, top + 71, GOLD, false);
    }

    private void turn(int direction) {
        round += direction;
        fixturePage = 0;
        rebuildWidgets();
    }

    private void turnFixtures(int delta) {
        fixturePage += delta;
        rebuildWidgets();
    }

    private void command(String line, boolean close) {
        if (minecraft.getConnection() == null) return;
        minecraft.getConnection().sendCommand(line);
        if (close) onClose();
    }
}
