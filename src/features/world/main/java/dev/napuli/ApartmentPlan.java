package dev.napuli;

import dev.napuli.CityLivingHomes.Furniture;
import dev.napuli.CityLivingHomes.Room;
import dev.napuli.CityLivingHomes.UsePoint;
import dev.napuli.RealPlaces.Unit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/** Local coordinates run along the long side of the flat. Depth starts at the back wall
 * of each room and increases towards a continuous three-block hall. */
final class ApartmentPlan {
    record Cell(Room room, char piece, Direction front, boolean light) {}
    private static final Map<Unit,ApartmentPlan> CACHE = new ConcurrentHashMap<>();
    static ApartmentPlan of(Unit unit) { return CACHE.computeIfAbsent(unit, ApartmentPlan::new); }

    private final Unit unit;
    private final boolean across;
    private final Cell[][] cells;
    private final List<UsePoint> fixtures = new ArrayList<>();
    private final List<CityHomeStations.Station> sofa = new ArrayList<>(), chairs = new ArrayList<>();
    private final List<BlockPos> dining = new ArrayList<>();
    private BlockPos bathroomDoor;
    private AABB bath;
    private UsePoint counter, table, kitchenSink;

    private ApartmentPlan(Unit unit) {
        this.unit = unit;
        across = unit.cols()==3;
        cells = new Cell[unit.width()][unit.depth()];
        var door = unit.door().subtract(unit.at(0,0));
        int entrance = across ? door.getX() : door.getZ();
        int side = (across ? door.getZ() : door.getX()) < 6 ? 0 : 1;
        int lounge = Math.clamp(Math.floorDiv(entrance,7),0,2);
        int kitchen = lounge==1 ? (unit.id().hashCode() & 1)*2 : 1;
        for (int bay=0; bay<3; bay++) {
            var day = bay==lounge ? Room.LIVING : bay==kitchen ? Room.KITCHEN : Room.STUDY;
            var night = bay==1 ? Room.BATHROOM : bay==0 ? Room.DOUBLE_BEDROOM : Room.CHILD_BEDROOM;
            room(bay,side,day,entrance-bay*7);
            room(bay,1-side,night,0);
            if (bay<2) for (int d=0; d<5; d++) {
                boolean arch = bay==Math.min(lounge,kitchen) && d>=1 && d<=3;
                put(bay*7+6,side,d,new Cell(null,arch?' ':'#',inward(side),false));
                put(bay*7+6,1-side,d,new Cell(null,'#',inward(1-side),false));
            }
        }
        for (int x=0; x<20; x++) for (int d=5; d<=7; d++)
            put(x,0,d,new Cell(null,'.',inward(0),d==6 && x%7==3));
    }

    private Direction inward(int side) {
        var dir = across ? Direction.SOUTH : Direction.EAST;
        return side==0 ? dir : dir.getOpposite();
    }
    private BlockPos at(int x, int side, int d) {
        int z = side==0 ? d : 12-d;
        return across ? unit.at(x,z) : unit.at(z,x);
    }
    private BlockPos put(int x, int side, int d, Cell cell) {
        var p = at(x,side,d);
        cells[p.getX()-unit.x()][p.getZ()-unit.z()] = cell;
        return p;
    }

