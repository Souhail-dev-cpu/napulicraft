package dev.napuli;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Driving schools, family doctors and vets: real offices of the map that had no name of their own. */
final class Uffici {
    record Office(int x, int z, String kind, String name) { BlockPos at() { return DailyLife.ground(x, z); } }
    static final List<Office> ALL = read(); private static final Map<Long, Office> BY_PLACE = new HashMap<>();
    static { for (var o : ALL) BY_PLACE.put((long) o.x << 32 | o.z & 0xffffffffL, o); }
    private static List<Office> read() {
        try (var in = new InputStreamReader(Uffici.class.getResourceAsStream("/data/napuli/uffici.json"), StandardCharsets.UTF_8)) { var l = new ArrayList<Office>(); for (var e : JsonParser.parseReader(in).getAsJsonArray()) { var a = e.getAsJsonArray(); l.add(new Office(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsString(), a.get(3).getAsString())); } return List.copyOf(l); }
        catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    static Office at(int x, int z) { return BY_PLACE.get((long) x << 32 | z & 0xffffffffL); }
    static Office nearest(BlockPos from, String kind) { return ALL.stream().filter(o -> o.kind.equals(kind)).min(Comparator.comparingDouble(o -> Math.hypot(o.x - from.getX(), o.z - from.getZ()))).orElseThrow(); }
    /** the office he is in now, null outside */
    static Office of(ServerPlayer p) { var s = p.level().dimension() == SalesRooms.LEVEL ? SalesRooms.address(p) : null; return s == null ? null : at(s.getX(), s.getZ()); }
    static boolean in(ServerPlayer p, String kind) { var o = of(p); return o != null && o.kind.equals(kind); }
    static CompanionBoard.Entry row(ServerPlayer p, String kind, String title) { var o = nearest(p.blockPosition(), kind); return new CompanionBoard.Entry(title, o.name + (CityCompanion.inCity(p) ? " · " + DailyLife.away(p.blockPosition(), o.at()) : ""), CityCompanion.inCity(p) ? "ufficio " + kind : ""); }
    static int go(ServerPlayer p, String kind) {
        if (!CityCompanion.inCity(p) || ALL.stream().noneMatch(o -> o.kind.equals(kind))) return 0; var o = nearest(p.blockPosition(), kind);
        CityCompanion.pin(p, new CityCompanion.Goal("ufficio_" + kind, o.at(), Component.literal(o.name))); NapoliNotice.show(p, DailyLife.line(o.name + " segnato sul navigatore.")); return 1;
    }
    /** what the person behind the desk does for him; null when it is an ordinary office */
    static boolean open(ServerPlayer p, ShopHours.Front shop) {
        var o = at(shop.street().getX(), shop.street().getZ()); if (o == null) return false;
        return switch (o.kind) { case "medico" -> Salute.doctor(p) > 0; case "guida" -> Patente.school(p) > 0; default -> Animali.vet(p) > 0; };
    }
    static String line(ShopHours.Front shop) {
        var o = at(shop.street().getX(), shop.street().getZ()); return o == null ? ShopKeepers.line(shop.kind()) : switch (o.kind) { case "medico" -> "Trasite. Dicite trentatré e facite nu respiro."; case "guida" -> "'A patente? Prima 'o quiz, po' 'a guida. E niente furbizie."; default -> "Che tene sta criatura? Facitemella vedé."; };
    }
    static void register() {
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(net.minecraft.commands.Commands.literal("ufficio").then(net.minecraft.commands.Commands.argument("quale", net.minecraft.commands.arguments.StringArgument.word()).executes(c -> go(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.StringArgument.getString(c, "quale"))))));
    }
    private Uffici() {}
}
