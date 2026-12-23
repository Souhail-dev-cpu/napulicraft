package dev.napuli;

import java.util.*;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Papers, cans and boxes on the pavements, more of them where nobody sweeps, and the shift of who does it for a living. */
final class Netturbino {
    static final int PIECES = 12, EACH = 3, BONUS = 10, FULL = 6, SHIFTS = 2, CELL = 9; private static final double AROUND = 46;
    static final class Litter extends NeighbourGroup { final long cell; final Vec3 spot; int strokes; Litter(ServerLevel l, long cell, String mesh, Vec3 at, float yaw) { super(l, BlockPos.containing(at)); this.cell = cell; spot = at; CityScenes.prop(this, mesh, at, yaw); } }
    private static final Map<Long, Litter> LYING = new HashMap<>(); private static final Set<Long> SWEPT = new HashSet<>(); private static long day = -1, dumped = 0;
    static Collection<Litter> lying() { return LYING.values(); }
    private static final class Shift { final BlockPos at; int swept, inBag, emptied; long until; Shift(BlockPos at, long until) { this.at = at; this.until = until; } }
    private static final Map<UUID, Shift> ON = new HashMap<>();
    private static final AttachmentType<List<Long>> WORKED = AttachmentRegistry.<List<Long>>builder().persistent(Codec.LONG.listOf()).copyOnDeath().buildAndRegister(Napuli.id("netturbino"));
    static boolean on(ServerPlayer p) { return ON.containsKey(p.getUUID()); }
    static int swept(ServerPlayer p) { var s = ON.get(p.getUUID()); return s == null ? 0 : s.swept; }

