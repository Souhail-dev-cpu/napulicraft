package dev.napuli;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Photo studio for the models (-Pview=mezzi or -Pview=persone): vehicles, ships, aircraft and people as the game draws them. */
final class ModelPhotoTest {
    private ModelPhotoTest() {}

    private record Shot(int tick, String name, Vec3 from, Vec3 to) {}
    /** floor of the studio, over open sea */
    private static final BlockPos STAGE = new BlockPos(700, 90, 330);
    private static final int ROW = 8;
    private static final BlockPos FIRE = new BlockPos(-1816, 66, 392);
    private static final List<Shot> VEHICLES = new java.util.ArrayList<>(), PEOPLE = new java.util.ArrayList<>();

    private static void shot(List<Shot> list, int tick, String name, double x, double y, double z, double tx, double ty, double tz) {
        list.add(new Shot(tick, name, new Vec3(x, y, z), new Vec3(tx, ty, tz)));
    }

    static {
        var v = VEHICLES;
        double sx = STAGE.getX(), sy = STAGE.getY() + 1, sz = STAGE.getZ();
        shot(v, 90, "auto", sx - 4, sy + 3, sz + 9, sx + 6, sy + .6, sz);
        shot(v, 130, "auto_retro", sx + 14, sy + 2.5, sz - 8, sx + 5, sy + .7, sz);
        shot(v, 170, "carabinieri_taxi", sx + 10.5, sy + 1.9, sz + 6, sx + 15.3, sy + .9, sz + .5);
        shot(v, 210, "motorini", sx + 4, sy + 1.8, sz + 16.5, sx + 7, sy + .8, sz + 12);
        shot(v, 250, "motorino_vicino", sx - 2, sy + 1.6, sz + 14, sx, sy + .8, sz + 12);
        shot(v, 290, "motorini_retro", sx + 10, sy + 1.8, sz + 8, sx + 5, sy + .7, sz + 12);
        shot(v, 420, "traghetto_banchina", 532, 72, 112, 551, 70, 145);
        shot(v, 470, "traghetto_mare", 505, 80, 215, 551, 70, 155);
        shot(v, 520, "mercantile", 560, 85, 235, 599, 70, 170);
        shot(v, 570, "barche", 508, 67, 126, 520, 63, 134);
        double y = STAGE.getY() + 1;
        int cast = NapoliResident.Role.values().length + NapoliResident.Staff.values().length - 1;
        for (int i = 0; i * ROW < cast; i++) {
            double x = STAGE.getX() + 4.9, z = STAGE.getZ() + i * 7;
            shot(PEOPLE, 100 + i * 40, "persone_" + i, x, y + 1.35, z + 4.6, x, y + 1.05, z);
        }
        int f = 700;
        shot(v, f + 85, "autopompa", FIRE.getX() + .5, 69, FIRE.getZ() - 8, FIRE.getX() - 4, 67.3, FIRE.getZ());
        shot(v, f + 125, "autopompa_fronte", FIRE.getX() - 9.5, 68.2, FIRE.getZ() + 7, FIRE.getX() - 4, 67.3, FIRE.getZ());
        shot(v, f + 200, "elicottero", FIRE.getX() - 14, 86, FIRE.getZ() + 18, FIRE.getX() + 6, 85, FIRE.getZ() + 9);
        shot(v, f + 260, "elicottero_sotto", FIRE.getX() + 9, 70, FIRE.getZ() + 2, FIRE.getX() - 2, 82, FIRE.getZ() + 10);
        shot(v, f + 310, "canadair", FIRE.getX() - 24, 92, FIRE.getZ() - 22, FIRE.getX(), 93, FIRE.getZ() + 6);
        shot(v, f + 370, "canadair_lancio", FIRE.getX() - 34, 84, FIRE.getZ() + 14, FIRE.getX(), 86, FIRE.getZ() - 3);
    }

