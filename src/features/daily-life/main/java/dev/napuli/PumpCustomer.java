package dev.napuli;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

/** Somebody who stops for petrol: drives in along the forecourt, waits, pays, drives out. */
final class PumpCustomer {
    static final String TAG = "napuli_cliente_benzina";
    private static final String[] NAMES = {"Gaetano", "Assunta", "Rosario", "Imma", "Mimmo", "Concetta", "Vittorio", "Nunzia", "Alfonso", "Titina"};
    final PetrolStations.Station station; final ServerLevel city;
    final Mob vehicle; final NapoliResident driver;
    final int euro; final double room;
    private final Vec3 way; private final double far;
    private double along, speed; int waited; boolean leaving, gone;
    private final boolean bike;
    /** for the photo tour: 1 scooter, 2 car, 0 as it comes */
    static int next;

    private PumpCustomer(ServerLevel city, PetrolStations.Station s, int direction, double far, RandomSource random) {
        this.city = city; station = s; this.far = far;
        var side = s.out().getClockWise(); way = new Vec3(side.getStepX() * direction, 0, side.getStepZ() * direction);
        bike = next > 0 ? next == 1 : random.nextFloat() < .4f || s.wide() < 8;
        vehicle = bike ? Napuli.MOTORINO.create(city, EntitySpawnReason.EVENT) : Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT);
        vehicle.addTag(TAG); vehicle.setNoAi(true); vehicle.setPersistenceRequired();
        along = -far;
        place();
        PetrolStations.ARRIVING = true;
        city.addFreshEntity(vehicle);
        int who = random.nextInt(NAMES.length);
        driver = NapoliResident.create(city, NapoliResident.Role.PASSERBY, vehicle.blockPosition(), vehicle.getYRot());
        driver.setNoAi(true); driver.addTag(TAG); if (!bike) driver.addTag(CityVehicle.SERVICE_DRIVER);
        driver.setCustomName(Component.literal(NAMES[who])); driver.setRosterLook(RosterAppearance.look(0, random.nextInt(40) * 2 + who % 2));
        city.addFreshEntity(driver); PetrolStations.ARRIVING = false; driver.startRiding(vehicle, true, false);
        int[] asks = bike ? new int[] {3, 5, 5, 7, 0} : new int[] {10, 15, 20, 20, 25, 0};
        euro = asks[random.nextInt(asks.length)];
        room = bike ? 3.2 + random.nextDouble() * 2 : 15.5 + random.nextDouble() * 4;
    }
    /** how far one can come in from that side without a wall, a kerb or a tree in the way */
    private static double reach(ServerLevel city, PetrolStations.Station s, int sign) {
        var side = s.out().getClockWise(); int last = s.at().getY();
        for (int d = 0; d < 26; d++) {
            int y = 0;
            for (int w = -1; w <= 1; w++) {
                double x = s.at().getX() + .5 + side.getStepX() * d * sign + s.out().getStepX() * (.8 + w), z = s.at().getZ() + .5 + side.getStepZ() * d * sign + s.out().getStepZ() * (.8 + w);
                var g = DailyLife.ground((int) Math.floor(x), (int) Math.floor(z));
                if (w == 0) y = g.getY();
                if (!city.hasChunkAt(g) || Math.abs(g.getY() - last) > 1 || !DailyLife.free(city, g.above()) || !DailyLife.free(city, g.above(2)) || !city.getBlockState(g.below()).isSolid()) return d - 1;
            }
            last = y;
        }
        return 25;
    }
    static PumpCustomer arrive(ServerLevel city, PetrolStations.Station s, RandomSource random) {
        double a = reach(city, s, -1), b = reach(city, s, 1);
        int direction = random.nextBoolean() ? 1 : -1;
        // the side with more road is where they come from
        if (Math.abs(a - b) > 4) direction = a > b ? 1 : -1;
        double far = direction > 0 ? a : b;
        return far < 7 ? null : new PumpCustomer(city, s, direction, far, random);
    }
    String name() { return driver.getName().getString(); }
    boolean parked() { return !leaving && along >= 0; }
    private void place() {
        var m = Vec3.atBottomCenterOf(station.at()).add(station.out().getStepX() * .8, 0, station.out().getStepZ() * .8).add(way.scale(along));
        int x = Mth.floor(m.x), z = Mth.floor(m.z);
        double y = DailyLife.ground(x, z).getY();
        double was = vehicle.getY();
        if (vehicle.tickCount > 0) y = was + Math.clamp(y - was, -.12, .12);
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        if (vehicle.tickCount == 0) vehicle.snapTo(m.x, y, m.z, yaw, 0); else vehicle.setPos(m.x, y, m.z);
        vehicle.setYRot(yaw); vehicle.setYBodyRot(yaw); vehicle.setYHeadRot(yaw);
    }
    void tick() {
        if (parked()) { waited++; speed = 0; return; }
        double left = leaving ? 99 : -along;
        // nobody is run over: it waits for whoever stands in front
        var nose = vehicle.position().add(way.scale(bike ? 1.4 : 2.9));
        boolean blocked = city.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(nose, nose).inflate(1.1, 1.2, 1.1), e -> e != vehicle && e != driver && e.getVehicle() == null && !e.isSpectator()).size() > 0;
        speed = Mth.lerp(.12, speed, blocked ? 0 : Math.min(.3, Math.max(.03, left * .07)));
        if (blocked && speed < .02) speed = 0;
        along += speed;
        if (!leaving && along > -.03) along = 0;
        place();
        if (leaving && along > Math.min(25, reach(city, station, way.dot(new Vec3(station.out().getClockWise().getStepX(), 0, station.out().getClockWise().getStepZ())) > 0 ? 1 : -1)) || !vehicle.isAlive()) gone = true;
    }
    void close() { driver.discard(); vehicle.discard(); gone = true; }
}
