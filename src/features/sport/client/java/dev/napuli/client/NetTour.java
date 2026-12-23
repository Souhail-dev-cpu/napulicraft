package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Photo tour of volleyball and tennis: the locals first, then a match played with the real buttons. */
public final class NetTour {
    private record Act(int at, Runnable what) {}
    private static final List<Act> SCRIPT = new ArrayList<>();
    private static final List<int[]> SHOTS = new ArrayList<>();
    private static final List<String> NAMES = new ArrayList<>();
    private static int now, end; private static boolean playing, pressed; private static int shot, near;
    private static void click(KeyMapping k) { KeyMapping.click(KeyMappingHelper.getBoundKeyOf(k)); }
    private static void then(int after, Runnable what) { now += after; SCRIPT.add(new Act(now, what)); }
    private static void shots(String name, int from, int to, int every) { NAMES.add(name); SHOTS.add(new int[] {now + from, now + to, every}); }
    private static void photo(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, "reale-" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {}); }

    public static boolean run(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server, String sport) {
        if (t == 0) write(mc, server, sport);
        for (var a : SCRIPT) if (a.at == t) a.what.run();
        if (playing) play(mc, server, sport);
        for (int i = 0; i < SHOTS.size(); i++) { var s = SHOTS.get(i); if (t >= s[0] && t <= s[1] && (t - s[0]) % s[2] == 0) photo(mc, sport + "_" + NAMES.get(i) + "_" + String.format("%03d", t - s[0])); }
        return t > end;
    }
    /** runs to the ring and presses in time */
    private static void play(Minecraft mc, Consumer<Consumer<ServerPlayer>> server, String sport) {
        server.accept(NetStage::think);
        var p = mc.player; var goal = NetStage.goal; if (goal == null || NetStage.look == null) return;
        p.setYRot((float) Math.toDegrees(Math.atan2(-NetStage.look.x, NetStage.look.z))); p.setXRot(10);
        var d = new Vec3(goal.x - p.getX(), 0, goal.z - p.getZ()); double far = d.horizontalDistance();
        if (far > .08) { double v = Math.min(.25, far); p.setPos(p.getX() + d.x / far * v, p.getY(), p.getZ() + d.z / far * v); }
        if (NetStage.kind == 2 && NetStage.left < 13 || NetStage.moment == 2) near = 20;
        if (near > 0 && --near % 2 == 0 && shot < 90) photo(mc, sport + "_azione_" + String.format("%03d", shot++));
        if (NetStage.moment == 1 && NetStage.toss < 0 && !pressed) { pressed = true; click(mc.options.keyAttack); }
        else if (NetStage.moment == 2) { if (NetStage.toss == 9 || NetStage.toss == 10) { if (pressed) { click(mc.options.keyAttack); pressed = false; } } }
        else if (NetStage.moment == 4) { if (!pressed && NetStage.left <= 7) { pressed = true; click(NetStage.kind == 2 && sport.equals("pallavolo") ? mc.options.keyUse : mc.options.keyAttack); } }
        else pressed = false;
    }
    private static void write(Minecraft mc, Consumer<Consumer<ServerPlayer>> server, String sport) {
        now = 0; then(0, () -> server.accept(p -> NetStage.arrive(p, sport.toUpperCase(Locale.ROOT)))); now = 330;
        for (int i = 0; i < 4; i++) { int k = i; then(i == 0 ? 0 : 20, () -> server.accept(p -> NetStage.see(p, k))); shots("campo" + i, 16, i == 1 ? 100 : 16, 3); if (i == 1) now += 90; }
        for (int m = 0; m < (sport.equals("tennis") ? 1 : 2); m++) { int who = m; now += 20; shots("vicino" + m, 4, 200, 2); for (int i = 0; i <= 200; i++) { SCRIPT.add(new Act(now + i, () -> server.accept(p -> NetStage.follow(p, who)))); } now += 200; }
        then(40, () -> server.accept(NetStage::near)); then(5, () -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
        then(20, () -> mc.player.connection.sendCommand(sport)); then(20, () -> playing = true);
        shots("mio", 20, 420, 4); now += 1500; shots("dopo", 0, 100, 10);
        then(100, () -> server.accept(p -> Napuli.LOGGER.info("[REALTEST] {}: {}", sport, NetStage.tell(p)))); then(2, () -> playing = false); then(2, () -> mc.player.connection.sendCommand(sport + " esci")); shots("fine", 30, 30, 1); now += 40; end = now;
    }
    private NetTour() {}
}
