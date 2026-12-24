package dev.napuli;

import static dev.napuli.RealInteriors.AIR;
import static dev.napuli.RealInteriors.own;
import static dev.napuli.RealNaplesGenerator.SEA;
import static dev.napuli.RealNaplesGenerator.s;

import dev.napuli.RealNaplesGenerator.Canvas;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The shops OpenStreetMap knows, on their real façade: window, door, sign with the real name, and a furnished room of 5 x 5 metres. */
final class RealShops {
    private RealShops() {}

    /** the floor, then the room from the window (first row) to the back wall */
    private record Look(BlockState floor, String... plan) {}
    private static final Map<String, Look> LOOKS = Map.ofEntries(
            Map.entry("bar", new Look(RealGround.SCACCHI, "t...t", "c...c", ".....", "nCnn.", "hh.hh")),
            Map.entry("pizzeria", new Look(RealGround.COTTO, "t...t", "c...c", ".....", "nVnn.", "F..hh")),
            Map.entry("ristorante", new Look(RealGround.COTTO, "t...t", "c...c", "t...t", "c...c", "nnn.h")),
            Map.entry("friggitoria", new Look(RealGround.GRES, "....t", "....c", "nGnn.", ".....", "hFh.h")),
            Map.entry("alimentari", new Look(RealGround.GRANIGLIA, "h...h", "h...h", ".....", "gknn.", "hh.hh")),
            Map.entry("farmacia", new Look(RealGround.GRES, "h...h", "h...h", ".....", "nkng.", "hh.hh")),
            Map.entry("ufficio", new Look(RealGround.GRES, "P...P", ".....", ".....", "e.k.e", "hh.hh")),
            Map.entry("abbigliamento", new Look(RealGround.PARQUET, "h...h", "h...h", ".....", "h.kn.", "hh.hM")),
            Map.entry("tabacchi", new Look(RealGround.PARQUET_DARK, "h...h", ".....", "nkgn.", ".....", "hh.hh")),
            Map.entry("barbiere", new Look(RealGround.SCACCHI, "P...P", ".....", "Ms.sM", ".....", "nk..h")),
            Map.entry("elettronica", new Look(RealGround.GRES, "g...g", "h...h", ".....", "nkng.", "hh.hh")),
            Map.entry("libreria", new Look(RealGround.PARQUET, "h...h", "h...h", ".....", "nkn.h", "hh.hh")),
            Map.entry("officina", new Look(RealGround.CEMENTO, "h...h", ".....", "...a.", ".....", "hah.h")),
            Map.entry("fiori", new Look(RealGround.COTTO, "h...h", "h...h", ".....", "nkn.h", "hh.hh")),
            Map.entry("bottega", new Look(RealGround.CEMENTINE, "h...h", ".....", "...a.", "nkn..", "hh.hh")));

    static int ceiling(RealMap.Building b) {
        int first = RealNaplesGenerator.groundFloor(b);
        return SEA + b.base() + (first < b.height() - 3 ? first : b.height());
    }

    // Two clear blocks suffice under a low ceiling. On the uphill side the
    // threshold may need to be one step down from the pavement.
    static int floor(int street, int ceiling) { return ceiling == street + 2 ? street - 1 : street; }

