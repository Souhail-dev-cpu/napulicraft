package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** The counter of the ricevitoria: the slip with the ninety numbers, the wheels of the evening, the tickets and the scratch cards. */
public final class LottoScreen extends NapoliScreen {
    private static final int PAPER = 0xfff7eed8, RULE = 0xffe0b48c, PRINT = 0xffb5402c, INK = 0xff2c2620, CW = 19, CH = 12;
    private static final int[] STAKES = {1, 2, 5, 10};
    private Lotto.View view;
    private int tab, wheel = Lotto.NAPLES, bet = 1, stake = 1, shown;
    private final TreeSet<Integer> chosen = new TreeSet<>();
    private String words = "";
    private List<Integer> found = List.of();

    LottoScreen(Lotto.View v) { super(Component.literal(v.counter() ? "Ricevitoria" : "Lotto")); view = v; if (!v.counter()) tab = 1; }
    void update(Lotto.View v) { view = v; rebuildWidgets(); }
    int tab() { return tab; }
    Set<Integer> chosen() { return chosen; }
    Lotto.View view() { return view; }
    void show(int t) { tab = t; rebuildWidgets(); }

    @Override protected Component subtitle() {
        return Component.literal("In tasca " + view.cash() + " €  ·  estrazione ogni sera alle 20:00, si gioca fino alle 19:30");
    }
    private int gridX() { return left + 14; }
    private int gridY() { return top + 62; }
    private static Component text(String s) { return Component.literal(s); }

    @Override protected void init() {
        layout(396, 232);
        String[] tabs = {"Gioca", "Estrazioni", "Schedine", "Gratta e Vinci"};
        int w = (panelWidth - 28) / 4;
        for (int i = 0; i < 4; i++) { int t = i; var b = button(left + 14 + i * w, top + 39, w - 3, 16, text(tabs[i]), () -> show(t)); if (i == tab) markSelected(b); }
        int x = left + 214, r = panelWidth - 228;
        switch (tab) {
            case 0 -> {
                button(x, top + 64, 18, 18, text("‹"), () -> { wheel = Math.floorMod(wheel - 1, 11); rebuildWidgets(); });
                button(x + r - 18, top + 64, 18, 18, text("›"), () -> { wheel = (wheel + 1) % 11; rebuildWidgets(); });
                button(x, top + 86, 18, 18, text("‹"), () -> { bet = Math.floorMod(bet - 1, 5); rebuildWidgets(); });
                button(x + r - 18, top + 86, 18, 18, text("›"), () -> { bet = (bet + 1) % 5; rebuildWidgets(); });
                for (int i = 0; i < STAKES.length; i++) { int s = STAKES[i]; var b = button(x + i * (r / 4), top + 108, r / 4 - 2, 18, text(s + " €"), () -> { stake = s; rebuildWidgets(); }); if (s == stake) markSelected(b); }
                var box = new EditBox(font, x, top + 130, r, 16, text("Sogno o parola"));
                box.setMaxLength(24); box.setValue(words); box.setHint(text("Cosa hai sognato?"));
                box.setResponder(v -> { words = v; found = Smorfia.find(v); });
                addRenderableWidget(box);
                int half = r / 2 - 2;
                var dream = button(x, top + 150, half, 18, text(view.dream() > 0 ? "Il sogno: " + view.dream() : "Nessun sogno"), () -> { if (chosen.size() < Lotto.MOST) chosen.add(view.dream()); rebuildWidgets(); });
                dream.active = view.dream() > 0 && !chosen.contains(view.dream());
                button(x + r - half, top + 150, half, 18, text("A caso"), () -> { chosen.clear(); var dice = new Random(); while (chosen.size() < Math.max(3, bet + 1)) chosen.add(1 + dice.nextInt(90)); rebuildWidgets(); });
                if (view.counter()) {
                    var play = button(x, bottom - 27, r, 20, text("Gioca " + stake + " €"), this::play);
                    play.active = chosen.size() > bet && view.cash() >= stake;
                } else button(x, bottom - 27, r, 20, text("Portami dal tabaccaio"), () -> { minecraft.getConnection().sendCommand("vicino tabacchi"); onClose(); });
                var clear = button(gridX(), bottom - 27, 90, 20, text("Cancella"), () -> { chosen.clear(); rebuildWidgets(); });
                clear.active = !chosen.isEmpty();
            }
            case 1 -> {
                if (view.draws().size() > 1) {
                    button(left + 14, bottom - 27, 90, 20, text("Sera prima"), () -> { shown = Math.min(view.draws().size() - 1, shown + 1); rebuildWidgets(); }).active = shown < view.draws().size() - 1;
                    button(left + 108, bottom - 27, 90, 20, text("Sera dopo"), () -> { shown = Math.max(0, shown - 1); rebuildWidgets(); }).active = shown > 0;
                }
                if (!view.counter()) button(left + panelWidth - 164, bottom - 27, 150, 20, text("Portami dal tabaccaio"), () -> { minecraft.getConnection().sendCommand("vicino tabacchi"); onClose(); });
            }
            case 2 -> {
                int due = view.tickets().stream().filter(t -> t.won() > 0 && !t.paid()).mapToInt(Lotto.Ticket::won).sum();
                var cash = button(left + panelWidth - 164, bottom - 27, 150, 20, text(due == 0 ? "Niente da incassare" : view.counter() ? "Incassa " + due + " €" : due + " € in ricevitoria"), () -> send(Lotto.CASH, 0, List.of()));
                cash.active = due > 0 && view.counter();
            }
            default -> {
                int c = (panelWidth - 28) / 3;
                for (var s : ScratchCard.Series.values()) {
                    int i = s.ordinal();
                    var b = button(left + 14 + i * c, bottom - 27, c - 6, 20, text("Compra · " + s.price + " €"), () -> send(Lotto.SCRATCH, i, List.of()));
                    b.active = view.counter() && view.cash() >= s.price;
                }
            }
        }
    }
    private void send(int what, int b, List<Integer> numbers) { ClientPlayNetworking.send(new Lotto.Act(what, wheel, b, stake, numbers)); }
    void play() {
        if (chosen.size() <= bet) return;
        send(Lotto.PLAY, bet, List.copyOf(chosen));
        chosen.clear(); words = ""; found = List.of(); tab = 2;
    }

