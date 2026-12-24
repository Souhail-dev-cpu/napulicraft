package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;

/** Photo tour of the feasts, the sea, the animals, the bicycles and the rest: one view for each, novita_feste, novita_mare… */
public final class NovitaTour {
    private record Step(String name, Runnable what, int ticks, int every, BooleanSupplier until) {}
    private static final List<Step> STEPS = new ArrayList<>(); private static int index, since; private static Minecraft mc; private static Consumer<Consumer<ServerPlayer>> server;
    private static void photo(String name) { Screenshot.grab(mc.gameDirectory, "reale-novita_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {}); }
    /** every 0: no photo; below 0: one at the end; above: one every so many ticks */
    static void add(String name, int ticks, int every, Consumer<ServerPlayer> what) { STEPS.add(new Step(name, () -> server.accept(what), ticks, every, () -> false)); }
    static void client(String name, int ticks, int every, Runnable what) { STEPS.add(new Step(name, what, ticks, every, () -> false)); }
    static void until(String name, int most, int every, BooleanSupplier until, Runnable what) { STEPS.add(new Step(name, what, most, every, until)); }
    static void command(String name, String c) { client(name, 30, -1, () -> mc.player.connection.sendCommand(c)); }
    static void close() { client("chiudi", 4, 0, () -> mc.gui.setScreen(null)); }
    static void hud(boolean on) { client("hud", 2, 0, () -> { if (mc.gui.hud.isHidden() == on) mc.gui.hud.toggle(); }); }
    static void see(String name, int wait, double x, double up, double z, double tx, double tup, double tz) { add(name, wait, -1, p -> NovitaStage.look(p, x, up, z, tx, tup, tz)); }

    public static boolean run(Minecraft client, int t, Consumer<Consumer<ServerPlayer>> to, String only) {
        mc = client; server = to; if (t == 0) { STEPS.clear(); index = since = 0; write(only.contains("_") ? only.substring(only.indexOf('_') + 1) : ""); }
        if (index >= STEPS.size()) return true; var s = STEPS.get(index); if (since == 0) { Napuli.LOGGER.info("[REALTEST] step {}", s.name); s.what.run(); }
        since++; if (s.every > 0 && since % s.every == 0) photo(s.name + "_" + String.format("%02d", since / s.every));
        if (since >= s.ticks || since > 5 && s.until.getAsBoolean()) { if (s.every < 0) photo(s.name); if (s.every != 0) server.accept(p -> NovitaStage.tell(p, s.name)); since = 0; index++; }
        return false;
    }
    private static void write(String only) {
        if (only.isEmpty() || only.equals("feste")) feste();
        if (only.isEmpty() || only.equals("mare")) mare();
        if (only.isEmpty() || only.equals("barbiere")) barbiere();
        if (only.isEmpty() || only.equals("animali")) animali();
        if (only.isEmpty() || only.equals("bici")) bici();
        if (only.isEmpty() || only.equals("patente")) patente();
        if (only.isEmpty() || only.equals("matrimonio")) matrimonio();
        if (only.isEmpty() || only.equals("bradisismo")) bradisismo();
        if (only.isEmpty() || only.equals("rifiuti")) rifiuti();
        if (only.isEmpty() || only.equals("androni")) androni();
        if (only.equals("cammina")) camminate();
        if (only.equals("fps")) fps();
    }
    /** follows the navigator of the phone with the keys, as a player would; true on arrival */
    private static boolean follow() {
        server.accept(NovitaStage::guide); var to = NovitaStage.next; if (NovitaStage.there || to == null) { mc.options.keyUp.setDown(false); mc.options.keyJump.setDown(false); return NovitaStage.there; }
        var me = mc.player.position(); mc.player.setYRot((float) Math.toDegrees(Math.atan2(-(to.x - me.x), to.z - me.z))); mc.player.setXRot(4); mc.options.keyUp.setDown(true); mc.options.keyJump.setDown(to.y > me.y + .6 && mc.player.onGround()); return false;
    }
    private static void androni() {
        hud(false); add("prepara", 5, 0, p -> { NovitaStage.date(p, 100, 5200); NovitaStage.money(p, 400); });
        for (var unit : List.of("corte", "terrazza", "forno")) {
            add("andr_" + unit + "_cortile", 260, -1, p -> NovitaStage.androne(p, unit, 0)); add("andr_" + unit + "_dentro", 60, -1, p -> NovitaStage.androne(p, unit, 1)); add("andr_" + unit + "_strada", 80, -1, p -> NovitaStage.androne(p, unit, 2));
        }
        for (int i : new int[] {300, 700, 1100, 1500}) { add("andr_" + i + "_strada", 280, -1, p -> NovitaStage.androne(p, i, 2)); add("andr_" + i + "_dentro", 50, -1, p -> NovitaStage.androne(p, i, 1)); }
        camminate();
    }
    /** from two homes on a courtyard, and from the office where a player was shut in, to the employment centre */
    private static void camminate() {
        hud(true);
        for (var from : List.of("terrazza", "ufficio", "corte")) { add("carica_" + from, 260, 0, p -> NovitaStage.androne(p, from.equals("ufficio") ? "corte" : from, 0)); add("parte_" + from, 40, 0, p -> NovitaStage.leave(p, from)); until("andr_cammina_" + from, 3600, 60, NovitaTour::follow, () -> {}); add("andr_arrivo_" + from, 20, -1, p -> NovitaStage.arrived(p, from)); }
        client("ferma", 2, 0, () -> { mc.options.keyUp.setDown(false); mc.options.keyJump.setDown(false); });
    }
    private static void measure(String name, int ticks, Runnable first) { client(name, ticks, 0, () -> { NovitaPerf.start(mc); first.run(); }); client("fine_" + name, 2, 0, () -> NovitaPerf.stop(name)); }
    /** the settings of an ordinary player, no limit to the frames: arrival in a new city, a tennis match, a crowded street, a fast journey */
    private static void fps() {
        client("impostazioni", 5, 0, () -> { var o = mc.options; o.renderDistance().set(16); o.simulationDistance().set(12); o.enableVsync().set(false); o.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED); o.framerateLimit().set(260); if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
        measure("arrivo", 700, () -> server.accept(p -> { p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); NovitaStage.leave(p, "terrazza"); }));
        measure("casa", 400, () -> {});
        add("tennis_va", 500, 0, p -> NetStage.arrive(p, "TENNIS")); add("tennis_campo", 60, 0, NetStage::near);
        measure("tennis", 900, () -> mc.player.connection.sendCommand("tennis")); // a pause, or a server that stands still, is not the end of the match
        client("pausa", 60, -1, () -> mc.gui.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true)));
        client("tennis_dopo_pausa", 3, 1, () -> { if (!NetClient.playing()) throw new IllegalStateException("The pause ended the match"); mc.gui.setScreen(null); if (mc.options.getCameraType().isFirstPerson()) throw new IllegalStateException("The camera left the match"); });
        client("tennis_continua", 30, -1, () -> { if (!NetClient.playing()) throw new IllegalStateException("The match did not go on"); });
        client("tennis_esci", 40, -1, () -> mc.player.connection.sendCommand("tennis esci"));
        client("tennis_finito", 5, -1, () -> { if (NetClient.playing()) throw new IllegalStateException("The match never ends on the screen"); });
        add("toledo_va", 500, 0, p -> { p.setGameMode(net.minecraft.world.level.GameType.CREATIVE); NovitaStage.stand(p, -8, -420, -8, -520); }); measure("toledo", 600, () -> {}); add("toledo_foto", 5, -1, p -> {});
        measure("viaggio", 1000, () -> { server.accept(p -> { p.getAbilities().flying = true; p.getAbilities().setFlyingSpeed(.05f); p.onUpdateAbilities(); p.teleportTo(p.level(), p.getX(), 150, p.getZ(), Set.of(), 90, 25, true); }); mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); });
        client("fermo", 5, -1, () -> { mc.options.keyUp.setDown(false); mc.options.keySprint.setDown(false); });
    }
    private static void feste() {
        hud(false); add("prepara", 5, 0, p -> { NovitaStage.feast(p, "capodanno"); NovitaStage.money(p, 100); NovitaStage.time(p, 13500); });
        add("feste_luci_vicolo", 320, -1, p -> { var l = NovitaStage.light(p, -10, -368); double a = Math.toRadians(l[2]), nx = -Math.sin(a), nz = Math.cos(a); var c = NovitaStage.view(l[0], l[1], nx, nz, 14); NovitaStage.look(p, c[0], 2.2, c[1], l[0], 4.4, l[1]); });
        add("feste_presepi", 260, -1, p -> { NovitaStage.time(p, 9000); var s = NovitaStage.stall(6); NovitaStage.look(p, s[0] + s[2] * 5 + s[3] * 3, 2, s[1] + s[3] * 5 - s[2] * 3, s[0], 1.2, s[1]); });
        add("feste_banco", 40, -1, p -> { var s = NovitaStage.stall(6); NovitaStage.look(p, s[0] + s[2] * 3.4, 1.7, s[1] + s[3] * 3.4, s[0], 1.1, s[1]); });
        add("feste_albero", 260, -1, p -> { NovitaStage.time(p, 13800); var t = NovitaStage.tree(); NovitaStage.look(p, t.x + 13, 3, t.z + 13, t.x, 4.2, t.z); });
        for (int i = 0; i < 2; i++) { int k = i; add("feste_tavola" + i, 280, -1, p -> { NovitaStage.time(p, 14000); var t = NovitaStage.table(k); NovitaStage.look(p, t.x + 5.5, 3.2, t.z + 5.5, t.x, .8, t.z); }); add("feste_tavola_vicino" + i, 50, -1, p -> { var t = NovitaStage.table(k); NovitaStage.look(p, t.x + 2.4, 2, t.z + 2.6, t.x - .8, .8, t.z); }); }
        add("a_tavola", 60, 0, p -> { var t = NovitaStage.table(1); NovitaStage.stand(p, t.x + 1.9, t.z + 5, t.x, t.z); }); hud(true);
        client("menu_tavola", 30, -1, () -> mc.player.connection.sendCommand("feste tavola menu")); close(); client("mangia", 60, -1, () -> mc.player.connection.sendCommand("feste tavola mangia"));
        client("tombola", 420, 140, () -> mc.player.connection.sendCommand("feste tavola tombola3")); client("tombola_auto", 700, 230, () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new Tombola.Act(Tombola.AUTO, 0))); client("tombola_via", 6, 0, () -> mc.gui.screen().onClose());
        command("feste_pagina", "feste"); close(); hud(false);
        add("feste_concerto", 300, -1, p -> { NovitaStage.time(p, 17200); var c = NovitaStage.stage(); NovitaStage.look(p, c.x - 24, 4.5, c.z + 8, c.x, 3, c.z); });
        add("feste_palco", 60, 30, p -> { var c = NovitaStage.stage(); NovitaStage.look(p, c.x - 9, 3.4, c.z - 4, c.x, 2.4, c.z); });
        add("feste_conto", 280, 70, p -> { NovitaStage.time(p, 17780); NovitaStage.run(p, true); var c = NovitaStage.stage(); NovitaStage.look(p, c.x - 30, 5, c.z + 6, c.x, 8, c.z); });
        add("feste_fuochi_golfo", 300, 60, p -> { double x = 120, z = 640; NovitaStage.look(p, x, 14, z, 250, 60, 900); });
        add("feste_botti_vicolo", 700, 100, p -> { var t = NovitaStage.table(0); NovitaStage.look(p, t.x + 16, 2, t.z + 1, t.x - 10, 7, t.z); });
        add("feste_batteria", 160, 40, p -> { NovitaStage.time(p, 14000); var c = NovitaStage.stage(); NovitaStage.look(p, c.x - 60, 2, c.z, c.x - 72, 9, c.z); NovitaStage.battery(p, new net.minecraft.world.phys.Vec3(c.x - 72, NovitaStage.ground(c.x - 72, c.z), c.z)); });
    }
    static void camera(CameraType c) { client("camera", 3, 0, () -> mc.options.setCameraType(c)); }
    static void keys(boolean on) { client("avanti", 2, 0, () -> mc.options.keyUp.setDown(on)); }
    private static void mare() {
        hud(false); add("prepara", 5, 0, p -> { NovitaStage.date(p, 195, 5200); NovitaStage.money(p, 400); });
        for (var id : List.of("elena", "mappatella", "marechiaro", "bagnoli")) { add("mare_" + id, 320, -1, p -> { var b = NovitaStage.beach(id); NovitaStage.look(p, b[0] - b[2] * 26 + b[3] * 12, 9, b[1] - b[3] * 26 - b[2] * 12, b[0] + b[2] * 6, 1, b[1] + b[3] * 6); }); add("mare_" + id + "_vicino", 40, -1, p -> { var b = NovitaStage.beach(id); NovitaStage.look(p, b[4] + b[2] * 5 - b[3] * 5, 2.4, b[5] + b[3] * 5 + b[2] * 5, b[4] - b[2] * 5 + b[3] * 3, .8, b[5] - b[3] * 5 - b[2] * 3); }); }
        add("a_riva", 260, 0, p -> { var b = NovitaStage.beach("elena"); NovitaStage.stand(p, b[4] - b[2] * 3, b[5] - b[3] * 3, b[4], b[5]); }); hud(true); command("mare_menu", "mare"); close();
        client("mare_lettino", 60, -1, () -> mc.player.connection.sendCommand("mare lettino")); add("mare_lettino_accanto", 40, 0, p -> {}); camera(CameraType.THIRD_PERSON_FRONT); client("mare_lettino_fuori", 80, -1, () -> {}); camera(CameraType.THIRD_PERSON_BACK); client("alzati", 10, 0, () -> mc.options.keyShift.setDown(true)); client("alzati", 10, 0, () -> mc.options.keyShift.setDown(false));
        for (var k : List.of("pedalo", "gozzo")) { client("mare_" + k, 60, -1, () -> mc.player.connection.sendCommand("mare noleggio " + k)); close(); keys(true); client("mare_" + k + "_va", 120, 60, () -> {}); keys(false); add("scendi", 10, 0, p -> { var v = p.getVehicle(); p.stopRiding(); if (v != null) v.discard(); var b = NovitaStage.beach("elena"); NovitaStage.stand(p, b[4] - b[2] * 3, b[5] - b[3] * 3, b[4], b[5]); }); client("aspetta", 40, 0, () -> {}); }
        camera(CameraType.FIRST_PERSON); add("tuffo_su", 240, 0, p -> { var b = NovitaStage.beach("marechiaro"); NovitaStage.stand(p, b[4], b[5], b[4] + b[2] * 20, b[5] + b[3] * 20); }); add("mare_tuffo", 90, 30, p -> { var b = NovitaStage.beach("marechiaro"); p.connection.teleport(b[4] + b[2] * 22, 74, b[5] + b[3] * 22, 0, 70); });
    }
    private static void animali() {
        double x = -66.5, z = -1392.5; hud(false); add("prepara", 5, 0, p -> { NovitaStage.date(p, 100, 5200); NovitaStage.money(p, 400); });
        add("animali_canile", 260, -1, p -> { NovitaStage.look(p, -1452.5, 1.0, 392.5, -1456, .4, 396); NovitaStage.kennel(p, -1459, 397); }); add("animali_canile_gatti", 40, -1, p -> NovitaStage.look(p, -1456.5, 1.2, 402.5, -1456, .3, 398)); add("animali_canile_profilo", 40, -1, p -> NovitaStage.look(p, -1461.6, .6, 398, -1457, .4, 397.4));
        for (int i = 0; i < 2; i++) { int k = i; add("animali_randagio" + i, 300, -1, p -> { var s = NovitaStage.stray(x, z, k == 0, k); NovitaStage.look(p, s[0] + 3.5, 1.6, s[1] + 3.5, s[0], .2, s[1]); }); }
        add("animali_motorino", 200, -1, p -> { NovitaStage.look(p, -1454, 1.1, 384.5, -1452, .8, 382.5); NovitaStage.scooterCat(p, -1452, 382.5); });
        add("compagno", 60, 0, p -> { NovitaStage.stand(p, -1470.5, 380.5, -1470.5, 392.5); NovitaStage.pet(p, true, 0, "Zorro"); }); hud(true); command("animali_menu", "animali"); close(); camera(CameraType.THIRD_PERSON_BACK); add("animali_bastone", 200, 25, NovitaStage::stick); camera(CameraType.FIRST_PERSON);
        add("veterinario", 200, 0, p -> NovitaStage.look(p, 169, 2, -1570, 169, 2, -1564)); add("vet_entra", 60, 0, p -> NovitaStage.shop(p, 169, -1570)); add("animali_veterinario", 50, -1, NovitaStage::serve); close();
    }
    private static void bici() {
        hud(false); add("prepara", 5, 0, p -> { NovitaStage.date(p, 164, 4200); NovitaStage.money(p, 60); }); int[] racks = {0, 13, 14, 2};
        for (int i = 0; i < racks.length; i++) { int k = racks[i]; add("bici_rastrelliera" + i, i == 0 ? 320 : 240, -1, p -> { var r = NovitaStage.rack(k); var c = NovitaStage.view(r[0], r[1], -r[3], r[2], 6); NovitaStage.look(p, c[0] + r[2] * 2.5, 1.9, c[1] + r[3] * 2.5, r[0], .5, r[1]); }); }
        camera(CameraType.THIRD_PERSON_BACK); hud(true); add("bici_sali", 80, 0, p -> NovitaStage.ride(p, 1, -1470.5, 369.5, -90)); keys(true); add("bici_va", 90, 15, p -> {}); camera(CameraType.THIRD_PERSON_FRONT); add("bici_va_davanti", 60, 20, p -> {}); keys(false); command("bici_menu", "bici"); close(); camera(CameraType.THIRD_PERSON_BACK);
        add("monopattino_sali", 60, 0, p -> NovitaStage.ride(p, 3, -1470.5, 369.5, -90)); keys(true); add("monopattino_va", 60, 15, p -> {}); camera(CameraType.THIRD_PERSON_FRONT); add("monopattino_va_davanti", 60, 20, p -> {}); keys(false); camera(CameraType.FIRST_PERSON);
    }
    private static void patente() {
        hud(false); add("prepara", 5, 0, p -> { NovitaStage.date(p, 164, 4200); NovitaStage.money(p, 400); }); add("scuola", 200, -1, p -> NovitaStage.look(p, 632, 2, -823, 632, 2, -817)); add("scuola_entra", 60, 0, p -> NovitaStage.shop(p, 632, -823)); hud(true); add("patente_scuola", 50, -1, NovitaStage::serve); close();
        add("patente_quiz", 40, -1, NovitaStage::quiz); add("risposta1", 10, 0, p -> { NovitaStage.answer(p, true); NovitaStage.answer(p, false); NovitaStage.answer(p, true); }); add("patente_quiz_meta", 30, -1, p -> NovitaStage.answer(p, true)); add("patente_quiz_fine", 40, -1, p -> { for (int i = 0; i < 8; i++) NovitaStage.answer(p, true); NovitaStage.papers(p); }); close();
        camera(CameraType.THIRD_PERSON_BACK); add("patente_esame", 260, 60, p -> NovitaStage.exam(p, 632, -823)); keys(true); add("patente_esame_va", 34, 16, p -> {}); keys(false); add("patente_parcheggio", 25, -1, NovitaStage::slot); add("patente_promosso", 80, -1, NovitaStage::papers); camera(CameraType.FIRST_PERSON); command("patente_menu", "patente"); close(); hud(false);
        add("torna", 60, 0, p -> NovitaStage.look(p, 632, 2, -823, 632, 2, -817)); add("patente_carro", 300, 50, p -> { var a = NovitaStage.tow(p, 632, -823); var c = NovitaStage.view(a[0] - a[2] * 4, a[1] - a[3] * 4, -a[3], a[2], 9); NovitaStage.look(p, c[0], 2.6, c[1], a[0] + a[2] * 2, 1, a[1] + a[3] * 2); });
    }
    private static void matrimonio() {
        hud(false); add("prepara", 5, 0, p -> { NovitaStage.date(p, 164, 13000); NovitaStage.money(p, 5000); NovitaStage.love(p, 0); });
        add("matrimonio_orefice", 260, -1, p -> { NovitaStage.time(p, 164 * 24000 + 9000); var g = NovitaStage.gold(); NovitaStage.look(p, g[0] - 3.2, 1.9, g[1] + 2.4, g[0], 1.1, g[1]); });
        for (var id : List.of("lungomare", "mergellina", "virgiliano", "sanmartino")) add("matrimonio_" + id, 260, -1, p -> { NovitaStage.time(p, 164 * 24000 + 12300); NovitaStage.meet(p, id); });
        hud(true); client("matrimonio_uscita", 40, -1, () -> mc.player.connection.sendCommand("amore qui")); close(); command("bacio", "amore bacio"); client("matrimonio_domanda", 40, -1, () -> mc.player.connection.sendCommand("amore parla")); close(); client("matrimonio_proposta", 60, 20, () -> mc.player.connection.sendCommand("amore proposta")); command("matrimonio_scelta", "nozze"); close(); command("matrimonio_pagina", "amore"); close(); hud(false);
        for (int c = 0; c < 2; c++) { int k = c; add("matrimonio_chiesa" + c, 320, -1, p -> NovitaStage.church(p, k, 0)); add("matrimonio_altare" + c, 50, -1, p -> NovitaStage.church(p, k, 1)); }
        camera(CameraType.THIRD_PERSON_BACK); add("sposo", 40, 0, p -> NovitaStage.church(p, 0, 2)); camera(CameraType.FIRST_PERSON); client("matrimonio_corteo", 400, 50, () -> mc.player.connection.sendCommand("nozze pronti")); add("matrimonio_rito", 400, -1, p -> {}); close(); client("matrimonio_si", 100, 45, () -> mc.player.connection.sendCommand("nozze si")); camera(CameraType.THIRD_PERSON_FRONT); add("matrimonio_riso", 100, 25, p -> {}); camera(CameraType.FIRST_PERSON);
        client("festa", 160, 0, () -> mc.player.connection.sendCommand("nozze ricevimento")); add("matrimonio_festa", 120, -1, p -> NovitaStage.villa(p, 0)); add("matrimonio_festa_sposi", 40, -1, p -> NovitaStage.villa(p, 1)); add("matrimonio_ballano", 80, 25, p -> NovitaStage.villa(p, 2)); add("matrimonio_menu", 40, -1, p -> NovitaStage.villa(p, 3)); close(); camera(CameraType.THIRD_PERSON_FRONT); client("matrimonio_lento", 120, 30, () -> mc.player.connection.sendCommand("nozze ballo")); camera(CameraType.FIRST_PERSON);
        add("casa", 240, 0, p -> NovitaStage.married(p, 13500)); add("matrimonio_casa", 40, -1, NovitaStage::atHome); hud(true); add("matrimonio_casa_menu", 40, -1, NovitaStage::spouse); close(); hud(false); add("sera", 120, 0, p -> NovitaStage.married(p, 15200)); add("matrimonio_casa_sera", 40, -1, NovitaStage::atHome); add("notte", 120, 0, p -> NovitaStage.married(p, 18500)); add("matrimonio_casa_notte", 40, -1, NovitaStage::atHome);
    }
    private static void barbiere() {
        hud(false); add("prepara", 5, 0, p -> { NovitaStage.date(p, 195, 5200); NovitaStage.money(p, 900); }); add("arriva", 200, 0, p -> NovitaStage.look(p, -66, 2, -1386, -66, 2, -1380)); add("entra", 60, 0, p -> NovitaStage.shop(p, -66, -1386)); hud(true);
        add("barbiere_specchio", 60, -1, NovitaStage::serve); client("barbiere_taglio", 30, -1, () -> AspettoClient.pose(Aspetto.style(3, 2, 6, 0), false)); client("barbiere_tatuaggi", 30, -1, () -> AspettoClient.pose(Aspetto.style(5, 3, 4, 0b10001011), true)); client("barbiere_paga", 160, 40, () -> AspettoClient.pay()); client("barbiere_mano", 160, -1, () -> {}); close(); hud(false);
        int[] styles = {Aspetto.style(1, 0, 1, 1), Aspetto.style(2, 1, 3, 2 | 8), Aspetto.style(3, 7, 5, 4 | 16), Aspetto.style(4, 0, 4, 255), Aspetto.style(5, 2, 6, 64 | 128)}; for (int i = 0; i < 5; i++) { int k = i; add("barbiere_stile" + i, 40, 0, p -> { if (k == 0) NovitaStage.stand(p, -66.5, -1392.5, -66.5, -1386); NovitaStage.style(p, styles[k], k == 3 ? 60 : k * 8, k == 4 ? 60 : 0); }); if (i == 0) client("aspetta", 100, 0, () -> {}); camera(CameraType.THIRD_PERSON_FRONT); client("barbiere_fronte" + i, 20, -1, () -> {}); camera(CameraType.THIRD_PERSON_BACK); client("barbiere_dietro" + i, 20, -1, () -> {}); }
        camera(CameraType.FIRST_PERSON); add("dottore", 160, 0, p -> { NovitaStage.style(p, 0, 0, 0); NovitaStage.look(p, -66, 2, -1406, -66, 2, -1400); }); hud(true); add("dottore_entra", 60, 0, p -> { NovitaStage.shop(p, -66, -1406); NovitaStage.ill(p, 1); }); add("salute_dottore", 50, -1, NovitaStage::serve); command("salute_ricetta", "salute ricetta"); close(); command("salute_pagina", "salute"); close();
    }
    private static void bradisismo() {
        hud(false); add("casa", 260, 0, p -> { NovitaStage.date(p, 100, 5200); NovitaStage.chandelier(p); }); add("bradisismo_fermo", 60, -1, NovitaStage::chandelier); add("bradisismo_scossa", 230, 14, p -> NovitaStage.quake(p, 44)); hud(true); add("bradisismo_avviso", 120, 40, p -> {}); hud(false);
        add("bradisismo_gente", 160, -1, NovitaStage::down); hud(true); command("bradisismo_pagina", "bradisismo"); close(); add("bradisismo_strada", 120, 20, p -> NovitaStage.quake(p, 46));
    }
    private static void rifiuti() {
        double[][] at = {{-237, -482}, {-77, -504}, {-185, -239}}; hud(false); add("prepara", 5, 0, p -> { NovitaStage.date(p, 101, 5200); NovitaStage.money(p, 20); for (var a : at) NovitaStage.dirty(p, a[0], a[1], 40); });
        for (int i = 0; i < 3; i++) { int k = i; add("rifiuti_giorno" + i, i == 0 ? 300 : 200, -1, p -> NovitaStage.bins(p, NovitaStage.near(at[k][0], at[k][1]), 5, 2.5, 2)); }
        add("rifiuti_bidoni", 60, -1, p -> NovitaStage.bins(p, NovitaStage.near(at[2][0], at[2][1]), 3, 0, 1.7)); add("rifiuti_sera", 200, -1, p -> { NovitaStage.time(p, 101 * 24000 + 15800); NovitaStage.bins(p, NovitaStage.near(at[2][0], at[2][1]), 5.5, 3, 2.2); });
        add("rifiuti_sporco", 200, -1, p -> { NovitaStage.date(p, 101, 5200); NovitaStage.dirty(p, -384, -434, 95); NovitaStage.look(p, -384, 3, -434, -376, 0, -410); }); hud(true); command("rifiuti_pagina", "rifiuti"); close(); command("rifiuti_calendario", "rifiuti calendario"); close(); client("rifiuti_turno", 40, -1, () -> mc.player.connection.sendCommand("netturbino")); hud(false);
        camera(CameraType.THIRD_PERSON_BACK); for (int i = 0; i < 2; i++) { add("vicino", 40, 0, NovitaStage::litter); add("rifiuti_spazza" + i, 12, 4, NovitaStage::sweep); add("colpo", 12, 0, NovitaStage::sweep); add("rifiuti_spazzato" + i, 12, -1, NovitaStage::sweep); } hud(true); add("rifiuti_percorso", 120, -1, p -> {}); hud(false); camera(CameraType.FIRST_PERSON);
        add("camion_arriva", 200, 0, p -> { NovitaStage.date(p, 101, 15900); NovitaStage.bins(p, NovitaStage.near(at[2][0], at[2][1]), 9, 6, 3.4); NovitaStage.see(p, true); }); for (int i = 0; i < 19; i++) { int k = i; add("rifiuti_camion_" + String.format("%02d", k + 1), 40, -1, p -> { if (k == 0) NovitaStage.lorry(p, NovitaStage.near(at[2][0], at[2][1])); NovitaStage.where(p); }); } add("giorno", 5, 0, p -> NovitaStage.see(p, false));
    }
    private NovitaTour() {}
}