    static void place(Canvas c, RealMap map, RealMap.Item shop) {
        var look = LOOKS.getOrDefault(shop.kind(), LOOKS.get("bottega"));
        var front = RealNaplesGenerator.dir(shop.facing());
        int nx = front.getStepX(), nz = front.getStepZ(), sx = -nz, sz = nx, fx = shop.x() - nx, fz = shop.z() - nz;
        if (fx < c.x1 - 14 || fz < c.z1 - 14 || fx > c.x1 + 30 || fz > c.z1 + 30) return;
        int id = map.buildingId(fx, fz);
        var b = map.byId(id);
        if (b == null) return;
        int pavement = SEA + map.ground(shop.x(), shop.z()), ceiling = ceiling(b);
        int street = floor(pavement, ceiling);
        if (ceiling < street + 3) return;
        if (street < pavement && c.has(shop.x(), shop.z()) && RealGround.pavingStep(c.get(shop.x(), pavement + 1, shop.z())))
            c.set(shop.x(), pavement + 1, shop.z(), AIR);
        int depth = ceiling == street + 3 ? 5 : depth(map, shop, id, b, fx, fz, nx, nz, street);
        int near = 9;
        for (int a = -3; a <= 3; a++) {
            int start = start(map, id, fx + sx * a, fz + sz * a, nx, nz);
            if (start > 8) continue;
            if (Math.abs(a) <= 2) {
                near = Math.min(near, start);
                window(c, look, fx + sx * a - nx * start, fz + sz * a - nz * start, a, street, ceiling);
            }
            for (int e = 1; e <= depth + 1; e++) {
                int x = fx + sx * a - nx * (start + e), z = fz + sz * a - nz * (start + e);
                if (map.buildingId(x, z) != id || map.wall(x, z) != 0) break;
                // Do not rebuild over a shared stairwell or the passage to the flats.
                if (b.way() == RealMap.STAIR && x >= b.stairX() && x < b.stairX() + 6
                        && z >= b.stairZ() && z < b.stairZ() + 6) break;
                if (b.ladder() && x == b.stairX() && z == b.stairZ()) break;
                if (!c.has(x, z) || map.hall(x, z)) continue;
                boolean wall = Math.abs(a) == 3 || e == depth + 1, way = a == 1 && e == depth + 1 || Androni.way(x, z);      // the back door behind the counter, and where people go home
                c.set(x, street, z, look.floor);
                for (int y = street + 1; y < ceiling; y++) c.set(x, y, z, wall && !(way && y < street + 3) ? RealGround.PARETE : AIR);
                if (wall) continue;
                boolean table = !Androni.way(x, z);                      // no table in front of somebody's way home
                if (a == 0 && (e == 3 || e == 7)) c.set(x, ceiling - 1, z, RealDecor.get("plafoniera", front));
                char fixture = fixture(shop.kind(), look, depth, e, a);
                if (table) fitting(c, shop.kind(), look, fixture, x, street + 1, z, front, a, RealNaplesGenerator.hash(x, 5, z), ceiling);
            }
        }
        // the name hangs in front of the part of the wall that stands out most
        int tx = fx - nx * (near - 1), tz = fz - nz * (near - 1);
        if (near < 9 && c.has(tx, tz)) {
            var state = StreetFurniture.state("insegna_negozio", shop.facing());
            // Keep two full blocks clear even on a raised pavement or a sloping frontage.
            int signY = Math.max(pavement + 3, SEA + map.ground(tx,tz) + 3
                    + (RealNaplesGenerator.halfStep(map,tx,tz,map.surface(tx,tz)) ? 1 : 0));
            c.set(tx, signY, tz, state);
            c.chunk.setBlockEntity(new StreetFurniture.Name(new BlockPos(tx, signY, tz), state).with(ShopHours.name(shop)));
        }
    }

    // Keep the original customer area and counter coordinates. Extend through the
    // rear of the premises only where a full bay and its enclosing walls fit.
    static int depth(RealMap map, RealMap.Item shop, int id, RealMap.Building b,
                     int fx, int fz, int nx, int nz, int street) {
        if (Math.abs(street - SEA - b.base()) > 1) return 5;
        int target = switch (shop.kind()) {
            case "bar", "ristorante", "pizzeria", "abbigliamento", "alimentari" -> 10;
            default -> 8;
        };
        int depth = 5;
        outer: for (int e = 6; e <= target + 1; e++) {
            for (int a = -3; a <= 3; a++) {
                int x = fx - nz * a, z = fz + nx * a;
                int offset = start(map, id, x, z, nx, nz);
                if (offset > 3) break outer;
                x -= nx * (offset + e);
                z -= nz * (offset + e);
                if (map.buildingId(x,z) != id || map.wall(x,z) != 0 || map.hall(x,z)) break outer;
                if (b.way() == RealMap.STAIR && x >= b.stairX()-1 && x <= b.stairX()+6
                        && z >= b.stairZ()-1 && z <= b.stairZ()+6) break outer;
                if (b.ladder() && Math.abs(x-b.stairX()) + Math.abs(z-b.stairZ()) <= 2) break outer;
                var cell = new BlockPos(x,street+1,z);
                for (var unit : RealPlaces.near(cell)) if (unit.contains(cell)) break outer;
                for (int dx=-1; dx<=1; dx++) for (int dz=-1; dz<=1; dz++)
                    for (var other : map.shops((x>>4)+dx,(z>>4)+dz))
                        if (!other.equals(shop) && Math.abs(other.x()-x)<=7 && Math.abs(other.z()-z)<=7) break outer;
            }
            depth = e - 1;
        }
        return depth >= 8 ? depth : 5;
    }

