package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import java.util.function.*;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Photo tour of the teams: the halls, the pages, then try-outs, exercises and matches played with the real keys. */
public final class SquadsTour {
    /** begins with what, goes on while the time has not passed or until is false, takes a photo every so many ticks */
    private record Step(String name, Runnable what, int least, int most, BooleanSupplier until, int every) {}
    private static final List<Step> STEPS = new ArrayList<>(); private static int index, since; private static boolean robot; private static final Map<KeyMapping, Integer> HELD = new HashMap<>(); private static int cool, near;
    private static void photo(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, "reale-squadre_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {}); }
    private static void add(String name, int ticks, int every, Runnable what) { STEPS.add(new Step(name, what, ticks, ticks, () -> true, every)); }
    private static void until(String name, int most, int every, BooleanSupplier until, Runnable what) { STEPS.add(new Step(name, what, 5, most, until, every)); }
    private static void press(KeyMapping k, int ticks) { k.setDown(true); HELD.put(k, ticks); }
    private static void click(KeyMapping k) { KeyMapping.click(KeyMappingHelper.getBoundKeyOf(k)); }

    public static boolean run(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server) {
        if (t == 0) write(mc, server, System.getenv().getOrDefault("NAPULI_SQUADRE", "tutto"));
        HELD.entrySet().removeIf(e -> { if (e.getValue() > 0) { e.setValue(e.getValue() - 1); return false; } e.getKey().setDown(false); return true; });
        server.accept(p -> SquadsStage.check()); if (robot) play(mc, server); if (index < STEPS.size() && STEPS.get(index).name.startsWith("giu") && since % 3 == 0) Napuli.LOGGER.info("[REALTEST] at {} moves {} wall {} ground {}", mc.player.position(), mc.player.getDeltaMovement(), mc.player.horizontalCollision, mc.player.onGround());
        if (index >= STEPS.size()) return true; var s = STEPS.get(index); if (since == 0) { Napuli.LOGGER.info("[REALTEST] step {}", s.name); s.what.run(); }
        since++; if (s.every > 0 && since % s.every == 0) photo(mc, s.name + "_" + String.format("%03d", since / s.every));
        if (since >= s.least && (s.until.getAsBoolean() || since >= s.most)) { if (s.every < 0) photo(mc, s.name); since = 0; index++; } return false;
    }
    private static void play(Minecraft mc, Consumer<Consumer<ServerPlayer>> server) {
        server.accept(SquadsStage::think); var p = mc.player; var goal = SquadsStage.goal; var look = SquadsStage.look; if (goal == null || look == null || mc.gui.screen() != null) return; if (cool > 0) cool--; if (near > 0) near--;
        p.setYRot((float) Math.toDegrees(Math.atan2(-look.x, look.z))); p.setXRot(12); var d = new Vec3(goal.x - p.getX(), 0, goal.z - p.getZ()); double far = d.horizontalDistance(); int moment = SquadsStage.moment;
        if (HoopsClient.playing()) {
            if (far > .15 && moment != 3) { double v = Math.min(.23, far); p.setPos(p.getX() + d.x / far * v, p.getY(), p.getZ() + d.z / far * v); }
            if (cool > 0) return;
            if (moment == 0) { if (SquadsStage.passing) { press(FootballControlsClient.PASS, 2); cool = 14; } else if (SquadsStage.range < 6.6 && far < 2.4 || SquadsStage.range < 2) { press(FootballControlsClient.SHOOT, 8); cool = 34; } else if (SquadsStage.gap < 1.1 && p.tickCount % 3 == 0) { press(FootballControlsClient.PASS, 2); cool = 14; } }
            else if (moment == 5 && p.tickCount % 60 == 0) { press(FootballControlsClient.PASS, 2); cool = 10; }
            else if (moment == 1 && p.tickCount % 37 == 0) { press(FootballControlsClient.INTERCEPT, 2); cool = 20; }
        } else if (NetClient.playing()) {
            if (far > .08) { double v = Math.min(.25, far); p.setPos(p.getX() + d.x / far * v, p.getY(), p.getZ() + d.z / far * v); }
            if (moment == 1 && SquadsStage.toss < 0 && cool == 0) { click(mc.options.keyAttack); cool = 30; } else if (moment == 2 && (SquadsStage.toss == 9 || SquadsStage.toss == 10) && near == 0) { click(mc.options.keyAttack); near = 20; }
            else if (moment == 4 && SquadsStage.left <= 7 && cool == 0) { click(SquadsStage.kind == 2 ? mc.options.keyUse : mc.options.keyAttack); cool = 12; }
        }
    }
    private static void hall(Consumer<Consumer<ServerPlayer>> server, String id, double[]... views) {
        if (!System.getenv().getOrDefault("NAPULI_SALA", id).contains(id)) return; until("cantiere", 2400, 0, () -> SquadsStage.ready, () -> server.accept(p -> SquadsStage.go(p, id))); add("attesa", 160, 0, () -> {}); int n = 0;
        for (var v : views) add(id.toLowerCase(Locale.ROOT) + n++, 30, -1, () -> server.accept(p -> SquadsStage.see(p, v[0], v[1], v[2], v[3], v[4], v[5])));
        add(id.toLowerCase(Locale.ROOT) + "_attrezzi", 30, -1, () -> server.accept(SquadsStage::gym)); add(id.toLowerCase(Locale.ROOT) + "_porta", 60, -1, () -> server.accept(SquadsStage::door));
    }
    private static void page(Minecraft mc, String name, String command) { add(name, 25, -1, () -> mc.player.connection.sendCommand(command)); }
    private static void close(Minecraft mc) { add("chiudi", 4, 0, () -> mc.gui.setScreen(null)); }
    private static void match(Minecraft mc, Consumer<Consumer<ServerPlayer>> server, String name, String command, int most, int every) {
        add("entra", 30, 0, () -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); server.accept(SquadsStage::in); }); add("comando", 40, 0, () -> mc.player.connection.sendCommand(command));
        until(name, most, every, () -> !HoopsClient.playing() && !NetClient.playing(), () -> robot = true); add(name + "_fine", 40, 10, () -> server.accept(p -> SquadsStage.tell(name))); add("esci", 20, 0, () -> { robot = false; mc.player.connection.sendCommand("squadra esci"); });
    }
    private static void write(Minecraft mc, Consumer<Consumer<ServerPlayer>> server, String only) {
        boolean all = only.equals("tutto");
        if (all || only.contains("sale")) {
            hall(server, "PALABARBUTO", new double[] {-16, 7.5, -19, 0, 1, 0}, new double[] {-9, 2.2, 9.5, 2, 1.4, 0}, new double[] {10, 1.7, 0, 0, 1.4, 0}, new double[] {4, 1.8, 6, 3, 3, 16});
            hall(server, "BARBUTO_OVEST", new double[] {-12, 4.2, -6, 0, 1.2, 0}, new double[] {-5, 1.8, 6, 1, 1.4, 0}); hall(server, "CAMALDOLI", new double[] {-15, 5.5, -8, 0, 1, 0}, new double[] {3, 1.8, 8, 7, 1.6, 0});
            hall(server, "MUGNANO", new double[] {-15, 5.5, -8, 0, 1, 0}); hall(server, "CANGIANI", new double[] {-10.5, 4.6, -5, 0, 1, 0});
        }
        if (only.contains("corpo")) {
            until("cantiere", 2400, 0, () -> SquadsStage.ready, () -> server.accept(p -> SquadsStage.go(p, "CAMALDOLI"))); add("attesa", 120, 0, () -> {}); add("via", 3, 0, () -> server.accept(p -> SquadsStage.clear())); add("fisici", 14, -1, () -> server.accept(SquadsStage::bodies));
            add("davanti", 5, 0, () -> { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); server.accept(SquadsStage::alone); });
            int[][] all5 = {{4, 0}, {20, 0}, {45, 0}, {65, 0}, {84, 0}, {12, 90}, {45, 90}}; for (var b : all5) add("corpo_" + b[0] + "_" + b[1], 130, -1, () -> { server.accept(p -> SquadsStage.body(p, b[0], b[1])); mc.player.setYBodyRot(mc.player.getYRot() + 46); });
            add("maglia", 130, -1, () -> server.accept(p -> { SquadsStage.body(p, 78, 0); SquadsStage.shirt(p); }));
            add("dietro", 5, 0, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK)); add("cammina", 26, 6, () -> press(mc.options.keyUp, 24));
            add("palla", 60, 0, () -> server.accept(p -> { SquadsStage.alone(p); SquadsStage.body(p, 95, 0); })); add("rotola", 64, 4, () -> { mc.player.setYRot(mc.player.getYRot() + 90); press(mc.options.keyUp, 60); }); add("fermo", 50, 10, () -> {});
            add("magro", 60, 0, () -> { server.accept(p -> { SquadsStage.slope(p); SquadsStage.body(p, 20, 0); }); }); add("giu_a_piedi", 90, 15, () -> press(mc.options.keyUp, 88)); add("ingrassa", 5, 0, () -> server.accept(p -> SquadsStage.body(p, 95, 0))); add("discesa", 60, 0, () -> server.accept(SquadsStage::slope)); add("giu", 90, 5, () -> press(mc.options.keyUp, 88)); add("hud", 20, -1, () -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); }); page(mc, "p_corpo", "corpo"); page(mc, "p_fisico", "corpo scegli"); page(mc, "p_rosa", "squadra rosa b_camaldoli"); close(mc);
        }
        if (only.contains("sopra")) for (var id : new String[] {"PALABARBUTO", "CAMALDOLI"}) {
            until("cantiere", 2400, 0, () -> SquadsStage.ready, () -> server.accept(p -> SquadsStage.go(p, id))); add("attesa", 120, 0, () -> {}); boolean big = id.equals("PALABARBUTO");
            add("sopra_" + id.toLowerCase(Locale.ROOT), 700, 25, () -> server.accept(p -> SquadsStage.see(p, big ? -2 : -14, big ? 12.4 : 6.5, big ? -9 : -7.5, 1, 0, 0)));
        }
        if (all || only.contains("pagine")) {
            until("cantiere", 2400, 0, () -> SquadsStage.ready, () -> server.accept(p -> SquadsStage.go(p, "CAMALDOLI"))); add("entra", 60, 0, () -> server.accept(SquadsStage::in));
            page(mc, "p_squadre", "squadra"); page(mc, "p_basket", "squadra sport basket"); page(mc, "p_ruolo_basket", "squadra provino basket b_camaldoli"); page(mc, "p_ruolo_volley", "squadra provino pallavolo v_cangiani"); page(mc, "p_ruolo_calcio", "squadra provino calcio partenope");
            page(mc, "p_calendario", "squadra calendario basket A"); page(mc, "p_classifica", "squadra classifica pallavolo A"); add("tessera", 5, 0, () -> server.accept(p -> SquadsStage.member(p, "b_camaldoli", 1))); page(mc, "p_mia", "squadra sport basket"); page(mc, "p_allenamento", "squadra allenamento basket"); page(mc, "p_mio_calendario", "squadra calendario basket C"); close(mc);
        }
        if (all || only.contains("provino")) { until("cantiere", 2400, 0, () -> SquadsStage.ready, () -> server.accept(p -> SquadsStage.go(p, "MUGNANO"))); match(mc, server, "provino_basket", "squadra provino basket b_mugnano 1", 3600, 40);
            until("cantiere", 2400, 0, () -> SquadsStage.ready, () -> server.accept(p -> SquadsStage.go(p, "CANGIANI"))); match(mc, server, "provino_volley", "squadra provino pallavolo v_cangiani 0", 3600, 40); }
        if (all || only.contains("allena")) { until("cantiere", 2400, 0, () -> SquadsStage.ready, () -> server.accept(p -> { SquadsStage.member(p, "b_camaldoli", 1); SquadsStage.go(p, "CAMALDOLI"); })); for (int i : new int[] {0, 2, 3}) match(mc, server, "esercizio" + i, "squadra allenamento basket " + i, 1700, 40); }
        if (all || only.contains("calcio")) ground(mc, server);
        if (all || only.contains("partita")) { until("cantiere", 2400, 0, () -> SquadsStage.ready, () -> server.accept(p -> { SquadsStage.member(p, "b_napoli", 1); SquadsStage.go(p, "PALABARBUTO"); })); match(mc, server, "partita", "squadra partita basket", 5000, 40); }
    }
    private static void ground(Minecraft mc, Consumer<Consumer<ServerPlayer>> server) {
        add("campo", 200, 0, () -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); server.accept(SquadsStage::football); });
        for (var c : new String[][] {{"ut_hub", ""}, {"ut_rosa", " rosa"}, {"ut_automatica", " automatica"}, {"ut_stagioni", " stagioni"}, {"ut_obiettivi", " obiettivi"}, {"ut_doppioni", " doppioni"}, {"ut_con_chi", " campo stagione"}}) page(mc, c[0], "ultimateteam" + c[1]);
        close(mc); add("ut_partita", 500, 50, () -> mc.player.connection.sendCommand("ultimateteam campo stagione 10")); add("esci", 40, 0, () -> mc.player.connection.sendCommand("calcio esci"));
        add("campo", 60, 0, () -> server.accept(SquadsStage::football)); add("provino_calcio", 500, 100, () -> mc.player.connection.sendCommand("squadra provino calcio partenope 10")); add("provino_calcio_fine", 60, 20, () -> {});
    }
    private SquadsTour() {}
}
