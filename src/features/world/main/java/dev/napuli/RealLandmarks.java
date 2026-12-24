package dev.napuli;

import static dev.napuli.RealNaplesGenerator.hash;
import static dev.napuli.RealNaplesGenerator.s;

import dev.napuli.RealNaplesGenerator.Canvas;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The monuments of the centre at their real size. The outline always comes from the real plan; the elevation from the
 * published measurements: basilica dome 53 m high and 34 m wide, Galleria dome 57 m with 16 ribs and 15 m wide arms.
 */
final class RealLandmarks {
    private RealLandmarks() {}

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final class P {
        static final BlockState ANDESITE = RealGround.PIPERNO, ROUGH = RealGround.BUGNATO, STONE = RealGround.PIETRA, DIORITE = RealGround.MARMO, QUARTZ = RealGround.MARMO,
                CARVED = RealGround.MARMO, CALCITE = RealGround.PIETRA, GLASS = s("glass"), IRON = RealGround.LAMIERA, PILLAR = RealGround.COLUMN.defaultBlockState(), DOME = RealGround.DOME.defaultBlockState(), VAULT = RealGround.GLASSROOF.defaultBlockState(), LIGHT = s("light").setValue(BlockStateProperties.LEVEL, 13),
                TUFF = RealGround.BUGNATO, TUFF2 = RealGround.PIPERNO, SAND = RealGround.TUFO, SAND2 = RealGround.TUFO, CUT = RealGround.TUFO, DARK = s("gray_stained_glass"), 
                CREAM = RealGround.CREMA, GOLD = s("gold_block"), WHITE = s("white_concrete"), BLACK = s("polished_blackstone");
    }

    // ------------------------------------------------------------------ Piazza del Plebiscito: one circle fits both arms (error about 1 m)
    private static final double EX = RealShapes.EX, EZ = RealShapes.EZ, R = RealShapes.R, AX = RealShapes.AX, AZ = RealShapes.AZ, TX = RealShapes.TX, TZ = RealShapes.TZ,
            FX = RealShapes.FX, FZ = RealShapes.FZ, DX = RealShapes.DX, DZ = RealShapes.DZ;

    static boolean plainFront(RealMap.Building b) { return switch (b.style()) { case "", "carlo", "reale" -> true; default -> false; }; }

    /** @return true if this column is finished here */
    static boolean column(Canvas c, RealMap map, RealMap.Building b, int x, int z, int base) {
        switch (b.style()) {
            case "sfp" -> sanFrancesco(c, map, x, z, base);
            case "galleria" -> galleria(c, map, x, z, base);
            case "castello", "torre", "torretufo", "arco", "ovo" -> castle(c, map, b, x, z, base);
            case "rocca" -> fortress(c, map, b, x, z, base);
            case "stadio" -> stadium(c, map, b, x, z, base);
            default -> { return false; }
        }
        return true;
    }

    /** A nave has no first floor. Test the entire flight before opening a door high above it. */
    static void churchEntrance(Canvas c, RealMap map, int x, int z, Direction out, int street, int base) {
        int id = map.buildingId(x, z), drop = street - base;
        boolean duomo = x == 898 && z == -1852 && out == Direction.WEST && !RealNaples.SMOOTH;
        int radius = duomo ? 1 : 0;
        for (int w = -radius; w <= radius; w++) {
            // The south jamb of the Duomo is one metre farther east on the oblique wall.
            int start = x + Math.max(0, w);
            for (int e = 0; e <= drop + 1; e++) {
                int a = start - e * out.getStepX(), q = z + w - e * out.getStepZ();
                if (map.buildingId(a, q) != id || (map.wall(a, q) != 0) != (e == 0)
                        || RealFacades.top(map, map.byId(id), a, q) <= street + 4) return;
            }
        }
        var stair = RealDecor.get("scala_di_marmo").setValue(BlockStateProperties.HORIZONTAL_FACING, out);
        for (int w = -radius; w <= radius; w++) {
            int start = x + Math.max(0, w);
            c.set(start, street, z + w, P.QUARTZ);
            c.fill(start, street + 1, street + (duomo ? 7 - Math.abs(w) : 4), z + w, RealFacadeBlock.WAY);
            for (int e = 1; e <= drop; e++) {
                int a = start - e * out.getStepX(), q = z + w - e * out.getStepZ(), y = street - e + 1;
                c.fill(a, base + 1, y - 1, q, P.QUARTZ);
                c.set(a, y, q, stair);
                c.fill(a, y + 1, y + 3, q, AIR);
            }
        }
        if (duomo) cathedralPortal(c, map, id, x, street, z);
    }

