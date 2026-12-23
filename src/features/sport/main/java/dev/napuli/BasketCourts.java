package dev.napuli;

import com.google.gson.JsonParser;
import com.mojang.math.Transformation;
import com.mojang.serialization.Codec;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** The basketball courts of the real city (OpenStreetMap): hoops, lines, two locals who play, and whoever wants to take the place of one. */
public final class BasketCourts {
    /** middle of the court, direction of its long side, size in metres */
    record Court(int id, double x, double z, double dx, double dz, double length, double width) {
        int y() { return DailyLife.ground((int) Math.floor(x), (int) Math.floor(z)).getY(); }
        Vec3 at(double along, double side) { return new Vec3(x + dx * along - dz * side, y(), z + dz * along + dx * side); }
        /** the hoop with the most even ground in front is the one they play at */
        BasketGame.Hoop hoop() { return new BasketGame.Hoop(at(-ring(), 0), dx, dz); }
        double ring() { return length / 2 - 1.57; }
        BlockPos block() { return BlockPos.containing(x, y(), z); }
    }
    private static final List<Court> ALL = new ArrayList<>();
    static synchronized List<Court> all() {
        if (ALL.isEmpty()) try (var in = new InputStreamReader(BasketCourts.class.getResourceAsStream("/data/napuli/campetti.json"), StandardCharsets.UTF_8)) {
            for (var e : JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("campetti")) {
                var a = e.getAsJsonArray(); double r = Math.toRadians(a.get(2).getAsDouble());
                ALL.add(new Court(ALL.size(), a.get(0).getAsDouble(), a.get(1).getAsDouble(), Math.cos(r), Math.sin(r), a.get(3).getAsDouble(), a.get(4).getAsDouble()));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return ALL;
    }
    static Court nearest(BlockPos at) { return all().stream().min(Comparator.comparingDouble(c -> Math.hypot(c.x - at.getX(), c.z - at.getZ()))).orElseThrow(); }

    private static final AttachmentType<Integer> WON = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("basket_vinte"));
    private static final AttachmentType<Integer> BEST = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("basket_scarto"));

