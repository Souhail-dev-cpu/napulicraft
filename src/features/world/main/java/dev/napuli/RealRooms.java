package dev.napuli;

import dev.napuli.CityLivingHomes.Furniture;
import dev.napuli.CityLivingHomes.Room;
import dev.napuli.CityLivingHomes.UsePoint;
import dev.napuli.RealNaplesGenerator.Canvas;
import dev.napuli.RealPlaces.Unit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * The homes and workplaces of the game inside real buildings. A unit is six rooms of the building; what stands in them is drawn
 * here with letters, and the same drawing tells residents where to cook, wash, sleep and work, so the two can never disagree.
 */
final class RealRooms {
    private RealRooms() {}
    private static final int PITCH = 7, ROOM = 6;

    // Letters of RealInteriors, plus the working ones below in piece(). Column 3 and row 2 stay free: the doors open there.
    private static final String[] LIVING = {"XpP.XX", "......", "......", "DDD...", ".RR.P.", "hHh.lA"},
            KITCHEN = {"koF.SO", "......", "......", ".v..q.", "ty..X.", "^p...."},
            BATH = {"uWS.M?", "......", "......", "....R.", "....R.", "VV..LN"},
            BEDROOM = {"BBl.aA", "bb....", "......", "....R.", "......", "Xp..TP"},
            TWINS = {"BBl.AX", "bb....", "......", "....R.", "....R.", "Xp..PX"},
            STUDY = {"XXl.XX", "......", "......", "e<..R.", "....R.", "X...P."};

    private static final String[] OFFICE = {"XE...X", ".^....", "......", ".EE.E.", ".^^.^.", "Xp...X"},
            DESKS = {"XX...X", "......", "......", "E<..P.", "E<..T.", "X...pX"},
            WAIT = {"......", "......", "......", "PPP.PP", "......", "X...pX"},
            DEPOT = {"YY...Y", ".Y....", "......", ".Y..Y.", "YY..Y.", "Y...YY"},
            STORE = {"ZZZ.ZZ", "......", "......", "ZZZ.ZZ", "......", "ZZZ.ZZ"},
            TABLES = {"......", "......", "......", "v...v.", "Ut..Ut", ".^...^"},
            CLASS = {"QQQ.E.", "....^.", "......", "dd..dd", "^^..^^", "X....X"},
            WARD = {"BlB.Bl", "b.b.b.", "......", "g.g..L", "G.G..l", "A....p"},
            WASH = {"VWS.MN", "......", "......", "....R.", "......", "L....N"},
            ROOMS = {"BlB.XE", "b.b..^", "......", "A...R.", "A.R.R.", "Xp..PX"},
            RECORDS = {"XE...X", ".^....", "......", "...a..", "......", "X...pX"};

    /** three rooms by two, the northern row first; the crossing points (3,4) (10,4) (8,7) (10,7) are where people work */
    private static final Map<String, String[][]> WORK = new HashMap<>();
    static {
        WORK.put("forno", new String[][] {{"kqF.Sk", "......", "......", "...m..", "......", "nnn.nn"}, {"ZZZ.ZZ", "......", "......", "......", "......", "nnn.nn"}, DEPOT, TABLES, TABLES, TABLES});
        WORK.put("mercato", new String[][] {{"ZZZ.ZZ", "......", "......", "...k..", "......", "nnn.nn"}, {"ZZZ.ZZ", "......", "......", "......", "......", "nnn.nn"}, DEPOT, STORE, {"......", "......", "......", "ZZZ.ZZ", "......", "ZZZ.ZZ"}, STORE});
        WORK.put("servizi", new String[][] {{"YY..YY", "......", "......", "...a..", "......", "X...YY"}, DESKS, DEPOT, OFFICE, WAIT, DEPOT});
        WORK.put("pubblico", new String[][] {RECORDS, CLASS, CLASS, OFFICE, {"......", "......", "......", "vv..vv", "dd..dd", "QQQ.QQ"}, WASH});
        WORK.put("trasporti", new String[][] {RECORDS, DESKS, DEPOT, OFFICE, WAIT, WASH});
        WORK.put("media", new String[][] {RECORDS, DESKS, DESKS, OFFICE, {"......", "......", "......", "PDD.P.", ".T..R.", "XXX.XX"}, {"I.I.I.", "......", "......", ".J..J.", "......", "I.I.I."}});
        WORK.put("cantiere", new String[][] {{"YYY.YY", "......", "......", "...a..", "......", "YY..YY"}, {"YjY.jY", "......", "......", "jj..jj", "......", "Y...YY"}, DEPOT, DEPOT, WAIT, OFFICE});
        WORK.put("uffici", new String[][] {RECORDS, OFFICE, OFFICE, OFFICE, WAIT, WASH});
        WORK.put("ospedale", new String[][] {{"ZZZ.ZZ", "......", "......", "...a..", "......", "L...NN"}, {"l....l", "......", "......", "...B..", "...b..", "A....p"}, WARD, WARD, {"......", "......", "......", "E<..PP", "......", "X...pX"}, WASH});
        WORK.put("caserma", new String[][] {{"YY..AA", "......", "......", "...a..", "......", "AA..XX"}, OFFICE, ROOMS, OFFICE, WAIT, ROOMS});
        WORK.put("impiego", new String[][] {OFFICE, DESKS, OFFICE, {"PPP.PP", "......", "......", "PPP.PP", "......", "X...pX"}, {"X....X", "......", "......", "nnn.nn", "......", "PPP.PP"}, WASH});
        String[][] bank = {OFFICE, DESKS, {"YYY.YY", "Y....Y", "......", "...$..", "......", "Y...YY"}, WAIT, {"......", "......", "......", "nnn.nn", "......", "PPP.PP"}, OFFICE};
        WORK.put("banca_1", bank);
        WORK.put("banca_2", bank);
    }

