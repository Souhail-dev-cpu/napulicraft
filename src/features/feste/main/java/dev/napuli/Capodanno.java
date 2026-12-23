package dev.napuli;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The last night of the year: the concert in Piazza del Plebiscito, the countdown, fireworks over the whole gulf and old things out of the windows. */
public final class Capodanno {
    static final BlockPos STAGE = DailyLife.ground(38, 12);
    static final BlockPos CASTLE = Optional.ofNullable(NapoliAtlas.find("castel_ovo")).map(a -> new BlockPos(a.x(), 63, a.z())).orElse(new BlockPos(250, 63, 900));
    private static final AttachmentType<Long> CHEERED = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).buildAndRegister(Napuli.id("feste_brindisi"));

    // ---------------------------------------------------------------- a shell that can be seen from any distance
    public record Burst(double x, double y, double z, List<FireworkExplosion> stars, boolean sound) implements CustomPacketPayload {
        public static final Type<Burst> TYPE = new Type<>(Napuli.id("botto"));
        static final StreamCodec<RegistryFriendlyByteBuf, Burst> CODEC = StreamCodec.of((b, v) -> { b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z); b.writeVarInt(v.stars.size()); for (var s : v.stars) FireworkExplosion.STREAM_CODEC.encode(b, s); b.writeBoolean(v.sound); },
                b -> { double x = b.readDouble(), y = b.readDouble(), z = b.readDouble(); int n = Math.min(8, b.readVarInt()); var l = new ArrayList<FireworkExplosion>(); for (int i = 0; i < n; i++) l.add(FireworkExplosion.STREAM_CODEC.decode(b)); return new Burst(x, y, z, l, b.readBoolean()); });
        @Override public Type<Burst> type() { return TYPE; }
    }
    private static final int[] INKS = {0xffd45c, 0xff4a3a, 0x49d46a, 0x4aa8ff, 0xff7ad9, 0xffffff, 0xff9a2e, 0xb36bff};
    static FireworkExplosion star(RandomSource dice, boolean big) {
        int a = INKS[dice.nextInt(INKS.length)], b = INKS[dice.nextInt(INKS.length)]; var shape = big ? FireworkExplosion.Shape.LARGE_BALL : switch (dice.nextInt(5)) { case 0 -> FireworkExplosion.Shape.BURST; case 1 -> FireworkExplosion.Shape.STAR; case 2 -> FireworkExplosion.Shape.SMALL_BALL; default -> FireworkExplosion.Shape.LARGE_BALL; };
        return new FireworkExplosion(shape, IntList.of(a, b), IntList.of(INKS[dice.nextInt(INKS.length)]), dice.nextInt(3) == 0, dice.nextInt(2) == 0);
    }
    static int bursts;
    static void burst(ServerLevel city, double x, double y, double z, double far, int stars, boolean big) {
        var list = new ArrayList<FireworkExplosion>(); for (int i = 0; i < stars; i++) list.add(star(city.getRandom(), big)); bursts++;
        for (var p : city.players()) if (Mth.square(p.getX() - x) + Mth.square(p.getZ() - z) < far * far && ServerPlayNetworking.canSend(p, Burst.TYPE)) ServerPlayNetworking.send(p, new Burst(x, y, z, list, true));
    }

    /** twelve shots out of a box on the ground */
    static final class BatteryItem extends Item {
        BatteryItem(Properties p) { super(p); }
        @Override public InteractionResult useOn(UseOnContext c) {
            if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
            var at = c.getClickedPos().relative(c.getClickedFace()); if (!level.getBlockState(at).isAir() || !level.canSeeSky(at)) { if (c.getPlayer() != null) c.getPlayer().sendOverlayMessage(Component.literal("Ci vuole il cielo aperto sopra la batteria.")); return InteractionResult.FAIL; }
            LIT.add(new Battery(level, Vec3.atBottomCenterOf(at))); c.getItemInHand().shrink(1); level.playSound(null, at, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1); if (c.getPlayer() != null) c.getPlayer().sendOverlayMessage(Component.literal("Accesa! Scappa!")); return InteractionResult.SUCCESS;
        }
    }
    static final class Battery {
        final ServerLevel level; final Vec3 at; final NeighbourGroup group; int age;
        Battery(ServerLevel level, Vec3 at) { this.level = level; this.at = at; group = new NeighbourGroup(level, BlockPos.containing(at)); CityScenes.prop(group, "batteria_fuochi", at, 0); }
        boolean tick() {
            age++; if (age < 60) { if (age % 4 == 0) level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + .35, at.z, 2, .05, .02, .05, .01); return true; }
            if (age % 9 == 0 && age < 60 + 9 * 13) {
                double x = at.x + level.getRandom().nextGaussian() * 3, z = at.z + level.getRandom().nextGaussian() * 3; level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.BLOCKS, 1.6f, .9f + level.getRandom().nextFloat() * .3f);
                level.sendParticles(ParticleTypes.FIREWORK, at.x, at.y + .5, at.z, 12, .08, .5, .08, .12); burst(level, x, at.y + 24 + level.getRandom().nextInt(10), z, 500, 1, false);
                for (var p : level.players()) if (p.position().distanceToSqr(at) < 2.6) { p.hurtServer(level, level.damageSources().inFire(), 2); p.sendOverlayMessage(Component.literal("'E ddete! Alluntanate!")); }
            }
            if (age > 60 + 9 * 13 + 100) { group.close(); return false; } return true;
        }
    }
    private static final List<Battery> LIT = new ArrayList<>();
    static void light(ServerLevel city, Vec3 at) { LIT.add(new Battery(city, at)); }

    // ---------------------------------------------------------------- out of the window
    private static final String[] OLD = {"vecchio_sedia", "vecchio_tazza", "vecchio_televisore", "vecchio_comodino", "vecchio_lavatrice"};
    static final class Thrown {
        final ServerLevel level; final Display.ItemDisplay body; final int kind; Vec3 at, v; float turn; int age, down;
        Thrown(ServerLevel level, NeighbourGroup g, Vec3 from, Vec3 out, int kind) { this.level = level; this.kind = kind; at = from; v = out.scale(.11 + level.getRandom().nextDouble() * .07).add(0, .12, 0); body = CityScenes.prop(g, OLD[kind], at, level.getRandom().nextFloat() * 360); body.setPosRotInterpolationDuration(2); }
        boolean tick() {
            age++; if (down > 0) return ++down < 900; v = v.add(0, -.055, 0); var to = at.add(v); int gx = Mth.floor(to.x), gz = Mth.floor(to.z); double floor = 63 + RealMap.get().ground(gx, gz); if (RealMap.get().buildingId(gx, gz) != 0) { v = new Vec3(0, v.y, 0); to = new Vec3(at.x, to.y, at.z); gx = Mth.floor(to.x); gz = Mth.floor(to.z); floor = 63 + RealMap.get().ground(gx, gz); }
            turn += 9; at = to;
            if (at.y <= floor) {
                at = new Vec3(at.x, floor + (kind == 4 ? 0 : .02), at.z); down = 1; body.setPos(at.x, at.y, at.z); body.setXRot(kind == 4 ? 0 : 74); var b = (kind == 1 ? Blocks.QUARTZ_BLOCK : kind == 4 ? Blocks.IRON_BLOCK : kind == 2 ? Blocks.GLASS : Blocks.SPRUCE_PLANKS).defaultBlockState();
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, b), at.x, at.y + .3, at.z, 40, .4, .2, .4, .12); level.playSound(null, at.x, at.y, at.z, kind == 1 || kind == 2 ? net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("block.glass.break")) : kind == 4 ? SoundEvents.ANVIL_LAND : SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 1.1f, .8f + level.getRandom().nextFloat() * .3f);
                for (var p : level.players()) if (p.position().distanceToSqr(at) < 1.7) { p.hurtServer(level, level.damageSources().fallingBlock(body), kind == 4 ? 9 : 4); p.sendOverlayMessage(Component.literal("Attenzione di sotto!")); }
            } else { body.setPos(at.x, at.y, at.z); body.setYRot(turn); body.setXRot(turn * .7f); }
            return true;
        }
    }
    private static final List<Thrown> THROWN = new ArrayList<>(); private static NeighbourGroup junk;
    static int thrown() { return THROWN.size(); }
    /** a window of the first floors on the street, not too near and not too far */
    static boolean throwOne(ServerLevel city, ServerPlayer p) {
        var map = RealMap.get(); var dice = city.getRandom();
        for (int i = 0; i < 160; i++) {
            int x = p.getBlockX() + dice.nextInt(53) - 26, z = p.getBlockZ() + dice.nextInt(53) - 26; if (map.wall(x, z) != RealMap.WINDOW) continue; var b = map.building(x, z); if (b == null || b.levels() < 2) continue;
            var out = RealNaplesGenerator.dir(map.facing(x, z)); if (map.buildingId(x + out.getStepX(), z + out.getStepZ()) != 0 || map.buildingId(x + out.getStepX() * 3, z + out.getStepZ() * 3) != 0) continue;
            int storey = 1 + dice.nextInt(Math.min(4, b.levels() - 1)); double y = 63 + b.base() + b.height() * (double) storey / b.levels() + .9; var from = new Vec3(x + .5 + out.getStepX() * 1.3, y, z + .5 + out.getStepZ() * 1.3); if (from.distanceToSqr(p.position()) < 30 && dice.nextInt(3) > 0) continue;
            if (junk == null || junk.level != city) junk = new NeighbourGroup(city, BlockPos.ZERO); THROWN.add(new Thrown(city, junk, from, new Vec3(out.getStepX(), 0, out.getStepZ()), dice.nextInt(OLD.length))); if (dice.nextInt(3) == 0) p.sendOverlayMessage(Component.literal("\"Guardate abbascio!\"")); return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- the concert
    static final class Concert extends NeighbourGroup {
        private static final String[] SONG = {"Napoli, state bene?! Nun ve sento!", "Chesta è pe' chi sta luntano 'a casa!", "Tutte 'e telefonine 'ncielo!", "E mo tutte quante: oooh oh oh!"};
        private final List<BlockPos> boards = new ArrayList<>(); private final int band;
        Concert(ServerLevel city) {
            super(city, STAGE); var c = Vec3.atBottomCenterOf(STAGE); CityScenes.prop(this, "palco", c, 90);
            for (int k = -1; k <= 1; k++) { lamp(c.x - 1, c.y + 3.2, c.z + k * 4, 15); lamp(c.x - 5, c.y + 3.2, c.z + k * 5, 13); lamp(c.x - 11, c.y + 3, c.z + k * 6, 10); }
            for (int x = -3; x <= 3; x++) for (int z = -6; z <= 5; z++) { var b = STAGE.offset(x, 0, z); if (city.getBlockState(b).isAir()) { city.setBlock(b, Blocks.BARRIER.defaultBlockState(), 2 | 16); boards.add(b); } }
            String[] who = {"Tony Vesuvio", "'O Chitarrista", "'O Tastierista", "'O Batterista"}; double[][] at = {{-1.9, 0}, {-1.2, 2.6}, {.9, -2.4}, {1.6, 1.2}};
            for (int i = 0; i < 4; i++) { var n = CityScenes.person(this, c.add(at[i][0], 1.2, at[i][1]), 90, 40 + i * 58, who[i], SONG[i]); if (i == 1) n.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.STICK)); } band = 4;
            for (int i = 0; i < 34; i++) { double r = 7 + i / 9 * 2.1 + (i % 3) * .3, a = (i % 9 - 4) * .17 + (i / 9 % 2) * .08; var spot = CityScenes.on(c.x - r * Math.cos(a), c.z + r * 1.25 * Math.sin(a)); var n = CityScenes.person(this, spot, CityScenes.yaw(c.x - spot.x, c.z - spot.z), i * 37 + 5, "Spettatore", i % 4 == 0 ? "Uh Gesù, comm' è bello stasera!" : i % 4 == 1 ? "Quanto manca a mezanotte?" : i % 4 == 2 ? "Canta 'n'ata vota!" : "Buon anno, neh!"); n.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY); }
        }
        @Override void tick() {
            age++; if (!people.get(0).isAlive()) return; var dice = level.getRandom();
            if (age % 5 == 0) { int beat = age / 5 % 16; for (var p : level.players()) if (p.position().distanceToSqr(Vec3.atCenterOf(at)) < 70 * 70) { if (beat % 4 == 0) p.level().playSound(null, at, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.RECORDS, 3.2f, .8f); if (beat % 8 == 4) p.level().playSound(null, at, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.RECORDS, 3f, 1); break; } }
            if (age % 40 == 20) { for (int i = 0; i < band; i++) people.get(i).animate(i == 0 ? dice.nextBoolean() ? CityGestures.Gesture.SHOUT : CityGestures.Gesture.WAVE : i == 3 ? CityGestures.Gesture.CHOP : CityGestures.Gesture.STIR, 38); for (int i = band; i < people.size(); i++) if (dice.nextInt(3) == 0) people.get(i).animate(switch (dice.nextInt(4)) { case 0 -> CityGestures.Gesture.SHOW_PHONE; case 1 -> CityGestures.Gesture.WAVE; default -> CityGestures.Gesture.HAPPY; }, 36); }
            if (age % 420 == 100) say(0, SONG[age / 420 % SONG.length], CityGestures.Gesture.SHOUT); if (age % 200 == 30) for (var p : level.players()) if (p.position().distanceToSqr(Vec3.atCenterOf(at)) < 45 * 45) Music.play(p, Music.Situation.NOTTE);
        }
        @Override void close() { for (var b : boards) if (level.getBlockState(b).is(Blocks.BARRIER)) level.removeBlock(b, false); super.close(); }
    }

    // ---------------------------------------------------------------- midnight
    static void tick(ServerLevel city) {
        LIT.removeIf(b -> !b.tick()); THROWN.removeIf(t -> { if (t.tick()) return false; t.body.discard(); if (junk != null) junk.props.remove(t.body); return true; });
        long t = NapoliBroadcast.time(city); if (t < 17000 || t > 21600) return; if (!Feste.lastDay(city)) { crackers(city, t); return; }
        long left = Feste.MIDNIGHT - t; var dice = city.getRandom();
        if (left > 0 && left <= 200 && left % 20 == 0) for (var p : city.players()) { p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 18, 4)); p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(String.valueOf(left / 20)).withColor(0xffd45c))); p.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), 1, 1); }
        if (left <= 0) {
            long day = NapoliBroadcast.day(city);
            if (city.getAttachedOrElse(CHEERED, -1L) != day) {
                city.setAttached(CHEERED, day); int year = Feste.year(city); for (var p : city.players()) { p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 90, 30)); p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Tanti auguri a te e 'a famiglia"))); p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Buon " + year + "!").withColor(0xffd45c))); p.playSound(SoundEvents.BELL_BLOCK, 1, 1); Music.play(p, Music.Situation.VITTORIA); }
                CityPress.report(city, "Capodanno", CASTLE, "Napoli saluta il " + year + " con i fuochi su Castel dell'Ovo. In strada vecchie sedie, lavatrici e un televisore.");
            }
            long since = -left; double rate = since < 3600 ? 1 : Math.max(.06, 1 - (since - 3600) / 1500.);
            if (since < 3600 && since % 14 == 0) { int n = since % 280 < 90 ? 3 : 1; for (int i = 0; i < n; i++) burst(city, CASTLE.getX() + dice.nextGaussian() * 45, CASTLE.getY() + 62 + dice.nextInt(60), CASTLE.getZ() + dice.nextGaussian() * 45, 2200, 2 + dice.nextInt(3), true); }
            for (var p : city.players()) {
                if (dice.nextDouble() < .32 * rate) { double a = dice.nextDouble() * Math.PI * 2, r = dice.nextInt(3) > 0 ? 70 + dice.nextInt(150) : 210 + dice.nextInt(260); burst(city, p.getX() + r * Math.cos(a), Math.max(p.getY(), 63 + RealMap.get().ground(p.getBlockX(), p.getBlockZ())) + 42 + dice.nextInt(34) + r * .12, p.getZ() + r * Math.sin(a), 600, 1 + dice.nextInt(2), r > 160); }
                if (since < 2600 && dice.nextInt(26) == 0 && THROWN.size() < 40) throwOne(city, p);
            }
        }
    }
    /** the nights between Christmas and the Epiphany are never silent */
    private static void crackers(ServerLevel city, long t) {
        if (t % 60 != 0 || !Feste.christmas(city)) return; var dice = city.getRandom(); for (var p : city.players()) if (dice.nextInt(9) == 0) { double a = dice.nextDouble() * Math.PI * 2, r = 60 + dice.nextInt(120); burst(city, p.getX() + r * Math.cos(a), p.getY() + 40 + dice.nextInt(20), p.getZ() + r * Math.sin(a), 420, 1, false); }
    }
    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Burst.TYPE, Burst.CODEC);
        CityScenes.add(() -> List.of(new CityScenes.Spot("feste_concerto", Vec3.atBottomCenterOf(STAGE), 110, city -> { long t = NapoliBroadcast.time(city); return Feste.lastDay(city) && t >= 14500 && t < 20500; }, Concert::new)));
        ServerTickEvents.END_SERVER_TICK.register(server -> { var city = server.getLevel(NapoliMap.LEVEL); if (city != null && !city.players().isEmpty()) tick(city); });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { LIT.forEach(b -> b.group.close()); LIT.clear(); THROWN.clear(); if (junk != null) junk.close(); junk = null; });
    }
    private Capodanno() {}
}