    /** Follow each column of the real west front with a pointed marble arch and a glazed rose. */
    private static void cathedralPortal(Canvas c, RealMap map, int id, int x, int y, int z) {
        for (int w = -4; w <= 4; w++) {
            int a = x - 2, q = z + w, side = Math.abs(w);
            while (a <= x + 2 && map.buildingId(a, q) != id) a++;
            if (a > x + 2 || map.wall(a, q) == 0 || !c.has(a, q)) continue;
            if (side == 2 || side == 3) {
                c.fill(a, y, y + 7, q, side == 2 ? P.ANDESITE : P.QUARTZ);
                c.set(a, y + 1, q, P.CARVED);
                c.set(a, y + 6, q, P.CARVED);
            }
            if (side <= 3) {
                c.set(a, y + 10 - side, q, P.ANDESITE);
                c.set(a, y + 11 - side, q, P.QUARTZ);
            }
            for (int v = -4; v <= 4; v++) {
                int r = w * w + v * v;
                if (r > 18) continue;
                var pane = r > 12 ? P.QUARTZ : r > 9 ? P.ANDESITE : r == 0 ? s("yellow_stained_glass")
                        : w == 0 || v == 0 ? P.CARVED : side == Math.abs(v) ? s("red_stained_glass") : s("blue_stained_glass");
                c.set(a, y + 16 + v, q, pane);
            }
        }
    }

