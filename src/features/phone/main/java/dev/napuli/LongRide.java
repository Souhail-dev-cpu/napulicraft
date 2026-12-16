package dev.napuli;

import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/**
 * In the real city the hospital and the prison can be kilometres away. Who is taken there without having asked for it sees
 * the departure and the arrival; the traffic in between is skipped, with the same vehicle, driver and passengers.
 */
final class LongRide {
    private static final int SEEN = 400, FAR = 600, LEFT = 200, WAIT = 400;
    private static final AttachmentType<LongRide> RIDE = AttachmentRegistry.create(Napuli.id("long_ride"));
    private final long since;
    private BlockPos place;
    private long asked;
    private boolean done;

    private LongRide(long since) { this.since = since; }

    static void tick(ServerLevel city, CityVehicle car, ServerPlayer p, BlockPos goal) {
        if (!LaneDriving.CITIES.contains(city.dimension())) return;
        long now = city.getGameTime();
        var ride = car.getAttachedOrCreate(RIDE, () -> new LongRide(now));
        if (ride.done || now - ride.since < SEEN || goal.distToCenterSqr(car.position()) < FAR * FAR) return;
        if (ride.place == null) {
            ride.place = approach(car, goal);
            ride.asked = now;
            if (ride.place == null) { ride.done = true; return; }
        }
        if (now % 10 == 0) RoadDriving.keepServiceArea(city, ride.place);
        if (now - ride.asked > WAIT) { ride.done = true; return; }     // the streets there would not load: the whole way, then
        if (now % 10 != 5 || !city.areEntitiesActuallyLoadedAndTicking(net.minecraft.world.level.ChunkPos.containing(ride.place))) return;
        var stop = RoadDriving.findStop(city, ride.place, goal, car.cabin(), 28, 0, (at, facing) -> PhoneServices.vacant(city, at, facing, car.cabin(), car));
        if (stop == null) return;
        ride.done = true;
        p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 45, 0, false, false));
        var at = Vec3.atBottomCenterOf(stop.position());
        RoadDriving.forget(car);
        car.teleportTo(city, at.x, at.y, at.z, Set.of(), stop.facing().toYRot(), 0, true);
        p.sendOverlayMessage(Component.translatable("napuli.cc.ride.later"));
    }

    /** the point of the route from which a few hundred metres are left */
    private static BlockPos approach(CityVehicle car, BlockPos goal) {
        var route = CityRoutes.streets(car, goal, null);
        double left = 0;
        for (int i = route.size() - 1; i > 0; i--) {
            left += Math.sqrt(route.get(i).distSqr(route.get(i - 1)));
            if (left >= LEFT) return route.get(i - 1);
        }
        return null;
    }
}
