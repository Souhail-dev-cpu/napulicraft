package dev.napuli;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/** The petrol stations of the real city (OpenStreetMap), each on the nearest level forecourt. Self service, price by the litre. */
public final class PetrolStations {
    private static final int[] PRICES = {1729, 1719, 1739};
    private static final String[] BRANDS = {"Vesuvio Petroli", "Partenope", "Sirena Gas"};
    /** at = middle of the kerb side of the forecourt, out = towards the road */
    record Station(int id, BlockPos at, Direction out, int wide) {
        BlockPos cell(int along, int back) { var side = out.getClockWise(); return at.relative(side, along).relative(out.getOpposite(), back); }
        BlockPos stand() { return at; }
        BlockPos pumps() { return cell(0, 2); }
        String name() { return BRANDS[Math.floorMod(id * 7, 3)]; }
        /** thousandths of a euro for a litre, the same number as on the totem of the brand */
        int milli() { return PRICES[Math.floorMod(id * 7, 3)]; }
        String price() { return euro(milli()) + "/l"; }
    }
    public static String euro(int milli) { return String.format(Locale.ITALY, "%.3f €", milli / 1000.); }

    private static final class Holder {
        static final List<Station> ALL = new ArrayList<>();
        static final JsonObject ROOT;
        static {
            try (var in = new InputStreamReader(PetrolStations.class.getResourceAsStream("/data/napuli/strada.json"), StandardCharsets.UTF_8)) { ROOT = JsonParser.parseReader(in).getAsJsonObject(); }
            catch (IOException e) { throw new UncheckedIOException(e); }
            for (var e : ROOT.getAsJsonArray("stations")) {
                var a = e.getAsJsonArray();
                ALL.add(new Station(ALL.size(), DailyLife.ground(a.get(0).getAsInt(), a.get(1).getAsInt()), new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}[a.get(2).getAsInt()], a.get(3).getAsInt()));
            }
        }
    }
    static List<Station> all() { return Holder.ALL; }
    static JsonArray cameras() { return Holder.ROOT.getAsJsonArray("cameras"); }
    static Station nearest(BlockPos at) { return all().stream().min(Comparator.comparingDouble(s -> s.at().distSqr(at))).orElse(null); }
    static Station station(BlockPos at) { var s = nearest(at); return s != null && s.pumps().distSqr(at) < 100 ? s : null; }

    // ---------------------------------------------------------------- what stands there
    private static final class Forecourt extends NeighbourGroup {
        final Station station;
        Forecourt(ServerLevel city, Station s) {
            super(city, s.pumps());
            station = s;
            float yaw = DailyLife.facing(s.out().getStepX(), s.out().getStepZ());
            prop("distributore_" + Math.floorMod(s.id() * 7, 3), 0, 0, 0).setYRot(yaw);
            var totem = s.cell(-(s.wide() >> 1), 0).subtract(s.pumps());
            prop("totem_benzina_" + Math.floorMod(s.id() * 7, 3), totem.getX(), 0, totem.getZ()).setYRot(yaw);
            for (int u = -2; u <= 2; u++) for (int y = 0; y < 2; y++) DailyLife.solid(city, s.cell(u, 2).above(y));
            DailyLife.solid(city, s.cell(-(s.wide() >> 1), 0));
            if (s.wide() > 7) {
                String[] names = {"Gennaro", "Ciro", "Salvatore", "Pasquale", "Enzo", "Carmine"};
                String[] lines = {"Pieno, dottò? Ccà ce sta 'o self, è cchiù ccunveniente.", "Verde o gasolio? Pe' sbaglià ce vo' n'attimo.", "'A benzina è aumentata n'ata vota…", "Ve controllo l'olio? È gratis, ma 'o cafè è gradito."};
                keeper = actor(s.cell(3, 2), s.out().toYRot(), NapoliResident.Role.PASSERBY, s.id(), names[s.id() % names.length], lines[s.id() % lines.length]); keeper.setRosterLook(RosterAppearance.look(0, s.id() * 2));
                walker = new PumpWalker(keeper, s);
            }
        }

        // ---------------------------------------------------------------- the attendant at work
        NapoliResident keeper; PumpWalker walker;
        FuelService service; PumpCustomer client;
        /** the player's vehicle that has just stopped, and for how long; who has already been asked */
        private Mob waiting; private int stopped, asked, next = 200;
        private boolean told;
        /** a player on shift takes the place of the attendant */
        ServerPlayer player() { return PumpJob.worker(station.id()); }
        LivingEntity worker() { var p = player(); return p != null ? p : keeper != null && keeper.isAlive() ? keeper : null; }
        void serve(ServerPlayer p, Mob vehicle, int euro) {
            double room = (1 - VehicleMechanics.of(vehicle).fuel()) * Fuel.tank(vehicle);
            service = new FuelService(level, station, vehicle, worker(), p, null, euro, room);
            tell(p, player() != null ? "Ci pensa " + player().getGameProfile().name() + ". Resta fermo qui." : "Ci pensa " + keeper.getName().getString() + ". Resta fermo qui.");
            if (player() != null) tell(player(), p.getGameProfile().name() + " chiede " + (euro == 0 ? "il pieno" : euro + " €") + ".");
        }
        @Override void tick() {
            super.tick();
            var p = player();
            if (keeper != null) { boolean off = p != null; if (keeper.isInvisible() != off) { keeper.setInvisible(off); keeper.setCustomNameVisible(!off); if (off) { var post = net.minecraft.world.phys.Vec3.atBottomCenterOf(station.cell(3, 2)); keeper.setPos(post); } } }
            if (client != null) { client.tick(); if (client.gone) { client.close(); client = null; next = 160 + level.getRandom().nextInt(300); } }
            if (service != null) {
                if (!service.self && service.worker != worker() && !service.finished) { service.close(); service = null; told = false; }
                else {
                    if (service.self) { if (!service.finished && age % (service.flowing ? 2 : 10) == 0) service.customer.sendOverlayMessage(DailyLife.line(service.task())); }
                    else if (p == null && walker != null) service.work(walker);
                    else if (p != null && age % 10 == 0 && !service.finished && !service.flowing) p.sendOverlayMessage(DailyLife.line(service.task()));
                    else if (p != null && service.flowing && age % 2 == 0) p.sendOverlayMessage(DailyLife.line(service.task()));
                    if (!service.tick()) { service.close(); service = null; told = false; if (client != null && client.parked() && client.waited > 12) client.leaving = true; }
                }
                return;
            }
            if (client != null && client.parked() && worker() != null) {
                if (!told) { told = true; PumpJob.say(client.driver, client.euro == 0 ? "Famme 'o pieno, pe' piacere." : "Miettece " + client.euro + " euro, grazie."); }
                if (client.waited > 12) service = new FuelService(level, station, client.vehicle, worker(), null, client.driver, client.euro, client.room);
                return;
            }
            if (client != null && client.parked() && client.waited > 600) client.leaving = true;
            if (worker() == null) return;
            boolean busy = attend();
            if (client == null && !busy && --next <= 0) {
                next = 300;
                if (level.players().stream().anyMatch(q -> q.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(at)) < 60 * 60) && level.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(at).inflate(7, 3, 7), VehicleMechanics::supported).isEmpty())
                    client = PumpCustomer.arrive(level, station, level.getRandom());
            }
        }
        /** goes to the window of a player who has stopped; true while somebody is here to be asked */
        private boolean attend() {
            Mob here = null; ServerPlayer who = null;
            for (var q : level.players()) if (q.getVehicle() instanceof Mob m && q.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(at)) < 81 && vehicle(q, at) == m && VehicleMechanics.of(m).stationary() && VehicleMechanics.of(m).fuel() < .96f) { here = m; who = q; }
            if (here != waiting) { waiting = here; stopped = 0; asked = 0; }
            if (here == null) { if (player() == null && walker != null) { var post = net.minecraft.world.phys.Vec3.atBottomCenterOf(station.cell(3, 2)); walker.to(post, post.add(station.out().getStepX(), 0, station.out().getStepZ()), null); } return false; }
            if (++stopped < 15 || player() != null || walker == null) return true;
            var look = new FuelService(level, station, here, keeper, who, null, 0, 1);
            if (walker.to(look.atWindow(), who.position(), look) && asked++ == 0) {
                PumpJob.say(keeper, "Bongiorno! Faccio 'o pieno?");
                tell(who, "Clicca su " + keeper.getName().getString() + " per farti servire, o sulla pompa per il self.");
            }
            return true;
        }
        @Override void close() {
            if (service != null) service.close();
            if (client != null) client.close();
            super.close();
        }
    }
    /** the service this player is busy with, on shift or for himself */
    static FuelService doing(ServerPlayer p) { for (var f : OPEN.values()) if (f.service != null && f.service.worker == p) return f.service; return null; }
    static void hurry(int id, boolean bike) { var f = OPEN.get(id); dismiss(id); PumpCustomer.next = bike ? 1 : 2; f.client = PumpCustomer.arrive(f.level, f.station, f.level.getRandom()); PumpCustomer.next = 0; Napuli.LOGGER.info("[REALTEST] customer {}", f.client == null ? "has no way in" : "comes"); }
    static void dismiss(int id) { var f = OPEN.get(id); if (f.service != null) f.service.close(); f.service = null; f.told = false; if (f.client != null) f.client.close(); f.client = null; f.next = 2000; }
    static PumpCustomer client(int id) { return OPEN.get(id).client; }
    static FuelService service(int id) { var f = OPEN.get(id); return f == null ? null : f.service; }
    static boolean expected(net.minecraft.world.entity.Entity e) { return e.tickCount == 0 && ARRIVING; }
    /** true while a customer is being put on the road: any other one is left over from before */
    static boolean ARRIVING;
    static void tell(ServerPlayer p, String text) { NapoliNotice.show(p, DailyLife.line(text)); }
    static boolean askAttendant(ServerPlayer p, net.minecraft.world.entity.Entity e) {
        for (var f : OPEN.values()) if (f.keeper == e) { if (f.player() == null) view(p, f.station, true); return true; }
        return false;
    }
    private static boolean attended(Station s) { var f = OPEN.get(s.id()); return f != null && f.worker() != null; }
    private static String attendant(Station s) { var f = OPEN.get(s.id()); return !attended(s) ? "" : f.player() != null ? f.player().getGameProfile().name() : f.keeper.getName().getString(); }
    private static final Map<Integer, Forecourt> OPEN = new HashMap<>();
    /** paving under the pumps and nothing in the way */
    static boolean clear(ServerLevel city, Station s) {
        for (int u = -3; u <= 3; u++) for (int v = 0; v < 4; v++) {
            if (!city.getBlockState(s.cell(u, v).below()).isSolid()) return false;
            for (int y = 0; y < 5; y++) if (!DailyLife.free(city, s.cell(u, v).above(y))) return false;
        }
        return true;
    }
    private static boolean loaded(ServerLevel city, Station s) { return city.hasChunkAt(s.cell(-5, 0)) && city.hasChunkAt(s.cell(5, 4)) && city.hasChunkAt(s.cell(5, 0)) && city.hasChunkAt(s.cell(-5, 4)); }
    static boolean open(int id) { return OPEN.containsKey(id); }

    // ---------------------------------------------------------------- the pump
    public record View(BlockPos at, String brand, int milli, int vehicle, String name, float fuel, float tank, int cash, String attendant, boolean served) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Napuli.id("pump_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> { b.writeBlockPos(v.at); b.writeUtf(v.brand); b.writeVarInt(v.milli); b.writeVarInt(v.vehicle); b.writeUtf(v.name); b.writeFloat(v.fuel); b.writeFloat(v.tank); b.writeVarInt(v.cash); b.writeUtf(v.attendant); b.writeBoolean(v.served); },
                b -> new View(b.readBlockPos(), b.readUtf(64), b.readVarInt(), b.readVarInt(), b.readUtf(64), b.readFloat(), b.readFloat(), b.readVarInt(), b.readUtf(64), b.readBoolean()));
        @Override public Type<View> type() { return TYPE; }
    }
    /** litres into a vehicle, or a full jerrycan when there is no vehicle */
    public record Fill(BlockPos at, int vehicle, float litres) implements CustomPacketPayload {
        public static final Type<Fill> TYPE = new Type<>(Napuli.id("pump_fill"));
        static final StreamCodec<RegistryFriendlyByteBuf, Fill> CODEC = StreamCodec.of((b, v) -> { b.writeBlockPos(v.at); b.writeVarInt(v.vehicle); b.writeFloat(v.litres); }, b -> new Fill(b.readBlockPos(), b.readVarInt(), b.readFloat()));
        @Override public Type<Fill> type() { return TYPE; }
    }
    /** let somebody else do it: whole euro, 0 = full */
    public record Serve(BlockPos at, int vehicle, int euro, boolean self) implements CustomPacketPayload {
        public static final Type<Serve> TYPE = new Type<>(Napuli.id("pump_serve"));
        static final StreamCodec<RegistryFriendlyByteBuf, Serve> CODEC = StreamCodec.of((b, v) -> { b.writeBlockPos(v.at); b.writeVarInt(v.vehicle); b.writeVarInt(v.euro); b.writeBoolean(v.self); }, b -> new Serve(b.readBlockPos(), b.readVarInt(), b.readVarInt(), b.readBoolean()));
        @Override public Type<Serve> type() { return TYPE; }
    }
    static boolean serve(ServerPlayer p, Station s, Mob v, int euro, boolean self) {
        var f = OPEN.get(s.id());
        if (f == null || !self && f.worker() == null || euro < 0 || euro > 200 || !p.isAlive() || p.isSpectator() || Carabinieri.isJailed(p)) return false;
        if (v == null || v != vehicle(p, s.pumps()) || !VehicleMechanics.of(v).stationary()) { tell(p, "Ferma il mezzo accanto alla pompa."); return false; }
        if (f.service != null) { tell(p, "Un attimo: sta servendo un altro cliente."); return false; }
        if (!self && f.worker() == p) { tell(p, "Sei tu di turno: usa il self."); return false; }
        if (VehicleMechanics.of(v).fuel() > .97f) { tell(p, "Il serbatoio è già pieno."); return false; }
        if (NapoliStreet.cash(p) < 1) { tell(p, "Non hai contanti."); return false; }
        if (self) {
            if (p.isPassenger()) p.stopRiding();
            f.service = new FuelService(p.level(), s, v, p, p, null, euro, (1 - VehicleMechanics.of(v).fuel()) * Fuel.tank(v));
            tell(p, "Self service: togli il tappo, prendi la pistola, infilala. Tutto col tasto destro.");
        } else f.serve(p, v, euro);
        return true;
    }
    public static final int SERVED_EXTRA = FuelService.EXTRA;
    static final int CAN_PRICE = 3;
    public static int cost(double litres, int milli) { return (int) Math.ceil(litres * milli / 1000 - .005); }

    static Mob vehicle(ServerPlayer p, BlockPos pumps) {
        if (p.getVehicle() instanceof Mob m && Fuel.uses(m) && m.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pumps)) < 64) return m;
        return p.level().getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(pumps).inflate(7, 3, 7), m -> VehicleMechanics.supported(m) && Fuel.uses(m) && m.isAlive()
                && (m instanceof CityVehicle c ? c.isOwner(p) : p.getUUID().equals(m.getAttached(ScooterGarage.OWNER)))).stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(p))).orElse(null);
    }
    static int view(ServerPlayer p, Station s) { return view(p, s, false); }
    static int view(ServerPlayer p, Station s, boolean served) {
        var v = vehicle(p, s.pumps());
        ServerPlayNetworking.send(p, new View(s.at(), s.name(), s.milli(), v == null ? -1 : v.getId(), v == null ? "" : v instanceof Motorino ? "Motorino" : "Automobile",
                v == null ? 0 : VehicleMechanics.of(v).fuel(), v == null ? 0 : Fuel.tank(v), NapoliStreet.cash(p), attendant(s), served && attended(s)));
        return 1;
    }
    /** euro paid, or 0 when nothing could be sold */
    static int fill(ServerPlayer p, Station s, Mob v, float litres) {
        if (!p.isAlive() || p.isSpectator() || Carabinieri.isJailed(p) || !Float.isFinite(litres) || p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(s.pumps())) > 100) return 0;
        int milli = s.milli();
        if (v == null) {
            int price = cost(Fuel.CAN, milli) + CAN_PRICE;
            if (NapoliStreet.cash(p) < price) { NapoliNotice.show(p, DailyLife.line("Una tanica piena costa " + price + " €.")); return 0; }
            if (!p.getInventory().add(new ItemStack(Fuel.CAN_ITEM))) { NapoliNotice.show(p, DailyLife.line("Non hai posto per la tanica.")); return 0; }
            NapoliStreet.credit(p, -price, "fuel", s.name());
            p.level().playSound(null, s.pumps(), SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, .8f, .8f);
            return price;
        }
        var m = VehicleMechanics.of(v);
        if (v != vehicle(p, s.pumps()) || !m.stationary()) { NapoliNotice.show(p, DailyLife.line("Ferma il mezzo accanto alla pompa.")); return 0; }
        double room = (1 - m.fuel()) * Fuel.tank(v), wanted = Math.min(Math.max(0, litres), room);
        wanted = Math.min(wanted, NapoliStreet.cash(p) * 1000. / milli);
        if (wanted < .05) return 0;
        int price = Math.min(NapoliStreet.cash(p), cost(wanted, milli));
        m.fuel(room - wanted < .06 ? 1 : (float) (m.fuel() + wanted / Fuel.tank(v)));
        NapoliStreet.credit(p, -price, "fuel", s.name());
        p.level().playSound(null, s.pumps(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, .5f, 1.3f);
        NapoliNotice.show(p, DailyLife.line(String.format(Locale.ITALY, "%.2f litri, %d €. Serbatoio al %d%%.", wanted, price, Math.round(m.fuel() * 100))));
        return price;
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(View.TYPE, View.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Fill.TYPE, Fill.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Serve.TYPE, Serve.CODEC);
        PumpJob.register();
        ServerPlayNetworking.registerGlobalReceiver(Serve.TYPE, (f, ctx) -> {
            var p = ctx.player(); var s = CityCompanion.inCity(p) ? station(f.at()) : null;
            if (s != null) serve(p, s, p.level().getEntity(f.vehicle()) instanceof Mob m && VehicleMechanics.supported(m) ? m : null, f.euro(), f.self());
        });
        ServerPlayNetworking.registerGlobalReceiver(Fill.TYPE, (f, ctx) -> {
            var p = ctx.player();
            var s = CityCompanion.inCity(p) ? station(f.at()) : null;
            if (s == null) return;
            // vehicles are filled by hand, gun and all: from the screen only the jerrycan
            if (f.vehicle() < 0) fill(p, s, null, f.litres());
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || level.dimension() != RealNaples.LEVEL || !level.getBlockState(hit.getBlockPos()).is(Blocks.BARRIER)) return InteractionResult.PASS;
            var s = station(hit.getBlockPos());
            if (s == null || s.pumps().distSqr(hit.getBlockPos()) > 9) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p && !PumpJob.pump(p, s)) view(p, s);
            return InteractionResult.SUCCESS;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> OPEN.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(RealNaples.LEVEL);
            if (city == null) return;
            if (server.getTickCount() % 40 == 0) {
                var wanted = new HashSet<Integer>();
                if (!city.players().isEmpty()) for (var s : all()) if (city.players().stream().anyMatch(p -> Math.abs(p.getX() - s.at().getX()) < 110 && Math.abs(p.getZ() - s.at().getZ()) < 110)) wanted.add(s.id());
                OPEN.entrySet().removeIf(e -> { if (wanted.contains(e.getKey()) && e.getValue().level == city) return false; e.getValue().close(); return true; });
                for (int id : wanted) if (!OPEN.containsKey(id)) { var s = all().get(id); if (loaded(city, s) && clear(city, s)) OPEN.put(id, new Forecourt(city, s)); }
            }
            OPEN.values().forEach(NeighbourGroup::tick);
        });
    }
    private PetrolStations() {}
}