    private static void sanFrancesco(Canvas c, RealMap map, int x, int z, int base) {
        double px = x + .5 - FX, pz = z + .5 - FZ, u = px * TX + pz * TZ, v = px * AX + pz * AZ;
        double d = Math.hypot(x + .5 - DX, z + .5 - DZ), e = Math.hypot(x + .5 - EX, z + .5 - EZ) - R;
        c.set(x, base, z, Math.hypot(x + .5 - DX, z + .5 - DZ) < 22 ? RealGround.SCACCHI : RealGround.PLAZA);
        boolean axis = RealShapes.column("sfp", x, z) != null;
        boolean door = Math.abs(u) <= 2.6 && v > -17;
        if (d <= 22) {
            // the rotunda: 34 m wide, 34 columns inside, dome to 53 m
            boolean ring = d > 17.5;
            double angle = Math.atan2(z + .5 - DZ, x + .5 - DX), bay = angle / (2 * Math.PI) * 34;
            for (int y = 1; y <= 33; y++) {
                BlockState st = AIR;
                if (ring && !(door && y <= 8)) st = y % 11 == 0 ? P.STONE : d > 21 && y > 22 && Math.abs(bay - Math.rint(bay)) < .18 ? P.DARK : P.CALCITE;
                else if (axis && y <= 11 && !door) st = P.PILLAR;
                else if (d > 14.6 && (y == 12 || y == 13) && d <= 17.5) st = P.STONE;
                if (st == AIR && y == 16 && (x & 5) == 0 && (z & 5) == 0) st = P.LIGHT;
                c.set(x, base + y, z, st);
            }
            double outer = 33 + 20 * Math.sqrt(Math.max(0, 1 - d * d / (21 * 21))), in = 32 + 18.5 * Math.sqrt(Math.max(0, 1 - d * d / (18.5 * 18.5)));
            for (int y = 34; y <= Math.max(34, Math.round(outer)); y++) c.set(x, base + y, z, y >= in || d > 18.4 ? P.DOME : AIR);
            if (d <= 2.2) { c.fill(x, base + 50, base + 53, z, AIR); if (d > 1.2) c.fill(x, base + 53, base + 56, z, P.STONE); c.set(x, base + 57, z, P.STONE); if (d < .8) c.fill(x, base + 58, base + 60, z, s("iron_bars")); }
            if (d < 2) { c.set(x, base + 1, z, P.QUARTZ); }
            return;
        }
        if (Math.abs(u) <= 14.5 && v >= -9.5) {
            // the pronaos: six Ionic columns between two piers, pediment above
            boolean front = v > -2.2 && v <= .6, pier = Math.abs(u) > 12.2;
            boolean column = axis && !pier;
            boolean back = v < -8;
            for (int y = 1; y <= 15; y++) {
                boolean solid = pier || column || back && !(door && y <= 8);
                c.set(x, base + y, z, solid ? column ? P.PILLAR : P.CALCITE : y == 12 && Math.abs(u) < .6 ? P.LIGHT : AIR);
            }
            c.fill(x, base + 16, base + Math.max(18, (int) Math.floor(RealShapes.skin("sfp", x + .5, z + .5, false))) - 1, z, P.DOME);
            return;
        }
        if (e >= -1.2 && e <= 11.5 && !(Math.abs(u) < 16 && v > -14)) {
            // the Doric hemicycle: two rows of columns, shops behind, balustrade on top
            double along = Math.atan2(z + .5 - EZ, x + .5 - EX) * (R + 1) / 3.7;
            boolean back = e >= 8.3;
            for (int y = 1; y <= 9; y++) {
                BlockState st = AIR;
                if (axis) st = P.PILLAR;
                else if (back) st = Math.abs(along - Math.rint(along)) < .2 && y <= 3 && e < 9.4 ? RealGround.CHIOSCO : y <= 1 ? P.ROUGH : P.CREAM;
                else if (y == 8 && Math.abs(along - Math.rint(along)) * 3.7 < .72 && e > 2.4 && e < 3.4) st = P.LIGHT;
                c.set(x, base + y, z, st);
            }
            c.fill(x, base + 10, base + 12, z, P.DOME);
            if (e > 10) c.set(x, base + 13, z, P.ANDESITE);
            return;
        }
        // side chapels with their two small domes, and the convent behind
        double k1 = Math.hypot(x + .5 - DX - TX * 26, z + .5 - DZ - TZ * 26), k2 = Math.hypot(x + .5 - DX + TX * 26, z + .5 - DZ + TZ * 26), k = Math.min(k1, k2);
        int h = k < 9 ? 21 : 18;
        boolean wall = map.inner(x, z) <= 2;
        for (int y = 1; y < h; y++) c.set(x, base + y, z, wall ? y % 9 == 0 ? P.STONE : map.wall(x, z) == RealMap.WINDOW && y > 9 && y < 14 ? P.DARK : P.CREAM : AIR);
        c.set(x, base + h, z, P.STONE);
        if (k < 8.5) { double o = h + 9 * Math.sqrt(1 - k * k / 72.25); for (int y = h + 1; y <= Math.round(o); y++) c.set(x, base + y, z, P.DOME); if (k < .8) c.fill(x, base + h + 10, base + h + 12, z, P.STONE); }
    }

