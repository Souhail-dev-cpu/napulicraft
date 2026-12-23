package dev.napuli;

import dev.napuli.Viaggi.Voyage;
import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;

/** Passengers, tour parties, terminals and timetable boards: the part of the ships and aeroplanes that walks about. */
public final class CityTravel {
    public static final SoundEvent JET = sound("jet"), ENGINE = sound("motore"), HORN = sound("corno"), GULL = sound("gabbiano");
    private static SoundEvent sound(String id) { var key = Napuli.id("viaggi." + id); return Registry.register(BuiltInRegistries.SOUND_EVENT, key, SoundEvent.createVariableRangeEvent(key)); }
    static final String SORRY = "Pe' mo' vuje nun putite partì: 'a mappa fernesce a Napule. Quanno arrapimmo n'ata città, 'o primmo biglietto è d' 'o vuosto!";
    /** moves the timetable for pictures and checks, like the client's */
    static long shift;
    static double now(ServerLevel city) { return Math.floorMod(city.getOverworldClockTime() + shift, Viaggi.DAY); }

    // ------------------------------------------------------------------ walking
    /** somebody who follows a way laid over the real ground, with a trolley case behind him or without */
    static final class Walker {
        final NapoliResident npc; final Display.ItemDisplay bag;
        final List<Vec3> way; final double length, side; double s, speed, moved; int stuck; boolean done;
        Walker(NapoliResident npc, Display.ItemDisplay bag, List<Vec3> way, double from, double speed, double side) {
            this.npc = npc; this.bag = bag; this.way = way; this.s = from; this.speed = speed; this.side = side;
            double l = 0; for (int i = 1; i < way.size(); i++) l += flat(way.get(i - 1), way.get(i)); length = l;
            var at = at(s); npc.setPos(at.x, at.y, at.z); face(at(s + 1).subtract(at), 360); pull();
        }
        private static double flat(Vec3 a, Vec3 b) { return Math.hypot(a.x - b.x, a.z - b.z); }
        Vec3 at(double d) {
            d = Math.clamp(d, 0, length);
            for (int i = 1; i < way.size(); i++) {
                var a = way.get(i - 1); var b = way.get(i); double l = flat(a, b);
                if (d > l && i + 1 < way.size()) { d -= l; continue; }
                double u = l < 1e-6 ? 0 : Math.min(1, d / l), nx = l < 1e-6 ? 0 : -(b.z - a.z) / l * side, nz = l < 1e-6 ? 0 : (b.x - a.x) / l * side;
                double x = a.x + (b.x - a.x) * u + nx, z = a.z + (b.z - a.z) * u + nz;
                return new Vec3(x, ground(npc.level(), x, z, a.y + (b.y - a.y) * u), z);
            }
            return way.getLast();
        }
        void tick() {
            if (done || !npc.isAlive()) return;
            var here = npc.position(); var goal = at(s);
            double gap = flat(here, goal);
            if (gap < .8) s += speed;
            if (s >= length && gap < .3) { done = true; return; }
            double step = Math.min(speed * 1.35, gap);
            if (gap > .02) {
                double dx = (goal.x - here.x) / gap * step, dz = (goal.z - here.z) / gap * step;
                face(goal.subtract(here), 22);
                npc.move(MoverType.SELF, new Vec3(dx, -.35, dz));
                stuck = flat(npc.position(), here) < step * .3 ? stuck + 1 : 0;
                // a lamp post, a parked scooter, another passenger: round them, never for ever
                if (stuck > 16) { var over = at(Math.min(length, s + 1.6)); npc.setPos(over.x, over.y, over.z); s = Math.min(length, s + 1.6); stuck = 0; }
            }
            pull();
        }
        private void face(Vec3 way, float most) {
            if (way.horizontalDistanceSqr() < 1e-6) return;
            float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), y = npc.getYRot() + Math.clamp(Mth.wrapDegrees(yaw - npc.getYRot()), -most, most);
            npc.setYRot(y); npc.setYBodyRot(y); npc.setYHeadRot(y);
        }
        private void pull() {
            if (bag == null) return;
            double a = Math.toRadians(npc.getYRot()), fx = -Math.sin(a), fz = Math.cos(a), rx = -fz, rz = fx;
            bag.setPos(npc.getX() - fx * .98 + rx * .32, npc.getY() + .02, npc.getZ() - fz * .98 + rz * .32); bag.setYRot(npc.getYRot());
        }
    }
    private static double ground(net.minecraft.world.level.Level level, double x, double z, double y) { int gx = Mth.floor(x), gz = Mth.floor(z); int g = 63 + RealMap.get().ground(gx, gz); return Math.abs(g - y) < 4 ? g : y; }

    /** people who come and go: closed when nobody is near any more */
    private abstract static class Company extends NeighbourGroup {
        final List<Walker> walkers = new ArrayList<>();
        Company(ServerLevel city, BlockPos at) { super(city, at); }
        NapoliResident person(Vec3 at, int look, String name, String line) {
            var npc = actor(BlockPos.containing(at), 0, NapoliResident.Role.PASSERBY, 0, name, line);
            npc.setRosterLook(RosterAppearance.look(0, look));
            npc.setPos(at);
            return npc;
        }
        Display.ItemDisplay bag(int kind) { var b = prop(kind == 0 ? "trolley" : kind == 1 ? "trolley_rosso" : "trolley_giallo", 0, 0, 0); b.setPosRotInterpolationDuration(2); return b; }
        void drop(Walker w) { walkers.remove(w); people.remove(w.npc); w.npc.discard(); if (w.bag != null) { props.remove(w.bag); w.bag.discard(); } }
        double viewer(Vec3 p) { double d = 1e9; for (var v : level.players()) if (v.isAlive()) d = Math.min(d, v.position().distanceTo(p)); return d; }
        boolean loaded(Vec3 p) { return level.hasChunkAt(BlockPos.containing(p)); }
        int pick(int n) { return level.getRandom().nextInt(n); }
    }

    private static final String[][] FOREIGN = {{"Emma", "Excuse me, where is the best pizza in Naples?"}, {"James", "Look at Vesuvius! It's huge!"}, {"Lukas", "Entschuldigung, wo ist die Altstadt?"}, {"Hanna", "Wunderschön hier! Und das Wetter!"},
            {"Camille", "Bonjour! On cherche le château, s'il vous plaît?"}, {"Hugo", "C'est magnifique, la baie de Naples!"}, {"Lucía", "¡Qué bonita ciudad! ¿Dónde está el puerto?"}, {"Mateo", "¡Quiero probar la sfogliatella!"},
            {"Yuki", "Sumimasen, foto wo totte mo ii desu ka?"}, {"Ingrid", "Så vackert! Is it always this sunny?"}, {"Piotr", "Dzień dobry! Gdzie jest metro Toledo?"}, {"Giulia di Torino", "Scusi, per Spaccanapoli?"},
            {"Marco di Milano", "Un caffè a un euro e pure buono: io qua mi trasferisco."}, {"Olivia", "We only have six hours, the ship leaves tonight!"}, {"Noah", "Is that the castle? Awesome!"}, {"Chiara di Bologna", "Il ragù qui è un'altra cosa, eh."}};

    // ------------------------------------------------------------------ on and off a ship or a plane
    private record Port(String kind, String[] ways, double right, double aft, int crowd, int reach) {}
    private static Port port(Voyage v) {
        return switch (v.kind) {
            case "crociera" -> new Port(v.kind, new String[]{v.id, v.id, v.id + "_citta"}, 0, 0, 14, 90);
            case "aliscafo" -> new Port(v.kind, new String[]{"aliscafo", "aliscafo_citta"}, 0, 0, 8, 80);
            case "aereo" -> new Port(v.kind, new String[]{"aeroporto"}, 0, 0, 9, 90);
            default -> new Port(v.kind, new String[]{"partenope"}, 0, 0, 8, 80);
        };
    }
    static final class Passengers extends Company {
        final Voyage v; final Port port; int next; final Deque<NapoliCivicLife.Citizen> arriving = new ArrayDeque<>(), leaving = new ArrayDeque<>();
        final NapoliResident sailor;
        Passengers(ServerLevel city, Voyage v) {
            super(city, BlockPos.containing(Viaggi.walk(port(v).ways[0]).getFirst()));
            this.v = v; port = port(v);
            arriving.addAll(Holidays.aboard(city, v, false)); leaving.addAll(Holidays.aboard(city, v, true));
            var first = Viaggi.walk(port.ways[0]);
            if (!v.plane()) {
                var a = first.get(0); var b = first.get(1); var d = b.subtract(a).multiply(1, 0, 1).normalize();
                var spot = a.add(-d.z * 1.9, 0, d.x * 1.9);
                sailor = actor(BlockPos.containing(spot), 0, NapoliResident.Role.PESCATORE, 0, v.kind.equals("crociera") ? "Nostromo" : "Marinaio", SORRY);
                sailor.setPos(spot.x, ground(city, spot.x, spot.z, a.y), spot.z); turn(sailor, -d.x, -d.z);
                sailor.talk = p -> refuse(p, sailor, v);
            } else sailor = null;
            // the first look at the quay finds people already on their way
            int early = Math.min(port.crowd / 2, 5);
            for (int i = 0; i < early; i++) spawn(.15 + .7 * i / early);
            next = 20;
        }
        /** people get off at first and on towards the end */
        private boolean boarding(double t) { int stay = v.leave - v.arrive, in = v.alongside(t); return in > stay * .55; }
        private void spawn(double part) {
            double t = now(level); boolean on = boarding(t);
            var way = Viaggi.walk(port.ways[pick(port.ways.length)]);
            if (way == null) return;
            if (on) way = way.reversed();
            double length = 0; for (int i = 1; i < way.size(); i++) length += way.get(i).subtract(way.get(i - 1)).horizontalDistance();
            // long ways are only walked in the last stretch before the ship, or the ship would be gone
            double from = part * length; if (on && part == 0) from = Math.max(0, length - 70);
            Vec3 start = null; { double d = from; for (int i = 1; i < way.size(); i++) { double l = way.get(i).subtract(way.get(i - 1)).horizontalDistance(); if (d <= l || i + 1 == way.size()) { start = way.get(i - 1).lerp(way.get(i), l < 1e-6 ? 0 : Math.min(1, d / l)); break; } d -= l; } }
            if (start == null || !loaded(start) || part > 0 && viewer(start) < 14) return;
            var home = on ? leaving.poll() : arriving.poll();
            int look = pick(RosterAppearance.CIVILIANS);
            NapoliResident npc;
            if (home != null) {
                npc = person(start, look / 2 * 2 + (home.woman() ? 1 : 0), home.name(), on ? "Me ne vaco a " + v.to + "! Dduje juorne 'e vacanza, finalmente." : tale(v.from));
            } else { var f = FOREIGN[pick(FOREIGN.length)]; npc = person(start, look, f[0], f[1]); }
            var bag = home != null || pick(5) < 3 ? bag(pick(3)) : null;
            walkers.add(new Walker(npc, bag, way, from, .085 + level.getRandom().nextDouble() * .03, (level.getRandom().nextDouble() - .5) * 1.8));
        }
        private static String tale(String from) { return "Casa mia! " + from + " è bella, ma Napule è Napule."; }
        @Override void tick() {
            super.tick();
            double t = now(level);
            int in = v.alongside(t), left = v.left(t);
            boolean flow = v.docked(t) && in > (v.plane() ? 300 : 60) && left > (v.plane() ? 700 : 160);
            if (flow && --next <= 0 && walkers.size() < port.crowd) { spawn(0); next = 34 + pick(60); }
            for (var w : List.copyOf(walkers)) {
                w.tick();
                if (w.done || !w.npc.isAlive() || viewer(w.npc.position()) > port.reach + 30) drop(w);
                else if (age % 90 == w.npc.getId() % 90 && pick(9) == 0) for (var p : level.players()) if (p.distanceToSqr(w.npc) < 100) NpcSpeech.ambient(p, w.npc, Component.literal(w.npc.gatheringLine));
            }
        }
    }
    private static void turn(NapoliResident npc, double x, double z) { float yaw = (float) Math.toDegrees(Math.atan2(-x, z)); npc.setYRot(yaw); npc.setYBodyRot(yaw); npc.setYHeadRot(yaw); }
    static void refuse(ServerPlayer p, NapoliResident who, Voyage v) {
        NpcSpeech.say(p, who, Component.literal((v == null ? "" : v.name + " pe' " + v.to + ", parte 'e " + Viaggi.clock(v.leave) + ". ") + SORRY));
    }

    // ------------------------------------------------------------------ a guide with a party at the sights
    private static final Map<String, String[]> FACTS = new HashMap<>();
    static {
        String[] f = {"plebiscito|Piazza del Plebiscito: venticinquemila metri quadri! Davanti il Palazzo Reale, alle spalle San Francesco di Paola.|Provate a passare tra i due cavalli a occhi chiusi: nessuno ci riesce mai!",
            "teatro_san_carlo|Il San Carlo è del 1737: il più antico teatro d'opera d'Europa ancora in attività.|È più vecchio della Scala di quarantun anni.", "municipio|Scavando la metropolitana, qui sotto, è uscito il porto antico: navi romane comprese!|Da qui si vede il Maschio Angioino, e più giù il porto.",
            "castel_nuovo|Il Maschio Angioino lo volle Carlo d'Angiò nel 1279.|L'arco di marmo ricorda l'entrata in città di Alfonso d'Aragona.", "castel_ovo|Si racconta che Virgilio ci nascose un uovo: se si rompe, cade la città.|È il castello più antico di Napoli.",
            "duomo|Qui è custodito il sangue di San Gennaro. Il 19 settembre tutta la città aspetta il miracolo.", "mann|Qui dentro ci sono i mosaici di Pompei e le statue Farnese.|Ci vuole mezza giornata, almeno!", "san_martino|La Certosa di San Martino: i presepi antichi e il panorama più bello di tutti.",
            "santelmo|Castel Sant'Elmo ha la forma di una stella a sei punte ed è scavato nel tufo.", "dante|Piazza Dante: l'emiciclo è di Vanvitelli. Di là, Port'Alba e i suoi libri.", "villa_comunale|Era il giardino dei Borbone sul mare, alla fine del Settecento.",
            "capodimonte|La reggia di Capodimonte: Caravaggio, Tiziano, e intorno un bosco enorme.", "virgiliano|Da qui si vedono Nisida, Procida, Ischia e, quando è pulito, Capri.", "marechiaro|Marechiaro, quella della fenestella della canzone di Salvatore Di Giacomo.",
            "donnanna|Palazzo Donn'Anna, del Seicento: non è mai stato finito.", "mergellina|Mergellina: gli chalet, i gozzi, e gli aliscafi per le isole.", "martiri|I quattro leoni ricordano le quattro rivolte contro i Borbone.", "capuana|Porta Capuana: marmo bianco tra due torri, di fine Quattrocento.",
            "floridiana|La Floridiana: dentro c'è il museo della ceramica, fuori il parco sul golfo.", "sanita|La Sanità: qui è nato Totò, e sotto ci sono le catacombe.", "maradona|Lo stadio Maradona! Prima si chiamava San Paolo.", "pietrarsa|Da qui passava la prima ferrovia italiana, la Napoli-Portici, del 1839.", "nisida|Nisida, l'isoletta di Bruto, dice Cicerone."};
        for (var s : f) { var p = s.split("\\|"); FACTS.put(p[0], Arrays.copyOfRange(p, 1, p.length)); }
    }
    static int party(double time) { int n = 4; for (var v : Viaggi.voyages()) if (v.kind.equals("crociera") && v.docked(time)) n += 2; return n; }
    static final class Tour extends Company {
        final String id; final List<Vec3> stops; int stop, wait, line; final NapoliResident guide;
        Tour(ServerLevel city, String id, List<Vec3> stops, int size) {
            super(city, BlockPos.containing(stops.getFirst()));
            this.id = id; this.stops = stops; stop = pick(stops.size());
            var c = stops.get(stop);
            boolean woman = pick(2) == 1;
            guide = person(c, pick(RosterAppearance.CIVILIANS / 2) * 2 + (woman ? 1 : 0), woman ? "Guida Nunzia" : "Guida Raffaele", FACTS.getOrDefault(id, new String[]{"Signori, da questa parte!"})[0]);
            var brolly = new ItemStack(Items.PAPER); brolly.set(DataComponents.ITEM_MODEL, Napuli.id("ombrello_guida")); guide.setItemSlot(EquipmentSlot.MAINHAND, brolly);
            guide.setPos(c.x, ground(city, c.x, c.z, c.y), c.z);
            for (int i = 0; i < size; i++) { var f = FOREIGN[(i * 5 + id.length()) % FOREIGN.length]; var p = place(i, c); person(p, pick(RosterAppearance.CIVILIANS), f[0], f[1]); }
            wait = 260; look();
        }
        /** a half ring in front of the guide */
        private Vec3 place(int i, Vec3 c) {
            var next = stops.get((stop + 1) % stops.size()); double base = stops.size() < 2 ? 0 : Math.atan2(next.z - c.z, next.x - c.x) + Math.PI, a = base + (i % 5 - 2) * .52, r = 2.6 + i / 5 * 1.3;
            double x = c.x + r * Math.cos(a), z = c.z + r * Math.sin(a);
            return new Vec3(x, ground(level, x, z, c.y), z);
        }
        private void look() { for (var n : people) if (n != guide) turn(n, guide.getX() - n.getX(), guide.getZ() - n.getZ()); var first = people.size() > 1 ? people.get(1) : guide; turn(guide, first.getX() - guide.getX(), first.getZ() - guide.getZ()); }
        @Override void tick() {
            age++;
            if (!guide.isAlive()) return;
            if (!walkers.isEmpty()) {
                boolean all = true;
                for (var w : walkers) { w.tick(); all &= w.done || !w.npc.isAlive(); }
                if (all || age > 4000 && age % 1200 == 0) { walkers.clear(); wait = 420 + pick(200); look(); }
                return;
            }
            if (--wait <= 0 && stops.size() > 1) {
                var from = stops.get(stop); stop = (stop + 1) % stops.size(); var to = stops.get(stop);
                guide.animate(CityGestures.Gesture.WAVE, 40);
                for (int i = 0; i < people.size(); i++) { var n = people.get(i); if (!n.isAlive()) continue; var goal = n == guide ? to : place(i - 1, to); var w = new Walker(n, null, List.of(n.position(), goal), 0, n == guide ? .10 : .092, 0); walkers.add(w); }
                return;
            }
            if (wait % 130 == 60) {
                var facts = FACTS.getOrDefault(id, new String[]{"Signori, da questa parte!"}); guide.gatheringLine = facts[line++ % facts.length];
                guide.animate(CityGestures.Gesture.TEACH, 70);
                for (var p : level.players()) if (p.distanceToSqr(guide) < 196) NpcSpeech.ambient(p, guide, Component.literal(guide.gatheringLine));
            }
            if (wait % 45 == 10 && people.size() > 1) {
                var n = people.get(1 + pick(people.size() - 1));
                if (n.isAlive()) { if (pick(4) == 0) n.animate(CityGestures.Gesture.HAPPY, 40); else { turn(n, n.getX() - guide.getX() + pick(5) - 2, n.getZ() - guide.getZ() + pick(5) - 2); n.animate(CityGestures.Gesture.SHOW_PHONE, 90); } }
            }
        }
    }

    // ------------------------------------------------------------------ terminals: a clerk and the board
    record Desk(String id, String name, BlockPos at, float yaw, String kinds) {}
    static final List<Desk> DESKS = List.of(new Desk("marittima", "Stazione Marittima", new BlockPos(788, 0, -296), 90, "crociera traghetto"),
            new Desk("beverello", "Molo Beverello", new BlockPos(531, 0, -205), -90, "aliscafo traghetto"), new Desk("aeroporto", "Aeroporto di Capodichino", new BlockPos(2872, 0, -4657), 0, "aereo"));
    static final class Terminal extends NeighbourGroup {
        final Desk desk; final List<Display.TextDisplay> rows = new ArrayList<>();
        Terminal(ServerLevel city, Desk d) {
            super(city, d.at.atY(63 + RealMap.get().ground(d.at.getX(), d.at.getZ())));
            desk = d;
            double a = Math.toRadians(d.yaw), fx = -Math.sin(a), fz = Math.cos(a), rx = -fz, rz = fx;
            var board = prop("tabellone_viaggi", 0, 0, 0); board.setYRot(d.yaw); board.setViewRange(2);
            // two columns of eight lines: what and where, then what it is doing
            for (int i = 0; i < 2; i++) {
                double off = i == 0 ? -.62 : 1.24;
                var t = new Display.TextDisplay(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("text_display")), city) { @Override public boolean shouldBeSaved() { return false; } };
                t.setPos(at.getX() + .5 + fx * .085 + rx * -off, at.getY() + 1.05, at.getZ() + .5 + fz * .085 + rz * -off); t.setYRot(d.yaw);
                Boards.style(t); city.addFreshEntity(t); rows.add(t);
            }
            var stand = new BlockPos(Mth.floor(at.getX() + .5 + fx * .9 + rx * 2.7), at.getY(), Mth.floor(at.getZ() + .5 + fz * .9 + rz * 2.7));
            var clerk = actor(stand, d.yaw, NapoliResident.Role.EMPLOYMENT_CLERK, 0, d.id.equals("aeroporto") ? "Hostess di terra" : "Biglietteria", SORRY);
            clerk.talk = p -> { refuse(p, clerk, null); menu(p); };
            refresh();
        }
        void refresh() {
            var list = next(level, desk.kinds, 8); var left = Component.literal(" ".repeat(26)); var right = Component.literal(" ".repeat(12));
            for (int i = 0; i < 8; i++) { left.append("\n"); right.append("\n"); if (i < list.size()) { left.append(list.get(i).text); right.append(list.get(i).state); } else { left.append(" "); right.append(" "); } }
            Boards.text(rows.get(0), left); Boards.text(rows.get(1), right);
        }
        @Override void tick() { age++; if (age % 40 == 0) refresh(); }
        @Override void close() { rows.forEach(Entity::discard); rows.clear(); super.close(); }
    }
    record Row(int in, Component text, Component state) {}
    /** the next departures and arrivals, soonest first */
    static List<Row> next(ServerLevel city, String kinds, int most) {
        var out = new ArrayList<Row>(); double t = now(city);
        for (var v : Viaggi.voyages()) {
            if (!kinds.contains(v.kind)) continue;
            int leave = (int) (((v.leave - t) % Viaggi.DAY + Viaggi.DAY) % Viaggi.DAY), arrive = (int) (((v.arrive - t) % Viaggi.DAY + Viaggi.DAY) % Viaggi.DAY);
            out.add(row(leave, Viaggi.clock(v.leave), "▲ " + v.to, !v.docked(t) ? "" : v.left(t) < 900 ? "IN PARTENZA" : "IMBARCO", 0xffd75e));
            if (!v.docked(t)) out.add(row(arrive, Viaggi.clock(v.arrive), "▼ " + v.from, arrive < 1500 ? "IN ARRIVO" : "", 0xf2f2ea));
        }
        out.sort(Comparator.comparingInt(Row::in));
        return out.stream().limit(most).toList();
    }
    private static Row row(int in, String clock, String place, String state, int ink) {
        return new Row(in, Component.literal(clock + "  " + place).withColor(ink), Component.literal(state.isEmpty() ? " " : state).withColor(0x6fe08a));
    }
    static int menu(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city"));
        var rows = new ArrayList<CompanionBoard.Entry>(); double t = now(p.level());
        rows.add(new CompanionBoard.Entry(Component.literal("Per ora parte solo la città"), Component.literal("Non ci sono ancora altre mappe: navi e aerei li prendono turisti e residenti. ").append(Holidays.departed(p.level())), ""));
        var list = new ArrayList<>(Viaggi.voyages());
        list.sort(Comparator.comparingDouble(v -> ((v.leave - t) % Viaggi.DAY + Viaggi.DAY) % Viaggi.DAY));
        for (var v : list) {
            String kind = switch (v.kind) { case "crociera" -> "Nave da crociera"; case "aereo" -> "Aereo"; case "aliscafo" -> "Aliscafo"; default -> "Traghetto"; };
            rows.add(new CompanionBoard.Entry(Viaggi.clock(v.leave) + " · " + v.name + " per " + v.to, kind + " · " + v.line + " · da " + v.from + ", arrivo " + Viaggi.clock(v.arrive) + (v.docked(t) ? " · adesso all'imbarco" : ""), "viaggi dove " + v.id));
        }
        return CityCompanion.show(p, "viaggi", "Navi e aerei", rows);
    }
    static int guide(ServerPlayer p, String id) {
        var v = Viaggi.voyage(id);
        if (v == null || !CityCompanion.inCity(p)) return 0;
        var at = BlockPos.containing(Viaggi.walk(port(v).ways[0]).getFirst());
        CityCompanion.pin(p, new CityCompanion.Goal("viaggi_" + id, at, Component.literal(v.name)));
        NapoliNotice.show(p, Component.literal(v.name + ": " + DailyLife.away(p.blockPosition(), at) + ". Arriva " + Viaggi.clock(v.arrive) + ", parte " + Viaggi.clock(v.leave) + "."));
        return 1;
    }

    // ------------------------------------------------------------------ the world's side
    private static final Map<String, NeighbourGroup> OPEN = new LinkedHashMap<>();
    static Map<String, NeighbourGroup> open() { return OPEN; }
    private static boolean near(ServerLevel city, Vec3 p, double r) { if (!city.hasChunkAt(BlockPos.containing(p))) return false; for (var v : city.players()) if (v.isAlive() && v.position().distanceToSqr(p) < r * r) return true; return false; }
    private static void keep(String id, boolean wanted, java.util.function.Supplier<NeighbourGroup> make) {
        var g = OPEN.get(id);
        if (!wanted) { if (g != null) { g.close(); OPEN.remove(id); } return; }
        if (g == null) OPEN.put(id, make.get());
    }
    static void update(ServerLevel city) {
        double t = now(city);
        for (var v : Viaggi.voyages()) {
            var first = Viaggi.walk(port(v).ways[0]).getFirst(); boolean open = OPEN.containsKey(v.id);
            boolean time = v.docked(t) || v.plane() && v.left(t) > -600 && v.alongside(t) > 0;
            keep(v.id, time && near(city, first, open ? port(v).reach + 24 : port(v).reach), () -> new Passengers(city, v));
        }
        boolean day = t > 900 && t < 12600;
        for (var e : Viaggi.sights().entrySet()) { String id = "gita_" + e.getKey(); boolean open = OPEN.containsKey(id); keep(id, day && near(city, e.getValue().getFirst(), open ? 92 : 70), () -> new Tour(city, e.getKey(), e.getValue(), party(t))); }
        for (var d : DESKS) { String id = "sportello_" + d.id; keep(id, near(city, new Vec3(d.at.getX(), 63 + RealMap.get().ground(d.at.getX(), d.at.getZ()), d.at.getZ()), OPEN.containsKey(id) ? 84 : 64), () -> new Terminal(city, d)); }
    }
    /** a hull is solid: whoever swims or falls into it is put beside it */
    static void hulls(ServerLevel city) {
        double t = now(city);
        for (var p : city.players()) {
            if (p.isSpectator() || p.getY() > 126 || !p.isAlive()) continue;
            for (var v : Viaggi.voyages()) {
                if (v.plane() || !(v.phase(t) >= 0)) continue;
                var pose = v.at(t); double dx = p.getX() - pose.x(), dz = p.getZ() - pose.z();
                if (dx * dx + dz * dz > 160 * 160) continue;
                double a = Math.toRadians(pose.yaw()), fx = -Math.sin(a), fz = Math.cos(a), right = -dx * fz + dz * fx, ahead = dx * fx + dz * fz;
                double l = v.halfLength(), bow = Math.clamp((l - ahead) / (l * .35), 0, 1), w = v.halfWidth() * Math.sin(bow * Math.PI / 2) + .35, top = v.kind.equals("crociera") ? 41 : 8;
                if (Math.abs(ahead) > l + .3 || Math.abs(right) > w || p.getY() > 63 + top || p.getY() < 55) continue;
                double side = right < 0 ? -1 : 1, out = side * (w + .25);
                var body = p.getRootVehicle();
                double x = pose.x() + fx * ahead - fz * out, z = pose.z() + fz * ahead + fx * out;
                if (w - Math.abs(right) < .8) { body.setDeltaMovement(new Vec3(-fz * side * .35, Math.max(body.getDeltaMovement().y, 0), fx * side * .35)); if (body instanceof ServerPlayer s) s.syncVelocity = true; }
                else p.teleportTo(x, p.getY(), z);
                if (p.tickCount % 60 == 0) p.sendOverlayMessage(Component.literal("Attenzione allo scafo!"));
            }
        }
    }
    static void closeAll() { OPEN.values().forEach(NeighbourGroup::close); OPEN.clear(); }

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(NapoliMap.LEVEL);
            if (city == null) return;
            if (server.getTickCount() % 200 == 60) Holidays.tick(city);
            if (city.players().isEmpty()) { if (!OPEN.isEmpty()) closeAll(); return; }
            hulls(city);
            if (server.getTickCount() % 20 == 7) update(city);
            for (var g : List.copyOf(OPEN.values())) g.tick();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> closeAll());
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("viaggi").executes(c -> menu(c.getSource().getPlayerOrException()))
                .then(Commands.literal("dove").then(Commands.argument("nave", net.minecraft.commands.arguments.StringArgument.word()).executes(c -> guide(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.StringArgument.getString(c, "nave")))))));
    }
    private CityTravel() {}
}
