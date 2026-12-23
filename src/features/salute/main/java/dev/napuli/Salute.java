package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

/** The small ills of every day: a cold after the rain, a stomach after the feast. Nothing kills, everything passes; doctor, chemist and bed make it pass sooner. */
final class Salute {
    enum Ill {
        SANO("Sano come un pesce", "Niente da segnalare.", 0), RAFFREDDORE("Raffreddore", "Starnuti e naso chiuso. Coperto, caldo e sciroppo.", 30000), INFLUENZA("Influenza", "Febbre e ossa rotte. Letto, Tachipirina e brodo.", 42000), INDIGESTIONE("Indigestione", "Hai mangiato troppo. Digestivo, limone e una passeggiata.", 9600), CONGESTIONE("Crampi da bagno", "Il bagno dopo mangiato. Stenditi e aspetta.", 2400);
        final String title, advice; final int lasts; Ill(String title, String advice, int lasts) { this.title = title; this.advice = advice; this.lasts = lasts; }
    }
    private static final AttachmentType<Float> COLD = AttachmentRegistry.<Float>builder().persistent(Codec.FLOAT).buildAndRegister(Napuli.id("salute_freddo")), LOAD = AttachmentRegistry.<Float>builder().persistent(Codec.FLOAT).buildAndRegister(Napuli.id("salute_stomaco"));
    private static final AttachmentType<Integer> ILL = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("salute_male")), LEFT = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("salute_resta")), EASED = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).buildAndRegister(Napuli.id("salute_sollievo"));
    static Item SYRUP, FIZZ, PRESCRIPTION;
    static Ill ill(ServerPlayer p) { return Ill.values()[Math.clamp(p.getAttachedOrElse(ILL, 0), 0, Ill.values().length - 1)]; }
    static int left(ServerPlayer p) { return p.getAttachedOrElse(LEFT, 0); }
    static float cold(ServerPlayer p) { return p.getAttachedOrElse(COLD, 0f); }
    static float load(ServerPlayer p) { return p.getAttachedOrElse(LOAD, 0f); }
    private static void say(ServerPlayer p, String s) { NapoliNotice.show(p, DailyLife.line(s)); }
    static void catches(ServerPlayer p, Ill i) {
        if (ill(p) == Ill.INFLUENZA && i == Ill.RAFFREDDORE || ill(p) == i) return; p.setAttached(ILL, i.ordinal()); p.setAttached(LEFT, i.lasts); p.removeAttached(EASED);
        if (i != Ill.SANO) say(p, i.title + ". " + i.advice + " /salute");
    }
    static void heals(ServerPlayer p) { if (ill(p) == Ill.SANO) return; p.setAttached(ILL, 0); p.setAttached(LEFT, 0); p.removeAttached(EASED); say(p, "Ti è passato tutto."); }

    /** cold that gets into the bones; at a hundred it becomes a cold in the nose */
    static void chill(ServerPlayer p, float much) {
        if (p.isCreative() || p.isSpectator()) return; float now = cold(p) + much * (p.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 1 : .55f); if (cold(p) < 55 && now >= 55) say(p, "Hai i brividi: mettiti al coperto."); if (now >= 100) { now = 0; catches(p, p.getRandom().nextInt(5) == 0 ? Ill.INFLUENZA : Ill.RAFFREDDORE); } p.setAttached(COLD, now);
    }
    static void ate(ServerPlayer p, ItemStack s) {
        var food = s.get(DataComponents.FOOD); if (food == null || p.isCreative()) return; if (s.is(Items.HONEY_BOTTLE) || s.is(Items.MUSHROOM_STEW) || s.is(Items.RABBIT_STEW)) shorten(p, .85f, Ill.RAFFREDDORE, Ill.INFLUENZA);
        float now = load(p) + food.nutrition(); p.setAttached(LOAD, now); if (ill(p) == Ill.INDIGESTIONE) { p.setAttached(LEFT, left(p) + food.nutrition() * 60); return; } if (now > 42 && p.getRandom().nextFloat() < (now - 42) / 55) catches(p, Ill.INDIGESTIONE); else if (now > 36 && now - food.nutrition() <= 36) say(p, "Stai scoppiando: ancora un boccone e ti senti male.");
    }
    private static void shorten(ServerPlayer p, float to, Ill... of) { if (List.of(of).contains(ill(p))) p.setAttached(LEFT, (int) (left(p) * to)); }
    /** what each medicine of the chemist does for the ills of here; true when it was the right one */
    static boolean medicine(ServerPlayer p, String id) {
        var i = ill(p); return switch (id) {
            case "tachipirina", "aspirina", "oki", "moment" -> { if (i != Ill.INFLUENZA && i != Ill.RAFFREDDORE) yield false; p.setAttached(EASED, 7200); shorten(p, .8f, i); say(p, "La febbre scende: per un po' stai meglio."); yield true; }
            case "rinazina" -> { if (i != Ill.RAFFREDDORE) yield false; p.setAttached(EASED, 7200); say(p, "Respiri di nuovo."); yield true; }
            case "gaviscon", "digestivo", "buscopan" -> { if (i != Ill.INDIGESTIONE && i != Ill.CONGESTIONE) yield false; p.setAttached(LOAD, load(p) * .4f); heals(p); yield true; }
            case "sciroppo" -> { if (i != Ill.INFLUENZA && i != Ill.RAFFREDDORE) yield false; shorten(p, .35f, i); p.setAttached(EASED, 4800); say(p, "Lo sciroppo fa effetto: tra poco è passato."); yield true; }
            default -> false;
        };
    }
    static final class Dose extends Item {
        private final String id; Dose(String id, Properties p) { super(p); this.id = id; }
        @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer p) { boolean good = medicine(p, id); p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, .6f, 1.1f); p.getItemInHand(hand).consume(1, p); if (!good) p.sendOverlayMessage(Component.literal("Non ne avevi bisogno, ma male non fa.")); } return InteractionResult.SUCCESS;
        }
    }

    // ---------------------------------------------------------------- symptoms
    private static void second(ServerPlayer p, ServerLevel level) {
        if (p.isCreative() || p.isSpectator() || !p.isAlive()) return; long tick = level.getServer().getTickCount(); int id = p.getId();
        if (CityCompanion.inCity(p)) {
            boolean wet = level.isRainingAt(p.blockPosition().above()) && !p.isPassenger(); int air = Mare.air(level);
            if (wet && air < 20) chill(p, .10f + (20 - air) * .017f); else if (cold(p) > 0 && !p.isInWater()) p.setAttached(COLD, Math.max(0, cold(p) - .11f));
            if (p.isInWater() && load(p) > 26 && RealCoast.sea(p.getBlockX(), p.getBlockZ()) && p.getRandom().nextInt(14) == 0) catches(p, Ill.CONGESTIONE);
        }
        if (load(p) > 0) p.setAttached(LOAD, Math.max(0, load(p) - (p.isSprinting() ? .14f : .08f)));
        var i = ill(p); if (i == Ill.SANO) return; int rest = left(p) - 20; p.setAttached(LEFT, rest); int eased = p.getAttachedOrElse(EASED, 0); if (eased > 0) p.setAttached(EASED, eased - 20); if (rest <= 0) { if (i == Ill.RAFFREDDORE && cold(p) > 40) catches(p, Ill.INFLUENZA); else heals(p); return; }
        switch (i) {
            case RAFFREDDORE -> { if (eased <= 0 && (tick + id * 7L) % 540 < 20) sneeze(p); }
            case INFLUENZA -> { if (eased <= 0) { p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 0, true, false)); p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 0, true, false)); if ((tick + id * 7L) % 900 < 20) sneeze(p); } }
            case INDIGESTIONE -> { p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 0, true, false)); if ((tick + id * 7L) % 700 < 20) { p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 130, 0, true, false)); level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, .8f, .7f); } }
            default -> { p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1, true, false)); if (tick % 300 < 20) p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 110, 0, true, false)); }
        }
    }
    static void sneeze(ServerPlayer p) {
        var level = p.level(); var look = p.getLookAngle(); level.playSound(null, p.blockPosition(), SoundEvents.PANDA_SNEEZE, SoundSource.PLAYERS, .9f, 1.1f); level.sendParticles(ParticleTypes.SNEEZE, p.getX() + look.x * .5, p.getEyeY() - .1, p.getZ() + look.z * .5, 6, .1, .05, .1, .02);
        var near = level.getEntitiesOfClass(NapoliResident.class, p.getBoundingBox().inflate(7), n -> n.isAlive() && !n.isSleeping()); if (!near.isEmpty()) { var n = near.get(p.getRandom().nextInt(near.size())); NpcSpeech.ambient(p, n, Component.literal(new String[] {"Salute!", "Salute e bene!", "Crisce santo!", "Cummuogliate, ca faje pigliá 'a freva a tutte quante!"}[p.getRandom().nextInt(4)])); }
    }

    // ---------------------------------------------------------------- doctor, chemist and the page
    static int doctor(ServerPlayer p) {
        if (!Uffici.in(p, "medico")) return 0; var i = ill(p); var rows = new ArrayList<CompanionBoard.Entry>(); int kg = Physique.kilos(p); float fat = Physique.fat(p);
        rows.add(new CompanionBoard.Entry(i == Ill.SANO ? "Stai benissimo" : "Diagnosi: " + i.title, i == Ill.SANO ? "Cuore, polmoni e pressione a posto. Non pigliate medicine per sport." : i.advice + " Passa da solo in " + minutes(left(p)) + ", con la cura molto prima.", ""));
        rows.add(new CompanionBoard.Entry(i == Ill.SANO ? "Niente ricetta oggi" : "Prendi la ricetta", i == Ill.SANO ? "Se non hai niente non te la può fare" : "La visita non si paga: in farmacia con la ricetta spendi 2 €", i == Ill.SANO ? "" : "salute ricetta"));
        rows.add(new CompanionBoard.Entry("Bilancia: " + kg + " kg", fat > 58 ? "'O dottore scuote 'a capa: meno fritture e na bella passiata ogni juorno." : fat > 34 ? "Nu poco 'e panza. Scale a piedi e niente bis." : fat < 14 ? "Mangiate 'e cchiù, site troppo sicco." : "Peso forma, complimenti.", "")); rows.add(new CompanionBoard.Entry("Stomaco e freddo", "Stomaco pieno al " + Math.min(100, Math.round(load(p) * 2)) + "%, freddo addosso " + Math.round(cold(p)) + "%", ""));
        return CityCompanion.show(p, "medico", "Medico di base", rows);
    }
    private static String minutes(int ticks) { int m = Math.max(1, ticks / 1200); return m + (m == 1 ? " minuto" : " minuti"); }
    private static int prescribe(ServerPlayer p) { if (!Uffici.in(p, "medico") || ill(p) == Ill.SANO) return 0; for (var s : p.getInventory()) if (s.is(PRESCRIPTION)) return CityCompanion.fail(p, DailyLife.line("La ricetta ce l'hai già in tasca.")); NapoliKitchen.give(p, new ItemStack(PRESCRIPTION)); NapoliNotice.show(p, DailyLife.line("Ricetta fatta. La farmacia è quella con la croce verde.")); return doctor(p); }
    private static final Map<String, Integer> SHELF = new LinkedHashMap<>(); static { SHELF.put("sciroppo", 11); SHELF.put("digestivo", 6); SHELF.put("tachipirina", 6); SHELF.put("rinazina", 6); SHELF.put("gaviscon", 7); }
    private static Item stock(String id) { return id.equals("sciroppo") ? SYRUP : id.equals("digestivo") ? FIZZ : Pharmacy.Medicine.valueOf(id.toUpperCase(Locale.ROOT)).item; }
    private static ItemStack script(ServerPlayer p) { for (var s : p.getInventory()) if (s.is(PRESCRIPTION)) return s; return ItemStack.EMPTY; }
    private static boolean chemist(ServerPlayer p) { var a = p.level().dimension() == SalesRooms.LEVEL ? SalesRooms.address(p) : null; var s = a == null ? null : SalesRooms.find(a, null); return s != null && s.kind().equals("farmacia"); }
    static int pharmacy(ServerPlayer p) {
        if (!chemist(p)) return 0; boolean script = !script(p).isEmpty(); var rows = new ArrayList<CompanionBoard.Entry>(); var i = ill(p);
        rows.add(new CompanionBoard.Entry(script ? "Hai la ricetta: 2 € invece del prezzo pieno" : i == Ill.SANO ? "Buongiorno, dicite" : "Che brutta cera: " + i.title.toLowerCase(Locale.ROOT), script ? "Vale per una medicina" : i.advice, ""));
        for (var e : SHELF.entrySet()) rows.add(new CompanionBoard.Entry(stock(e.getKey()).getDefaultInstance().getHoverName().getString() + " · " + (script ? 2 : e.getValue()) + " €", switch (e.getKey()) { case "sciroppo" -> "Raffreddore e influenza passano in un terzo del tempo"; case "digestivo", "gaviscon" -> "Mette a posto lo stomaco"; case "tachipirina" -> "Fa scendere la febbre per sei minuti"; default -> "Ferma gli starnuti per sei minuti"; }, "salute compra " + e.getKey()));
        return CityCompanion.show(p, "farmacia", "Farmacia · in tasca " + NapoliStreet.cash(p) + " €", rows);
    }
    private static int buy(ServerPlayer p, String id) { if (!chemist(p) || !SHELF.containsKey(id)) return 0; var script = script(p); int cost = script.isEmpty() ? SHELF.get(id) : 2; if (NapoliStreet.cash(p) < cost) return CityCompanion.fail(p, DailyLife.line("Ti servono " + cost + " €.")); if (!script.isEmpty()) script.shrink(1); NapoliStreet.credit(p, -cost, "pharmacy", "Farmacia"); NapoliKitchen.give(p, stock(id).getDefaultInstance()); return pharmacy(p); }
    static int page(ServerPlayer p) {
        var i = ill(p); var rows = new ArrayList<CompanionBoard.Entry>(); rows.add(new CompanionBoard.Entry(i.title, i == Ill.SANO ? "Stomaco pieno al " + Math.min(100, Math.round(load(p) * 2)) + "%, freddo addosso " + Math.round(cold(p)) + "%" : i.advice + " Ancora " + minutes(left(p)) + ".", ""));
        rows.add(Uffici.row(p, "medico", "Medico di base")); rows.add(new CompanionBoard.Entry("Pelle", Aspetto.skin(p) + (Aspetto.creamed(p) ? ", con la crema addosso" : ""), "")); rows.add(new CompanionBoard.Entry("Peso: " + Physique.kilos(p) + " kg", "Tutto il resto sul fisico", "corpo"));
        rows.add(new CompanionBoard.Entry("Come non ammalarsi", "Copriti la testa se piove, non mangiare tre pizze di fila, niente bagno a stomaco pieno. Una dormita dimezza tutto.", "")); return CityCompanion.show(p, "salute", "Salute", rows);
    }
    static void register() {
        SYRUP = DailyLife.item("sciroppo", x -> new Dose("sciroppo", x), new Item.Properties().stacksTo(16).component(DataComponents.LORE, new ItemLore(List.of(DailyLife.lore(Component.literal("Per tosse, raffreddore e influenza")))))); FIZZ = DailyLife.item("digestivo", x -> new Dose("digestivo", x), new Item.Properties().stacksTo(16).component(DataComponents.LORE, new ItemLore(List.of(DailyLife.lore(Component.literal("Dopo il cenone è un miracolo")))))); PRESCRIPTION = DailyLife.item("ricetta", Item::new, new Item.Properties().stacksTo(1).component(DataComponents.LORE, new ItemLore(List.of(DailyLife.lore(Component.literal("In farmacia: medicina a 2 €"))))));
        Uffici.register(); EntitySleepEvents.STOP_SLEEPING.register((e, at) -> { if (e instanceof ServerPlayer p && ill(p) != Ill.SANO && p.level().getOverworldClockTime() % 24000 < 3000) { shorten(p, .5f, ill(p)); say(p, "La dormita ti ha fatto bene."); } });
        ServerTickEvents.END_SERVER_TICK.register(server -> { if (server.getTickCount() % 20 == 14) for (var p : server.getPlayerList().getPlayers()) second(p, p.level()); });
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("salute").executes(c -> page(c.getSource().getPlayerOrException())).then(Commands.literal("ricetta").executes(c -> prescribe(c.getSource().getPlayerOrException()))).then(Commands.literal("compra").then(Commands.argument("medicina", net.minecraft.commands.arguments.StringArgument.word()).executes(c -> buy(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.StringArgument.getString(c, "medicina")))))));
    }
    private Salute() {}
}
