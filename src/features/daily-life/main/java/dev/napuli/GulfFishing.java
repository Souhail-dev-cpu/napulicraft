package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/** A rod on the seafront: the fish of the Gulf with their weight, their hours and the size under which they go back. */
public final class GulfFishing {
    /** grams of the smallest and of the biggest one, centimetres of the big one, smallest size allowed, euro for a kilo, how common; best = hours it prefers */
    enum Fish {
        ALICI(150, 700, 14, 9, 5, 26, ""), CEFALO(200, 2800, 55, 20, 6, 22, "day"), TRIGLIA(60, 600, 32, 11, 14, 16, "day"), SARAGO(120, 1900, 42, 23, 16, 14, "dusk"), ORATA(180, 4200, 62, 20, 18, 9, "day"),
        SPIGOLA(250, 6500, 85, 25, 22, 7, "dusk"), POLPO(350, 4500, 95, 30, 15, 6, "night"), SEPPIA(150, 1600, 35, 12, 13, 8, "night");
        final int light, heavy, length, least, euro, common; final String best;
        Item item;
        Fish(int light, int heavy, int length, int least, int euro, int common, String best) { this.light = light; this.heavy = heavy; this.length = length; this.least = least; this.euro = euro; this.common = common; this.best = best; }
        String id() { return name().toLowerCase(Locale.ROOT); }
        /** a fish twice as long weighs eight times as much */
        int centimetres(int grams) { return (int) Math.round(length * Math.cbrt((double) grams / heavy)); }
        double chance(int hour, boolean rain) {
            boolean dusk = hour >= 5 && hour < 8 || hour >= 18 && hour < 21, night = hour >= 21 || hour < 5;
            double k = best.equals("dusk") && dusk || best.equals("night") && night ? 2.6 : best.equals("day") && !night ? 1.3 : best.equals("night") && !night ? .4 : 1;
            return common * k * (rain && this == SPIGOLA ? 1.7 : 1);
        }
    }
    private static final AttachmentType<Map<String, Integer>> RECORDS = AttachmentRegistry.<Map<String, Integer>>builder().persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath().buildAndRegister(Napuli.id("fishing_records"));
    private static final String GRAMS = "napuli_grams";

    static Fish pick(RandomSource dice, int hour, boolean rain) {
        double sum = 0; for (var f : Fish.values()) sum += f.chance(hour, rain);
        double at = dice.nextDouble() * sum;
        for (var f : Fish.values()) { at -= f.chance(hour, rain); if (at < 0) return f; }
        return Fish.ALICI;
    }
    /** small ones are common, big ones are a story to tell */
    static int grams(Fish f, RandomSource dice) { return (int) Math.round(f.light + (f.heavy - f.light) * Math.pow(dice.nextDouble(), 3.2)); }
    static ItemStack stack(Fish f, int grams) {
        var s = new ItemStack(f.item);
        var tag = new CompoundTag();
        tag.putInt(GRAMS, grams);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        s.set(DataComponents.LORE, new ItemLore(List.of(DailyLife.lore(DailyLife.line(kilos(grams) + (f == Fish.ALICI ? "" : " · " + f.centimetres(grams) + " cm"))), DailyLife.lore(DailyLife.line("Vale " + worth(f, grams) + " € al ristorante o in friggitoria")))));
        return s;
    }
    static Fish of(ItemStack s) { for (var f : Fish.values()) if (s.is(f.item)) return f; return null; }
    static int grams(ItemStack s) { return Math.max(100, s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr(GRAMS, 300)); }
    static int worth(Fish f, int grams) { return Math.max(1, (int) Math.round(grams / 1000. * f.euro)); }
    static String kilos(int grams) { return grams < 1000 ? grams + " g" : String.format(Locale.ITALY, "%.2f kg", grams / 1000.); }