    // ------------------------------------------------------------------ Galleria Umberto I
    private static void galleria(Canvas c, RealMap map, int x, int z, int base) {
        double px = x + .5 - 76.8, pz = z + .5 + 284.2, p = px * .998 + pz * .062, q = -px * .045 + pz * .999, d = Math.hypot(px, pz);
        double w = Math.min(Math.abs(p), Math.abs(q)), along = Math.max(Math.abs(p), Math.abs(q));
        // inlaid marble: light field, dark borders, a compass star with the zodiac ring under the dome
        BlockState floor = d < 17 ? d < 1.5 ? P.GOLD : Math.abs(d - 9) < .8 ? s("blue_terracotta") : Math.abs(d - 15.5) < .7 ? P.BLACK
                : d < 8 && Math.abs(Math.sin(Math.atan2(pz, px) * 4)) < .45 ? s("terracotta") : (((int) Math.floor(d / 3) + (int) Math.floor(Math.atan2(pz, px) * 4)) & 1) == 0 ? P.DIORITE : P.CREAM
                : w > 6.2 ? P.ANDESITE : w > 5.2 ? P.BLACK : ((int) Math.floor(along / 4) & 1) == 0 ? (w < 2 ? P.CREAM : P.DIORITE) : w < 2 ? s("polished_granite") : P.DIORITE;
        c.set(x, base, z, floor);
        boolean edge = false;
        for (int f = 0; f < 4; f++) { var n = RealNaplesGenerator.dir(f); if (map.buildingId(x + n.getStepX(), z + n.getStepZ()) == 0) edge = true; }
        if (d <= 18.6 && d > 12) { boolean side = false; for (int f = 0; f < 4; f++) { var n = RealNaplesGenerator.dir(f); int id = map.buildingId(x + n.getStepX(), z + n.getStepZ()); if (id != 0 && id != map.buildingId(x, z)) side = true; } if (side) { innerFront(c, x, z, base, Math.atan2(pz, px) * 18); c.fill(x, base + 25, base + 34, z, P.CREAM); return; } }
        if (d <= 18.6) {
            double h = 34 + 23 * Math.sqrt(Math.max(0, 1 - d * d / (18.6 * 18.6)));
            double a = Math.atan2(pz, px) * 8 / Math.PI;
            int top = (int) Math.round(h), under = (int) Math.round(34 + 23 * Math.sqrt(Math.max(0, 1 - (d + 1) * (d + 1) / (18.6 * 18.6))));
            c.fill(x, base + 1, base + Math.min(top, 33), z, AIR);
            if (d > 17) for (int y = 26; y <= 34; y++) if (w > 7.4) c.set(x, base + y, z, y == 33 ? P.STONE : P.CREAM); else if (y > 32) c.set(x, base + y, z, P.IRON);
            for (int y = Math.min(under, top); y <= top; y++) c.set(x, base + y, z, P.VAULT);
            if (d < 2.5) { c.set(x, base + 57, z, P.IRON); if (d < 1) c.fill(x, base + 58, base + 60, z, s("iron_bars")); }
            if (Math.abs(d - 12) < .6 && Math.abs(a - Math.rint(a)) < .1) c.set(x, base + 20, z, P.LIGHT);
            return;
        }
        boolean side = false;
        for (int f = 0; f < 4; f++) { var n = RealNaplesGenerator.dir(f); int id = map.buildingId(x + n.getStepX(), z + n.getStepZ()); if (id != 0 && id != map.buildingId(x, z)) side = true; }
        if (side) { innerFront(c, x, z, base, along); return; }
        int vault = (int) Math.round(24 + 8 * Math.sqrt(Math.max(0, 1 - w * w / (8.8 * 8.8)))), next = (int) Math.round(24 + 8 * Math.sqrt(Math.max(0, 1 - (w + 1) * (w + 1) / (8.8 * 8.8))));
        c.fill(x, base + 1, base + vault, z, AIR);
        boolean rib = Math.floorMod((int) Math.floor(along), 5) == 0;
        for (int y = Math.min(vault, next); y <= vault; y++) c.set(x, base + y, z, P.VAULT);
        if (rib && w < 1) c.set(x, base + 18, z, P.LIGHT);
        if (edge && along > 35) {
            // the monumental entrance arch of each arm, 12 m wide
            for (int y = 1; y <= 33; y++) {
                double arch = y < 13 ? 5.6 : y < 19 ? Math.sqrt(Math.max(0, 31.4 - (y - 13) * (y - 13))) : 0;
                if (w <= arch) continue;
                c.set(x, base + y, z, y == 20 || y == 27 || y == 33 ? P.STONE : w < arch + 1.1 && y < 20 ? P.CARVED : w < 2 && y > 21 && y < 26 ? P.DARK : P.CREAM);
            }
        }
    }

