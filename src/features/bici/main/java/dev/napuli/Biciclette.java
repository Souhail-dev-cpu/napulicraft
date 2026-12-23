package dev.napuli;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

/** The racks of the map with their bicycles, the scooters left beside them, and the fare that runs while one rides. */
final class Biciclette {
    static final int UNLOCK = 1, PASS = 12, PASS_DAYS = 30, STRAY = 5;
    /** the height is in the file: reading it from the map would load the whole city at the start */
    record Rack(int i, int x, int z, int yaw, int ground, String name) { Vec3 at() { return new Vec3(x + .5, RealNaplesGenerator.SEA + ground + 1, z + .5); } }
    static final List<Rack> RACKS = read();
    private static final AttachmentType<Long> PASS_END = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).copyOnDeath().buildAndRegister(Napuli.id("bici_abbonamento"));
    private static final class Hire { final Bicicletta bike; final long from; int paid; long last; Hire(Bicicletta b, long t) { bike = b; from = t; } }
    private static final Map<UUID, Hire> HIRED = new HashMap<>();
    private static List<Rack> read() {
        try (var in = new InputStreamReader(Biciclette.class.getResourceAsStream("/data/napuli/rastrelliere.json"), StandardCharsets.UTF_8)) { var l = new ArrayList<Rack>(); for (var e : JsonParser.parseReader(in).getAsJsonArray()) { var a = e.getAsJsonArray(); var n = a.get(4).getAsString(); l.add(new Rack(l.size(), a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt(), n.isEmpty() || n.equals("Fermata") || n.equals("Metro") ? "" : n)); } return List.copyOf(l); }
        catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    static boolean pass(ServerPlayer p) { return p.getAttachedOrElse(PASS_END, -1L) >= Patente.today(p); }
    /** euro for so many ticks after the unlocking: a bicycle a euro every three minutes, a scooter every two */
    static int fare(long ticks, boolean scooter) { return (int) (Math.max(0, ticks) / (scooter ? 2400 : 3600)); }

    /** four bicycles between the bars and one or two scooters at the end; what is hired stays out until the next visit */
    static final class Station extends NeighbourGroup {
        final Rack rack; private final List<Bicicletta> bikes = new ArrayList<>();
        Station(ServerLevel city, Rack r) {
            super(city, BlockPos.containing(r.at())); rack = r; CityScenes.prop(this, "rastrelliera", r.at(), r.yaw); double a = Math.toRadians(r.yaw), rx = Math.cos(a), rz = Math.sin(a); var dice = new java.util.Random(r.i * 31L + NapoliBroadcast.day(city));
            for (int k = 0; k < 6; k++) { if (dice.nextInt(100) < 18) continue; boolean kick = k > 3; double off = -2.05 + k * .82; var to = r.at().add(rx * off, 0, rz * off); var b = Napuli.BICI.create(city, EntitySpawnReason.EVENT); b.kind(kick ? 2 + dice.nextInt(2) : dice.nextInt(2)); b.charge(45 + dice.nextInt(56)); b.rack = "r" + r.i; b.snapTo(to.x, to.y, to.z, r.yaw + (kick ? 12 : 0), 0); b.setYBodyRot(b.getYRot()); b.setYHeadRot(b.getYRot()); if (city.addFreshEntity(b)) bikes.add(b); }
        }
        @Override void close() { super.close(); for (var b : bikes) if (b.renter == null) b.discard(); }
    }
    static Hire hire(ServerPlayer p) { var h = HIRED.get(p.getUUID()); return h; }
    static boolean riding(ServerPlayer p) { return hire(p) != null; }
    static Bicicletta bike(ServerPlayer p) { var h = hire(p); return h == null ? null : h.bike; }

    static InteractionResult touch(ServerPlayer p, Bicicletta b) {
        if (!CarItem.canUse(p) || p.isPassenger()) return InteractionResult.FAIL; var h = hire(p);
        if (h != null && h.bike == b) { if (p.isSecondaryUseActive()) finish(p, true); else p.startRiding(b); return InteractionResult.SUCCESS; }
        if (h != null) { p.sendOverlayMessage(Component.literal("Hai già un mezzo a noleggio: prima chiudi la corsa (accovacciato + clic, o /bici).")); return InteractionResult.FAIL; } if (b.renter != null) { p.sendOverlayMessage(Component.literal("Questo l'ha preso qualcun altro.")); return InteractionResult.FAIL; }
        if (b.stands() && b.charge() < 5) { p.sendOverlayMessage(Component.literal("Scarico: prendine un altro.")); return InteractionResult.FAIL; } boolean free = pass(p); if (!free && NapoliStreet.cash(p) < UNLOCK + 1) { p.sendOverlayMessage(Component.literal("Ti servono almeno " + (UNLOCK + 1) + " € per sbloccarlo.")); return InteractionResult.FAIL; }
        if (!free) NapoliStreet.credit(p, -UNLOCK, "bike", "Sblocco " + (b.stands() ? "monopattino" : "bici")); b.renter = p.getUUID(); HIRED.put(p.getUUID(), new Hire(b, p.level().getGameTime())); p.level().playSound(null, b, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.NEUTRAL, .7f, 1.6f); p.level().playSound(null, b, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.NEUTRAL, .6f, 1.5f); p.startRiding(b, true, true);
        NapoliNotice.show(p, DailyLife.line((b.stands() ? "Monopattino sbloccato, batteria " + b.charge() + "%. " : "Bici sbloccata. ") + (free ? "Sei abbonato: non paghi niente." : "Un euro ogni " + (b.stands() ? "due" : "tre") + " minuti.") + " Per chiudere: scendi, accovacciati e clicca" + (b.stands() ? ", lontano dalla strada." : " vicino a una rastrelliera."))); if (b.stands() && p.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) p.sendSystemMessage(DailyLife.line("Sul monopattino il casco è obbligatorio per tutti: se ti vedono senza, sono 50 €.")); return InteractionResult.SUCCESS;
    }
    /** asked = he closes it himself; a bicycle far from the racks and a scooter in the carriageway cost something more */
    static void finish(ServerPlayer p, boolean asked) {
        var h = HIRED.remove(p.getUUID()); if (h == null) return; var b = h.bike; if (p.getVehicle() == b) p.stopRiding(); String more = "";
        if (asked && !b.stands()) { var r = nearest(b.blockPosition()); if (Math.hypot(r.x - b.getX(), r.z - b.getZ()) > 25) { int n = Math.min(STRAY, NapoliStreet.cash(p)); NapoliStreet.credit(p, -n, "bike", "Bici fuori stallo"); more = " Lasciata lontano dalle rastrelliere: " + n + " € di recupero."; } }
        if (asked && b.stands()) { int s = RealMap.get().surface(b.getBlockX(), b.getBlockZ()); if (s == RealMap.ROAD) { int n = Math.min(10, NapoliStreet.cash(p)); NapoliStreet.credit(p, -n, "bike", "Monopattino in mezzo alla strada"); more = " In mezzo alla strada non si lascia: " + n + " € di multa."; } }
        b.renter = null; b.still = 0; b.rack = ""; NapoliNotice.show(p, DailyLife.line("Corsa chiusa: " + Math.max(1, (p.level().getGameTime() - h.from) / 1200) + " min, " + (h.paid + (pass(p) ? 0 : UNLOCK)) + " €." + more)); p.level().playSound(null, b, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.NEUTRAL, .7f, 1.1f);
    }
    /** once a second for every machine: the meter of the hired ones, the van for the forgotten ones */
    static void watch(Bicicletta b, ServerLevel city) {
        if (b.renter == null) { if (b.rack.isEmpty() && b.still > 2400) b.discard(); return; } var p = city.getServer().getPlayerList().getPlayer(b.renter); var h = p == null ? null : hire(p); if (h == null || h.bike != b) { b.renter = null; return; }
        if (!pass(p)) { int due = fare(city.getGameTime() - h.from, b.stands()); if (due > h.paid) { if (NapoliStreet.cash(p) < 1) { NapoliNotice.show(p, DailyLife.line("Credito finito: la corsa si chiude qui.")); finish(p, false); return; } h.paid++; NapoliStreet.credit(p, -1, "bike", b.stands() ? "Monopattino" : "Bici"); } }
        if (b.still > 6000) { NapoliNotice.show(p, DailyLife.line("Fermo da cinque minuti: corsa chiusa in automatico.")); finish(p, false); return; } if (b.stands() && b.isVehicle() && p.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && b.getDeltaMovement().horizontalDistance() > .05) Patente.helmet(p, city);
    }
    static Rack nearest(BlockPos at) { return RACKS.stream().min(Comparator.comparingDouble(r -> Math.hypot(r.x - at.getX(), r.z - at.getZ()))).orElseThrow(); }
    static int menu(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city")); var rows = new ArrayList<CompanionBoard.Entry>(); var h = hire(p); long today = NapoliBroadcast.day(p.level());
        if (h != null) { long m = (p.level().getGameTime() - h.from) / 1200; rows.add(new CompanionBoard.Entry((h.bike.stands() ? "Monopattino, batteria " + h.bike.charge() + "%" : "Bici") + " · in corsa da " + m + " min", "Spesi finora " + (h.paid + (pass(p) ? 0 : UNLOCK)) + " €", "")); rows.add(new CompanionBoard.Entry("Chiudi la corsa", h.bike.stands() ? "Dove vuoi, ma non in mezzo alla strada" : "Entro 25 metri da una rastrelliera, sennò sono " + STRAY + " €", "bici chiudi")); }
        rows.add(new CompanionBoard.Entry(pass(p) ? "Abbonato fino al " + Hud.date(p.getAttachedOrElse(PASS_END, 0L)) : "Abbonamento " + PASS_DAYS + " giorni · " + PASS + " €", pass(p) ? "Corse gratis, bici e monopattini" : "Sblocco e minuti gratis. Senza: " + UNLOCK + " € e poi 1 € ogni tre minuti la bici, ogni due il monopattino", pass(p) ? "" : "bici abbonati"));
        for (var r : RACKS.stream().sorted(Comparator.comparingDouble(r -> r.at().distanceToSqr(p.position()))).limit(6).toList()) rows.add(new CompanionBoard.Entry(name(r), DailyLife.away(p.blockPosition(), BlockPos.containing(r.at())) + " · bici e monopattini", "bici vai " + r.i)); return CityCompanion.show(p, "bici", "Bici e monopattini · in tasca " + NapoliStreet.cash(p) + " €", rows);
    }
    static String name(Rack r) { if (!r.name.isEmpty()) return r.name; var s = DailyLife.street(BlockPos.containing(r.at())); return s.isEmpty() ? "Rastrelliera " + (r.i + 1) : s; }
    static void register() {
        CityScenes.add(() -> { var l = new ArrayList<CityScenes.Spot>(); for (var r : RACKS) l.add(new CityScenes.Spot("bici_" + r.i, r.at(), 70, c -> true, c -> new Station(c, r))); return l; });
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> { var x = HIRED.remove(h.player.getUUID()); if (x != null) x.bike.renter = null; }); ServerLifecycleEvents.SERVER_STOPPED.register(s -> HIRED.clear());
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("bici").executes(c -> menu(c.getSource().getPlayerOrException()))
            .then(Commands.literal("chiudi").executes(c -> { var p = c.getSource().getPlayerOrException(); if (hire(p) == null) return 0; finish(p, true); return 1; }))
            .then(Commands.literal("abbonati").executes(c -> { var p = c.getSource().getPlayerOrException(); if (pass(p) || !CityCompanion.inCity(p)) return 0; if (NapoliStreet.cash(p) < PASS) return CityCompanion.fail(p, DailyLife.line("Ti servono " + PASS + " €.")); NapoliStreet.credit(p, -PASS, "bike", "Abbonamento bici"); p.setAttached(PASS_END, NapoliBroadcast.day(p.level()) + PASS_DAYS); return menu(p); }))
            .then(Commands.literal("vai").then(Commands.argument("quale", net.minecraft.commands.arguments.IntegerArgument.integer(0, RACKS.size() - 1)).executes(c -> { var p = c.getSource().getPlayerOrException(); if (!CityCompanion.inCity(p)) return 0; var r2 = RACKS.get(net.minecraft.commands.arguments.IntegerArgument.getInteger(c, "quale")); CityCompanion.pin(p, new CityCompanion.Goal("bici", BlockPos.containing(r2.at()), Component.literal(name(r2)))); NapoliNotice.show(p, DailyLife.line(name(r2) + " segnato sul navigatore.")); return 1; })))));
    }
    private Biciclette() {}
}
