package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.Mob;

/** Orange boxes on the long straights, announced by a sign as the law wants, and the fines that follow. */
public final class SpeedCameras {
    static final int LIMIT = 50, TOLERANCE = 5, DISCOUNT_DAYS = 5, OVERDUE_DAYS = 10;
    record Fine(int id, long day, String place, int speed, int amount) {
        static final Codec<Fine> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Fine::id), Codec.LONG.fieldOf("day").forGetter(Fine::day), Codec.STRING.fieldOf("place").forGetter(Fine::place),
                Codec.INT.fieldOf("speed").forGetter(Fine::speed), Codec.INT.fieldOf("amount").forGetter(Fine::amount)).apply(i, Fine::new));
        /** thirty per cent less within five days, double when forgotten */
        int due(long today) { return today - day < DISCOUNT_DAYS ? Math.max(1, Math.round(amount * .7f)) : today - day < OVERDUE_DAYS ? amount : amount * 2; }
    }
    static final AttachmentType<List<Fine>> FINES = AttachmentRegistry.<List<Fine>>builder().persistent(Fine.CODEC.listOf()).copyOnDeath().buildAndRegister(Napuli.id("traffic_fines"));

    /** heading = degrees of the carriageway, whose middle lies four metres to one side of the post */
    record Camera(String place, BlockPos at, double sx, double sz) {
        double nx() { return sz; }
        double nz() { return -sx; }
        /** metres along the road and across it */
        double[] local(double x, double z) { double dx = x - at.getX() - .5, dz = z - at.getZ() - .5; return new double[] {dx * sx + dz * sz, dx * nx() + dz * nz()}; }
        boolean sees(double x, double y, double z) { var l = local(x, z); return Math.abs(l[0]) < 7 && l[1] > 0 && l[1] < 16 && Math.abs(y - at.getY()) < 5; }
    }
    private static final class Holder {
        static final List<Camera> ALL = new ArrayList<>();
        static {
            for (var e : PetrolStations.cameras()) {
                var a = e.getAsJsonArray();
                double t = Math.toRadians(a.get(3).getAsInt());
                ALL.add(new Camera(a.get(0).getAsString(), DailyLife.ground(a.get(1).getAsInt(), a.get(2).getAsInt()), Math.sin(t), Math.cos(t)));
            }
        }
    }
    static List<Camera> all() { return Holder.ALL; }

    /** euro for that speed, before discounts; 0 within the tolerance. A third more between 22 and 7. */
    static int amount(int speed, long time) {
        int over = speed - LIMIT - TOLERANCE;
        if (over <= 0) return 0;
        int base = over <= 10 ? 42 : over <= 40 ? 120 : 300;
        int hour = (int) ((Math.floorMod(time, 24000L) / 1000 + 6) % 24);
        return hour >= 22 || hour < 7 ? Math.round(base * 4 / 3f) : base;
    }
    static Fine fine(ServerPlayer p, String place, int speed) {
        int amount = amount(speed, NapoliBroadcast.time(p.level()));
        if (amount == 0) return null;
        var all = new ArrayList<>(p.getAttachedOrElse(FINES, List.of()));
        var fine = new Fine(all.stream().mapToInt(Fine::id).max().orElse(0) + 1, NapoliBroadcast.day(p.level()), place, speed, amount);
        all.add(fine);
        while (all.size() > 24) all.removeFirst();
        p.setAttached(FINES, List.copyOf(all));
        NapoliNotice.show(p, DailyLife.line("Flash! Autovelox di " + place + ": " + speed + " km/h con limite " + LIMIT + ". Multa di " + amount + " €, " + fine.due(fine.day()) + " € se paghi entro " + DISCOUNT_DAYS + " giorni."));
        return fine;
    }
    /** any other fine of the road: no speed on the sheet */
    static Fine ticket(ServerPlayer p, String what, int amount) {
        var all = new ArrayList<>(p.getAttachedOrElse(FINES, List.of())); var fine = new Fine(all.stream().mapToInt(Fine::id).max().orElse(0) + 1, Patente.today(p), what, 0, amount); all.add(fine); while (all.size() > 24) all.removeFirst(); p.setAttached(FINES, List.copyOf(all));
        p.sendSystemMessage(DailyLife.line("Multa: " + what + ", " + amount + " €. Entro " + DISCOUNT_DAYS + " giorni paghi " + fine.due(fine.day()) + " €: /multe.")); return fine;
    }
    static int menu(ServerPlayer p) {
        long today = NapoliBroadcast.day(p.level());
        var rows = new ArrayList<CompanionBoard.Entry>();
        for (var f : p.getAttachedOrElse(FINES, List.of()).reversed()) {
            long age = today - f.day();
            String state = age < DISCOUNT_DAYS ? "Sconto del 30% ancora per " + (DISCOUNT_DAYS - age) + (DISCOUNT_DAYS - age == 1 ? " giorno" : " giorni") : age < OVERDUE_DAYS ? "Importo pieno, raddoppia tra " + (OVERDUE_DAYS - age) + " giorni" : "Scaduta: importo doppio";
            rows.add(new CompanionBoard.Entry(f.place() + (f.speed() > 0 ? " · " + f.speed() + " km/h" : "") + " · paga " + f.due(today) + " €", Hud.date(f.day()) + " · " + state, "multe paga/" + f.id()));
        }
        if (rows.isEmpty()) rows.add(new CompanionBoard.Entry("Nessuna multa da pagare", "Il limite in città è " + LIMIT + " km/h. Gli autovelox sono arancioni e segnalati da un cartello.", ""));
        return CityCompanion.show(p, "multe", "Multe", rows);
    }
    static int pay(ServerPlayer p, int id) {
        var all = new ArrayList<>(p.getAttachedOrElse(FINES, List.of()));
        var f = all.stream().filter(x -> x.id() == id).findFirst().orElse(null);
        if (f == null) return CityCompanion.fail(p, DailyLife.line("Questa multa non c'è più."));
        int due = f.due(NapoliBroadcast.day(p.level()));
        if (NapoliStreet.cash(p) < due) return CityCompanion.fail(p, DailyLife.line("Servono " + due + " €."));
        NapoliStreet.credit(p, -due, "fine", f.place());
        all.remove(f);
        p.setAttached(FINES, List.copyOf(all));
        NapoliNotice.show(p, DailyLife.line("Multa di " + f.place() + " pagata: " + due + " €."));
        return menu(p);
    }

    private static final class Post extends NeighbourGroup {
        final Camera camera;
        Post(ServerLevel city, Camera c) {
            super(city, c.at());
            camera = c;
            prop("autovelox", 0, 0, 0).setYRot(DailyLife.facing(c.sx(), c.sz()));
            DailyLife.solid(city, c.at());
            // the law wants the sign well before the box, on both sides
            for (int way : new int[] {-1, 1}) {
                var spot = sign(city, c, way);
                if (spot == null) continue;
                var d = spot.subtract(c.at());
                prop("autovelox_cartello", d.getX(), d.getY(), d.getZ()).setYRot(DailyLife.facing(c.sx() * way, c.sz() * way));
            }
        }
        /** a free paving cell 45 m before the box, close to the kerb */
        static BlockPos sign(ServerLevel city, Camera c, int way) {
            for (int far = 45; far >= 28; far -= 2) for (double across = 1; across > -5; across -= 1) {
                int x = (int) Math.floor(c.at().getX() + .5 + c.sx() * way * far + c.nx() * across), z = (int) Math.floor(c.at().getZ() + .5 + c.sz() * way * far + c.nz() * across);
                int s = RealMap.get().surface(x, z);
                var p = DailyLife.ground(x, z);
                if (s != RealMap.SIDEWALK && s != RealMap.PLAZA && s != RealMap.GRASS || !city.hasChunkAt(p) || RealMap.get().buildingId(x, z) != 0) continue;
                if (DailyLife.free(city, p) && DailyLife.free(city, p.above()) && DailyLife.free(city, p.above(2))) return p;
            }
            return null;
        }
    }
    private static final Map<Integer, Post> OPEN = new HashMap<>();
    private static final Map<UUID, Long> SEEN = new HashMap<>();
    static boolean open(int i) { return OPEN.containsKey(i); }

    /** true when the box has fired */
    static boolean watch(ServerPlayer p, Camera c) {
        if (!(p.getVehicle() instanceof Mob m) || !VehicleMechanics.supported(m) || m.getControllingPassenger() != p || !c.sees(m.getX(), m.getY(), m.getZ())) return false;
        if (!Fuel.own(m)) return false;
        int speed = VehicleMechanics.of(m).speed();
        long now = p.level().getGameTime();
        if (amount(speed, NapoliBroadcast.time(p.level())) == 0 || now - SEEN.getOrDefault(p.getUUID(), -9999L) < 400) return false;
        SEEN.put(p.getUUID(), now);
        p.level().sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xffffffff), c.at().getX() + .5, c.at().getY() + 1.5, c.at().getZ() + .5, 1, 0, 0, 0, 0);
        p.level().playSound(null, c.at(), SoundEvents.SPYGLASS_USE, SoundSource.BLOCKS, 1.4f, 1.6f);
        fine(p, c.place(), speed);
        Patente.lose(p, Patente.points(speed - LIMIT - TOLERANCE), speed + " km/h con limite " + LIMIT);
        return true;
    }
    static void register() {
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("multe").executes(c -> menu(c.getSource().getPlayerOrException()))
                .then(Commands.argument("azione", StringArgument.greedyString()).executes(c -> {
                    var a = StringArgument.getString(c, "azione").split("/", 2);
                    try { return a.length == 2 && a[0].equals("paga") ? pay(c.getSource().getPlayerOrException(), Integer.parseInt(a[1])) : menu(c.getSource().getPlayerOrException()); }
                    catch (NumberFormatException wrong) { return 0; }
                }))));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { OPEN.clear(); SEEN.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(RealNaples.LEVEL);
            if (city == null || !CityLifeConfig.settings.speedCamerasEnabled) return;
            for (var p : city.players()) if (p.getVehicle() != null) for (var post : OPEN.values()) if (watch(p, post.camera)) break;
            if (server.getTickCount() % 40 != 0) return;
            for (int i = 0; i < all().size(); i++) {
                var c = all().get(i);
                boolean near = city.players().stream().anyMatch(p -> Math.abs(p.getX() - c.at().getX()) < 120 && Math.abs(p.getZ() - c.at().getZ()) < 120);
                if (!near) { var post = OPEN.remove(i); if (post != null) post.close(); }
                else if (!OPEN.containsKey(i) && city.hasChunkAt(c.at()) && city.getBlockState(c.at().below()).isSolid() && DailyLife.free(city, c.at()) && DailyLife.free(city, c.at().above())
                        && city.hasChunkAt(c.at().offset((int) (c.sx() * 46), 0, (int) (c.sz() * 46))) && city.hasChunkAt(c.at().offset((int) (c.sx() * -46), 0, (int) (c.sz() * -46)))) OPEN.put(i, new Post(city, c));
            }
        });
    }
    private SpeedCameras() {}
}