    /** the four storeys of shops and offices that line the arms: arched shop fronts, mezzanine, two orders with pilasters */
    private static void innerFront(Canvas c, int x, int z, int base, double along) {
        double bay = Math.abs(along / 6 - Math.rint(along / 6)) * 6;
        for (int y = 1; y <= 26; y++) {
            BlockState st;
            if (bay > 2.35) st = y == 1 || y == 8 || y == 16 || y == 23 ? P.CARVED : y < 8 ? P.DIORITE : P.CARVED;
            else if (y == 8 || y == 16 || y == 24 || y == 26) st = P.STONE;
            else if (y <= 6) st = y == 6 && bay > 1.3 ? P.CREAM : y == 5 ? s("dark_oak_planks") : P.GLASS;
            else if (y >= 10 && y <= 14) st = bay < 1.2 && !(y == 14 && bay > .6) ? s("tinted_glass") : P.CREAM;
            else if (y >= 18 && y <= 21) st = bay < 1.2 ? s("tinted_glass") : P.CREAM;
            else st = P.CREAM;
            c.set(x, base + y, z, st);
        }
        c.fill(x, base + 27, base + 29, z, P.IRON);
    }

    /** the clock turret over the middle of the Palazzo Reale façade */
    static void clockTower(Canvas c, int x, int z, int top) {
        double px = x + .5 - 66, pz = z + .5 + 29, u = px * TX + pz * TZ, v = px * AX + pz * AZ;
        if (Math.abs(u) > 4.2 || v < -1.5 || v > 5) return;
        for (int y = 0; y <= 8; y++) {
            boolean face = v < .8 && Math.abs(u) < 1.6 && y >= 3 && y <= 5;
            c.set(x, top + y, z, face ? Math.abs(u) < .6 && y == 4 ? P.BLACK : P.WHITE : y == 8 || y == 1 ? P.STONE : P.CREAM);
        }
        if (Math.abs(u) < .8 && v > 1 && v < 2.5) c.fill(x, top + 9, top + 12, z, s("iron_bars"));
    }

    // ------------------------------------------------------------------ Castel Nuovo (Maschio Angioino)
    private static BlockState piperno(int x, int y, int z) { return hash(x >> 2, y >> 1, z >> 2) % 4 == 0 ? P.TUFF2 : P.TUFF; }
    static BlockState tufo(int x, int y, int z) {
        int h = hash(x >> 2, y >> 1, z >> 2) % 9;
        return h < 4 ? P.SAND : h < 8 ? P.SAND2 : P.CUT;
    }

    /** gate axis of Castel Nuovo, between the Torre di Mezzo and the Torre della Guardia: s across, v outwards */
    private static double gateS(int x, int z) { return (x + .5 - 353) * .42 - (z + .5 + 301) * .91; }
    private static double gateV(int x, int z) { return -(x + .5 - 353) * .91 - (z + .5 + 301) * .42; }
    /** courtyard of Castel Nuovo above the moat */
    private static final int COURT = 15;

    /** Castel Nuovo and Castel dell'Ovo: the laser gives the top of every square metre, the walls are where it drops */
    private static void castle(Canvas c, RealMap map, RealMap.Building b, int x, int z, int base) {
        boolean ovo = b.style().equals("ovo"), tower = b.style().startsWith("torre"), tufa = b.style().equals("torretufo"), arch = b.style().equals("arco");
        int top = Math.max(1, map.roof(x, z)), low = top, sea = b.base();
        for (int f = 0; f < 4; f++) {
            var n = RealNaplesGenerator.dir(f);
            low = Math.min(low, map.castleTop(x + n.getStepX(), z + n.getStepZ()) - sea);
        }
        int drop = top - low;
        double across = Math.abs(gateS(x, z)), out = gateV(x, z);
        boolean gate = !ovo && across < 2.4 && out > -30 && out < 24 && top > COURT;
        for (int y = 0; y <= top; y++) {
            BlockState st;
            if (gate && y > COURT && y <= COURT + (across < 1.2 ? 8 : 7)) st = y == COURT + 6 && across < .6 && Math.floorMod(x + z, 6) == 0 ? P.LIGHT : AIR;
            else if (y <= low) st = s("stone");
            else if (ovo) st = window(map, x, z, y, 7, 8, top) ? P.DARK : tufo(x, y, z);
            else if (arch && y > COURT) st = triumph(across, (y - COURT) * 35.0 / Math.max(1, top - COURT), x, z);
            else if (y <= COURT + 1) st = y == COURT + 1 ? P.STONE : piperno(x, y, z);                    // the great battered base
            else if (tower && !tufa) st = y >= top - 4 ? P.TUFF2 : piperno(x, y, z);
            else st = y == top - 4 ? P.TUFF2 : window(map, x, z, y, 9, 9, top) ? P.DARK : tufo(x, y, z);
            c.set(x, base + y, z, st);
        }
        boolean yard = !ovo && top >= COURT - 1 && top <= COURT + 3;
        if (!gate || top > COURT + 3) c.set(x, base + top, z, yard ? P.STONE : ovo ? P.SAND2 : tower && !tufa ? P.TUFF2 : drop > 5 ? P.CUT : s("terracotta"));
        if (drop > 5 && !gate) c.fill(x, base + top + 1, base + top + (Math.floorMod(x + z, 4) < 2 ? 2 : 1), z, ovo || tufa ? P.CUT : tower || yard ? P.TUFF : P.SAND2);
    }

