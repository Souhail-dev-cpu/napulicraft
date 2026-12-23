package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

/** Going out together, the ring from the goldsmiths' quarter, and what marriage is like on an ordinary Tuesday. The wedding itself is in Nozze. */
public final class Amore {
    static final int DATING = 0, PROMISED = 1, BOOKED = 2, MARRIED = 3, LEFT = 4, RING = 450, FLOWERS = 15;
    /** day: of the wedding, booked or celebrated; dinner, kiss, chat: the last day it happened */
    record Love(String role, int stage, int dates, long lastDate, int mood, long day, int size, int church, long dinner, long chat, long seen) {
        static final Codec<Love> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("role").forGetter(Love::role), Codec.INT.fieldOf("stage").forGetter(Love::stage), Codec.INT.fieldOf("dates").forGetter(Love::dates), Codec.LONG.fieldOf("last").forGetter(Love::lastDate), Codec.INT.fieldOf("mood").forGetter(Love::mood),
                Codec.LONG.fieldOf("day").forGetter(Love::day), Codec.INT.fieldOf("size").forGetter(Love::size), Codec.INT.fieldOf("church").forGetter(Love::church), Codec.LONG.fieldOf("dinner").forGetter(Love::dinner), Codec.LONG.fieldOf("chat").forGetter(Love::chat), Codec.LONG.fieldOf("seen").forGetter(Love::seen)).apply(i, Love::new));
        Love stage(int s) { return new Love(role, s, dates, lastDate, mood, day, size, church, dinner, chat, seen); }
        Love mood(int by) { return new Love(role, stage, dates, lastDate, Math.clamp(mood + by, 0, 100), day, size, church, dinner, chat, seen); }
        Love out(long today, boolean counts) { return new Love(role, stage, dates + (counts ? 1 : 0), today, mood, day, size, church, dinner, chat, seen); }
        Love book(long on, int how, int where) { return new Love(role, BOOKED, dates, lastDate, mood, on, how, where, dinner, chat, seen); }
        Love ate(long today) { return new Love(role, stage, dates, lastDate, mood, day, size, church, today, chat, seen); }
        Love spoke(long today) { return new Love(role, stage, dates, lastDate, mood, day, size, church, dinner, today, seen); }
        Love saw(long today) { return new Love(role, stage, dates, lastDate, mood, day, size, church, dinner, chat, today); }
        NapoliResident.Role who() { return NapoliResident.Role.valueOf(role.toUpperCase(Locale.ROOT)); }
        String name() { return who().displayName().getString().split(",")[0].split(" ·")[0]; }
        boolean married() { return stage == MARRIED || stage == LEFT; }
    }
    private static final AttachmentType<Love> LOVE = AttachmentRegistry.<Love>builder().persistent(Love.CODEC).copyOnDeath().buildAndRegister(Napuli.id("amore"));
    /** she wears the white dress */
    public static final AttachmentType<Boolean> WHITE = AttachmentRegistry.<Boolean>builder().syncWith(ByteBufCodecs.BOOL.cast(), AttachmentSyncPredicate.all()).buildAndRegister(Napuli.id("vestito_bianco"));
    /** what the player wears that day: 1 the dark suit, 2 the white dress */
    public static final AttachmentType<Integer> SUIT = AttachmentRegistry.<Integer>builder().syncWith(ByteBufCodecs.VAR_INT.cast(), AttachmentSyncPredicate.all()).buildAndRegister(Napuli.id("abito_nozze"));
    static Item ANELLO, BOUQUET;

    static long today(ServerPlayer p) { return NapoliBroadcast.day(p.level()); }
    static Love of(ServerPlayer p) {
        var l = p.getAttached(LOVE); if (l != null && l.stage > DATING) return l; var r = NapoliDialogue.beloved(p); if (r == null) { if (l != null) p.removeAttached(LOVE); return null; }
        if (l == null || !l.role.equals(r.id())) set(p, l = new Love(r.id(), DATING, 0, -1, 70, -1, 0, 0, -1, -1, today(p))); return l;
    }
    static void set(ServerPlayer p, Love l) { if (l == null) p.removeAttached(LOVE); else p.setAttached(LOVE, l); }
    static void heart(ServerLevel l, Vec3 at, int n) { l.sendParticles(ParticleTypes.HEART, at.x, at.y + 1.9, at.z, n, .4, .3, .4, 0); }
    private static boolean pay(ServerPlayer p, int euro, String what) { if (NapoliStreet.cash(p) < euro) { CityCompanion.fail(p, DailyLife.line("Ti servono " + euro + " €.")); return false; } NapoliStreet.credit(p, -euro, "wedding", what); return true; }
    static boolean pays(ServerPlayer p, int euro, String what) { return pay(p, euro, what); }
    static ItemStack held(ServerPlayer p, Item item) { for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(item)) return p.getInventory().getItem(i); return ItemStack.EMPTY; }

    // ---------------------------------------------------------------- the four places where one takes somebody
    record Place(String id, String name, String line, double x, double z, float yaw) { Vec3 at() { return CityScenes.on(x, z); } }
    static final List<Place> PLACES = List.of(new Place("lungomare", "Lungomare di via Caracciolo", "Il sole che scende dietro Posillipo", -1440.5, 419.5, 0), new Place("mergellina", "Gli chalet di Mergellina", "Un gelato e le barche che tornano", -2334.5, 915.5, -90),
            new Place("sanmartino", "Belvedere di San Martino", "Tutta Napoli sotto ai piedi", -555.5, -748.5, -90), new Place("virgiliano", "Parco Virgiliano", "Capri, Procida, Ischia e Nisida", -5822.5, 4161.5, 60));
    private record Talk(String ask, String good, String bad, String worse) {}
    private static final Talk[] TALKS = {
        new Talk("Se vincessi alla lotteria, che faresti?", "Me piglio 'na casa cu 'a vista e 'nce cucini tu", "Me ne vaco luntano, a sulo", "Pago 'e multe"),
        new Talk("Mia madre vuole conoscerti. Domenica, a pranzo.", "Vengo diuno d' 'o sabato", "Domenica sta 'o Napoli", "E chi è, 'a commissaria?"),
        new Talk("Il ragù quanto deve cuocere?", "Sei ore, e adda pippià", "Mezz'ora, sto 'e pressa", "Esiste chello pronto"),
        new Talk("Secondo te sono gelosa?", "Quanto basta p' 'o core", "Sì, assaie, fai paura", "Gelosa 'e che?"),
        new Talk("Che ti piace di più di Napoli?", "'A gente, e stasera tu", "'O parcheggio in doppia fila", "'A strada pe' me ne ì"),
        new Talk("Ti ricordi che giorno ci siamo conosciuti?", "Comme fosse aiere: chiuveva e tu ridive", "Era nu lunnerì... o no?", "Pecché, ce simmo canusciute?"),
        new Talk("Meglio il caffè a casa o al bar?", "A casa, si 'o faje tu", "Chello d' 'a machinetta 'e l'ufficio", "Io piglio 'o tè"),
        new Talk("Quanti figli vorresti?", "Quante ce ne stanno int' a 'na foto a Natale", "Ne parlammo n'atu juorno", "E chi 'e mantene?"),
        new Talk("E se piove il giorno del matrimonio?", "Sposa bagnata, sposa fortunata", "'O rimandammo a ll'anno che vene", "M'astipo 'o vestito")};
    static final class Meeting extends NeighbourGroup {
        final ServerPlayer p; final Place place; final NapoliResident who; final Vec3 at; int things, talk = -1, talks, alone; boolean flowers, treat, photo, kiss, near;
        Meeting(ServerPlayer p, Place place, Love l) { super(p.level(), BlockPos.containing(place.at())); this.p = p; this.place = place; at = place.at(); who = actor(BlockPos.containing(at), place.yaw, l.who(), 0, l.name(), "Finalmente! Ti aspettavo."); who.setPos(at.x, at.y, at.z); who.talk = q -> { if (q == p) menu(p); else NpcSpeech.say(q, who, Component.literal("Sto aspettanno a uno.")); }; }
        @Override void tick() {
            super.tick(); double d = p.position().distanceTo(at); if (!near && d < 7) { near = true; who.animate(CityGestures.Gesture.WAVE, 50); NpcSpeech.say(p, who, Component.literal(NapoliBroadcast.time(level) > 12500 ? "Eccoti! Guarda che cielo stasera." : "Eccoti! Me pensavo ca nun venive cchiù.")); }
            if (d < 9) { double a = CityScenes.yaw(p.getX() - at.x, p.getZ() - at.z); who.setYHeadRot((float) a); if (d < 4) { who.setYRot((float) a); who.setYBodyRot((float) a); } } alone = d > 40 && near ? alone + 1 : 0; if (alone > 300) finish(p, false);
        }
    }
    private static final Map<UUID, Meeting> OUT = new HashMap<>();
    static Meeting meeting(ServerPlayer p) { return OUT.get(p.getUUID()); }

    static int invite(ServerPlayer p, String where) {
        var l = of(p); if (l == null) return page(p); if (l.lastDate == today(p) && l.stage != LEFT) return CityCompanion.fail(p, DailyLife.line("Oggi siete già usciti: domani è un altro giorno."));
        long t = NapoliBroadcast.time(p.level()); if (t > 18500) return CityCompanion.fail(p, DailyLife.line(l.name() + " a quest'ora dorme. Chiamala dopo le sei."));
        var place = PLACES.stream().filter(x -> x.id.equals(where)).findFirst().orElse(null); if (place == null) return 0; end(p); CityCompanion.pin(p, new CityCompanion.Goal("amore", BlockPos.containing(place.at()), Component.literal(l.name() + " · " + place.name)));
        OUT.put(p.getUUID(), new Meeting(p, place, l)); NapoliNotice.show(p, DailyLife.line(l.stage == LEFT ? l.name() + ": «Vengo a sentì che me vuo' dicere. E basta.»" : l.name() + ": «Ci vediamo a " + place.name + ". Nun fà tarde!»")); return 1;
    }
    private static void end(ServerPlayer p) { var m = OUT.remove(p.getUUID()); if (m != null) m.close(); CityCompanion.unpin(p, "amore"); }
    static void finish(ServerPlayer p, boolean goodbye) {
        var m = OUT.get(p.getUUID()); var l = of(p); if (m == null || l == null) return; boolean good = m.things >= 3; if (goodbye) { NpcSpeech.say(p, m.who, Component.literal(good ? "È stata 'na serata bella assaie. Accompagname cu ll'uocchie." : "Già te ne vaje? Vabbuò...")); if (good) heart(p.level(), m.at, 5); }
        set(p, l.out(today(p), good && l.stage == DATING).mood(good ? 14 : -4)); if (l.stage == DATING) NapoliDialogue.warm(p, l.who(), good ? 5 : -5, good ? 5 : 0); var g = OUT.remove(p.getUUID()); CityCompanion.unpin(p, "amore"); LEAVING.put(g, 60);
        if (l.stage == DATING) NapoliNotice.show(p, DailyLife.line(good ? "Appuntamento riuscito: siete a " + (l.dates + 1) + (l.dates + 1 >= 3 ? ". Si può pensare all'anello." : ".") : "Appuntamento corto: non conta. Parlatevi, fate qualcosa insieme."));
    }
    /** groups that stay a moment longer, for the goodbye */
    private static final Map<NeighbourGroup, Integer> LEAVING = new HashMap<>();

    private static CompanionBoard.Entry row(String a, String b, String c) { return new CompanionBoard.Entry(a, b, c); }
    static int menu(ServerPlayer p) {
        var m = meeting(p); var l = of(p); if (m == null || l == null) return page(p); if (m.at.distanceTo(p.position()) > 9) return CityCompanion.fail(p, DailyLife.line("Avvicinati."));
        var bond = NapoliDialogue.bond(p, l.who()); var rows = new ArrayList<CompanionBoard.Entry>();
        if (l.stage == LEFT) { rows.add(row("Chiedi scusa coi fiori", held(p, BOUQUET).isEmpty() ? "Senza un mazzo di fiori manco comincia" : "E stavolta sul serio", held(p, BOUQUET).isEmpty() ? "" : "amore scusa")); rows.add(row("Lascia perdere", "Per oggi", "amore saluta")); return CityCompanion.show(p, "amore", l.name() + " · di umore nero", rows); }
        if (m.talk >= 0) {
            var t = TALKS[m.talk]; var answers = new ArrayList<>(List.of(t.good, t.bad, t.worse)); Collections.shuffle(answers, new Random(m.talk * 31L + today(p))); for (var a : answers) rows.add(row(a, "Rispondi", "amore dico" + (a.equals(t.good) ? 0 : a.equals(t.bad) ? 1 : 2))); return CityCompanion.show(p, "amore_parla", "«" + t.ask + "»", rows);
        }
        rows.add(row("Parlate", m.talks < 3 ? "Ti fa una domanda: rispondi col cuore" : "Vi siete detti tutto, per stasera", m.talks < 3 ? "amore parla" : ""));
        if (!m.flowers) rows.add(row("Regala i fiori", held(p, BOUQUET).isEmpty() ? "Il fioraio li fa a " + FLOWERS + " €" : "Hai il mazzo dietro la schiena", held(p, BOUQUET).isEmpty() ? "" : "amore fiori"));
        if (!m.treat) rows.add(row(m.place.id.equals("mergellina") ? "Due gelati · 6 €" : m.place.id.equals("lungomare") ? "Due taralli e una birra · 6 €" : "Due caffè dal chiosco · 3 €", "Si offre, è la regola", "amore offri")); if (!m.photo) rows.add(row("Una foto insieme", "Col panorama alle spalle", "amore foto"));
        if (!m.kiss) rows.add(row("Un bacio", bond.interest() >= 60 || l.stage > DATING ? "È il momento" : "Forse è presto", "amore bacio"));
        if (l.stage == DATING && !held(p, ANELLO).isEmpty()) rows.add(row("Mettiti in ginocchio", l.dates < 3 ? "Siete usciti insieme " + l.dates + " volte: troppo presto?" : "Hai l'anello in tasca", "amore proposta")); rows.add(row("Saluta", m.things >= 3 ? "È andata bene" : "Se fate meno di tre cose non è un appuntamento", "amore saluta"));
        return CityCompanion.show(p, "amore", l.name() + " · " + m.place.name, rows);
    }
    private static void did(Meeting m, ServerPlayer p, Love l, int interest, int passion, String say, CityGestures.Gesture g) { m.things++; NapoliDialogue.warm(p, l.who(), interest, passion); NpcSpeech.say(p, m.who, Component.literal(say)); m.who.animate(g, 50); if (interest > 5) heart(p.level(), m.at, 2); }
    static int act(ServerPlayer p, String what) {
        var m = meeting(p); var l = of(p); if (l == null) return page(p); if (m == null) return page(p); if (m.at.distanceTo(p.position()) > 9) return CityCompanion.fail(p, DailyLife.line("Avvicinati.")); var city = p.level();
        switch (what) {
            case "parla" -> { if (m.talks >= 3) return menu(p); int t; do t = city.getRandom().nextInt(TALKS.length); while (t == m.talks); m.talk = t; NpcSpeech.say(p, m.who, Component.literal(TALKS[t].ask)); return menu(p); }
            case "dico0", "dico1", "dico2" -> { if (m.talk < 0) return menu(p); m.talk = -1; m.talks++; int k = what.charAt(4) - '0'; if (k == 0) did(m, p, l, 8, 5, "Ah... e chesta me l'aggi' 'a scrivere.", CityGestures.Gesture.HAPPY); else did(m, p, l, k == 1 ? -1 : -4, 0, k == 1 ? "Eh. Capito, và." : "Ma tu 'o faje apposta?", CityGestures.Gesture.SAD); return menu(p); }
            case "fiori" -> { var f = held(p, BOUQUET); if (f.isEmpty() || m.flowers) return menu(p); f.shrink(1); m.flowers = true; m.who.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(BOUQUET)); city.playSound(null, m.at.x, m.at.y, m.at.z, SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("block.grass.place")), SoundSource.NEUTRAL, 1, 1.2f); did(m, p, l, 10, 8, "Pe' mme? Uh, addurano 'e primmavera!", CityGestures.Gesture.HAPPY); return menu(p); }
            case "offri" -> { boolean sweet = m.place.id.equals("mergellina") || m.place.id.equals("lungomare"); if (m.treat || !pay(p, sweet ? 6 : 3, m.place.name)) return 0; m.treat = true; if (sweet) p.getFoodData().eat(3, .3f); else p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SPEED, 20 * 60, 0)); city.playSound(null, p.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, .4f, 1.4f); did(m, p, l, 6, 3, sweet ? "'O tuojo è cchiù buono: famme assaggià." : "Zucchero? No, ce sî tu.", CityGestures.Gesture.EAT); return menu(p); }
            case "foto" -> { if (m.photo) return menu(p); m.photo = true; city.playSound(null, p.blockPosition(), SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.PLAYERS, .8f, 1.7f); city.sendParticles(ParticleTypes.FIREWORK, m.at.x, m.at.y + 1.7, m.at.z, 6, .3, .2, .3, .02); did(m, p, l, 5, 3, "Aspè, n'ata: aggio chiuso ll'uocchie.", CityGestures.Gesture.SHOW_PHONE); return menu(p); }
            case "bacio" -> { if (m.kiss) return menu(p); m.kiss = true; if (NapoliDialogue.bond(p, l.who()).interest() < 60 && l.stage == DATING) { did(m, p, l, -3, 0, "Ué! E ched è tutta 'sta pressa?", CityGestures.Gesture.SAD); return menu(p); } heart(city, m.at, 9); city.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 1.3f); did(m, p, l, 4, 14, "...", CityGestures.Gesture.HAPPY); return menu(p); }
            case "proposta" -> { return propose(p, m, l); }
            case "scusa" -> { var f = held(p, BOUQUET); if (l.stage != LEFT || f.isEmpty()) return 0; f.shrink(1); set(p, l.stage(MARRIED).mood(45 - l.mood).out(today(p), false)); heart(city, m.at, 6); NpcSpeech.say(p, m.who, Component.literal("Va bene. Torno a casa. Ma 'o sapone 'nterra nun 'o voglio vedé maje cchiù.")); LEAVING.put(OUT.remove(p.getUUID()), 70); CityCompanion.unpin(p, "amore"); return 1; }
            case "saluta" -> { finish(p, true); return 1; }
            default -> { return menu(p); }
        }
    }
    static boolean ready(Love l, int interest) { return l.dates >= 3 && interest >= 80; }
    private static int propose(ServerPlayer p, Meeting m, Love l) {
        var ring = held(p, ANELLO); if (ring.isEmpty() || l.stage != DATING) return 0; int interest = NapoliDialogue.bond(p, l.who()).interest(); var city = p.level(); p.setShiftKeyDown(true);
        if (!ready(l, interest)) { NpcSpeech.say(p, m.who, Component.literal(l.dates < 3 ? "Aízate! È bello, ma ce canuscimmo 'a ajere. Portame fora n'atu ppoco." : "Io te voglio bene... ma nun songo ancora sicura.")); NapoliDialogue.warm(p, l.who(), -3, 0); m.who.animate(CityGestures.Gesture.SAD, 60); NapoliNotice.show(p, DailyLife.line("L'anello resta a te. Servono 3 appuntamenti riusciti (" + l.dates + ") e 80 di intesa (" + interest + ").")); return 0; }
        ring.shrink(1); set(p, l.stage(PROMISED).out(today(p), true).mood(30)); m.who.animate(CityGestures.Gesture.HAPPY, 100); heart(city, m.at, 24); city.sendParticles(ParticleTypes.FIREWORK, m.at.x, m.at.y + 2, m.at.z, 30, .6, .6, .6, .08); city.playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, .8f, 1.2f);
        NpcSpeech.say(p, m.who, Component.literal("SÌ! Sì sì sì! Mo' chi 'o dice a mammà?!")); Nozze.title(p, "Ha detto sì!", "Promessi sposi"); Music.play(p, Music.Situation.AMORE); CityPress.report(city, "Cronaca rosa", p.blockPosition(), p.getName().getString() + " in ginocchio a " + m.place.name + ": " + l.name() + " ha detto sì"); LEAVING.put(OUT.remove(p.getUUID()), 160); CityCompanion.unpin(p, "amore");
        NapoliNotice.show(p, DailyLife.line("Adesso si sceglie la chiesa e la data: /amore.")); return 1;
    }

    // ---------------------------------------------------------------- the page
    static int page(ServerPlayer p) {
        var l = of(p); var rows = new ArrayList<CompanionBoard.Entry>(); String title = "Amore";
        if (l == null) {
            rows.add(row("Nel cuore, per ora, nessuno", "Parla con Teresa, Lucia, Carmela, Giusy o Sofia: quando l'intesa c'è, te lo dicono loro", "")); for (var r : NapoliResident.Role.values()) if (r.social()) { var b = NapoliDialogue.bond(p, r); if (b.points() > 0) rows.add(row(r.displayName().getString(), "Intesa " + b.interest() + " su 65 · passione " + b.passion() + " su 25", "")); }
        } else if (l.stage <= BOOKED) {
            var b = NapoliDialogue.bond(p, l.who()); title = l.name() + (l.stage == DATING ? " · state insieme" : " · promessi sposi"); if (Nozze.ceremony(p) != null) rows.add(row("La cerimonia", "Don Mario ti aspetta sotto l'arco", "nozze prete"));
            if (l.stage == DATING) rows.add(row("Intesa " + b.interest() + " · appuntamenti " + l.dates, l.dates < 3 ? "Per l'anello: 3 appuntamenti riusciti e 80 di intesa" : held(p, ANELLO).isEmpty() ? "L'anello si compra al Borgo degli Orefici" : "Hai l'anello: aspetta il momento giusto e inginocchiati", ""));
            if (l.stage == PROMISED) rows.add(row("Scegliete chiesa e data", "La semplice " + Nozze.PRICE[0] + " €, alla napoletana " + Nozze.PRICE[1] + " €", "nozze")); if (l.stage == BOOKED) { rows.add(row("Nozze il " + Hud.date(l.day) + " alle 11", Nozze.CHURCHES.get(l.church).name() + (l.size == 1 ? " · poi il ricevimento sul mare" : " · rinfresco sul sagrato"), "nozze dove")); rows.add(row("Cosa ti metti", p.getAttachedOrElse(SUIT, 0) == 0 ? "Abito scuro o vestito bianco: te lo tengono in sartoria" : "Vestito e pronto", "nozze vestito")); }
            outings(p, l, rows); if (l.stage == DATING) { rows.add(row("Borgo degli Orefici", "Don Vicienzo, argentiere e orafo · anello da " + RING + " €", "amore orefice")); } rows.add(row("Lasciatevi", l.stage == DATING ? "Senza rancore, o quasi" : "Si perde la caparra e pure la faccia", "amore lascia"));
        } else {
            title = l.name() + (l.stage == LEFT ? " · è tornata da mammà" : " · sposati dal " + Hud.date(l.day)); rows.add(row(l.stage == LEFT ? "La casa è vuota" : "Umore " + l.mood + " su 100", l.stage == LEFT ? "Dalle appuntamento da qualche parte e portale i fiori" : l.mood < 25 ? "Sta 'nguttata: ceni a casa, le parli, la porti fuori" : "Cenate insieme, parlatevi, uscite ogni tanto", ""));
            if (Nozze.party(p) != null || Nozze.partyToday(p)) rows.add(row("Il ricevimento", "La macchina degli sposi ti porta a Villa sul Mare", "nozze ricevimento")); outings(p, l, rows); rows.add(row("Separatevi", "Avvocato e carte bollate: 300 €", "amore separa"));
        }
        return CityCompanion.show(p, "amore_pagina", title, rows);
    }
    private static void outings(ServerPlayer p, Love l, List<CompanionBoard.Entry> rows) { var m = meeting(p); if (m != null) { rows.add(row(l.name() + " ti aspetta", m.place.name + " · " + DailyLife.away(p.blockPosition(), BlockPos.containing(m.at)), "amore qui")); return; } boolean done = l.lastDate == today(p) && l.stage != LEFT; for (var x : PLACES) rows.add(row("Uscite: " + x.name, done ? "Domani: oggi siete già usciti" : x.line + " · " + DailyLife.away(p.blockPosition(), BlockPos.containing(x.at())), done ? "" : "amore esci_" + x.id)); }
    private static int leave(ServerPlayer p, boolean sure) {
        var l = of(p); if (l == null) return 0; if (!sure) return CityCompanion.show(p, "amore_lascia", "Sei sicuro?", List.of(row("Sì, è finita", l.married() ? "300 € di avvocato" : "Non si torna indietro facilmente", l.married() ? "amore separa_sicuro" : "amore lascia_sicuro"), row("No, scherzavo", "Meno male", "amore")));
        if (l.married() && !pay(p, 300, "Avvocato divorzista")) return 0; end(p); Nozze.cancel(p); Coniuge.gone(p); NapoliDialogue.cold(p, l.who()); set(p, null); p.removeAttached(SUIT); NapoliNotice.show(p, DailyLife.line(l.married() ? "Le carte sono firmate. Fatti un caffè." : l.name() + " ti ha ridato pure le chiavi.")); return 1;
    }
    /** compliments to somebody else are heard, in Naples, within the hour */
    static void jealous(ServerPlayer p, NapoliResident.Role to) { var l = p.getAttached(LOVE); if (l == null || l.stage < PROMISED || l.role.equals(to.id())) return; set(p, l.mood(-15)); NapoliNotice.show(p, DailyLife.line("Le voci corrono: " + l.name() + " ha saputo di " + to.displayName().getString() + ". Umore -15.")); }

    // ---------------------------------------------------------------- the goldsmith and the florist
    static final double[] GOLD = {663.5, -918.5}; private static final float GOLD_YAW = 45;
    static final class Goldsmith extends NeighbourGroup {
        Goldsmith(ServerLevel city) { super(city, BlockPos.containing(CityScenes.on(GOLD[0], GOLD[1]))); var c = CityScenes.on(GOLD[0], GOLD[1]); CityScenes.prop(this, "banco_orafo", c, GOLD_YAW); var f = Vec3.directionFromRotation(0, GOLD_YAW); var b = CityScenes.on(c.x - f.x * .95, c.z - f.z * .95); var n = CityScenes.person(this, b, GOLD_YAW, 402, "Don Vicienzo, orafo", "Taliàte ccà: oro vero, no 'e chille d' 'a stazione."); n.talk = Amore::gold; }
    }
    static int gold(ServerPlayer p) {
        var l = of(p); var rows = new ArrayList<CompanionBoard.Entry>(); boolean has = !held(p, ANELLO).isEmpty(); rows.add(row(has ? "L'anello ce l'hai già" : "Anello di fidanzamento · " + RING + " €", has ? "E tienilo buono in tasca" : l == null ? "Per chi? Tenitelo per quando serve" : "Oro bianco e una pietra che fa luce. A " + l.name() + " piacerà", has ? "" : "amore compra")); if (has) rows.add(row("Riportalo indietro · +" + RING / 2 + " €", "Don Vicienzo se lo ripiglia a metà prezzo", "amore rendi")); rows.add(row("Le fedi", "Quelle le porta il testimone, sono comprese nella cerimonia", ""));
        return CityCompanion.show(p, "orefice", "Borgo degli Orefici · in tasca " + NapoliStreet.cash(p) + " €", rows);
    }
    private static boolean atGold(ServerPlayer p) { return CityScenes.open("amore_orefice") != null && Math.hypot(p.getX() - GOLD[0], p.getZ() - GOLD[1]) < 9; }
    static boolean flowers(ServerPlayer p) { CityCompanion.show(p, "fioraio", "Fiori freschi · in tasca " + NapoliStreet.cash(p) + " €", List.of(row("Mazzo di rose · " + FLOWERS + " €", "Per un appuntamento, per fare pace, per la nonna", "amore mazzo"))); return true; }

    private static int run(ServerPlayer p, String what) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city")); if (what.startsWith("esci_")) return invite(p, what.substring(5)); if (what.startsWith("casa_")) return Coniuge.act(p, what.substring(5));
        switch (what) {
            case "orefice" -> { CityCompanion.pin(p, new CityCompanion.Goal("orefice", BlockPos.containing(CityScenes.on(GOLD[0], GOLD[1])), Component.literal("Borgo degli Orefici"))); return 1; }
            case "compra" -> { if (!atGold(p) || !held(p, ANELLO).isEmpty() || !pay(p, RING, "Anello di fidanzamento")) return 0; NapoliKitchen.give(p, new ItemStack(ANELLO)); p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 1.5f); return gold(p); }
            case "rendi" -> { var r = held(p, ANELLO); if (!atGold(p) || r.isEmpty()) return 0; r.shrink(1); NapoliStreet.credit(p, RING / 2, "wedding", "Anello reso"); return gold(p); }
            case "mazzo" -> { if (!pay(p, FLOWERS, "Mazzo di rose")) return 0; NapoliKitchen.give(p, new ItemStack(BOUQUET)); return 1; }
            case "lascia", "separa" -> { return leave(p, false); } case "lascia_sicuro", "separa_sicuro" -> { return leave(p, true); }
            case "qui" -> { return menu(p); }
            default -> { return act(p, what); }
        }
    }
    static void register() {
        ANELLO = DailyLife.item("anello", Item::new, new Item.Properties().stacksTo(1)); BOUQUET = DailyLife.item("bouquet", Item::new, new Item.Properties().stacksTo(4)); WHITE.identifier(); SUIT.identifier();
        CityScenes.add(() -> List.of(new CityScenes.Spot("amore_orefice", CityScenes.on(GOLD[0], GOLD[1]), 70, c -> { long t = NapoliBroadcast.time(c); return t > 2800 && t < 13500; }, Goldsmith::new))); Nozze.register(); Coniuge.register();
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            for (var it = OUT.values().iterator(); it.hasNext(); ) { var m = it.next(); if (m.p.hasDisconnected() || !m.p.isAlive() || m.p.level() != m.level || !m.who.isAlive() && m.age > 20) { it.remove(); m.close(); } } for (var m : List.copyOf(OUT.values())) m.tick();
            for (var it = LEAVING.entrySet().iterator(); it.hasNext(); ) { var e = it.next(); if (e.getValue() <= 0) { e.getKey().close(); it.remove(); } else e.setValue(e.getValue() - 1); }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { OUT.values().forEach(NeighbourGroup::close); OUT.clear(); LEAVING.keySet().forEach(NeighbourGroup::close); LEAVING.clear(); });
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("amore").executes(c -> page(c.getSource().getPlayerOrException())).then(Commands.argument("cosa", StringArgument.word()).executes(c -> run(c.getSource().getPlayerOrException(), StringArgument.getString(c, "cosa"))))));
    }
    private Amore() {}
}
