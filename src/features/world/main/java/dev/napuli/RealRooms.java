package dev.napuli;

import dev.napuli.CityLivingHomes.Room;
import dev.napuli.CityLivingHomes.UsePoint;
import dev.napuli.RealNaplesGenerator.Canvas;
import dev.napuli.RealPlaces.Unit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    static void leaf(Canvas c, int x, int y, int z, net.minecraft.world.level.block.Block wood, Direction facing) {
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
        if (home(unit)) {
            var cell = ApartmentPlan.of(unit).cell(dx,dz);
            char k = cell.piece();
            if (cell.room()!=null) {
                if (cell.room()==Room.BATHROOM) c.set(x,floor,z,RealGround.GRES);
                if (cell.room()==Room.KITCHEN) c.set(x,floor,z,RealGround.CEMENTINE);
            }
            if (k=='#' || k=='|' || k==' ') {
                c.fill(x,floor+(k=='#'?1:3),ceiling-1,z,RealGround.PARETE);
                if (k=='|') leaf(c,x,floor+1,z,cell.room()==Room.BATHROOM ? Blocks.BIRCH_DOOR : Blocks.OAK_DOOR,cell.front().getOpposite());
            } else piece(c,k,cell.front(),unit,x,floor+1,z,dx,dz,ceiling,cell.room()==Room.CHILD_BEDROOM);
            if (cell.room()==Room.KITCHEN && "FkSK".indexOf(k)>=0 && floor+3<ceiling)
                c.set(x,floor+3,z,RealDecor.get("armadio_alto",cell.front()));
            if (cell.room()==Room.BATHROOM && k=='S')
                c.set(x,floor+2,z,NapoliFurniture.facing(NapoliFurniture.SPECCHIO.defaultBlockState(),cell.front()));
            if (cell.light()) c.set(x,ceiling-1,z,RealDecor.get("lampadario"));
            return;
        }
        if (u == ROOM || v == ROOM) {
            boolean gap = u == ROOM && v == 2 || v == ROOM && u == 3;
            c.fill(x,floor+(gap?3:1),ceiling-1,z,RealGround.PARETE);
            return;
        }
        var plan = WORK.get(unit.id())[j * unit.cols() + i];
        piece(c,plan[v].charAt(u),front(plan,u,v),unit,x,floor+1,z,u,v,ceiling,false);
        if (u == 3 && v == 2) c.set(x, ceiling - 1, z, RealDecor.get("plafoniera"));
    }

    private static Direction front(String[] plan, int u, int v) {
        char k = plan[v].charAt(u);
        if (k == 'D' || k == 'H' || k == 'h') return k == 'D' ? Direction.SOUTH : Direction.NORTH;
        return v == 0 ? Direction.SOUTH : v == 5 ? Direction.NORTH : u == 0 ? Direction.EAST : u == 5 ? Direction.WEST : Direction.SOUTH;
    }

    private static void piece(Canvas c,char k,Direction front,Unit unit,int x,int y,int z,int u,int v,int ceiling,boolean children) {
        if (k == '.') return;
        int seed = Math.floorMod(unit.id().hashCode() + u * 7 + v, 1 << 20);
        switch (k) {
            case 'm' -> c.set(x, y, z, NapoliFurniture.facing(Blocks.SMOKER.defaultBlockState(), front));
            case 'o' -> { c.set(x, y, z, NapoliFurniture.facing(Blocks.SMOKER.defaultBlockState(), front)); c.set(x, y + 2, z, NapoliFurniture.facing(NapoliFurniture.CAPPA.defaultBlockState(), front)); }
            case 'O' -> c.set(x, y, z, NapoliFurniture.facing(Blocks.FURNACE.defaultBlockState(), front));
            case 'q' -> c.set(x, y, z, NapoliFurniture.facing(NapoliKitchen.BLOCKS.get("forno_legna_portatile").defaultBlockState(), front));
            case 'k' -> c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.WORKTOP.defaultBlockState(), front));
            case 'n' -> c.set(x, y, z, RealDecor.get("bancone", front));
            case 'j' -> c.set(x, y, z, RealDecor.get("banco_lavoro", front));
            case 'a' -> c.set(x, y, z, NapoliFurniture.facing(Blocks.BARREL.defaultBlockState(), home(unit) ? front : Direction.UP));
            case 'i' -> c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.BIDET.defaultBlockState(), front));
            case 'R' -> {
                if (home(unit)) c.set(x, y, z, CityBlocks.vanilla((unit.id().hashCode() & 1)==0 ? "blue_carpet" : "cyan_carpet").defaultBlockState());
                else RealInteriors.piece(c,k,x,y,z,front,seed,ceiling);
            }
            case '$' -> c.set(x, y, z, NapoliFurniture.facing(Blocks.ENDER_CHEST.defaultBlockState(), Direction.SOUTH));
            case 'M' -> c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.LAVATRICE.defaultBlockState(), front));
            case '?' -> c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.ASCIUGATRICE.defaultBlockState(), front));
            case 'S' -> c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.SINK.defaultBlockState(), front));
            case 'u' -> { c.set(x, y, z, NapoliShower.tray()); c.set(x, y + 1, z, NapoliShower.column()); }
            case 'e' -> { c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.WORKTOP.defaultBlockState(), front)); c.set(x, y + 1, z, NapoliFurniture.facing(NapoliFurniture.COMPUTER.defaultBlockState(), front)); }
            case 'y','t' -> {
                c.set(x, y, z, RealDecor.get("tavolo"));
                c.set(x, y + 1, z, NapoliFurniture.facing(NapoliFurniture.KIT_TAVOLA.defaultBlockState(), home(unit) ? front : Direction.SOUTH));
            }
            case '>', '<', 'c' -> {
                if (home(unit)) c.set(x,y,z,NapoliFurniture.facing((k=='c'?NapoliFurniture.SEDIA_SCRIVANIA:NapoliFurniture.SEDIA_IMBOTTITA).defaultBlockState(),front));
                else RealInteriors.piece(c,k,x,y,z,front,seed,ceiling);
            }
            case 'h', 'H' -> { c.set(x, y, z, NapoliFurniture.facing(NapoliFurniture.WORKTOP.defaultBlockState(), front)); c.set(x, y + 1, z, CityBlocks.vanilla("black_concrete").defaultBlockState()); }
            case 'B', 'b', 'G', 'g' -> {
                boolean head = k == 'B' || k == 'G';
                var bed = new String[] {"blu", "rosso", "verde", "sabbia"}[Math.floorMod(unit.id().hashCode() + (children ? 1 : 0), 4)];
                c.set(x, y, z, RealDecor.get("letto_" + bed).setValue(BlockStateProperties.HORIZONTAL_FACING, home(unit) ? front : k == 'B' || k == 'b' ? Direction.NORTH : Direction.SOUTH)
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
    static List<UsePoint> points(Unit unit) {
        if (home(unit)) return ApartmentPlan.of(unit).points();
        var result = new java.util.ArrayList<UsePoint>();
        var plans = WORK.get(unit.id());
        for (int n=0; n<plans.length; n++) for (int v=0; v<ROOM; v++) for (int u=0; u<ROOM; u++) {
            var k=plans[n][v].charAt(u);
            var kind = switch (k) {
                case 'F' -> CityLivingHomes.Furniture.FRIDGE;
                case 'W' -> CityLivingHomes.Furniture.TOILET;
                case 'M' -> CityLivingHomes.Furniture.WASHER;
                case 'b' -> CityLivingHomes.Furniture.BED;
                case 'a' -> CityLivingHomes.Furniture.WARDROBE;
                default -> null;
            };
            if (kind==null) continue;
            var at=unit.at(n%unit.cols()*PITCH+u,n/unit.cols()*PITCH+v);
            result.add(new UsePoint(k=='M'?Room.LAUNDRY:Room.STUDY,kind,at,at.relative(k=='b'?Direction.SOUTH:front(plans[n],u,v))));
        }
        return List.copyOf(result);
    }
    static UsePoint worktop(Unit unit) { return ApartmentPlan.of(unit).worktop(); }
    static UsePoint table(Unit unit) { return ApartmentPlan.of(unit).table(); }
    static List<CityHomeStations.Station> seats(Unit unit, boolean television) { return ApartmentPlan.of(unit).seats(television); }
    static net.minecraft.world.phys.AABB bathroom(Unit unit) { return ApartmentPlan.of(unit).bathroom(); }
    static List<BlockPos> bathroomDoors(Unit unit) { return List.of(ApartmentPlan.of(unit).bathroomDoor()); }
}
