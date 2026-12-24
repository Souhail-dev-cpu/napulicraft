package dev.napuli;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Naples at 1:1, from Nisida to Pietrarsa and up to Scampia: shared by both travel commands. */
public final class RealNaples {
    private RealNaples() {}

    // Both sides choose the same geometry at startup. The saved blocks never change.
    static final boolean SMOOTH = Boolean.getBoolean("napuli.smoothCity");
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, Napuli.id("napoli_reale"));
    static final AttachmentType<GlobalPos> BACK = AttachmentRegistry.<GlobalPos>builder().persistent(GlobalPos.CODEC)
            .copyOnDeath().buildAndRegister(Napuli.id("napoli_reale_return"));

    /** where to arrive (x, z) and which way to look */
    public record Stop(int x, int z, float yaw) {}
    public static final Map<String, Stop> STOPS = new LinkedHashMap<>();
    static {
        STOPS.put("plebiscito", new Stop(10, 3, 57));
        STOPS.put("palazzo_reale", new Stop(20, -2, -123));
        STOPS.put("san_carlo", new Stop(60, -222, -30));
        STOPS.put("galleria", new Stop(77, -226, 180));
        STOPS.put("maschio_angioino", new Stop(312, -318, -60));
        STOPS.put("castel_dell_ovo", new Stop(-66, 728, 0));
        STOPS.put("toledo", new Stop(-8, -420, 180));
        STOPS.put("quartieri_spagnoli", new Stop(-70, -560, 90));
        STOPS.put("municipio", new Stop(250, -430, 60));
        STOPS.put("lungomare", new Stop(-120, 660, -90));
        STOPS.put("duomo", new Stop(884, -1859, 0));
        STOPS.put("san_gregorio_armeno", new Stop(766, -1592, 0));
        STOPS.put("piazza_del_gesu", new Stop(261, -1236, 0));
        STOPS.put("piazza_dante", new Stop(143, -1458, 0));
        STOPS.put("garibaldi", new Stop(1844, -1848, 0));
        STOPS.put("centro_direzionale", new Stop(2771, -2649, 0));
        STOPS.put("piazza_mercato", new Stop(1550, -1236, 0));
        STOPS.put("sanita", new Stop(-17, -2638, 0));
        STOPS.put("capodimonte", new Stop(160, -3440, 0));
        STOPS.put("sant_elmo", new Stop(-699, -824, 0));
        STOPS.put("vomero", new Stop(-1423, -902, 0));
        STOPS.put("piazza_amedeo", new Stop(-1044, -111, 0));
        STOPS.put("mergellina", new Stop(-2451, 768, 0));
        STOPS.put("posillipo", new Stop(-5483, 3607, 0));
        STOPS.put("nisida", new Stop(-7041, 4375, 0));
        STOPS.put("maradona", new Stop(-4455, 768, 0));
        STOPS.put("bagnoli", new Stop(-6915, 2549, 0));
        STOPS.put("camaldoli", new Stop(-4767, -2371, 0));
        STOPS.put("scampia", new Stop(-809, -7024, 0));
        STOPS.put("secondigliano", new Stop(1381, -6356, 0));
        STOPS.put("poggioreale", new Stop(3992, -3128, 0));
        STOPS.put("ponticelli", new Stop(6856, -1737, 0));
        STOPS.put("san_giovanni", new Stop(4919, 212, 0));
        STOPS.put("redazione_golfo",new Stop(248,-306,180));
        STOPS.put("redazione_vicolo",new Stop(904,-818,180));
        STOPS.put("porto",new Stop(536,114,0));
        STOPS.put("sala_giochi", new Stop(GameHall.X + GameHall.WIDE + 6, GameHall.Z + 27, 90));
        STOPS.put("pietrarsa", new Stop(6308, 1714, 0));
        for (var site : SeniorClubs.SITES)
            STOPS.put(site.id(), new Stop(site.at().getX(),site.at().getZ()+6,180));
    }

    static void register() {
        RealFacadeBlock.register();
        RealGround.register();
        RealDecor.register();
        ShopHours.register();
        RoadWorks.register();
        CityPress.register();
        HarbourRescue.register();
        SeniorClubs.register();
        GameHall.register();
        DailyLife.register();
        SalesRooms.register();
        RealNaplesGenerator.register();
        // the plan of the next kilometre is opened before anybody gets there
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTING.register(server -> RealMap.warm());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 7) return;
            for (var p : server.getPlayerList().getPlayers()) if (p.level().dimension() == LEVEL) RealMap.get().ahead(p.getX(), p.getZ(), 620);
        });
        StreetFurniture.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> {
            var real = Commands.literal("reale").executes(c -> visit(c.getSource().getPlayerOrException(), "plebiscito"))
                    .then(Commands.literal("esci").executes(c -> NapoliMap.leave(c.getSource().getPlayerOrException())));
            for (var place : STOPS.keySet()) real.then(Commands.literal(place).executes(c -> visit(c.getSource().getPlayerOrException(), place)));
            dispatcher.register(Commands.literal("napoli").then(real)
                    .then(Commands.literal("giornale").executes(c->CityPress.open(c.getSource().getPlayerOrException(),0)))
                    .then(Commands.literal("meteo").executes(c->CityPress.open(c.getSource().getPlayerOrException(),2))));
        });
    }

    public static int visit(ServerPlayer player, String place) {
        if (Carabinieri.isJailed(player) || Carabinieri.restrained(player)) {
            player.sendOverlayMessage(Component.translatable("napuli.prison.custody"));
            return 0;
        }
        if (player.level().dimension()==SalesRooms.LEVEL) return SalesRooms.exit(player,false)?1:0;
        if (PrisonCampus.inside(player.level())) return PrisonCampus.exitVisitor(player) ? 1 : 0;
        ServerLevel city = player.level().getServer().getLevel(LEVEL);
        var stop = STOPS.get(place);
        if (city == null || stop == null) {
            NapoliNotice.show(player, Component.translatable("napuli.city.unavailable"));
            return 0;
        }
        var at = landing(city, stop);
        if (at == null) {
            NapoliNotice.show(player, Component.translatable("napuli.city.unavailable"));
            return 0;
        }
        var origin = GlobalPos.of(player.level().dimension(), player.blockPosition());
        if (!player.teleportTo(city, at.getX() + .5, at.getY(), at.getZ() + .5, Set.of(), stop.yaw(), 0, true)) return 0;
        NapoliMap.rememberOrigin(player, origin);
        NapoliNotice.show(player, Component.translatable("napuli.real.welcome", Component.translatable("napuli.real.place." + place)));
        return 1;
    }

    static BlockPos arrival(Stop stop) {
        var at = landing(null, stop);
        if (at == null) throw new IllegalArgumentException("No street near " + stop);
        return at;
    }

    // The map cannot see street furniture or edits made after generation.
    static BlockPos landing(ServerLevel city, Stop stop) {
        var map = RealMap.get();
        for (int r = 0; r <= 48; r++) for (int dx = -r; dx <= r; dx++) {
            int stride = Math.abs(dx) == r ? 1 : 2*r;
            for (int dz = -r; dz <= r; dz += stride) {
                int x = stop.x() + dx, z = stop.z() + dz;
                if (!map.inside(x,z) || map.buildingId(x,z)!=0 || map.surface(x,z)==RealMap.SEA) continue;
                var at = new BlockPos(x, RealNaplesGenerator.SEA + map.ground(x,z) + 1, z);
                if (city == null || NapoliMap.safeStanding(city,at)) return at;
            }
        }
        return null;
    }
}