    static boolean home(Unit unit) { return !WORK.containsKey(unit.id()); }

    /** the room behind the front door */
    private static int entry(Unit u) {
        int i = Math.clamp(Math.floorDiv(u.door().getX() - u.x(), PITCH), 0, u.cols() - 1), j = Math.clamp(Math.floorDiv(u.door().getZ() - u.z(), PITCH), 0, u.rows() - 1);
        return j * u.cols() + i;
    }
    private static final Map<String, String[][]> HOMES = new ConcurrentHashMap<>();
    /** one enters the living room; the kitchen is next to it and the bathroom is as far as possible */
    private static String[][] plans(Unit u) {
        var work = WORK.get(u.id());
        return work != null ? work : HOMES.computeIfAbsent(u.id() + u.door().asLong(), k -> {
            int entry = entry(u), n = u.cols() * u.rows();
            var order = new ArrayList<Integer>();
            for (int i = 0; i < n; i++) order.add(i);
            order.sort(java.util.Comparator.comparingInt(i -> (Math.abs(i % u.cols() - entry % u.cols()) + Math.abs(i / u.cols() - entry / u.cols())) * 10 + i));
            String[][] kinds = {LIVING, KITCHEN, STUDY, BEDROOM, TWINS, BATH}, plans = new String[n][];
            for (int i = 0; i < n; i++) plans[order.get(i)] = kinds[i];
            return plans;
        });
    }
    private static Room room(String[] plan) {
        return plan == LIVING ? Room.LIVING : plan == KITCHEN ? Room.KITCHEN : plan == BATH ? Room.BATHROOM : plan == BEDROOM ? Room.DOUBLE_BEDROOM : plan == TWINS ? Room.CHILD_BEDROOM : Room.STUDY;
    }

    // ------------------------------------------------------------------ building
    /** @return true when this cell belongs to a unit (or to the walls around it) and is finished here */
    static boolean column(Canvas c, List<Unit> units, int x, int z, int floor, int ceiling, int storey) {
        Unit ring = null;
        for (var unit : units) {
            if (unit.storey() != storey) continue;
            if (unit.door().getX() == x && unit.door().getZ() == z) { door(c, unit, x, z, floor, ceiling); return true; }
            int dx = x - unit.x(), dz = z - unit.z();
            if (dx >= 0 && dz >= 0 && dx < unit.width() && dz < unit.depth()) { inside(c, unit, x, z, dx, dz, floor, ceiling); return true; }
            if (dx >= -1 && dz >= -1 && dx <= unit.width() && dz <= unit.depth()) ring = unit;
        }
        if (ring == null) return false;
        c.fill(x, floor + 1, ceiling - 1, z, RealGround.PARETE);
        return true;
    }

