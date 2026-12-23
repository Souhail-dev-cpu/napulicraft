package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;

/** Photo tour of the ring and the mat, played with the real buttons. */
public final class DuelTour {
    private record Act(int at, Runnable what) {}
    private static final List<Act> SCRIPT = new ArrayList<>();
    private static final List<int[]> SHOTS = new ArrayList<>();
    private static final List<String> NAMES = new ArrayList<>();
    private static int end;
    private static void photo(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, "reale-lotta_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {}); }
    private static void click(KeyMapping k) { KeyMapping.click(KeyMappingHelper.getBoundKeyOf(k)); }

    public static boolean run(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server) {
        if (t == 0) write(mc, server);
        for (var a : SCRIPT) if (a.at == t) a.what.run();
        for (int i = 0; i < SHOTS.size(); i++) { var s = SHOTS.get(i); if (t >= s[0] && t <= s[1] && (t - s[0]) % s[2] == 0) photo(mc, NAMES.get(i) + "_" + String.format("%03d", t - s[0])); }
        return t > end;
    }
    private static boolean pressed;
    private static int now;
    private static void then(int after, Runnable what) { now += after; SCRIPT.add(new Act(now, what)); }
    private static void shots(String name, int from, int to, int every) { NAMES.add(name); SHOTS.add(new int[] {now + from, now + to, every}); }
    private static void write(Minecraft mc, Consumer<Consumer<ServerPlayer>> server) {
        var o = mc.options; String only = System.getenv("NAPULI_LOTTA");
        now = 0;
        then(0, () -> server.accept(DuelStage::arrive));
        now = 330;
        if (only == null) {
            for (int i = 0; i < 4; i++) { int k = i; then(i == 0 ? 0 : 20, () -> server.accept(p -> DuelStage.see(p, k))); shots("luogo" + i, 14, 14, 1); }
            now += 30;
        }
        then(5, () -> server.accept(DuelStage::near));
        then(4, () -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
        if (only == null) { then(20, () -> server.accept(DuelStage::menu)); shots("maestro", 12, 12, 1); then(16, () -> mc.setScreenAndShow(null)); }
        for (var art : new String[] {"boxe", "kickboxing"}) {
            if (only != null && !only.equals(art)) continue;
            then(20, () -> mc.player.connection.sendCommand(art)); shots(art + "_inizio", 20, 20, 1);
            // a four blow combination, then the finishers
            boolean kick = art.equals("kickboxing");
            String[] series = kick ? new String[] {"LLLH", "HH", "LH", "LLH"} : new String[] {"LLLH", "LLH", "LH", "HLH"};
            then(30, () -> server.accept(p -> DuelStage.begin(p, 1.3)));
            for (var s : series) {
                then(26, () -> server.accept(p -> DuelStage.apart(p, 1.3))); now += 4; shots(art + "_" + s, 4, 12 * s.length() + 14, 2);
                for (char c : s.toCharArray()) then(c == s.charAt(0) && s.indexOf(c) == 0 ? 6 : 9, () -> click(c == 'L' ? o.keyAttack : o.keyUse));
                now += 24;
            }
            // the guard, held and then in time; the dodge
            then(20, () -> { server.accept(p -> DuelStage.apart(p, 1.3)); o.keyShift.setDown(true); }); shots(art + "_guardia", 10, 26, 2);
            then(12, () -> server.accept(p -> DuelStage.hit(p, 1, 0))); then(18, () -> o.keyShift.setDown(false));
            then(14, () -> server.accept(p -> { DuelStage.apart(p, 1.3); DuelStage.hit(p, 1, 0); })); shots(art + "_parata", 0, 24, 2); then(2, () -> o.keyShift.setDown(true)); then(8, () -> o.keyShift.setDown(false));
            then(26, () -> server.accept(p -> { DuelStage.apart(p, 1.3); DuelStage.hit(p, 0, 0); })); shots(art + "_schivata", 0, 14, 2); then(1, () -> { o.keyRight.setDown(true); o.keyJump.setDown(true); }); then(3, () -> { o.keyRight.setDown(false); o.keyJump.setDown(false); });
            then(24, () -> server.accept(p -> { DuelStage.apart(p, 1.3); DuelStage.weak(p, kick); if (kick) DuelStage.hit(p, 1, 0); })); then(5, () -> { if (!kick) click(o.keyUse); }); shots(art + "_ko", 0, 60, 3);
            if (kick) for (int i = 0; i < 16; i++) then(3, () -> click(o.keyAttack)); else now += 48;
            shots(art + "_su", 0, 24, 4);
            then(40, () -> server.accept(p -> Napuli.LOGGER.info("[REALTEST] {}: {}", art, DuelStage.tell(p)))); then(2, () -> server.accept(DuelStage::free)); shots(art + "_vero", 20, 160, 10);
            then(170, () -> mc.player.connection.sendCommand(art + " esci"));
        }
        if (only == null || only.equals("judo")) {
            int[] dirs = {1, 2, 3};
            for (int d : dirs) {
                then(24, () -> mc.player.connection.sendCommand("judo"));
                then(16, () -> server.accept(p -> DuelStage.begin(p, 1.1))); if (d == 1) shots("judo_presa", 8, 40, 3);
                then(12, () -> click(o.keyAttack));
                then(20, () -> click(o.keyAttack));
                then(16, () -> server.accept(DuelStage::open));
                var key = d == 1 ? o.keyUp : d == 2 ? o.keyDown : o.keyLeft;
                then(2, () -> key.setDown(true)); then(2, () -> click(o.keyUse)); shots("judo_" + (d == 1 ? "osoto" : d == 2 ? "seoi" : "spazzata"), 0, 34, 1); then(3, () -> key.setDown(false));
                shots("judo_fine" + d, 90, 90, 1);
                then(100, () -> server.accept(p -> Napuli.LOGGER.info("[REALTEST] judo {}: {}", d, DuelStage.tell(p)))); then(2, () -> mc.player.connection.sendCommand("judo esci"));
            }
        }
        if (only == null || only.equals("karate")) {
            then(24, () -> mc.player.connection.sendCommand("karate")); shots("karate_saluto", 20, 44, 6);
            then(50, () -> server.accept(p -> DuelStage.begin(p, 1.6)));
            for (var s : new String[] {"LL", "H", "LLH", "HH", "LLLL"}) {
                then(80, () -> server.accept(p -> DuelStage.begin(p, 1.5))); shots("karate_" + s, 6, 14 * s.length() + 30, 2);
                for (char c : s.toCharArray()) then(c == s.charAt(0) && s.indexOf(c) == 0 ? 8 : 9, () -> click(c == 'L' ? o.keyAttack : o.keyUse));
                now += 16; then(2, () -> server.accept(p -> Napuli.LOGGER.info("[REALTEST] karate {}: {}", s, DuelStage.tell(p))));
            }
            then(90, () -> server.accept(p -> { DuelStage.begin(p, 1.5); DuelStage.hit(p, 0, 0); })); shots("karate_parata", 0, 24, 2); then(1, () -> o.keyShift.setDown(true)); then(8, () -> o.keyShift.setDown(false));
            then(30, () -> mc.player.connection.sendCommand("karate esci")); then(20, () -> mc.player.connection.sendCommand("karate"));
            then(40, () -> server.accept(p -> { DuelStage.begin(p, 2.4); DuelStage.free(p); })); shots("karate_vero", 10, 330, 8);
            for (int i = 0; i < 14; i++) { int k = i; then(24, () -> click(k % 3 == 1 ? o.keyUse : o.keyAttack)); }
            then(20, () -> server.accept(p -> Napuli.LOGGER.info("[REALTEST] karate: {}", DuelStage.tell(p)))); then(2, () -> mc.player.connection.sendCommand("karate esci"));
        }
        if (only == null || only.equals("kata")) {
            then(24, () -> mc.player.connection.sendCommand("kata")); shots("kata", 90, 760, 10); int from = now;
            for (int i = 20; i < 760; i++) SCRIPT.add(new Act(from + i, () -> { server.accept(DuelStage::form); int b = DuelStage.beat; if (b < 0) pressed = false; else if (b > 430 && !pressed) { pressed = true; int k = DuelStage.key; if (k == 2) o.keyShift.setDown(true); else click(k == 0 ? o.keyAttack : o.keyUse); } else if (b > 600 || b < 300) o.keyShift.setDown(false); }));
            now += 760; then(5, () -> server.accept(p -> Napuli.LOGGER.info("[REALTEST] kata: {}", DuelStage.tell(p)))); shots("kata_voto", 0, 0, 1); then(2, () -> { o.keyShift.setDown(false); mc.player.connection.sendCommand("kata esci"); });
        }
        end = now + 20;
    }
    private DuelTour() {}
}
