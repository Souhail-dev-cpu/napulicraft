package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

/** Lights across the streets, the stalls of San Gregorio Armeno, the tree of the Galleria that gets stolen every year, the Befana. */
final class Natale {
    static final BlockPos STREET = new BlockPos(789, 0, -1560), TREE = RealPlaces.point("galleria"), BEFANA = DailyLife.ground(1450, -1008);
    private record Light(double x, double z, float yaw, double width, int kind) {}
    private record Hung(NeighbourGroup group) {}
    private static final String[] KINDS = {"luminaria_cometa", "luminaria_volute", "luminaria_corno"};
    private static List<Light> lights;
    private static final Map<Integer, Hung> LIT = new HashMap<>();
    static List<Light> lights() {
        if (lights == null) { lights = new ArrayList<>(); for (var e : Feste.read("luminarie")) { var a = e.getAsJsonArray(); lights.add(new Light(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsFloat(), a.get(3).getAsDouble(), a.get(5).getAsInt())); } }
        return lights;
    }
    static int lit() { return LIT.size(); }
    private static void hang(ServerLevel city) {
        boolean on = Feste.christmas(city);
        for (int i = 0; i < lights().size(); i++) {
            var l = lights.get(i); var old = LIT.get(i); if (old == null && (!on || !CityScenes.about(city, l.x, l.z, 84))) continue;
            var at = CityScenes.on(l.x, l.z); boolean want = on && CityScenes.near(city, at, old == null ? 84 : 100);
            if (!want && old != null) { old.group.close(); LIT.remove(i); }
            if (want && old == null) {
                // the drawing is 7.2 m wide from hook to hook; in wide streets it grows, the cable reaches the walls
                // the widest streets take two drawings side by side
                int parts = l.width > 10.5 ? 2 : 1; double wide = l.width / parts;
                float grow = (float) Math.clamp(wide / 7.2, .8, 1.5);
                var g = new NeighbourGroup(city, BlockPos.containing(at)); double r = Math.toRadians(l.yaw); for (int k = 0; k < parts; k++) { double off = parts == 1 ? 0 : (k - .5) * wide; var d = CityScenes.prop(g, KINDS[(l.kind + k * 2) % 3], at.add(off * Math.cos(r), 4.4 + (grow - 1) * .6, off * Math.sin(r)), l.yaw, (float) (wide / 7.2), grow, 1); d.setViewRange(1.6f); g.lamp(at.x + off * Math.cos(r), at.y + 4, at.z + off * Math.sin(r), 12); }
                LIT.put(i, new Hung(g));
            }
        }
    }

