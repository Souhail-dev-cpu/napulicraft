package dev.napuli;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Physical access shared by residents, invited passengers and service crews. */
final class VehicleAccess {
    private VehicleAccess() {}

    static boolean stopped(Entity vehicle) {
        var mechanics = VehicleMechanics.of(vehicle);
        // Route vehicles move with move() and clear their velocity in the same tick.
        return mechanics != null && vehicle.isAlive() && !vehicle.isPassenger() && mechanics.stationary()
                && (vehicle.tickCount == 0 || vehicle.position().subtract(vehicle.getPosition(0)).horizontalDistanceSqr() <= .0025);
    }

    private static Vec3 doorway(Entity vehicle, Vec3 point) {
        var local = Boarding.local(vehicle, point);
        var layout = vehicle instanceof CityVehicle car ? car.cabin() : VehicleCabin.SCOOTER;
        double along;
        if (vehicle instanceof CityVehicle car && car.kind() > 0) {
            along = Math.copySign(layout.length() / 2 - 1.05, local.z);
        } else if (layout == VehicleCabin.TOW_TRUCK) {
            along = layout.seat(0).z;
        } else {
            along = Math.clamp(local.z, -.95, .75);
        }
        return VehicleCabin.world(vehicle.position(), vehicle.getYRot(),
                new Vec3(Math.copySign(layout.width() * .45, local.x), 0, along));
    }

