package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.phys.Vec3;

/** The fighting corner of the sports centre: the ring for boxing and kickboxing, the mat for judo, who trains there and who challenges them. */
public final class Dojo {
    static final double RING = 2.95, MAT = 3.4;
    static BlockPos place() { return FootballGround.at(352, 64, 53); }
    static Vec3 ring() { return Vec3.atBottomCenterOf(FootballGround.at(352, 65, 48)); }
    static Vec3 mat() { return Vec3.atBottomCenterOf(FootballGround.at(352, 64, 57)); }

    private static final Map<Duel.Art, AttachmentType<Integer>> WON = new EnumMap<>(Duel.Art.class);
    static { for (var a : Duel.Art.values()) WON.put(a, AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("vinte_" + a.id()))); }
    static int won(ServerPlayer p, Duel.Art a) { return p.getAttachedOrElse(WON.get(a), 0); }
    /** kumite and kata count together for the belt */
    static int karate(ServerPlayer p) { return won(p, Duel.Art.KARATE) + won(p, Duel.Art.KATA); }
    private static final int[] BELT = {0, 1, 3, 6, 10, 15, 21};
    /** the belt after so many matches won: 0 white .. 6 black */
    static int belt(int won) { int b = 0; while (b < 6 && won >= BELT[b + 1]) b++; return b; }
    /** those who win meet better people */
    static float skill(int won) { return Math.min(.95f, .2f + won * .06f); }

    static final class Open extends NeighbourGroup {
        Bout ring; Duel mat; final NapoliResident coach;
        private static final String[] NAMES = {"Ciro", "Gennaro", "Pasquale", "Assunta"}, LINES = {"Boxe? Trase 'ncopp' 'o ring e famme vedé.", "Kickboxing: pugni e calci, guagliò. Vuo' pruvà?", "Judo: primma 'a presa, po' 'o squilibrio, po' vola.", "Karate: vuoto è 'a mano, no 'a capa. Kumite o kata?"};
        Open(ServerLevel city) {
            super(city, place());
            put("ring_boxe", ring()); put("sacco_boxe", Vec3.atBottomCenterOf(FootballGround.at(347, 64, 43))); put("sacco_boxe", Vec3.atBottomCenterOf(FootballGround.at(357, 64, 43)));
            put("tatami", mat());
            coach = actor(FootballGround.at(358, 64, 50), 0, NapoliResident.Role.PASSERBY, 9, "Maestro Totonno", "Boxe, kickboxing, judo o karate? Ccà se cumbatte cu 'e regole.");
            coach.setRosterLook(RosterAppearance.look(0, 58));
            spar(true); spar(false);
        }
        private void put(String id, Vec3 w) { var p = prop(id, w.x - at.getX() - .5, w.y - at.getY(), w.z - at.getZ() - .5); p.setViewRange(1.6f); }
        private NapoliResident local(int who, Vec3 w) {
            var npc = actor(BlockPos.containing(w), 0, NapoliResident.Role.PASSERBY, who, NAMES[who], LINES[who]);
            npc.setRosterLook(RosterAppearance.look(0, 40 + who * 2 + (who == 3 ? 1 : 0)));
            npc.setPos(w);
            return npc;
        }
        /** each of the four has his own body and his own way of fighting */
        private static final Build[] BODIES = {Build.QUICK, Build.POWERFUL, Build.STOCKY, Build.LANKY};
        private static final Temper[] TEMPERS = {Temper.HOTHEAD, Temper.FIERCE, Temper.COOL, Temper.WORKER};
        private static void shape(Duel.Fighter f, int who) { Physique.dress(f.npc, BODIES[who]); f.power = Math.clamp((BODIES[who].strength - 70) / 30f, 0, 1); f.press = TEMPERS[who].press * .6f; }
        private void drop(NapoliResident n) { if (n == null) return; people.remove(n); n.discard(); }
        private void clear(Duel d) { if (d != null) for (var s : d.f) { drop(s.npc); if (s.player != null) { FIGHTING.remove(s.player.getUUID()); Duel.pace(s.player, 1); } } }
        /** two locals train where nobody else fights */
        void spar(boolean up) {
            clear(up ? ring : mat);
            Duel d;
            if (up) d = ring = new Bout(level, ring(), RING, level.getRandom().nextBoolean() ? Duel.Art.BOXE : Duel.Art.KICKBOXING); else d = mat = level.getRandom().nextBoolean() ? new JudoMatch(level, mat(), MAT) : new KarateMatch(level, mat(), MAT);
            for (int i = 0; i < 2; i++) { d.f[i].npc = local((up ? 0 : 2) + i, d.corner(i)); shape(d.f[i], (up ? 0 : 2) + i); d.f[i].skill = .5f; d.place(i, d.corner(i)); }
        }
        /** the player against the local he spoke to; a second player takes the place of the local */
        boolean join(ServerPlayer p, Duel.Art art) {
            boolean up = art.ring(); Duel now = up ? ring : mat;
            var host = now.f[1].player;
            if (host != null && (now.f[0].player != null || now.art == Duel.Art.KATA || art == Duel.Art.KATA)) return false;
            clear(now);
            Duel d;
            if (up) d = ring = new Bout(level, ring(), RING, host != null ? now.art : art); else { var kind = host != null ? now.art : art; int belt = belt(karate(p)); d = mat = kind == Duel.Art.JUDO ? new JudoMatch(level, mat(), MAT) : kind == Duel.Art.KARATE ? new KarateMatch(level, mat(), MAT) : new Kata(level, mat(), MAT, Kata.Form.of(belt), 7 + belt * .25); }
            if (art == Duel.Art.KATA) { d.f[1].player = p; d.place(1, d.centre); FIGHTING.put(p.getUUID(), this); d.finished = (s, w) -> finished(d, s, w); return true; }
            if (host != null) d.f[0].player = p;
            else { int who = up ? art.ordinal() : 2 + level.getRandom().nextInt(2); d.f[0].npc = local(who, d.corner(0)); shape(d.f[0], who); d.f[0].skill = skill(won(p, d.art)); }
            d.f[1].player = host != null ? host : p;
            for (int i = 0; i < 2; i++) { if (d.f[i].player != null) d.f[i].power = Physique.power(d.f[i].player); d.place(i, d.corner(i)); if (d.f[i].player != null) FIGHTING.put(d.f[i].player.getUUID(), this); }
            d.finished = (s, w) -> finished(d, s, w);
            return true;
        }
        private void finished(Duel d, Duel.Fighter s, boolean won) {
            if (s.player == null || !won) return;
            boolean karate = d.art == Duel.Art.KARATE || d.art == Duel.Art.KATA;
            int before = karate ? karate(s.player) : won(s.player, d.art); s.player.setAttached(WON.get(d.art), won(s.player, d.art) + 1);
            if (!d.art.ring() && belt(before + 1) > belt(before)) note(s.player, "Nuova cintura: " + DuelView.BELTS.get(belt(before + 1)) + "!");
            else note(s.player, d.art.title + (d.art == Duel.Art.KATA ? ": superati " : ": vittorie ") + won(s.player, d.art));
        }
        Duel of(ServerPlayer p) { for (var d : new Duel[] {ring, mat}) for (var s : d.f) if (s.player == p) return d; return null; }
        void leave(ServerPlayer p) {
            boolean up = of(p) == ring; var d = of(p);
            FIGHTING.remove(p.getUUID()); Duel.pace(p, 1);
            if (d == null) return;
            var rest = d.f[0].player == p ? d.f[1].player : d.f[0].player;
            for (var s : d.f) if (s.player == p) s.player = null;
            if (!p.isRemoved() && p.level() == level && flat(p.position().subtract(d.centre)) < 7) p.teleportTo(level, out().x, out().y, out().z, Set.of(), 90, 0, true);
            if (rest != null && d.over == 0) { note(rest, p.getGameProfile().name() + " ha lasciato: hai vinto tu."); }
            if (rest != null) { FIGHTING.remove(rest.getUUID()); Duel.pace(rest, 1); for (var s : d.f) if (s.player == rest) s.player = null; rest.teleportTo(level, out().x, out().y, out().z, Set.of(), 90, 0, true); }
            spar(up);
        }
        @Override void tick() {
            super.tick();
            for (var d : new Duel[] {ring, mat}) {
                boolean gone = false;
                for (var s : d.f) if (s.player != null && (s.player.isRemoved() || !s.player.isAlive() || s.player.level() != level || flat(s.player.position().subtract(d.centre)) > 9)) { leave(s.player); gone = true; break; }
                if (gone) continue;
                d.tick();
                for (int i = 0; i < 2; i++) if (d.f[i].player != null) {
                    d.f[i].player.resetFallDistance();
                    if (age % 2 == 0 && ServerPlayNetworking.canSend(d.f[i].player, DuelView.TYPE)) ServerPlayNetworking.send(d.f[i].player, new DuelView(d.view(i), d.f[1 - i].name(), d.ticks - d.f[i].saidAt < 34 ? d.f[i].said : ""));
                }
                if (d.over > 160) { var p = d.f[1].player != null ? d.f[1].player : d.f[0].player; if (p != null) leave(p); else spar(d == ring); }
            }
            if (age % 20 == 1) dress();
        }
        private void dress() {
            var worn = new ArrayList<Integer>();
            for (int i = 0; i < 2; i++) { var s = ring.f[i]; if (s.body() != null) { worn.add(s.body().getId()); worn.add(i == 0 ? DuelView.Gear.BLUE : DuelView.Gear.RED); } }
            for (int i = 0; i < 2; i++) { var s = mat.f[i]; if (s.body() != null) { worn.add(s.body().getId()); worn.add(mat.art == Duel.Art.KARATE ? i == 0 ? DuelView.Gear.AO : DuelView.Gear.AKA : mat.art == Duel.Art.KATA ? DuelView.Gear.WHITE_GI + belt(s.player == null ? 21 : karate(s.player)) : i == 0 ? DuelView.Gear.BLUE_GI : DuelView.Gear.WHITE_GI + (s.player != null ? belt(won(s.player, Duel.Art.JUDO)) : 6)); } }
            var gear = new DuelView.Gear(worn.stream().mapToInt(i -> i).toArray());
            for (var p : level.players()) if (p.blockPosition().distSqr(at) < 90 * 90 && ServerPlayNetworking.canSend(p, DuelView.Gear.TYPE)) ServerPlayNetworking.send(p, gear);
        }
        @Override void close() { for (var d : new Duel[] {ring, mat}) for (var s : d.f) if (s.player != null) { FIGHTING.remove(s.player.getUUID()); Duel.pace(s.player, 1); } super.close(); }
    }
    private static double flat(Vec3 v) { return v.horizontalDistance(); }
    static Vec3 out() { return Vec3.atBottomCenterOf(FootballGround.at(358, 64, 53)); }
    private static Open open;
    private static final Map<UUID, Open> FIGHTING = new HashMap<>();
    public static boolean isFighting(ServerPlayer p) { return FIGHTING.containsKey(p.getUUID()); }
    static Open open() { return open; }
    static Open open(ServerLevel city) { if (open == null) { if (SportsCentre.old(city)) SportsCentre.renew(city); open = new Open(city); } return open; }
    private static void note(ServerPlayer p, String text) { NapoliNotice.show(p, DailyLife.line(text)); }

    static int play(ServerPlayer p, Duel.Art art) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city"));
        if (isFighting(p)) { note(p, "Stai già combattendo. Per smettere: /" + art.id() + " esci."); return 0; }
        if (open == null || p.blockPosition().distSqr(place()) > 24 * 24) {
            CityCompanion.pin(p, new CityCompanion.Goal(art.title, place(), DailyLife.line(art.title + " · centro sportivo")));
            note(p, art.title + " al centro sportivo: " + DailyLife.away(p.blockPosition(), place()));
            return 1;
        }
        return enter(p, art) ? 1 : 0;
    }
    private static boolean enter(ServerPlayer p, Duel.Art art) {
        if (p.isSpectator() || !p.isAlive() || Carabinieri.isJailed(p) || FootballPractice.isPlaying(p) || BasketCourts.isPlaying(p) || isFighting(p)) return false;
        if (!open.join(p, art)) { note(p, "Stanno combattendo: aspetta il tuo turno."); return false; }
        note(p, art == Duel.Art.JUDO ? "Judo: prima la presa, poi tira a tempo, poi proietta."
                : art == Duel.Art.KARATE ? "Karate: pugno 1, calcio al corpo 2, calcio alla testa 3. A +8 finisce."
                : art == Duel.Art.KATA ? "Kata: la tecnica scritta, quando il segno è al centro."
                : art.title + ": i colpi uno dopo l'altro fanno le combo.");
        return true;
    }
    static void ask(ServerPlayer p) { if (ServerPlayNetworking.canSend(p, DuelView.Menu.TYPE)) ServerPlayNetworking.send(p, new DuelView.Menu(new int[] {won(p, Duel.Art.BOXE), won(p, Duel.Art.KICKBOXING), won(p, Duel.Art.JUDO), won(p, Duel.Art.KARATE), won(p, Duel.Art.KATA)}, belt(won(p, Duel.Art.JUDO)), belt(karate(p)))); }
    static int leave(ServerPlayer p) { var o = FIGHTING.get(p.getUUID()); if (o == null) return 0; o.leave(p); note(p, "Alla prossima!"); return 1; }
    static void act(ServerPlayer p, int what, int dir) {
        var o = FIGHTING.get(p.getUUID()); var d = o == null ? null : o.of(p);
        if (d != null && what <= Duel.DODGE && dir <= Duel.RIGHT) d.act(d.f[0].player == p ? 0 : 1, what, dir);
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(DuelView.TYPE, DuelView.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DuelView.Gear.TYPE, DuelView.Gear.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DuelView.Menu.TYPE, DuelView.Menu.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DuelView.Act.TYPE, DuelView.Act.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DuelView.Act.TYPE, (a, ctx) -> act(ctx.player(), a.what(), a.dir()));
        CommandRegistrationCallback.EVENT.register((d, r, e) -> {
            for (var art : Duel.Art.values()) d.register(Commands.literal(art.id()).executes(c -> play(c.getSource().getPlayerOrException(), art))
                    .then(Commands.literal("esci").executes(c -> leave(c.getSource().getPlayerOrException()))));
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer p) || open == null || !(entity instanceof NapoliResident n) || !open.people.contains(n)) return InteractionResult.PASS;
            if (n == open.coach) { if (!isFighting(p)) ask(p); return InteractionResult.SUCCESS; }
            if (!isFighting(p)) enter(p, open.mat.f[0].npc == n || open.mat.f[1].npc == n ? open.mat.art : n.getName().getString().equals("Ciro") ? Duel.Art.BOXE : Duel.Art.KICKBOXING);
            return InteractionResult.SUCCESS;
        });
        // the blows of a match are not an assault
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> player instanceof ServerPlayer p && isFighting(p) || open != null && entity instanceof NapoliResident n && open.people.contains(n) ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { open = null; FIGHTING.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(RealNaples.LEVEL);
            if (city == null) return;
            if (server.getTickCount() % 40 == 30) {
                var c = place();
                boolean near = city.players().stream().anyMatch(p -> Math.hypot(p.getX() - c.getX(), p.getZ() - c.getZ()) < 80);
                if (!near && open != null) { open.close(); open = null; }
                if (near && open == null && city.hasChunkAt(c.offset(-14, 0, -16)) && city.hasChunkAt(c.offset(14, 0, 16)) && city.hasChunkAt(c.offset(110, 0, -50))) open(city);
            }
            if (open != null) open.tick();
        });
    }
    private Dojo() {}
}
