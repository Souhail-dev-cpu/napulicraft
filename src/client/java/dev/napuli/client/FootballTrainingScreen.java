package dev.napuli.client;

import dev.napuli.FootballBoards;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

final class FootballTrainingScreen extends NapoliScreen {
    private final FootballBoards.Training training;
    private int page;

    private FootballTrainingScreen(FootballBoards.Training training) {
        super(Component.translatable("napuli.gym.title"));
        this.training = training;
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(FootballBoards.Training.TYPE, (packet, context) ->
                context.client().gui.setScreen(new FootballTrainingScreen(packet)));
    }

    private static net.minecraft.network.chat.MutableComponent label(String key, Object... args) {
        return Component.translatable("napuli.gym." + key, args);
    }

    private Component club() {
        return training.club().isBlank() ? Component.translatable("napuli.football.cards.unsigned")
                : Component.literal(training.club());
    }

    @Override protected Component subtitle() { return label("board_season", training.season(), club()); }

    @Override protected void init() {
        layout(544, 245);
        int columns = panelWidth < 255 ? 1 : 2;
        int rows = Math.clamp((panelHeight - 88) / 32, 1, 4);
        int count = columns * rows;
        int pages = Math.max(1, (training.exercises().size() + count - 1) / count);
        page = Math.min(page, pages - 1);
        int tileWidth = (panelWidth - 24 - 6 * (columns - 1)) / columns;
        for (int i = 0; i < count; i++) {
            int index = page * count + i;
            if (index >= training.exercises().size()) break;
            addExercise(training.exercises().get(index), left + 12 + i % columns * (tileWidth + 6),
                    top + 51 + i / columns * 32, tileWidth);
        }

        int y = bottom - 26;
        if (pages > 1) {
            button(left + 12, y, 24, 18, Component.literal("‹"), () -> turn(-1)).active = page > 0;
            button(left + 40, y, 24, 18, Component.literal("›"), () -> turn(1)).active = page + 1 < pages;
        }
        button(left + panelWidth - 100, y, 88, 18, Component.translatable("gui.done"), this::onClose);
    }

    private void addExercise(FootballBoards.Exercise exercise, int x, int y, int w) {
        var title = label(exercise.id());
        var details = label(exercise.id() + ".tip").append("\n").append(label("session_preview",
                exercise.award(), exercise.seasonGain(), training.seasonLimit()));
        var tile = new Button(x, y, w, 28, title, button -> {
            if (minecraft.getConnection() == null) return;
            minecraft.getConnection().sendCommand("calcio esercizio " + exercise.id());
            onClose();
        }, s -> s.get()) {
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
                drawTile(g, exercise, title.getString(), getX(), getY(), getWidth(), isHoveredOrFocused());
            }
        };
        tile.setTooltip(Tooltip.create(details));
        addRenderableWidget(tile);
    }

    private void drawTile(GuiGraphicsExtractor g, FootballBoards.Exercise exercise, String title,
                          int x, int y, int w, boolean focused) {
        int end = x + w, accent = switch (exercise.attribute()) {
            case "strength", "pace", "stamina" -> ACCENT;
            default -> GOLD;
        };
        g.fill(x, y, end, y + 28, focused ? HOVER : SURFACE);
        g.fill(x, y + 1, x + 2, y + 27, accent);
        if (focused) border(g, x, y, w, 28, accent);
        g.text(font, fit(font, title, w - 35), x + 7, y + 4, TEXT, false);
        String rating = Integer.toString(exercise.rating());
        g.text(font, rating, end - 7 - font.width(rating), y + 4, accent, false);

        String award = exercise.award() > 0 ? "+" + exercise.award() + " XP"
                : label(exercise.rating() == 99 ? "max_short" : "season_short").getString();
        int spacer = font.width(award) + 6;
        int bar = Math.max(5, w - spacer - 14);
        int progress = Math.clamp(exercise.progress(), 0, training.pointXp());
        int filled = exercise.award() == 0 ? bar : bar * progress / training.pointXp();
        int projected = Math.min(bar, bar * (progress + exercise.award()) / training.pointXp());
        g.fill(x + 7, y + 19, x + 7 + bar, y + 23, 0xff0d2029);
        if (projected > filled) g.fill(x + 7 + filled, y + 19, x + 7 + projected, y + 23, 0xff53757e);
        if (filled > 0) g.fill(x + 7, y + 19, x + 7 + filled, y + 23, accent);
        g.text(font, award, end - 7 - font.width(award), y + 17, exercise.award() > 0 ? TEXT : MUTED, false);
    }

    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.text(font, fit(font, label("board_staff", training.coach(), training.fitnessCoach(), training.facilities(),
                training.investment()).getString(), panelWidth - 24), left + 12, top + 38, GOLD, false);
        if (panelWidth >= 330) {
            String text = label("board_legend", training.pointXp(), training.seasonLimit()).getString();
            g.text(font, fit(font, text, panelWidth - 184), left + 75, bottom - 21, MUTED, false);
        }
    }

    private void turn(int direction) {
        page += direction;
        rebuildWidgets();
    }
}
