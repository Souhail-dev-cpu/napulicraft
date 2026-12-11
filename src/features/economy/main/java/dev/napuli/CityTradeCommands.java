package dev.napuli;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class CityTradeCommands {
    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("mestieri")
                .executes(c -> list(c.getSource().getPlayerOrException(), CityTradesCatalog.ids(), 1, "mestieri pagina"))
                .then(Commands.literal("pagina").then(Commands.argument("pagina", IntegerArgument.integer(1))
                        .executes(c -> list(c.getSource().getPlayerOrException(), CityTradesCatalog.ids(),
                                IntegerArgument.getInteger(c, "pagina"), "mestieri pagina"))))
                .then(Commands.literal("cerca").then(Commands.argument("testo", StringArgument.word())
                        .executes(c -> search(c.getSource().getPlayerOrException(), StringArgument.getString(c, "testo"), 1))
                        .then(Commands.argument("pagina", IntegerArgument.integer(1))
                                .executes(c -> search(c.getSource().getPlayerOrException(), StringArgument.getString(c, "testo"),
                                        IntegerArgument.getInteger(c, "pagina"))))))
                .then(Commands.literal("info").then(jobArgument(true)
                        .executes(c -> detail(c.getSource().getPlayerOrException(), StringArgument.getString(c, "mestiere")))))
                .then(Commands.literal("assumi").then(jobArgument(false)
                        .executes(c -> accept(c.getSource(), StringArgument.getString(c, "mestiere")))))
                .then(Commands.literal("contratto").executes(c -> current(c.getSource())))
                .then(Commands.literal("dimettiti").executes(c -> {
                    CityTrades.choose(c.getSource().getPlayerOrException(), null);
                    return CityPlaces.success(c.getSource(), "Contratto chiuso.");
                }))
                .then(Commands.literal("vai").executes(c -> navigate(c.getSource(), false)))
                .then(Commands.literal("magazzino").executes(c -> depot(c.getSource(), 1))
                        .then(Commands.argument("pagina", IntegerArgument.integer(1))
                                .executes(c -> depot(c.getSource(), IntegerArgument.getInteger(c, "pagina")))))
                .then(Commands.literal("vai_magazzino").executes(c -> navigate(c.getSource(), true)))
                .then(Commands.literal("lavora").executes(c -> work(c.getSource())))
                .then(Commands.literal("ritira").then(Commands.argument("oggetto", IdentifierArgument.id())
                        .suggests(SuggestionProviders.serverOnly((server, c, b) -> c.getSource().level() instanceof ServerLevel level
                                ? SuggestionContext.suggest(CityTrades.stock(level).keySet(), b) : b.buildFuture()))
                        .then(Commands.argument("quantita", IntegerArgument.integer(1, 64))
                                .executes(c -> buy(c.getSource(), IdentifierArgument.getId(c, "oggetto").toString(),
                                        IntegerArgument.getInteger(c, "quantita")))))));
    }

    static RequiredArgumentBuilder<CommandSourceStack, String> jobArgument(boolean includeLegacy) {
        return Commands.argument("mestiere", StringArgument.word()).suggests(SuggestionProviders.serverOnly((server, c, b) ->
                SuggestionContext.suggest(CityTradesCatalog.ids().stream()
                        .filter(id -> includeLegacy || CityTradesCatalog.trade(id) != null).limit(
                                b.getRemaining().isEmpty() ? CityPlaces.PAGE_SIZE : 1000), b)));
    }

    private static int search(ServerPlayer player, String query, int page) {
        String text = query.toLowerCase(Locale.ROOT);
        var matches = CityTradesCatalog.ids().stream().filter(id -> id.contains(text)
                || CityTradesCatalog.trade(id) != null && CityTradesCatalog.trade(id).title().toLowerCase(Locale.ROOT).contains(text)).toList();
        return list(player, matches, page, "mestieri cerca " + query);
    }

    static Component name(String id) {
        var trade = CityTradesCatalog.trade(id);
        return trade == null ? CityAdmin.profession(CityTradesCatalog.legacy(id)) : trade.name();
    }

    static Component brief(String id) {
        var trade = CityTradesCatalog.trade(id);
        if (trade != null) return trade.brief();
        var job = CityTradesCatalog.legacy(id);
        return Component.literal(id + " · " + CityProfessions.name(job.category) + " · base " + job.wage + " € · "
                + (CityProfessions.night(job) ? "notturno" : "diurno"));
    }

    static int list(ServerPlayer player, List<String> ids, int page, String navigation) {
        var rows = new ArrayList<CompanionBoard.Entry>();
        int first = first(page, ids.size());
        for (String id : ids.subList(first, Math.min(first + CityPlaces.PAGE_SIZE, ids.size())))
            rows.add(new CompanionBoard.Entry(name(id), brief(id), "mestieri info " + id));
        if (rows.isEmpty()) rows.add(new CompanionBoard.Entry("Nessun mestiere trovato", "", ""));
        pages(rows, first, ids.size(), navigation);
        return CityCompanion.show(player, "mestieri", "Mestieri di Napoli · " + ids.size(), rows);
    }

    static int first(int page, int size) {
        return Math.min(page - 1, Math.max(0, size - 1) / CityPlaces.PAGE_SIZE) * CityPlaces.PAGE_SIZE;
    }

    static void pages(List<CompanionBoard.Entry> rows, int first, int size, String command) {
        int page = first / CityPlaces.PAGE_SIZE;
        if (first > 0) rows.add(new CompanionBoard.Entry("Pagina precedente", "", command + " " + page));
        if (first + CityPlaces.PAGE_SIZE < size)
            rows.add(new CompanionBoard.Entry("Pagina successiva", "", command + " " + (page + 2)));
    }

    private static int detail(ServerPlayer player, String id) {
        var trade = CityTradesCatalog.trade(id);
        var job = CityTradesCatalog.legacy(id);
        if (trade == null && job == null) return CityPlaces.fail(player.createCommandSourceStack(), "Mestiere sconosciuto.");
        var rows = new ArrayList<CompanionBoard.Entry>();
        rows.add(new CompanionBoard.Entry(name(id), brief(id), ""));
        if (trade != null) {
            Component equipment = new ItemStack(trade.equipment()).getHoverName();
            rows.add(new CompanionBoard.Entry(Component.literal("Attrezzatura da portare"), equipment, ""));
            for (var input : trade.requirements())
                rows.add(new CompanionBoard.Entry(Component.literal(trade.supplier() ? "Consegna" : "Materiale"), input.label(), ""));
            for (var container : trade.returns())
                rows.add(new CompanionBoard.Entry(Component.literal("Contenitore restituito"), container.label(), ""));
            rows.add(new CompanionBoard.Entry("Turno", schedule(trade.base()) + " · " + trade.base().site.toShortString(), ""));
            rows.add(new CompanionBoard.Entry("Firma il contratto", "Un lotto retribuito al giorno", "mestieri assumi " + id));
        }
        return CityCompanion.show(player, "mestiere", name(id), rows);
    }

    private static String schedule(NapoliCivicLife.Job job) {
        return CityProfessions.night(job) ? "18:30–04:30, tutti i giorni" : "08:30–16:30, primi 5 giorni del ciclo";
    }

    private static int accept(CommandSourceStack source, String id) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var trade = CityTradesCatalog.trade(id);
        if (!CityCompanion.inCity(player)) return CityPlaces.fail(source, "I contratti si firmano a Napoli.");
        if (trade == null || !trade.enabled(player.level())) return CityPlaces.fail(source, "Contratto non disponibile.");
        CityTrades.choose(player, trade);
        return current(source);
    }

    private static int current(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var contract = CityTrades.contract(player);
        var trade = contract.active();
        if (trade == null) return CityPlaces.fail(source, "Scegli una specializzazione con /mestieri.");
        String status = contract.lastDay() >= NapoliBroadcast.day(player.level()) ? "Lotto completato oggi" : "Lotto da completare";
        var rows = List.of(new CompanionBoard.Entry(trade.name(), trade.brief(), "mestieri info " + trade.id()),
                new CompanionBoard.Entry("Vai al posto di lavoro", trade.base().site.toShortString(), "mestieri vai"),
                new CompanionBoard.Entry("Completa il lotto", status, "mestieri lavora"),
                new CompanionBoard.Entry("Magazzino", "", "mestieri magazzino"));
        return CityCompanion.show(player, "contratto", "Contratto di lavoro", rows);
    }

    private static int navigate(CommandSourceStack source, boolean warehouse) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        if (!CityCompanion.inCity(player)) return CityPlaces.fail(source, "Raggiungi Napoli.");
        var trade = CityTrades.contract(player).active();
        if (!warehouse && trade == null) return CityPlaces.fail(source, "Scegli una specializzazione con /mestieri.");
        var goal = warehouse ? new CityCompanion.Goal("Magazzino dei mestieri", CityTrades.DEPOT)
                : new CityCompanion.Goal("Posto di lavoro", trade.base().site);
        CityCompanion.pin(player, goal);
        return CityPlaces.success(source, "Destinazione impostata · " + goal.position().toShortString());
    }

    private static boolean present(ServerPlayer player, BlockPos site) {
        return CityCompanion.inCity(player) && player.isAlive() && !player.isSpectator() && !Carabinieri.isJailed(player)
                && site.distToCenterSqr(player.position()) <= 64;
    }

    private static int work(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var trade = CityTrades.contract(player).active();
        if (trade == null) return CityPlaces.fail(source, "Scegli una specializzazione con /mestieri.");
        var city = player.level();
        long day = NapoliBroadcast.day(city);
        if (!present(player, trade.base().site)) return CityPlaces.fail(source, "Raggiungi il posto di lavoro con /mestieri vai.");
        if (!CityProfessions.open(trade.base(), NapoliBroadcast.time(city), day))
            return CityPlaces.fail(source, "Il turno è chiuso · " + schedule(trade.base()));
        String error = CityTrades.complete(player, day);
        return error == null ? CityPlaces.success(source, "Lotto depositato. Accreditati " + trade.wage() + " €.") : CityPlaces.fail(source, error);
    }

    private static int depot(CommandSourceStack source, int page) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        if (!CityCompanion.inCity(player)) return CityPlaces.fail(source, "Raggiungi Napoli.");
        var rows = new ArrayList<CompanionBoard.Entry>();
        rows.add(new CompanionBoard.Entry("Vai al magazzino", CityTrades.DEPOT.toShortString(), "mestieri vai_magazzino"));
        var stock = CityTrades.stock(player.level());
        var ids = stock.keySet().stream().filter(id -> {
            var item = CityTradesCatalog.item(id);
            return item != null && item.isEnabled(player.level().enabledFeatures());
        }).sorted().toList();
        int first = first(page, ids.size());
        for (String id : ids.subList(first, Math.min(first + CityPlaces.PAGE_SIZE, ids.size()))) {
            rows.add(new CompanionBoard.Entry(new ItemStack(CityTradesCatalog.item(id)).getHoverName(),
                    Component.literal(stock.get(id) + " disponibili · " + CityTrades.DEPOT_PRICE + " € l'uno"), "mestieri ritira " + id + " 1"));
        }
        pages(rows, first, ids.size(), "mestieri magazzino");
        return CityCompanion.show(player, "magazzino_mestieri", "Magazzino dei mestieri", rows);
    }

    private static int buy(CommandSourceStack source, String id, int quantity) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        if (!present(player, CityTrades.DEPOT)) return CityPlaces.fail(source, "Raggiungi il magazzino con /mestieri vai_magazzino.");
        var item = CityTradesCatalog.item(id);
        if (item == null || !item.isEnabled(player.level().enabledFeatures())) return CityPlaces.fail(source, "Articolo non disponibile.");
        String error = CityTrades.buy(player, item, quantity);
        return error == null ? CityPlaces.success(source, "Merce ritirata · " + quantity * CityTrades.DEPOT_PRICE + " €.") : CityPlaces.fail(source, error);
    }

    private CityTradeCommands() {}
}
