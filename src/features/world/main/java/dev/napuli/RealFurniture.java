package dev.napuli;

import static dev.napuli.RealNaplesGenerator.hash;
import static dev.napuli.RealNaplesGenerator.s;

import dev.napuli.RealNaplesGenerator.Canvas;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Puts signs, stops, lamps, trees, statues and fountains where the real map has them. */
final class RealFurniture {
    private RealFurniture() {}

    /** A tree on the lower side of a hill can overhang the higher carriageway. */
    static void clearance(Canvas c, RealMap map) {
        for (int x=c.x1; x<c.x1+16; x++) for (int z=c.z1; z<c.z1+16; z++) {
            int surface = map.surface(x,z);
            if (surface!=RealMap.ROAD && surface!=RealMap.BASOLI && surface!=RealMap.TRAM
                    && surface!=RealMap.CROSSING && surface!=RealMap.LINE || map.buildingId(x,z)!=0) continue;
            int floor = RealNaplesGenerator.SEA + map.ground(x,z);
            for (int up=1; up<=3; up++)
                if (c.get(x,floor+up,z).is(net.minecraft.tags.BlockTags.LEAVES)) c.set(x,floor+up,z,s("air"));
        }
    }

    static void place(Canvas c, RealMap map, RealMap.Item item) {
        int x = item.x(), z = item.z(), y = RealNaplesGenerator.SEA + map.ground(x, z) + 1, f = item.facing();
        switch (item.kind()) {
            case "albero" -> tree(c, map, x, y, z, item.text(), 0);
            case "chioma" -> tree(c, map, x, y, z, "", f);
            case "statua" -> statue(c, x, y, z, f);
            case "statua_equestre" -> horseman(c, x, y, z);
            case "fontana" -> fountain(c, x, y, z);
            default -> { if (c.has(x, z)) piece(c, item, x, y, z, f); }
        }
    }

    private static void piece(Canvas c, RealMap.Item item, int x, int y, int z, int f) {
        String kind = item.kind();
        // pieces stand on the paving itself, not on the half step of a slope
        switch (kind) {
            case "lampione" -> { c.fill(x, y, y + 2, z, StreetFurniture.state("palo_lampione", f)); c.set(x, y + 3, z, StreetFurniture.state("lampione", f)); }
            case "semaforo", "croce_farmacia" -> { c.fill(x, y, y + 1, z, StreetFurniture.state("palo_segnale", f)); c.set(x, y + 2, z, StreetFurniture.state(kind, f)); }
            case "palina", "pensilina", "insegna_metro" -> {
                c.set(x, y, z, s("air"));
                named(c, kind, x, y + 1, z, f, item.text());
            }
            case "targa_via" -> {
                if (c.get(x, y + 3, z).isAir()) named(c, kind, x, y + 3, z, f, item.text());
                else if (c.get(x, y + 2, z).isAir()) named(c, kind, x, y + 2, z, f, item.text());
            }
            default -> {
                if (kind.startsWith("segnale_")) { c.fill(x, y, y + 1, z, StreetFurniture.state("palo_segnale", f)); c.set(x, y + 2, z, StreetFurniture.state(kind, f)); }
                else c.set(x, y, z, StreetFurniture.state(kind, f));
            }
        }
    }

    static void named(Canvas c, String kind, int x, int y, int z, int f, String text) {
        if (!c.has(x, z)) return;
        var state = StreetFurniture.state(kind, f);
        c.set(x, y, z, state);
        c.chunk.setBlockEntity(new StreetFurniture.Name(new BlockPos(x, y, z), state).with(text));
    }

