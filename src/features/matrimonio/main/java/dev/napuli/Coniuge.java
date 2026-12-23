package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.Vec3;

/** Coming home to somebody: she cooks, she watches the telly, she sleeps, and she remembers when one did not turn up for dinner. */
final class Coniuge {
    static final class Home extends NeighbourGroup {
        final NapoliMergellina.House house; final CityLivingHomes.Furniture doing; final NapoliResident who; private final CityGestures.Gesture hands;
        Home(ServerPlayer p, NapoliMergellina.House h, CityLivingHomes.Furniture f, Amore.Love l) {
            super(p.level(), CityLivingHomes.use(h, f).stand()); house = h; doing = f; var u = CityLivingHomes.use(h, f); float yaw = CityScenes.yaw(u.block().getX() - u.stand().getX(), u.block().getZ() - u.stand().getZ()); who = actor(u.stand(), yaw, l.who(), 0, l.name(), "Sî turnato!"); who.talk = q -> { if (Amore.of(q) != null && q == p) menu(p); else NpcSpeech.say(q, who, Component.literal("Trase, trase! 'O vuo' 'nu café?")); };
            hands = switch (f) { case STOVE -> CityGestures.Gesture.STIR; case SINK -> CityGestures.Gesture.WASH; case WARDROBE -> CityGestures.Gesture.PACK; default -> CityGestures.Gesture.NONE; }; if (f == CityLivingHomes.Furniture.BED) { var s = level.getBlockState(u.block()); who.startSleeping(s.getBlock() instanceof BedBlock && s.getValue(BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.FOOT ? u.block().relative(s.getValue(BedBlock.FACING)) : u.block()); }
            if (f == CityLivingHomes.Furniture.TV) CityLivingHomes.points(h).stream().filter(q -> q.furniture() == CityLivingHomes.Furniture.SOFA && q.room() == u.room()).findFirst().or(() -> CityLivingHomes.points(h).stream().filter(q -> q.furniture() == CityLivingHomes.Furniture.SOFA).findFirst()).ifPresent(q -> CityMovement.sitAt(who, q.block()));
        }
        @Override void tick() { age++; if (hands != CityGestures.Gesture.NONE && age % 90 == 10) who.animate(hands, 80); }
        @Override void close() { CityMovement.stand(who); if (who.isSleeping()) who.stopSleeping(); super.close(); }
    }
    private static final Map<UUID, Home> HOME = new HashMap<>();
    static Home home(ServerPlayer p) { return HOME.get(p.getUUID()); }
    static void gone(ServerPlayer p) { var h = HOME.remove(p.getUUID()); if (h != null) h.close(); }