    private int at(double mx, double my) {
        if (tab != 0) return 0;
        int c = (int) Math.floor((mx - gridX()) / CW), r = (int) Math.floor((my - gridY()) / CH);
        return c < 0 || c > 9 || r < 0 || r > 8 ? 0 : r * 10 + c + 1;
    }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        int n = at(e.x(), e.y());
        if (n > 0 && e.isLeftMouse()) {
            if (!chosen.remove(n)) { if (chosen.size() >= Lotto.MOST) return true; chosen.add(n); }
            DailyLifeClient.sound(SoundEvents.BOOK_PAGE_TURN, 1.5f, .5f);
            rebuildWidgets();
            return true;
        }
        return super.mouseClicked(e, twice);
    }

    private void middle(GuiGraphicsExtractor g, String s, int cx, int y, int color) { g.text(font, s, cx - font.width(s) / 2, y, color, false); }
    private void ball(GuiGraphicsExtractor g, int x, int y, int n, boolean mine) {
        CompanionTheme.rounded(g, x, y, 21, 13, 6, mine ? 0xffd0402c : 0xffe8c766);
        middle(g, String.valueOf(n), x + 11, y + 3, mine ? 0xffffffff : INK);
    }
    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        int x = left + 214, r = panelWidth - 228;
        if (tab == 0) {
            int gx = gridX(), gy = gridY();
            g.fill(gx - 3, gy - 3, gx + CW * 10 + 3, gy + CH * 9 + 3, PAPER);
            int over = at(mx, my);
            for (int n = 1; n <= 90; n++) {
                int cx = gx + (n - 1) % 10 * CW, cy = gy + (n - 1) / 10 * CH;
                boolean on = chosen.contains(n), hint = found.contains(n) || n == over;
                border(g, cx + 1, cy + 1, CW - 2, CH - 2, hint ? 0xffd48b12 : RULE);
                if (hint && !on) g.fill(cx + 2, cy + 2, cx + CW - 2, cy + CH - 2, 0xffffe4a0);
                if (on) g.fill(cx + 1, cy + 1, cx + CW - 1, cy + CH - 1, PRINT);
                middle(g, String.valueOf(n), cx + CW / 2 + 1, cy + 2, on ? 0xffffffff : PRINT);
            }
            int name = over > 0 ? over : found.isEmpty() ? chosen.isEmpty() ? 0 : chosen.last() : found.getFirst();
            if (name > 0) g.text(font, fit(font, name + "  " + Smorfia.name(name) + "  (" + Smorfia.meaning(name) + ")", CW * 10 + 4), gx, bottom - 46, GOLD, false);
            else g.text(font, "Segna da 1 a 10 numeri", gx, bottom - 46, MUTED, false);
            middle(g, "Ruota: " + Lotto.WHEELS[wheel], x + r / 2, top + 69, TEXT);
            middle(g, Lotto.BETS[bet], x + r / 2, top + 91, TEXT);
            String line;
            if (chosen.size() <= bet) line = "Per " + (bet == 0 ? "l'estratto basta un numero" : (bet == 1 ? "l'ambo" : bet == 2 ? "il terno" : bet == 3 ? "la quaterna" : "la cinquina") + " servono " + (bet + 1) + " numeri");
            else line = "Se ne escono " + (bet + 1) + " vinci " + String.format(Locale.ITALY, "%,d", (long) Lotto.prize(bet, stake, chosen.size(), bet + 1, wheel)) + " €";
            paragraph(g, text(line), x, top + 172, r, 2, chosen.size() > bet ? SUCCESS : MUTED);
        } else if (tab == 1) {
            if (view.draws().isEmpty()) { paragraph(g, text("Ancora nessuna estrazione: la prima è stasera alle 20:00."), left + 16, top + 70, panelWidth - 32, 3, MUTED); return; }
            shown = Math.min(shown, view.draws().size() - 1);
            var d = view.draws().get(view.draws().size() - 1 - shown);
            g.text(font, "Estrazione del " + Hud.date(d.day()), left + 16, top + 62, GOLD, false);
            for (int w = 0; w < 10; w++) {
                int wx = left + 14 + w % 2 * ((panelWidth - 28) / 2), wy = top + 77 + w / 2 * 22, wheelNow = w;
                g.fill(wx, wy, wx + (panelWidth - 28) / 2 - 5, wy + 19, w == Lotto.NAPLES ? HOVER : SURFACE);
                g.text(font, Lotto.WHEELS[w], wx + 6, wy + 6, w == Lotto.NAPLES ? GOLD : TEXT, false);
                var five = d.wheel(w);
                for (int i = 0; i < 5; i++) { int n = five.get(i); ball(g, wx + 58 + i * 24, wy + 3, n, view.tickets().stream().anyMatch(t -> t.day() == d.day() && (t.wheel() == Lotto.ALL || t.wheel() == wheelNow) && t.numbers().contains(n))); }
            }
        } else if (tab == 2) {
            if (view.tickets().isEmpty()) { paragraph(g, text("Nessuna schedina in tasca."), left + 16, top + 70, panelWidth - 32, 3, MUTED); return; }
            var mine = view.tickets().reversed();
            int w = (panelWidth - 28) / 2;
            for (int i = 0; i < mine.size(); i++) {
                var t = mine.get(i);
                int tx = left + 14 + i % 2 * w, ty = top + 61 + i / 2 * 22;
                g.fill(tx, ty, tx + w - 4, ty + 20, SURFACE);
                g.fill(tx, ty, tx + 2, ty + 20, t.won() < 0 ? ACCENT : t.won() > 0 ? SUCCESS : 0xff586a72);
                String state = t.won() < 0 ? "in gioco" : t.won() == 0 ? "persa" : t.paid() ? "incassati " + t.won() + " €" : "vinti " + t.won() + " €";
                g.text(font, fit(font, Lotto.text(t.numbers()), w - 12), tx + 6, ty + 2, TEXT, false);
                g.text(font, fit(font, Lotto.BETS[t.bet()] + " " + Lotto.WHEELS[t.wheel()] + " " + t.stake() + " € · " + state, w - 12), tx + 6, ty + 11, t.won() > 0 && !t.paid() ? SUCCESS : MUTED, false);
            }
        } else {
            int c = (panelWidth - 28) / 3;
            for (var s : ScratchCard.Series.values()) {
                int cx = left + 14 + s.ordinal() * c, cy = top + 62, w = c - 6;
                ScratchScreen.face(g, s, cx, cy, w, 112);
                middle(g, s.title, cx + w / 2, cy + 7, 0xffffffff);
                g.blit(ScratchScreen.art(s), cx + w / 2 - 24, cy + 20, cx + w / 2 + 24, cy + 68, 0, 1, 0, 1);
                middle(g, s.cells + " numeri", cx + w / 2, cy + 76, 0xffffffff);
                middle(g, "Vinci fino a " + String.format(Locale.ITALY, "%,d", s.price * 1000) + " €", cx + w / 2, cy + 90, 0xffffe9a8);
            }
            if (!view.counter()) paragraph(g, text("Si comprano dal tabaccaio; poi tasto destro col biglietto in mano per grattare."), left + 16, bottom - 52, panelWidth - 32, 1, MUTED);
        }
    }
}
