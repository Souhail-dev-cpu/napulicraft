package dev.napuli;

import dev.napuli.RealFacades.Look;

/** Plaster and stone tones. Every building gets its own shade of the colour read from the photographs. */
final class RealColours {
    private RealColours() {}
    // ochre, pompeian red, rose, cream, grey-white, orange, tuff, white, piperno, brick
    private static final int[] PLASTER = {0xffe2bd72, 0xffbc6450, 0xffe6ae9c, 0xfff0dfb6, 0xffdedad0, 0xffd98c5a, 0xffdcc08a, 0xfff4efe4, 0xff9c9894, 0xffb87058};
    private static final int[] STONE = {0xfff4ecdc, 0xffe8dcc4, 0xffece8e0, 0xffd8d0c2};

    static int plaster(RealMap.Building b, int id) {
        int h = RealNaplesGenerator.hash(id, 21, 13), c = PLASTER[b.colour()];
        float light = .93f + (h % 100) / 900f, warm = ((h >> 8) % 100 - 50) / 1400f;
        return 0xff000000 | part((c >> 16 & 255) * (light + warm)) << 16 | part((c >> 8 & 255) * light) << 8 | part((c & 255) * (light - warm * 1.6f));
    }
    private static final int[] ROOM = {0xfff4ecd8, 0xfff2eee6, 0xffe6ead8, 0xfff2e0cc, 0xffdfe6ea, 0xfff0e4c0};
    /** the paint of the rooms of a building */
    static int room(int id) { return ROOM[RealNaplesGenerator.hash(id, 4, 2) % ROOM.length]; }
    static int stone(Look look, int seed) { return look == Look.MODERNO ? 0xffe6e2da : STONE[seed % 4]; }
    static int mix(int a, int b, float k) {
        return 0xff000000 | part((a >> 16 & 255) * (1 - k) + (b >> 16 & 255) * k) << 16 | part((a >> 8 & 255) * (1 - k) + (b >> 8 & 255) * k) << 8 | part((a & 255) * (1 - k) + (b & 255) * k);
    }
    private static int part(float v) { return Math.max(0, Math.min(255, Math.round(v))); }
}