    /** what she is at, at that hour; nothing when she is out at work */
    static CityLivingHomes.Furniture at(long t) { return t < 1200 ? CityLivingHomes.Furniture.SINK : t < 2200 ? CityLivingHomes.Furniture.STOVE : t < 7500 ? null : t < 9500 ? CityLivingHomes.Furniture.WARDROBE : t < 12000 ? CityLivingHomes.Furniture.TV : t < 14500 ? CityLivingHomes.Furniture.STOVE : t < 16500 ? CityLivingHomes.Furniture.TV : CityLivingHomes.Furniture.BED; }
    static boolean mine(ServerPlayer p, NapoliMergellina.House h) { return NapoliProperties.owns(p, h) || CityHousingFinance.tenant(p.level(), h.id(), p.getUUID()) || StarterHomes.inside(p, p.blockPosition()); }
    static void second(ServerPlayer p) {
        var l = Amore.of(p); if (l == null || !l.married()) { gone(p); return; } var city = p.level(); long today = NapoliBroadcast.day(city);
        if (l.seen() < today) { boolean first = l.seen() < 0; l = l.saw(today); if (!first && l.stage() == Amore.MARRIED) { l = l.mood(l.dinner() >= today - 1 ? -2 : -7); if (l.mood() <= 4) { l = l.stage(Amore.LEFT); NapoliNotice.show(p, DailyLife.line(l.name() + " ha fatto la valigia: è tornata da mammà. /amore per farti perdonare.")); } else if (l.mood() < 25) NapoliNotice.show(p, DailyLife.line(l.name() + " sta 'nguttata: stasera cena a casa.")); else if (l.mood() >= 40) NapoliStreet.credit(p, 10, "wedding", l.name() + " ha messo la sua parte per la spesa"); } Amore.set(p, l); }
        var h = l.stage() == Amore.MARRIED ? CityLivingHomes.at(p.blockPosition()) : null; if (h != null && !mine(p, h)) h = null; var f = at(NapoliBroadcast.time(city)); var had = home(p);
        if (had != null && (h == null || !had.house.equals(h) || f != had.doing || !had.who.isAlive())) { gone(p); had = null; } if (h == null || f == null || had != null) return;
        var spot = f; if (CityLivingHomes.points(h).stream().noneMatch(u -> u.furniture() == spot)) return; var made = new Home(p, h, f, l); HOME.put(p.getUUID(), made);
        if (f != CityLivingHomes.Furniture.BED) { made.who.animate(CityGestures.Gesture.WAVE, 40); NpcSpeech.say(p, made.who, Component.literal(l.mood() < 25 ? "Ah. Sî turnato." : f == CityLivingHomes.Furniture.STOVE && NapoliBroadcast.time(city) > 11000 ? "Sî turnato! Lávate 'e mmane, ca è quase pronto." : "Bentornato, ammó.")); }
    }
    private static CompanionBoard.Entry row(String a, String b, String c) { return new CompanionBoard.Entry(a, b, c); }
    static int menu(ServerPlayer p) {
        var l = Amore.of(p); var h = home(p); if (l == null || h == null) return Amore.page(p); long today = Amore.today(p), t = NapoliBroadcast.time(p.level()); boolean supper = t >= 11500 && t < 16500, ate = l.dinner() == today; var rows = new ArrayList<CompanionBoard.Entry>();
        rows.add(row(ate ? "Avete già cenato" : "Cenate insieme", ate ? "E ha fatto pure il dolce" : supper ? "Oggi: " + supper(today).getHoverName().getString() : "Si cena dalle 17:30 alle 22:30", ate || !supper ? "" : "amore casa_cena")); rows.add(row("Come è andata oggi?", l.chat() == today ? "Ne avete già parlato" : "Racconta e ascolta", l.chat() == today ? "" : "amore casa_parla"));
        rows.add(row("Un bacio", "Non si nega mai", "amore casa_bacio")); rows.add(row("Portale i fiori", Amore.held(p, Amore.BOUQUET).isEmpty() ? "Il fioraio li fa a " + Amore.FLOWERS + " €" : "Senza motivo: è il motivo migliore", Amore.held(p, Amore.BOUQUET).isEmpty() ? "" : "amore casa_fiori")); rows.add(row("Uscite, viaggi e tutto il resto", "Umore " + l.mood() + " su 100", "amore"));
        return CityCompanion.show(p, "casa_insieme", l.name() + " · a casa", rows);
    }
    private static final String[] SUPPER = {"gatto_patate", "salsiccia_friarielli", "pizza", "sartu_riso", "spaghetti_vongole", "minestra_maritata", "baccala_napoletana"};
    static ItemStack supper(long day) { return Feste.dish(SUPPER[Math.floorMod((int) day, SUPPER.length)]); }
    private static final String[] DAY = {"'A signora d' 'o terzo piano ha allagato 'e scale n'ata vota.", "Aggio visto a mammà: dice ca sî dimagrito. Nun è overo.", "'O sinnaco ha 'nchiuso n'ata strada. Doie ore int' 'o traffico!", "'A figlia 'e Carmela se sposa. E nuje simmo già invitate.", "Aggio truvato 'nu parcheggio 'e primma botta. Joca 'e nummere!", "Niente 'e che. Ma mo ca staje ccà, è 'na bella jurnata."};
    static int act(ServerPlayer p, String what) {
        var l = Amore.of(p); var h = home(p); if (l == null || h == null || h.who.distanceToSqr(p) > 49) return CityCompanion.fail(p, DailyLife.line("Avvicinati.")); var city = p.level(); long today = Amore.today(p), t = NapoliBroadcast.time(city);
        switch (what) {
            case "cena" -> { if (l.dinner() == today || t < 11500 || t >= 16500) return menu(p); Amore.set(p, l.ate(today).mood(12)); NapoliKitchen.give(p, supper(today)); h.who.animate(CityGestures.Gesture.EAT, 80); NpcSpeech.say(p, h.who, Component.literal("Magna, ca se fa friddo. E stuta 'stu telefono!")); Amore.heart(city, h.who.position(), 4); return 1; }
            case "parla" -> { if (l.chat() == today) return menu(p); Amore.set(p, l.spoke(today).mood(5)); NpcSpeech.say(p, h.who, Component.literal(DAY[Math.floorMod((int) today, DAY.length)])); h.who.animate(CityGestures.Gesture.TEACH, 60); return 1; }
            case "bacio" -> { if (l.mood() < 15) { NpcSpeech.say(p, h.who, Component.literal("Nun è aria.")); return 0; } if (l.chat() != today) Amore.set(p, l.mood(1)); Amore.heart(city, h.who.position(), 7); city.playSound(null, h.who.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, .7f, 1.4f); return 1; }
            case "fiori" -> { var f = Amore.held(p, Amore.BOUQUET); if (f.isEmpty()) return menu(p); f.shrink(1); Amore.set(p, l.mood(15)); h.who.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Amore.BOUQUET)); h.who.animate(CityGestures.Gesture.HAPPY, 70); NpcSpeech.say(p, h.who, Component.literal("E che hê cumbinato? ...Ah, niente? Allora viene ccà.")); Amore.heart(city, h.who.position(), 8); return 1; }
            default -> { return menu(p); }
        }
    }
    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(s -> { boolean now = s.getTickCount() % 20 == 9; if (now) { HOME.entrySet().removeIf(e -> { if (s.getPlayerList().getPlayer(e.getKey()) != null) return false; e.getValue().close(); return true; }); for (var p : s.getPlayerList().getPlayers()) if (p.isAlive() && p.level().dimension().equals(NapoliMap.LEVEL)) second(p); else gone(p); } HOME.values().forEach(Home::tick); });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { HOME.values().forEach(Home::close); HOME.clear(); });
    }
    private Coniuge() {}
}