    private static boolean clear(Entity vehicle, Vec3 from, Vec3 to) {
        for (double y : new double[]{.55, 1.45}) {
            if (vehicle.level().clip(new ClipContext(from.add(0,y,0), to.add(0,y,0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, vehicle)).getType() != HitResult.Type.MISS)
                return false;
        }
        return true;
    }

    static boolean board(NapoliResident npc, Entity vehicle) {
        return board(npc, vehicle, false);
    }

    static boolean withinReach(Entity vehicle, Vec3 point) {
        var door = doorway(vehicle, point);
        // Boarding on a platform includes the walk to the end door and along the aisle.
        boolean platform = vehicle instanceof CityVehicle car && car.kind() > 0;
        double reach = platform ? 8 : vehicle instanceof Motorino ? 2 : 2.45;
        return Math.abs(point.y - vehicle.getY()) <= 1.25 && point.distanceToSqr(door) <= reach * reach
                && clear(vehicle, point, door);
    }

    static boolean board(NapoliResident npc, Entity vehicle, boolean crew) {
        if (npc.getVehicle() == vehicle) return true;
        if (npc.isPassenger() || npc.isSleeping() || !npc.isAlive() || npc.level() != vehicle.level()
                || !stopped(vehicle) || vehicle instanceof CityVehicle car && car.kind()>0 && !car.atPlatform()
                || !withinReach(vehicle,npc.position()) || !npc.startRiding(vehicle, crew, false)) return false;
        npc.getNavigation().stop();
        CityMovement.release((ServerLevel)npc.level(), npc.getUUID());
        return true;
    }

    static void approach(NapoliResident npc, Entity vehicle) {
        if (npc.isPassenger() || !stopped(vehicle)) return;
        var city = (ServerLevel)npc.level();
        var options = doors(vehicle, npc, npc.blockPosition());
        options.removeIf(pos -> !withinReach(vehicle,Vec3.atBottomCenterOf(pos)));
        if (options.isEmpty()) return;
        var close = options.stream().filter(pos -> {
            var feet = Vec3.atBottomCenterOf(pos);
            return feet.distanceToSqr(doorway(vehicle,feet)) <= 1.6 * 1.6;
        }).toList();
        var target = PlayerNavigator.walkingToAny(city, npc.blockPosition(), close, 384);
        if (target == null) target = PlayerNavigator.walkingToAny(city, npc.blockPosition(), options, 384);
        if (target == null) return;
        if (target.distToCenterSqr(npc.position())<=2 && !withinReach(vehicle,npc.position())
                && npc.getNavigation() instanceof ResidentNavigation navigation) {
            navigation.moveSmart(target,CityGestures.pace(npc));
        } else CityDomestic.move(npc, target);
    }

    static List<BlockPos> doors(Entity vehicle, LivingEntity rider, BlockPos goal) {
        var city = (ServerLevel)vehicle.level();
        var layout = vehicle instanceof CityVehicle car ? car.cabin() : VehicleCabin.SCOOTER;
        double[] rows;
        if (vehicle instanceof CityVehicle car && car.kind() > 0) {
            double end = layout.length() / 2 - 1.05;
            rows = new double[]{end, -end, end - 1, 1 - end};
        } else if (layout == VehicleCabin.TOW_TRUCK) rows = new double[]{1.9, 1};
        else rows = new double[]{0, -1, 1};
        var seen = new HashSet<BlockPos>();
        var choices = new ArrayList<BlockPos>();
        var places = new ArrayList<Vec3>();
        for (int side : new int[]{1, -1}) for (double row : rows) for (double step : new double[]{.85, 1.85, 2.85})
            places.add(new Vec3(side * (layout.width() / 2 + step), 0, row));
        int sides = places.size();
        // the tailgate of an ambulance, for a street with walls on both sides
        if (vehicle instanceof CityVehicle car && car.ambulance()) for (double step : new double[]{.85, 1.85, 2.85}) for (double across : new double[]{0, .8, -.8})
            places.add(new Vec3(across, 0, -layout.length() / 2 - step));
        for (int i = 0; i < places.size(); i++) {
            if (i >= sides && (i - sides) % 3 == 0 && choices.size() > 1) break;
            var at = VehicleCabin.world(vehicle.position(), vehicle.getYRot(), places.get(i));
            var base = BlockPos.containing(at);
            for (int dy : new int[]{0, 1, -1}) {
                var pos = base.above(dy);
                if (!seen.add(pos) || !PlayerNavigator.free(city, pos)) continue;
                var ground = city.getBlockState(pos.below());
                if (!ground.isSolid() || ground.is(Blocks.MAGMA_BLOCK) || ground.is(Blocks.CAMPFIRE)
                        || ground.is(Blocks.SOUL_CAMPFIRE) || !city.getFluidState(pos).isEmpty()
                        || city.getBlockState(pos).is(BlockTags.RAILS)) continue;
                var feet = Vec3.atBottomCenterOf(pos);
                var box = rider.getDimensions(Pose.STANDING).makeBoundingBox(feet);
                var door = doorway(vehicle, feet);
                if (box.intersects(vehicle.getBoundingBox()) || RealSlope.blocked(city, rider, box)
                        || !clear(vehicle, door, feet)
                        || !city.getEntities(rider, box.inflate(.08), e -> e != vehicle && RoadTraffic.obstacle(e)).isEmpty())
                    continue;
                choices.add(pos);
                break;
            }
        }
        var seat = vehicle instanceof CityVehicle car && rider.getVehicle() == vehicle
                ? VehicleCabin.world(vehicle.position(), vehicle.getYRot(), car.passengerLocation(rider))
                : vehicle.position();
        choices.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(seat) * .2
                + (RoadDriving.paved(city,pos) ? 5 : 0)
                + (goal == null ? 0 : Math.sqrt(pos.distSqr(goal)))));
        return choices;
    }

    // LivingEntity asks for the dismount location *after* removePassenger has freed
    // the seat. Keep the chosen door only during that call, including group exits.
    private record Exit(Entity vehicle, LivingEntity rider, Vec3 feet) {}
    private static final ScopedValue<Exit> EXIT = ScopedValue.newInstance();

    static Vec3 dismount(Entity vehicle, LivingEntity rider) {
        if (EXIT.isBound() && EXIT.get().vehicle == vehicle && EXIT.get().rider == rider) return EXIT.get().feet;
        if (!(vehicle.level() instanceof ServerLevel)) return null;
        var options = doors(vehicle, rider, null);
        return options.isEmpty() ? null : Vec3.atBottomCenterOf(options.getFirst());
    }

    static boolean leave(NapoliResident npc, Entity vehicle, BlockPos goal) {
        if (npc.getVehicle() != vehicle || !stopped(vehicle)) return false;
        var options = doors(vehicle, npc, goal);
        if (options.isEmpty()) return false;
        leaveAt(npc, options.getFirst());
        return true;
    }

    static boolean leaveTogether(Entity vehicle, NapoliResident attendant, LivingEntity passenger, BlockPos goal) {
        if (attendant.getVehicle()!=vehicle || passenger.getVehicle()!=vehicle || !stopped(vehicle)) return false;
        var exits = doors(vehicle,passenger,goal);
        var staff = doors(vehicle,attendant,goal);
        for (var first : exits) for (var second : staff) {
            if (first.equals(second) || first.distSqr(second)>2) continue;
            leaveAt(attendant,second);
            leaveAt(passenger,first);
            return true;
        }
        return false;
    }

    static void leaveAt(LivingEntity rider, BlockPos at) {
        var exit = new Exit(rider.getVehicle(), rider, Vec3.atBottomCenterOf(at));
        ScopedValue.where(EXIT, exit).run(rider::stopRiding);
        if (rider instanceof NapoliResident npc) npc.getNavigation().stop();
    }
}
