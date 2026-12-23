package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The ground of the Campi Flegrei, that goes up and down and now and then knocks: how strong it is depends on where one stands. Nothing ever breaks, but people come out in their slippers. */
public final class Bradisismo {
    /** seconds of the day and place of a shock; magnitudes are in tenths */
    record Shock(long day, int time, int tenths, int x, int z, int depth) {
        static final Codec<Shock> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(Shock::day), Codec.INT.fieldOf("time").forGetter(Shock::time), Codec.INT.fieldOf("m").forGetter(Shock::tenths), Codec.INT.fieldOf("x").forGetter(Shock::x), Codec.INT.fieldOf("z").forGetter(Shock::z), Codec.INT.fieldOf("depth").forGetter(Shock::depth)).apply(i, Shock::new));
        double m() { return tenths / 10.; } String size() { return tenths / 10 + "," + tenths % 10; }
    }
    /** what the player's screen does */
    public record Shake(float strength, int ticks) implements CustomPacketPayload {
        public static final Type<Shake> TYPE = new Type<>(Napuli.id("scossa")); static final StreamCodec<RegistryFriendlyByteBuf, Shake> CODEC = StreamCodec.of((b, v) -> { b.writeFloat(v.strength); b.writeVarInt(v.ticks); }, b -> new Shake(b.readFloat(), b.readVarInt()));
        @Override public Type<Shake> type() { return TYPE; }
    }
    private static final AttachmentType<List<Shock>> PAST = AttachmentRegistry.<List<Shock>>builder().persistent(Shock.CODEC.listOf()).buildAndRegister(Napuli.id("scosse"));
    private static final Holder<SoundEvent> RUMBLE = Nozze.sound("citta.boato"), THUMP = Nozze.sound("citta.colpo");
    /** the Solfatara, west of the last street of the map */
    static final int X = -8600, Z = 900; static final double FELT = 2, HARD = 4.6;

    /** how it is felt at that distance: about the degree of the Mercalli scale */
    static double felt(double magnitude, double metres, double depth) { double km = Math.hypot(metres, depth) / 1000; return 1.5 * magnitude + 1.5 - 3.5 * Math.log10(Math.max(1, km)); }
    static double felt(Shock s, double x, double z) { return felt(s.m(), Math.hypot(x - s.x, z - s.z), s.depth); }
    static String words(double i) { return i < 2 ? "non avvertita" : i < 3 ? "appena avvertita" : i < 4 ? "avvertita da molti" : i < 5 ? "avvertita da tutti" : i < 6 ? "forte, gente in strada" : "molto forte"; }
    /** many small ones, few that count, never more than the strongest of these years */
    static int tenths(net.minecraft.util.RandomSource dice) { return (int) Math.round(Math.min(46, 12 - 7.5 * Math.log(Math.max(1e-6, dice.nextDouble())))); }
    static Shock roll(ServerLevel city, int tenths) { var d = city.getRandom(); return new Shock(NapoliBroadcast.day(city), (int) NapoliBroadcast.time(city), tenths, X + d.nextInt(3600) - 900, Z + d.nextInt(2600) - 1100, 1600 + d.nextInt(1700)); }

    private record Wave(ServerPlayer p, Shock s, int at) {} private static final List<Wave> COMING = new ArrayList<>();
    private static final class Under { final ServerPlayer p; final double i; int left; boolean told, safe, hit; Under(ServerPlayer p, double i, int left) { this.p = p; this.i = i; this.left = left; } } private static final Map<UUID, Under> SHAKING = new HashMap<>();
    static boolean shaking(ServerPlayer p) { return SHAKING.containsKey(p.getUUID()); }
    static List<Shock> past(ServerLevel city) { return city.getAttachedOrElse(PAST, List.of()); }

    static void strike(ServerLevel city, Shock s) {
        var l = new ArrayList<>(past(city)); l.addFirst(s); while (l.size() > 14) l.removeLast(); city.setAttached(PAST, List.copyOf(l)); int now = city.getServer().getTickCount();
        for (var p : city.players()) { double i = felt(s, p.getX(), p.getZ()); if (i >= FELT) COMING.add(new Wave(p, s, now + (int) (Math.hypot(p.getX() - s.x, p.getZ() - s.z) / 3400 * 20))); }
        double centre = felt(s, 0, 0), bagnoli = felt(s, -5200, 900); if (bagnoli >= 3.4) CityPress.report(city, "Campi Flegrei", new BlockPos(-5200, 65, 900), "Scossa di magnitudo " + s.size() + ": " + (centre >= 4.6 ? "gente in strada fino al centro" : centre >= 3 ? "avvertita anche in centro" : "sentita a Bagnoli e Fuorigrotta"));
    }
    private static void arrive(Wave w) {
        var p = w.p; if (!p.isAlive() || p.hasDisconnected() || !CityCompanion.inCity(p)) return; double i = felt(w.s, p.getX(), p.getZ()); if (i < FELT) return; int ticks = (int) (50 + Math.min(6, i - 1) * 32); float k = (float) Math.clamp((i - 1.4) / 5.4, .08, 1);
        SHAKING.put(p.getUUID(), new Under(p, i, ticks)); ServerPlayNetworking.send(p, new Shake(k, ticks)); var seed = p.getRandom().nextLong();
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(i >= 4 ? RUMBLE : THUMP, SoundSource.AMBIENT, p.getX(), p.getY(), p.getZ(), .35f + k * 2, i >= 4 ? 1 : .8f, seed)); if (i >= 5) p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(THUMP, SoundSource.AMBIENT, p.getX(), p.getY(), p.getZ(), 1.6f, 1, seed));
        LATER.put(p.getUUID(), new Note(p, w.s, p.level().getServer().getTickCount() + ticks + 60)); if (i >= 4.3) People.out(p, i);
    }
    /** the message of the observatory comes when it is already over, like the real one */
    private record Note(ServerPlayer p, Shock s, int at) {} private static final Map<UUID, Note> LATER = new HashMap<>();

    /** under a lintel, a table or in the open: the only three places the Protezione Civile likes */
    static boolean safe(ServerPlayer p) { return shelter(p.level(), p.blockPosition(), p.isCrouching()); }
    static boolean indoors(ServerLevel l, BlockPos at) { for (int y = 2; y < 12; y++) if (l.getBlockState(at.above(y)).isSolid()) return true; return false; }
    static boolean shelter(ServerLevel l, BlockPos at, boolean crouched) {
        if (!indoors(l, at)) { for (var d : Direction.Plane.HORIZONTAL) for (int k = 1; k <= 3; k++) if (l.getBlockState(at.relative(d, k).above(2)).isSolid()) return false; return true; }
        for (var d : new Direction[] {Direction.EAST, Direction.SOUTH}) if (wall(l, at.relative(d)) && wall(l, at.relative(d.getOpposite())) || l.getBlockState(at).getBlock() instanceof DoorBlock) return true; var over = l.getBlockState(at.above()); return crouched && !over.isAir() && !over.getCollisionShape(l, at.above()).isEmpty();
    }
    private static boolean wall(ServerLevel l, BlockPos b) { return l.getBlockState(b).isSolid() && l.getBlockState(b.above()).isSolid(); }

    private static void under(Under u) {
        var p = u.p; var l = p.level(); u.left--; boolean in = indoors(l, p.blockPosition()); if (u.i >= 3 && in && u.left % 6 == 0) l.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SMOOTH_QUARTZ.defaultBlockState()), p.getX(), p.getY() + 2.6, p.getZ(), 3 + (int) u.i, 2.2, .1, 2.2, 0);
        if (u.i < HARD) return; if (safe(p)) u.safe = true; if (!u.told) { u.told = true; NapoliNotice.show(p, DailyLife.line(in ? "Scossa forte! Nel vano di una porta, sotto un muro portante o accovacciato sotto un tavolo. Niente scale." : "Scossa forte! Allontanati da palazzi, lampioni e balconi.")); }
        if (u.left == 24 && !u.hit) { u.hit = true; boolean now = safe(p); if (!now && !p.isCreative() && !p.isSpectator() && l.getRandom().nextInt(3) == 0) { l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BRICKS.defaultBlockState()), p.getX(), p.getY() + 2, p.getZ(), 26, .3, .3, .3, .1); l.playSound(null, p.blockPosition(), SoundEvents.DECORATED_POT_SHATTER, SoundSource.BLOCKS, 1, .7f); if (p.getHealth() > 5) p.hurtServer(l, l.damageSources().generic(), 3); NapoliNotice.show(p, DailyLife.line("Un calcinaccio in testa: la prossima volta riparati.")); } else if (now) p.sendOverlayMessage(Component.literal("Al riparo: hai fatto la cosa giusta")); }
    }

    // ---------------------------------------------------------------- everybody down
    static final class People extends NeighbourGroup {
        private static final String[] SAY = {"L'hê sentuta?! S'è mossa pure 'a credenza!", "Io 'ncopp' nun ce torno, dormo int' 'a machina.", "Signò, 'o gas l'avite chiuso?", "Era chella 'e 'na vota, tale e quale all'Ottantaquattro.", "'E ccriature! Addó stanno 'e ccriature?", "'O lampadario pareva 'na campana!", "Mo guardo ncopp' 'o telefono quant'era.", "Nun ve mettite sott' 'e balcune!", "So' scesa cu 'e ciabatte, guardate ccà.", "Quatto secunde. A me me so' parute n'anno."}; int life = 20 * 170;
        People(ServerLevel l, BlockPos at, int n) {
            super(l, at); var map = RealMap.get(); var dice = l.getRandom(); for (int k = 0, tries = 0; k < n && tries < 220; tries++) { double a = dice.nextDouble() * Math.PI * 2, r = 2 + dice.nextDouble() * 11, x = at.getX() + .5 + Math.cos(a) * r, z = at.getZ() + .5 + Math.sin(a) * r; int bx = (int) Math.floor(x), bz = (int) Math.floor(z), s = map.surface(bx, bz); if (map.buildingId(bx, bz) != 0 || s == RealMap.SEA || s == RealMap.TRAM || s == RealMap.ROAD) continue; var v = CityScenes.on(x, z); if (Math.abs(v.y - at.getY()) > 4 || !l.getBlockState(BlockPos.containing(v)).isAir()) continue; boolean near = false; for (var o : people) near |= o.position().distanceToSqr(v) < 1.4; if (near) continue; var p = CityScenes.person(this, v, dice.nextFloat() * 360, dice.nextInt(900), "Gente in strada", SAY[k % SAY.length]); k++; }
            for (int k = 0; k < people.size(); k++) { var a = people.get(k); var b = people.stream().filter(o -> o != a).min(Comparator.comparingDouble(o -> o.distanceToSqr(a))).orElse(null); if (b != null) { float y = CityScenes.yaw(b.getX() - a.getX(), b.getZ() - a.getZ()); a.setYRot(y); a.setYBodyRot(y); a.setYHeadRot(y); } a.animate(k % 3 == 0 ? CityGestures.Gesture.PHONE_CALL : k % 3 == 1 ? CityGestures.Gesture.SHOUT : CityGestures.Gesture.SHOW_PHONE, 120); }
        }
        @Override void tick() { age++; if (people.isEmpty()) return; var dice = level.getRandom(); if (age % 55 == 12) say(dice.nextInt(people.size()), SAY[dice.nextInt(SAY.length)], dice.nextBoolean() ? CityGestures.Gesture.SHOUT : CityGestures.Gesture.WAVE); if (age % 90 == 70) people.get(dice.nextInt(people.size())).animate(dice.nextBoolean() ? CityGestures.Gesture.PHONE_CALL : CityGestures.Gesture.SHOW_PHONE, 90); }
        /** down where the street is, even when he is on the fourth floor */
        static void out(ServerPlayer p, double i) { var l = p.level(); for (var g : OUT) if (g.at.distSqr(p.blockPosition()) < 40 * 40) { ((People) g).life = 20 * 170; return; } var at = spot(p.getX(), p.getZ()); if (at != null && OUT.size() < 6) OUT.add(new People(l, at, i >= 5.2 ? 16 : 9)); }
        static BlockPos spot(double x, double z) { var map = RealMap.get(); for (int r = 0; r < 60; r += 2) for (int k = 0; k < 20; k++) { int bx = (int) Math.floor(x + r * Math.cos(k * Math.PI / 10)), bz = (int) Math.floor(z + r * Math.sin(k * Math.PI / 10)), s = map.surface(bx, bz); if (map.buildingId(bx, bz) == 0 && (s == RealMap.PLAZA || s == RealMap.SIDEWALK || s == RealMap.BASOLI || s == RealMap.PARK_PATH)) return DailyLife.ground(bx, bz); } return null; }
    }
    private static final List<NeighbourGroup> OUT = new ArrayList<>();
    static List<NeighbourGroup> out() { return OUT; }

    // ---------------------------------------------------------------- the page
    /** wide open ground where the neighbourhood meets */
    private static final String[] AREAS = {"plebiscito", "municipio", "dante", "garibaldi", "vanvitelli", "tecchio", "mostra", "villa_comunale", "medaglie", "carlo_iii", "mercato", "sannazaro", "scampia", "soccavo", "pianura", "ponticelli", "virgiliano"};
    static NapoliAtlas.Place area(double x, double z) { return Arrays.stream(AREAS).map(NapoliAtlas::find).filter(Objects::nonNull).min(Comparator.comparingDouble(a -> Math.hypot(a.x() - x, a.z() - z))).orElseThrow(); }
    private static CompanionBoard.Entry row(String a, String b, String c) { return new CompanionBoard.Entry(a, b, c); }
    static int page(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city")); var city = p.level(); var rows = new ArrayList<CompanionBoard.Entry>(); var a = area(p.getX(), p.getZ()); rows.add(row("Area di attesa: " + a.name(), DailyLife.away(p.blockPosition(), a.arrival()) + " · è lì che ci si ritrova dopo una scossa forte", "bradisismo area"));
        for (var s : past(city)) rows.add(row("M " + s.size() + " · " + Hud.date(s.day) + " " + Hud.clock(s.time), "Campi Flegrei, a " + String.format(Locale.ITALY, "%.1f", s.depth / 1000.) + " km di profondità · qui " + words(felt(s, p.getX(), p.getZ())), "")); if (past(city).isEmpty()) rows.add(row("Nessuna scossa registrata", "'O terreno saglie e scenne, ma chiano chiano", ""));
        rows.add(row("Durante la scossa", "In casa: vano di una porta, muro portante o sotto un tavolo. In strada: lontano da palazzi e lampioni", "")); rows.add(row("Dopo", "Chiudi il gas, niente ascensore, scendi con calma e vai all'area di attesa", "")); if (Feste.owner(p)) rows.add(row("Prova: scossa da 4,4", "Solo per chi gestisce il mondo", "bradisismo prova44")); return CityCompanion.show(p, "bradisismo", "Bradisismo · Campi Flegrei", rows);
    }
    private static int act(ServerPlayer p, String what) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city")); if (what.equals("area")) { var a = area(p.getX(), p.getZ()); CityCompanion.pin(p, new CityCompanion.Goal("area_attesa", a.arrival(), Component.literal("Area di attesa · " + a.name()))); return 1; }
        if (what.startsWith("prova") && Feste.owner(p)) { int t; try { t = Integer.parseInt(what.substring(5)); } catch (NumberFormatException e) { return 0; } strike(p.level(), roll(p.level(), Math.clamp(t, 10, 46))); return 1; } return page(p);
    }
    static void tick(net.minecraft.server.MinecraftServer server) {
        var city = server.getLevel(NapoliMap.LEVEL); int now = server.getTickCount(); if (city == null) return;
        if (now % 1200 == 600 && !city.players().isEmpty() && CityLifeConfig.settings.earthquakes && city.getRandom().nextFloat() < .08f) strike(city, roll(city, tenths(city.getRandom())));
        for (var it = COMING.iterator(); it.hasNext(); ) { var w = it.next(); if (now >= w.at) { it.remove(); arrive(w); } } for (var it = SHAKING.values().iterator(); it.hasNext(); ) { var u = it.next(); if (u.left <= 0 || u.p.hasDisconnected() || !u.p.isAlive()) it.remove(); else under(u); }
        for (var it = LATER.values().iterator(); it.hasNext(); ) { var n = it.next(); if (now < n.at) continue; it.remove(); if (!n.p.hasDisconnected()) NapoliNotice.show(n.p, DailyLife.line("Osservatorio: scossa di magnitudo " + n.s.size() + " alle " + Hud.clock(n.s.time) + ", Campi Flegrei, profondità " + String.format(Locale.ITALY, "%.1f", n.s.depth / 1000.) + " km.")); }
        for (var it = OUT.iterator(); it.hasNext(); ) { var g = (People) it.next(); if (--g.life <= 0 || city.players().stream().noneMatch(p -> p.blockPosition().distSqr(g.at) < 130 * 130)) { it.remove(); g.close(); } else g.tick(); }
    }
    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Shake.TYPE, Shake.CODEC); ServerTickEvents.END_SERVER_TICK.register(Bradisismo::tick); ServerLifecycleEvents.SERVER_STOPPING.register(s -> { OUT.forEach(NeighbourGroup::close); OUT.clear(); COMING.clear(); SHAKING.clear(); LATER.clear(); });
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("bradisismo").executes(c -> page(c.getSource().getPlayerOrException())).then(Commands.argument("cosa", StringArgument.word()).executes(c -> act(c.getSource().getPlayerOrException(), StringArgument.getString(c, "cosa"))))));
    }
    private Bradisismo() {}
}
