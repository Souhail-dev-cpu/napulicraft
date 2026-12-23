package dev.napuli;

import net.minecraft.commands.arguments.*;
import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The body of a player: what he eats without moving stays on him, what he does takes it off, and beyond a certain point he no longer walks: he rolls. */
public final class Physique {
    /** fat: 20 is an ordinary person, 100 a ball. At ROLL he starts rolling, under STAND he walks again */
    public static final int NORMAL = 20, ROLL = 85, STAND = 79;
    private static final AttachmentType<Float> FAT = kept("corpo_grasso"), MUSCLE = kept("corpo_muscoli"), IDLE = kept("corpo_pigrizia");
    private static final AttachmentType<Integer> BUILD = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("corpo_fisico"));
    private static final AttachmentType<Long> CHOSEN = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).copyOnDeath().buildAndRegister(Napuli.id("corpo_scelto"));
    /** what the others see, of players and of athletes: one number, sent only when it changes */
    private static final AttachmentType<Integer> LOOK = AttachmentRegistry.<Integer>builder().syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()).buildAndRegister(Napuli.id("corpo_aspetto"));
    private static final Identifier SPEED = Napuli.id("corpo_passo"), JUMP = Napuli.id("corpo_salto"), STEP = Napuli.id("corpo_gradino");
    private static final Map<UUID, Vec3> WAS = new HashMap<>();
    private static final Map<UUID, Float> EXTRA = new HashMap<>();
    static final int CHANGE_DAYS = 30;

    private static AttachmentType<Float> kept(String id) { return AttachmentRegistry.<Float>builder().persistent(Codec.FLOAT).copyOnDeath().buildAndRegister(Napuli.id(id)); }

    // ---------------------------------------------------------------- how it looks
    /** fat and muscle from 0 to 100, body 0 = not chosen */
    public record Look(int fat, int muscle, boolean rolls, int build, boolean athlete) {
        static final Look PLAIN = new Look(NORMAL, 0, false, 0, false);
        int packed() { return fat | muscle << 7 | (rolls ? 1 << 14 : 0) | build << 15 | (athlete ? 1 << 19 : 0); }
        static Look of(int v) { return new Look(v & 127, v >> 7 & 127, (v >> 14 & 1) == 1, v >> 15 & 15, (v >> 19 & 1) == 1); }
        public Build body() { return Build.of(build - 1); }
        public int kilos() { return Physique.kilos(body(), fat, muscle); }
    }
    public static Look look(Entity e) { var v = e.getAttached(LOOK); return v == null ? Look.PLAIN : Look.of(v); }
    public static boolean rolls(Entity e) { var v = e.getAttached(LOOK); return v != null && Look.of(v).rolls && !e.isPassenger() && !e.isSwimming() && !(e instanceof Player p && (p.isSleeping() || p.isSpectator() || p.getAbilities().flying)); }
    private static void show(Entity e, Look look) { if (!Objects.equals(e.getAttached(LOOK), look.packed())) e.setAttached(LOOK, look.packed()); }
    /** an athlete: height and width of his body */
    static void dress(NapoliResident npc, Build b) {
        show(npc, new Look(NORMAL, 0, false, b.ordinal() + 1, true)); var tall = npc.getAttribute(Attributes.SCALE); if (tall != null) tall.setBaseValue(b.tall);
    }

    // ---------------------------------------------------------------- numbers
    public static float fat(ServerPlayer p) { return p.getAttachedOrElse(FAT, (float) NORMAL); }
    static float muscle(ServerPlayer p) { return p.getAttachedOrElse(MUSCLE, 0f); }
    /** food since he last moved: from 0 to 100 */
    static float idle(ServerPlayer p) { return p.getAttachedOrElse(IDLE, 0f); }
    /** null = he has not said: like anybody, no gifts and no ceilings */
    static Build build(ServerPlayer p) { return Build.of(p.getAttachedOrElse(BUILD, -1)); }
    static int height(Build b) { return b == null ? 178 : b.cm; }
    static int kilos(Build b, float fat, float muscle) { return Math.round((height(b) - 100) * .74f + fat * (fat > NORMAL ? 1.05f : .7f) + muscle * .16f); }
    public static int kilos(ServerPlayer p) { return kilos(build(p), fat(p), muscle(p)); }
    static String shape(float fat) { return fat < 10 ? "Pelle e ossa" : fat < 16 ? "Asciutto" : fat < 30 ? "In forma" : fat < 42 ? "Un po' di pancetta" : fat < 58 ? "In carne" : fat < 72 ? "Grasso" : fat < ROLL ? "Molto grasso" : "Una palla: rotoli"; }

    static void set(ServerPlayer p, float fat, float muscle) {
        fat = Math.clamp(fat, 0, 100); boolean was = look(p).rolls, now = fat >= (was ? STAND : ROLL); float before = fat(p);
        p.setAttached(FAT, fat); p.setAttached(MUSCLE, Math.clamp(muscle, 0, 100)); refresh(p, now);
        if (now && !was) say(p, "Hai mangiato talmente tanto che non cammini più: rotoli! Muoviti, oppure vai in palestra, e torni in piedi.");
        else if (was && !now) say(p, "Ce l'hai fatta: sei di nuovo in piedi sulle tue gambe.");
        else for (int k = 0; k < STAGES.length; k++) if (before < STAGES[k] && fat >= STAGES[k]) say(p, LINES[k]);
    }
    private static final int[] STAGES = {32, 48, 64, 76};
    private static final String[] LINES = {"T'è asciuta 'a panzetta: mangi, ma ti muovi poco.", "Stai ingrassando. Una corsa sul lungomare non ti farebbe male.", "Sei grasso: corri più piano e ti stanchi prima. In palestra, sotto il campo, si dimagrisce in fretta.", "Ancora un paio di pizze e cominci a rotolare."};
    private static void say(ServerPlayer p, String text) { NapoliNotice.show(p, DailyLife.line(text)); }

    // ---------------------------------------------------------------- food
    /** every meal without moving in between settles more than the one before */
    static void ate(ServerPlayer p, ItemStack stack, boolean fried) {
        var food = stack.get(DataComponents.FOOD); if (food == null || food.nutrition() <= 0 || p.isCreative()) return;
        set(p, fat(p) + gain(food.nutrition(), idle(p), NapoliStreet.fullness(p), fried, build(p)), muscle(p)); p.setAttached(IDLE, Math.min(100, idle(p) + food.nutrition()));
    }
    static float gain(int nutrition, float idle, int full, boolean fried, Build b) { return Math.min(12, nutrition) * (.03f + .0021f * idle) * (1 + full / 60f) * (fried ? 1.35f : 1) * (b == null ? 1 : b.eats); }

    // ---------------------------------------------------------------- movement
    /** a second of effort: 1 is a walk, 2.5 a run */
    static void effort(ServerPlayer p, float e) {
        float fat = fat(p); p.setAttached(IDLE, Math.max(0, idle(p) - e * .16f)); float floor = 9; float less = e * .011f * Math.clamp(fat / 40, .3f, 2);
        if (p.getFoodData().getFoodLevel() <= 6) { less += .012f; floor = 3; } if (fat > floor && less > 0) set(p, Math.max(floor, fat - less), muscle(p));
    }
    /** an exercise with weights or on a machine: as much as this many seconds of effort, and the muscles it builds */
    static void exercise(ServerPlayer p, float seconds, float iron) {
        var b = build(p); for (int i = 0; i < 6; i++) effort(p, seconds / 6);
        if (iron > 0) set(p, fat(p), Math.min(b == null ? 85 : 55 + b.muscles * 32, muscle(p) + iron * (b == null ? 1 : b.muscles) * (1 - muscle(p) / 120)));
    }
    /** effort that does not show in the steps: a match, a fight */
    static void extra(ServerPlayer p, float e) { EXTRA.merge(p.getUUID(), e, Math::max); }
    private static void second(ServerPlayer p) {
        var at = p.position(); var old = WAS.put(p.getUUID(), at); float e = 0;
        if (old != null && !p.isPassenger() && !p.isSpectator() && !p.getAbilities().flying && !p.isFallFlying()) {
            double d = Math.hypot(at.x - old.x, at.z - old.z); if (d < 14) e = (float) (d / 4.3 * (p.isSwimming() || p.isInWater() ? 1.9 : d > 5.1 ? 1.75 : 1) + Math.clamp(at.y - old.y, 0, 3) * .5);
        }
        var more = EXTRA.remove(p.getUUID()); if (Squads.isPlaying(p) || BasketCourts.isPlaying(p) || NetCourts.isPlaying(p) || Dojo.isFighting(p) || FootballPractice.isPlaying(p)) e += 1.4f; if (more != null) e += more;
        if (e > .05f || p.getFoodData().getFoodLevel() <= 6) effort(p, e); else if (fat(p) > NORMAL) set(p, fat(p) - .0008f, muscle(p));
        if (muscle(p) > 0) p.setAttached(MUSCLE, Math.max(0, muscle(p) - .0011f)); refresh(p, look(p).rolls || fat(p) >= ROLL);
    }

    // ---------------------------------------------------------------- what it does to him
    private static void refresh(ServerPlayer p, boolean rolls) {
        float fat = fat(p); var b = build(p); show(p, new Look(Math.round(fat), Math.round(muscle(p)), rolls, b == null ? 0 : b.ordinal() + 1, false)); boolean free = p.isCreative() || p.isSpectator();
        double heavy = free ? 0 : Math.clamp((fat - 38) / 47., 0, 1); if (rolls) heavy = free ? 0 : .5;
        modifier(p, Attributes.MOVEMENT_SPEED, SPEED, -heavy * .26 + (b == null || free || heavy > 0 ? 0 : (b.pace - 91) * .003), true);
        modifier(p, Attributes.JUMP_STRENGTH, JUMP, -heavy * .07, true); modifier(p, Attributes.STEP_HEIGHT, STEP, rolls && !free ? .42 : 0, false);
    }
    private static void modifier(ServerPlayer p, net.minecraft.core.Holder<Attribute> what, Identifier id, double amount, boolean part) {
        var a = p.getAttribute(what); if (a == null) return; amount = Math.round(amount * 1000) / 1000.; var old = a.getModifier(id);
        if (amount == 0) { if (old != null) a.removeModifier(id); } else if (old == null || old.amount() != amount) a.addOrUpdateTransientModifier(new AttributeModifier(id, amount, part ? AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL : AttributeModifier.Operation.ADD_VALUE));
    }
    /** from 0 to 1: how much the fat weighs on whoever has to run and jump */
    static float burden(ServerPlayer p) { return Math.clamp((fat(p) - 34) / 60, 0, 1); }
    /** a football rating as this body can use it now */
    static int rating(ServerPlayer p, String what, int value) {
        var b = build(p); float load = burden(p); int v = value + (b == null ? 0 : b.gift(what)); int cap = cap(p, what); v = Math.min(v, cap);
        v += switch (what) { case "pace" -> -Math.round(load * 34); case "stamina" -> -Math.round(load * 40); case "dribbling" -> -Math.round(load * 14); case "strength" -> Math.round(muscle(p) * .07f + load * 5); default -> 0; };
        return Math.clamp(v, 1, cap);
    }
    static int cap(ServerPlayer p, String what) { var b = build(p); return b == null ? FootballRatings.MAX : b.cap(what); }
    static int cap(ServerPlayer p, TeamSport s, int skill) { var b = build(p); return b == null ? 99 : b.cap(s, skill); }
    /** the five skills with which he goes on court today */
    static List<Integer> today(ServerPlayer p, TeamSport s, List<Integer> skills) {
        float load = burden(p); var out = new ArrayList<Integer>(); int push = Math.round(muscle(p) * .06f);
        for (int i = 0; i < 5; i++) { boolean legs = s == TeamSport.BASKET ? i == 4 : i == 4 || i == 3, body = s == TeamSport.BASKET ? i == 3 : i == 0; out.add(Math.clamp(Math.min(skills.get(i), cap(p, s, i)) + (body ? push : 0) - Math.round(load * (legs ? 34 : i == 3 || i == 1 ? 16 : 6)), 5, 99)); }
        return List.copyOf(out);
    }
    /** how strong he is in a contact, from 0 to 1 */
    static float power(ServerPlayer p) { var b = build(p); return Math.clamp((b == null ? .55f : (b.strength - 70) / 30f * .8f) + muscle(p) * .003f + burden(p) * .15f, 0, 1); }

    // ---------------------------------------------------------------- the page
    private static CompanionBoard.Entry row(String a, String b, String c) { return new CompanionBoard.Entry(a, b, c); }
    static int page(ServerPlayer p) {
        var b = build(p); var e = new ArrayList<CompanionBoard.Entry>(); float fat = fat(p), idle = idle(p);
        e.add(row(kilos(p) + " kg · " + shape(fat), height(b) + " cm · grasso " + Math.round(fat) + " su 100 · rotoli da " + ROLL, ""));
        e.add(row(idle < 15 ? "Ti muovi: quello che mangi lo bruci" : idle < 50 ? "Ti muovi poco: i pasti cominciano a restare" : "Mangi e stai fermo: ogni pasto ti resta addosso", "Pigrizia " + Math.round(idle) + " su 100. Cala camminando, e più in fretta correndo, nuotando o facendo sport", ""));
        e.add(row("Muscoli " + Math.round(muscle(p)) + " su 100", "Panca, chest press e shoulder press. Se smetti, calano piano piano", "palestra vai"));
        e.add(b == null ? row("Che fisico hai?", "Scegli: decide in cosa parti avanti e fin dove puoi arrivare negli sport", "corpo scegli") : row("Fisico " + b.title.toLowerCase(Locale.ROOT), b.what, "corpo scegli"));
        if (b != null) e.add(row("Fin dove puoi arrivare", "Velocità " + b.pace + " · forza " + b.strength + " · salto " + b.jump + " · resistenza " + b.stamina + " · tecnica " + b.touch, ""));
        for (var s : TeamSport.values()) { var c = Squads.career(p, s); if (c != null) e.add(row(s.title + ": giochi da " + Squads.style(s, c), "Cresci in quello che fai: chi segna migliora il tiro, chi passa il passaggio", "squadra sport " + s.id)); }
        return CityCompanion.show(p, "corpo", "Il tuo corpo", e);
    }
    static int choose(ServerPlayer p, String then) {
        long left = left(p); if (left > 0) return no(p, "Il fisico non si cambia da un giorno all'altro: fra " + left + " giorni.");
        var e = new ArrayList<CompanionBoard.Entry>(); for (var b : Build.values()) e.add(row(b.title + " · velocità " + b.pace + ", forza " + b.strength + ", salto " + b.jump + ", resistenza " + b.stamina, b.what, "corpo fisico " + b.name().toLowerCase(Locale.ROOT) + (then.isEmpty() ? "" : " " + then)));
        return CityCompanion.show(p, "corpo/fisico", "Che fisico hai?", e);
    }
    private static int no(ServerPlayer p, String text) { say(p, text); return 0; }
    private static long left(ServerPlayer p) { var c = p.getAttached(CHOSEN); return c == null ? 0 : c + CHANGE_DAYS - NapoliBroadcast.day(p.level()); }
    static int choose(ServerPlayer p, Build b, String then) {
        if (left(p) > 0) return no(p, "Il fisico non si cambia da un giorno all'altro: fra " + left(p) + " giorni."); p.setAttached(BUILD, b.ordinal()); p.setAttached(CHOSEN, NapoliBroadcast.day(p.level())); refresh(p, look(p).rolls);
        say(p, "Fisico " + b.title.toLowerCase(Locale.ROOT) + ". " + b.what + "."); var s = then.isEmpty() ? null : TeamSport.with(then); return s == null ? page(p) : Squads.tryout(p, s, then, -1);
    }

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> { if (server.getTickCount() % 20 == 3) for (var p : server.getPlayerList().getPlayers()) if (p.isAlive()) second(p); });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> { WAS.remove(h.getPlayer().getUUID()); EXTRA.remove(h.getPlayer().getUUID()); });
        CommandRegistrationCallback.EVENT.register((d, r, env) -> {
            var root = Commands.literal("corpo").executes(c -> page(c.getSource().getPlayerOrException())).then(Commands.literal("scegli").executes(c -> choose(c.getSource().getPlayerOrException(), "")));
            var body = Commands.literal("fisico"); for (var b : Build.values()) body.then(Commands.literal(b.name().toLowerCase(Locale.ROOT)).executes(c -> choose(c.getSource().getPlayerOrException(), b, "")).then(Commands.argument("club", StringArgument.word()).executes(c -> choose(c.getSource().getPlayerOrException(), b, StringArgument.getString(c, "club"))))); root.then(body);
            root.then(Commands.literal("prova").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(Commands.argument("grasso", IntegerArgument.integer(0, 100)).executes(c -> { var p = c.getSource().getPlayerOrException(); set(p, IntegerArgument.getInteger(c, "grasso"), muscle(p)); return page(p); })
                    .then(Commands.argument("muscoli", IntegerArgument.integer(0, 100)).executes(c -> { var p = c.getSource().getPlayerOrException(); set(p, IntegerArgument.getInteger(c, "grasso"), IntegerArgument.getInteger(c, "muscoli")); return page(p); }))));
            d.register(root);
        });
    }
    private Physique() {}
}
