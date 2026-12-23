package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;

/** Photo tour of the port, the airport and the parties of tourists. */
public final class ViaggiTour {
    private record Shot(String name, int time, int settle, int frames, double[] eye, double[] at) {}
    private static final List<Shot> SHOTS = new ArrayList<>();
    private static int index, since;
    private static void add(String name, int time, int wait, int frames, double x, double up, double z, double tx, double tup, double tz) { SHOTS.add(new Shot(name, time, wait, frames, new double[] {x, up, z}, new double[] {tx, tup, tz})); }
    static {
        add("navi_alto", 6000, 260, 1, 1130, 118, -420, 900, 76, -230);
        add("nave_molo", 6000, 160, 1, 1085, 72, -372, 940, 84, -290);
        foot("nave_scesa", "sirena", 2300, 12, 13, 4); foot("traghetto", "partenope", 13400, 6, 16, 5);
        add("nave_poppa", 6200, 120, 1, 1105, 74, -205, 960, 84, -260);
        add("marittima", 5800, 200, 4, 781, 66.2, -296, 789, 66.5, -296);
        add("aliscafo", 3300, 200, 6, 500, 67, -148, 527, 65, -160);
        add("beverello", 3300, 120, 2, 541, 66, -205, 531, 66.2, -205);
        add("traghetto_mare", 13400, 160, 1, 850, 72, -470, 798, 68, -449);
        add("plebiscito", 5200, 260, 10, 14, 86.2, 9, 7, 85.4, 0);
        add("castello", 5400, 260, 4, 295, 77.6, -329, 287, 76.8, -335);
        add("aeroporto", 5200, 260, 1, 2660, 172, -4860, 2740, 154, -4745);
        add("aereo_vicino", 5200, 60, 1, 2752, 154, -4800, 2729, 155.5, -4747);
        add("terminal", 5600, 200, 6, 2869, 152.6, -4650, 2872, 153, -4657);
    }
    private static void foot(String name, String walk, int time, int frames, double away, double aside) {
        var w = ViaggiStage.walk(walk); var a = w.get(0); var d = w.get(1).subtract(a).multiply(1, 0, 1).normalize();
        add(name, time, 240, frames, a.x + d.x * away - d.z * aside, a.y + 1.4, a.z + d.z * away + d.x * aside, a.x - d.x * 4, a.y + 1.5, a.z - d.z * 4);
    }
    private static void photo(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, "reale-viaggi_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {}); }

    public static boolean run(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server, String only) {
        if (t == 0) {
            if (only.equals("viaggi_moto")) moving(); 
            index = 0; since = 0;
        }
        if (index >= SHOTS.size()) return true;
        var s = SHOTS.get(index);
        if (since == 0) server.accept(p -> { ViaggiStage.command(p, "gamerule advance_time false"); ViaggiStage.command(p, "time set " + s.time); ViaggiStage.look(p, s.eye[0], s.eye[1], s.eye[2], s.at[0], s.at[1], s.at[2]); });
        if (since == s.settle - 5) { server.accept(p -> { ViaggiStage.tell(p); if (s.frames > 1) ViaggiStage.command(p, "gamerule advance_time true"); }); Napuli.LOGGER.info("[REALTEST] {} drawn {} fps {}", s.name, ViaggiClient.drawn(), mc.getFps()); }
        if (since >= s.settle && (since - s.settle) % 10 == 0) photo(mc, s.name + "_" + String.format("%02d", (since - s.settle) / 10));
        if (++since > s.settle + s.frames * 10 - 9) { since = 0; index++; }
        return false;
    }
    private static void moving() {
        SHOTS.clear();
        far("in_arrivo", "regina", 5300 - 1500, 200, 1, 900, 70, -100);
        far("dal_lungomare", "sirena", 1500 - 4400, 200, 1, -120, 70, 660);
        far("in_partenza_notte", "regina", 13000, 200, 1, 1300, 74, 200);
        far("aliscafo_corsa", "aliscafo1", 9900, 200, 6, 1140, 68, 60);
        far("atterra", "volo1", 4600 - 7317 + 2700, 260, 10, 2720, 158, -4990);
        far("sulla_citta", "volo1", 4600 - 7317 + 1900, 260, 4, 210, 118, -2080);
        far("decolla", "volo0", 3700 + 5395, 260, 10, 4700, 134, -6260);
        far("notte_aereo", "volo4", 17000, 160, 1, 2700, 153.5, -4795);
        far("lontano", "volo0", 3700 + 5395 + 1300, 200, 2, 900, 80, -350);
    }
    private static void far(String name, String id, int time, int wait, int frames, double x, double y, double z) {
        int t = Math.floorMod(time, Viaggi.DAY); var to = ViaggiStage.at(id, t);
        if (to == null) throw new AssertionError(id + " is away at " + t);
        add(name, t, wait, frames, x, y, z, to.x, to.y + 4, to.z);
        Napuli.LOGGER.info("[REALTEST] {} at {} is {}", id, t, to);
    }
    private ViaggiTour() {}
}
