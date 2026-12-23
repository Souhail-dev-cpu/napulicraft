package dev.napuli;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** What the photo tour of the fighting sports does on the server. */
public final class DuelStage {
    public static void arrive(ServerPlayer p) { p.setGameMode(GameType.SPECTATOR); SportStage.time(p.level(), 5000); see(p, 0); }
    /** the corner from outside, the ring, the mat */
    public static void see(ServerPlayer p, int n) {
        var c = Dojo.place();
        double[][] v = {{16, 6, 9, 0, 2, 0}, {6, 4.2, -9.5, 0, 2, -5}, {-1.2, 3.6, 10.6, 0, .8, 4}, {7.5, 2.2, 1.5, 4.5, 1.4, 0}};
        var e = v[n]; SportStage.look(p, c.getX() + .5 + e[0], c.getY() + e[1] - 1.62, c.getZ() + .5 + e[2], c.getX() + .5 + e[3], c.getY() + e[4], c.getZ() + .5 + e[5]);
    }
    public static void near(ServerPlayer p) { p.setGameMode(GameType.SURVIVAL); var o = Dojo.out(); SportStage.go(p, o.x, o.y, o.z, 180, 0); SportStage.ok(Dojo.open() != null, "the ring is open"); }
    public static void menu(ServerPlayer p) { Dojo.ask(p); }
    private static Duel duel(ServerPlayer p) { var o = Dojo.open(); var d = o == null ? null : o.of(p); if (d == null) SportStage.ok(false, "he is fighting"); return d; }
    private static Duel.Fighter other(Duel d) { return d.f[0]; }
    /** straight to the action, the other one waits; set = distance */
    public static void begin(ServerPlayer p, double gap) {
        var d = duel(p); if (d instanceof Bout b) b.pause = 1; else if (d instanceof KarateMatch k) { k.pause = 1; k.f[1].points = k.f[0].points = 0; } else if (d instanceof JudoMatch j) j.pause = 1;
        other(d).idle = true;
        apart(p, gap);
    }
    public static void apart(ServerPlayer p, double gap) { var d = duel(p); d.place(0, d.centre.add(-gap / 2, 0, 0)); d.place(1, d.centre.add(gap / 2, 0, 0)); }
    public static void hit(ServerPlayer p, int what, int dir) { duel(p).act(0, what, dir); }
    public static void weak(ServerPlayer p, boolean me) { duel(p).f[me ? 1 : 0].hp = 2; }
    public static void open(ServerPlayer p) { var d = duel(p); d.f[0].balance = 5; d.f[1].busy = 0; }
    public static void free(ServerPlayer p) { other(duel(p)).idle = false; }
    public static String tell(ServerPlayer p) { var d = duel(p); return d.f[1].hp + "/" + d.f[0].hp + " " + d.f[1].said + (d instanceof Bout b ? " landed " + b.landed + " parried " + b.parried + " longest " + b.longest : d instanceof KarateMatch k ? " points " + k.f[1].points + "-" + k.f[0].points + " swept " + k.swept + " parried " + k.parried : d instanceof Kata k ? " kata " + k.clean + "/" + k.steps() + " mark " + k.mark : " throws " + ((JudoMatch) d).throwsMade); }
    public static volatile int beat = -1, key = -1;
    /** what the form asks for now */
    public static void form(ServerPlayer p) { var o = Dojo.open(); var d = o == null ? null : o.of(p); if (d instanceof Kata k && k.over == 0) { var v = k.view(1); beat = v[13] == 1 || v[1] != Duel.GRIP ? -1 : v[14]; key = v[12]; } else beat = -1; }
    private DuelStage() {}
}
