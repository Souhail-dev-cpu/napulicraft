package dev.napuli;

import com.google.gson.*;
import com.mojang.serialization.Codec;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

/** Christmas and New Year in Naples: when they are, what one eats, and the page that tells where things happen. */
final class Feste {
    /** the owner of the world may look at the feasts whenever he likes: "", natale, capodanno, befana, niente */
    static final AttachmentType<String> TRIAL = AttachmentRegistry.<String>builder().persistent(Codec.STRING).buildAndRegister(Napuli.id("feste_prova"));
    static Item BATTERY;

    // ---------------------------------------------------------------- the calendar
    /** the date of the city; with the option on, the one on the wall of whoever is playing counts as well */
    static LocalDate date(ServerLevel city) { return Hud.FIRST_DAY.plusDays(NapoliBroadcast.day(city)); }
    static boolean christmas(LocalDate d) { return d.getMonthValue() == 12 && d.getDayOfMonth() >= 8 || d.getMonthValue() == 1 && d.getDayOfMonth() <= 6; }
    static boolean lastDay(LocalDate d) { return d.getMonthValue() == 12 && d.getDayOfMonth() == 31; }
    static boolean epiphany(LocalDate d) { return d.getMonthValue() == 1 && (d.getDayOfMonth() == 5 || d.getDayOfMonth() == 6); }
    private static boolean on(ServerLevel city, java.util.function.Predicate<LocalDate> what, String... trials) {
        var trial = city.getAttachedOrElse(TRIAL, "");
        if (!trial.isEmpty()) return List.of(trials).contains(trial);
        return what.test(date(city)) || CityLifeConfig.settings.realHolidays && what.test(today());
    }
    private static LocalDate today() { return LocalDate.now(); }
    static boolean christmas(ServerLevel city) { return on(city, Feste::christmas, "natale", "capodanno", "befana"); }
    static boolean lastDay(ServerLevel city) { return on(city, Feste::lastDay, "capodanno"); }
    static boolean epiphany(ServerLevel city) { return on(city, Feste::epiphany, "befana"); }
    /** a year has just begun: from midnight to six of the night after the last day */
    static boolean newYear(ServerLevel city) { return lastDay(city) && NapoliBroadcast.time(city) >= MIDNIGHT; }
    static final int MIDNIGHT = 18000;
    static int year(ServerLevel city) { var d = date(city); return (CityLifeConfig.settings.realHolidays && lastDay(today()) && !lastDay(d) ? today() : d).getYear() + 1; }

