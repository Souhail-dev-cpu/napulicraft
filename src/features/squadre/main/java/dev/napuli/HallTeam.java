package dev.napuli;

import com.mojang.math.Transformation;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** What goes on in a sports hall while somebody is near: the first team trains, or a try-out, a match of the championship, an exercise. */
final class HallTeam extends NeighbourGroup {
    static final int IDLE = 0, TRYOUT = 1, LEAGUE = 2, DRILL = 3;
    /** us is always side 0 */
    static final class Session {
        final int kind; final String us, them, key; final boolean home; final int role, drill; boolean settled;
        Session(int kind, String us, String them, String key, boolean home, int role, int drill) { this.kind = kind; this.us = us; this.them = them; this.key = key; this.home = home; this.role = role; this.drill = drill; }
    }
    private static final Session NOBODY = new Session(IDLE, "", "", "", true, 0, 0);
    static final String[] NAMES = {"Esposito", "Russo", "Romano", "Coppola", "Ferrara", "Marino", "Greco", "Gallo", "De Luca", "Amato", "Fusco", "Riccio", "Sorrentino", "Caputo", "Longo", "Rinaldi", "Vitale", "Parisi", "Ruggiero", "Palumbo", "Capasso", "Iovine", "Napolitano", "Cozzolino", "Maisto", "Pagano", "Siciliano", "Costa", "Imparato", "Granata"};
    final Halls hall; final TeamSport sport; final NetGame.Place place; Session now = NOBODY;
    BasketMatch basket; VolleyGame volley; HoopsDrill drill; private NapoliResident coach; private final List<NapoliResident> crowd = new ArrayList<>(); private Display.ItemDisplay ring; private final Set<UUID> told = new HashSet<>();