    private static void leaf(Canvas c, int x, int y, int z, net.minecraft.world.level.block.Block wood, Direction facing) {
        var state = wood.defaultBlockState().setValue(DoorBlock.FACING, facing);
        c.set(x, y, z, state.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        c.set(x, y + 1, z, state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static void door(Canvas c, Unit unit, int x, int z, int floor, int ceiling) {
        c.fill(x, floor + 3, ceiling - 1, z, RealGround.PARETE);
        if (home(unit)) leaf(c, x, floor + 1, z, Blocks.DARK_OAK_DOOR, out(unit).getOpposite());
    }
    /** the direction from the rooms to the landing */
    static Direction out(Unit u) {
        var d = u.door();
        return d.getX() < u.x() ? Direction.WEST : d.getX() >= u.x() + u.width() ? Direction.EAST : d.getZ() < u.z() ? Direction.NORTH : Direction.SOUTH;
    }

    private static void inside(Canvas c, Unit unit, int x, int z, int dx, int dz, int floor, int ceiling) {
        int u = dx % PITCH, v = dz % PITCH, i = dx / PITCH, j = dz / PITCH;
        var plans = plans(unit);
        if (u == ROOM || v == ROOM) {
            boolean gap = u == ROOM && v == 2 || v == ROOM && u == 3;
            boolean bath = gap && (plans[j * unit.cols() + i] == BATH || u == ROOM && plans[j * unit.cols() + i + 1] == BATH || v == ROOM && plans[(j + 1) * unit.cols() + i] == BATH);
            for (int y = floor + 1; y < ceiling; y++) if (!gap || y > floor + 2) c.set(x, y, z, RealGround.PARETE);
            if (bath) leaf(c, x, floor + 1, z, Blocks.BIRCH_DOOR, u == ROOM ? Direction.EAST : Direction.SOUTH);
            return;
        }
        var plan = plans[j * unit.cols() + i];
        piece(c, plan, unit, x, floor + 1, z, u, v, ceiling);
        if (u == 3 && v == 2) c.set(x, ceiling - 1, z, RealDecor.get(home(unit) ? "lampadario" : "plafoniera"));
    }

    private static Direction front(String[] plan, int u, int v) {
        char k = plan[v].charAt(u);
        if (k == 'D' || k == 'H' || k == 'h') return k == 'D' ? Direction.SOUTH : Direction.NORTH;
        return v == 0 ? Direction.SOUTH : v == 5 ? Direction.NORTH : u == 0 ? Direction.EAST : u == 5 ? Direction.WEST : Direction.SOUTH;
    }

    private static void piece(Canvas c, String[] plan, Unit unit, int x, int y, int z, int u, int v, int ceiling) {
        char k = plan[v].charAt(u);
        if (k == '.') return;
        var front = front(plan, u, v);
        int seed = Math.floorMod(unit.id().hashCode() + u * 7 + v, 1 << 20);
        switch (k) {
            case 'm' -> c.set(x, y, z, NapoliFurniture.facing(Blocks.SMOKER.defaultBlockState(), front));
            case 'o' -> { c.set(x, y, z, NapoliFurniture.facing(Blocks.SMOKER.defaultBlockState(), front)); c.set(x, y + 2, z, NapoliFurniture.facing(NapoliFurniture.CAPPA.defaultBlockState(), front)); }
            case 'O' -> c.set(x, y, z, NapoliFurniture.facing(Blocks.FURNACE.defaultBlockState(), front));
            case 'q' -> c.set(x, y, z, NapoliFurniture.facing(NapoliKitchen.BLOCKS.get("forno_legna_portatile").defaultBlockState(), front));
            case 'k' -> c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.WORKTOP.defaultBlockState(), front));
            case 'n' -> c.set(x, y, z, RealDecor.get("bancone", front));
            case 'j' -> c.set(x, y, z, RealDecor.get("banco_lavoro", front));
            case 'a' -> c.set(x, y, z, NapoliFurniture.facing(Blocks.BARREL.defaultBlockState(), Direction.UP));
            case '$' -> c.set(x, y, z, NapoliFurniture.facing(Blocks.ENDER_CHEST.defaultBlockState(), Direction.SOUTH));
            case 'M' -> c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.LAVATRICE.defaultBlockState(), front));
            case '?' -> c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.ASCIUGATRICE.defaultBlockState(), front));
            case 'S' -> c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.SINK.defaultBlockState(), front));
            case 'u' -> { c.set(x, y, z, NapoliShower.tray()); c.set(x, y + 1, z, NapoliShower.column()); }
            case 'e' -> { c.set(x, y, z, NapoliFurniture.WORKTOP.defaultBlockState()); c.set(x, y + 1, z, NapoliFurniture.facing(NapoliFurniture.COMPUTER.defaultBlockState(), front)); }
            case 'y' -> { c.set(x, y, z, RealDecor.get("tavolo")); c.set(x, y + 1, z, NapoliFurniture.facing(NapoliFurniture.KIT_TAVOLA.defaultBlockState(), Direction.NORTH)); }
            case 'r' -> c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.SEDIA_IMBOTTITA.defaultBlockState(), Direction.EAST));
            case 'h', 'H' -> { c.set(x, y, z, NapoliFurniture.WORKTOP.defaultBlockState()); c.set(x, y + 1, z, CityBlocks.vanilla("black_concrete").defaultBlockState()); }
            case 'B', 'b', 'G', 'g' -> {
                boolean head = k == 'B' || k == 'G';
                var bed = new String[] {"blu", "rosso", "verde", "sabbia"}[Math.floorMod(unit.id().hashCode() + (plan == TWINS ? 1 : 0), 4)];
                c.set(x, y, z, RealDecor.get("letto_" + bed).setValue(BlockStateProperties.HORIZONTAL_FACING, k == 'B' || k == 'b' ? Direction.NORTH : Direction.SOUTH)
                        .setValue(BlockStateProperties.BED_PART, head ? BedPart.HEAD : BedPart.FOOT));
            }
            default -> RealInteriors.piece(c, k, x, y, z, front, seed, ceiling);
        }
    }

    /** the plates over the front doors; the sign stands in the cell outside, which may be in the next chunk */
    static void signs(Canvas c, List<Unit> units) {
        for (var unit : units) {
            var out = out(unit);
            var at = unit.door().relative(out).above(2);
            var text = label(unit.id());
            if (text == null || !c.has(at.getX(), at.getZ())) continue;
            BlockState state = Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out);
            c.set(at.getX(), at.getY(), at.getZ(), state);
            write(c, at, state, text);
            var bell = unit.door().relative(out).relative(out.getClockWise()).above();
            if (c.has(bell.getX(), bell.getZ()) && c.get(bell.getX(), bell.getY(), bell.getZ()).isAir()) c.set(bell.getX(), bell.getY(), bell.getZ(), Blocks.STONE_BUTTON.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out));
        }
    }
    /** text of a sign in a chunk that is still being made: it has no level yet, so the sign goes in as saved data */
    static void write(Canvas c, BlockPos at, BlockState state, String... lines) {
        var text = SignText.EMPTY.asMutable();
        for (int i = 0; i < Math.min(4, lines.length); i++) text.setLine(i, Component.literal(lines[i]));
        var saved = SignText.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, text.asImmutable()).getOrThrow();
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("id", "minecraft:sign");
        tag.putInt("x", at.getX()); tag.putInt("y", at.getY()); tag.putInt("z", at.getZ());
        tag.put("front_text", saved); tag.put("back_text", saved.copy());
        c.chunk.setBlockEntityNbt(tag);
    }
    private static String[] label(String id) {
        for (var category : CityProfessions.Category.values()) if (category.place.equals(id)) return new String[] {CityProfessions.name(category), "Lavori e servizi"};
        if (id.equals("impiego")) return new String[] {"CENTRO PER", "L'IMPIEGO"};
        if (id.startsWith("banca_")) return new String[] {"BANCA", "Maiusc + clic", "sul caveau"};
        var house = CityLivingHomes.known(id);
        return house == null ? null : house.price() > 0 ? new String[] {house.name(), "€ " + house.price(), "Acquisto / affitto"} : new String[] {house.name(), "n. " + house.civic()};
    }

    // ------------------------------------------------------------------ what people do there
    private interface Found { void at(Room room, String[] plan, char letter, BlockPos block, BlockPos stand); }
    private static void scan(Unit unit, Found found) {
        var plans = plans(unit);
        for (int n = 0; n < plans.length; n++) for (int v = 0; v < ROOM; v++) for (int u = 0; u < ROOM; u++) {
            char k = plans[n][v].charAt(u);
            if (k == '.') continue;
            var block = unit.at(n % unit.cols() * PITCH + u, n / unit.cols() * PITCH + v);
            found.at(room(plans[n]), plans[n], k, block, block.relative(front(plans[n], u, v)));
        }
    }

    static List<UsePoint> points(Unit unit) {
        var points = new ArrayList<UsePoint>();
        scan(unit, (room, plan, k, block, stand) -> {
            var kind = switch (k) {
                case 'o' -> Furniture.STOVE;
                case 'F' -> Furniture.FRIDGE;
                case 'S' -> room == Room.BATHROOM ? Furniture.SINK : null;
                case 'u' -> Furniture.SHOWER;
                case 'W' -> Furniture.TOILET;
                case 'H' -> Furniture.TV;
                case 'a' -> Furniture.WARDROBE;
                case 'e' -> Furniture.DESK;
                case 'M' -> Furniture.WASHER;
                case 'b' -> Furniture.BED;
                default -> null;
            };
            if (kind == Furniture.BED && points.stream().anyMatch(p -> p.furniture() == Furniture.BED && p.room() == room)) return;
            if (k == 'D' && points.stream().noneMatch(p -> p.furniture() == Furniture.SOFA)) { points.add(new UsePoint(room, Furniture.SOFA, block.east(), block.east().south())); return; }
            if (kind == null) return;
            var at = kind == Furniture.TV ? block.above() : block;
            var feet = switch (kind) { case SHOWER -> block; case BED -> block.south(); case DESK -> block.north(); default -> stand; };
            points.add(new UsePoint(kind == Furniture.WASHER ? Room.LAUNDRY : room, kind, at, feet));
        });
        return List.copyOf(points);
    }
    private static UsePoint first(Unit unit, char letter, Furniture kind, int up, Direction side) {
        var result = new UsePoint[1];
        scan(unit, (room, plan, k, block, stand) -> { if (k == letter && result[0] == null) result[0] = new UsePoint(room, kind, block.above(up), side == null ? stand : block.relative(side)); });
        return result[0];
    }
    /** where food is cut */
    static UsePoint worktop(Unit unit) { return first(unit, 'k', Furniture.DESK, 0, null); }
    /** the top of the kitchen table and where one stands at it */
    static UsePoint table(Unit unit) { return first(unit, 'y', Furniture.TABLE, 1, Direction.EAST); }
    /** the sofa and the chairs that have a free cell in front */
    static List<CityHomeStations.Station> seats(Unit unit, boolean television) {
        var seats = new ArrayList<CityHomeStations.Station>();
        scan(unit, (room, plan, k, block, stand) -> {
            if (k == 'D' && room == Room.LIVING) seats.add(new CityHomeStations.Station(Furniture.SOFA, block, block.south(), block));
            else if (!television && k == 'P') seats.add(new CityHomeStations.Station(Furniture.SOFA, block, stand, block));
            else if (!television && k == 'v' && room == Room.KITCHEN) seats.add(new CityHomeStations.Station(Furniture.SOFA, block, block.north(), block));
        });
        return seats;
    }

    static net.minecraft.world.phys.AABB bathroom(Unit unit) {
        var plans = plans(unit);
        for (int n = 0; n < plans.length; n++) if (plans[n] == BATH) {
            var at = unit.at(n % unit.cols() * PITCH, n / unit.cols() * PITCH);
            return new net.minecraft.world.phys.AABB(at.getX(), at.getY(), at.getZ(), at.getX() + ROOM, at.getY() + 2.5, at.getZ() + ROOM);
        }
        throw new IllegalStateException("No bathroom in " + unit.id());
    }
    static List<BlockPos> bathroomDoors(Unit unit) {
        var plans = plans(unit);
        var doors = new ArrayList<BlockPos>();
        for (int n = 0; n < plans.length; n++) if (plans[n] == BATH) {
            int i = n % unit.cols(), j = n / unit.cols();
            if (i > 0) doors.add(unit.at(i * PITCH - 1, j * PITCH + 2));
            if (i < unit.cols() - 1) doors.add(unit.at(i * PITCH + ROOM, j * PITCH + 2));
            if (j > 0) doors.add(unit.at(i * PITCH + 3, j * PITCH - 1));
            if (j < unit.rows() - 1) doors.add(unit.at(i * PITCH + 3, j * PITCH + ROOM));
        }
        return doors;
    }
}
