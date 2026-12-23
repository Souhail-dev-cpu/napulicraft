package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

/** The day in church, minute by minute, and the reception by the sea with too many courses. */
final class Nozze {
    /** altar: where the couple stands; dir: from there to the door of the church */
    record Church(String id, String name, double x, double z, double dx, double dz) {
        Vec3 altar() { return CityScenes.on(x, z); }
        /** back: metres from the altar towards the square; side: to the right of who looks at the church */
        Vec3 at(double back, double side) { return CityScenes.on(x - dx * back - dz * side, z - dz * back + dx * side); }
        float in() { return CityScenes.yaw(dx, dz); }
    }
    static final List<Church> CHURCHES = List.of(new Church("san_francesco", "San Francesco di Paola", -86, 16, -1, 0), new Church("duomo", "Duomo di Napoli", 884, -1852, 0, -1));
    static final int[] PRICE = {600, 1800}; static final long HOUR = 5000, FROM = 4200, UNTIL = 7600;
    private static final Holder<SoundEvent> ORGAN = sound("citta.organo"), BELLS = sound("citta.campane");
    static Holder<SoundEvent> sound(String id) { var key = Napuli.id(id); return Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, key, SoundEvent.createVariableRangeEvent(key)); }
    static void play(ServerLevel l, Vec3 at, Holder<SoundEvent> s, float volume) { l.playSound(null, at.x, at.y + 2, at.z, s.value(), SoundSource.RECORDS, volume, 1); }
    static void title(ServerPlayer p, String big, String small) { p.connection.send(new ClientboundSetTitlesAnimationPacket(8, 60, 20)); p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(small))); p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(big).withColor(0xffe3a8))); }
    private static final String[] KIN = {"Zi' Totonno", "Zia Carmela", "'O cumpare", "'A cummara", "Cuggino Rafele", "Cuggina Nunzia", "'O testimone", "'A testimone", "Nonna Titina", "Nonno Gennaro", "Zi' Prévete", "'O fotografo", "Assunta d' 'o quarto piano", "Peppino 'o collega", "Zia d'America", "'O cugino 'e Caserta"};
    private static final String[] WHISPER = {"Chiove o nun chiove? Sposa bagnata...", "'O vestito 'e chi è? Pare 'na nuvola.", "A che ora se magna?", "Io chiagno sempe, ê matrimonie.", "Ma chillo nun è 'o figlio 'e Rafele?", "Quanto hê miso dint' 'a busta?", "Statte cuieto, ca sta parlanno 'o prévete!"};

    private static final Map<UUID, Ceremony> NOW = new HashMap<>(); private static final Map<UUID, Party> FEAST = new HashMap<>(); private static final Set<UUID> ASKED = new HashSet<>();
    static Ceremony ceremony(ServerPlayer p) { return NOW.get(p.getUUID()); } static Party party(ServerPlayer p) { return FEAST.get(p.getUUID()); }

    static final class Ceremony extends NeighbourGroup {
        final ServerPlayer p; final Church c; final Amore.Love love; final NapoliResident priest, bride, father; final List<NapoliResident> guests = new ArrayList<>(); int phase, clock; boolean refused;
        /** the aisle, in ticks and metres */
        static final int WALK = 330; static final double AISLE = 16.5;
        Ceremony(ServerPlayer p, Church c, Amore.Love l) {
            super(p.level(), BlockPos.containing(c.altar())); this.p = p; this.c = c; love = l; float in = c.in();
            CityScenes.prop(this, "arco_fiori", c.at(-1.5, 0), in + 180); priest = CityScenes.person(this, c.at(-1.1, 0), in + 180, 902, "Don Mario", "Benvenuti. Quando siete pronti, cominciamo."); priest.setEmploymentAppearance(NapoliResident.Role.PASSERBY, 11); priest.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK)); priest.talk = q -> { if (q == p) talk(p); else NpcSpeech.say(q, priest, Component.literal("Accomodatevi, ma zitti e muti.")); };
            for (int row = 0; row < 5; row++) for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 3; k++) {
                var at = c.at(3.4 + row * 1.25, s * (1.6 + k * .85)); CityScenes.prop(this, "vecchio_sedia", at, in + 180); int i = guests.size(); if ((row * 6 + k + s) % 7 == 4) continue; boolean mother = row == 0 && s < 0 && k == 0;
                var g = CityScenes.person(this, at, in, 211 + i * 47, mother ? "'A mamma 'e " + l.name() : KIN[i % KIN.length], mother ? "Figlia mia! M'arraccumanno a tte, eh." : WHISPER[i % WHISPER.length]); Sdraiati.sit(g, at.add(0, .55, 0), in); g.setYRot(in); g.setYBodyRot(in); g.setYHeadRot(in); guests.add(g);
            }
            for (int row = 0; row < 5; row += 2) for (int s = -1; s <= 1; s += 2) { var v = c.at(3.4 + row * 1.25, s * 1.0); var pot = prop("bouquet", v.x - this.at.getX() - .5, v.y + .75 - this.at.getY(), v.z - this.at.getZ() - .5); CityScenes.scale(pot, .6f, .6f, .6f); }
            var far = c.at(AISLE, -.45); bride = actor(BlockPos.containing(far), in, l.who(), 0, l.name(), "Sto tremanno tutta quanta."); bride.setPos(far.x, far.y, far.z); bride.setAttached(Amore.WHITE, true); bride.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Amore.BOUQUET)); far = c.at(AISLE, -1.25); father = CityScenes.person(this, far, in, 655, "'O pate 'e " + l.name(), "Statte accorto a comme 'a tratte, guagliò.");
            if (p.getAttachedOrElse(Amore.SUIT, 0) == 0) p.setAttached(Amore.SUIT, 1); CityScenes.prop(this, "torta_nuziale", c.at(6, 5.4), in + 90, .8f, .8f, .8f);
        }
        void next(int f) { phase = f; clock = 0; }
        boolean here() { return p.position().distanceTo(c.altar()) < 4.5; }
        @Override void tick() {
            super.tick(); clock++; if (!p.isAlive() || p.hasDisconnected()) return; var altar = c.altar();
            switch (phase) {
                case 0 -> { if (age % 200 == 60) say(3 + level.getRandom().nextInt(guests.size() - 1), WHISPER[level.getRandom().nextInt(WHISPER.length)], CityGestures.Gesture.WAVE); if (age % 100 == 1 && p.position().distanceTo(altar) < 60) p.sendOverlayMessage(Component.literal("Vai sotto l'arco e parla con Don Mario")); }
                case 1 -> {
                    double k = Math.min(1, clock / (double) WALK); var b = c.at(AISLE + (.9 - AISLE) * k, -.45); move(bride, b); var f = c.at(AISLE + (2.4 - AISLE) * Math.min(1, k * 1.02), -1.25); move(father, f); if (clock % 6 == 0) level.sendParticles(new DustParticleOptions(0xffd3dc, 1), b.x, b.y + .1, b.z, 3, .5, .02, .5, 0);
                    if (clock % 40 == 5) for (var g : guests) if (level.getRandom().nextInt(6) == 0) g.animate(CityGestures.Gesture.SHOW_PHONE, 60); if (clock == WALK) { bride.setYHeadRot(CityScenes.yaw(p.getX() - bride.getX(), p.getZ() - bride.getZ())); father.animate(CityGestures.Gesture.WAVE, 40); say(2, "Eccola. Trattammélla bona.", CityGestures.Gesture.WAVE); } if (clock > WALK + 70) next(2);
                }
                case 2 -> {
                    if (clock == 5) speak("Fratelli e sorelle, siamo qui riuniti... pecché chisti duje se vonno bene."); if (clock == 105) speak(level.isRaining() ? "E chiove. Sposa bagnata, sposa fortunata: 'o Signore ha già benedetto isso." : "L'ammore è comme 'o rraù: nun s'adda avé pressa."); if (clock == 215) speak(love.name() + ", vuoi tu prendere " + p.getName().getString() + ", dint' 'o traffico e dint' 'a bonaccia?");
                    if (clock == 290) { NpcSpeech.say(p, bride, Component.literal("Sì, lo voglio!")); bride.animate(CityGestures.Gesture.HAPPY, 60); } if (clock == 340) speak(p.getName().getString() + ", vuoi tu prendere " + love.name() + ", fin quando l'affitto non vi separi?"); if (clock == 365) next(3);
                }
                case 3 -> { if (clock == 1 || clock % 200 == 0) ask(); if (clock > 1600) decide(this, false); }
                case 4 -> {
                    if (clock == 5) { speak("Per i poteri che m'ha dato 'o Vescovo... vi dichiaro marito e moglie. 'A può vasà!"); play(level, altar, BELLS, 5); } if (clock == 45) { Amore.heart(level, bride.position(), 16); level.playSound(null, BlockPos.containing(altar), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 1.2f); }
                    if (clock == 60) for (var g : guests) { CityMovement.stand(g); Sdraiati.up(g); g.animate(CityGestures.Gesture.HAPPY, 120); } if (clock > 60 && clock < 260 && clock % 3 == 0) { level.sendParticles(new DustParticleOptions(0xfffaf0, .7f), altar.x, altar.y + 2.7, altar.z, 14, 1.1, .3, 1.1, .01); level.sendParticles(ParticleTypes.CHERRY_LEAVES, altar.x, altar.y + 3, altar.z, 3, 1.4, .3, 1.4, 0); }
                    if (clock == 80) { say(3 + level.getRandom().nextInt(guests.size() - 1), "EVVIVA 'E SPUSE!", CityGestures.Gesture.SHOUT); title(p, "Oggi sposi", love.name() + " e " + p.getName().getString()); } if (clock == 130 || clock == 190) for (int i = 0; i < 3; i++) level.sendParticles(ParticleTypes.FIREWORK, altar.x + i * 2 - 2, altar.y + 5, altar.z, 24, .3, .3, .3, .12);
                    if (clock == 260) NapoliNotice.show(p, DailyLife.line(love.size() == 1 ? "La macchina degli sposi è qua: /amore, poi Il ricevimento." : "Sul sagrato c'è la torta: parla con Don Mario o con gli invitati."));
                    if (clock % 90 == 0 && clock > 260) { var g = guests.get(level.getRandom().nextInt(guests.size())); if (g.isAlive()) g.animate(CityGestures.Gesture.EAT, 60); }
                }
                default -> { if (clock == 20) for (var g : guests) { CityMovement.stand(g); Sdraiati.up(g); g.animate(CityGestures.Gesture.SHOUT, 80); } if (clock == 60) say(3, "MA È ASCIUTO PAZZO?!", CityGestures.Gesture.SHOUT); }
            }
        }
        private void move(NapoliResident n, Vec3 to) { float y = c.in(); n.setPos(to.x, to.y, to.z); n.setYRot(y); n.setYBodyRot(y); n.setYHeadRot(y); }
        private void speak(String s) { priest.animate(CityGestures.Gesture.TEACH, 60); for (var q : level.players()) if (q.distanceToSqr(priest) < 400) NpcSpeech.say(q, priest, Component.literal(s)); }
        void ask() { CityCompanion.show(p, "nozze_si", "Vuoi sposare " + love.name() + "?", List.of(row("Sì, lo voglio", "E bene, o male", "nozze si"), row("Nun m' 'a sento...", "Trenta parenti ti guardano", "nozze no"))); }
        @Override void close() { for (var g : guests) Sdraiati.up(g); super.close(); }
    }
    private static CompanionBoard.Entry row(String a, String b, String c) { return new CompanionBoard.Entry(a, b, c); }
    static void talk(ServerPlayer p) {
        var g = ceremony(p); if (g == null) return; if (g.phase == 0) { CityCompanion.show(p, "nozze_prete", "Don Mario · " + g.c.name, List.of(row("Siamo pronti", "Mettiti sotto l'arco: " + g.love.name() + " arriva col padre", "nozze pronti"), row(p.getAttachedOrElse(Amore.SUIT, 0) == 2 ? "Metti l'abito scuro" : "Metti il vestito bianco", "Ti cambi in sacrestia", "nozze vestito"), row("Un momento", "Don Mario aspetta fino all'una e mezza", ""))); return; }
        if (g.phase == 4) { if (g.love.size() == 0) small(p, g); else NpcSpeech.say(p, g.priest, Component.literal("Auguri! E mo jate, ca 'a pasta se scoce.")); } else NpcSpeech.say(p, g.priest, Component.literal("Ssst.")); }
    /** the modest wedding ends on the churchyard: cake, a toast and the envelopes */
    private static void small(ServerPlayer p, Ceremony g) { var u = p.getUUID(); CityCompanion.show(p, "nozze_sagrato", "Rinfresco sul sagrato", List.of(row(DONE.contains(u + "torta") ? "Torta tagliata" : "Tagliate la torta", "Con la mano sopra la mano", DONE.contains(u + "torta") ? "" : "nozze torta"), row(DONE.contains(u + "buste") ? "Buste aperte" : "Le buste", "Quello che possono", DONE.contains(u + "buste") ? "" : "nozze buste"), row("Brindisi", "Prosecco nei bicchieri di plastica", DONE.contains(u + "brindisi") ? "" : "nozze brindisi"))); }
    private static final Set<String> DONE = new HashSet<>();
    static int answer(ServerPlayer p, boolean yes) { var g = ceremony(p); return g == null || g.phase != 3 ? 0 : g.p == p ? decide(g, yes) : 0; }
    private static int decide(Ceremony g, boolean yes) {
        var p = g.p; var l = Amore.of(p); if (l == null) return 0; var city = p.level(); if (yes) { Amore.set(p, l.stage(Amore.MARRIED).mood(100)); for (var s : List.of("torta", "buste", "brindisi", "ballo", "lancio")) DONE.remove(p.getUUID() + s); COURSE.remove(p.getUUID()); NpcSpeech.say(p, g.priest, Component.literal("E sia lodato Iddio.")); CityPress.report(city, "Cronaca rosa", p.blockPosition(), "Oggi sposi a " + g.c.name + ": " + p.getName().getString() + " e " + l.name()); g.next(4); }
        else { g.refused = true; Amore.set(p, null); NapoliDialogue.cold(p, l.who()); g.bride.animate(CityGestures.Gesture.SAD, 200); NpcSpeech.say(p, g.bride, Component.literal("...Comme sarebbe «nun t' 'a siente»?!")); p.removeAttached(Amore.SUIT); CityPress.report(city, "Cronaca rosa", p.blockPosition(), "Fuga dall'altare a " + g.c.name + ": gli invitati si sono tenuti le buste"); title(p, "Addio, " + l.name(), "Meglio che corri"); g.next(5); }
        return 1;
    }

    // ---------------------------------------------------------------- the reception
    static final Vec3 VILLA = new Vec3(-1725, 0, 446); private static final String[] COURSES = {"fritto_misto", "spaghetti_vongole", "sartu_riso", "baccala_napoletana", "gatto_patate", "baba_rum", "limoncello"}; private static final Map<UUID, Integer> COURSE = new HashMap<>();
    static boolean partyToday(ServerPlayer p) { var l = Amore.of(p); long t = NapoliBroadcast.time(p.level()); return l != null && l.stage() == Amore.MARRIED && l.size() == 1 && l.day() == Amore.today(p) && t < 16500; }
    static final class Party extends NeighbourGroup {
        final ServerPlayer p; final Amore.Love love; final NapoliResident bride, host, singer; final List<NapoliResident> guests = new ArrayList<>(), dancers = new ArrayList<>(); int slow; private static final String[] SONG = {"E chesta è pe' 'e spuse! 'E mmane 'ncielo!", "Vasàteve! Vasàteve! Vasàteve!", "'O zio 'e Caserta ha pigliato 'a pista!"};
        Party(ServerPlayer p, Amore.Love l) {
            super(p.level(), BlockPos.containing(CityScenes.on(VILLA.x, VILLA.z))); this.p = p; love = l; CityScenes.prop(this, "arco_fiori", spot(0, -7.1), 0); CityScenes.prop(this, "tavola_nozze", spot(0, -4.9), 0);
            for (int s = -1; s <= 1; s += 2) CityScenes.prop(this, "vecchio_sedia", spot(s * .5, -5.9), 180); var seat = spot(.5, -5.9); bride = actor(BlockPos.containing(seat), 0, l.who(), 0, l.name(), "Ammó, 'e scarpe m'accideno."); bride.setPos(seat.x, seat.y, seat.z); bride.setAttached(Amore.WHITE, true); Sdraiati.sit(bride, seat.add(0, .55, 0), 0);
            for (int s = -1; s <= 1; s += 2) for (int r = 0; r < 2; r++) { double x = s * 7.2, z = -1.2 + r * 5.2; CityScenes.prop(this, "tavola_nozze", spot(x, z), 0); for (int k = -1; k <= 1; k++) for (int q = -1; q <= 1; q += 2) { var ch = spot(x + k * 1.05, z + q * 1.02); float y = q > 0 ? 180 : 0; CityScenes.prop(this, "vecchio_sedia", ch, y + 180); int i = guests.size(); var g = CityScenes.person(this, ch, y, 211 + i * 47, KIN[i % KIN.length], i % 3 == 0 ? "Chisto è 'o quarto primmo!" : i % 3 == 1 ? "'E spuse so' belle, ma 'o ppesce è meglio." : "Io me porto 'a bomboniera d' 'a vicina."); Sdraiati.sit(g, ch.add(0, .55, 0), y); guests.add(g); } }
            CityScenes.prop(this, "torta_nuziale", spot(4.2, -5), 0); host = CityScenes.person(this, spot(2.9, -3.9), 0, 77, "Aitano, 'o maître", "Quanno vulite, fazzo ascì 'a prossima portata."); host.setItemInHand(InteractionHand.MAIN_HAND, Feste.dish(COURSES[0])); host.talk = q -> { if (q == p) feast(p); else NpcSpeech.say(q, host, Component.literal("Favorite, favorite: addó magnano trenta magnano trentuno.")); };
            singer = CityScenes.person(this, spot(-4.6, -5.4), -25, 408, "Gianni Mandolino", SONG[0]); singer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK)); var m = CityScenes.person(this, spot(-6, -4.9), -25, 517, "'O Tastierista", "Tengo tutte 'e base int' 'a chiavetta.");
            for (int i = 0; i < 6; i++) dancers.add(CityScenes.person(this, dance(i, 0), 0, 611 + i * 31, KIN[(i + 5) % KIN.length], "Abballa pure tu!")); for (int s = -1; s <= 1; s += 2) for (int r = 0; r < 3; r++) { var v = spot(s * 4, -5 + r * 4.4); lamp(v.x, v.y + 3, v.z, 14); }
        }
        Vec3 spot(double x, double z) { return CityScenes.on(VILLA.x + x, VILLA.z + z); }
        Vec3 dance(int i, double turn) { int pair = i / 2; double a = pair * Math.PI * 2 / 3 + turn * .35, x = Math.cos(a) * 2.1, z = 1.8 + Math.sin(a) * 2.1, w = turn + pair; return spot(x + Math.cos(w) * .42 * (i % 2 * 2 - 1), z + Math.sin(w) * .42 * (i % 2 * 2 - 1)); }
        @Override void tick() {
            super.tick(); for (int i = 0; i < dancers.size(); i++) { var n = dancers.get(i); if (!n.isAlive()) continue; var to = dance(i, age * .035); var mate = dance(i ^ 1, age * .035); float y = CityScenes.yaw(mate.x - to.x, mate.z - to.z); n.setPos(to.x, to.y, to.z); n.setYRot(y); n.setYBodyRot(y); n.setYHeadRot(y); }
            if (age % 5 == 0) { int beat = age / 5 % 16; if (beat % 4 == 0) level.playSound(null, singer.blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.RECORDS, 1.6f, .8f); if (beat % 8 == 6) level.playSound(null, singer.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.RECORDS, 1.4f, 1); } if (age % 60 == 20) singer.animate(age % 120 == 20 ? CityGestures.Gesture.SHOUT : CityGestures.Gesture.WAVE, 50); if (age % 400 == 150) { singer.gatheringLine = SONG[age / 400 % SONG.length]; for (var q : level.players()) if (q.distanceToSqr(singer) < 500) NpcSpeech.ambient(q, singer, Component.literal(singer.gatheringLine)); }
            if (age % 25 == 7) { var g = guests.get(level.getRandom().nextInt(guests.size())); if (g.isAlive()) g.animate(level.getRandom().nextInt(3) == 0 ? CityGestures.Gesture.HAPPY : CityGestures.Gesture.EAT, 50); } if (age % 300 == 40 && p.position().distanceTo(singer.position()) < 40) Music.play(p, Music.Situation.AMORE);
            if (slow > 0) { slow--; double a = age * .05; var mid = spot(0, 1.8); var b = mid.add(Math.cos(a) * .45, 0, Math.sin(a) * .45); float y = CityScenes.yaw(p.getX() - b.x, p.getZ() - b.z); bride.setPos(b.x, b.y, b.z); bride.setYRot(y); bride.setYBodyRot(y); bride.setYHeadRot(y); if (age % 14 == 0) Amore.heart(level, b, 1); if (slow == 0) { var s = spot(.5, -5.9); bride.setPos(s.x, s.y, s.z); Sdraiati.sit(bride, s.add(0, .55, 0), 0); } }
        }
        @Override void close() { for (var g : people) Sdraiati.up(g); super.close(); }
    }
    static int feast(ServerPlayer p) {
        var g = party(p); if (g == null) return Amore.page(p); var u = p.getUUID(); int c = COURSE.getOrDefault(u, 0); var rows = new ArrayList<CompanionBoard.Entry>();
        rows.add(row(c < COURSES.length ? "Portata " + (c + 1) + " di " + COURSES.length : "Le portate sono finite", c < COURSES.length ? Feste.dish(COURSES[c]).getHoverName().getString() : "Qualcuno ha chiesto un altro primo", c < COURSES.length ? "nozze portata" : "")); String[][] t = {{"torta", "Tagliate la torta", "Tre piani e due mani"}, {"ballo", "Il ballo degli sposi", "Un lento in mezzo alla pista"}, {"brindisi", "Brindisi", "Discorso breve, spumante lungo"}, {"lancio", "Lancio del bouquet", "Le cugine sono già in posizione"}, {"buste", "Le buste", "Si aprono in macchina, ma tanto lo sappiamo"}};
        for (var x : t) { boolean d = DONE.contains(u + x[0]); rows.add(row(d ? x[1] + " · fatto" : x[1], x[2], d ? "" : "nozze " + x[0])); } rows.add(row("Prendi posto accanto a " + g.love.name(), "La sedia è la tua", "nozze siedi")); return CityCompanion.show(p, "nozze_festa", "Ricevimento sul mare", rows);
    }

    // ---------------------------------------------------------------- what one can choose
    static int page(ServerPlayer p) {
        var l = Amore.of(p); if (l == null || l.stage() != Amore.PROMISED) return Amore.page(p); var rows = new ArrayList<CompanionBoard.Entry>(); for (int d = 1; d <= 3; d += 2) for (int c = 0; c < CHURCHES.size(); c++) for (int s = 0; s < 2; s++) { long day = Amore.today(p) + d; boolean free = free(p, day, c); rows.add(row((s == 0 ? "Semplice" : "Alla napoletana") + " · " + PRICE[s] + " €", CHURCHES.get(c).name + ", " + (d == 1 ? "domani" : "fra tre giorni") + " alle 11" + (s == 0 ? " · rito, torta e brindisi" : " · rito, sette portate, cantante e buste") + (free ? "" : " · occupato"), free ? "nozze " + (s == 0 ? "a" : "b") + c + d : "")); }
        return CityCompanion.show(p, "nozze", "Il matrimonio · in tasca " + NapoliStreet.cash(p) + " €", rows);
    }
    private static boolean free(ServerPlayer p, long day, int church) { var date = Hud.FIRST_DAY.plusDays(day); if (Feste.lastDay(date)) return false; for (var q : p.level().getServer().getPlayerList().getPlayers()) { var l = q == p ? null : Amore.of(q); if (l != null && l.stage() == Amore.BOOKED && l.day() == day && l.church() == church) return false; } return true; }
    static int book(ServerPlayer p, int size, int church, int in) {
        var l = Amore.of(p); long day = Amore.today(p) + in; if (l == null || l.stage() != Amore.PROMISED || !free(p, day, church) || !Amore.pays(p, PRICE[size], "Matrimonio a " + CHURCHES.get(church).name)) return 0; Amore.set(p, l.book(day, size, church)); CityPress.report(p.level(), "Pubblicazioni", BlockPos.containing(CHURCHES.get(church).altar()), "Si sposano il " + Hud.date(day) + " a " + CHURCHES.get(church).name + ": " + p.getName().getString() + " e " + l.name()); NapoliNotice.show(p, DailyLife.line("Prenotato: " + CHURCHES.get(church).name + ", " + Hud.date(day) + " alle 11. Non mancare!")); return Amore.page(p);
    }
    static void cancel(ServerPlayer p) { var g = NOW.remove(p.getUUID()); if (g != null) g.close(); var f = FEAST.remove(p.getUUID()); if (f != null) f.close(); CityCompanion.unpin(p, "nozze"); }
    private static void drive(ServerPlayer p, Vec3 to, float yaw) { p.stopRiding(); p.teleportTo(p.level(), to.x, to.y, to.z, Set.of(), yaw, 0, true); }
    private static boolean once(ServerPlayer p, String what) { return DONE.add(p.getUUID() + what); }
    static int act(ServerPlayer p, String what) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city")); var g = ceremony(p); var f = party(p); var l = Amore.of(p); var city = p.level(); boolean feasting = f != null && p.position().distanceTo(f.singer.position()) < 30, church = g != null && g.phase == 4 && p.position().distanceTo(g.c.altar()) < 25;
        if (what.length() == 3 && (what.charAt(0) == 'a' || what.charAt(0) == 'b') && Character.isDigit(what.charAt(1)) && Character.isDigit(what.charAt(2))) { int c = what.charAt(1) - '0', d = what.charAt(2) - '0'; return c < CHURCHES.size() && (d == 1 || d == 3) ? book(p, what.charAt(0) - 'a', c, d) : 0; }
        switch (what) {
            case "dove" -> { if (l == null || l.stage() != Amore.BOOKED) return 0; var c = CHURCHES.get(l.church()); CityCompanion.pin(p, new CityCompanion.Goal("nozze", BlockPos.containing(c.at(8, 0)), Component.literal(c.name))); return 1; }
            case "vestito" -> { int s = p.getAttachedOrElse(Amore.SUIT, 0); p.setAttached(Amore.SUIT, s == 1 ? 2 : 1); NapoliNotice.show(p, DailyLife.line(s == 1 ? "Vestito bianco: cammina piano." : "Abito scuro e papillon.")); return 1; }
            case "prete" -> { if (g != null && g.here()) talk(p); else return CityCompanion.fail(p, DailyLife.line("Vai sotto l'arco, davanti alla chiesa.")); return 1; }
            case "pronti" -> { if (g == null || g.phase != 0 || !g.here()) return CityCompanion.fail(p, DailyLife.line("Mettiti sotto l'arco.")); var to = g.c.at(.9, .55); drive(p, to, g.c.in() + 180); play(city, g.c.altar(), ORGAN, 4); g.next(1); return 1; }
            case "si" -> { return answer(p, true); } case "no" -> { return answer(p, false); }
            case "ricevimento" -> { if (f == null && !partyToday(p)) return CityCompanion.fail(p, DailyLife.line("Il ricevimento è finito.")); drive(p, CityScenes.on(VILLA.x, VILLA.z + 5.5), 180); NapoliNotice.show(p, DailyLife.line("Clacson per tutto il lungomare: siete arrivati.")); return 1; }
            case "portata" -> { int c = COURSE.getOrDefault(p.getUUID(), 0); if (!feasting || c >= COURSES.length) return 0; COURSE.put(p.getUUID(), c + 1); NapoliKitchen.give(p, Feste.dish(COURSES[c])); f.host.setItemInHand(InteractionHand.MAIN_HAND, Feste.dish(COURSES[Math.min(c + 1, COURSES.length - 1)])); f.host.animate(CityGestures.Gesture.CARRY, 50); NpcSpeech.say(p, f.host, Component.literal(c == 0 ? "S'accummencia cu 'o fritto!" : c == 1 ? "'E vermicielle cu 'e vongole veraci." : c == 2 ? "'O sartù. Pe' chi tenesse ancora famme." : c == 3 ? "E mo 'o sicondo." : c == 4 ? "'O cuntorno: gattò." : c == 5 ? "'O babbà, comm'â sposa." : "E 'nu limonciello pe' digerì.")); return 1; }
            case "torta" -> { if (!feasting && !church || !once(p, what)) return 0; p.getFoodData().eat(6, .6f); var at = feasting ? f.spot(4.2, -4) : g.c.at(6, 4.6); for (int i = 0; i < 4; i++) city.sendParticles(ParticleTypes.FIREWORK, at.x, at.y + 2, at.z, 12, .3, .3, .3, .06); city.playSound(null, p.blockPosition(), SoundEvents.CANDLE_EXTINGUISH, SoundSource.PLAYERS, 1, 1); cheer(feasting ? f : g, "'A primma fella è d' 'a sposa!"); return 1; }
            case "brindisi" -> { if (!feasting && !church || !once(p, what)) return 0; NapoliKitchen.give(p, Feste.dish("spumante")); city.playSound(null, p.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, .6f, 1.8f); cheer(feasting ? f : g, "Salute, figlie mascule e... pure femmene!"); return 1; }
            case "buste" -> { if (!feasting && !church || !once(p, what)) return 0; int sum = 0; for (int i = 0, n = feasting ? 28 : 20; i < n; i++) sum += (feasting ? 10 : 4) + city.getRandom().nextInt(feasting ? 26 : 11); NapoliStreet.credit(p, sum, "wedding", "Le buste degli invitati"); NapoliNotice.show(p, DailyLife.line("Nelle buste: " + sum + " €. " + (feasting ? "Lo zio d'America ha messo dollari falsi." : "E un buono per la spesa."))); return 1; }
            case "ballo" -> { if (!feasting || !once(p, what)) return 0; CityMovement.stand(f.bride); Sdraiati.up(f.bride); drive(p, f.spot(0, 3.1), 180); f.slow = 420; NpcSpeech.say(p, f.singer, Component.literal("E mo 'nu lento, sulo pe' lloro duje...")); Music.playScene(p, Music.Situation.AMORE); return 1; }
            case "lancio" -> { if (!feasting || !once(p, what)) return 0; var from = p.getEyePosition(); var fly = new net.minecraft.world.entity.item.ItemEntity(city, from.x, from.y, from.z, new ItemStack(Amore.BOUQUET), -Math.sin(Math.toRadians(p.getYRot())) * -.28, .38, Math.cos(Math.toRadians(p.getYRot())) * -.28); fly.setPickUpDelay(60); city.addFreshEntity(fly); cheer(f, "L'AGGIO PIGLIATO IO! ...No, l'ha pigliato 'a zia."); return 1; }
            case "siedi" -> { if (!feasting) return 0; var s = f.spot(-.5, -5.9); p.stopRiding(); Sdraiati.sit(p, s.add(0, .55, 0), 0); p.connection.teleport(p.getX(), p.getY(), p.getZ(), 0, 10); return 1; }
            default -> { return page(p); }
        }
    }
    private static void cheer(NeighbourGroup g, String line) { for (var n : g.people) if (n.isAlive() && n.getRandom().nextInt(3) > 0) n.animate(CityGestures.Gesture.HAPPY, 60); g.say(4, line, CityGestures.Gesture.SHOUT); }
    static void second(ServerPlayer p) {
        var l = Amore.of(p); var id = p.getUUID(); var g = NOW.get(id); var f = FEAST.get(id); if (l == null && g == null && f == null) return; var city = p.level(); long day = NapoliBroadcast.day(city), t = NapoliBroadcast.time(city);
        if (g != null && (t > UNTIL + 1200 || g.level != city || g.age > 200 && g.phase >= 4 && p.position().distanceTo(g.c.altar()) > 90 || g.phase == 5 && g.clock > 500)) { NOW.remove(id); g.close(); g = null; }
        if (l != null && l.stage() == Amore.BOOKED) {
            if (l.day() == day && t >= FROM && t < UNTIL && g == null && p.position().distanceTo(CHURCHES.get(l.church()).altar()) < 80) NOW.put(id, new Ceremony(p, CHURCHES.get(l.church()), l));
            if (l.day() == day && t < FROM && ASKED.add(id)) { NapoliNotice.show(p, DailyLife.line("Oggi ti sposi! Alle 11 a " + CHURCHES.get(l.church()).name + ".")); act(p, "dove"); }
            if (day > l.day() || day == l.day() && t > UNTIL && (g == null || g.phase == 0)) { if (g != null) { NOW.remove(id); g.close(); } ASKED.remove(id); NapoliDialogue.cold(p, l.who()); Amore.set(p, null); p.removeAttached(Amore.SUIT); NapoliNotice.show(p, DailyLife.line(l.name() + " ti ha aspettato in chiesa fino all'una e mezza. Non risponde più al telefono.")); CityPress.report(city, "Cronaca rosa", BlockPos.containing(CHURCHES.get(l.church()).altar()), "All'altare da sola: " + p.getName().getString() + " non si è visto"); }
        }
        boolean wants = partyToday(p) && p.position().distanceTo(CityScenes.on(VILLA.x, VILLA.z)) < 80; if (wants && f == null) FEAST.put(id, new Party(p, l)); if (!wants && f != null) { FEAST.remove(id); f.close(); }
        if (l != null && l.stage() >= Amore.MARRIED && p.hasAttached(Amore.SUIT) && g == null && f == null && !partyToday(p)) { p.removeAttached(Amore.SUIT); ASKED.remove(id); }
    }
    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (s.getTickCount() % 20 == 14) { for (var p : s.getPlayerList().getPlayers()) if (p.isAlive() && CityCompanion.inCity(p)) second(p); for (var m : List.of(NOW, FEAST)) m.entrySet().removeIf(e -> { if (s.getPlayerList().getPlayer(e.getKey()) != null) return false; ((NeighbourGroup) e.getValue()).close(); return true; }); }
            for (var g : List.copyOf(NOW.values())) g.tick(); for (var g : List.copyOf(FEAST.values())) g.tick();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { NOW.values().forEach(NeighbourGroup::close); NOW.clear(); FEAST.values().forEach(NeighbourGroup::close); FEAST.clear(); DONE.clear(); });
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("nozze").executes(c -> page(c.getSource().getPlayerOrException())).then(Commands.argument("cosa", StringArgument.word()).executes(c -> act(c.getSource().getPlayerOrException(), StringArgument.getString(c, "cosa"))))));
    }
    private Nozze() {}
}