    HallTeam(ServerLevel city, Halls hall) {
        super(city, hall.block()); this.hall = hall; sport = hall.sport(); place = hall.place();
        var way = place.way(new Vec3(1, 0, 0)).normalize(); float k = (float) hall.scale;
        if (sport == TeamSport.BASKET) for (int s = -1; s <= 1; s += 2) {
            var pole = hall.middle().add(way.scale(s * (BasketMatch.RING * k + 1.4))); var base = place.world(new Vec3(s * 14, 0, 0)); float yaw = DailyLife.facing(-s * way.x, -s * way.z);
            put("canestro", pole, yaw + 180); var lines = put("linee_basket", base, yaw); lines.setTransformation(new Transformation(null, null, new Vector3f(15f / 14 * k, 1, k), null));
        } else { float yaw = DailyLife.facing(way.x, way.z); put("rete_volley", hall.middle(), yaw); put("campo_volley", hall.middle(), yaw); }
        var edge = new Vec3(1.5, 0, -hall.width() - 1.3); var w = place.world(edge); var in = place.way(new Vec3(0, 0, 1));
        coach = actor(BlockPos.containing(w), yaw(in.x, in.z), NapoliResident.Role.FOOTBALL_COACH, 0, "Mister " + NAMES[Math.floorMod(hall.club.hashCode(), NAMES.length)], ""); coach.setPos(w);
        coach.talk = p -> Squads.page(p, sport);
        sign(city); idle();
    }
    /** the name over the entrance, on the wall */
    private void sign(ServerLevel city) {
        var door = hall.door(); for (int k = 0; k < 4; k++) for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var wall = door.relative(d, k + 1); if (RealMap.get().building(wall.getX(), wall.getZ()) != hall.building()) continue;
            var f = RealFacades.nearest(RealMap.get(), door.getX(), door.getZ(), -d.getStepX(), -d.getStepZ()); if (f == null) continue;
            // over the canopy of the door; beside it where a balcony hangs over the entrance
            float s = (float) ((door.getX() + .5 - f.x) * f.dx + (door.getZ() + .5 - f.z) * f.dz); if (hall == Halls.CANGIANI) s += s + 4 < f.length ? 3.2f : -3.2f;
            var t = new Display.TextDisplay(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("text_display")), city) { @Override public boolean shouldBeSaved() { return false; } };
            t.setPos(f.x(s, .12f), hall.floor() + (hall == Halls.CANGIANI ? 2.7 : 3.25), f.z(s, .12f)); t.setYRot(yaw(f.nx, f.nz)); Boards.style(t); t.setBackgroundColor(0xff17344a); t.setFlags((byte) 0); t.setTransformation(new Transformation(null, null, new Vector3f(1.7f), null)); t.setText(net.minecraft.network.chat.Component.literal(" " + hall.title.toUpperCase(Locale.ROOT) + " \n " + club().name() + " "));
            city.addFreshEntity(t); sign = t; return;
        }
    }
    private Display.TextDisplay sign;
    private Display.ItemDisplay put(String id, Vec3 w, float yaw) { var p = prop(id, w.x - at.getX() - .5, w.y - at.getY(), w.z - at.getZ() - .5); p.setYRot(yaw); p.setViewRange(1.8f); return p; }
    /** where a body looks; DailyLife.facing is for models */
    static float yaw(double x, double z) { return (float) Math.toDegrees(Math.atan2(-x, z)); }
    boolean busy() { return now.kind != IDLE; }
    TeamSport.Club club() { return sport.club(hall.club); }

    // ---------------------------------------------------------------- who is on the court
    private NapoliResident athlete(Vec3 local, String club, boolean away, int n) {
        var w = place.world(local); int seed = Math.floorMod(club.hashCode() * 31 + n * 7, 216); var who = Athletes.of(level, sport, sport.club(club), n);
        var npc = actor(BlockPos.containing(w), 0, NapoliResident.Role.FOOTBALL_PLAYER, seed, who.name(), "Dopo l'allenamento parliamo.");
        Physique.dress(npc, who.build());
        npc.setPos(w); npc.setItemSlot(EquipmentSlot.CHEST, FootballKits.shirt(club, away, false)); npc.setDropChance(EquipmentSlot.CHEST, 0); npc.setPermanentlyInvulnerable(true);
        npc.talk = p -> { if (!Squads.isPlaying(p)) Squads.page(p, sport); }; return npc;
    }
    private void clear() {
        for (var p : players()) Squads.view(p, false);
        if (basket != null) { for (var m : basket.men) off(m.npc); basket.close(); basket = null; }
        if (volley != null) { for (var m : volley.men) off(m.npc); volley.close(); volley = null; }
        for (var c : crowd) { CityMovement.stand(c); off(c); } crowd.clear(); drill = null; if (ring != null) { ring.discard(); props.remove(ring); ring = null; }
    }
    private void off(NapoliResident npc) { if (npc != null) { people.remove(npc); npc.discard(); } }
    private Athletes.Athlete who(String club, int n) { return Athletes.of(level, sport, sport.club(club), n); }
    /** a match of the championship is played by who they are; in a try-out or in training the whole side is moved up or down until it is worth what the coach wants */
    private float shift(String club, int from, float strength) {
        if (now.kind == LEAGUE) return 0; float sum = 0; for (int i = 0; i < sport.each; i++) for (int v : who(club, from + i).skills()) sum += value(v); return strength - sum / (sport.each * 5);
    }
    /** both teams come in; n = how many a side for an exercise */
    private void teams(String us, float a, String them, float b, int length, boolean reserves) {
        int bench = reserves ? sport.each : 0; float x = shift(us, bench, a), y = shift(them, 0, b);
        if (sport == TeamSport.BASKET) {
            basket = new BasketMatch(level, place, length); basket.finished = this::over;
            for (var m : basket.men) { m.npc = athlete(new Vec3(-BasketMatch.dir(m.side) * (2 + m.slot), 0, (m.slot - 2) * 2.4), m.side == 0 ? us : them, m.side == 1, m.slot + (m.side == 0 ? bench : 0)); m.be(who(m.side == 0 ? us : them, m.slot + (m.side == 0 ? bench : 0)), m.side == 0 ? x : y); m.at = place.local(m.npc.position()); }
            basket.start();
        } else {
            volley = new VolleyGame(level, place, 6); volley.to = length; volley.finished = (m, won) -> { if (m == volley.men[0]) over(volley.points[0], volley.points[1]); };
            for (var m : volley.men) { m.npc = athlete(m.home, m.side == 0 ? us : them, m.side == 1, m.slot + (m.side == 0 ? bench : 0)); m.be(who(m.side == 0 ? us : them, m.slot + (m.side == 0 ? bench : 0)), m.side == 0 ? x : y); m.at = m.home; }
            volley.restart();
        }
    }
    private static float value(int skill) { return Math.clamp((skill - 32) / 62f, .05f, 1); }
    static float value(int skill, float shift) { return Math.clamp(value(skill) + shift, .05f, 1); }
    /** the place of a resident goes to somebody at the keys */
    private void sit(ServerPlayer p, int slot, List<Integer> skills) {
        // as he is today: with the ceiling of his body, his muscles and his kilos
        var today = Physique.today(p, sport, skills); float[] s = new float[5]; for (int i = 0; i < 5; i++) s[i] = value(today.get(i));
        Vec3 at;
        if (basket != null) { var m = basket.men[slot]; off(m.npc); m.npc = null; m.player = p; m.shoot = s[0]; m.handle = s[1]; m.pass = s[2]; m.guard = s[3]; m.legs = s[4]; m.who = null; m.temper = null; m.power = Physique.power(p); m.spring = s[4]; at = drill != null ? drill.start() : m.at; m.before = null; m.at = at; }
        else { var m = volley.men[slot]; off(m.npc); m.npc = null; m.player = p; m.serve = s[0]; m.receive = s[1]; m.set = s[2]; m.attack = s[3]; m.block = s[4]; m.skill = (s[0] + s[1] + s[2] + s[3] + s[4]) / 5; m.who = null; m.calm = m.press = 0; at = m.home; m.before = null; m.at = at; }
        var w = place.world(at); var look = place.way(new Vec3(1, 0, 0)); p.teleportTo(level, w.x, w.y, w.z, Set.of(), yaw(look.x, look.z), 4, true);
        Squads.PLAYING.put(p.getUUID(), this); NetCourts.view(p, true);
    }
    List<ServerPlayer> players() {
        var out = new ArrayList<ServerPlayer>(); if (basket != null) for (var m : basket.men) if (m.player != null) out.add(m.player); if (volley != null) for (var m : volley.men) if (m.player != null) out.add(m.player); return out;
    }
    int slot(ServerPlayer p) { if (basket != null) for (var m : basket.men) if (m.player == p) return m.slot; if (volley != null) for (var m : volley.men) if (m.player == p) return m.slot; return -1; }

    void idle() {
        for (var p : players()) Squads.PLAYING.remove(p.getUUID()); clear(); now = NOBODY; float s = club().strength();
        teams(hall.club, s, hall.club, s, sport == TeamSport.BASKET ? 240 * 20 : 15, true); audience(hall.stands ? 6 : 0);
    }
    private void audience(int n) {
        var seats = hall.seats(); boolean sitting = !seats.isEmpty(); if (!sitting) n = Math.min(n, 6);
        for (int i = 0; i < n; i++) {
            var in = place.way(new Vec3(0, 0, 1)); int look = Math.floorMod(hall.ordinal() * 977 + i * 131, 1000); NapoliResident npc;
            if (sitting) { var at = seats.get(Math.floorMod(i * 53 + 17, seats.size())); double s = Math.signum(hall.z - at.getZ()); npc = actor(at, yaw(0, s), NapoliResident.Role.PASSERBY, i, "Tifoso", "Jamme bello!"); npc.setRosterLook(RosterAppearance.look(i % 2, look)); CityMovement.sitAt(npc, at); npc.setYHeadRot(yaw(0, s)); npc.setYBodyRot(yaw(0, s)); }
            else { var w = place.world(new Vec3(-7 + i * 2, 0, hall.width() + 1.5)); npc = actor(BlockPos.containing(w), yaw(-in.x, -in.z), NapoliResident.Role.PASSERBY, i, "Tifoso", "Jamme bello!"); npc.setPos(w); npc.setRosterLook(RosterAppearance.look(i % 2, look)); }
            crowd.add(npc);
        }
    }
    void tryout(ServerPlayer p, int role, List<Integer> skills) {
        clear(); now = new Session(TRYOUT, hall.club, hall.club, "", true, role, 0); float s = club().strength();
        teams(hall.club, s - .03f, hall.club, s - .03f, sport == TeamSport.BASKET ? 110 * 20 : 8, true); sit(p, role, skills); audience(4);
    }
    void league(ServerPlayer p, int role, List<Integer> skills, String them, String key, boolean home) {
        clear(); now = new Session(LEAGUE, hall.club, them, key, home, role, 0);
        teams(hall.club, club().strength(), them, sport.club(them).strength(), sport == TeamSport.BASKET ? 240 * 20 : 15, false); sit(p, role, skills); audience(hall.stands ? 26 : 6);
    }
    /** a mate of the same club takes his own place in a match that has started */
    boolean join(ServerPlayer p, int role, List<Integer> skills) {
        if (now.kind != LEAGUE || now.settled) return false; boolean taken = basket != null ? basket.men[role].player != null || basket.owner == role || basket.shot != null : volley.men[role].player != null || volley.live; if (taken) return false; sit(p, role, skills); return true;
    }
    void train(ServerPlayer p, int role, List<Integer> skills, int what) {
        clear(); now = new Session(DRILL, hall.club, hall.club, "", true, role, what); float s = club().strength();
        if (sport == TeamSport.BASKET) {
            basket = new BasketMatch(level, place, 9999); basket.dead = 0; var m = basket.men[role]; m.player = p;
            for (var o : basket.men) if (o != m) {
                Vec3 at = null; if (what == HoopsDrill.PASSES) { if (o.side == 0) at = HoopsDrill.mate(o.slot < role ? o.slot : o.slot - 1); else if (o.slot < 2) at = new Vec3(1.6 + o.slot, 0, 0); } else if (what == HoopsDrill.STOPS && o.side == 1 && o.slot == role) at = new Vec3(-4, 0, 0);
                if (at == null) continue; o.npc = athlete(at, hall.club, o.side == 1, o.slot + 5); o.be(who(hall.club, o.slot + 5), shift(hall.club, 5, s)); o.at = at; if (o.side == 0) basket.face(o, new Vec3(-2 - at.x, 0, -at.z), 180);
            }
            drill = new HoopsDrill(basket, m, what, n -> Squads.trained(p, this, what, n)); sit(p, role, skills); ring = put("segno_palla", hall.middle().add(0, -3, 0), 0);
        } else { teams(hall.club, s, hall.club, s, 99, true); sit(p, role, skills); volley.trained = n -> Squads.trained(p, this, what, n); volley.train(what, volley.men[role]); }
    }
    private int ending = -1;
    private void over(int a, int b) { if (now.kind != IDLE && !now.settled) { now.settled = true; Squads.settle(this, a, b); } ending = 90; }
    void finish() { ending = 40; now.settled = true; }
    void leave(ServerPlayer p) {
        Squads.PLAYING.remove(p.getUUID()); NetCourts.view(p, false); if (players().size() <= 1 || now.kind != LEAGUE) { idle(); return; }
        // the others go on: a resident takes his place
        if (basket != null) for (var m : basket.men) if (m.player == p) { m.player = null; m.npc = athlete(m.at, now.us, false, m.slot); m.be(who(now.us, m.slot), 0); m.motion = Vec3.ZERO; }
        if (volley != null) for (var m : volley.men) if (m.player == p) { m.player = null; m.npc = athlete(m.home, now.us, false, m.slot); m.be(who(now.us, m.slot), 0); m.at = m.home; m.motion = Vec3.ZERO; m.hitAt = -1; m.busy = 0; }
    }

    // ---------------------------------------------------------------- once a tick
    @Override void tick() {
        super.tick();
        for (var p : players()) {
            boolean away = hall.far(p.blockPosition()) > 34 && !now.settled;
            if (p.isRemoved() || !p.isAlive() || p.level() != level || p.isPassenger() || p.isSpectator() || Carabinieri.isJailed(p) || away) { if (away && now.kind == LEAGUE) Squads.forfeit(p, this); else leave(p); return; }
        }
        if (basket != null) for (var m : basket.men) if (m.npc != null && !m.npc.isAlive()) { off(m.npc); m.npc = athlete(m.at, m.side == 0 ? hall.club : now.them.isEmpty() ? hall.club : now.them, m.side == 1, m.slot); }
        if (volley != null) for (var m : volley.men) if (m.npc != null && !m.npc.isAlive()) { off(m.npc); m.npc = athlete(m.home, m.side == 0 ? hall.club : now.them.isEmpty() ? hall.club : now.them, m.side == 1, m.slot); m.at = m.home; }
        if (basket != null) basket.tick(); if (drill != null) drill.tick();
        if (volley != null) { volley.tick(); volley.pushBack(5.1); }
        if (ring != null) { var t = drill == null ? null : drill.target; var w = t == null ? hall.middle().add(0, -3, 0) : place.world(t).add(0, .03, 0); if (ring.position().distanceToSqr(w) > .001) ring.setPos(w); }
        if (ending > 0 && --ending == 0) { ending = -1; idle(); return; }
        if (age % 2 == 0) for (var p : players()) send(p);
        if (age % 60 == 0) for (var c : crowd) if (level.getRandom().nextInt(3) == 0) c.animate(level.getRandom().nextBoolean() ? CityGestures.Gesture.HAPPY : CityGestures.Gesture.SHOUT, 40);
        if (age % 20 == 0) for (var p : level.players()) if (hall.inside(p.blockPosition()) && !p.isSpectator() && told.add(p.getUUID())) Squads.welcome(p, this);
    }
    private void send(ServerPlayer p) {
        String us = sport.club(hall.club).name(), them = now.kind == LEAGUE ? sport.club(now.them).name() : now.kind == DRILL ? sport.drills[now.drill] : "Titolari"; if (now.kind == TRYOUT) us = "Riserve";
        if (volley != null && ServerPlayNetworking.canSend(p, NetView.TYPE)) for (var m : volley.men) if (m.player == p) ServerPlayNetworking.send(p, new NetView(volley.view(m), them, volley.ticks - m.saidAt < 30 ? m.said : ""));
        if (basket != null && ServerPlayNetworking.canSend(p, HoopsView.TYPE)) for (var m : basket.men) if (m.player == p) {
            boolean d = drill != null; int i = basket.index(m);
            ServerPlayNetworking.send(p, new HoopsView(new int[] {basket.moment(i), d ? drill.good : basket.points[m.side], d ? drill.tries : basket.points[1 - m.side], d ? drill.left() : (basket.clock + 19) / 20, (basket.shotClock + 19) / 20, m.points, m.assists, m.rebounds, d ? 1 : 0, d ? HoopsDrill.REPS[now.drill] : 0}, us, them, basket.ticks - m.saidAt < 34 ? m.said : ""));
        }
    }
    @Override void close() { for (var p : players()) { Squads.PLAYING.remove(p.getUUID()); NetCourts.view(p, false); } clear(); if (sign != null) sign.discard(); super.close(); }
}