    /** what comes up on the hook; an empty stack when it was too small and went back */
    static ItemStack land(ServerPlayer p, Fish f, int grams) {
        String name = Component.translatable("item.napuli." + f.id()).getString();
        if (f != Fish.ALICI && f.centimetres(grams) < f.least) {
            NapoliNotice.show(p, DailyLife.line(name + " di " + f.centimetres(grams) + " cm: sotto misura (minimo " + f.least + "), torna in mare."));
            return ItemStack.EMPTY;
        }
        var mine = new HashMap<>(p.getAttachedOrElse(RECORDS, Map.of()));
        int old = mine.getOrDefault(f.id(), 0);
        if (grams > old) {
            mine.put(f.id(), grams);
            p.setAttached(RECORDS, Map.copyOf(mine));
        }
        NapoliNotice.show(p, DailyLife.line(name + ", " + kilos(grams) + (old > 0 && grams > old ? ". Il tuo record!" : "")));
        var world = p.level().getServer().overworld();
        var city = new HashMap<>(world.getAttachedOrElse(RECORDS, Map.of()));
        if (grams > city.getOrDefault(f.id(), f.light + (f.heavy - f.light) / 3)) {
            city.put(f.id(), grams);
            world.setAttached(RECORDS, Map.copyOf(city));
            if (p.level().dimension() == RealNaples.LEVEL) CityPress.report(p.level(), "costume", p.blockPosition(), "Pesca " + f.id() + " - " + p.getGameProfile().name() + " tira su " + kilos(grams) + " dal lungomare");
        }
        return stack(f, grams);
    }
    static int sell(ServerPlayer p, ItemStack held) {
        var f = of(held);
        if (f == null) return 0;
        int euro = worth(f, grams(held)) * held.getCount();
        NapoliStreet.credit(p, euro, "fish", kilos(grams(held)) + " " + Component.translatable("item.napuli." + f.id()).getString());
        held.setCount(0);
        return euro;
    }
    static boolean buys(ServerPlayer p, NapoliResident n) {
        String kind = "";
        if (n.level().dimension() == SalesRooms.LEVEL) { var street = SalesRooms.address(p); var shop = street == null ? null : SalesRooms.find(street, null); if (shop != null) kind = shop.kind(); }
        else if (n.shopFront != null) kind = n.shopFront.kind();
        return List.of("ristorante", "friggitoria", "alimentari", "pizzeria").contains(kind);
    }
    static int menu(ServerPlayer p) {
        var mine = p.getAttachedOrElse(RECORDS, Map.of());
        var city = p.level().getServer().overworld().getAttachedOrElse(RECORDS, Map.of());
        var rows = new ArrayList<CompanionBoard.Entry>();
        for (var f : Fish.values()) {
            String when = switch (f.best) { case "dusk" -> "all'alba e al tramonto"; case "night" -> "di notte"; case "day" -> "di giorno"; default -> "a ogni ora"; };
            rows.add(new CompanionBoard.Entry(Component.translatable("item.napuli." + f.id()).append(mine.containsKey(f.id()) ? " · " + kilos(mine.get(f.id())) : " · mai preso"),
                    DailyLife.line("Meglio " + when + " · " + f.euro + " €/kg" + (city.containsKey(f.id()) ? " · record di Napoli " + kilos(city.get(f.id())) : "")), ""));
        }
        return CityCompanion.show(p, "pesca", "Pesca nel Golfo", rows);
    }
    static void register() {
        for (var f : Fish.values()) f.item = DailyLife.item(f.id(), Item::new, new Item.Properties().food(new FoodProperties.Builder().nutrition(2).saturationModifier(.2f).build()));
        LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
            if (!table.is(BuiltInLootTables.FISHING) || context.getLevel().dimension() != RealNaples.LEVEL) return;
            if (!(context.getOptional(LootContextParams.THIS_ENTITY) instanceof FishingHook hook) || !(hook.getPlayerOwner() instanceof ServerPlayer p)) return;
            var dice = context.getRandom();
            float luck = dice.nextFloat();
            // one time in fourteen the Gulf gives back something else: the table of the game decides
            if (luck < .07f) return;
            drops.clear();
            int hour = (int) ((NapoliBroadcast.time(context.getLevel()) / 1000 + 6) % 24);
            var f = pick(dice, hour, context.getLevel().isRaining());
            var got = land(p, f, grams(f, dice));
            if (!got.isEmpty()) drops.add(got);
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(entity instanceof NapoliResident n) || of(player.getItemInHand(hand)) == null) return InteractionResult.PASS;
            if (!(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            if (!buys(p, n)) return InteractionResult.PASS;
            int euro = sell(p, p.getItemInHand(hand));
            NpcSpeech.ambient(p, n, DailyLife.line("Frisco frisco! Teccatélle, " + euro + " euro."));
            NapoliNotice.show(p, DailyLife.line("Pesce venduto: " + euro + " €."));
            return InteractionResult.SUCCESS;
        });
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("pesca").executes(c -> menu(c.getSource().getPlayerOrException()))));
    }
    private GulfFishing() {}
}