    /** true when the tour is over */
    static boolean tick(Minecraft mc, int t, boolean people) {
        if (t == 0) server(mc, city -> { for (var p : BlockPos.betweenClosed(STAGE.offset(-6, 0, -8), STAGE.offset(24, 0, 84))) city.setBlock(p, Blocks.SMOOTH_STONE.defaultBlockState(), 2); });
        if (t == 1) camera(mc, new Vec3(STAGE.getX(), STAGE.getY() + 4, STAGE.getZ() + 8), Vec3.atCenterOf(STAGE));
        if (t == 40) server(mc, people ? ModelPhotoTest::cast : ModelPhotoTest::garage);
        if (!people && t == 690) camera(mc, new Vec3(FIRE.getX(), 74, FIRE.getZ() + 12), Vec3.atCenterOf(FIRE));
        if (!people && t == 590) camera(mc, new Vec3(FIRE.getX(), 74, FIRE.getZ() + 12), Vec3.atCenterOf(FIRE));
        if (!people && t == 700) server(mc, city -> {
            boolean started = HarbourRescue.start(city, FIRE, false);
            Napuli.LOGGER.info("[REALTEST] dispatch {}", started);
            if (!started) throw new IllegalStateException("No room for the fire engine");
        });
        // the city managers send service cars away within seconds: they arrive just before their picture
        if (!people && t == 130) server(mc, city -> { car(city, 4); car(city, 5); });
        var list = people ? PEOPLE : VEHICLES;
        for (var s : list) {
            if (t == s.tick - 25) camera(mc, s.from, s.to);
            if (t == s.tick) Screenshot.grab(mc.gameDirectory, "modelli-" + s.name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
        }
        if (t < list.getLast().tick + 20) return false;
        Napuli.LOGGER.info("[REALTEST] ALL PASSED: models");
        return true;
    }

    private static void camera(Minecraft mc, Vec3 from, Vec3 to) {
        var d = to.subtract(from);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        var s = mc.getSingleplayerServer();
        s.execute(() -> {
            var p = s.getPlayerList().getPlayers().getFirst();
            // the point given is where the eyes are
            p.teleportTo(s.getLevel(RealNaples.LEVEL), from.x, from.y - p.getEyeHeight(), from.z, Set.of(), yaw, pitch, true);
        });
    }

    private static void server(Minecraft mc, Consumer<ServerLevel> job) {
        var s = mc.getSingleplayerServer();
        s.execute(() -> job.accept(s.getLevel(RealNaples.LEVEL)));
    }

    private static void car(ServerLevel city, int i) {
        var car = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT);
        car.configureNetwork("", 0);
        // four paints, then Carabinieri and taxi
        if (i < 4) while (Math.floorMod(car.getUUID().hashCode(), 4) != i) car.setUUID(java.util.UUID.randomUUID());
        if (i == 4) car.serviceKind(2);
        if (i == 5) car.configureTaxi(null, null);
        place(city, car, i * 3.4, 0, 0);
    }

    private static void garage(ServerLevel city) {
        for (int i = 0; i < 4; i++) car(city, i);
        for (int i = 0; i < 6; i++) {
            var bike = Napuli.MOTORINO.create(city, EntitySpawnReason.EVENT);
            if (i < 4) while (Math.floorMod(bike.getUUID().hashCode(), 4) != i) bike.setUUID(java.util.UUID.randomUUID());
            if (i == 4) bike.configurePolice();
            if (i == 5) bike.configureDelivery();
            place(city, bike, i * 2.2, 12, 0);
            if (i == 1 || i == 3) {
                var rider = NapoliResident.create(city, NapoliResident.Role.PASSERBY, STAGE.above(), 0);
                city.addFreshEntity(rider);
                rider.startRiding(bike, true, false);
            }
        }
    }

    private static void place(ServerLevel city, net.minecraft.world.entity.Mob e, double x, double z, float yaw) {
        e.setPos(STAGE.getX() + x, STAGE.getY() + 1, STAGE.getZ() + z);
        e.setYRot(yaw);
        e.setYBodyRot(yaw);
        e.setYHeadRot(yaw);
        e.setNoAi(true);
        city.addFreshEntity(e);
    }

    /** every role, then every trade, in rows that face the camera */
    private static void cast(ServerLevel city) {
        int n = 0;
        for (var role : NapoliResident.Role.values()) stand(city, role, NapoliResident.Staff.NONE, n++);
        for (var job : NapoliResident.Staff.values()) if (job != NapoliResident.Staff.NONE) stand(city, NapoliResident.Role.SHIFT_WORKER, job, n++);
    }

    private static void stand(ServerLevel city, NapoliResident.Role role, NapoliResident.Staff job, int n) {
        var npc = NapoliResident.create(city, role, STAGE.above(), 0);
        npc.staff(job);
        place(city, npc, n % ROW * 1.4, n / ROW * 7, 0);
        Napuli.LOGGER.info("[REALTEST] person {} {} {}", n / ROW, n % ROW, job == NapoliResident.Staff.NONE ? role : job);
    }
}