    private void room(int bay, int side, Room room, int entry) {
        int start = 7*bay;
        Direction in = inward(side);
        Direction right = across ? Direction.EAST : Direction.SOUTH;
        // Put both the screen and sofa on the side opposite the front door.
        boolean flip = entry < 3;
        String[] rows = switch (room) {
            case LIVING -> flip ? new String[]{"p..hHh","...RRR","...RRR","...DDD"}
                                : new String[]{"hHh..p","RRR...","RRR...","DDD..."};
            case KITCHEN -> new String[]{"FkoOSK","......",".>yt<.","......"};
            case STUDY -> new String[]{"XXe.lX","..c...","......","P....p"};
            case BATHROOM -> new String[]{"uWiSM?","......","......","V....N"};
            case DOUBLE_BEDROOM -> new String[]{"lBBlAa",".bb...","......","p....X"};
            case CHILD_BEDROOM -> new String[]{"lBB.BA",".bb.b.","......","X....p"};
            default -> throw new IllegalArgumentException(room.name());
        };
        if (room==Room.BATHROOM)
            bath = new AABB(at(start,side,0)).minmax(new AABB(at(start+5,side,3))).expandTowards(0,1.5,0);
        for (int d=0; d<=4; d++) for (int x=0; x<6; x++) {
            boolean open = room==Room.LIVING || room==Room.KITCHEN;
            char k = d!=4 ? rows[d].charAt(x) : open ? (x==0 || x==5 ? '#' : ' ')
                    : x==3 ? (room==Room.STUDY ? ' ' : '|') : '#';
            var face = switch (k) {
                case 'D','c','B','b' -> in.getOpposite();
                case '>','t' -> right;
                case '<','y' -> right.getOpposite();
                default -> d==3 ? in.getOpposite() : in;
            };
            var p = put(start+x,side,d,new Cell(room,k,face,d==2 && x==3));
            var stand = p.relative(face);
            if (k=='|' && room==Room.BATHROOM) bathroomDoor=p;
            if (k=='S' && room==Room.KITCHEN) kitchenSink = new UsePoint(room,Furniture.SINK,p,stand);
            if (k=='k') counter = new UsePoint(room,Furniture.DESK,p,stand);
            if (k=='y') {
                table = new UsePoint(room,Furniture.TABLE,p.above(),p.relative(in));
                for (var dir : List.of(in, in.getOpposite())) {
                    dining.add(p.relative(dir));
                    dining.add(p.relative(right).relative(dir));
                }
            }
            if (k=='D') sofa.add(new CityHomeStations.Station(Furniture.SOFA,p,stand,p));
            if (k=='P' || k=='>' || k=='<')
                chairs.add(new CityHomeStations.Station(Furniture.SOFA,p,k=='P'?stand:p.relative(in),p));
            var kind = switch (k) {
                case 'o' -> Furniture.STOVE;
                case 'F' -> Furniture.FRIDGE;
                case 'S' -> room==Room.BATHROOM ? Furniture.SINK : null;
                case 'u' -> Furniture.SHOWER;
                case 'W' -> Furniture.TOILET;
                case 'H' -> Furniture.TV;
                case 'D' -> sofa.size()==2 ? Furniture.SOFA : null;
                case 'a' -> Furniture.WARDROBE;
                case 'e' -> Furniture.DESK;
                case 'M' -> Furniture.WASHER;
                case 'b' -> Furniture.BED;
                default -> null;
            };
            if (kind!=null) {
                var feet = switch (kind) {
                    case BED -> p.relative(in);
                    case DESK -> p.relative(right);
                    case SHOWER -> p;
                    default -> stand;
                };
                fixtures.add(new UsePoint(kind==Furniture.WASHER ? Room.LAUNDRY : room,kind,k=='H'?p.above():p,feet));
            }
        }
    }

    Cell cell(int x,int z) { return cells[x][z]; }
    List<UsePoint> points() { return List.copyOf(fixtures); }
    UsePoint kitchenSink() { return kitchenSink; }
    UsePoint worktop() { return counter; }
    UsePoint table() { return table; }
    Direction screenAxis() { return across ? Direction.EAST : Direction.SOUTH; }
    BlockPos meal(int member) { return dining.get(Math.floorMod(member,4)); }
    BlockPos hall(int member) { return at(3+Math.floorMod(member,14),0,6); }
    AABB bathroom() { return bath; }
    BlockPos bathroomDoor() { return bathroomDoor; }
    List<CityHomeStations.Station> seats(boolean television) {
        var list = new ArrayList<>(sofa);
        if (!television) list.addAll(chairs);
        return List.copyOf(list);
    }
}