    /** umbrella pines, holm oaks, palms by the sea; the height is the one the laser measured, when it saw the tree */
    private static void tree(Canvas c, RealMap map, int x, int y, int z, String genus, int tall) {
        if (RealGrounds.access(x, z) >= 0) return;
        boolean palm = genus.matches("(?i).*(phoenix|washingtonia|palm|trachycarpus|chamaerops).*") || genus.isEmpty() && z > 560 && map.ground(x, z) <= 6 && hash(x, 4, z) % 2 == 0;
        int h = 4 + hash(x, 1, z) % 2;
        if (!palm && (tall >= 11 && hash(x, 2, z) % 5 < 2 || genus.matches("(?i).*pinus.*"))) { pine(c, x, y, z, tall == 0 ? 11 : Math.min(tall, 24)); return; }
        if (tall > 0) h = Math.max(palm ? 1 : 2, tall - 4);
        if (h > 7) { crown(c, x, y, z, h); return; }
        if (palm) {
            h += 4;
            c.fill(x, y, y + h, z, s("jungle_log"));
            var leaf = s("jungle_leaves").setValue(BlockStateProperties.PERSISTENT, true);
            palmLeaf(c, x, y + h + 1, z, leaf);
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}})
                for (int i = 1; i <= (d[0] != 0 && d[1] != 0 ? 2 : 3); i++)
                    palmLeaf(c, x + d[0] * i, y + h + (i <= 2 ? 1 : 0), z + d[1] * i, leaf);
            return;
        }
        var leaf = s("dark_oak_leaves").setValue(BlockStateProperties.PERSISTENT, true);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = 0; dy <= 4; dy++) {
            double d = (dx * dx + dz * dz) / 9.5 + (dy - 2) * (dy - 2) / 5.5;
            if (d <= 1 && !(d > .75 && hash(x + dx, dy, z + dz) % 3 == 0) && c.has(x + dx, z + dz) && c.get(x + dx, y + h - 1 + dy, z + dz).isAir()) c.set(x + dx, y + h - 1 + dy, z + dz, leaf);
        }
        c.fill(x, y, y + h, z, s("oak_log"));
    }

    private static void palmLeaf(Canvas c, int x, int y, int z, net.minecraft.world.level.block.state.BlockState leaf) {
        if (c.has(x, z) && c.get(x, y, z).isAir()) c.set(x, y, z, leaf);
    }

    /** the pine of every postcard of Naples: a bare trunk and a flat crown */
    private static void pine(Canvas c, int x, int y, int z, int tall) {
        int r = Math.min(6, 3 + tall / 5);
        var leaf = s("spruce_leaves").setValue(BlockStateProperties.PERSISTENT, true);
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            double d = Math.hypot(dx, dz) / (r + .3);
            if (d > 1 || !c.has(x + dx, z + dz)) continue;
            int up = d < .45 ? 2 : d < .8 ? 1 : 0;
            for (int dy = d < .6 ? -1 : 0; dy <= up; dy++) if (c.get(x + dx, y + tall - 2 + dy, z + dz).isAir()) c.set(x + dx, y + tall - 2 + dy, z + dz, leaf);
        }
        c.fill(x, y, y + tall - 2, z, s("stripped_spruce_log"));
    }

    /** a tall holm oak: the crown fills the upper two thirds */
    private static void crown(Canvas c, int x, int y, int z, int h) {
        int tall = h + 4;
        double r = Math.min(5, 2.2 + tall / 7.0), mid = tall * .62, half = tall * .4;
        var leaf = s("dark_oak_leaves").setValue(BlockStateProperties.PERSISTENT, true);
        int n = (int) Math.ceil(r);
        for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) if (c.has(x + dx, z + dz)) for (int dy = (int) (mid - half); dy <= tall; dy++) {
            double d = (dx * dx + dz * dz) / (r * r) + (dy - mid) * (dy - mid) / (half * half);
            if (d <= 1 && !(d > .7 && hash(x + dx, dy, z + dz) % 3 == 0) && c.get(x + dx, y + dy, z + dz).isAir()) c.set(x + dx, y + dy, z + dz, leaf);
        }
        c.fill(x, y, y + (int) mid, z, s("oak_log"));
    }

    private static void statue(Canvas c, int x, int y, int z, int f) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) c.set(x + dx, y, z + dz, s("polished_andesite"));
        c.fill(x, y + 1, y + 1, z, s("smooth_quartz"));
        c.set(x, y + 2, z, s("smooth_quartz"));
        c.set(x, y + 4, z, StreetFurniture.state("statua", f));
    }

    /** Canova's bronze horsemen in front of the basilica: walking towards the Palazzo Reale on a tall marble base */
    private static void horseman(Canvas c, int x, int y, int z) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -2; dz <= 2; dz++) {
            c.set(x + dx, y, z + dz, s("polished_andesite"));
            if (Math.abs(dx) > 2 || Math.abs(dz) > 1) continue;
            c.fill(x + dx, y + 1, y + 4, z + dz, s("smooth_quartz"));
            c.set(x + dx, y + 5, z + dz, s("smooth_stone"));
        }
        named(c, "statua_equestre", x, y + 6, z, 1, "");
    }

    private static void fountain(Canvas c, int x, int y, int z) {
        for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 5.4) continue;
            c.set(x + dx, y, z + dz, d > 4.3 ? s("smooth_quartz") : s("water"));
            c.set(x + dx, y - 1, z + dz, s("polished_diorite"));
        }
        c.fill(x, y, y + 3, z, s("quartz_pillar"));
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx != 0 || dz != 0) c.set(x + dx, y + 3, z + dz, s("smooth_quartz_slab"));
        c.set(x, y + 4, z, s("chiseled_quartz_block"));
    }
}
