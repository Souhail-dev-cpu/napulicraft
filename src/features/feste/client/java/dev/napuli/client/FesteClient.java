package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** The shells in the sky and the table of the tombola. */
public final class FesteClient {
    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Capodanno.Burst.TYPE, (b, ctx) -> { if (ctx.client().level != null) shell(ctx.client(), b); });
        ClientPlayNetworking.registerGlobalReceiver(Tombola.View.TYPE, (v, ctx) -> { if (ctx.client().gui.screen() instanceof TombolaScreen s) s.update(v); else ctx.client().gui.setScreen(new TombolaScreen(v)); });
    }

    /** shells as wide as the real ones, seventy metres across the big ones: the vanilla rocket is a toy seen from the seafront */
    private static void shell(net.minecraft.client.Minecraft mc, Capodanno.Burst b) {
        var level = mc.level; var dice = level.getRandom(); var eye = mc.gameRenderer.mainCamera().position(); double far = Math.sqrt(eye.distanceToSqr(b.x(), b.y(), b.z())); level.createFireworks(b.x(), b.y(), b.z(), 0, 0, 0, List.of(b.stars().getFirst()), b.sound());
        float seen = (float) Math.clamp(far / 26, 1.8, 14); for (var star : b.stars()) {
            boolean big = star.shape() == net.minecraft.world.item.component.FireworkExplosion.Shape.LARGE_BALL, ring = star.shape() == net.minecraft.world.item.component.FireworkExplosion.Shape.STAR; int n = big ? 260 : 150; double r = (big ? 24 : 14) + dice.nextDouble() * 10, tilt = dice.nextDouble() * 1.2, golden = Math.PI * (3 - Math.sqrt(5)); var ink = star.colors(); var fade = star.fadeColors(); int one = ink.isEmpty() ? 0xffffff : ink.getInt(0), two = ink.size() > 1 ? ink.getInt(1) : one;
            for (int i = 0; i < n; i++) {
                double y = ring ? 0 : 1 - 2 * (i + .5) / n, k = Math.sqrt(1 - y * y), a = ring ? Math.PI * 2 * i / n : golden * i, x = Math.cos(a) * k, z = Math.sin(a) * k, ty = y * Math.cos(tilt) - z * Math.sin(tilt), tz = y * Math.sin(tilt) + z * Math.cos(tilt); boolean core = !ring && i % 3 == 0; double v = r * (core ? .5 : 1) * (.94 + dice.nextDouble() * .12) * .092;
                if (!(mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.FIREWORK, b.x(), b.y(), b.z(), x * v, ty * v, tz * v) instanceof net.minecraft.client.particle.SimpleAnimatedParticle spark)) continue;
                spark.setColor(core ? two : one); if (!fade.isEmpty()) spark.setFadeColor(fade.getInt(0)); spark.scale(seen * (core ? .8f : 1)); spark.setLifetime(44 + dice.nextInt(26));
            }
        }
    }

    public static final class TombolaScreen extends NapoliScreen {
        private static final int PAPER = 0xfff7eed8, INK = 0xff2c2620, RED = 0xffb5402c, BEAN = 0xffd0402c, CW = 14, CH = 10, BW = 14, BH = 11;
        private Tombola.View view; private int since;
        TombolaScreen(Tombola.View v) { super(Component.literal("Tombola")); view = v; }
        void update(Tombola.View v) { if (v.called().size() != view.called().size()) since = 0; view = v; rebuildWidgets(); }
        private int cards() { return view.cards().size() / 27; }
        private int cardX(int i) { return left + 164; }
        private int cardY(int i) { return top + 40 + i * (CH * 3 + 5); }
        @Override protected Component subtitle() { return Component.literal(view.over() ? "Partita finita · hai vinto " + view.won() + " €" : "Si gioca per: " + Tombola.PRIZES[Math.min(4, view.stage())] + "  ·  piatto " + view.pot() + " €  ·  vinti " + view.won() + " €"); }
        @Override protected void init() {
            layout(304, 220); int y = bottom - 27;
            var a = button(left + 12, y, 100, 18, Component.literal(view.auto() ? "Segni da solo" : "Segni tu"), () -> send(Tombola.AUTO, 0)); if (view.auto()) markSelected(a);
            var f = button(left + 116, y, 64, 18, Component.literal(view.fast() ? "Svelto" : "Con calma"), () -> send(Tombola.FAST, 0)); if (view.fast()) markSelected(f);
            button(left + 184, y, panelWidth - 196, 18, Component.literal(view.over() ? view.won() > 0 ? "Incassa " + view.won() + " €" : "Alzati" : "Lascia"), this::onClose);
        }
        private void send(int what, int n) { ClientPlayNetworking.send(new Tombola.Act(what, n)); }
        @Override public void onClose() { send(Tombola.LEAVE, 0); super.onClose(); }
        @Override public void tick() { super.tick(); since++; }
        private int at(double mx, double my) { for (int i = 0; i < cards(); i++) { int c = (int) Math.floor((mx - cardX(i)) / CW), r = (int) Math.floor((my - cardY(i)) / CH); if (c >= 0 && c < 9 && r >= 0 && r < 3) return view.cards().get(i * 27 + r * 9 + c); } return 0; }
        @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) { int n = at(e.x(), e.y()); if (n > 0 && e.isLeftMouse()) { send(Tombola.MARK, n); return true; } return super.mouseClicked(e, twice); }
        private void middle(GuiGraphicsExtractor g, String s, int cx, int y, int color) { g.text(font, s, cx - font.width(s) / 2, y, color, false); }
        @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
            var called = new HashSet<>(view.called()); int last = view.called().isEmpty() ? 0 : view.called().getLast(), gx = left + 14, gy = top + 40, w = BW, h = BH;
            g.fill(gx - 2, gy - 2, gx + w * 10 + 2, gy + h * 9 + 2, PAPER);
            for (int n = 1; n <= 90; n++) { int x = gx + (n - 1) % 10 * w, y = gy + (n - 1) / 10 * h; boolean on = called.contains(n); if (on) g.fill(x + 1, y + 1, x + w - 1, y + h - 1, n == last ? BEAN : 0xffe8c766); middle(g, String.valueOf(n), x + w / 2 + 1, y + 2, n == last ? 0xffffffff : on ? INK : 0xffb9a88c); }
            int x = gx - 2, r = panelWidth - 24, y0 = gy + h * 9 + 5; CompanionTheme.rounded(g, x, y0, r, 36, 6, 0xff3a2a20); int m = x + 20;
            if (last > 0) {
                float pop = Math.min(1, (since + delta) / 5f); int s = (int) (28 + 7 * (1 - pop)); CompanionTheme.rounded(g, m - s / 2, y0 + 18 - s / 2, s, s, s / 2, 0xffe8c766); g.pose().pushMatrix(); g.pose().translate(m + 1, y0 + 18); g.pose().scale(2, 2); middle(g, String.valueOf(last), 0, -4, INK); g.pose().popMatrix();
                g.text(font, fit(font, Smorfia.name(last) + " · " + Smorfia.meaning(last), r - 48), x + 42, y0 + 7, 0xffffd45c, false);
            } else g.text(font, "Il panariello gira...", x + 42, y0 + 7, 0xffe9dcc4, false);
            g.text(font, fit(font, view.news(), r - 48), x + 42, y0 + 20, 0xffffffff, false);
            int px = left + 164; for (int i = 0; i < 5 && cards() < 3; i++) { var name = Tombola.PRIZES[i]; g.text(font, name, px, cardY(2) + i % 2 * 11 + (i > 3 ? 11 : 0), i < view.stage() ? 0xff7d776c : i == view.stage() ? 0xffffd45c : 0xffcfc4ae, false); px += font.width(name) + 7; }
            var marked = new HashSet<>(view.marked()); int over = at(mx, my);
            for (int i = 0; i < cards(); i++) for (int k = 0; k < 27; k++) {
                int cx = cardX(i) + k % 9 * CW, cy = cardY(i) + k / 9 * CH, n = view.cards().get(i * 27 + k); g.fill(cx, cy, cx + CW - 1, cy + CH - 1, n == 0 ? 0xffd9c9a0 : n == over ? 0xffffffff : PAPER); if (n == 0) continue; boolean on = marked.contains(n);
                if (on) CompanionTheme.rounded(g, cx + 1, cy, CW - 3, CH - 1, 4, BEAN); middle(g, String.valueOf(n), cx + CW / 2, cy + 1, on ? 0xffffffff : called.contains(n) ? RED : INK);
            }
        }
    }
    private FesteClient() {}
}