    /** where the wind leaves something in that square of pavement on that day; null when it is clean or not a pavement */
    static Vec3 spot(int cx, int cz, long day, int dirt) {
        long h = Long.rotateLeft((cx * 341873128712L + cz * 132897987541L + day * 6364136223846793005L) * 0x9E3779B97F4A7C15L, 27) * 0xBF58476D1CE4E5B9L; h ^= h >>> 31; if (Math.floorMod(h, 100) >= dirt * .72) return null; var map = RealMap.get();
        for (int k = 0; k < 5; k++) { int x = cx * CELL + (int) Math.floorMod(h >>> (8 + k * 5), CELL), z = cz * CELL + (int) Math.floorMod(h >>> (24 + k * 5), CELL), s = map.surface(x, z); if (map.buildingId(x, z) != 0 || s != RealMap.PLAZA && s != RealMap.SIDEWALK && s != RealMap.BASOLI && s != RealMap.PARK_PATH) continue; return CityScenes.on(x + .5, z + .5); } return null;
    }
    private static long key(int cx, int cz) { return (long) cx << 32 | cz & 0xffffffffL; }
    private static int dirt(ServerLevel city, int x, int z) { int d = Rifiuti.dirt(city, x, z); for (var s : ON.values()) if (Math.hypot(s.at.getX() - x, s.at.getZ() - z) < 90) d = Math.max(d, 80); return d; }
    private static void spread(ServerLevel city) {
        long now = NapoliBroadcast.day(city); if (now != day) { day = now; SWEPT.clear(); }
        LYING.values().removeIf(l -> { if (CityScenes.near(city, l.spot, AROUND + 14)) return false; l.close(); return true; });
        for (var p : city.players()) { int r = (int) Math.ceil(AROUND / CELL), px = Math.floorDiv(p.getBlockX(), CELL), pz = Math.floorDiv(p.getBlockZ(), CELL); for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) { long k = key(px + i, pz + j); if (LYING.containsKey(k) || SWEPT.contains(k) || LYING.size() > 120) continue; int x = (px + i) * CELL + CELL / 2, z = (pz + j) * CELL + CELL / 2; if (Math.hypot(x - p.getX(), z - p.getZ()) > AROUND) continue; var at = spot(px + i, pz + j, now, dirt(city, x, z)); if (at == null || !city.hasChunkAt(BlockPos.containing(at)) || !city.getBlockState(BlockPos.containing(at)).isAir()) continue; int look = (int) Math.floorMod(k * 31 + now, 7); LYING.put(k, new Litter(city, k, look < 3 ? "sporco_a" : look < 6 ? "sporco_b" : "sporco_c", at, Math.floorMod(k * 77 + now, 360))); } }
    }
    /** a bag left where it should not be */
    static void dump(ServerLevel city, Vec3 at, Rifiuti.Kind k) { long key = Long.MIN_VALUE + dumped++; LYING.put(key, new Litter(city, key, "sacco_" + k.id, CityScenes.on(at.x, at.z), city.getRandom().nextInt(360))); }

    static final class Broom extends Item { Broom(Properties p) { super(p); }
        @Override public InteractionResult use(Level l, Player player, InteractionHand hand) { if (player instanceof ServerPlayer p && CityCompanion.inCity(p)) { sweep(p); p.getCooldowns().addCooldown(p.getItemInHand(hand), 9); } return InteractionResult.SUCCESS; } }
    /** three strokes for a piece */
    static boolean sweep(ServerPlayer p) {
        var city = p.level(); var f = Vec3.directionFromRotation(0, p.getYRot()); var in = p.position().add(f.scale(1.1)); Litter l = null; double best = 2.3; for (var x : LYING.values()) { double d = x.spot.distanceTo(in); if (d < best) { best = d; l = x; } }
        p.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true); city.playSound(null, in.x, in.y, in.z, SoundEvents.BRUSH_GENERIC, SoundSource.PLAYERS, .9f, .8f + p.getRandom().nextFloat() * .3f); city.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.GRAVEL.defaultBlockState()), in.x, in.y + .15, in.z, 7, .4, .05, .4, 0); Physique.extra(p, 1.2f); if (l == null) return false;
        if (++l.strokes < 3) { var to = l.spot.add(f.scale(.22 * l.strokes)); l.props.getFirst().setPosRotInterpolationDuration(3); l.props.getFirst().setPos(to.x, to.y, to.z); return false; }
        LYING.remove(l.cell); SWEPT.add(l.cell); l.close(); Rifiuti.dirt(city, (int) l.spot.x, (int) l.spot.z, -2); var s = ON.get(p.getUUID()); if (s == null) { p.sendOverlayMessage(Component.literal("Pulito. 'A strada te ringrazia.")); return true; }
        s.swept++; NapoliStreet.credit(p, EACH, "sweeper", "Netturbino"); if (++s.inBag >= FULL) { s.inBag = 0; NapoliKitchen.give(p, Rifiuti.bag(Rifiuti.Kind.RESTO, true)); NapoliNotice.show(p, DailyLife.line("Sacco pieno: portalo ai bidoni, nell'indifferenziato (l'ultimo a destra).")); bins(p); }
        p.sendOverlayMessage(Component.literal("Raccolti " + s.swept + " di " + PIECES + " · +" + EACH + " €")); aim(p, s); return true;
    }
    private static void bins(ServerPlayer p) { var b = Rifiuti.nearest(p.getX(), p.getZ()); CityCompanion.pin(p, new CityCompanion.Goal("bidoni", BlockPos.containing(b.front(1.5)), Component.literal("Bidoni · indifferenziato"))); }
    private static void aim(ServerPlayer p, Shift s) { if (s.swept >= PIECES || Rifiuti.BAG != null && p.getInventory().contains(i -> i.is(Rifiuti.BAG) && Rifiuti.swept(i))) return; LYING.values().stream().filter(l -> l.cell >= Long.MIN_VALUE).min(Comparator.comparingDouble(l -> l.spot.distanceToSqr(p.position()))).ifPresentOrElse(l -> CityCompanion.pin(p, new CityCompanion.Goal("bidoni", BlockPos.containing(l.spot), Component.literal("Da spazzare · " + s.swept + "/" + PIECES))), () -> CityCompanion.unpin(p, "bidoni")); }
    /** the full bag has gone into the right bin */
    static void emptied(ServerPlayer p) { var s = ON.get(p.getUUID()); if (s == null) { p.sendOverlayMessage(Component.literal("Buttato.")); return; } s.emptied++; if (s.swept >= PIECES && s.emptied * FULL >= PIECES) { NapoliStreet.credit(p, BONUS, "sweeper", "Fine turno da netturbino"); NapoliNotice.show(p, DailyLife.line("Turno finito: " + (PIECES * EACH + BONUS) + " € e una zona pulita. 'O capo dice bravo!")); CityPress.report(p.level(), "Quartieri", s.at, "Zona ripulita: i residenti ringraziano il netturbino " + p.getScoreboardName()); stop(p, false); } else { NapoliNotice.show(p, DailyLife.line("Sacco buttato. Ancora " + Math.max(0, PIECES - s.swept) + " da raccogliere.")); aim(p, s); } }
    static int today(ServerPlayer p) { var l = p.getAttachedOrElse(WORKED, List.<Long>of()); long d = NapoliBroadcast.day(p.level()); return l.size() == 2 && l.get(0) == d ? l.get(1).intValue() : 0; }
    static String status(ServerPlayer p) { var s = ON.get(p.getUUID()); return s != null ? s.swept + " di " + PIECES + " raccolti" : today(p) >= SHIFTS ? "Per oggi hai finito, torna domani" : "Ramazza in mano: " + PIECES + " cose da raccogliere, " + EACH + " € l'una e " + BONUS + " € alla fine"; }
    static int start(ServerPlayer p) {
        if (on(p)) return 0; int n = today(p); if (n >= SHIFTS) return CityCompanion.fail(p, DailyLife.line("Per oggi hai già fatto " + SHIFTS + " turni.")); long d = NapoliBroadcast.day(p.level()); var s = new Shift(p.blockPosition(), p.level().getGameTime() + 12000); ON.put(p.getUUID(), s); spread(p.level()); if (LYING.values().stream().filter(l -> l.spot.distanceTo(p.position()) < 70).count() < 5) { ON.remove(p.getUUID()); return CityCompanion.fail(p, DailyLife.line("Qui non c'è niente da spazzare: vai in una strada della città.")); }
        p.setAttached(WORKED, List.of(d, n + 1L)); if (!p.getInventory().contains(i -> i.is(Rifiuti.BROOM))) NapoliKitchen.give(p, new ItemStack(Rifiuti.BROOM)); NapoliNotice.show(p, DailyLife.line("Turno cominciato: tre colpi di ramazza (clic destro) su ogni cosa per terra. Hai dieci minuti.")); aim(p, s); return 1;
    }
    static int stop(ServerPlayer p, boolean asked) { if (ON.remove(p.getUUID()) == null) return 0; CityCompanion.unpin(p, "bidoni"); for (int i = 0; i < p.getInventory().getContainerSize(); i++) { var x = p.getInventory().getItem(i); if (x.is(Rifiuti.BROOM) || x.is(Rifiuti.BAG) && Rifiuti.swept(x)) p.getInventory().setItem(i, ItemStack.EMPTY); } if (asked) NapoliNotice.show(p, DailyLife.line("Turno chiuso: la ramazza torna al deposito.")); return 1; }
    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(s -> { if (s.getTickCount() % 20 != 3) return; var city = s.getLevel(NapoliMap.LEVEL); if (city == null) return; if (city.players().isEmpty()) { clear(); return; } spread(city); for (var id : List.copyOf(ON.keySet())) { var p = s.getPlayerList().getPlayer(id); var x = ON.get(id); if (p == null) { ON.remove(id); continue; } if (city.getGameTime() > x.until || !CityCompanion.inCity(p)) { stop(p, true); continue; } if (s.getTickCount() % 100 == 3) aim(p, x); } });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> stop(h.player, false)); ServerLifecycleEvents.SERVER_STOPPING.register(s -> { clear(); ON.clear(); SWEPT.clear(); day = -1; });
    }
    private static void clear() { LYING.values().forEach(NeighbourGroup::close); LYING.clear(); }
    private Netturbino() {}
}