    // ---------------------------------------------------------------- the stalls
    private record Ware(String id, String name, int price, java.util.function.Supplier<ItemStack> stack) {}
    private static final List<Ware> WARES = List.of(new Ware("corno", "Cornicello portafortuna", 12, () -> new ItemStack(Napuli.CORNICELLO)), new Ware("struffoli", "Struffoli", 4, () -> Feste.dish("struffoli")), new Ware("roccoco", "Roccocò", 2, () -> Feste.dish("roccoco")),
            new Ware("susamielli", "Susamielli", 2, () -> Feste.dish("susamielli")), new Ware("batteria", "Batteria 'O Ciuccio", 8, () -> new ItemStack(Feste.BATTERY)));
    /** the shepherds one collects for the crib at home */
    static final String[] SHEPHERDS = {"Benino, il pastore che dorme", "Il vinaio", "Il pescatore", "La lavandaia", "I due compari", "La zingara", "Il monaco", "Il pizzaiolo", "La donna con la gallina", "Il cacciatore", "I Re Magi", "Il Bambinello"};
    static final AttachmentType<Integer> CRIB = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("feste_presepe"));
    static final class Stall extends NeighbourGroup {
        private static final String[] LINES = {"Pastore d' 'o Settecento, fatto a mano! Trasite, trasite.", "'O curniciello adda essere rigalato, si no nun vale.", "Signò, 'o presepe nun è maje fernuto.", "Quest'anno è asciuto pure 'o pastore c' 'o telefono."};
        Stall(ServerLevel city, Vec3 at, double fx, double fz, int n) {
            super(city, BlockPos.containing(at)); float yaw = CityScenes.yaw(fx, fz);
            CityScenes.prop(this, n % 2 == 0 ? "bancarella_presepe" : "bancarella_verde", at, yaw);
            lamp(at.x + fx * 1.2, at.y + 1.6, at.z + fz * 1.2, 13); var side = at.add(fz * 1.75 + fx * .1, 0, -fx * 1.75 + fz * .1);
            var seller = actor(BlockPos.containing(side), yaw, NapoliResident.Role.PRESEPAIO, 0, n % 3 == 0 ? "Don Gennaro 'o presepaio" : n % 3 == 1 ? "Mastu Peppe" : "Donna Rosaria", LINES[n % LINES.length]); seller.setPos(side.x, side.y, side.z);
            seller.talk = p -> shop(p, seller);
        }
        @Override void tick() { super.tick(); if (age % 400 == 90) say(0, LINES[(age / 400 + at.getX()) % LINES.length], CityGestures.Gesture.WAVE); }
    }
    static int shop(ServerPlayer p, NapoliResident seller) {
        if (seller != null) NpcSpeech.say(p, seller, Component.literal("Guardate cu calma: si paga sulo si se porta via."));
        var rows = new ArrayList<CompanionBoard.Entry>(); int have = p.getAttachedOrElse(CRIB, 0), n = Integer.bitCount(have);
        rows.add(new CompanionBoard.Entry(n == SHEPHERDS.length ? "Il presepe è finito" : "Un pastore per il presepe · 5 €", n + " su " + SHEPHERDS.length + (n == SHEPHERDS.length ? ": complimenti, ce l'hai tutto." : ": ogni pastore è diverso, all'ultimo c'è un regalo."), n == SHEPHERDS.length ? "" : "feste banco pastore"));
        for (var w : WARES) rows.add(new CompanionBoard.Entry(w.name + " · " + w.price + " €", w.stack.get().getItem() == Feste.BATTERY ? "Dodici colpi: si poggia a terra e si scappa" : "Da portare via", "feste banco " + w.id));
        return CityCompanion.show(p, "presepi", "San Gregorio Armeno · in tasca " + NapoliStreet.cash(p) + " €", rows);
    }
    static boolean atStall(ServerPlayer p) { for (var g : CityScenes.open()) if (g instanceof Stall && p.position().distanceToSqr(Vec3.atCenterOf(g.at)) < 49) return true; return false; }
    static int buy(ServerPlayer p, String id) {
        if (!atStall(p)) return CityCompanion.fail(p, DailyLife.line("Le bancarelle dei presepi sono a San Gregorio Armeno."));
        if (id.equals("pastore")) {
            int have = p.getAttachedOrElse(CRIB, 0); if (Integer.bitCount(have) == SHEPHERDS.length) return shop(p, null); if (NapoliStreet.cash(p) < 5) return CityCompanion.fail(p, DailyLife.line("Ti servono 5 €."));
            NapoliStreet.credit(p, -5, "shopping", "Pastore"); int i; do i = p.getRandom().nextInt(SHEPHERDS.length); while ((have >> i & 1) == 1); have |= 1 << i; p.setAttached(CRIB, have);
            NapoliNotice.show(p, DailyLife.line("Per il tuo presepe: " + SHEPHERDS[i] + "."));
            if (Integer.bitCount(have) == SHEPHERDS.length) { var gift = new ItemStack(CertosaNativityBlock.BLOCK); Feste.give(p, gift); NapoliNotice.show(p, DailyLife.line("Il presepe è completo! Il presepaio ti regala la capanna da mettere in casa.")); p.playSound(SoundEvents.PLAYER_LEVELUP, 1, 1); }
            return shop(p, null);
        }
        var w = WARES.stream().filter(x -> x.id.equals(id)).findFirst().orElse(null); if (w == null) return 0; if (NapoliStreet.cash(p) < w.price) return CityCompanion.fail(p, DailyLife.line("Ti servono " + w.price + " €."));
        NapoliStreet.credit(p, -w.price, "shopping", w.name); Feste.give(p, w.stack.get()); p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, .6f, 1.2f); return shop(p, null);
    }

    // ---------------------------------------------------------------- the tree of the Galleria
    /** some nights the lads carry it away; by eleven the council has put up another */
    static boolean stolen(ServerLevel city) { long day = NapoliBroadcast.day(city), t = NapoliBroadcast.time(city); return t < 5000 && thieves(day - 1) || t > 20800 && thieves(day); }
    static boolean thieves(long day) { return Math.floorMod(day * 31 + 7, 5) == 2; }
    private static final class Tree extends NeighbourGroup {
        private final boolean gone; private NapoliResident guard;
        Tree(ServerLevel city) {
            super(city, TREE); gone = stolen(city); var c = Vec3.atBottomCenterOf(TREE);
            if (!gone) { CityScenes.prop(this, "albero_natale", c, 0, .82f, .82f, .82f); for (int k = 0; k < 4; k++) { lamp(c.x + (k % 2 * 4 - 2), c.y + 2, c.z + (k / 2 * 4 - 2), 14); lamp(c.x + (k % 2 * 4 - 2), c.y + 6, c.z + (k / 2 * 4 - 2), 12); } for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) DailyLife.solid(city, TREE.offset(x, 0, z)); }
            var side = c.add(3.2, 0, 1); guard = CityScenes.person(this, side, 90, 23, "Il custode della Galleria", gone ? "Se lo sono arrubbato un'altra vota! Comm' ogne anno." : "Appendete 'o desiderio e nun ve purtate 'e palle.");
            guard.talk = p -> { NpcSpeech.say(p, guard, Component.literal(gone ? "Se lo sono arrubbato un'altra vota! Sul motorino, in due, con l'albero in braccio." : wish(p))); };
        }
        private String wish(ServerPlayer p) {
            if (day(p) == NapoliBroadcast.day(level)) return "'O desiderio 'e oggi già ce sta. Turnate dimane.";
            p.setAttached(WISH, NapoliBroadcast.day(level)); p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LUCK, 20 * 600, 0));
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, TREE.getX() + .5, TREE.getY() + 2, TREE.getZ() + .5, 24, 1.6, 1.4, 1.6, 0);
            return "Fatto: 'o desiderio vuosto sta appiso. Mo nun 'o dicite a nisciuno.";
        }
        @Override void tick() { super.tick(); if (gone != stolen(level)) CityScenes.close("feste_albero"); }
        @Override void close() { for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) { var b = TREE.offset(x, 0, z); if (level.getBlockState(b).is(net.minecraft.world.level.block.Blocks.BARRIER)) level.removeBlock(b, false); } super.close(); }
    }
    private static final AttachmentType<Long> WISH = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).copyOnDeath().buildAndRegister(Napuli.id("feste_desiderio")), SOCK = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).copyOnDeath().buildAndRegister(Napuli.id("feste_calza")), PRESS = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).buildAndRegister(Napuli.id("feste_furto"));
    private static long day(ServerPlayer p) { return p.getAttachedOrElse(WISH, -1L); }

    // ---------------------------------------------------------------- the Befana of Piazza Mercato
    private static NeighbourGroup befana(ServerLevel city) {
        var g = new NeighbourGroup(city, BEFANA); var n = CityScenes.person(g, Vec3.atBottomCenterOf(BEFANA), 180, 0, "La Befana", "Chi è stato buono? Vedimmo nu poco."); n.setRosterLook(-1); n.setEmploymentAppearance(NapoliResident.Role.NONNA, 0); n.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        CityScenes.prop(g, "bancarella_presepe", Vec3.atBottomCenterOf(BEFANA).add(2.6, 0, 0), 0);
        n.talk = p -> {
            long today = NapoliBroadcast.day(city); if (today - p.getAttachedOrElse(SOCK, -99L) < 3) { NpcSpeech.say(p, n, Component.literal("'A cazetta t' 'a si' pigliata. L'anno che vene!")); return; }
            p.setAttached(SOCK, today); boolean bad = Carabinieri.isWanted(p) || !p.getAttachedOrElse(SpeedCameras.FINES, List.of()).isEmpty();
            NpcSpeech.say(p, n, Component.literal(bad ? "Cu tutte 'sti guaje e 'sti multe? Craone, figlio mio. E doie caramelle, va'." : "Bravo guaglione! Tiene, ca t' 'o miérete."));
            for (var s : bad ? List.of(new ItemStack(Items.COAL, 8), new ItemStack(Items.COOKIE, 2)) : List.of(new ItemStack(Items.COOKIE, 12), Feste.dish("roccoco"), Feste.dish("struffoli"), new ItemStack(Items.APPLE, 3))) Feste.give(p, s);
            if (!bad) NapoliStreet.credit(p, 10, "gift", "La calza della Befana");
        };
        return g;
    }

    static void register() {
        CityScenes.add(() -> {
            var all = new ArrayList<CityScenes.Spot>(); int n = 0;
            for (var e : Feste.read("bancarelle")) {
                var a = e.getAsJsonArray(); var at = CityScenes.on(a.get(0).getAsDouble(), a.get(1).getAsDouble()); double fx = a.get(2).getAsDouble(), fz = a.get(3).getAsDouble(); int i = n++; if (i % 2 == 1 && i > 12) continue;
                all.add(new CityScenes.Spot("feste_banco_" + i, at, 62, city -> Feste.christmas(city) && NapoliBroadcast.time(city) > 2500 && NapoliBroadcast.time(city) < 16500, city -> new Stall(city, at, fx, fz, i)));
            }
            all.add(new CityScenes.Spot("feste_albero", Vec3.atBottomCenterOf(TREE), 80, Feste::christmas, Tree::new));
            all.add(new CityScenes.Spot("feste_befana", Vec3.atBottomCenterOf(BEFANA), 70, city -> Feste.epiphany(city) && NapoliBroadcast.time(city) < 14000, Natale::befana));
            return all;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(NapoliMap.LEVEL); if (city == null || city.players().isEmpty() || server.getTickCount() % 40 != 17) return; hang(city);
            long day = NapoliBroadcast.day(city); if (NapoliBroadcast.time(city) < 600 && Feste.christmas(city) && thieves(day - 1) && city.getAttachedOrElse(PRESS, -1L) != day) { city.setAttached(PRESS, day); CityPress.report(city, "Cronaca", TREE, "Rubato nella notte l'albero della Galleria Umberto: visti due scooter e parecchie palline."); }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { LIT.values().forEach(l -> l.group.close()); LIT.clear(); });
    }
    private Natale() {}
}