    private static boolean window(RealMap map, int x, int z, int y, int every, int step, int top) {
        return y % step == step - 3 && y > 17 && y < top - 5 && Math.floorMod(x + 2 * z, every) == 0;
    }

    /** the marble triumphal arch of Alfonso: two orders, the frieze of the triumph, statues in niches, a curved top; drawn 35 m high */
    private static BlockState triumph(double a, double h, int x, int z) {
        int y = (int) Math.round(h);
        if (y >= 17 && y <= 25 && a < 2.2) return P.DARK;
        if (y == 11 || y == 15 || y == 27 || y == 32) return P.STONE;
        if (y > 11 && y < 15) return P.CARVED;
        if (a > 3 && a < 4.2 && y < 26) return P.CARVED;
        return P.QUARTZ;
    }

    /** the stairs from the square up to the gate, over the moat */
    static void castleStairs(Canvas c, RealMap map, int x, int z) {
        double v = gateV(x, z);
        if (Math.abs(gateS(x, z)) > 3 || v < 8 || v > 44) return;
        int ground = map.ground(x, z), level = 4 + COURT - Math.max(0, (int) Math.floor(v) - 26), sea = RealNaplesGenerator.SEA;
        if (level <= ground || map.roof(x, z) > COURT) return;
        c.fill(x, sea + ground, sea + level - 1, z, P.TUFF);
        c.set(x, sea + level, z, P.STONE);
        c.fill(x, sea + level + 1, sea + level + 3, z, AIR);
        if (Math.abs(gateS(x, z)) > 2.2) c.set(x, sea + level + 1, z, P.TUFF);
    }

    /** Castel Sant'Elmo and the other forts: solid tuff at the measured height, with a scarp, a string course and a parapet */
    private static void fortress(Canvas c, RealMap map, RealMap.Building b, int x, int z, int base) {
        int top = Math.max(1, map.roof(x, z)), low = top;
        for (int f = 0; f < 4; f++) { var n = RealNaplesGenerator.dir(f); low = Math.min(low, map.castleTop(x + n.getStepX(), z + n.getStepZ()) - b.base()); }
        for (int y = 0; y < top; y++) c.set(x, base + y, z, y <= low ? s("stone") : y == top - 3 && top - low > 8 ? P.TUFF2 : window(map, x, z, y, 11, 9, top) ? P.DARK : tufo(x, y, z));
        c.set(x, base + top, z, top - low > 5 ? P.CUT : s("grass_block"));
        if (top - low > 5) c.fill(x, base + top + 1, base + top + (Math.floorMod(x + z, 5) < 3 ? 2 : 1), z, P.CUT);
    }

    /** the pitch of the Maradona: its centre (feet), half the length and width of the field of play, and how it lies */
    static final net.minecraft.core.BlockPos STADIUM = new net.minecraft.core.BlockPos(-4688, 95, 882);
    static final int PITCH_LENGTH = 50, PITCH_WIDTH = 32;
    static final double PITCH_TURN = 1.3711;

