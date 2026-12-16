package dev.napuli;

import dev.napuli.RealFacades.Front;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.ShadeMode;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;

/**
 * Draws free geometry on a façade line. Coordinates: s metres along the wall, y world height, d metres out of the wall.
 * Light is read from the open cell in front of every face, because the faces do not sit on the block grid.
 */
final class RealPen {
    /** textures of tools/real-map/facade_textures.mjs and the metres they cover */
    enum T {
        INTONACO(4), INTONACO_VECCHIO(4), BUGNATO(2), PIETRA(2), PIPERNO(2), PIPERNO_BUGNATO(2), TUFO(2), MATTONI(2), CEMENTO(2), LAMIERA(2), MARMO(2), INTERNO(2),
        RINGHIERA_RICCA(1), RINGHIERA_DRITTA(1), RINGHIERA_LIBERTY(1), GRATA(1), FERRO(1), PERSIANA(1), INFISSO(1), INFISSO_MODERNO(1), TAPPARELLA(2), VETRO(1), VETRINA(1), TENDA(1),
        PORTONE(1), PORTA_LEGNO(1), SERRANDA(2), LEGNO(2), TENDONE(2), INSEGNA(2), CONDIZIONATORE(1), FREGIO(1), DENTELLI(2, .5f), ROSONE(1), VETRATA(1), COPPI(2), LASTRICO(4), COTTO(2), PIANTA(1), LAMINA(1), SCANALATO(1);
        final float wide, high;
        TextureAtlasSprite sprite;
        T(float metres) { this(metres, metres); }
        T(float wide, float high) { this.wide = wide; this.high = high; }
        String file() { return (this == LAMINA || this == SCANALATO ? "block/interni/" : "block/facciata/") + name().toLowerCase(java.util.Locale.ROOT); }
    }
    static final int FRONT = 1, BACK = 2, LEFT = 4, RIGHT = 8, UP = 16, DOWN = 32, ALL = 63;

    private static final class Memo { Object level; final Long2IntOpenHashMap light = new Long2IntOpenHashMap(); { light.defaultReturnValue(-1); } }
    private static final ThreadLocal<Memo> MEMO = ThreadLocal.withInitial(Memo::new);

    final BlockAndTintGetter level;
    private final QuadEmitter out;
    private final int ox, oy, oz;
    private final Memo memo;
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    private Front f;
    private ChunkSectionLayer layer = ChunkSectionLayer.SOLID;
    // the quad being built, in world coordinates
    private final float[] px = new float[4], py = new float[4], pz = new float[4], pu = new float[4], pv = new float[4], shade = {1, 1, 1, 1};

    RealPen(QuadEmitter out, BlockAndTintGetter level, BlockPos pos) {
        this.out = out; this.level = level; ox = pos.getX(); oy = pos.getY(); oz = pos.getZ();
        memo = MEMO.get();
        if (memo.level != level || memo.light.size() > 20000) { memo.level = level; memo.light.clear(); }
    }
    void on(Front front) { f = front; }

    // ------------------------------------------------------------------ light and output
    private int light(float x, float y, float z) {
        int a = (int) Math.floor(x), b = (int) Math.floor(y), c = (int) Math.floor(z);
        long key = BlockPos.asLong(a, b, c);
        int v = memo.light.get(key);
        if (v == -1) memo.light.put(key, v = LightCoordsUtil.getLightCoords(level, at.set(a, b, c)));
        return v;
    }

    private void p(int i, float s, float y, float d, float u, float v) { px[i] = f.x(s, d); py[i] = y; pz[i] = f.z(s, d); pu[i] = u; pv[i] = v; }
    private void w(int i, float x, float y, float z, float u, float v) { px[i] = x; py[i] = y; pz[i] = z; pu[i] = u; pv[i] = v; }