    private static char fixture(String kind, Look look, int depth, int row, int a) {
        if (depth == 5 || row <= 5 && !(a == 1 && row == 5))
            return look.plan[row-1].charAt(a+2);
        // Keep the right-hand aisle clear all the way to the back door.
        if (a == 1) return '.';
        if (Math.abs(a) < 2) return '.';
        return switch (kind) {
            case "ristorante", "pizzeria", "bar" -> row % 3 == 1 ? 't' : 'c';
            case "abbigliamento", "barbiere" -> row == depth ? 'M' : row % 3 == 0 ? 'P' : 'h';
            case "ufficio", "libreria" -> row == depth ? 'e' : row % 2 == 0 ? 'h' : 'P';
            default -> row == depth ? 'n' : 'h';
        };
    }

    /** depth of the real, possibly slanted, wall at this point of the front */
    private static int start(RealMap map, int id, int x, int z, int nx, int nz) {
        for (int d = -4; d <= 4; d++) if (map.buildingId(x - nx * d, z - nz * d) == id) return d;
        return 9;
    }

    private static void window(Canvas c, Look look, int x, int z, int a, int street, int ceiling) {
        c.set(x, street, z, RealGround.MARMO);
        c.fill(x, street + 1, street + (a == 0 ? 3 : 2), z, a == 0 ? RealFacadeBlock.WAY : RealFacadeBlock.WINDOW);
    }

    private static void fitting(Canvas c, String kind, Look look, char k, int x, int y, int z, Direction front, int a, int seed, int ceiling) {
        // a grows towards the clockwise side; shelves on the side walls look at the aisle
        var aisle = a < 0 ? front.getClockWise() : front.getCounterClockWise();
        switch (k) {
            case 'n' -> c.set(x, y, z, RealDecor.get("bancone", front));
            case 'k' -> { c.set(x, y, z, RealDecor.get("bancone", front)); c.set(x, y + 1, z, own("kit_scrivania", front.getOpposite())); }
            case 'C' -> c.set(x, y, z, own("banca_caffe", front));
            case 'V' -> c.set(x, y, z, own("tavolo_pizzaiolo", front));
            case 'G' -> c.set(x, y, z, own("banca_frittura", front));
            case 'F' -> { if (kind.equals("pizzeria")) c.set(x, y, z, own("forno_legna_portatile", front)); else RealInteriors.piece(c, 'O', x, y, z, front, seed, ceiling); }
            case 'g' -> c.set(x, y, z, RealDecor.get(kind.equals("elettronica") ? "teca" : "bancone_vetrina", front));
            case 't' -> RealInteriors.piece(c, 't', x, y, z, front, seed, ceiling);
            case 'c' -> c.set(x, y, z, own("sedia_imbottita", front));
            case 's' -> c.set(x, y, z, RealDecor.get("poltrona_barbiere", aisle.getOpposite()));
            case 'M' -> { c.set(x, y, z, own("mobile_bagno", aisle)); c.set(x, y + 1, z, own("specchio", aisle)); }
            case 'P' -> c.set(x, y, z, own("poltrona", aisle));
            case 'e' -> RealInteriors.piece(c, 'E', x, y, z, front.getOpposite(), seed, ceiling);
            case 'a' -> c.set(x, y, z, RealDecor.get(kind.equals("officina") && seed % 2 == 0 ? "ponte_officina" : "banco_lavoro", front));
            case 'h' -> {
                var to = Math.abs(a) < 2 ? front : aisle;
                var goods = goods(kind, seed);
                c.set(x, y, z, RealDecor.get(goods, to));
                if (goods.startsWith("scaffale") && !goods.equals("scaffale_frutta") && !goods.equals("scaffale_fiori") || goods.equals("libreria")) c.set(x, y + 1, z, RealDecor.get(goods, to));
            }
            default -> { }
        }
    }

    static String goods(String kind, int seed) {
        String[] list = switch (kind) {
            case "alimentari" -> new String[] {"scaffale_cibo", "scaffale_frutta", "scaffale_bottiglie", "scaffale_cibo"};
            case "bar", "ristorante", "pizzeria", "friggitoria" -> new String[] {"scaffale_bottiglie"};
            case "farmacia" -> new String[] {"scaffale_farmacia"};
            case "abbigliamento" -> new String[] {"appendiabiti_negozio", "scaffale_vestiti"};
            case "elettronica" -> new String[] {"scaffale_elettronica"};
            case "officina" -> new String[] {"scaffale_attrezzi"};
            case "fiori" -> new String[] {"scaffale_fiori", "palma_in_vaso", "scaffale_fiori"};
            case "bottega" -> new String[] {"scaffale_ceramiche", "scaffale_attrezzi"};
            case "tabacchi" -> new String[] {"libreria", "scaffale_farmacia"};
            default -> new String[] {"libreria"};
        };
        return list[Math.floorMod(seed, list.length)];
    }
}
