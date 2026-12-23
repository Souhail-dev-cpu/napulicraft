package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;

/** Residents who take a ship or a plane, stay away a day or two and come back with something to tell. */
final class Holidays {
    /** times on the city clock, never wound back */
    record Trip(String to, String out, String home, long leave, long back) {
        static final Codec<Trip> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("to").forGetter(Trip::to), Codec.STRING.fieldOf("out").forGetter(Trip::out),
                Codec.STRING.fieldOf("home").forGetter(Trip::home), Codec.LONG.fieldOf("leave").forGetter(Trip::leave), Codec.LONG.fieldOf("back").forGetter(Trip::back)).apply(i, Trip::new));
    }
    record Memory(String to, long until) {
        static final Codec<Memory> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("to").forGetter(Memory::to), Codec.LONG.fieldOf("until").forGetter(Memory::until)).apply(i, Memory::new));
    }
    static final AttachmentType<Map<String, Trip>> TRIPS = AttachmentRegistry.<Map<String, Trip>>builder().persistent(Codec.unboundedMap(Codec.STRING, Trip.CODEC)).buildAndRegister(Napuli.id("holidays"));
    private static final AttachmentType<Map<String, Memory>> MEMORIES = AttachmentRegistry.<Map<String, Memory>>builder().persistent(Codec.unboundedMap(Codec.STRING, Memory.CODEC)).buildAndRegister(Napuli.id("holiday_memories"));
    private static final AttachmentType<Long> PLANNED = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).buildAndRegister(Napuli.id("holidays_planned"));
    /** at most this many in a hundred are away at once: the shops must not close */
    private static final int MOST = 8, HOUSEHOLDS = 2;

    static Map<String, Trip> trips(ServerLevel city) { return city.getAttachedOrElse(TRIPS, Map.of()); }
    static boolean away(ServerLevel city, UUID id) {
        var t = trips(city).get(id.toString());
        long now = city.getOverworldClockTime();
        return t != null && now >= t.leave && now < t.back;
    }
    static int fare(String kind) { return switch (kind) { case "crociera" -> 590; case "aereo" -> 120; case "aliscafo" -> 25; default -> 18; }; }

    /** the people of this voyage: those who leave with it, or those it brings back */
    static List<NapoliCivicLife.Citizen> aboard(ServerLevel city, Viaggi.Voyage v, boolean leaving) {
        var out = new ArrayList<NapoliCivicLife.Citizen>();
        long now = city.getOverworldClockTime();
        for (var e : trips(city).entrySet()) {
            var t = e.getValue();
            if (!(leaving ? t.out : t.home).equals(v.id) || Math.abs((leaving ? t.leave : t.back) - now) > 9000) continue;
            var c = NapoliCivicLife.profile(city, UUID.fromString(e.getKey()));
            if (c != null) out.add(c);
        }
        return out;
    }

    static void tick(ServerLevel city) {
        var census = NapoliCivicLife.census(city);
        if (census == null || census.people().isEmpty()) return;
        long now = city.getOverworldClockTime(), day = Math.floorDiv(now, Viaggi.DAY);
        var all = new HashMap<>(trips(city));
        boolean changed = false;
        for (var e : List.copyOf(all.entrySet())) {
            var id = UUID.fromString(e.getKey()); var t = e.getValue();
            // a clock set back or a day skipped far ahead must not strand anybody
            if (t.leave - now > 2L * Viaggi.DAY) { all.remove(e.getKey()); changed = true; continue; }
            if (now >= t.back) { all.remove(e.getKey()); changed = true; back(city, id, t); continue; }
            // whoever is still about in the street or busy when the gangway goes up stays at home
            if (now >= t.leave && now < t.leave + 400 && city.getEntity(id) instanceof NapoliResident npc) {
                if (busy(city, id) || !ResidentArrival.unobserved(city, npc.blockPosition())) { all.remove(e.getKey()); refund(city, id, t); changed = true; }
                else { CityMovement.stand(npc); npc.discard(); CityJourneys.unmaterialized(city, id); }
            }
        }
        if (city.getAttachedOrElse(PLANNED, Long.MIN_VALUE) != day) { city.setAttached(PLANNED, day); changed |= plan(city, census, all, day); }
        if (changed) city.setAttached(TRIPS, Map.copyOf(all));
    }
    private static boolean busy(ServerLevel city, UUID id) {
        return CityResidentSafety.returning(city, id) || CityPublicOrder.jailed(city, id) || CityJobCatalogue.activeContract(city, id) != null;
    }

    static boolean plan(ServerLevel city, NapoliCivicLife.Census census, Map<String, Trip> all, long day) {
        var people = new HashMap<UUID, NapoliCivicLife.Citizen>();
        for (var c : census.people()) people.put(c.id(), c);
        var order = new ArrayList<>(census.people());
        var random = new Random(day * 31 + census.people().size());
        Collections.shuffle(order, random);
        int room = Math.max(1, census.people().size() * MOST / 100) - all.size(), gone = 0;
        var paid = new HashMap<UUID, Integer>();
        var where = new TreeSet<String>();
        long start = day * Viaggi.DAY, now = city.getOverworldClockTime();
        for (var v : Viaggi.voyages()) {
            long leave = start + v.leave;
            if (leave < now + 600) continue;
            int households = 0;
            for (var c : order) {
                if (room <= 0 || households >= HOUSEHOLDS) break;
                if (c.age(day) < NapoliCivicLife.ADULT_AGE || all.containsKey(c.id().toString()) || busy(city, c.id()) || c.profession() == NapoliCivicLife.Job.CARABINIERE) continue;
                var party = new ArrayList<NapoliCivicLife.Citizen>(List.of(c));
                if (!c.partner().isEmpty()) { var p = people.get(UUID.fromString(c.partner())); if (p != null && !busy(city, p.id()) && !all.containsKey(p.id().toString())) party.add(p); }
                for (var child : census.people()) if (!child.parents().isEmpty() && child.age(day) < NapoliCivicLife.ADULT_AGE && party.stream().anyMatch(a -> child.parents().contains(a.id().toString()))) party.add(child);
                int cost = fare(v.kind) * party.size(), purse = party.stream().filter(a -> a.age(day) >= NapoliCivicLife.ADULT_AGE).mapToInt(NapoliCivicLife.Citizen::balance).sum();
                // a holiday never takes more than a third of the savings
                if (purse < cost * 3 || party.size() > room + 1) continue;
                var home = home(v, day);
                long back = start + home.days * (long) Viaggi.DAY + home.v.arrive;
                int left = cost;
                for (var a : party) { all.put(a.id().toString(), new Trip(v.to, v.id, home.v.id, leave, back)); if (a.age(day) >= NapoliCivicLife.ADULT_AGE) { int share = Math.min(left, a.balance()); left -= share; paid.merge(a.id(), share, Integer::sum); } }
                room -= party.size(); gone += party.size(); households++; where.add(v.to);
            }
        }
        if (!paid.isEmpty()) charge(city, paid);
        if (gone > 0) CityPress.report(city, "Viaggi", RealPlaces.point("terminal"), gone + (gone == 1 ? " napoletano parte" : " napoletani partono") + " in vacanza: " + String.join(", ", where.stream().limit(4).toList()) + ".");
        return gone > 0;
    }
    private record Home(Viaggi.Voyage v, int days) {}
    /** the first one coming from there after a night or two, or else whatever travels the same way */
    private static Home home(Viaggi.Voyage out, long day) {
        int nights = out.kind.equals("aliscafo") || out.kind.equals("traghetto") ? 1 : 1 + Math.floorMod(day + out.id.hashCode(), 2);
        for (var v : Viaggi.voyages()) if (v.from.equals(out.to)) return new Home(v, nights);
        for (var v : Viaggi.voyages()) if (v.kind.equals(out.kind) && !v.id.equals(out.id)) return new Home(v, nights);
        return new Home(out, nights);
    }
    private static void charge(ServerLevel city, Map<UUID, Integer> paid) {
        var census = NapoliCivicLife.census(city);
        city.setAttached(NapoliCivicLife.CENSUS, new NapoliCivicLife.Census(census.day(), census.people().stream()
                .map(c -> paid.containsKey(c.id()) ? c.withMoney(Math.max(0, c.balance() - paid.get(c.id())), c.job()) : c).toList()));
    }
    private static void refund(ServerLevel city, UUID id, Trip t) { var v = Viaggi.voyage(t.out); var c = NapoliCivicLife.profile(city, id); if (v != null && c != null && c.age(NapoliBroadcast.day(city)) >= NapoliCivicLife.ADULT_AGE) charge(city, Map.of(id, -fare(v.kind))); }
    private static void back(ServerLevel city, UUID id, Trip t) {
        if (NapoliCivicLife.profile(city, id) == null) return;
        var l = CitySimulation.life(city, id);
        var rested = new CitySimulation.Life(l.needs().change(60, 60, 60, 60, 40, 40), l.health(), l.reputation(), l.experience(), l.rank(), l.absences(), l.food(), city.getGameTime(), l.personality(), l.relations(),
                CitySimulation.memory(l, "Vacanza a " + t.to + ", giorno " + NapoliBroadcast.day(city)), l.water(), l.energy(), l.lastBirth());
        CitySimulation.put(city, id, rested);
        var all = new HashMap<>(city.getAttachedOrElse(MEMORIES, Map.of()));
        long now = city.getOverworldClockTime();
        all.values().removeIf(m -> m.until < now || m.until > now + 2L * Viaggi.DAY);
        all.put(id.toString(), new Memory(t.to, now + Viaggi.DAY));
        city.setAttached(MEMORIES, Map.copyOf(all));
    }
    private static final Map<String, String[]> TALES = Map.ofEntries(
            Map.entry("Capri", new String[]{"Capri è nu suonno: 'e Faragliune, 'a Piazzetta... e nu cafè ca costa comm'a na cena!"}),
            Map.entry("Ischia", new String[]{"So' stato a Ischia, dint' 'e terme. Me sento n'atu!"}),
            Map.entry("Procida", new String[]{"Procida è tutta culure. Aggio magnato 'a 'nzalata 'e limone a Corricella."}),
            Map.entry("Sorrento", new String[]{"Sorriento! Aggio purtato 'o limoncello pe' tutt' 'o palazzo."}),
            Map.entry("Barcellona", new String[]{"Barcellona è bella, ma 'o mare nuosto è n'ata cosa."}),
            Map.entry("Palermo", new String[]{"A Palermo aggio magnato nu cannolo accussì. Ma 'a sfugliatella è 'a sfugliatella."}),
            Map.entry("Londra", new String[]{"A Londra chioveva sempe, e 'a pizza... lassamm' stà."}),
            Map.entry("Berlino", new String[]{"Berlino è granne assaje. Friddo, ma quanta storia!"}),
            Map.entry("Parigi", new String[]{"So' sagliuto 'ncopp' 'a Torre Eiffel. 'O Vesuvio è cchiù bello, però."}));
    /** what he tells about where he has just been, or null */
    static String story(ServerLevel city, UUID id) {
        var m = city.getAttachedOrElse(MEMORIES, Map.of()).get(id.toString());
        if (m == null || city.getOverworldClockTime() > m.until) return null;
        var t = TALES.get(m.to);
        return t != null ? t[0] : "So' turnato mo' mo' 'a " + m.to + ". Ce vuleva proprio, na vacanza!";
    }
    static Component departed(ServerLevel city) {
        long now = city.getOverworldClockTime();
        long n = trips(city).values().stream().filter(t -> now >= t.leave && now < t.back).count();
        return Component.literal(n == 0 ? "Oggi in città ci sono tutti." : n + (n == 1 ? " residente è" : " residenti sono") + " in vacanza.");
    }
    private Holidays() {}
}
