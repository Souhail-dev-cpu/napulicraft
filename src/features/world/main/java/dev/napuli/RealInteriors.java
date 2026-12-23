package dev.napuli;

import static dev.napuli.RealNaplesGenerator.hash;
import static dev.napuli.RealNaplesGenerator.s;

import dev.napuli.RealNaplesGenerator.Canvas;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Rooms inside the real outlines. Every palazzo is divided into rooms of six metres, aligned with its stair well;
 * a room is a 6 x 6 drawing, so each column can be built on its own and furniture simply stops at a slanted wall.
 */
final class RealInteriors {
    private RealInteriors() {}

    private static final int PITCH = 7, ROOM = 6;
    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    // Letters: see piece(). The fourth column and the third row are always free, because the doors open there.
    private static final String[] LIVING = {"XDD.pX", ".T..R.", "......", "P.R.v.", "..R.Ut", "lA...^"},
            KITCHEN = {"KSO.FK", "......", "......", "v...M.", "Ut..X.", ".^..pA"},
            BEDROOM = {"lBl.AA", ".b..R.", "......", "E<..R.", "X...RP", "Xp..TP"},
            TWINS = {"BlB.XE", "b.b..^", "......", "A...R.", "A.R.R.", "Xp..PX"},
            BATH = {"VWL.MM", "......", "......", "N...RA", "....R.", "p...LX"},
            STUDY = {"XXX.XX", "......", "......", "E<..P.", "E<..T.", "X...pX"},
            OFFICE = {"XEE.EX", ".^^.^.", "......", ".EE.E.", ".^^.^.", "X...pX"},
            CLASS = {"QQQ.E.", "....^.", "......", "dd..dd", "^^..^^", "X....X"},
            WARD = {"BlB.Bl", "b.b.b.", "......", "g.g..L", "G.G..l", "A....p"},
            HOTEL = {"BBl.VW", "bb..L.", "......", "E<..A.", "....PT", "Xp..PX"},
            DEPOT = {"YYY.YY", "Y....Y", "......", "YY..Y.", "YY..Y.", "Y...YY"},
            MUSEUM = {"I.I.I.", "......", "......", ".J..J.", "......", "I.I.I."},
            WAITING = {"PPP.PP", "......", "......", "PPP.PP", "......", "X...pX"},
            STORE = {"ZZZ.ZZ", "......", "......", "ZZZ.ZZ", "......", "ZZZ.ZZ"},
            CELLAR = {"Y...p.", "......", "......", "......", "......", "X...Y."};
    private static final String[][] HOMES = {LIVING, KITCHEN, BEDROOM, BATH, TWINS, LIVING, STUDY, BEDROOM};

    private static String[] plan(int use, int i, int j, int storey, int seed) {
        int k = Math.floorMod(i + 3 * j + storey * 2 + seed, 8);
        return switch (use) {
            case RealMap.OFFICE -> k == 3 ? BATH : k == 6 ? WAITING : k == 1 ? STUDY : OFFICE;
            case RealMap.SCHOOL -> k == 3 ? BATH : k == 6 ? STUDY : CLASS;
            case RealMap.HOSPITAL -> k == 3 ? BATH : k == 6 ? OFFICE : k == 1 ? WAITING : WARD;
            case RealMap.HOTEL -> storey == 0 ? WAITING : HOTEL;
            case RealMap.WAREHOUSE -> DEPOT;
            case RealMap.MUSEUM -> MUSEUM;
            case RealMap.STATION -> k < 5 ? WAITING : OFFICE;
            case RealMap.STORE -> STORE;
            default -> storey == 0 ? k < 3 ? CELLAR : null : HOMES[k];
        };
    }

