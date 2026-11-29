package dev.napuli.client;

import dev.napuli.FootballStats;
import dev.napuli.FootballKeeperRatings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class FootballAttributesScreen extends NapoliScreen {
    static final String[] CATEGORIES = {"pace", "shooting", "passing", "dribbling", "defense", "physical"};
    static final String[] KEEPER = {"diving", "handling", "kicking", "reflexes", "keeper_speed", "positioning"};
    private static final String[][] KEEPER_DETAILS = {{}, {}, {}, {"reactions"}, {"acceleration", "sprint_speed"}, {}};
    private static final String[][] DETAILS = {
            {"acceleration", "sprint_speed"},
            {"finishing", "shot_power"},
            {"short_passing", "long_passing"},
            {"ball_control", "skill_moves"},
            {"interceptions", "standing_tackle"},
            {"stamina", "strength"}
    };

    private final Screen parent;
    private final String name;
    private final Component description;
    private final int overall;
    private final FootballStats.Ratings ratings, baseRatings;
    private final int overallBoost;
    private final FootballKeeperRatings keeper, baseKeeper;
    private Component matchRecord = Component.empty();

    FootballAttributesScreen(Screen parent, String name, Component description, int overall, FootballStats.Ratings ratings) {
        this(parent, name, description, overall, ratings, 0, ratings);
    }

    FootballAttributesScreen(Screen parent, String name, Component description, int overall,
                             FootballStats.Ratings ratings, int overallBoost, FootballStats.Ratings baseRatings) {
        this(parent, name, description, overall, ratings, overallBoost, baseRatings, null, null);
    }

    FootballAttributesScreen(Screen parent, String name, Component description, int overall, int overallBoost,
                             FootballKeeperRatings keeper, FootballKeeperRatings baseKeeper) {
        this(parent, name, description, overall, null, overallBoost, null, keeper, baseKeeper);
    }

    private FootballAttributesScreen(Screen parent, String name, Component description, int overall,
                                     FootballStats.Ratings ratings, int overallBoost, FootballStats.Ratings baseRatings,
                                     FootballKeeperRatings keeper, FootballKeeperRatings baseKeeper) {
        super(label("details"));
        this.keeper = keeper;
        this.baseKeeper = baseKeeper;
        this.parent = parent;
        this.name = name;
        this.description = description;
        this.overall = overall;
        this.ratings = ratings;
        this.overallBoost = overallBoost;
        this.baseRatings = baseRatings;
    }

    void withMatchRecord(Component record) {
        matchRecord = record;
    }

    static Component label(String key) {
        return Component.translatable("napuli.football.stats." + key);
    }

    @Override protected Component subtitle() { return Component.literal(name).append(" · ").append(description); }

    @Override protected void init() {
        layout(556, 232);
        button(left + 12, bottom - 26, panelWidth - 24, 18, Component.translatable("gui.back"), this::onClose);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        int gap = 6;
        int columns = panelWidth < 252 ? 2 : 3;
        int rows = CATEGORIES.length / columns;
        int tileWidth = (panelWidth - 24 - gap * (columns - 1)) / columns;
        boolean showRecord = !matchRecord.getString().isEmpty();
        int tileHeight = (panelHeight - 78 - (showRecord ? 13 : 0) - gap * (rows - 1)) / rows;
        var values = keeper == null ? ratings.faceValues() : keeper.values();
        var original = baseKeeper == null ? baseRatings.faceValues() : baseKeeper.values();
        for (int index = 0; index < CATEGORIES.length; index++) {
            int x = left + 12 + (index % columns) * (tileWidth + gap);
            int y = top + 43 + (index / columns) * (tileHeight + gap);
            drawTile(g, x, y, tileWidth, tileHeight, values[index], original[index], index, mx, my);
        }
        if (showRecord) g.text(font, fit(font, matchRecord.getString(), panelWidth - 24), left + 12, bottom - 45, MUTED, false);
        String badge = "OVR " + value(overall) + increase(overall, overall - overallBoost);
        int x = left + panelWidth - 12 - font.width(badge);
        g.text(font, badge, x, top + 10, color(overall), false);
    }

    private void drawTile(GuiGraphicsExtractor g, int x, int y, int w, int h, int rating, int base, int index, int mx, int my) {
        g.fill(x, y, x + w, y + h, SURFACE);
        String name = label((keeper == null ? CATEGORIES : KEEPER)[index]).getString();
        row(g, name, rating, base, x + 7, y + 6, w - 14, TEXT);
        int trackWidth = w - 14;
        g.fill(x + 7, y + 18, x + w - 7, y + 21, 0xff415763);
        if (rating > 0) g.fill(x + 7, y + 18, x + 7 + trackWidth * rating / 99, y + 21, color(rating));

        String[] labels = (keeper == null ? DETAILS : KEEPER_DETAILS)[index];
        var tooltip = new java.util.ArrayList<Component>();
        for (int i = 0; i < labels.length; i++) {
            boolean physical = keeper == null && index == 5;
            int subRating = physical ? (i == 0 ? ratings.stamina() : ratings.strength()) : rating;
            int subBase = physical ? (i == 0 ? baseRatings.stamina() : baseRatings.strength()) : base;
            var detail = label(labels[i]);
            if (h >= 44) row(g, detail.getString(), subRating, subBase, x + 7, y + 26 + i * 10, w - 14, MUTED);
            if (h < 44 || font.width(detail) > w - 30 - font.width(increase(subRating, subBase)))
                tooltip.add(detail.copy().append(" · " + value(subRating) + increase(subRating, subBase)));
        }
        if (!tooltip.isEmpty() && mx >= x && mx < x + w && my >= y && my < y + h)
            g.setComponentTooltipForNextFrame(font, tooltip, mx, my);
    }

    private void row(GuiGraphicsExtractor g, String label, int rating, int base, int x, int y, int w, int textColor) {
        String number = value(rating);
        String delta = increase(rating, base);
        int deltaWidth = font.width(delta);
        int numberWidth = font.width(number);
        int edge = x + w;
        g.text(font, fit(font, label, w - numberWidth - deltaWidth - 4), x, y, textColor, false);
        g.text(font, number, edge - numberWidth - deltaWidth, y, color(rating), false);
        if (!delta.isEmpty()) g.text(font, delta, edge - deltaWidth, y, SUCCESS, false);
    }

    private static String increase(int rating, int base) {
        return base >= 0 && rating > base ? " +" + (rating - base) : "";
    }

    private static String value(int rating) { return rating < 0 ? "—" : Integer.toString(rating); }

    private static int color(int rating) {
        if (rating < 0) return MUTED;
        if (rating >= 75) return SUCCESS;
        return rating >= 55 ? GOLD : ERROR;
    }
}
