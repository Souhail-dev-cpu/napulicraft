package dev.napuli;

import com.google.gson.JsonParser;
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
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The volleyball and tennis courts of the real city (OpenStreetMap): net, lines, locals who play, and whoever takes the place of one of them. */
public final class NetCourts {
    enum Sport {
        PALLAVOLO("Pallavolo", "pallavolo", 3), TENNIS("Tennis", "tennis", 1);
        final String title, id; final int each;
        Sport(String title, String id, int each) { this.title = title; this.id = id; this.each = each; }
    }
    record Court(Sport sport, int id, double x, double z, double dx, double dz, double length, double width) {
        int y() { return DailyLife.ground((int) Math.floor(x), (int) Math.floor(z)).getY(); }
        NetGame.Place place() { return new NetGame.Place(new Vec3(x, y(), z), dx, dz); }
        BlockPos block() { return BlockPos.containing(x, y(), z); }
        double far(BlockPos p) { return Math.hypot(x - p.getX(), z - p.getZ()); }
    }
    private static final List<Court> ALL = new ArrayList<>();
    static synchronized List<Court> all() {
        if (ALL.isEmpty()) try (var in = new InputStreamReader(NetCourts.class.getResourceAsStream("/data/napuli/campetti.json"), StandardCharsets.UTF_8)) {
            var json = JsonParser.parseReader(in).getAsJsonObject();
            for (var sport : Sport.values()) for (var e : json.getAsJsonArray(sport.id)) {
                var a = e.getAsJsonArray(); double r = Math.toRadians(a.get(2).getAsDouble());
                ALL.add(new Court(sport, ALL.size(), a.get(0).getAsDouble(), a.get(1).getAsDouble(), Math.cos(r), Math.sin(r), a.get(3).getAsDouble(), a.get(4).getAsDouble()));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return ALL;
    }
    static Court nearest(Sport sport, BlockPos at) { return all().stream().filter(c -> c.sport == sport).min(Comparator.comparingDouble(c -> c.far(at))).orElseThrow(); }

    private static final Map<Sport, AttachmentType<Integer>> WON = new EnumMap<>(Sport.class);
    static { for (var s : Sport.values()) WON.put(s, AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id(s.id + "_vinte"))); }
    static int won(ServerPlayer p, Sport s) { return p.getAttachedOrElse(WON.get(s), 0); }
    private static final net.minecraft.resources.Identifier VIEW = Napuli.id("net_view");
    private static void view(ServerPlayer p, boolean far) {
        var a = p.getAttribute(Attributes.CAMERA_DISTANCE); if (a == null) return;
        if (far) a.addOrUpdateTransientModifier(new AttributeModifier(VIEW, 2.2, AttributeModifier.Operation.ADD_VALUE)); else a.removeModifier(VIEW);
    }

    /** the same height all over, and nothing growing in the middle: done once, the first time somebody comes near */
    static void level(ServerLevel city, Court c) {
        int y = c.y(); var place = c.place(); var p = new BlockPos.MutableBlockPos(); boolean tennis = c.sport == Sport.TENNIS;
        double a = Math.max(c.length / 2, tennis ? 0 : 10.5), b = Math.max(c.width / 2, tennis ? 0 : 6); int r = (int) Math.ceil(Math.hypot(a, b));
        var floor = tennis ? RealGround.TRACK : Blocks.GRASS_BLOCK.defaultBlockState(); // the painted floor covers the middle of the volleyball one
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            int wx = (int) Math.floor(c.x) + x, wz = (int) Math.floor(c.z) + z;
            var l = place.local(new Vec3(wx + .5, y, wz + .5)); if (Math.abs(l.x) > a || Math.abs(l.z) > b) continue;
            int ground = DailyLife.ground(wx, wz).getY(); if (Math.abs(ground - y) > 6) continue;
            if (tennis || ground != y || city.getBlockState(p.set(wx, y - 1, wz)).isAir()) if (city.getBlockState(p.set(wx, y - 1, wz)) != floor) city.setBlock(p, floor, 2 | 16);
            for (int k = y - 2; k >= Math.min(ground, y) - 2; k--) if (city.getBlockState(p.set(wx, k, wz)).isAir()) city.setBlock(p, Blocks.DIRT.defaultBlockState(), 2 | 16);
            for (int k = y; k < y + 12; k++) { var s = city.getBlockState(p.set(wx, k, wz)); if (s.isAir() || s.is(Blocks.LIGHT)) continue; if (k < ground || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(Blocks.BARRIER) || s.canBeReplaced()) city.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16); }
            // seen at night too
            if (Math.floorMod(wx, 6) == 0 && Math.floorMod(wz, 6) == 0 && city.getBlockState(p.set(wx, y + 5, wz)).isAir()) city.setBlock(p, Blocks.LIGHT.defaultBlockState(), 2 | 16);
        }
    }

    static final class Open extends NeighbourGroup {
        final Court court; final NetGame game; private final Set<UUID> told = new HashSet<>();
        private static final String[] NAMES = {"Ilaria", "Salvatore", "Chiara", "Enzo", "Martina", "Gigi", "Federica", "Mimmo", "Rosaria", "Fabio", "Anna", "Carmine"};
        private static final String[] VOLLEY = {"Trase, ce manca uno: tre tocchi e 'a palla passa 'e là.", "Vuo' jucà? A quindici, e chi perde pava 'o cafè.", "Io alzo, tu schiaccia!"},
                TENNIS = {"Na partita? Chi vence doje juoche vence.", "Haje purtato 'a racchetta? T'a mprest'io."};
        Open(ServerLevel city, Court c) {
            super(city, c.block()); court = c; level(city, c);
            float yaw = DailyLife.facing(c.dx, c.dz); boolean tennis = c.sport == Sport.TENNIS;
            put(tennis ? "rete_tennis" : "rete_volley", yaw); put(tennis ? "linee_tennis" : "campo_volley", yaw);
            game = tennis ? new TennisGame(city, c.place()) : new VolleyGame(city, c.place());
            game.finished = this::finished;
            for (var m : game.men) local(m);
            game.restart();
        }
        private void put(String id, float yaw) { var p = prop(id, court.x - at.getX() - .5, 0, court.z - at.getZ() - .5); p.setYRot(yaw); p.setViewRange(1.8f); }
        void local(NetGame.Man m) {
            int i = m.side * court.sport.each + m.slot, who = Math.floorMod(court.id * 5 + i, NAMES.length); boolean woman = who % 2 == 0;
            var w = game.place.world(m.home); var lines = court.sport == Sport.TENNIS ? TENNIS : VOLLEY;
            var npc = actor(BlockPos.containing(w), 0, NapoliResident.Role.PASSERBY, who, NAMES[who], lines[Math.floorMod(court.id + i, lines.length)]);
            npc.setRosterLook(RosterAppearance.look(0, 60 + who * 2 + (woman ? 1 : 0)));
            npc.setPos(w); m.npc = npc; m.player = null; m.motion = Vec3.ZERO; m.busy = 0; m.hitAt = -1; m.at = m.home;
        }
        boolean join(ServerPlayer p, NetGame.Man wanted) {
            boolean first = game.between();
            var m = wanted != null && wanted.player == null ? wanted : Arrays.stream(game.men).filter(k -> k.player == null).min(Comparator.comparingInt((NetGame.Man k) -> k.side == 0 ? 0 : 1).thenComparingInt(k -> -k.slot)).orElse(null);
            if (m == null || PLAYING.containsKey(p.getUUID())) return false;
            people.remove(m.npc); m.npc.discard(); m.npc = null; m.player = p; m.before = null; m.busy = 0; m.hitAt = -1;
            PLAYING.put(p.getUUID(), this); view(p, true);
            game.skill = Math.min(.95f, .25f + won(p, court.sport) * .06f);
            game.put(m, m.home);
            if (first) { game.points[0] = game.points[1] = 0; game.over = 0; game.restart(); game.server = m.side; game.live = false; game.pause = 50; game.next = -1; }
            return true;
        }
        void leave(ServerPlayer p) {
            PLAYING.remove(p.getUUID()); view(p, false);
            for (var m : game.men) if (m.player == p) { m.player = null; local(m); if (!game.live) game.pause = Math.max(game.pause, 20); }
            if (game.between()) game.skill = .5f;
        }
        /** no blocks in the net: whoever stood by it would choke in them; it pushes back instead */
        private void net() {
            double reach = court.sport == Sport.TENNIS ? 6.4 : 5.1;
            for (var p : level.players()) {
                if (p.isSpectator() || court.far(p.blockPosition()) > 9) continue;
                var l = game.place.local(p.position()); if (Math.abs(l.z) > reach || l.y > 1 || l.y < -1) continue;
                double s = Math.signum(l.x); for (var m : game.men) if (m.player == p) s = NetGame.sign(m.side);
                if (l.x * s > .38) continue;
                var back = game.place.way(new Vec3(s * Math.min(.5, .1 + .38 - l.x * s), 0, 0)); var v = p.getDeltaMovement(); p.setDeltaMovement(back.x, v.y, back.z); p.syncVelocity = true;
            }
        }
        private void finished(NetGame.Man m, boolean won) {
            if (m.player == null) return;
            if (won) m.player.setAttached(WON.get(court.sport), won(m.player, court.sport) + 1);
            note(m.player, court.sport.title + (won ? ": hai vinto! " : ": hai perso. ") + "Partite vinte: " + won(m.player, court.sport));
        }
        @Override void tick() {
            super.tick();
            for (var m : game.men) {
                if (m.player != null && (m.player.isRemoved() || !m.player.isAlive() || m.player.level() != level || m.player.isPassenger() || m.player.isSpectator() || Carabinieri.isJailed(m.player) || court.far(m.player.blockPosition()) > court.length / 2 + 12)) { var p = m.player; leave(p); note(p, "Hai lasciato il campo."); }
                else if (m.player == null && !m.npc.isAlive()) { people.remove(m.npc); local(m); }
            }
            game.tick(); net();
            if (age % 2 == 0) for (var m : game.men) if (m.player != null && ServerPlayNetworking.canSend(m.player, NetView.TYPE)) {
                String rival = court.sport == Sport.TENNIS ? game.men[1 - m.side].name() : "Loro";
                ServerPlayNetworking.send(m.player, new NetView(game.view(m), rival, game.ticks - m.saidAt < 30 ? m.said : ""));
            }
            if (court.sport == Sport.TENNIS && age % 20 == 1) {
                var worn = new int[game.men.length * 2]; for (int i = 0; i < game.men.length; i++) { worn[i * 2] = game.men[i].body().getId(); worn[i * 2 + 1] = DuelView.Gear.RACKET; }
                for (var p : level.players()) if (p.blockPosition().distSqr(at) < 100 * 100 && ServerPlayNetworking.canSend(p, DuelView.Gear.TYPE)) ServerPlayNetworking.send(p, new DuelView.Gear(worn));
            }
            if (age % 20 == 0) for (var p : level.players()) if (!PLAYING.containsKey(p.getUUID()) && !p.isSpectator() && !p.isPassenger() && court.far(p.blockPosition()) < 16 && told.add(p.getUUID()))
                note(p, "Campo di " + court.sport.title.toLowerCase(Locale.ROOT) + ": clicca su chi gioca per prenderne il posto, oppure /" + court.sport.id + ".");
        }
        @Override void close() { for (var m : game.men) if (m.player != null) { PLAYING.remove(m.player.getUUID()); view(m.player, false); } game.close(); super.close(); }
    }
    private static final Map<Integer, Open> OPEN = new HashMap<>();
    private static final Map<UUID, Open> PLAYING = new HashMap<>();
    static Open open(int id) { return OPEN.get(id); }
    public static boolean isPlaying(ServerPlayer p) { return PLAYING.containsKey(p.getUUID()); }
    private static void note(ServerPlayer p, String text) { NapoliNotice.show(p, DailyLife.line(text)); }
    static boolean loaded(ServerLevel city, Court c) {
        var place = c.place(); for (int a = -1; a <= 1; a++) for (int s = -1; s <= 1; s++) if (!city.hasChunkAt(BlockPos.containing(place.world(new Vec3(a * (c.length / 2 + 3), 0, s * (c.width / 2 + 3)))))) return false;
        return true;
    }
    static Open open(ServerLevel city, Court c) { return OPEN.computeIfAbsent(c.id, k -> new Open(city, c)); }

    static int play(ServerPlayer p, Sport sport) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city"));
        if (isPlaying(p)) { note(p, "Stai già giocando. Per smettere: /" + sport.id + " esci."); return 0; }
        var c = nearest(sport, p.blockPosition()); var open = OPEN.get(c.id);
        if (open == null || c.far(p.blockPosition()) > 30) {
            CityCompanion.pin(p, new CityCompanion.Goal(sport.title, c.block(), DailyLife.line("Campo di " + sport.title.toLowerCase(Locale.ROOT))));
            note(p, "Campo di " + sport.title.toLowerCase(Locale.ROOT) + ": " + DailyLife.away(p.blockPosition(), c.block())); return 1;
        }
        return enter(p, open, null) ? 1 : 0;
    }
    private static boolean enter(ServerPlayer p, Open open, NetGame.Man m) {
        if (p.isPassenger() || p.isSpectator() || Carabinieri.isJailed(p) || FootballPractice.isPlaying(p) || BasketCourts.isPlaying(p) || Dojo.isFighting(p)) return false;
        if (!open.join(p, m)) { note(p, "Il campo è pieno: aspetta che si liberi un posto."); return false; }
        note(p, open.court.sport == Sport.TENNIS ? "Tennis: mettiti di fianco alla palla e guarda dove vuoi tirare." : "Pallavolo a 15: vai sul cerchio quando la palla è tua.");
        return true;
    }
    static int leave(ServerPlayer p) { var o = PLAYING.get(p.getUUID()); if (o == null) return 0; o.leave(p); note(p, "Alla prossima!"); return 1; }
    static void act(ServerPlayer p, int what, int dir) { var o = PLAYING.get(p.getUUID()); if (o != null && what < 3) for (var m : o.game.men) if (m.player == p) o.game.act(m, what, dir); }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(NetView.TYPE, NetView.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(NetView.Act.TYPE, NetView.Act.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(NetView.Act.TYPE, (a, ctx) -> act(ctx.player(), a.what(), a.dir()));
        CommandRegistrationCallback.EVENT.register((d, r, e) -> {
            for (var s : Sport.values()) d.register(Commands.literal(s.id).executes(c -> play(c.getSource().getPlayerOrException(), s)).then(Commands.literal("esci").executes(c -> leave(c.getSource().getPlayerOrException()))));
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            for (var o : OPEN.values()) for (var m : o.game.men) if (m.npc != null && m.npc == entity) { if (!isPlaying(p)) enter(p, o, m); return InteractionResult.SUCCESS; }
            return InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player instanceof ServerPlayer p && isPlaying(p)) return InteractionResult.FAIL;
            for (var o : OPEN.values()) if (level == o.level) for (var m : o.game.men) if (m.npc != null && m.npc == entity) return InteractionResult.FAIL;
            return InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, level, hand, pos, face) -> player instanceof ServerPlayer p && isPlaying(p) ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { OPEN.clear(); PLAYING.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(RealNaples.LEVEL); if (city == null) return;
            if (server.getTickCount() % 40 == 10) {
                var wanted = new HashSet<Integer>();
                for (var p : city.players()) for (var c : all()) if (c.far(p.blockPosition()) < 80) wanted.add(c.id);
                OPEN.entrySet().removeIf(e -> { if (wanted.contains(e.getKey()) && e.getValue().level == city) return false; e.getValue().close(); return true; });
                for (int id : wanted) if (!OPEN.containsKey(id)) { var c = all().get(id); if (loaded(city, c)) { open(city, c); break; } }
            }
            OPEN.values().forEach(Open::tick);
        });
    }
    private NetCourts() {}
}
