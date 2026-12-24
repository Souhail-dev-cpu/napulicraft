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

    // Letters: see piece(). The fourth column and the third row are free, because the doors open there, and so is the cell on each side of a door.
    private static final String[] LIVING = {"DD...X", ".T..R.", "......", ".v..R.", "Ut...P", "^^...X"},
            KITCHEN = {"SO...F", "......", "......", ".v....", "Ut...K", "^^...M"},
            BEDROOM = {"lB...A", ".b..R.", "......", "....R.", "E<...X", "Xp...P"},
            TWINS = {"lB...X", ".b..R.", "......", "....R.", ".g...A", "lG...X"},
            BATH = {"VW...L", "....R.", "......", "......", "N....M", "p....M"},
            STUDY = {"XX...X", "......", "......", "....P.", "E<..T.", "Xp...X"},
            OFFICE = {"XE...X", ".^....", "......", "......", "E<...X", "X....p"},
            CLASS = {"QQ...p", "......", "......", ".dd.d.", ".^^.^.", "X....X"},
            WARD = {"lB...L", ".b....", "......", "......", ".g...g", "lG...G"},
            HOTEL = {"lB...A", ".b..R.", "......", "......", "E<...V", "Xp...W"},
            DEPOT = {"YY...Y", ".Y....", "......", ".YY.Y.", "YYY.Y.", "YY...Y"},
            MUSEUM = {"I....I", "......", "......", ".J..J.", "......", "I....I"},
            WAITING = {"PP...P", "......", "......", ".PP.P.", "......", "X....p"},
            STORE = {"ZZ...Z", "......", "......", ".ZZ.Z.", "......", "ZZ...Z"},
            CELLAR = {"Y....p", "......", "......", "......", "......", "X....Y"};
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

    // ------------------------------------------------------------------ doors one can walk through
    /** within three metres behind an outer door, as wide as the door and a step more on each side */
    static boolean behindDoor(RealMap map, int x, int z) {
        int id = map.buildingId(x, z);
        for (int f = 0; f < 4; f++) {
            var d = RealNaplesGenerator.dir(f);
            for (int e = 1; e <= 3; e++) for (int w = -1; w <= 1; w++) {
                int a = x + d.getStepX() * e + d.getStepZ() * w, q = z + d.getStepZ() * e + d.getStepX() * w;
                if (map.wall(a, q) == RealMap.DOOR && map.facing(a, q) == f && map.buildingId(a, q) == id) return true;
            }
        }
        return false;
    }
    private static int originX(RealMap.Building b, int id) { return b.way() == RealMap.STAIR ? b.stairX() : hash(id, 1, 0) % PITCH; }
    private static int originZ(RealMap.Building b, int id) { return b.way() == RealMap.STAIR ? b.stairZ() : hash(id, 2, 0) % PITCH; }
    /** on the lines where the rooms of this building have their doors */
    static boolean doorLine(RealMap.Building b, int id, int x, int z) { return Math.floorMod(x - originX(b, id), PITCH) == 3 || Math.floorMod(z - originZ(b, id), PITCH) == 2; }
    /** ground-floor cells where nothing may stand: behind the outer doors, beside an androne, on the way to somebody's home */
    private static boolean keepFree(RealMap map, RealMap.Building b, int id, int x, int y, int z) {
        if (y != RealNaplesGenerator.SEA + b.base() + 1) return false;
        return Androni.near(x, z) || Androni.way(x, z) || behindDoor(map, x, z);
    }
    /** the cells on both sides of a door, inside the room */
    static boolean besideDoor(int u, int v) { return (v == 0 || v == ROOM - 1) && (u == 2 || u == 4) || (u == 0 || u == ROOM - 1) && (v == 1 || v == 3); }
    /** takes away what an earlier city left standing in front of the doors, on every floor */
    static void clearDoorways(Canvas c) {
        var map = RealMap.get();
        int cx = c.x1 >> 4, cz = c.z1 >> 4;
        for (int x = c.x1; x < c.x1 + 16; x++) for (int z = c.z1; z < c.z1 + 16; z++) {
            var b = map.building(x, z);
            if (b == null || b.kind() != 0 || !b.style().isEmpty() || map.wall(x, z) != 0) continue;
            int id = map.buildingId(x, z), base = RealNaplesGenerator.SEA + b.base(), u = Math.floorMod(x - originX(b, id), PITCH), v = Math.floorMod(z - originZ(b, id), PITCH);
            if (u == ROOM || v == ROOM || b.way() == RealMap.STAIR && x >= b.stairX() && x < b.stairX() + ROOM && z >= b.stairZ() && z < b.stairZ() + ROOM) continue;
            // the foot of a bed whose head stood beside a door goes with it
            boolean side = besideDoor(u, v), foot = v == 1 && (u == 2 || u == 4);
            int top = RealFacades.top(map, b, x, z);
            for (int f = base, storey = 0; f < top - 2; f = storey == 0 ? base + RealNaplesGenerator.groundFloor(b) : f + 4, storey++) {
                boolean ground = storey == 0 && keepFree(map, b, id, x, f + 1, z);
                if (!side && !foot && !ground) continue;
                var at = new net.minecraft.core.BlockPos(x, f + 1, z);
                int here = storey;
                if (RealPlaces.near(at).stream().anyMatch(q -> q.storey() == here && q.contains(at)) || storey == 0 && !Androni.way(x, z) && shop(map, cx, cz, x, z)) continue;
                boolean bed = c.get(x, f + 1, z).hasProperty(BlockStateProperties.BED_PART);
                if (side || ground || bed) for (int h = f + 1; h <= f + 3 && h < top; h++) if (RealDecor.furniture(c.get(x, h, z)) && !c.get(x, h, z).is(RealDecor.get("plafoniera").getBlock()) && !c.get(x, h, z).is(RealDecor.get("lampadario").getBlock())) c.set(x, h, z, AIR);
            }
        }
    }
    private static boolean shop(RealMap map, int cx, int cz, int x, int z) {
        for (int a = -1; a <= 1; a++) for (int e = -1; e <= 1; e++) for (var s : map.shops(cx + a, cz + e)) if (Math.abs(s.x() - x) < 12 && Math.abs(s.z() - z) < 12) return true;
        return false;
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
        if (k == '.' || ceiling - y > 0 && keepFree(map, map.building(x, z), id, x, y, z)) return;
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