    /** one column of the inside of a building; floors lie at base + ground floor height, then every four metres */
    static void column(Canvas c, RealMap map, RealMap.Building b, int id, int x, int z, int base, int top, int gf) {
        boolean stairs = b.way() == RealMap.STAIR;
        int ox = stairs ? b.stairX() : hash(id, 1, 0) % PITCH, oz = stairs ? b.stairZ() : hash(id, 2, 0) % PITCH;
        int u = Math.floorMod(x - ox, PITCH), v = Math.floorMod(z - oz, PITCH), i = Math.floorDiv(x - ox, PITCH), j = Math.floorDiv(z - oz, PITCH);
        boolean room = u < ROOM && v < ROOM, well = stairs && i == 0 && j == 0 && room;
        boolean open = b.use() == RealMap.GARAGE || b.use() == RealMap.STATION && b.height() < 14;
        boolean ladder = b.ladder() && x == b.stairX() && z == b.stairZ(), clear = b.ladder() && Math.abs(x - b.stairX()) + Math.abs(z - b.stairZ()) <= 2;
        var units = stairs ? RealPlaces.units(RealPlaces.key(b.stairX(), b.stairZ())) : java.util.List.<RealPlaces.Unit>of();
        int last = base;                                   // the highest floor with a room above it
        for (int f = base + gf; f < top - 3; f += 4) last = f;
        for (int f = base, storey = 0; ; storey++) {
            int next = storey == 0 ? base + gf : f + 4, ceiling = f == last ? top : next;
            if (f > base) c.set(x, f, z, floor(b, u, v));
            for (int y = f + 1; y < ceiling; y++) c.set(x, y, z, AIR);
            if (!units.isEmpty() && RealRooms.column(c, units, x, z, f, ceiling, storey)) { /* a home or a workplace of the game */ }
            else if (well) {
                if (storey > 0) landing(c, x, z, u, v, f);
                if (f < last) flight(c, x, z, u, v, f, next - f);
                light(c, b, x, z, u, v, ceiling);
            } else if (storey == 0 && map.hall(x, z)) { if (!ladder && room) light(c, b, x, z, u, v, ceiling); }
            else if (!open && !room && !clear) partition(c, b, x, z, u, v, f, ceiling, storey);
            else if (room && !ladder) {
                var plan = open || clear ? null : plan(b.use(), i, j, storey, id);
                if (plan != null) furnish(c, map, id, x, f + 1, z, u, v, plan, hash(id, i * 31 + storey, j), ceiling);
                light(c, b, x, z, u, v, ceiling);
            }
            if (f == last) break;
            f = next;
        }
        if (ladder) for (int y = base + 1; y <= last; y++)
            c.set(x, y, z, s("ladder").setValue(BlockStateProperties.HORIZONTAL_FACING, RealNaplesGenerator.dir(b.way() - RealMap.LADDER).getOpposite()));
    }

    private static BlockState floor(RealMap.Building b, int u, int v) {
        return switch (b.use()) {
            case RealMap.HOSPITAL, RealMap.SCHOOL -> RealGround.GRANIGLIA;
            case RealMap.OFFICE, RealMap.HOTEL, RealMap.STATION, RealMap.STORE -> RealGround.GRES;
            case RealMap.MUSEUM -> RealGround.SCACCHI;
            case RealMap.WAREHOUSE, RealMap.GARAGE -> RealGround.CEMENTO;
            default -> new BlockState[] {RealGround.PARQUET, RealGround.CEMENTINE, RealGround.COTTO, RealGround.PARQUET_DARK, RealGround.GRANIGLIA}[hash(b.stairX(), b.colour(), b.stairZ()) % 5];
        };
    }

    private static void light(Canvas c, RealMap.Building b, int x, int z, int u, int v, int ceiling) {
        if (u == 3 && v == 2) c.set(x, ceiling - 1, z, RealDecor.get(b.use() == RealMap.HOME || b.use() == RealMap.HOTEL || b.use() == RealMap.MUSEUM ? "lampadario" : "plafoniera"));
    }

    private static void partition(Canvas c, RealMap.Building b, int x, int z, int u, int v, int f, int ceiling, int storey) {
        // a doorway in the middle of every side, wider on the ground floor; never through the wall the stairs lean on
        boolean gap = u == ROOM && v != ROOM && (v == 2 || storey == 0 && v == 3) || v == ROOM && u != ROOM && (u == 3 || storey == 0 && u == 2);
        if (gap && b.way() == RealMap.STAIR && z == b.stairZ() - 1 && x >= b.stairX() && x < b.stairX() + ROOM) gap = false;
        for (int y = f + 1; y < ceiling; y++) if (!gap || y > f + 2) c.set(x, y, z, RealGround.PARETE);
        // an open door leans on the side of the narrow passages
        if (gap && storey > 0) { var d = u == ROOM ? Direction.EAST : Direction.NORTH; c.set(x, f + 1, z, RealDecor.get("porta_interna", d)); c.set(x, f + 2, z, RealDecor.get("porta_interna_alta", d)); }
    }

