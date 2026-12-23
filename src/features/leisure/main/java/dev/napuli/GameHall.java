package dev.napuli;

import static dev.napuli.NapoliResident.Role.*;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/**
 * "Sala giochi Oltremare" in the park on Viale Kennedy, next to Edenlandia: six regulation lanes, four pool tables,
 * darts, table football, the basketball machines, a bar, and two batting cages outside.
 */
public final class GameHall extends NeighbourGroup {
    /** north-west corner of the building, at floor height */
    static final int X = -5662, Z = 1686, WIDE = 30, DEEP = 34, HIGH = 5, LANES = 6;
    static final double FOUL = 21.6;
    private static final AttachmentType<Boolean> BUILT = AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("games_hall"));
    private static GameHall active;
    final List<GameTable> tables = new ArrayList<>();

    public static BlockPos corner() { return new BlockPos(X, RealNaplesGenerator.SEA + RealMap.get().ground(X + 15, Z + 17) + 1, Z); }

    static void register() {
        GameSounds.register();
        GameTable.register();
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> active = null);
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            var city = s.getLevel(RealNaples.LEVEL);
            if (city == null) return;
            if (s.getTickCount() % 20 == 0) {
                boolean near = city.players().stream().anyMatch(p -> Math.abs(p.getX() - X - 15) < 80 && Math.abs(p.getZ() - Z - 5) < 90);
                if (near && loaded(city) && build(city)) { if (active == null || active.people.stream().noneMatch(NapoliResident::isAlive)) { if (active != null) active.close(); active = new GameHall(city, corner()); } }
                else if (active != null) { active.close(); active = null; }
            }
            if (active != null) active.tick();
        });
    }
    private static boolean loaded(ServerLevel city) {
        for (int x = X - 8; x <= X + WIDE + 16; x += 8) for (int z = Z - 28; z <= Z + DEEP + 8; z += 8) if (!city.hasChunkAt(new BlockPos(x, 64, z))) return false;
        return true;
    }

    // ---------------------------------------------------------------- the building
    private static BlockState plain(String id) { return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(id)).defaultBlockState(); }
    /** grass, flowers and the trees of the park may go; anything somebody has built stays */
    private static boolean vacant(BlockState b) {
        return b.isAir() || b.canBeReplaced() || b.getBlock() instanceof LeavesBlock || b.is(net.minecraft.tags.BlockTags.LOGS) || b.is(net.minecraft.tags.BlockTags.FLOWERS) || b.getBlock() instanceof BushBlock || b.getBlock() instanceof RealGround.Sloped;
    }
    private static final class Site {
        final ServerLevel city; final BlockPos o;
        Site(ServerLevel city, BlockPos o) { this.city = city; this.o = o; }
        void set(int u, int y, int v, BlockState b) { var p = o.offset(u, y, v); if (!city.getBlockState(p).equals(b)) city.setBlock(p, b, 2 | 16); }
        void fill(int u1, int y1, int v1, int u2, int y2, int v2, BlockState b) { for (int u = u1; u <= u2; u++) for (int y = y1; y <= y2; y++) for (int v = v1; v <= v2; v++) set(u, y, v, b); }
        void sign(int u, int y, int v, int side, String text) {
            var plate = StreetFurniture.state("insegna_negozio", side);
            set(u, y, v, plate);
            var p = o.offset(u, y, v);
            if (city.getBlockEntity(p) instanceof StreetFurniture.Name label) { label.with(text).setChanged(); city.sendBlockUpdated(p, plate, plate, 2); }
        }
    }
    static boolean build(ServerLevel city) {
        if (city.getAttachedOrElse(BUILT, false)) return true;
        var o = corner();
        for (var p : BlockPos.betweenClosed(o.offset(-1, 0, -25), o.offset(WIDE + 8, HIGH + 2, DEEP + 1))) if (!vacant(city.getBlockState(p))) return false;
        var s = new Site(city, o);
        // the plot: trees out, a paved strip all round, a walk to the cages
        s.fill(-1, 0, -25, WIDE + 8, HIGH + 7, DEEP + 1, Blocks.AIR.defaultBlockState());
        s.fill(-1, -1, -1, WIDE + 1, -1, DEEP + 1, RealGround.SIDEWALK);
        s.fill(WIDE + 1, -1, -3, WIDE + 3, -1, DEEP + 1, RealGround.SIDEWALK);
        s.fill(WIDE + 1, -1, 24, WIDE + 8, -1, 30, RealGround.PLAZA);
        s.fill(2, -1, -4, WIDE + 3, -1, -2, RealGround.SIDEWALK);

        var frame = RealGround.CEMENTO; var skin = RealGround.LAMIERA; var band = plain("blue_concrete"); var glass = plain("light_blue_stained_glass");
        for (int u = 0; u <= WIDE; u++) for (int v = 0; v <= DEEP; v++) {
            boolean edge = u == 0 || u == WIDE || v == 0 || v == DEEP;
            boolean lanes = u >= 1 && u <= 13 && v <= 21;
            if (edge) {
                boolean pillar = (u == 0 || u == WIDE) && v % 6 == 4 || (v == 0 || v == DEEP) && u % 6 == 0 || (u == 0 || u == WIDE) && (v == 0 || v == DEEP);
                boolean window = !pillar && (v == DEEP && u > 1 && u < WIDE - 1 || u == WIDE && v > 21 || u == 0 && v > 22);
                s.set(u, -1, v, frame);
                for (int y = 0; y < HIGH; y++) s.set(u, y, v, pillar ? frame : y == 0 ? RealGround.BUGNATO : window && y < 4 ? glass : skin);
                s.set(u, HIGH, v, band);
                s.set(u, HIGH + 1, v, plain("white_concrete"));
                continue;
            }
            // the lanes lie in a pit of their own, everything else on the floor
            if (lanes) { s.set(u, -2, v, plain("gray_concrete")); s.set(u, -1, v, Blocks.AIR.defaultBlockState()); }
            else s.set(u, -1, v, u <= 13 ? v <= 26 ? RealGround.PARQUET : RealGround.GRES : v <= 22 ? RealGround.PARQUET_DARK : RealGround.SCACCHI);
            s.set(u, HIGH, v, u <= 13 && v <= 26 ? plain("black_concrete") : RealGround.PARETE);
        }
        // between the lanes and the games
        for (int v = 1; v <= 22; v++) for (int y = 0; y < HIGH; y++) s.set(14, y, v, y == 0 ? RealGround.BUGNATO : v % 6 == 4 ? frame : RealGround.PARETE);
        // the wall over the machines, with the pins behind it
        for (int u = 1; u <= 13; u++) for (int y = 2; y < HIGH; y++) s.set(u, y, 3, plain(y == 2 ? "black_concrete" : u % 4 == 1 ? "light_blue_concrete" : "blue_concrete"));
        // nobody walks on the oil
        for (int u = 1; u <= 13; u++) for (int y = 0; y < 3; y++) s.set(u, y, 19, Blocks.BARRIER.defaultBlockState());
        var light = RealDecor.get("plafoniera");
        for (int u = 3; u <= 12; u += 3) for (int v : new int[] {8, 14, 23, 29}) s.set(u, HIGH - 1, v, light);
        for (int u : new int[] {19, 25}) for (int v : new int[] {2, 17, 21, 26, 30}) s.set(u, HIGH - 1, v, light);
        for (int u : new int[] {16, 22, 28}) for (int v : new int[] {3, 9, 15}) s.set(u, HIGH - 1, v, light);

        // the lamps of the games throw more light than their blocks: invisible lights do the rest
        for (int u = 2; u <= 12; u += 5) for (int v : new int[] {5, 10, 16, 22, 28}) s.set(u, 3, v, Blocks.LIGHT.defaultBlockState());
        for (int u : new int[] {19, 25}) for (int v : new int[] {5, 11, 17, 21}) s.set(u, 3, v, Blocks.LIGHT.defaultBlockState());

        // the entrance on the east side
        for (int v = 26; v <= 28; v++) for (int y = 0; y < 3; y++) s.set(WIDE, y, v, Blocks.AIR.defaultBlockState());
        s.fill(WIDE, -1, 26, WIDE, -1, 28, RealGround.SCACCHI);
        for (int v = 25; v <= 29; v++) s.set(WIDE + 1, 3, v, plain("smooth_quartz_slab"));
        s.sign(WIDE + 1, 4, 27, 1, "Sala giochi Oltremare");
        s.sign(WIDE + 1, 1, 24, 1, "Bowling · Biliardo · Bar");
        for (int v : new int[] {24, 30}) s.set(WIDE + 2, 0, v, RealDecor.get("palma_in_vaso"));

        // the lounge of the lanes and the shoe counter
        for (int i = 0; i < 3; i++) {
            int u = 3 + i * 4;
            s.set(u, 0, 29, RealDecor.get("tavolo"));
            s.set(u - 1, 0, 29, RealInteriors.own("sedia_imbottita", Direction.EAST)); s.set(u + 1, 0, 29, RealInteriors.own("sedia_imbottita", Direction.WEST));
        }
        for (int u = 3; u <= 9; u++) { s.set(u, 0, 32, RealDecor.get("bancone", Direction.NORTH)); }
        s.set(9, 0, 32, RealDecor.get("cassa", Direction.NORTH));
        for (int u = 3; u <= 9; u++) s.set(u, 2, 33, RealDecor.get("scaffale_vestiti", Direction.NORTH));
        s.set(1, 0, 33, RealDecor.get("palma_in_vaso")); s.set(13, 0, 33, RealDecor.get("pianta_in_vaso"));
        // the bar
        for (int u = 17; u <= 25; u++) {
            s.set(u, 0, 31, RealDecor.get(u == 20 || u == 21 ? "bancone_vetrina" : "bancone", Direction.NORTH));
            s.set(u, 1, 33, RealDecor.get("scaffale_bottiglie", Direction.NORTH));
            s.set(u, 0, 33, RealInteriors.own("piano_da_lavoro", Direction.NORTH));
        }
        s.set(25, 1, 31, RealDecor.get("cassa", Direction.NORTH));
        s.set(18, 1, 31, RealDecor.get("espresso_servito"));
        for (int[] t : new int[][] {{17, 26}, {21, 26}, {25, 25}}) {
            s.set(t[0], 0, t[1], RealDecor.get("tavolo"));
            s.set(t[0] - 1, 0, t[1], RealInteriors.own("sedia_imbottita", Direction.EAST)); s.set(t[0] + 1, 0, t[1], RealInteriors.own("sedia_imbottita", Direction.WEST));
        }
        s.set(29, 0, 33, RealDecor.get("palma_in_vaso")); s.set(15, 0, 1, RealDecor.get("pianta_in_vaso")); s.set(29, 0, 1, RealDecor.get("pianta_in_vaso"));

        // the cages: turf, posts and an invisible fence with a gap by the plate
        for (int i = 0; i < 2; i++) {
            int c = cage(i);
            s.fill(c - 3, -1, -22, c + 2, -1, -5, plain("green_terracotta"));
            s.fill(c - 2, -1, -21, c + 1, -1, -5, RealGround.LAWN);
            for (int v = -22; v <= -5; v++) for (int y = 0; y < 4; y++) for (int u : new int[] {c - 3, c + 2}) s.set(u, y, v, Blocks.BARRIER.defaultBlockState());
            for (int u = c - 2; u <= c + 1; u++) for (int y = 0; y < 4; y++) { s.set(u, y, -22, Blocks.BARRIER.defaultBlockState()); s.set(u, 4, -10, Blocks.AIR.defaultBlockState()); }
        }
        s.sign(cage(0) + 4, 1, -4, 0, "Gabbie di battuta");
        city.setAttached(BUILT, true);
        return true;
    }
    /** middle of a cage, on the line between two blocks */
    private static int cage(int i) { return 8 + i * 8; }

    // ---------------------------------------------------------------- what is inside
    GameHall(ServerLevel city, BlockPos corner) {
        super(city, corner);
        for (int i = 0; i < LANES; i++) table(GameTable.Kind.BOWLING, 2.08 + i * 2.15, FOUL, 0, "Pista " + (i + 1));
        for (int i = 0; i < 4; i++) table(GameTable.Kind.BILIARDO, 19 + i % 2 * 6.2, 5.6 + i / 2 * 5.9, 0, "Biliardo " + (i + 1));
        table(GameTable.Kind.BILIARDINO, 22, 16.6, 0, "Biliardino 1");
        table(GameTable.Kind.BILIARDINO, 22, 20.2, 0, "Biliardino 2");
        for (int i = 0; i < 2; i++) table(GameTable.Kind.FRECCETTE, 29.97, 16.4 + i * 3.4, 1, "Bersaglio " + (i + 1));
        for (int i = 0; i < 2; i++) table(GameTable.Kind.CANESTRO, 17.65, 16.6 + i * 1.9, 3, "Canestro " + (i + 1));
        for (int i = 0; i < 2; i++) table(GameTable.Kind.BATTUTA, cage(i), -6.2, 0, "Gabbia " + (i + 1));
        var roof = prop("sala_insegna", WIDE - 1.6, HIGH + 2.9, 32);
        roof.setYRot(90); roof.setViewRange(4);
        // on the walls: cues by the tables, posters between them
        for (double[] w : new double[][] {{1, 15.04, 4, 90}, {1, 15.04, 11, 90}, {1, 29.97, 4, -90}, {1, 29.97, 11, -90}, {0, 15.04, 7.5, 90}, {0, 29.97, 7.5, -90}, {0, 22, 1.04, 0}, {0, 1.04, 27, 90}}) {
            var piece = prop(w[0] == 1 ? "sala_rastrelliera" : "sala_manifesti", w[1], w[0] == 1 ? .1 : .3, w[2]);
            piece.setYRot((float) (w[3] == 0 ? 180 : -w[3] + 180));
        }
        regular(12, 25, 200, PASSERBY, 6, "Dario", "La boccia deve entrare tra il primo e il terzo birillo, non al centro.");
        regular(22, 8, 90, PASSERBY, 14, "Tonino", "Ti faccio vedere io come si gioca a palla otto.");
        regular(cage(1) + 4, -4, 150, TIFOSO, 0, "Mirko", "Guarda la palla, non la mazza. E gira prima di quando pensi.");
        regular(27, 15, -90, PASSERBY, 0, "Sasà", "Trecentouno, si chiude esatti. Se sballi, torni indietro.");
        regular(19, 19, 60, SCUGNIZZO, 0, "Lello", "Negli ultimi quindici secondi i canestri valgono tre!");
        regular(24, 18, 90, CIVIC_WOMAN, 0, "Rosaria", "Niente rullate, che qua siamo gente seria.");
        regular(6, 33, 180, CIVIC_MAN, 0, "Gennaro", "Scarpe del numero giusto e si gioca: clicca su una pista.");
        regular(22, 32, 180, CARMELA, 0, "Carmela", "Un caffè prima della partita?");
    }
    private void regular(int u, int v, float yaw, NapoliResident.Role role, int look, String name, String line) { actor(at.offset(u, 0, v), yaw, role, look, name, line); }
    private void table(GameTable.Kind kind, double u, double v, int turns, String label) {
        var t = Napuli.GAME_TABLE.create(level, EntitySpawnReason.EVENT);
        t.setPos(at.getX() + u, at.getY(), at.getZ() + v);
        t.setYRot(180 + turns * 90);
        t.set(kind, label);
        level.addFreshEntity(t);
        tables.add(t);
    }
    @Override void close() { super.close(); tables.forEach(GameTable::discard); tables.clear(); }
}