    // ---------------------------------------------------------------- a court with people on it
    static final class Open extends NeighbourGroup {
        final Court court;
        final BasketGame game;
        private final Set<UUID> told = new HashSet<>();
        Open(ServerLevel city, Court c) {
            super(city, c.block());
            court = c;
            for (int s = -1; s <= 1; s += 2) {
                var pole = c.at(s * (c.ring() + 1.4), 0); var base = c.at(s * c.length / 2, 0);
                float yaw = DailyLife.facing(-s * c.dx, -s * c.dz);
                put("canestro", pole, yaw + 180);
                var lines = put("linee_basket", base, yaw);
                lines.setTransformation(new Transformation(null, null, new Vector3f((float) (c.width / 14), 1, (float) (c.length / 28)), null));
                lines.setViewRange(1.6f);
                for (int y = 0; y < 3; y++) DailyLife.solid(city, BlockPos.containing(pole).above(y));
            }
            game = new BasketGame(city, c.hoop());
            game.finished = this::finished;
            local(0); local(1);
        }
        private net.minecraft.world.entity.Display.ItemDisplay put(String id, Vec3 w, float yaw) {
            var p = prop(id, w.x - at.getX() - .5, 0, w.z - at.getZ() - .5);
            p.setYRot(yaw); p.setViewRange(1.6f);
            return p;
        }
        private static final String[] NAMES = {"Antonio", "Luca", "Raffaele", "Marika", "Giovanni", "Alessia", "Peppe", "Francesco", "Daniele", "Noemi"};
        private static final String[] LINES = {"Vuo' jucà? Uno contro uno, chi arriva a unnice vence.", "Chi segna 'a fora fa duje punte, guagliò.", "Pigliate 'o pallone e famme vedé che saje fà.", "Ccà se joca fino a notte."};
        /** somebody from the neighbourhood comes in where nobody plays */
        void local(int i) {
            var start = new Vec3(i == 0 ? 1.2 : -.4, 0, i == 0 ? 7.6 : 4.8);
            var w = game.hoop.world(start);
            int who = Math.floorMod(court.id * 3 + i * 5, NAMES.length);
            var npc = actor(BlockPos.containing(w), 0, NapoliResident.Role.PASSERBY, who, NAMES[who], LINES[Math.floorMod(court.id + i, LINES.length)]);
            npc.setRosterLook(RosterAppearance.look(0, who * 2 + (NAMES[who].endsWith("a") || NAMES[who].equals("Noemi") ? 1 : 0)));
            npc.setPos(w);
            game.side[i].npc = npc; game.side[i].player = null; game.side[i].motion = Vec3.ZERO;
        }
        boolean join(ServerPlayer p) {
            int i = game.side[1].player == null ? 1 : game.side[0].player == null ? 0 : -1;
            if (i < 0 || PLAYING.containsKey(p.getUUID())) return false;
            var s = game.side[i];
            people.remove(s.npc); s.npc.discard(); s.npc = null;
            s.player = p; s.before = null; s.motion = Vec3.ZERO; s.busy = 0;
            PLAYING.put(p.getUUID(), this);
            game.side[0].points = game.side[1].points = 0; game.over = 0;
            // the guest starts
            game.owner = game.shooter = -1; game.shot = null; game.live = game.clear = false; game.only = i;
            game.ball = new Vec3(0, BasketGame.BALL, 7.4); game.velocity = Vec3.ZERO;
            note(p, "Uno contro uno a 11 con " + game.side[1 - i].name() + ": palla a te, raccoglila a metà campo.");
            return true;
        }
        void leave(ServerPlayer p) {
            PLAYING.remove(p.getUUID());
            for (int i = 0; i < 2; i++) if (game.side[i].player == p) {
                game.side[0].points = game.side[1].points = 0; game.over = 0;
                if (game.owner == i || game.shot != null) { game.owner = game.shooter = game.only = -1; game.shot = null; game.live = false; }
                if (level.isLoaded(at)) local(i);
            }
        }
        private void finished(BasketGame.Side s, boolean won) {
            if (s.player == null) return;
            int other = game.side[0] == s ? game.side[1].points : game.side[0].points;
            if (won) s.player.setAttached(WON, s.player.getAttachedOrElse(WON, 0) + 1);
            int gap = s.points - other;
            if (gap > s.player.getAttachedOrElse(BEST, 0)) s.player.setAttached(BEST, gap);
            note(s.player, (won ? "Hai vinto " : "Hai perso ") + s.points + " a " + other + ". Partite vinte: " + s.player.getAttachedOrElse(WON, 0) + ". Si ricomincia.");
        }
        @Override void tick() {
            super.tick();
            for (var s : game.side) if (s.player != null && (s.player.isRemoved() || !s.player.isAlive() || s.player.level() != level || s.player.isPassenger() || s.player.isSpectator() || Carabinieri.isJailed(s.player) || s.player.distanceToSqr(game.hoop.ring()) > 26 * 26)) { var p = s.player; leave(p); if (!p.isRemoved()) note(p, "Hai lasciato il campetto."); }
            for (var s : game.side) if (s.player == null && !s.npc.isAlive()) { people.remove(s.npc); local(game.side[0] == s ? 0 : 1); }
            game.tick();
            if (age % 5 == 0) for (int i = 0; i < 2; i++) if (game.side[i].player instanceof ServerPlayer p && ServerPlayNetworking.canSend(p, BasketControls.TYPE))
                ServerPlayNetworking.send(p, new BasketControls(game.situation(i), game.side[i].points, game.side[1 - i].points, game.clear && game.owner == i, game.side[1 - i].name()));
            if (age % 20 == 0) for (var p : level.players()) if (!PLAYING.containsKey(p.getUUID()) && !p.isSpectator() && !p.isPassenger() && p.distanceToSqr(Vec3.atCenterOf(at)) < 14 * 14 && told.add(p.getUUID()))
                note(p, "Campetto di basket: clicca su uno dei due per sfidarlo, oppure /basket.");
        }
        @Override void close() {
            for (var s : game.side) if (s.player != null) PLAYING.remove(s.player.getUUID());
            game.close(); super.close();
        }
    }
    private static final Map<Integer, Open> OPEN = new HashMap<>();
    private static final Map<UUID, Open> PLAYING = new HashMap<>();
    static Open open(int id) { return OPEN.get(id); }
    public static boolean isPlaying(ServerPlayer p) { return PLAYING.containsKey(p.getUUID()); }
    private static void note(ServerPlayer p, String text) { NapoliNotice.show(p, DailyLife.line(text)); }

