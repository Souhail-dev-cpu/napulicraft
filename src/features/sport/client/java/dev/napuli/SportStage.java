package dev.napuli;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** The server side of the photo tour of the sports. */
public final class SportStage {
    static void go(ServerPlayer p, double x, double y, double z, float yaw, float pitch) { p.stopRiding(); p.teleportTo(p.level().getServer().getLevel(RealNaples.LEVEL), x, y, z, Set.of(), yaw, pitch, true); }
    static void look(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y - 1.62, dz = tz - z;
        go(p, x, y, z, (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
    }
    static void ok(boolean ok, String what) { Napuli.LOGGER.info("[REALTEST] {}: {}", ok ? "ok" : "FAILED", what); if (!ok) throw new AssertionError(what); }
    static void time(ServerLevel city, int ticks) { city.getServer().getCommands().performPrefixedCommand(city.getServer().createCommandSourceStack().withSuppressedOutput(), "time set " + ticks); }

    // ---------------------------------------------------------------- the contact sheet: eight people, eight moments of the same gesture
    static final int N = 8;
    private static final List<LivingEntity> ROW = new ArrayList<>();
    private static final double X = -616, Z = -2788;
    private static double y;
    public static void arrive(ServerPlayer p) { p.setGameMode(GameType.SPECTATOR); time(p.level(), 5000); go(p, X, 90, Z + 8, 180, 10); }
    public static void row(ServerPlayer p) {
        var city = p.level();
        y = DailyLife.ground((int) X, (int) Z).getY();
        for (int k = 0; k < 2 * N; k++) {
            var at = new BlockPos((int) X, (int) y, (int) Z);
            LivingEntity body;
            if (k < N) { var npc = NapoliResident.create(city, NapoliResident.Role.FOOTBALL_PLAYER, at, 0); npc.setEmploymentAppearance(NapoliResident.Role.FOOTBALL_PLAYER, k); npc.setNoAi(true); body = npc; }
            else { body = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("mannequin")).create(city, EntitySpawnReason.EVENT); }
            body.setNoGravity(true);
            body.snapTo(X + (k % N - (N - 1) / 2.) * 2.05, y + (k < N ? 0 : 2.75), Z, 0, 0);
            if (k < N || k % 2 == 0) body.setItemSlot(EquipmentSlot.CHEST, FootballKits.shirt("napoli", false, false));
            city.addFreshEntity(body); ROW.add(body);
        }
        look(p, X, y + .7, Z + 10.5, X, y + 2.3, Z);
    }
    public static void face(float yaw) { for (var body : ROW) { body.snapTo(body.getX(), body.getY(), body.getZ(), yaw, 0); body.setYBodyRot(yaw); body.setYHeadRot(yaw); } }
    /** called every tick: who is late in the row starts first */
    public static void stagger(SportAction.Move move, boolean left, int t) {
        for (int i = 0; i < N; i++) {
            int phase = Math.max(0, Math.round(move.ticks * .8f * i / (N - 1f)) - 1);
            if (move.ticks - phase == t) { SportAction.play(ROW.get(i), move, left); SportAction.play(ROW.get(i + N), move, left); }
        }
    }
    public static void clear(ServerPlayer p) { ROW.forEach(Entity::discard); ROW.clear(); }

    // ---------------------------------------------------------------- the pitch
    private static FootballPractice.Game game(ServerPlayer p) { return FootballPractice.match(p.level()); }
    private static int player;
    /** the football grounds: eye and target in metres from the centre of the pitch, night or day */
    private static final double[][] GROUND = {{-30, 22, 40, 0, 0, -4}, {0, 7.5, -34.4, 0, 0, 0}, {36, 2.2, 6, 48, 1.2, 0}, {51, 1.7, 1, 0, 2.5, 0}, {0, 1.7, 0, 0, 5, -36}, {-3, 2, -20, -10, 1, -26}, {30, 12, 20, -10, 0, -20},
            {-60, 30, 45, 0, 0, 0}, {30, 2.2, 7, 50, 1.2, 0}, {0, 22, -56, 0, 0, 0}, {53, 1.7, 2, 0, 3, 0}, {36, 2.2, 6, 48, 1.2, 0}};
    /** how bright the grass of the stadium is, in the sky's light and the lamps' */
    public static void light(ServerPlayer p) {
        var city = p.level(); int dark = 0; var c = RealLandmarks.STADIUM; String where = "";
        for (int x = -28; x <= 28; x += 2) for (int z = -40; z <= 40; z += 2) { var q = c.offset(x, 0, z); if (city.getBrightness(net.minecraft.world.level.LightLayer.SKY, q) < 12) { dark++; if (where.length() < 200) where += " " + x + "," + z + ":" + city.getBrightness(net.minecraft.world.level.LightLayer.SKY, q) + city.getBlockState(q.above()); } }
        Napuli.LOGGER.info("[REALTEST] dark {} {} chunk {}", dark, where, c);
    }
    public static final int GROUNDS = GROUND.length;
    public static void ground(ServerPlayer p, int n) {
        p.setGameMode(GameType.SPECTATOR); time(p.level(), n == GROUNDS - 1 ? 15500 : 5000);
        var v = n > 6 && n < 11 ? FootballPractice.Venue.stadium() : FootballPractice.Venue.practice(); var g = GROUND[n];
        var a = v.world(new Vec3(v.midX() + .5 + g[0], 0, v.midZ() + .5 + g[2])); var b = v.world(new Vec3(v.midX() + .5 + g[3], 0, v.midZ() + .5 + g[5]));
        look(p, a.x, v.y() + g[1] - 1.62, a.z, b.x, v.y() + g[4], b.z);
    }
    public static void pitch(ServerPlayer p) { p.setGameMode(GameType.SPECTATOR); time(p.level(), 5000); var g = FootballGround.STAND; go(p, g.getX(), g.getY() + 3, g.getZ(), 0, 10); }
    public static void kickoff(ServerPlayer p) { p.setGameMode(GameType.SURVIVAL); p.level().getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), "calcio guarda"); p.setGameMode(GameType.SPECTATOR); ok(game(p) != null, "the match is on"); }
    private static void clean(FootballPractice.Game g) { for (int i = 0; i < g.team.length; i++) { g.body.free(i); g.motion[i] = net.minecraft.world.phys.Vec3.ZERO; } }
    private static void put(FootballPractice.Game g, int slot, double x, double z, float yaw) { var at = g.venue.world(new net.minecraft.world.phys.Vec3(x, g.venue.y(), z)); g.team[slot].snapTo(at.x, at.y, at.z, yaw, 0); g.team[slot].setYBodyRot(yaw); g.team[slot].setYHeadRot(yaw); }
    private static void camera(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) { look(p, x, y - 1.62, z, tx, ty, tz); }
    /** scene by scene: what happens is the game's own doing, only the places are given */
    public static void scene(ServerPlayer p, int n) {
        var g = game(p); var v = g.venue; clean(g);
        double goal = v.maxX() + .5, mid = v.midZ() + .5, y = v.y();
        for (int i = 1; i < g.team.length; i++) if (i != 11) put(g, i, v.midX() - 14 + i, v.minZ() + 3 + i % 5, 0);
        switch (n) {
            case 0, 1, 2 -> { put(g, 4, goal - 15, mid + (n - 1) * 3, -90); put(g, 11, goal - 1.2, mid, 90); g.setOwner(4); g.held = 8; camera(p, goal - 7.5, y + 2.6, mid - 8.5, goal - 2, y + 1.1, mid); }
            case 3 -> { put(g, 10, goal - 11, v.maxZ() - 5, -120); put(g, 4, goal - 13, mid + 1, -90); put(g, 14, goal - 9, mid + 3, 90); put(g, 11, goal - 1.2, mid, 90); g.setOwner(10); g.held = 8; g.body.cross(10); camera(p, goal - 14, y + 3.4, mid - 9, goal - 8, y + 1.6, mid + 2); }
            case 4 -> { put(g, 4, v.midX(), mid, -90); put(g, 13, v.midX() + 5.2, mid + 1, 100); g.setOwner(4); g.held = 0; g.ticks += 200; g.body.slide(13, new net.minecraft.world.phys.Vec3(-1, 0, -.15).normalize()); camera(p, v.midX() + 2, y + 2, mid - 6.5, v.midX() + 2, y + .7, mid); }
            case 5 -> { put(g, 9, v.midX() + 3, v.minZ() + 3.5, 0); put(g, 8, v.midX() + 10, v.minZ() + 12, 0); for (int i = 12; i < 22; i++) put(g, i, v.midX() + i, mid + 9, 0); g.setOwner(-1); g.kicker = 13; g.ball = new net.minecraft.world.phys.Vec3(v.midX() + 2, y, v.minZ() + 1); g.velocity = new net.minecraft.world.phys.Vec3(0, 0, -.6); camera(p, v.midX() - 3, y + 2.4, v.minZ() + 8.5, v.midX() + 2, y + 1.2, v.minZ() + 1.5); }
            case 6 -> { put(g, 4, goal - 5, mid + 3, -90); put(g, 3, goal - 9, mid + 6, -90); put(g, 9, goal - 10, mid + 2, -90); put(g, 10, goal - 10, mid + 9, -90); put(g, 11, goal - 1.2, mid - 2, 90); put(g, 12, goal - 6, mid - 1, 90); g.setOwner(-1); g.kicker = 4; g.ball = new net.minecraft.world.phys.Vec3(goal - 2, y + .6, mid + 1.6); g.velocity = new net.minecraft.world.phys.Vec3(.8, 0, 0); camera(p, goal - 14, y + 3.2, mid - 2, goal - 5, y + 1, mid + 7); }
            default -> {}
        }
    }
    public static void play(ServerPlayer p) { p.setGameMode(GameType.SURVIVAL); p.level().getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), "calcio gioca napoli"); ok(game(p).controls(p), "the player is on the pitch"); }
    /** the player's own gestures, seen from behind him as he plays */
    public static void own(ServerPlayer p, int n) {
        var g = game(p); var v = g.venue; clean(g);
        double goal = v.maxX() + .5, mid = v.midZ() + .5, y = v.y();
        for (int i = 1; i < g.team.length; i++) if (i != 11 && g.team[i] != null) put(g, i, v.midX() - 14 + i, v.minZ() + 3 + i % 5, 0);
        int slot = g.slotOf(p); g.ticks += 100; g.seat(p).stamina = 90; p.removeAllEffects();
        if (n == 0) { go(p, goal - 16, y, mid + 2, -95, 0); put(g, 11, goal - 1.2, mid, 90); g.setOwner(slot); }
        if (n == 1) { go(p, goal - 9, y, mid, -90, 0); put(g, 11, goal - 1.2, mid, 90); g.setOwner(-1); g.kicker = 9; g.ball = new net.minecraft.world.phys.Vec3(goal - 9, y + 2.6, mid + 7); g.velocity = new net.minecraft.world.phys.Vec3(0, .19, -.42); }
        if (n == 2) { go(p, v.midX(), y, mid, -90, 0); put(g, 13, v.midX() + 5, mid + .5, -90); g.setOwner(13); g.held = 0; }
    }
    public static void own(ServerPlayer p, String command) { p.level().getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), command); }
    public static void leave(ServerPlayer p) { own(p, "calcio esci"); }

    // ---------------------------------------------------------------- the street court
    private static BasketCourts.Court court() { return BasketCourts.all().get(1); }
    private static BasketGame basket() { var o = BasketCourts.open(court().id()); if (o == null) ok(false, "the court is open"); return o.game; }
    private static net.minecraft.world.phys.Vec3 on(double x, double y, double z) { return court().hoop().world(new net.minecraft.world.phys.Vec3(x, y, z)); }
    private static void eye(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) { var a = on(x, y - 1.62, z); var b = on(tx, ty, tz); look(p, a.x, a.y, a.z, b.x, b.y, b.z); }
    public static void court(ServerPlayer p) { p.setGameMode(GameType.SPECTATOR); time(p.level(), 5000); eye(p, 9, 6, 14, 0, 1.6, 3); }
    private static void stand(BasketGame g, int i, double x, double z) {
        var s = g.side[i]; var w = on(x, 0, z); var t = on(0, 0, 0);
        float yaw = (float) Math.toDegrees(Math.atan2(w.x - t.x, t.z - w.z));
        if (s.player != null) s.player.teleportTo(s.player.level(), w.x, w.y, w.z, Set.of(), yaw, 0, true); else { s.npc.setPos(w); s.npc.setYRot(yaw); s.npc.setYBodyRot(yaw); s.npc.setYHeadRot(yaw); }
        s.at = new net.minecraft.world.phys.Vec3(x, 0, z); s.motion = net.minecraft.world.phys.Vec3.ZERO; s.before = null; s.busy = 0; s.jump = -99; s.rest = g.ticks + 200;
    }
    /** 0 the game as it is, 1 jump shot, 2 dunk, 3 block, 4 steal, 5 lay-up */
    public static void basket(ServerPlayer p, int n) {
        var g = basket(); g.over = 0; g.side[0].points = 4; g.side[1].points = 6;
        if (n == 0) { eye(p, 9.5, 5.5, 13, -.5, 1.3, 3.5); return; }
        double z = n == 1 || n == 3 ? 4.6 : n == 4 ? 6 : 4.6;
        stand(g, 0, .2, z); stand(g, 1, n == 3 ? .1 : n == 4 ? .2 : 3.5, n == 3 ? z - 1.1 : n == 4 ? z - 1.1 : 6.5);
        g.take(0); g.clear = false;
        if (n == 1 || n == 3) { eye(p, 5.4, 2.6, 5.6, .2, 1.9, 2.4); g.shoot(0); if (n == 3) g.side[1].plan = -7; }
        if (n == 2 || n == 5) { eye(p, 4.6, 2.5, 3.6, 0, 1.9, .8); g.side[0].motion = new net.minecraft.world.phys.Vec3(0, 0, -.24); g.side[0].plan = 1; g.side[0].planAt = -60; }
        if (n == 4) { eye(p, 4.2, 2, 7, .2, 1.1, 5.2); g.held = 20; }
    }
    public static void basketStep(ServerPlayer p, int n, int k) {
        var g = basket();
        if ((n == 2 || n == 5) && g.owner == 0 && g.shot == null && BasketGame.range(g.side[0].at) < 3) { g.shoot(0); if (g.shot != null && g.shot != (n == 2 ? SportAction.Move.DUNK : SportAction.Move.LAYUP)) { g.shot = n == 2 ? SportAction.Move.DUNK : SportAction.Move.LAYUP; SportAction.play(g.side[0].npc, g.shot, false); } }
        if (n == 3 && k == 5) { g.side[1].busy = 0; g.jump(1); }
        if (n == 4 && k == 10) for (int i = 0; i < 40 && g.owner == 0; i++) { g.side[1].busy = 0; g.steal(1); }
    }
    public static void challenge(ServerPlayer p) {
        p.setGameMode(GameType.SURVIVAL); var w = on(2, 0, 9); go(p, w.x, w.y, w.z, 0, 0);
        own(p, "basket"); ok(BasketCourts.isPlaying(p), "the player has taken a place");
    }
    /** the player in the middle of the court, the ball in his hands or in the other's */
    public static void mine(ServerPlayer p, int n) {
        var g = basket(); int i = g.side[0].player == p ? 0 : 1; g.over = 0;
        stand(g, i, 0, n == 0 ? 6 : n == 1 ? 4.6 : 5.4); stand(g, 1 - i, n == 1 ? 3 : .2, n == 2 ? 6.6 : 3.4);
        g.take(n == 2 ? 1 - i : i); g.clear = false;
    }
    public static void score(ServerPlayer p) { var g = basket(); Napuli.LOGGER.info("[REALTEST] basket {}-{} shots {} made {}", g.side[0].points, g.side[1].points, g.shots, g.made); }
    private SportStage() {}
}
