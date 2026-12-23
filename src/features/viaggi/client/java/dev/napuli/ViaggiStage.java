package dev.napuli;

import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** The server side of the photo tour of ships, planes and tourists. */
public final class ViaggiStage {
    public static void command(ServerPlayer p, String c) { var s = p.level().getServer(); s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), c); }
    public static void look(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) {
        p.setGameMode(GameType.SPECTATOR);
        double dx = tx - x, dy = ty - y - 1.62, dz = tz - z;
        p.teleportTo(p.level().getServer().getLevel(RealNaples.LEVEL), x, y, z, Set.of(), (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), true);
    }
    public static double ground(double x, double z) { return 63 + RealMap.get().ground((int) Math.floor(x), (int) Math.floor(z)); }
    public static Vec3 at(String id, double time) { var v = Viaggi.voyage(id); var p = v.at(time); return p == null ? null : p.at(); }
    public static List<Vec3> walk(String id) { return Viaggi.walk(id); }
    public static void tell(ServerPlayer p) {
        var b = new StringBuilder();
        CityTravel.open().forEach((k, g) -> b.append(k).append(':').append(g.people.size()).append(' '));
        Napuli.LOGGER.info("[REALTEST] viaggi groups {} away {}", b, Holidays.trips(p.level()).size());
    }
    private ViaggiStage() {}
}