    static boolean loaded(ServerLevel city, Court c) {
        for (int a = -1; a <= 1; a++) for (int s = -1; s <= 1; s++) if (!city.hasChunkAt(BlockPos.containing(c.at(a * (c.length / 2 + 2), s * (c.width / 2 + 2))))) return false;
        return true;
    }
    static Open open(ServerLevel city, Court c) { return OPEN.computeIfAbsent(c.id, k -> new Open(city, c)); }

    static int play(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city"));
        if (isPlaying(p)) { note(p, "Stai già giocando. Per smettere esci dal campetto o usa /basket esci."); return 0; }
        var c = nearest(p.blockPosition());
        var open = OPEN.get(c.id);
        if (open == null || Math.hypot(c.x - p.getX(), c.z - p.getZ()) > 24) {
            CityCompanion.pin(p, new CityCompanion.Goal("campetto", c.block(), DailyLife.line("Campetto di basket")));
            note(p, "Campetto di basket: " + DailyLife.away(p.blockPosition(), c.block()));
            return 1;
        }
        return enter(p, open) ? 1 : 0;
    }
    private static boolean enter(ServerPlayer p, Open open) {
        if (p.isPassenger() || p.isSpectator() || Carabinieri.isJailed(p) || FootballPractice.isPlaying(p) || p.distanceToSqr(open.game.hoop.ring()) > 25 * 25) return false;
        if (open.join(p)) return true;
        note(p, "Il campetto è occupato: aspetta che finiscano.");
        return false;
    }
    static int leave(ServerPlayer p) {
        var open = PLAYING.get(p.getUUID());
        if (open == null) return 0;
        open.leave(p); note(p, "Partita finita. Alla prossima!");
        return 1;
    }
    static void act(ServerPlayer p, int what) {
        if (Squads.act(p, what)) return;
        var open = PLAYING.get(p.getUUID());
        if (open == null) return;
        var g = open.game; int i = g.side[0].player == p ? 0 : 1;
        switch (what) {
            case 0 -> { if (g.owner == i) { if (!g.shoot(i) && g.clear) note(p, "Prima porta la palla fuori dall'arco."); } else g.jump(i); }
            case 1 -> g.release(i);
            case 2 -> g.steal(i);
            case 3 -> g.feint(i);
        }
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(BasketControls.TYPE, BasketControls.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(BasketControls.Act.TYPE, BasketControls.Act.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BasketControls.Act.TYPE, (a, ctx) -> act(ctx.player(), a.what()));
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("basket").executes(c -> play(c.getSource().getPlayerOrException()))
                .then(Commands.literal("esci").executes(c -> leave(c.getSource().getPlayerOrException())))));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            for (var open : OPEN.values()) if (open.people.contains(entity)) { if (!isPlaying(p)) enter(p, open); return InteractionResult.SUCCESS; }
            return InteractionResult.PASS;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { OPEN.clear(); PLAYING.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(RealNaples.LEVEL);
            if (city == null) return;
            if (server.getTickCount() % 40 == 20) {
                var wanted = new HashSet<Integer>();
                for (var c : all()) if (city.players().stream().anyMatch(p -> Math.hypot(p.getX() - c.x, p.getZ() - c.z) < 90)) wanted.add(c.id);
                OPEN.entrySet().removeIf(e -> { if (wanted.contains(e.getKey()) && e.getValue().level == city) return false; e.getValue().close(); return true; });
                for (int id : wanted) if (!OPEN.containsKey(id)) { var c = all().get(id); if (loaded(city, c)) open(city, c); }
            }
            OPEN.values().forEach(Open::tick);
        });
    }
    private BasketCourts() {}
}