    static JsonArray read(String name) {
        try (var in = new InputStreamReader(Feste.class.getResourceAsStream("/data/napuli/" + name + ".json"), StandardCharsets.UTF_8)) { return JsonParser.parseReader(in).getAsJsonArray(); }
        catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    // ---------------------------------------------------------------- the dishes of the vigil and of the last of the year
    private static void dish(String id, int nutrition, float saturation, String line) {
        DailyLife.item(id, Item::new, new Item.Properties().stacksTo(16).food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).alwaysEdible().build())
                .component(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(DailyLife.lore(Component.literal(line))))));
    }
    static ItemStack dish(String id) { return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Napuli.id(id))); }

    static void give(ServerPlayer p, ItemStack s) { NapoliKitchen.give(p, s); }
    static int page(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city"));
        var city = p.level(); var rows = new ArrayList<CompanionBoard.Entry>(); var d = date(city); boolean xmas = christmas(city), last = lastDay(city);
        var next = LocalDate.of(d.getMonthValue() == 12 && d.getDayOfMonth() > 8 && !christmas(d) ? d.getYear() + 1 : d.getYear(), 12, 8);
        rows.add(new CompanionBoard.Entry(xmas ? last ? "Stanotte è Capodanno" : "È tempo di Natale" : "Mancano " + java.time.temporal.ChronoUnit.DAYS.between(d, next) + " giorni all'Immacolata",
                "In città è il " + Hud.date(NapoliBroadcast.day(city)) + ". Le luci restano accese dall'8 dicembre all'Epifania" + (CityLifeConfig.settings.realHolidays ? ", anche quando è Natale sul calendario vero." : "."), ""));
        if (xmas) {
            rows.add(new CompanionBoard.Entry("I presepi di San Gregorio Armeno", "Pastori, corni, dolci e botti · " + DailyLife.away(p.blockPosition(), Natale.STREET), "feste dove presepi"));
            rows.add(new CompanionBoard.Entry("L'albero della Galleria", Natale.stolen(city) ? "Se lo sono rubato un'altra volta! Il Comune ne sta portando uno nuovo." : "I desideri si appendono ai rami · " + DailyLife.away(p.blockPosition(), Natale.TREE), "feste dove albero"));
            for (var t : Tavolata.TABLES) rows.add(new CompanionBoard.Entry(t.name(), (last ? "Cenone" : "Tavolata") + " di vicolo dalle 18:30, poi la tombola · " + DailyLife.away(p.blockPosition(), t.at()), "feste dove " + t.id()));
            rows.add(new CompanionBoard.Entry("Il concerto di Capodanno", (last ? "Stasera dalle 20:30, poi i fuochi su Castel dell'Ovo" : "La sera del 31 dicembre") + " · Piazza del Plebiscito", "feste dove concerto"));
        }
        if (epiphany(city)) rows.add(new CompanionBoard.Entry("La Befana a Piazza Mercato", "La calza si dà una volta sola · " + DailyLife.away(p.blockPosition(), Natale.BEFANA), "feste dove befana"));
        if (owner(p)) for (var t : new String[][] {{"natale", "Prova: Natale", "Accende luci, presepi e tavolate adesso"}, {"capodanno", "Prova: Capodanno", "Stanotte a mezzanotte partono i botti"}, {"befana", "Prova: Befana", "La Befana arriva a Piazza Mercato"}, {"calendario", "Torna al calendario", "Le feste seguono di nuovo la data"}})
            if (!t[0].equals("calendario") || city.hasAttached(TRIAL)) rows.add(new CompanionBoard.Entry(t[1], t[2], "feste prova " + t[0]));
        return CityCompanion.show(p, "feste", "Feste", rows);
    }
    static boolean owner(ServerPlayer p) { var s = p.level().getServer(); return s.isSingleplayerOwner(p.nameAndId()) || net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS.check(p.permissions()); }
    private static int trial(ServerPlayer p, String what) {
        if (!owner(p)) return CityCompanion.fail(p, DailyLife.line("Solo chi ha aperto il mondo può spostare le feste."));
        if (what.equals("calendario")) p.level().removeAttached(TRIAL); else if (List.of("natale", "capodanno", "befana").contains(what)) p.level().setAttached(TRIAL, what); else return 0;
        return page(p);
    }
    private static int where(ServerPlayer p, String id) {
        BlockPos at = switch (id) { case "presepi" -> Natale.STREET; case "albero" -> Natale.TREE; case "concerto" -> Capodanno.STAGE; case "befana" -> Natale.BEFANA; default -> Tavolata.TABLES.stream().filter(t -> t.id().equals(id)).map(Tavolata.Table::at).findFirst().orElse(null); };
        if (at == null || !CityCompanion.inCity(p)) return 0;
        CityCompanion.pin(p, new CityCompanion.Goal("feste_" + id, at, Component.literal("Feste")));
        NapoliNotice.show(p, DailyLife.line("Segnato sul navigatore: " + DailyLife.away(p.blockPosition(), at) + "."));
        return 1;
    }
    static void register() {
        dish("susamielli", 4, .4f, "A forma di esse"); dish("lenticchie_cotechino", 9, .9f, "Più ne mangi, più soldi arrivano");
        BATTERY = DailyLife.item("batteria", Capodanno.BatteryItem::new, new Item.Properties().stacksTo(16).component(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(DailyLife.lore(Component.literal("Poggiala a terra, accendi e scappa"))))));
        Natale.register(); Tavolata.register(); Capodanno.register(); Tombola.register();
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("feste").executes(c -> page(c.getSource().getPlayerOrException()))
                .then(Commands.literal("dove").then(Commands.argument("posto", net.minecraft.commands.arguments.StringArgument.word()).executes(c -> where(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.StringArgument.getString(c, "posto")))))
                .then(Commands.literal("prova").then(Commands.argument("festa", net.minecraft.commands.arguments.StringArgument.word()).executes(c -> trial(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.StringArgument.getString(c, "festa")))))
                .then(Commands.literal("tavola").then(Commands.argument("cosa", net.minecraft.commands.arguments.StringArgument.word()).executes(c -> Tavolata.act(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.StringArgument.getString(c, "cosa")))))
                .then(Commands.literal("banco").then(Commands.argument("cosa", net.minecraft.commands.arguments.StringArgument.word()).executes(c -> Natale.buy(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.StringArgument.getString(c, "cosa")))))));
    }
    private Feste() {}
}
