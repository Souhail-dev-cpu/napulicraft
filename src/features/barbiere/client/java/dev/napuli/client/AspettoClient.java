package dev.napuli.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.*;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Tan, haircut, beard and tattoos painted on a second skin, twice as fine as the first, laid over the player's own. */
public final class AspettoClient {
    private static final int S = 2, N = 64 * S;
    private record Made(Identifier id, TextureResources resources) {}
    private static final Map<Integer, Made> MADE = new LinkedHashMap<>();
    /** what the mirror of the barber shows while one is choosing */
    static Integer preview;
    private static final int[][] INK = {{0x17130f, 0x2b2420}, {0x4a2d18, 0x6a4527}, {0xb98a3c, 0xe2bd6a}, {0x8a3a18, 0xb8582a}, {0x77787a, 0x9fa1a3}, {0x3a2616, 0xe8c67c}, {0x2a6d9a, 0x57a9d6}, {0xd9d2c0, 0xf4efe2}};

    // ---------------------------------------------------------------- the painter: coordinates of an ordinary 64 x 64 skin
    private static final class Paint {
        final NativeImage im = new NativeImage(N, N, true);
        void dot(int x, int y, int rgb, float a) {
            if (x < 0 || y < 0 || x >= N || y >= N || a <= 0) return; int old = im.getPixel(x, y); float oa = (old >>> 24) / 255f, na = a + oa * (1 - a); int out = Math.round(na * 255) << 24;
            for (int k = 16; k >= 0; k -= 8) { float c = ((rgb >> k & 255) * a + (old >> k & 255) * oa * (1 - a)) / na; out |= Math.clamp(Math.round(c), 0, 255) << k; } im.setPixel(x, y, out);
        }
        void px(int x, int y, int rgb, float a) { for (int i = 0; i < S; i++) for (int j = 0; j < S; j++) dot(x * S + i, y * S + j, rgb, a); }
        void fill(int x, int y, int w, int h, int rgb, float a) { for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) px(x + i, y + j, rgb, a); }
        /** strands: two tones, never the same twice but always the same for the same place */
        void hair(int x, int y, int[] ink, float a, boolean curls) { int h = (x * 73856093 ^ y * 19349663) >>> 3; for (int i = 0; i < S; i++) for (int j = 0; j < S; j++) dot(x * S + i, y * S + j, ink[curls ? (x + y + i * j + h % 3) & 1 : (h >> i & 3) == 0 ? 1 : 0], a); }
        /** both on the skin and on the layer above it, which some skins fill and some leave empty */
        void head(int x, int y, int[] ink, float a, boolean curls) { hair(x, y, ink, a, curls); hair(x + 32, y, ink, a, curls); }
        /** pattern at double fineness, letters are inks */
        void draw(int x, int y, Map<Character, Integer> ink, String... rows) { for (int j = 0; j < rows.length; j++) for (int i = 0; i < rows[j].length(); i++) { var c = ink.get(rows[j].charAt(i)); if (c != null) dot(x + i, y + j, c, .86f); } }
        void both(int x, int y, int dx, int dy, Map<Character, Integer> ink, String... rows) { draw(x * S, y * S, ink, rows); draw((x + dx) * S, (y + dy) * S, ink, rows); }
    }
    private static NativeImage paint(int look) {
        var p = new Paint(); int style = look & 0x1ffff, tan = look >> 17 & 15, burn = look >> 21 & 7, hair = Aspetto.hair(style), beard = Aspetto.beard(style), marks = Aspetto.tattoos(style); var ink = INK[Aspetto.ink(style)];
        for (int k = 0; k < 2; k++) { float a = k == 0 ? tan / 15f * .46f : burn / 7f * .5f; int c = k == 0 ? 0x7a3f16 : 0xd63a2a; if (a <= 0) continue; p.fill(0, 9, 24, 7, c, a); p.fill(16, 0, 8, 8, c, a); p.fill(40, 25, 16, 7, c, a); p.fill(32, 57, 16, 7, c, a); p.fill(48, 16, 4, 4, c, a); p.fill(40, 48, 4, 4, c, a); }
        if (hair > 0) for (int x = 0; x < 32; x++) for (int y = 8; y < 16; y++) {
            boolean front = x >= 8 && x < 16, back = x >= 24; int row = y - 8, toFace = x < 8 ? 7 - x : x < 24 ? x - 16 : 0; float a = 0;
            switch (hair) {
                case 1 -> a = front ? row == 0 ? .75f : 0 : row < (back ? 6 : 4) ? .75f : 0;
                case 2 -> a = front ? row == 0 ? 1 : 0 : row < 2 ? 1 : row < 4 ? .6f : row < (back ? 6 : 5) ? .3f : 0;
                case 3 -> a = front ? row == 0 && x > 9 && x < 14 ? 1 : row == 0 ? .3f : 0 : back && x > 25 && x < 30 && row < 6 ? 1 : row < (back ? 6 : 4) ? .3f : 0;
                case 4 -> a = front ? row == 0 || row == 1 && (x & 1) == 0 ? 1 : 0 : row < (back ? 7 : 5) - (toFace == 0 ? 1 : 0) ? 1 : 0;
                default -> a = front ? row == 0 || (x == 8 || x == 15) && row < 4 ? 1 : 0 : back || toFace > 2 || row < 3 ? 1 : 0;
            }
            if (a > 0) p.head(x, y, ink, a, hair == 4);
        }
        if (hair > 0) for (int x = 8; x < 16; x++) for (int y = 0; y < 8; y++) p.head(x, y, hair == 3 && x > 9 && x < 14 && y > 2 ? INK[Aspetto.ink(style) == 0 ? 2 : Aspetto.ink(style)] : ink, hair == 1 ? .75f : hair == 3 && (x < 10 || x > 13) ? .3f : 1, hair == 4);
        if (beard > 1) {
            float a = beard == 2 ? .34f : .96f; boolean full = beard <= 4;
            if (full) { for (int x = 8; x < 16; x++) for (int y = 13; y < 16; y++) { boolean mouth = y == 14 && (x == 11 || x == 12), nose = y == 13 && x > 9 && x < 14 && beard != 4; if (!mouth && !nose) p.head(x, y, ink, a, false); } for (int i = 0; i < 3; i++) for (int y = 12 + i; y < 16; y++) { p.head(7 - i, y, ink, a, false); p.head(16 + i, y, ink, a, false); } }
            if (beard == 4) for (int x = 16; x < 24; x++) for (int y = 0; y < 4; y++) p.head(x, y, ink, 1, false); if (beard == 5 || beard == 4) for (int x = 10; x < 14; x++) p.head(x, 13, ink, 1, false); if (beard == 6) for (int x = 10; x < 14; x++) { p.head(x, 15, ink, 1, false); if (x == 10 || x == 13) { p.head(x, 14, ink, 1, false); p.head(x, 13, ink, 1, false); } else p.head(x, 13, ink, .9f, false); }
        }
        var k = Map.of('#', 0x1d2430, 'o', 0x3d4c60, 'r', 0xb0212b, 'R', 0xe0525a, 'g', 0x3f7d3d, 'w', 0xf2efe6, 'y', 0xe8a53a);
        // the outer face of the right arm is 40-43, of the left one 40-43 on wide arms and one less on slim ones: the front goes with it
        if ((marks & 1) != 0) p.both(40, 25, 0, 16, k, "#..##...", "##..###.", ".##..##.", "..##..##", "#..##..#", "##..##..", ".##..##.", "..##..##");
        if ((marks & 2) != 0) p.both(40, 57, 16, 0, k, "..rRr...", ".rRrRr..", ".RrRrR..", "..rRr...", "..g.gg..", ".gg.g...", "...gg...", "...g....");
        if ((marks & 4) != 0) p.both(40, 20, 0, 16, k, "...rr...", "...yr...", "..#rr##.", "..#yo##.", ".##oo.##", "##oo..o#", "#oo.oo.o", "oooooooo");
        if ((marks & 8) != 0) p.both(40, 52, 16, 0, k, ".rr..rr.", "rRrrrRrr", "rrrrrrrr", "wwwwwwww", "w#w#w##w", "wwwwwwww", ".rrrrrr.", "...rr...");
        if ((marks & 16) != 0) { p.draw(20 * S, 13 * S + 1, k, ".rr", ".rr", "rr.", "r.."); p.draw(52 * S, 13 * S + 1, k, ".rr", ".rr", "rr.", "r.."); }
        if ((marks & 32) != 0) { p.draw(9 * S, 13 * S, k, "#", "#"); p.draw(41 * S, 13 * S, k, "#", "#"); }
        if ((marks & 64) != 0) { p.both(44, 29, 0, 16, k, "#.###", "#.#.#", "#.#.#", "#.###"); }
        if ((marks & 128) != 0) { p.both(36, 58, 16, 0, k, "#.#.###.", "###.#.#.", "#.#.###.", "........", "##.#.##.", "#..#..#."); }
        return p.im;
    }
    static Identifier texture(int look) {
        if ((look & ~(7 << 3)) == 0) return null; var had = MADE.get(look); if (had != null) return had.id; var textures = Minecraft.getInstance().getTextureManager();
        if (MADE.size() > 48) { var first = MADE.entrySet().iterator().next(); textures.release(first.getValue().id); first.getValue().resources.close(); MADE.remove(first.getKey()); }
        var id = Napuli.id("aspetto/" + Integer.toHexString(look)); try (var image = paint(look)) { var made = TextureResources.from2dImage(id::toString, image); textures.registerProvider(id, new ExternalTextureProvider(made)); MADE.put(look, new Made(id, made)); } return id;
    }
    static int look(int id) { var mc = Minecraft.getInstance(); var e = mc.level == null ? null : mc.level.getEntity(id); if (e == null) return 0; return e == mc.player && preview != null ? preview : Aspetto.look(e); }

    private static final class Layer extends RenderLayer<AvatarRenderState, PlayerModel> {
        Layer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }
        @Override public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float yRot, float xRot) { if (s.isInvisible) return; var t = texture(look(s.id)); if (t != null) out.order(1).submitModel(getParentModel(), s, pose, RenderTypes.entityTranslucent(t), light, OverlayTexture.NO_OVERLAY, -1, null, s.outlineColor); }
    }
    /** the arm one sees of himself */
    public static Identifier hand() { var p = Minecraft.getInstance().player; return p == null ? null : texture(look(p.getId())); }
    static void register() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> { if (renderer instanceof AvatarRenderer<?> a) helper.register(new Layer(a)); });
        ClientPlayNetworking.registerGlobalReceiver(Aspetto.View.TYPE, (v, ctx) -> ctx.client().gui.setScreen(new Mirror(v)));
    }

    /** the mirror: arrows for hair, colour and beard, a switch for every tattoo, and oneself turning with the mouse */
    public static final class Mirror extends NapoliScreen {
        private final Aspetto.View view; private int style; private boolean needles; private int page;
        Mirror(Aspetto.View v) { super(Component.literal(v.tattoos() ? "Tatuaggi e barba" : "Barbiere")); view = v; style = v.style(); needles = v.tattoos(); preview = v.look(); }
        @Override protected Component subtitle() { return Component.literal("In tasca " + view.cash() + " €" + (sum() > 0 ? "  ·  conto " + sum() + " €" : "")); }
        private int sum() { return Aspetto.price(view.style(), style); }
        private void set(int s) { style = s; preview = s | view.look() & ~0x1ffff; rebuildWidgets(); }
        private int next(int v, int by, int n) { return Math.floorMod(v + by, n); }
        private void arrows(int y, String what, String value, int n, java.util.function.IntConsumer to, int now) { int x = left + 122, w = panelWidth - 136; button(x, y, 18, 18, Component.literal("<"), () -> to.accept(next(now, -1, n))); button(x + w - 18, y, 18, 18, Component.literal(">"), () -> to.accept(next(now, 1, n))); var b = button(x + 20, y, w - 40, 18, Component.literal(what + ": " + value), () -> to.accept(next(now, 1, n))); }
        @Override protected void init() {
            layout(330, 222); int h = Aspetto.hair(style), c = Aspetto.ink(style), b = Aspetto.beard(style), t = Aspetto.tattoos(style), y = top + 42, x = left + 122, w = panelWidth - 136;
            var one = button(x, y, w / 2 - 2, 18, Component.literal("Capelli e barba"), () -> { needles = false; rebuildWidgets(); }); var two = button(x + w / 2 + 2, y, w / 2 - 2, 18, Component.literal("Tatuaggi"), () -> { needles = true; rebuildWidgets(); }); markSelected(needles ? two : one); y += 24;
            if (!needles) { arrows(y, "Taglio", Aspetto.HAIR[h], Aspetto.HAIR.length, v -> set(Aspetto.style(v, c, b, t)), h); arrows(y + 24, "Colore", Aspetto.INK[c], Aspetto.INK.length, v -> set(Aspetto.style(h, v, b, t)), c); arrows(y + 48, "Barba", Aspetto.BEARD[b], Aspetto.BEARD.length, v -> set(Aspetto.style(h, c, v, t)), b); }
            else { for (int i = 0; i < 4; i++) { int k = page * 4 + i; boolean on = (t >> k & 1) == 1, had = (Aspetto.tattoos(view.style()) >> k & 1) == 1; button(x, y + i * 21, w, 19, Component.literal((on ? "[x] " : "[  ] ") + Aspetto.TATTOO[k] + (had ? on ? "" : " · laser " + Aspetto.LASER + " €" : " · " + Aspetto.TATTOO_PRICE[k] + " €")), () -> set(Aspetto.style(h, c, b, t ^ 1 << k))); } button(x, y + 85, w, 16, Component.literal(page == 0 ? "Altri disegni >" : "< Primi disegni"), () -> { page ^= 1; rebuildWidgets(); }); }
            var pay = button(x, bottom - 27, w - 62, 20, Component.literal(sum() == 0 ? "Scegli qualcosa" : "Fatti servire · " + sum() + " €"), () -> { ClientPlayNetworking.send(new Aspetto.Order(style)); super.onClose(); }); pay.active = sum() > 0 && sum() <= view.cash(); button(x + w - 58, bottom - 27, 58, 20, Component.literal("Esci"), this::onClose);
        }
        @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
            int x0 = left + 12, y0 = top + 42, x1 = left + 112, y1 = bottom - 40; g.fill(x0 - 2, y0 - 2, x1 + 2, y1 + 2, 0xff8a6a3a); g.fillGradient(x0, y0, x1, y1, 0xff3c5662, 0xff22343d); if (minecraft.player != null) EntityPortraitWidget.extractEntityInInventoryFollowsMouse(g, x0, y0, x1, y1, needles ? 58 : 62, needles ? .06f : .32f, minecraft.player);
            if (!needles) paragraph(g, Component.literal("Taglio " + Aspetto.CUT + " €, tinta " + Aspetto.DYE + " €, barba " + Aspetto.TRIM + " €. La barba poi ricresce."), left + 122, top + 142, panelWidth - 136, 3, MUTED);
        }
        @Override public void removed() { preview = null; super.removed(); }
    }
    /** for the photo tour */
    public static void pose(int style, boolean needles) { if (Minecraft.getInstance().gui.screen() instanceof Mirror m) { m.needles = needles; m.set(style); } }
    public static void pay() { if (Minecraft.getInstance().gui.screen() instanceof Mirror m) { ClientPlayNetworking.send(new Aspetto.Order(m.style)); m.onClose(); } }
    private AspettoClient() {}
}
