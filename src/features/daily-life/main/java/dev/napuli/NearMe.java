package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** "Where is the nearest…": the real shops around the player, open ones first, with the way there. */
final class NearMe {
    private static final int REACH = 48;
    private static final Map<String, String> KINDS = new LinkedHashMap<>();
    static {
        String[] all = {"benzinaio", "Benzinaio", "tabacchi", "Tabacchi e ricevitoria", "bar", "Bar", "pizzeria", "Pizzeria", "ristorante", "Ristorante", "alimentari", "Alimentari", "farmacia", "Farmacia",
                "officina", "Officina", "barbiere", "Barbiere", "abbigliamento", "Abbigliamento", "elettronica", "Elettronica", "libreria", "Libreria", "fiori", "Fioraio"};
        for (int i = 0; i < all.length; i += 2) KINDS.put(all[i], all[i + 1]);
    }
    record Spot(String kind, String name, BlockPos at, boolean open) {}

    static Map<String, Spot> around(ServerPlayer p) {
        var best = new HashMap<String, Spot>();
        var here = p.blockPosition();
        long time = NapoliBroadcast.time(p.level());
        int cx = here.getX() >> 4, cz = here.getZ() >> 4;
        for (int x = cx - REACH; x <= cx + REACH; x++) for (int z = cz - REACH; z <= cz + REACH; z++) for (var s : RealMap.get().shops(x, z)) {
            if (!KINDS.containsKey(s.kind())) continue;
            var spot = new Spot(s.kind(), ShopHours.name(s), DailyLife.ground(s.x(), s.z()), ShopHours.isOpen(s.kind(), time));
            best.merge(s.kind(), spot, (a, b) -> better(here, a, b));
        }
        var pump = PetrolStations.nearest(here);
        if (pump != null) best.put("benzinaio", new Spot("benzinaio", pump.name() + " · " + pump.price(), pump.stand(), true));
        return best;
    }
    private static Spot better(BlockPos here, Spot a, Spot b) {
        if (a.open != b.open) return a.open ? a : b;
        return a.at.distSqr(here) <= b.at.distSqr(here) ? a : b;
    }
    static int menu(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city"));
        var found = around(p);
        var rows = new ArrayList<CompanionBoard.Entry>();
        KINDS.forEach((kind, name) -> {
            var s = found.get(kind);
            if (s != null) rows.add(new CompanionBoard.Entry(name + " · " + DailyLife.away(p.blockPosition(), s.at), s.name + (s.open ? "" : " · adesso è chiuso"), "vicino " + kind));
        });
        return CityCompanion.show(p, "vicino", "Vicino a me", rows);
    }
    static int go(ServerPlayer p, String kind) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city"));
        var s = around(p).get(kind);
        if (s == null) return CityCompanion.fail(p, DailyLife.line("Qui intorno non ce n'è."));
        CityCompanion.pin(p, new CityCompanion.Goal("vicino_" + kind, s.at, DailyLife.line(s.name)));
        NapoliNotice.show(p, DailyLife.line(s.name + ": " + DailyLife.away(p.blockPosition(), s.at) + (s.open ? "" : ", ma adesso è chiuso")));
        return 1;
    }
    static void register() {
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("vicino").executes(c -> menu(c.getSource().getPlayerOrException()))
                .then(Commands.argument("cosa", StringArgument.word()).suggests(net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, c, b) -> net.minecraft.commands.suggestions.SuggestionContext.suggest(KINDS.keySet(), b))).executes(c -> go(c.getSource().getPlayerOrException(), StringArgument.getString(c, "cosa"))))));
    }
    private NearMe() {}
}