    /** the laser map puts a step of a metre round the field: it lies level with the track */
    static boolean infield(int x, int z) {
        double dx = x - STADIUM.getX(), dz = z - STADIUM.getZ();
        if (Math.abs(dx) > 75 || Math.abs(dz) > 75) return false;
        double cos = Math.cos(PITCH_TURN), sin = Math.sin(PITCH_TURN);
        return Math.abs(dx * cos + dz * sin) < 63 && Math.abs(-dx * sin + dz * cos) < 41;
    }
    /** the mown grass of the stadium, and what stops who runs into a net; goals and lines are models */
    static void pitch(SportsCentre.Brush c, int x, int top, int z) {
        double dx = x - STADIUM.getX(), dz = z - STADIUM.getZ();
        if (Math.abs(dx) > 70 || Math.abs(dz) > 70) return;
        double cos = Math.cos(PITCH_TURN), sin = Math.sin(PITCH_TURN), u = dx * cos + dz * sin, v = -dx * sin + dz * cos;
        double end = PITCH_LENGTH - Math.abs(u), side = PITCH_WIDTH - Math.abs(v), wide = Math.abs(v);
        boolean in = end > -.5 && side > -.5;
        if (end < -7 || side < -6) return;
        c.set(x, top, z, !in || Math.floorMod((int) Math.floor((u + PITCH_LENGTH) / 5.5), 2) == 0 ? RealGround.PITCH : RealGround.PITCH_DARK);
        if (Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0) c.set(x, top + 5, z, s("light"));
        if (end <= -.6 && end > -2.4 && wide < 4.6 && (end < -1.4 || wide > 3.8)) for (int y = 1; y < 3; y++) c.set(x, top + y, z, s("barrier"));
    }

    /** Stadio Maradona: two tiers of blue seats round the track, concrete ribs outside and the 1990 canopy on its columns */
    private static void stadium(Canvas c, RealMap map, RealMap.Building b, int x, int z, int base) {
        int seat = map.roof(x, z);
        boolean edge = seat <= 1;
        c.set(x, base, z, RealGround.CEMENTO);
        if (edge) {
            for (int y = 1; y <= 27; y++) c.set(x, base + y, z, Math.floorMod(x + z, 7) < 2 ? P.STONE : y % 9 == 0 || y == 27 ? RealGround.CEMENTO : y > 18 ? AIR : y < 4 && Math.floorMod(x + z, 14) > 8 ? AIR : RealGround.CEMENTO);
            c.set(x, base + 32, z, RealGround.CEMENTO);
            if (Math.floorMod(x + z, 7) < 2) c.fill(x, base + 28, base + 31, z, P.IRON);
            return;
        }
        int step = seat > 14 ? seat + 2 : seat;          // the gangway between the lower and the upper tier
        boolean aisle = Math.floorMod(x - z, 17) == 0;
        for (int y = Math.max(1, step - 3); y < step; y++) c.set(x, base + y, z, RealGround.CEMENTO);
        c.set(x, base + step, z, RealGround.CEMENTO);
        if (!aisle && seat != 14) c.set(x, base + step + 1, z, RealDecor.get(seat > 14 ? "sedile_stadio_celeste" : "sedile_stadio", Math.abs(x - STADIUM.getX()) > Math.abs(z - STADIUM.getZ()) * .7 ? x < STADIUM.getX() ? net.minecraft.core.Direction.EAST : net.minecraft.core.Direction.WEST : z < 887 ? net.minecraft.core.Direction.SOUTH : net.minecraft.core.Direction.NORTH));
        if (seat >= 9) {
            c.set(x, base + 33 - (27 - seat) / 9, z, Math.floorMod(x, 9) == 0 || Math.floorMod(z, 9) == 0 ? P.IRON : s("white_stained_glass"));
            if (seat == 9 || seat == 10) c.set(x, base + 30, z, (x + z & 3) == 0 ? s("sea_lantern") : P.IRON);
        }
        if (step > 5 && (x & 7) == 0 && (z & 7) == 0) c.fill(x, base + 1, base + step - 4, z, RealGround.CEMENTO);
    }
}
