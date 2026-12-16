package dev.napuli;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

/** Authored furniture positions, checked against the actual loaded room before use. */
final class CityHomeStations {
    record Station(CityLivingHomes.Furniture kind, BlockPos block, BlockPos stand, BlockPos chair) {}

    static Station fixture(NapoliMergellina.House home, CityLivingHomes.Furniture kind) {
        var point=CityLivingHomes.use(home,kind);
        return new Station(kind,point.block(),point.stand(),null);
    }
    static boolean seat(Block block) {
        return block==NapoliFurniture.DIVANO||block==NapoliFurniture.POLTRONA
                ||block==NapoliFurniture.SEDIA_IMBOTTITA||block==NapoliFurniture.SEDIA_SCRIVANIA
                ||block==Blocks.SPRUCE_STAIRS||block==Blocks.OAK_STAIRS;
    }
    static boolean valid(ServerLevel city, Station station) {
        if(!city.hasChunkAt(station.block())||!city.hasChunkAt(station.stand())
                ||!NapoliResidentHomes.walkable(city,station.stand()))return false;
        var block=city.getBlockState(station.block()).getBlock();
        return switch(station.kind()) {
            case SOFA -> seat(block);
            case DESK -> block==NapoliFurniture.WORKTOP||block instanceof CraftingTableBlock;
            case TOILET -> block==NapoliFurniture.WC||block==Blocks.CAULDRON||block==Blocks.QUARTZ_STAIRS;
            case SINK -> block==NapoliFurniture.SINK||block==Blocks.WATER_CAULDRON;
            case SHOWER -> NapoliShower.isColumn(city,station.block().above());
            default -> false;
        };
    }

    static Station clearApproach(ServerLevel city, NapoliMergellina.House home, NapoliResident npc, Station station) {
        if (valid(city, station)) return station;
        Station best = null;
        double closest = Double.POSITIVE_INFINITY;
        for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var stand = station.block().relative(side);
            if (!home.contains(stand)) continue;
            var candidate = new Station(station.kind(), station.block(), stand, station.chair());
            if (!valid(city, candidate)) continue;
            var eyes = Vec3.atBottomCenterOf(stand).add(0, npc.getEyeHeight(), 0);
            var hit = city.clip(new ClipContext(eyes, Vec3.atCenterOf(station.block()),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc));
            if (hit.getType() != HitResult.Type.MISS && !hit.getBlockPos().equals(station.block())) continue;
            double distance = stand.distToCenterSqr(npc.position());
            if (distance < closest) {
                best = candidate;
                closest = distance;
            }
        }
        return best;
    }
    static boolean occupied(ServerLevel city, BlockPos chair, LivingEntity actor) {
        return !city.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,new AABB(chair).inflate(.1),
                marker->CityMovement.isSeat(marker)&&marker.getPassengers().stream().anyMatch(other->other!=actor&&other.isAlive())).isEmpty();
    }
    static boolean reached(NapoliResident npc, Station station) {
        if(CityMovement.isSeat(npc.getVehicle())&&station.chair()!=null
                &&npc.getVehicle().blockPosition().equals(station.chair()))return true;
        var offset=npc.position().subtract(Vec3.atBottomCenterOf(station.stand()));
        // Walking can step onto the 15/16-block edge of a sofa before the sit action runs.
        if(offset.y<-.65||offset.y>(station.chair()!=null?1.4:.65)||offset.horizontalDistanceSqr()>2)return false;
        var end=Vec3.atCenterOf(station.block());
        var hit=npc.level().clip(new ClipContext(npc.getEyePosition(),end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,npc));
        return hit.getType()==HitResult.Type.MISS||hit.getBlockPos().equals(station.block())
                ||station.kind()==CityLivingHomes.Furniture.DESK&&station.chair()!=null&&hit.getBlockPos().equals(station.chair());
    }
    static List<Station> seats(ServerLevel city, NapoliMergellina.House home, boolean television) {
        var points=new ArrayList<>(RealRooms.seats(home.unit(),television));
        if(!television)points.addAll(HomeCustomization.stations(city,home,CityLivingHomes.Furniture.SOFA));
        var approaches=new ArrayList<Station>();
        for(var point:points){approaches.add(point);for(var stand:List.of(point.block().north(),point.block().south(),point.block().east(),point.block().west()))if(home.contains(stand))approaches.add(new Station(point.kind(),point.block(),stand,point.chair()));}
        return approaches.stream().filter(p->valid(city,p)).distinct().toList();
    }
    static List<Station> desks(ServerLevel city, NapoliMergellina.House home) {
        var desk=fixture(home,CityLivingHomes.Furniture.DESK);
        var points=new ArrayList<Station>();points.add(new Station(desk.kind(),desk.block(),desk.stand(),desk.block().east()));
        points.addAll(HomeCustomization.stations(city,home,CityLivingHomes.Furniture.DESK));
        return points.stream().filter(p->valid(city,p)).distinct().map(p->{
            if(p.chair()!=null&&seat(city.getBlockState(p.chair()).getBlock()))return p;
            for(var at:List.of(p.block().north(),p.block().south(),p.block().east(),p.block().west(),p.block().east().south()))
                if(city.hasChunkAt(at)&&seat(city.getBlockState(at).getBlock())&&at.distSqr(p.stand())<=6)
                    return new Station(p.kind(),p.block(),p.stand(),at);
            return new Station(p.kind(),p.block(),p.stand(),null);
        }).toList();
    }
    static BlockPos preferredBed(NapoliMergellina.House home, NapoliCivicLife.Citizen citizen, long day) {
        boolean child=citizen.age(day)<NapoliCivicLife.ADULT_AGE;
        var point=CityLivingHomes.points(home).stream().filter(p->p.furniture()==CityLivingHomes.Furniture.BED
                &&p.room()==(child?CityLivingHomes.Room.CHILD_BEDROOM:CityLivingHomes.Room.DOUBLE_BEDROOM)).findFirst().orElseThrow();
        return point.block().east(citizen.woman()?1:0);
    }
    /** homes are on one floor: the rooms are reached on foot, through the open gaps between them */
    static BlockPos waypoint(NapoliResident npc,NapoliMergellina.House home,BlockPos goal){return goal;}
    private CityHomeStations() {}
}
