package dev.napuli;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DoorBlock;

/** Visits every home, workplace, shop, stop and spot of the table of places: can one get in, and use what is in there? */
final class RealPlacesTest {
    private record Visit(String name, BlockPos at, Runnable check) {}
    private static List<Visit> visits;
    private static int next, wrong;
    private static ServerLevel city;
    private RealPlacesTest() {}

    static boolean step(ServerLevel level) {
        if (visits == null) { city = level; visits = list(); Napuli.LOGGER.info("[REALTEST] {} places to visit", visits.size()); }
        if (next >= visits.size()) {
            if (wrong > 0) throw new IllegalStateException(wrong + " places cannot be used");
            return true;
        }
        var v = visits.get(next++);
        if (next % 25 == 0) Napuli.LOGGER.info("[REALTEST] Visit {} of {} ({})",next,visits.size(),v.name);
        for (int x = (v.at.getX() >> 4) - 2; x <= (v.at.getX() >> 4) + 2; x++) for (int z = (v.at.getZ() >> 4) - 2; z <= (v.at.getZ() >> 4) + 2; z++) level.getChunk(x, z);
        for (var u : RealPlaces.units()) if (u.id().equals(v.name)) level.getChunkAt(u.street());
        try { v.check.run(); } catch (RuntimeException e) { wrong(v.name, e.toString()); }
        return false;
    }
    private static void wrong(String name, String what) { wrong++; Napuli.LOGGER.info("[REALTEST] WRONG {}: {}", name, what); }
    private static void stand(String name, String what, BlockPos at) { if (!CityAccessibility.walkable(city, at)) wrong(name, what + " " + at.toShortString() + " is " + city.getBlockState(at).getBlock() + " / " + city.getBlockState(at.above()).getBlock() + " on " + city.getBlockState(at.below()).getBlock()); }

    private static List<Visit> list() {
        var all = new ArrayList<Visit>();
        RealNaples.STOPS.forEach((name, stop) -> all.add(new Visit(name, RealNaples.arrival(stop), () -> {
            var at = RealNaples.landing(city,stop);
            if (at == null) wrong(name,"no safe arrival");
            else stand(name,"arrival",at);
        })));
        for (var u : RealPlaces.units()) all.add(new Visit(u.id(), u.at(u.width() / 2, u.depth() / 2), () -> {
            var out = RealRooms.out(u);
            if (RealRooms.home(u) && !(city.getBlockState(u.door()).getBlock() instanceof DoorBlock)) wrong(u.id(), "no front door but " + city.getBlockState(u.door()).getBlock());
            var landing = u.door().relative(out); var inside = u.door().relative(out.getOpposite());
            stand(u.id(), "landing", landing); stand(u.id(), "street", u.street()); stand(u.id(), "inside", inside);
            var points = RealRooms.points(u);
            if (points.isEmpty() && RealRooms.home(u)) wrong(u.id(), "nothing to use");
            for (var p : points) {
                stand(u.id(), p.furniture().toString(), p.stand());
                if (!CityAccessibility.connected(city, inside, p.stand())) wrong(u.id(), p.furniture() + " at " + p.stand().toShortString() + " cannot be reached from " + inside.toShortString());
            }
            if (RealRooms.home(u)) {
                var layout=ApartmentPlan.of(u);
                for (var point:java.util.List.of(layout.worktop(),layout.table(),layout.kitchenSink()))
                    if (!CityAccessibility.connected(city,inside,point.stand())) wrong(u.id(),"unreachable kitchen station "+point.stand());
                for (int x=0; x<u.width(); x++) for (int z=0; z<u.depth(); z++) {
                    var cell=layout.cell(x,z);
                    if ("FkKoOSM?Wi".indexOf(cell.piece())<0) continue;
                    var at=u.at(x,z);
                    var block=city.getBlockState(at);
                    var rear=at.relative(cell.front().getOpposite());
                    if (block.isAir() || NapoliFurniture.facing(block,cell.front())!=block || city.getBlockState(rear).isAir()
                            || !CityAccessibility.connected(city,inside,at.relative(cell.front())))
                        wrong(u.id(),"blocked or reversed appliance "+cell.piece()+" at "+at);
                }
            }
            for (int i = 1; i < u.path().size(); i++) if (u.path().get(i).distManhattan(u.path().get(i - 1)) > 40) wrong(u.id(), "gap in the way up");
            var way = RealWay.whole(u.street(), inside);
            if (way.isEmpty()) wrong(u.id(), "no way in");
        }));
        for (var id : List.of("caffe", "pizzeria", "totonno", "megaride", "partenope", "puteca", "sartoria", "mercato", "armeria")) { var s = RealPlaces.shop(id); all.add(new Visit("shop " + id, s.inside(), () -> {
            stand(id, "street", s.street()); stand(id, "inside", s.inside());
            if (!CityAccessibility.connected(city, s.street(), s.inside())) wrong(id, "shop cannot be entered");
        })); }
        for (var stop : CityNetwork.stops()) {
            all.add(new Visit("stop " + stop.id(), stop.curb(), () -> stand(stop.id(), "kerb", stop.curb())));
            if (!stop.metro()) continue;
            all.add(new Visit("metro " + stop.id(), stop.lift(), () -> {
                stand(stop.id(), "entrance", stop.entrance());
                for (var line : CityNetwork.lines()) if (line.mode() == CityNetwork.Mode.METRO && line.stops().contains(stop.id())) {
                    var exit = stop.entrance().atY(line.level() + 1);
                    stand(stop.id(), "platform exit", exit); stand(stop.id(), "platform", stop.boarding(line));
                    if (!CityAccessibility.connected(city, exit, stop.boarding(line))) wrong(stop.id(), "platform cut off");
                    for (int y = line.level() + 1; y <= stop.lift().getY(); y++) if (!city.getBlockState(stop.lift().atY(y)).is(net.minecraft.world.level.block.Blocks.LADDER)) { wrong(stop.id(), "shaft broken at y " + y); break; }
                }
            }));
        }
        for (var e : java.util.Map.of("carcere", PrisonCampus.ENTRANCE, "ospedale", CityServices.place("doctor"), "campo", FootballGround.CENTRE, "deposito", RealPlaces.point("piazza"), "lungomare", NapoliMap.WATERFRONT, "turno", NapoliEmployment.Contract.BAKER.clock).entrySet())
            all.add(new Visit(e.getKey(), e.getValue(), () -> stand(e.getKey(), "spot", e.getValue())));
        for (var tree : WorkResources.trees()) all.add(new Visit("tree", tree, () -> { if (!city.getBlockState(tree).is(net.minecraft.tags.BlockTags.LOGS)) wrong("tree", tree.toShortString() + " is " + city.getBlockState(tree).getBlock()); }));
        return all;
    }
}