    /** one flight along the north wall, going up eastwards; the next one starts above it */
    private static void flight(Canvas c, int x, int z, int u, int v, int f, int rise) {
        int step = u - (4 - rise);
        if (v != 0 || step < 1 || step > rise) return;
        c.set(x, f + step, z, RealDecor.get("scala_di_marmo").setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
    }

    /** the opening above the flight below: its last step, the hole and the rail */
    private static void landing(Canvas c, int x, int z, int u, int v, int f) {
        if (v == 0 && u >= 1 && u <= 3) c.set(x, f, z, AIR);
        if (v == 0 && u == 4) c.set(x, f, z, RealDecor.get("scala_di_marmo").setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        if (v == 1 && (u == 2 || u == 3)) c.set(x, f + 1, z, RealDecor.get("ringhiera_scala"));
    }

    // ------------------------------------------------------------------ furniture
    private static final java.util.Map<String, BlockState> OWN = new java.util.concurrent.ConcurrentHashMap<>();
    static BlockState own(String id, Direction front) { return NapoliFurniture.facing(OWN.computeIfAbsent(id, k -> BuiltInRegistries.BLOCK.getValue(Napuli.id(k)).defaultBlockState()), front); }
    private static BlockState turned(String id, Direction front) { return NapoliFurniture.facing(s(id), front); }

    private static void furnish(Canvas c, RealMap map, int id, int x, int y, int z, int u, int v, String[] plan, int seed, int ceiling) {
        char k = plan[v].charAt(u);
        if (k == '.') return;
        // whatever stands against a wall looks into the room
        Direction front = v == 0 ? Direction.SOUTH : v == 5 ? Direction.NORTH : u == 0 ? Direction.EAST : u == 5 ? Direction.WEST : Direction.SOUTH;
        if (k == 'B' || k == 'b' || k == 'G' || k == 'g') {
            int dz = k == 'B' || k == 'g' ? 1 : -1;         // the other half must be in the same room
            if (map.buildingId(x, z + dz) != id || map.wall(x, z + dz) != 0) return;
            var head = k == 'B' || k == 'b' ? Direction.NORTH : Direction.SOUTH;
            c.set(x, y, z, RealDecor.get("letto_" + new String[] {"blu", "rosso", "verde", "sabbia"}[seed % 4]).setValue(BlockStateProperties.HORIZONTAL_FACING, head)
                    .setValue(BlockStateProperties.BED_PART, k == 'B' || k == 'G' ? BedPart.HEAD : BedPart.FOOT));
            return;
        }
        piece(c, k, x, y, z, front, seed + u * 7 + v, ceiling);
    }

    /** one letter of a drawing */
    static void piece(Canvas c, char k, int x, int y, int z, Direction front, int seed, int ceiling) {
        switch (k) {
            case 'X' -> { c.set(x, y, z, RealDecor.get("libreria", front)); if (y + 2 < ceiling) c.set(x, y + 1, z, RealDecor.get("libreria", front)); }
            case 'A' -> { c.set(x, y, z, RealDecor.get("armadio", front)); c.set(x, y + 1, z, RealDecor.get("armadio_alto", front)); }
            case 'D' -> c.set(x, y, z, own("divano", front));
            case 'P' -> c.set(x, y, z, own("poltrona", front));
            case 'T' -> c.set(x, y, z, own("tavolino", front));
            case 'U', 't' -> {
                c.set(x, y, z, RealDecor.get("tavolo"));
                c.set(x, y + 1, z, own("kit_tavola", k == 'U' ? Direction.NORTH : Direction.SOUTH));
            }
            case 'd' -> { c.set(x, y, z, RealDecor.get("banco_scuola", Direction.SOUTH)); if ((x + z & 1) == 0) c.set(x, y + 1, z, own("kit_scrivania", front)); }
            case 'v' -> c.set(x, y, z, own("sedia_imbottita", Direction.SOUTH));
            case '^' -> c.set(x, y, z, own("sedia_imbottita", Direction.NORTH));
            case '<' -> c.set(x, y, z, own("sedia_scrivania", Direction.WEST));
            case 'K' -> { c.set(x, y, z, own("piano_da_lavoro", front)); c.set(x, y + 1, z, own(seed % 2 == 0 ? "microonde" : "utensili_cucina", front)); }
            case 'S' -> c.set(x, y, z, own("lavabo_ceramica", front));
            case 'O' -> { c.set(x, y, z, RealDecor.get("fornelli", front)); c.set(x, y + 2, z, own("cappa", front)); }
            case 'F' -> c.set(x, y, z, own("frigorifero", front));
            case 'M' -> c.set(x, y, z, own(seed % 2 == 0 ? "lavatrice" : "asciugatrice", front));
            case 'V' -> c.set(x, y, z, own("vasca", front));
            case 'W' -> c.set(x, y, z, own("wc", front));
            case 'L' -> { c.set(x, y, z, own("mobile_bagno", front)); c.set(x, y + 1, z, own("specchio", front)); }
            case 'N' -> c.set(x, y, z, own("cesto_biancheria", front));
            case 'E' -> { c.set(x, y, z, RealDecor.get("scrivania", front)); c.set(x, y + 1, z, own("computer_scrivania", front)); }
            case 'l' -> { c.set(x, y, z, RealDecor.get("comodino", front)); c.set(x, y + 1, z, own("lampada_da_tavolo", front)); }
            case 'R' -> c.set(x, y, z, RealDecor.get(new String[] {"tappeto_rosso", "tappeto_blu", "tappeto_lana"}[Math.floorMod(x / 7 + z / 7, 3)]));
            case 'p' -> c.set(x, y, z, RealDecor.get(new String[] {"pianta_in_vaso", "palma_in_vaso", "fiori_in_vaso"}[seed % 3]));
            case 'Q' -> { c.set(x, y, z, RealDecor.get("gradino_altare")); c.set(x, y + 1, z, RealDecor.get("lavagna", front)); }
            case 'Y' -> { c.set(x, y, z, RealDecor.get(seed % 3 == 0 ? "scatolone" : "cassa", front)); if (seed % 3 != 0 && seed % 2 == 0) c.set(x, y + 1, z, RealDecor.get("scatolone", front)); }
            case 'Z' -> { var goods = new String[] {"scaffale_cibo", "scaffale_bottiglie", "scaffale_vestiti", "scaffale_elettronica"}[seed % 4]; c.set(x, y, z, RealDecor.get(goods, front)); if (y + 2 < ceiling) c.set(x, y + 1, z, RealDecor.get(goods, front)); }
            case 'I' -> c.set(x, y, z, RealDecor.get(seed % 2 == 0 ? "busto" : "vaso_antico", front));
            case 'J' -> c.set(x, y, z, RealDecor.get("teca", front));
            default -> { }
        }
    }

    /** pews, a red runner, columns and the altar, which the faithful see from the side of the entrance */
    static void church(Canvas c, RealMap map, RealMap.Building b, int x, int z, int base, int top) {
        for (int y = base + 1; y < top; y++) c.set(x, y, z, AIR);
        if (b.way() < RealMap.ALTAR) { if ((x & 7) == 3 && (z & 7) == 3) for (int y = base + 4; y < top - 1; y += 9) c.set(x, y, z, s("light")); return; }
        var towards = RealNaplesGenerator.dir(b.way() - RealMap.ALTAR);       // from the altar to the entrance
        int dx = x - b.stairX(), dz = z - b.stairZ(), along = dx * towards.getStepX() + dz * towards.getStepZ();
        int a = Math.abs(dx * towards.getStepZ() - dz * towards.getStepX()), inner = map.inner(x, z);
        if (along >= -2 && along <= 2 && a <= 4 && inner > 2) c.set(x, base + 1, z, RealDecor.get("gradino_altare"));
        if (along == 0 && a <= 1) { c.set(x, base + 1, z, RealDecor.get("altare", towards)); c.set(x, base + 2, z, RealDecor.get(a == 0 ? "tabernacolo" : "candelabro", towards)); }
        if (along > 3 && a == 0) c.set(x, base + 1, z, RealDecor.get("tappeto_rosso"));
        if (along > 5 && along < 34 && along % 2 == 0 && a >= 2 && a <= 5 && inner > 3)
            c.set(x, base + 1, z, RealDecor.get("panca_chiesa", towards.getOpposite()));
        if (a == 7 && Math.floorMod(along, 6) == 0 && inner > 4) c.fill(x, base + 1, Math.min(top - 1, base + 9), z, RealGround.COLUMN.defaultBlockState());
        if (a == 4 && Math.floorMod(along, 8) == 4 && top > base + 9) {
            c.set(x, base + 7, z, RealDecor.get("lampadario_chiesa"));
            c.fill(x, base + 8, top - 1, z, s("iron_chain"));
        }
        if ((x & 7) == 3 && (z & 7) == 3 && inner > 2) for (int y = base + 4; y < top - 1; y += 9) c.set(x, y, z, s("light"));
    }
}
