package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The table laid in the alley: neighbours, too many dishes, and the tombola when the plates are cleared. */
final class Tavolata {
    record Table(String id, String name, BlockPos at, boolean alongX) {}
    static final List<Table> TABLES = List.of(new Table("quartieri", "Tavolata dei Quartieri Spagnoli", DailyLife.ground(-384, -434), true), new Table("sanita", "Tavolata della Sanità", DailyLife.ground(-70, -2450), false),
            new Table("vergini", "Tavolata dei Vergini", DailyLife.ground(388, -2282), true), new Table("sangregorio", "Tavolata del centro storico", DailyLife.ground(698, -1428), false), new Table("mercato", "Tavolata di Piazza Mercato", DailyLife.ground(1450, -1024), true));
    private static final String[] VIGIL = {"spaghetti_vongole", "capitone_fritto", "baccala_napoletana", "insalata_rinforzo", "struffoli", "roccoco", "susamielli"}, YEAR = {"lenticchie_cotechino", "struffoli"};
    private static final String[] NAMES = {"Zi' Totonno", "Zia Carmela", "Peppino", "Assunta", "Ciruzzo", "Nunzia", "'O Prufessore", "Titina", "Gennarì", "Donna Amalia", "Tonino", "Mariarosaria", "'O Cainato", "Angioletta", "Rafele", "'A Criatura"};
    private static final String[] TALK = {"Passame 'o vino, và.", "Ma 'o capitone chi l'ha acciso?", "Nun magno cchiù... vabbuò, n'atu ppoco.", "Quest'anno niente botti, eh! L'anno scorso Rafele ha perzo 'o cappiello.", "Tombola a n'euro 'a cartella: chi joca?", "'A 'nzalata 'e rinforzo s'adda fernì!", "Assettateve, ca addò se magna in otto se magna in nove.", "'O ggelato no, ce stanno ancora 'e struffoli."};
    /** which evening, and how many dishes one has had */
    private static final AttachmentType<Integer> COURSES = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("feste_portate"));
    private static final Map<UUID, Long> SERVED = new HashMap<>();

    static final class Group extends NeighbourGroup {
        final Table table; final NapoliResident host;
        Group(ServerLevel city, Table t) {
            super(city, t.at); table = t; float across = t.alongX ? 0 : 90; int seed = Math.floorMod(t.id.hashCode(), 997); var c = Vec3.atBottomCenterOf(t.at);
            for (int k = -1; k <= 1; k += 2) CityScenes.prop(this, "tavola_cenone", place(c, k * 1.78, 0), across + (k < 0 ? 180 : 0));
            CityScenes.prop(this, "tombola", place(c, 0, 0).add(0, .77, 0), across, .8f, 1, .8f); int n = 0;
            for (int k = 0; k < 8; k++) for (int s = -1; s <= 1; s += 2) {
                double along = -3.08 + k * .88; var chair = place(c, along, s * 1.02); float in = across + (s > 0 ? 180 : 0);
                CityScenes.prop(this, "vecchio_sedia", chair, in + 180); if ((k * 2 + (s + 1) / 2 + seed) % 8 == 3) continue; // a free chair is for whoever comes
                var p = CityScenes.person(this, chair, in, seed * 7 + n * 13, NAMES[(n + seed) % NAMES.length], TALK[(n + seed) % TALK.length]); n++;
                Sdraiati.sit(p, chair.add(0, .55, 0), in); p.setYRot(in); p.setYBodyRot(in); p.setYHeadRot(in);
            }
            for (int k = -1; k <= 1; k++) { var l = place(c, k * 2.6, 0); lamp(l.x, l.y + 2.3, l.z, 14); }
            var head = place(c, -4.4, 0); host = CityScenes.person(this, head, t.alongX ? -90 : 0, 1, "Nonna Titina", "Assettàteve! E che facite allerta?"); host.setRosterLook(-1); host.setEmploymentAppearance(NapoliResident.Role.NONNA, 0);
            host.setItemInHand(InteractionHand.MAIN_HAND, Feste.dish("struffoli")); host.talk = p -> menu(p);
        }
        private Vec3 place(Vec3 c, double along, double side) { return table.alongX ? c.add(along, 0, side) : c.add(-side, 0, along); }
        @Override void tick() {
            super.tick(); if (people.isEmpty()) return;
            if (age % 23 == 5) { var n = people.get(level.getRandom().nextInt(people.size())); if (n != host && n.isAlive()) n.animate(level.getRandom().nextInt(4) == 0 ? CityGestures.Gesture.HAPPY : CityGestures.Gesture.EAT, 45); }
            if (age % 260 == 120) say(level.getRandom().nextInt(people.size()), TALK[level.getRandom().nextInt(TALK.length)], CityGestures.Gesture.WAVE);
        }
    }
    static boolean at(ServerPlayer p) { return group(p) != null; }
    static Group group(ServerPlayer p) { for (var g : CityScenes.open()) if (g instanceof Group t && p.position().distanceToSqr(Vec3.atCenterOf(t.at)) < 100) return t; return null; }

    /** what comes next for him tonight */
    static String next(ServerPlayer p) {
        var city = p.level(); int day = (int) NapoliBroadcast.day(city) & 0xffffff, was = p.getAttachedOrElse(COURSES, -1), had = was >= 0 && was >> 5 == (day & 0x3ffffff) ? was & 31 : 0; boolean year = Feste.newYear(city);
        if (year) { int n = had < 16 ? 0 : had - 16; return n < YEAR.length ? YEAR[n] : null; } return had < VIGIL.length ? VIGIL[had] : null;
    }
    static void served(ServerPlayer p) { int day = (int) NapoliBroadcast.day(p.level()) & 0x3ffffff, was = p.getAttachedOrElse(COURSES, -1), had = was >= 0 && was >> 5 == day ? was & 31 : 0; if (Feste.newYear(p.level()) && had < 16) had = 16; p.setAttached(COURSES, day << 5 | Math.min(31, had + 1)); }
    static int menu(ServerPlayer p) {
        var g = group(p); if (g == null) return CityCompanion.fail(p, DailyLife.line("Le tavolate di vicolo si vedono con /feste."));
        var rows = new ArrayList<CompanionBoard.Entry>(); var next = next(p); boolean last = Feste.lastDay(p.level());
        rows.add(new CompanionBoard.Entry(next == null ? "Sei pieno come un uovo" : "Assiettati e mangia", next == null ? "Nonna Titina ha finito le portate. Per stasera." : "Adesso arriva: " + Feste.dish(next).getHoverName().getString() + ". Non si paga, ma si ingrassa.", next == null ? "" : "feste tavola mangia"));
        for (int i = 1; i <= 3; i++) rows.add(new CompanionBoard.Entry("Tombola · " + i + (i == 1 ? " cartella" : " cartelle"), i + " € in tutto, si gioca con i vicini · premi dall'ambo alla tombola", "feste tavola tombola" + i));
        rows.add(new CompanionBoard.Entry("Porta qualcosa a tavola", "Il cibo che hai in mano: chi porta è di casa", "feste tavola porta"));
        rows.add(new CompanionBoard.Entry(last && Feste.newYear(p.level()) ? "Buon anno a tutti!" : last ? "A mezzanotte che si fa?" : "Fai gli auguri", last ? "Alla mezzanotte guardate in alto, e pure le finestre." : "Nonna Titina ci tiene", "feste tavola auguri"));
        return CityCompanion.show(p, "tavolata", g.table.name, rows);
    }
    static int act(ServerPlayer p, String what) {
        var g = group(p); if (g == null) return CityCompanion.fail(p, DailyLife.line("Avvicinati alla tavola."));
        if (what.startsWith("tombola")) return Tombola.start(p, Math.clamp(what.charAt(what.length() - 1) - '0', 1, 3)) ? 1 : 0;
        switch (what) {
            case "mangia" -> {
                var id = next(p); if (id == null) return menu(p); long now = p.level().getGameTime();
                if (now - SERVED.getOrDefault(p.getUUID(), -9999L) < 200) { NpcSpeech.say(p, g.host, Component.literal("Chiano chiano! Prima fernisce chello ca tiene 'int' 'o piatto.")); return 0; }
                SERVED.put(p.getUUID(), now); var dish = Feste.dish(id); g.host.setItemInHand(InteractionHand.MAIN_HAND, dish.copy()); g.host.animate(CityGestures.Gesture.CARRY, 50); served(p); if (id.equals("lenticchie_cotechino")) { int luck = 5 + p.getRandom().nextInt(16); NapoliStreet.credit(p, luck, "gift", "Lenticchie portafortuna"); p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LUCK, 20 * 600, 0)); } Feste.give(p, dish);
                p.level().playSound(null, g.host.blockPosition(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.NEUTRAL, .7f, 1.4f);
                NpcSpeech.say(p, g.host, Component.literal(switch (id) { case "spaghetti_vongole" -> "'E vermicielle cu 'e vongole! E niente furmaggio, me raccumanno."; case "capitone_fritto" -> "'O capitone! S'era fujuto sotto 'o lavandino."; case "baccala_napoletana" -> "Magna, ca si' sicco sicco."; case "insalata_rinforzo" -> "'Nzalata 'e rinforzo: accussì te rinfuorze."; case "lenticchie_cotechino" -> "Lenticchie! Cchiù ne magne e cchiù sorde trase."; default -> "E mo 'o ddoce. Nun fà complimenti."; }));
                return 1;
            }
            case "porta" -> {
                var s = p.getMainHandItem(); if (!s.has(DataComponents.FOOD)) { NpcSpeech.say(p, g.host, Component.literal("E che m'hê purtato? Chello nun se magna.")); return 0; }
                var name = s.getHoverName().getString(); s.shrink(1); NpcSpeech.say(p, g.host, Component.literal(name + "! Comm' è bello: tu si' 'e casa.")); p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LUCK, 20 * 300, 0)); for (var n : g.people) if (n.getRandom().nextInt(3) == 0) n.animate(CityGestures.Gesture.HAPPY, 50); return 1;
            }
            case "auguri" -> { NpcSpeech.say(p, g.host, Component.literal(Feste.newYear(p.level()) ? "Buon anno, core mio! E 'a salute, soprattutto." : Feste.lastDay(p.level()) ? "A mezanotte jettammo 'e ccose vecchie: guardateve 'a capa!" : "Pure a te! E mo assettate, ca se fa friddo.")); for (var n : g.people) n.animate(CityGestures.Gesture.WAVE, 40); return 1; }
            default -> { return menu(p); }
        }
    }
    static void register() {
        CityScenes.add(() -> TABLES.stream().map(t -> new CityScenes.Spot("feste_tavola_" + t.id, Vec3.atBottomCenterOf(t.at), 70, city -> { long c = NapoliBroadcast.time(city); return Feste.christmas(city) && c >= 12500 && c < 20800; }, city -> new Group(city, t))).toList());
    }
    private Tavolata() {}
}
