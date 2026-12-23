package dev.napuli.client;

import dev.napuli.Quiz;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The sheet of the theory exam: one statement at a time, two big buttons, ten little squares. */
public final class PatenteClient {
    static void register() { ClientPlayNetworking.registerGlobalReceiver(Quiz.View.TYPE, (v, c) -> { if (c.client().gui.screen() instanceof Sheet s) s.update(v); else c.client().gui.setScreen(new Sheet(v)); }); }
    public static final class Sheet extends NapoliScreen {
        private Quiz.View view; private int since;
        Sheet(Quiz.View v) { super(Component.literal("Esame di teoria")); view = v; }
        void update(Quiz.View v) { view = v; since = 0; rebuildWidgets(); }
        @Override public void tick() { super.tick(); since++; if (view.result() == 0 && left() == 0 && since % 40 == 0) ClientPlayNetworking.send(new Quiz.Answer(false)); }
        private int left() { return Math.max(0, view.seconds() - since / 20); }
        @Override protected Component subtitle() { int s = left(); return Component.literal(view.result() == 1 ? "Promosso con " + (view.wrong() == 0 ? "zero errori" : "un errore") : view.result() == 2 ? "Bocciato · errori " + view.wrong() : "Domanda " + (view.at() + 1) + " di " + view.marks().size() + " · errori " + view.wrong() + " · tempo " + s / 60 + ":" + String.format("%02d", s % 60)); }
        @Override protected void init() {
            layout(330, 190); if (view.result() != 0) { button(left + panelWidth / 2 - 50, bottom - 27, 100, Component.literal("Chiudi"), this::onClose); return; } int w = (panelWidth - 36) / 2;
            button(left + 12, bottom - 27, w, Component.literal("VERO"), () -> ClientPlayNetworking.send(new Quiz.Answer(true))); button(left + 24 + w, bottom - 27, w, Component.literal("FALSO"), () -> ClientPlayNetworking.send(new Quiz.Answer(false)));
        }
        @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
            int n = view.marks().size(), w = (panelWidth - 24) / n; for (int i = 0; i < n; i++) { int x = left + 12 + i * w, m = view.marks().get(i); g.fill(x, top + 42, x + w - 3, top + 54, m == 1 ? 0xff3f8f5a : m == 2 ? 0xffb5402c : i == view.at() ? 0xff79d6df : 0xff2b4b58); var s = String.valueOf(i + 1); g.text(font, s, x + (w - 3 - font.width(s)) / 2, top + 44, i == view.at() && m == 0 ? 0xff102028 : TEXT, false); }
            g.fill(left + 12, top + 64, left + panelWidth - 12, bottom - 58, 0xfff7eed8); var lines = font.split(Component.literal(view.text()), panelWidth - 48); int y = top + 64 + (bottom - 58 - top - 64 - lines.size() * 12) / 2 + 2; for (var l : lines) { g.text(font, l, left + 24, y, 0xff2c2620, false); y += 12; }
            g.text(font, fit(font, view.remark(), panelWidth - 24), left + 12, bottom - 48, view.remark().startsWith("Giusto") ? SUCCESS : ERROR, false);
        }
    }
    private PatenteClient() {}
}
