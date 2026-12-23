package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

/** The job of the attendant: a player takes the place of the local one and serves whoever stops, other players included. */
final class PumpJob {
    static final int PAY = 4;
    private static final AttachmentType<Integer> SERVED = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("benzinaio_serviti"));
    /** station -> who is on shift there */
    static final Map<Integer, Shift> SHIFTS = new HashMap<>();
    static final class Shift {
        final ServerPlayer player; int served, earned, started;
        Shift(ServerPlayer p) { player = p; started = p.level().getServer().getTickCount(); }
    }
    static ServerPlayer worker(int station) { var s = SHIFTS.get(station); return s == null ? null : s.player; }
    static boolean working(ServerPlayer p) { return SHIFTS.values().stream().anyMatch(s -> s.player == p); }

    static int start(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city"));
        if (working(p)) { PetrolStations.tell(p, "Sei già di turno. Per smontare: /benzinaio smonta."); return 0; }
        var s = PetrolStations.nearest(p.blockPosition());
        if (Vec3.atCenterOf(s.pumps()).distanceTo(p.position()) > 14 || !PetrolStations.open(s.id())) {
            CityCompanion.pin(p, new CityCompanion.Goal("benzinaio", s.stand(), DailyLife.line(s.name())));
            PetrolStations.tell(p, s.name() + ": " + DailyLife.away(p.blockPosition(), s.stand()) + ". Vai lì e rifai /benzinaio.");
            return 1;
        }
        if (p.isPassenger() || p.isSpectator() || Carabinieri.isJailed(p)) return CityCompanion.fail(p, DailyLife.line("Scendi dal mezzo e riprova."));
        if (worker(s.id()) != null) return CityCompanion.fail(p, DailyLife.line("Qui c'è già qualcuno di turno."));
        SHIFTS.put(s.id(), new Shift(p));
        PetrolStations.tell(p, "Sei di turno da " + s.name() + ". Arriva un cliente: togli il tappo, prendi la pistola, fermati alla cifra giusta, richiudi. " + PAY + " € a cliente più la mancia.");
        return 1;
    }
    static int stop(ServerPlayer p, String why) {
        var it = SHIFTS.entrySet().iterator();
        while (it.hasNext()) { var e = it.next(); if (e.getValue().player != p) continue; it.remove();
            if (!p.isRemoved()) PetrolStations.tell(p, why + " Clienti serviti: " + e.getValue().served + ", guadagno " + e.getValue().earned + " €.");
            return 1; }
        return 0;
    }
    /** a customer has gone away happy, or less so */
    static void paid(ServerPlayer p, FuelService f) {
        double asked = f.wanted() * f.milli / 1000, off = f.price() - asked;
        int tip = Math.abs(off) <= .35 ? 2 : 0, wage = PAY + (f.wiped ? 1 : 0);
        // what runs over the amount asked for is paid by who was not looking
        int over = f.euro > 0 && off > .5 ? (int) Math.ceil(off) : 0;
        f.earned = Math.max(0, wage + tip - over);
        if (f.earned > 0) NapoliStreet.credit(p, f.earned, "income", f.station.name());
        p.setAttached(SERVED, p.getAttachedOrElse(SERVED, 0) + 1);
        SHIFTS.values().stream().filter(s -> s.player == p).forEach(s -> { s.served++; s.earned += f.earned; });
        PetrolStations.tell(p, "+" + f.earned + " €" + (over > 0 ? ": ne hai messi " + over + " € di troppo, li paghi tu." : tip > 0 ? ": preciso al centesimo, mancia di " + tip + " €." : ".") + (f.wiped ? " Vetro pulito: +1 €." : ""));
        if (f.driver != null) say(f.driver, over > 0 ? "Aggio ditto " + (int) f.euro + ", no chesto!" : tip > 0 ? "Bravo guagliò, tiene 'a mano." : "Grazie, stamme buono.");
    }
    static void say(NapoliResident npc, String line) {
        npc.gatheringLine = line;
        for (var p : npc.level().players()) if (p instanceof ServerPlayer sp && sp.distanceToSqr(npc) < 200) NpcSpeech.ambient(sp, npc, DailyLife.line(line));
    }
    private static void hint(ServerPlayer p, String answer) { if (answer != null && !answer.isEmpty()) p.sendOverlayMessage(DailyLife.line(answer)); }

    /** the worker clicks the vehicle he is serving */
    static boolean click(ServerPlayer p, Entity target) {
        var f = PetrolStations.doing(p);
        if (f == null || target != f.vehicle && target != f.driver && target.getVehicle() != f.vehicle) return false;
        if (p.isShiftKeyDown()) { if (f.gun != FuelService.IN_HAND) f.wipe(); }
        else hint(p, f.next());
        return true;
    }
    /** the worker clicks the pump: the gun comes off or goes back */
    static boolean pump(ServerPlayer p, PetrolStations.Station s) {
        var f = PetrolStations.doing(p);
        if (f == null || f.station != s) return false;
        hint(p, f.take());
        return true;
    }
    static void register() {
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("benzinaio").executes(c -> start(c.getSource().getPlayerOrException()))
                .then(Commands.literal("smonta").executes(c -> { var p = c.getSource().getPlayerOrException(); return stop(p, "Turno finito."); }))));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND) return entity.entityTags().contains(PumpCustomer.TAG) ? InteractionResult.SUCCESS : InteractionResult.PASS;
            if (!(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            if (click(p, entity)) return InteractionResult.SUCCESS;
            if (entity.entityTags().contains(PumpCustomer.TAG)) return InteractionResult.SUCCESS;
            return PetrolStations.askAttendant(p, entity) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> SHIFTS.clear());
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> { if (entity.entityTags().contains(PumpCustomer.TAG) && !PetrolStations.expected(entity)) entity.discard(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) return;
            for (var e : List.copyOf(SHIFTS.entrySet())) {
                var p = e.getValue().player; var s = PetrolStations.all().get(e.getKey());
                if (p.isRemoved() || !p.isAlive() || Carabinieri.isJailed(p) || p.level().dimension() != RealNaples.LEVEL || p.distanceToSqr(Vec3.atCenterOf(s.pumps())) > 40 * 40) stop(p, "Hai lasciato il distributore: turno finito.");
            }
        });
    }
    private PumpJob() {}
}