    /** sends the quad; its front looks towards (wx, wy, wz), and (lx, lz) is where the open air is */
    private void send(T t, int tint, float wx, float wy, float wz, float lx, float lz) {
        float ax = px[2] - px[0], ay = py[2] - py[0], az = pz[2] - pz[0], bx = px[3] - px[1], by = py[3] - py[1], bz = pz[3] - pz[1];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, n = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (n < 1e-5f) return;
        boolean turn = nx * wx + ny * wy + nz * wz < 0;
        nx /= n; ny /= n; nz /= n;
        if (turn) { nx = -nx; ny = -ny; nz = -nz; }
        float cx = (px[0] + px[1] + px[2] + px[3]) / 4, cy = (py[0] + py[1] + py[2] + py[3]) / 4, cz = (pz[0] + pz[1] + pz[2] + pz[3]) / 4;
        int light = light(cx + nx * .3f + lx * .55f, cy + ny * .3f, cz + nz * .3f + lz * .55f);
        if (!Float.isNaN(probe)) light = light(cx, probe, cz);
        if (light == 0) light = light(cx + nx * .55f + lx * 1.1f, cy + ny * .4f, cz + nz * .55f + lz * 1.1f);
        if (light == 0) light = light(cx + nx * .8f, cy + .6f, cz + nz * .8f);
        // the foot of a wall, where the street slopes: the air is a metre higher
        for (float out = .6f; light == 0 && out < 1.5f; out += .4f) light = light(cx + lx * out, cy + 1.1f, cz + lz * out);
        var s = t.sprite;
        for (int i = 0; i < 4; i++) {
            int k = turn ? 3 - i : i;
            out.pos(i, px[k] - ox, py[k] - oy, pz[k] - oz).uv(i, s.getU(Math.clamp(pu[k], 0, 1)), s.getV(Math.clamp(pv[k], 0, 1))).color(i, shade[k] == 1 ? tint : dim(tint, shade[k])).lightmap(i, light);
        }
        out.chunkLayer(layer).ambientOcclusion(TriState.FALSE).shadeMode(ShadeMode.ENHANCED).cullFace(null).emit();
    }
    /** world height where the light is read instead of in front of the face; NaN for the normal way */
    float probe = Float.NaN;
    private static int dim(int c, float k) { return c & 0xff000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k); }
    private static float wrap(float v) { return v - (float) Math.floor(v); }
    /** start of a strip of this length inside a texture that must not repeat */
    private static float start(float from, float length) { float a = wrap(from); return length >= 1 ? 0 : a + length > 1 ? 1 - length : a; }

    // ------------------------------------------------------------------ walls
    /** part of the k-th metre of a wall; the pattern runs on from metre to metre and from storey to storey */
    void wall(T t, int tint, int k, float s0, float s1, float a, float b, float y0, float y1, float low, float high) {
        layer = ChunkSectionLayer.SOLID;
        int n = Math.round(t.wide), m = Math.round(t.high);
        float per = 1f / (s1 - s0), u = Math.floorMod(k, n), cell = (float) Math.floor(y0 + .001f), v = m - 1 - Math.floorMod((int) cell, m);
        float u0 = (u + (a - s0) * per) / n, u1 = (u + (b - s0) * per) / n, v0 = (v + 1 - (y0 - cell)) / m, v1 = (v + 1 - (y1 - cell)) / m;
        shade[0] = shade[1] = low; shade[2] = shade[3] = high;
        p(0, b, y0, 0, u1, v0); p(1, a, y0, 0, u0, v0); p(2, a, y1, 0, u0, v1); p(3, b, y1, 0, u1, v1);
        send(t, tint, f.nx, 0, f.nz, f.nx, f.nz);
        shade[0] = shade[1] = shade[2] = shade[3] = 1;
    }
    /** the same piece seen from inside */
    void back(T t, int tint, float a, float b, float y0, float y1, float d) {
        layer = ChunkSectionLayer.SOLID;
        p(0, a, y0, d, 0, .5f); p(1, b, y0, d, .4f, .5f); p(2, b, y1, d, .4f, 0); p(3, a, y1, d, 0, 0);
        send(t, tint, -f.nx, 0, -f.nz, -f.nx, -f.nz);
    }

    void box(T t, int tint, float s0, float s1, float y0, float y1, float d0, float d1, int faces) {
        layer = ChunkSectionLayer.SOLID;
        float w = (s1 - s0) / t.wide, h = (y1 - y0) / t.high, e = (d1 - d0) / t.wide, u = start(s0 / t.wide, w), v = start(-y1 / t.high, h);
        if (t == T.DENTELLI) { v = 0; h = 1; }
        if (t == T.INSEGNA) { u = 0; w = 1; v = 0; h = 1; }
        if ((faces & FRONT) != 0) { p(0, s1, y0, d1, u + w, v + h); p(1, s0, y0, d1, u, v + h); p(2, s0, y1, d1, u, v); p(3, s1, y1, d1, u + w, v); send(t, tint, f.nx, 0, f.nz, f.nx, f.nz); }
        if ((faces & BACK) != 0) { p(0, s0, y0, d0, u, v + h); p(1, s1, y0, d0, u + w, v + h); p(2, s1, y1, d0, u + w, v); p(3, s0, y1, d0, u, v); send(t, tint, -f.nx, 0, -f.nz, 0, 0); }
        if ((faces & LEFT) != 0) { p(0, s0, y0, d1, e, v + h); p(1, s0, y0, d0, 0, v + h); p(2, s0, y1, d0, 0, v); p(3, s0, y1, d1, e, v); send(t, tint, -f.dx, 0, -f.dz, f.nx, f.nz); }
        if ((faces & RIGHT) != 0) { p(0, s1, y0, d0, 0, v + h); p(1, s1, y0, d1, e, v + h); p(2, s1, y1, d1, e, v); p(3, s1, y1, d0, 0, v); send(t, tint, f.dx, 0, f.dz, f.nx, f.nz); }
        if ((faces & UP) != 0) { p(0, s0, y1, d0, u, 0); p(1, s1, y1, d0, u + w, 0); p(2, s1, y1, d1, u + w, e); p(3, s0, y1, d1, u, e); send(t, tint, 0, 1, 0, f.nx, f.nz); }
        if ((faces & DOWN) != 0) { p(0, s0, y0, d0, u, 0); p(1, s1, y0, d0, u + w, 0); p(2, s1, y0, d1, u + w, e); p(3, s0, y0, d1, u, e); send(t, tint, 0, -1, 0, f.nx * .4f, f.nz * .4f); }
    }

    /** the four inner sides of a hole in the wall */
    void reveal(T t, int tint, float s0, float s1, float y0, float y1, float d) {
        layer = ChunkSectionLayer.SOLID;
        float h = Math.min(1, (y1 - y0) / t.high), w = Math.min(1, (s1 - s0) / t.wide), e = -d / t.wide;
        p(0, s0, y0, d, 0, h); p(1, s0, y0, 0, e, h); p(2, s0, y1, 0, e, 0); p(3, s0, y1, d, 0, 0); send(t, tint, f.dx, 0, f.dz, f.nx, f.nz);
        p(0, s1, y0, d, 0, h); p(1, s1, y0, 0, e, h); p(2, s1, y1, 0, e, 0); p(3, s1, y1, d, 0, 0); send(t, tint, -f.dx, 0, -f.dz, f.nx, f.nz);
        p(0, s0, y0, d, 0, 0); p(1, s1, y0, d, w, 0); p(2, s1, y0, 0, w, e); p(3, s0, y0, 0, 0, e); send(t, tint, 0, 1, 0, f.nx, f.nz);
        p(0, s0, y1, d, 0, 0); p(1, s1, y1, d, w, 0); p(2, s1, y1, 0, w, e); p(3, s0, y1, 0, 0, e); send(t, tint, 0, -1, 0, f.nx, f.nz);
    }

    /** a whole picture on a plane parallel to the wall */
    void pane(T t, int tint, float s0, float s1, float y0, float y1, float d, boolean both) {
        layer = ChunkSectionLayer.CUTOUT;
        float u = t == T.SERRANDA || t == T.TAPPARELLA ? Math.min(1, (s1 - s0) / t.wide) : t == T.INTERNO ? .3f : 1, v = t == T.SERRANDA || t == T.TAPPARELLA ? Math.min(1, (y1 - y0) / t.high) : 1;
        p(0, s1, y0, d, 0, v); p(1, s0, y0, d, u, v); p(2, s0, y1, d, u, 0); p(3, s1, y1, d, 0, 0);
        send(t, tint, f.nx, 0, f.nz, f.nx, f.nz);
        if (both) send(t, tint, -f.nx, 0, -f.nz, -f.nx, -f.nz);
    }
    void glass(T t, int tint, float s0, float s1, float y0, float y1, float d) {
        layer = ChunkSectionLayer.TRANSLUCENT;
        p(0, s1, y0, d, 0, 1); p(1, s0, y0, d, 1, 1); p(2, s0, y1, d, 1, 0); p(3, s1, y1, d, 0, 0);
        send(t, tint, f.nx, 0, f.nz, f.nx, f.nz);
        send(t, tint & 0xffffff | 0x60000000, -f.nx, 0, -f.nz, -f.nx, -f.nz);
    }
    /** a thin leaf that turns on its hinge: from (s0, d0) to (s1, d1) */
    void leaf(T t, int tint, float s0, float d0, float s1, float d1, float y0, float y1) {
        layer = ChunkSectionLayer.CUTOUT;
        float ex = (s1 - s0), ed = (d1 - d0), l = (float) Math.hypot(ex, ed), ns = -ed / l, nd = ex / l;
        if (nd < 0) { ns = -ns; nd = -nd; }
        float wx = f.dx * ns + f.nx * nd, wz = f.dz * ns + f.nz * nd;
        p(0, s0, y0, d0, 0, 1); p(1, s1, y0, d1, 1, 1); p(2, s1, y1, d1, 1, 0); p(3, s0, y1, d0, 0, 0);
        boolean in = d1 < d0;
        send(t, tint, wx, 0, wz, in ? 0 : f.nx, in ? 0 : f.nz); send(t, tint, -wx, 0, -wz, in ? 0 : f.nx, in ? 0 : f.nz);
        if (!in) { p(0, s1, y0, d1, 0, 1); p(1, s1, y0, 0, .1f, 1); p(2, s1, y1, 0, .1f, 0); p(3, s1, y1, d1, 0, 0); send(t, dim(tint, .8f), s1 > s0 ? f.dx : -f.dx, 0, s1 > s0 ? f.dz : -f.dz, f.nx, f.nz); }
    }

    /** one horizontal band of a railing, repeated every metre, seen from both sides */
    void rail(T t, float s0, float s1, float y0, float y1, float d0, float d1, float v0, float v1) {
        layer = ChunkSectionLayer.CUTOUT;
        int n = Math.max(1, Math.round(s1 - s0));
        for (int i = 0; i < n; i++) {
            float a = s0 + (s1 - s0) * i / n, b = s0 + (s1 - s0) * (i + 1) / n;
            p(0, b, y0, d0, 1, 1 - v0); p(1, a, y0, d0, 0, 1 - v0); p(2, a, y1, d1, 0, 1 - v1); p(3, b, y1, d1, 1, 1 - v1);
            send(t, 0xffffffff, f.nx, 0, f.nz, f.nx, f.nz); send(t, 0xffffffff, -f.nx, 0, -f.nz, f.nx * .3f, f.nz * .3f);
        }
    }
    /** the short sides of a balcony */
    void across(T t, float s, float y0, float y1, float d0, float d1) {
        layer = ChunkSectionLayer.CUTOUT;
        p(0, s, y0, d0, 0, 1); p(1, s, y0, d1, d1 - d0, 1); p(2, s, y1, d1, d1 - d0, 0); p(3, s, y1, d0, 0, 0);
        send(t, 0xffffffff, f.dx, 0, f.dz, f.nx * .5f, f.nz * .5f); send(t, 0xffffffff, -f.dx, 0, -f.dz, f.nx * .5f, f.nz * .5f);
    }

    /** a slanted moulding between two points of the wall plane, t thick upwards */
    void bar(T t, int tint, float s0, float y0, float s1, float y1, float h, float d0, float d1) {
        layer = ChunkSectionLayer.SOLID;
        float w = Math.min(1, Math.abs(s1 - s0) / t.wide), e = (d1 - d0) / t.wide, v = h / t.high;
        p(0, s0, y0, d1, 0, v); p(1, s1, y1, d1, w, v); p(2, s1, y1 + h, d1, w, 0); p(3, s0, y0 + h, d1, 0, 0); send(t, tint, f.nx, 0, f.nz, f.nx, f.nz);
        p(0, s0, y0 + h, d0, 0, 0); p(1, s1, y1 + h, d0, w, 0); p(2, s1, y1 + h, d1, w, e); p(3, s0, y0 + h, d1, 0, e); send(t, tint, 0, 1, 0, f.nx, f.nz);
        p(0, s0, y0, d0, 0, 0); p(1, s1, y1, d0, w, 0); p(2, s1, y1, d1, w, e); p(3, s0, y0, d1, 0, e); send(t, tint, 0, -1, 0, f.nx * .4f, f.nz * .4f);
        float a = s0, sign = s0 < s1 ? -1 : 1;
        p(0, a, y0, d0, 0, v); p(1, a, y0, d1, e, v); p(2, a, y0 + h, d1, e, 0); p(3, a, y0 + h, d0, 0, 0); send(t, tint, f.dx * sign, 0, f.dz * sign, f.nx, f.nz);
    }
    /** fills the corners of a square hole so that it ends in an arch, and puts a moulding around it; flat arches when the hole leaves less room than h */
    void arch(T wall, int tint, float c, float h, float spring, float flat, float depth, float ring, T stone, int tone) {
        float rise = Math.min(h, flat);
        int n = 8;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * i / n, b = Math.PI * (i + 1) / n;
            float sa = c - (float) Math.cos(a) * h, sb = c - (float) Math.cos(b) * h, top = spring + rise, ya = spring + (float) Math.sin(a) * rise, yb = spring + (float) Math.sin(b) * rise;
            layer = ChunkSectionLayer.SOLID;
            float u = (sa - c + h) / wall.wide * .7f, w = (sb - sa) / wall.wide * .7f;
            p(0, sb, yb, 0, u + w, (top - yb) / wall.high); p(1, sa, ya, 0, u, (top - ya) / wall.high); p(2, sa, top, 0, u, 0); p(3, sb, top, 0, u + w, 0); send(wall, tint, f.nx, 0, f.nz, f.nx, f.nz);
            float m = (float) ((a + b) / 2);
            p(0, sa, ya, -depth, 0, 0); p(1, sb, yb, -depth, .2f, 0); p(2, sb, yb, 0, .2f, .2f); p(3, sa, ya, 0, 0, .2f); send(stone, dim(tone, .85f), f.dx * (float) Math.cos(m), -(float) Math.sin(m), f.dz * (float) Math.cos(m), f.nx, f.nz);
            float o = 1 + ring / h;
            p(0, sa, ya, .05f, 0, .1f); p(1, sb, yb, .05f, .2f, .1f); p(2, c + (sb - c) * o, spring + (yb - spring) * o, .05f, .2f, 0); p(3, c + (sa - c) * o, spring + (ya - spring) * o, .05f, 0, 0); send(stone, tone, f.nx, 0, f.nz, f.nx, f.nz);
        }
    }
    /** a piece of wall whose upper edge slopes */
    void face(T t, int tint, float a, float b, float y0, float ya, float yb, float d) {
        layer = ChunkSectionLayer.SOLID;
        float w = Math.min(1, (b - a) / t.wide);
        p(0, b, y0, d, w, 1); p(1, a, y0, d, 0, 1); p(2, a, ya, d, 0, Math.max(0, 1 - (ya - y0) / t.high)); p(3, b, yb, d, w, Math.max(0, 1 - (yb - y0) / t.high)); send(t, tint, f.nx, 0, f.nz, f.nx, f.nz);
    }
    /** one cell of a curved surface, given the world height of its four corners */
    void sheet(T t, int tint, int x, int z, float[] h, boolean outside, boolean both, boolean clear) {
        layer = clear ? ChunkSectionLayer.TRANSLUCENT : ChunkSectionLayer.SOLID;
        float k = clear ? 1 : .5f;
        w(0, x, h[0], z, 0, 0); w(1, x, h[2], z + 1, 0, k); w(2, x + 1, h[3], z + 1, k, k); w(3, x + 1, h[1], z, k, 0);
        probe = outside ? Math.max(Math.max(h[0], h[1]), Math.max(h[2], h[3])) + .8f : Math.min(Math.min(h[0], h[1]), Math.min(h[2], h[3])) - 1.5f;
        send(t, tint, 0, outside ? 1 : -1, 0, 0, 0); if (both) send(t, tint, 0, outside ? -1 : 1, 0, 0, 0);
        probe = Float.NaN;
    }
    void flat(T t, int tint, int x, int z, float y, boolean up) { sheet(t, tint, x, z, new float[] {y, y, y, y}, up, false, false); }
    /** a round drum, r0 wide at the foot and r1 at the top, with its two ends */
    void drum(T t, int tint, float cx, float cz, float r0, float r1, float y0, float y1) {
        layer = ChunkSectionLayer.SOLID;
        int n = 14;
        for (int i = 0; i < n; i++) {
            float a = (float) (i * 2 * Math.PI / n), b = (float) ((i + 1) * 2 * Math.PI / n), m = (a + b) / 2, ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b), u = (i % 4) * .25f, v = Math.min(1, y1 - y0);
            w(0, cx + ca * r0, y0, cz + sa * r0, u, v); w(1, cx + ca * r1, y1, cz + sa * r1, u, 0); w(2, cx + cb * r1, y1, cz + sb * r1, u + .25f, 0); w(3, cx + cb * r0, y0, cz + sb * r0, u + .25f, v);
            send(t, tint, (float) Math.cos(m), 0, (float) Math.sin(m), (float) Math.cos(m) * .5f, (float) Math.sin(m) * .5f);
            if (t == T.SCANALATO || i % 2 == 1) continue;
            float e = (float) ((i + 2) * 2 * Math.PI / n);
            for (int k = 0; k < 2; k++) { float r = k == 0 ? r1 : r0, y = k == 0 ? y1 : y0; w(0, cx, y, cz, .2f, .2f); w(1, cx + ca * r, y, cz + sa * r, 0, .2f); w(2, cx + cb * r, y, cz + sb * r, 0, 0); w(3, cx + (float) Math.cos(e) * r, y, cz + (float) Math.sin(e) * r, .2f, 0); send(t, tint, 0, k == 0 ? 1 : -1, 0, (float) Math.cos(m) * .6f, (float) Math.sin(m) * .6f); }
        }
    }
    void tri(T t, int tint, float s0, float y0, float s1, float y1, float s2, float y2, float d) {
        layer = ChunkSectionLayer.SOLID;
        float m = Math.min(s0, Math.min(s1, s2));
        p(0, s0, y0, d, (s0 - m) / t.wide, .5f); p(1, s1, y1, d, (s1 - m) / t.wide, .5f - (y1 - y0) / t.high); p(2, s2, y2, d, (s2 - m) / t.wide, .5f - (y2 - y0) / t.high); p(3, (s2 + s0) / 2, (y2 + y0) / 2, d, ((s2 + s0) / 2 - m) / t.wide, .5f - (y2 - y0) / 2 / t.high);
        send(t, tint, f.nx, 0, f.nz, f.nx, f.nz);
    }
    /** an engaged column: five sides of an octagon */
    void column(T t, int tint, float s, float r, float y0, float y1, float d) {
        layer = ChunkSectionLayer.SOLID;
        for (int i = 0; i < 5; i++) {
            double a = Math.PI * i / 5, b = Math.PI * (i + 1) / 5;
            float sa = s - (float) Math.cos(a) * r, da = d + (float) Math.sin(a) * r * 1.3f, sb = s - (float) Math.cos(b) * r, db = d + (float) Math.sin(b) * r * 1.3f, m = (float) ((a + b) / 2);
            p(0, sa, y0, da, i * .08f, 1); p(1, sb, y0, db, i * .08f + .08f, 1); p(2, sb, y1, db, i * .08f + .08f, 0); p(3, sa, y1, da, i * .08f, 0);
            float c = -(float) Math.cos(m), q = (float) Math.sin(m);
            send(t, tint, f.dx * c + f.nx * q, 0, f.dz * c + f.nz * q, f.nx, f.nz);
        }
    }
    /** two crossed pictures: a plant */
    void cross(T t, int tint, float s, float y, float d, float w, float h) {
        layer = ChunkSectionLayer.CUTOUT;
        for (int k = -1; k <= 1; k += 2) {
            p(0, s - w / 2, y, d - k * w / 2, 0, 1); p(1, s + w / 2, y, d + k * w / 2, 1, 1); p(2, s + w / 2, y + h, d + k * w / 2, 1, 0); p(3, s - w / 2, y + h, d - k * w / 2, 0, 0);
            send(t, tint, f.nx, 0, f.nz, f.nx, f.nz); send(t, tint, -f.nx, 0, -f.nz, f.nx, f.nz);
        }
    }
    /** a street lantern on an iron arm */
    void lamp(float s, float y) {
        box(T.FERRO, 0xffffffff, s - .03f, s + .03f, y - .1f, y + .5f, 0, .05f, FRONT | LEFT | RIGHT | UP);
        box(T.FERRO, 0xffffffff, s - .025f, s + .025f, y + .36f, y + .41f, .04f, .62f, ALL);
        box(T.FERRO, 0xffffffff, s - .14f, s + .14f, y + .28f, y + .34f, .46f, .74f, ALL);
        box(T.INTERNO, 0xfffff0c0, s - .1f, s + .1f, y - .06f, y + .28f, .5f, .7f, FRONT | BACK | LEFT | RIGHT);
        box(T.FERRO, 0xffffffff, s - .12f, s + .12f, y - .1f, y - .06f, .48f, .72f, ALL);
    }
    void awning(T t, int tint, float s0, float s1, float y0, float y1, float d0, float d1) {
        layer = ChunkSectionLayer.CUTOUT;
        int n = Math.max(1, Math.round((s1 - s0) / 2));
        for (int i = 0; i < n; i++) {
            float a = s0 + (s1 - s0) * i / n, b = s0 + (s1 - s0) * (i + 1) / n;
            p(0, b, y1, d1, 1, .7f); p(1, a, y1, d1, 0, .7f); p(2, a, y0, d0, 0, 0); p(3, b, y0, d0, 1, 0); send(t, tint, 0, 1, 0, f.nx, f.nz); send(t, dim(tint, .8f), 0, -1, 0, f.nx, f.nz);
            p(0, b, y1 - .2f, d1, 1, .9f); p(1, a, y1 - .2f, d1, 0, .9f); p(2, a, y1, d1, 0, .7f); p(3, b, y1, d1, 1, .7f); send(t, tint, f.nx, 0, f.nz, f.nx, f.nz); send(t, tint, -f.nx, 0, -f.nz, f.nx, f.nz);
        }
    }
    /** a sloping strip: from height y0 at distance d0 to y1 at d1 */
    void slope(T t, int tint, float s0, float s1, float y0, float d0, float y1, float d1) {
        layer = ChunkSectionLayer.SOLID;
        float u = wrap((float) Math.floor(s0) / t.wide), w = Math.min(1 - u, (s1 - s0) / t.wide), v = Math.min(1, Math.abs(d1 - d0) / t.high);
        p(0, s1, y0, d0, u + w, v); p(1, s0, y0, d0, u, v); p(2, s0, y1, d1, u, 0); p(3, s1, y1, d1, u + w, 0); send(t, tint, 0, 1, 0, f.nx * .3f, f.nz * .3f);
    }
    /** paving right at the foot of the wall, from its own height there to the height of the street d metres out */
    void ledge(T t, int tint, float s0, float s1, float y0, float y1, float o0, float o1, float d) {
        layer = ChunkSectionLayer.SOLID;
        p(0, s0, y0, -.3f, 0, 0); p(1, s1, y1, -.3f, .5f, 0); p(2, s1, o1, d, .5f, .5f); p(3, s0, o0, d, 0, .5f); send(t, tint, 0, 1, 0, f.nx * .2f, f.nz * .2f);
    }

    // ------------------------------------------------------------------ faces on the block grid
    private final float[] cx = new float[12], cz = new float[12], tx = new float[12], tz = new float[12];
    private int corners;
    /** keeps the part of the polygon further inside than d metres from the line */
    private void clip(Front g, float d) {
        if (g == null) return;
        int n = 0;
        for (int i = 0; i < corners; i++) {
            int j = (i + 1) % corners;
            float a = (cx[i] - g.x) * g.nx + (cz[i] - g.z) * g.nz - d, b = (cx[j] - g.x) * g.nx + (cz[j] - g.z) * g.nz - d;
            if (a <= 0) { tx[n] = cx[i]; tz[n++] = cz[i]; }
            if (a < 0 != b < 0 && a != b) { float k = a / (a - b); tx[n] = cx[i] + (cx[j] - cx[i]) * k; tz[n++] = cz[i] + (cz[j] - cz[i]) * k; }
        }
        System.arraycopy(tx, 0, cx, 0, n); System.arraycopy(tz, 0, cz, 0, n); corners = n;
    }

    /** a vertical side of the cell */
    void side(T t, int tint, int x, int y, int z, Direction d, Front cut, boolean clip) {
        layer = ChunkSectionLayer.SOLID;
        int sx = d.getStepX(), sz = d.getStepZ();
        float fx = x + (sx > 0 ? 1 : 0), fz = z + (sz > 0 ? 1 : 0), ax = fx, az = fz, bx = fx + (sx == 0 ? 1 : 0), bz = fz + (sz == 0 ? 1 : 0);
        if (cut != null && clip) {
            float a = (ax - cut.x) * cut.nx + (az - cut.z) * cut.nz + .03f, b = (bx - cut.x) * cut.nx + (bz - cut.z) * cut.nz + .03f;
            if (a > 0 && b > 0) return;
            if (a > 0) { float k = a / (a - b); ax += (bx - ax) * k; az += (bz - az) * k; } else if (b > 0) { float k = b / (b - a); bx += (ax - bx) * k; bz += (az - bz) * k; }
        }
        int n = Math.round(t.wide), m = Math.round(t.high);
        float g = sx == 0 ? x : z, u0 = (Math.floorMod((int) g, n) + (sx == 0 ? ax - x : az - z)) / n, u1 = (Math.floorMod((int) g, n) + (sx == 0 ? bx - x : bz - z)) / n, v1 = (m - 1f - Math.floorMod(y, m)) / m, v0 = v1 + 1f / m;
        w(0, ax, y, az, u0, v0); w(1, bx, y, bz, u1, v0); w(2, bx, y + 1, bz, u1, v1); w(3, ax, y + 1, az, u0, v1);
        send(t, tint, sx, 0, sz, sx * .4f, sz * .4f);
    }
    /** the floor or the ceiling of an opening */
    void flat(T t, int tint, int x, int y, int z, boolean up, Front cut) {
        cell(x, z); clip(cut, -.05f); fan(t, tint, y, up, null, x, z, 1);
    }
    void roof(T t, int tint, int x, int y, int z, float[] h, Front one, Front two, float beyond) {
        cell(x, z); clip(one, beyond); clip(two, beyond); fan(t, tint, y, true, h, x, z, 0);
    }
    private void cell(int x, int z) { corners = 4; cx[0] = x; cz[0] = z; cx[1] = x; cz[1] = z + 1; cx[2] = x + 1; cz[2] = z + 1; cx[3] = x + 1; cz[3] = z; }
    private void fan(T t, int tint, int y, boolean up, float[] h, int x, int z, int plain) {
        layer = ChunkSectionLayer.SOLID;
        for (int i = 1; i + 1 < corners; i += 2) {
            int[] v = {0, i, i + 1, i + 2 < corners ? i + 2 : 0};
            for (int k = 0; k < 4; k++) {
                float a = cx[v[k]], b = cz[v[k]], fx = a - x, fz = b - z, e = h == null ? 0 : (h[0] * (1 - fx) + h[1] * fx) * (1 - fz) + (h[2] * (1 - fx) + h[3] * fx) * fz;
                w(k, a, y + e, b, (Math.floorMod(x, (int) t.wide) + fx) / t.wide, (Math.floorMod(z, (int) t.high) + fz) / t.high);
            }
            if (v[3] == 0) { px[3] = (px[0] + px[2]) / 2; py[3] = (py[0] + py[2]) / 2; pz[3] = (pz[0] + pz[2]) / 2; pu[3] = (pu[0] + pu[2]) / 2; pv[3] = (pv[0] + pv[2]) / 2; }
            send(t, tint, 0, up ? 1 : -1, 0, 0, 0);
        }
    }

    // ------------------------------------------------------------------ pavings
    /** a paving or tile surface with its four corners at their own height */
    void cover(T t, TextureAtlasSprite sprite, int metres, int tint, int x, int y, int z, float[] h, float[] dark) {
        for (int i = 0; i < 4; i++) {
            int c = new int[] {0, 2, 3, 1}[i], a = c & 1, b = c >> 1;
            w(i, x + a, y + h[c], z + b, 0, 0);
            px[i] = x + a; pz[i] = z + b;
            float u = (Math.floorMod(x, metres) + a) / (float) metres, v = (Math.floorMod(z, metres) + b) / (float) metres;
            out.pos(i, a, h[c], b).uv(i, sprite.getU(u), sprite.getV(v)).color(i, dim(tint, dark[c])).lightmap(i, light(x + .5f, y + 1.4f, z + .5f));
        }
        out.chunkLayer(ChunkSectionLayer.SOLID).ambientOcclusion(TriState.FALSE).shadeMode(ShadeMode.ENHANCED).cullFace(null).emit();
    }
}
