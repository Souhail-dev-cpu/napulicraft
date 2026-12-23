package dev.napuli;

import com.google.gson.Gson;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.*;

/**
 * A lane, a table or a machine of the games hall. The server owns the match: turns, rules, money and every random number.
 * A shot travels as the few numbers it was played with, and everybody near replays the same physics from them.
 * Local space is in metres: x right, z towards the player, so the game is played towards -z.
 */
public final class GameTable extends Entity {
    public enum Kind {
        BOWLING("Bowling", 6, GameRecords.Board.BOWLING, true, true), BILIARDO("Biliardo", 3, GameRecords.Board.BILIARDO, true, true), BATTUTA("Gabbia di battuta", 2, GameRecords.Board.BATTUTA, true, false),
        FRECCETTE("Freccette", 2, GameRecords.Board.FRECCETTE, true, true), BILIARDINO("Biliardino", 1, GameRecords.Board.BILIARDINO, false, true), CANESTRO("Canestro", 1, GameRecords.Board.CANESTRO, true, false);
        public final String label;
        public final int price;
        public final GameRecords.Board board;
        public final boolean alone, versus;
        Kind(String label, int price, GameRecords.Board board, boolean alone, boolean versus) { this.label = label; this.price = price; this.board = board; this.alone = alone; this.versus = versus; }
        public String regular() { return board.champion; }
    }
    public static final int FREE = 0, WAIT = 1, PLAY = 2, SHOT = 3, OVER = 4;
    public static final int JOIN = 0, LEAVE = 1, SHOOT = 2, AIM = 3;
    public static final int ALONE = 0, REGULAR = 1, FRIEND = 2;

    /** everything the clients need to draw the scoreboard and the pieces at rest */
    public static final class State {
        public int phase, mode, turn, standing = 1023, left, level, winner = -1, thrown;
        public String[] who = {}, ids = {};
        public int[] score = {};
        public String note = "";
        public double[] balls = {};
        public int[][] pins = {};
        public int[] group = {0, 0};
        public boolean hand, breaking;
        public long until;
        public boolean plays(UUID id) { return Arrays.asList(ids).contains(id.toString()); }
        public boolean turnOf(UUID id) { return turn < ids.length && ids[turn].equals(id.toString()); }
        public int seat(UUID id) { return Arrays.asList(ids).indexOf(id.toString()); }
    }
    /** what: 1 a shot, 2 the pitch of the machine, 3 the bat on that pitch */
    public static final class Shot {
        public int n, what, ticks, standing;
        public long at, seed;
        public double[] p = {}, before = {};
    }

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(GameTable.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> STATE = SynchedEntityData.defineId(GameTable.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> LAST = SynchedEntityData.defineId(GameTable.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Long> LIVE = SynchedEntityData.defineId(GameTable.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<String> LABEL = SynchedEntityData.defineId(GameTable.class, EntityDataSerializers.STRING);
    private static final Gson JSON = new Gson();
    /** set by the client: opens the game screen */
    public static Consumer<GameTable> opener = t -> {};

    private static final AttachmentType<Map<String, Integer>> STREAKS = AttachmentRegistry.<Map<String, Integer>>builder().persistent(com.mojang.serialization.Codec.unboundedMap(com.mojang.serialization.Codec.STRING, com.mojang.serialization.Codec.INT)).copyOnDeath().buildAndRegister(Napuli.id("game_streaks"));

    public record Act(int table, int what, List<Float> values) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(Napuli.id("game_act"));
        public static final StreamCodec<io.netty.buffer.ByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::table, ByteBufCodecs.VAR_INT, Act::what, ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list(6)), Act::values, Act::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Act.TYPE, (act, ctx) -> {
            if (ctx.player().level().getEntity(act.table) instanceof GameTable table) table.act(ctx.player(), act.what, act.values.stream().mapToDouble(Float::doubleValue).toArray());
        });
    }

    public GameTable(EntityType<?> type, Level level) { super(type, level); setNoGravity(true); }
    GameTable set(Kind kind, String label) { entityData.set(KIND, kind.ordinal()); entityData.set(LABEL, label); setBoundingBox(makeBoundingBox()); publish(); return this; }
    public Kind kind() { return Kind.values()[Math.clamp(entityData.get(KIND), 0, Kind.values().length - 1)]; }
    public String label() { return entityData.get(LABEL); }
    public long live() { return entityData.get(LIVE); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(KIND, 0); b.define(STATE, ""); b.define(LAST, ""); b.define(LIVE, 0L); b.define(LABEL, ""); }
    @Override protected void readAdditionalSaveData(ValueInput in) {}
    @Override protected void addAdditionalSaveData(ValueOutput out) {}
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean canBeCollidedWith(Entity other) { return true; }

    // ---------------------------------------------------------------- where things are
    /** quarter turns: 0 plays towards north */
    public int turns() { return Math.floorMod(Math.round((getYRot() - 180) / 90), 4); }
    public Vec3 toWorld(double x, double y, double z) {
        return position().add(switch (turns()) { case 1 -> new Vec3(-z, y, x); case 2 -> new Vec3(-x, y, -z); case 3 -> new Vec3(z, y, -x); default -> new Vec3(x, y, z); });
    }
    private static final double[][] BOXES = {{-1.25, 0, .7, -.86, 1, 2.2}, {-.72, 0, -1.28, .72, .84, 1.28}, {.95, 0, .75, 1.35, 1.25, 1.15}, {-.36, 1.25, -.12, .36, 2.2, .1}, {-.42, 0, -.7, .42, .9, .7}, {-.52, 0, -2.55, .52, 2.75, -.02}};
    @Override protected AABB makeBoundingBox(Vec3 at) {
        if (entityData == null) return super.makeBoundingBox(at);
        var b = BOXES[kind().ordinal()];
        Vec3 p = toWorld(b[0], b[1], b[2]).subtract(position()).add(at), q = toWorld(b[3], b[4], b[5]).subtract(position()).add(at);
        return new AABB(p, q);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) setBoundingBox(makeBoundingBox());
        if (STATE.equals(key)) seen = null;
        if (LAST.equals(key)) seenShot = null;
    }
    private State seen;
    private Shot seenShot;
    public State shown() { if (seen == null) { var s = entityData.get(STATE); seen = s.isEmpty() ? new State() : JSON.fromJson(s, State.class); } return seen; }
    public Shot last() { if (seenShot == null) { var s = entityData.get(LAST); seenShot = s.isEmpty() ? new Shot() : JSON.fromJson(s, Shot.class); } return seenShot; }

    @Override public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide()) opener.accept(this);
        return InteractionResult.SUCCESS;
    }

    // ---------------------------------------------------------------- the match, on the server
    State state = new State();
    private final Random dice = new Random();
    private int shots;
    private long busy = -1, think = -1;
    private Runnable then;
    private double skill = .5;
    private PoolPhysics.Shot pool;
    private int[] beforeTurn = {301, 301};
    private int turnPoints;
    private BattingPhysics.Pitch pitch;
    private final List<long[]> rewards = new ArrayList<>();
    FoosballPhysics football;

    void publish() { if (!level().isClientSide()) entityData.set(STATE, JSON.toJson(state)); }
    private long now() { return level().getGameTime(); }
    private ServerLevel city() { return (ServerLevel) level(); }
    private ServerPlayer player(int seat) { return seat < state.ids.length && !state.ids[seat].isEmpty() ? city().getServer().getPlayerList().getPlayer(UUID.fromString(state.ids[seat])) : null; }
    private boolean regular(int seat) { return seat < state.ids.length && state.ids[seat].isEmpty(); }
    private void tell(ServerPlayer p, String text) { p.sendOverlayMessage(Component.literal(text)); }

    boolean act(ServerPlayer p, int what, double[] v) {
        for (double d : v) if (!Double.isFinite(d)) return false;
        boolean mine = state.phase != FREE && state.plays(p.getUUID());
        if (what == LEAVE) { if (mine) leave(p); return mine; }
        if (p.distanceToSqr(getBoundingBox().getCenter()) > (mine ? 40 * 40 : 9 * 9) || p.isSpectator()) return false;
        if (what == JOIN) return join(p, v.length > 0 ? (int) v[0] : 0, v.length > 1 ? Math.clamp((int) v[1], 0, 2) : 0);
        if (!mine) return false;
        if (what == AIM) return aim(p, v);
        if (what != SHOOT) return false;
        return switch (kind()) {
            case BOWLING -> state.phase == PLAY && state.turnOf(p.getUUID()) && v.length >= 4 && bowl(v[0], v[1], v[2], v[3]);
            case BILIARDO -> state.phase == PLAY && state.turnOf(p.getUUID()) && v.length >= 4 && cue(v[0], v[1], v[2], v[3], v.length >= 6 ? new double[] {v[4], v[5]} : null);
            case BATTUTA -> state.phase == SHOT && pitch != null && v.length >= 3 && bat(v[0], v[1], v[2]);
            case FRECCETTE -> state.phase == PLAY && state.turnOf(p.getUUID()) && v.length >= 2 && dart(v[0] + dice.nextGaussian() * .003, v[1] + dice.nextGaussian() * .003);
            case CANESTRO -> state.phase == PLAY && v.length >= 2 && toss(v[0], v[1]);
            case BILIARDINO -> false;
        };
    }
    private boolean join(ServerPlayer p, int mode, int level) {
        var kind = kind();
        if (state.phase == WAIT) {
            if (state.plays(p.getUUID()) || !pay(p)) return false;
            state.who = new String[] {state.who[0], p.getGameProfile().name()};
            state.ids = new String[] {state.ids[0], p.getUUID().toString()};
            begin();
            return true;
        }
        if (state.phase != FREE && state.phase != OVER) { tell(p, "Occupato: gioca " + String.join(" e ", state.who)); return false; }
        if (mode == ALONE && !kind.alone || mode != ALONE && !kind.versus || mode < 0 || mode > 2) return false;
        // the loser of a two-player match may ask for another one: both pay again
        if (!pay(p)) return false;
        state = new State();
        state.mode = mode; state.level = level;
        boolean versus = mode == REGULAR;
        state.who = versus ? new String[] {p.getGameProfile().name(), kind.regular()} : new String[] {p.getGameProfile().name()};
        state.ids = versus ? new String[] {p.getUUID().toString(), ""} : new String[] {p.getUUID().toString()};
        skill = .3 + dice.nextDouble() * .45;
        if (mode == FRIEND) { state.phase = WAIT; state.note = "Aspettiamo un amico: deve cliccare qui anche lui."; publish(); return true; }
        begin();
        return true;
    }
    private boolean pay(ServerPlayer p) {
        int price = kind().price;
        if (p.isCreative()) return true;
        if (NapoliStreet.cash(p) < price) { tell(p, "Servono €" + price + " per giocare a " + kind().label.toLowerCase(Locale.ROOT)); return false; }
        NapoliStreet.credit(p, -price, "expense", kind().label);
        return true;
    }
    private void leave(ServerPlayer p) {
        boolean running = state.phase == PLAY || state.phase == SHOT;
        if (running && state.ids.length == 2) {
            state.winner = 1 - state.seat(p.getUUID());
            state.note = p.getGameProfile().name() + " ha lasciato la partita";
            finish();
        } else reset();
    }
    private void reset() { state = new State(); busy = think = -1; then = null; football = null; pitch = null; rewards.clear(); entityData.set(LIVE, 0L); publish(); }

    private void begin() {
        int n = state.who.length;
        state.phase = PLAY; state.turn = 0; state.score = new int[n]; state.winner = -1; state.note = ""; busy = think = -1; then = null; rewards.clear();
        switch (kind()) {
            case BOWLING -> { state.pins = new int[n][0]; state.standing = 1023; }
            case BILIARDO -> { state.balls = PoolPhysics.rack(dice); state.breaking = true; state.hand = true; state.turn = n == 2 ? dice.nextInt(2) : 0; state.note = "Spacca " + state.who[state.turn]; }
            case BATTUTA -> { state.left = 10; state.note = "Dieci lanci a " + BattingPhysics.SPEEDS[state.level] + " km/h"; wait(50, this::pitch); }
            case FRECCETTE -> { Arrays.fill(state.score, DartRules.START); state.left = 3; beforeTurn = state.score.clone(); turnPoints = 0; }
            case CANESTRO -> { state.until = now() + 60 + HoopPhysics.SECONDS * 20; state.note = "Pronti…"; }
            case BILIARDINO -> { football = new FoosballPhysics(dice.nextLong()); state.until = now() + 40; state.note = "Si gioca a " + FoosballPhysics.GOALS; }
        }
        place();
        publish();
        regularTurn();
    }
    /** everybody to his place: the foul line, the batter's box, the oche */
    private void place() {
        for (int i = 0; i < state.ids.length; i++) {
            var p = player(i);
            if (p == null) continue;
            Vec3 at = switch (kind()) {
                case BOWLING -> toWorld(i * .7, 0, i == 0 ? .9 : 2.6);
                case BATTUTA -> toWorld(-1.1, 0, .1);
                case FRECCETTE -> toWorld(i * .8, 0, DartRules.OCHE + .25 + i * .6);
                case CANESTRO -> toWorld(0, 0, .45);
                default -> null;
            };
            if (at != null) p.teleportTo(city(), at.x, at.y, at.z, Set.of(), getYRot(), 0, true);
        }
    }
    private void wait(int ticks, Runnable what) { busy = now() + ticks; then = what; }
    private Shot send(int what, int ticks, double[] p, double[] before, long seed) {
        var s = new Shot();
        s.n = ++shots; s.what = what; s.ticks = ticks; s.p = p; s.before = before; s.seed = seed; s.at = now(); s.standing = state.standing;
        entityData.set(LAST, JSON.toJson(s));
        return s;
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        if (state.phase == FREE) return;
        for (int i = 0; i < state.ids.length; i++) if (!regular(i)) {
            var p = player(i);
            if (p == null || !p.isAlive() || p.level() != level() || p.distanceToSqr(this) > 45 * 45) {
                if (state.phase == OVER || state.ids.length < 2) reset();
                else { state.winner = 1 - i; state.note = state.who[i] + " se n'è andato"; finish(); }
                return;
            }
        }
        if (kind() == Kind.BILIARDINO && state.phase == PLAY) football();
        if (kind() == Kind.CANESTRO && state.phase == PLAY) hoop();
        if (busy >= 0 && now() >= busy) { var next = then; busy = -1; then = null; if (next != null) next.run(); }
        if (think >= 0 && now() >= think) { think = -1; regularPlays(); }
    }
    private void next(boolean change) {
        if (change && state.who.length == 2) state.turn = 1 - state.turn;
        state.phase = PLAY;
        publish();
        regularTurn();
    }
    private void regularTurn() { if (state.phase == PLAY && regular(state.turn) && kind() != Kind.BILIARDINO) think = now() + 36 + dice.nextInt(22); }
    private void regularPlays() {
        if (state.phase != PLAY || !regular(state.turn)) return;
        switch (kind()) {
            case BOWLING -> { var t = BowlingPhysics.think(state.standing, skill, dice); bowl(t.x(), t.angle(), t.power(), t.spin()); }
            case BILIARDO -> {
                double[] spot = null;
                if (state.breaking) spot = new double[] {(dice.nextDouble() - .5) * .3, .68};
                else if (state.hand) spot = handSpot();
                var table = state.balls.clone();
                if (spot != null) { table[0] = spot[0]; table[1] = spot[1]; }
                var a = state.breaking ? new PoolPhysics.Aim(StrictMath.atan2(-table[0], table[1] + .56) + dice.nextGaussian() * .01, .93, 0, 0) : PoolPhysics.think(table, state.group[state.turn], skill, dice);
                state.balls = table; state.hand = false; publish();
                entityData.set(LIVE, packAim(a.angle(), a.power()));
                wait(26, () -> { if (!cue(a.angle(), a.power(), a.side(), a.follow(), null)) { state.hand = true; regularTurn(); } });
            }
            case FRECCETTE -> { var d = DartRules.think(state.score[state.turn], skill, dice); dart(d[0], d[1]); }
            default -> {}
        }
    }
    private double[] handSpot() {
        double[] best = {state.balls[0], state.balls[1]};
        double worth = -1;
        for (int i = 0; i < 24 || worth < 0 && i < 600; i++) {
            double x = (dice.nextDouble() - .5) * .9, z = (dice.nextDouble() - .5) * 2;
            if (!PoolPhysics.free(state.balls, x, z, 0)) continue;
            var t = state.balls.clone(); t[0] = x; t[1] = z;
            var a = PoolPhysics.think(t, state.group[state.turn], 1, new Random(1));
            var s = PoolPhysics.play(t, a.angle(), a.power(), 0, a.follow(), false);
            double w = PoolPhysics.good(t, s, state.group[state.turn]) ? 1 : 0;
            if (w > worth) { worth = w; best = new double[] {x, z}; if (w > 0) break; }
        }
        return best;
    }
    public static long packAim(double angle, double power) { return 1L << 40 | Math.round((Math.IEEEremainder(angle, 2 * Math.PI) / (2 * Math.PI) + .5) * 65535) | Math.round(Math.clamp(power, 0, 1) * 255) << 16; }
    /** angle and pull of the cue somebody is holding, or null */
    public static double[] aimed(long live) { return (live >> 40 & 1) == 0 ? null : new double[] {((live & 65535) / 65535. - .5) * 2 * Math.PI, (live >> 16 & 255) / 255.}; }
    private boolean aim(ServerPlayer p, double[] v) {
        if (kind() == Kind.BILIARDINO && football != null && v.length >= 2) {
            int s = state.seat(p.getUUID());
            football.want[s] = Math.clamp(v[0], -1, 1) * (s == 0 ? 1 : -1);
            if (v[1] > .5 && football.kick[s] <= 0) football.kick[s] = .16;
            return true;
        }
        if (kind() == Kind.BILIARDO && state.phase == PLAY && state.turnOf(p.getUUID()) && v.length >= 2) {
            entityData.set(LIVE, packAim(v[0], v[1]));
            if (state.hand && v.length >= 4 && allowed(v[2], v[3]) && (state.balls[0] != v[2] || state.balls[1] != v[3])) { state.balls[0] = v[2]; state.balls[1] = v[3]; publish(); }
            return true;
        }
        return false;
    }
    /** behind the line for the break, anywhere after a foul */
    private boolean allowed(double x, double z) { return PoolPhysics.free(state.balls, x, z, 0) && (!state.breaking || z > .55); }

    // ---------------------------------------------------------------- bowling
    private boolean bowl(double x, double angle, double power, double spin) {
        long seed = dice.nextLong();
        double[] p = {Math.clamp(x, -.48, .48), Math.clamp(angle, -.12, .12), Math.clamp(power, 0, 1), Math.clamp(spin, -1, 1)};
        var roll = BowlingPhysics.play(state.standing, p[0], p[1], p[2], p[3], seed);
        int ticks = (int) (roll.seconds * 20) + 38;
        send(1, ticks, p, new double[0], seed);
        state.phase = SHOT; state.note = "";
        publish();
        var who = player(state.turn);
        if (who != null) who.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
        wait(ticks, () -> bowled(roll));
        return true;
    }
    private void bowled(BowlingPhysics.Roll roll) {
        int t = state.turn, down = Integer.bitCount(state.standing) - Integer.bitCount(roll.standing);
        boolean fresh = state.standing == 1023;
        var pins = new ArrayList<Integer>();
        for (int n : state.pins[t]) pins.add(n);
        pins.add(down);
        state.pins[t] = pins.stream().mapToInt(Integer::intValue).toArray();
        var totals = BowlingPhysics.totals(pins);
        state.score[t] = totals.isEmpty() ? 0 : totals.getLast();
        var turn = BowlingPhysics.turn(pins);
        state.note = roll.standing == 0 ? fresh ? "STRIKE!" : "SPARE!" : roll.gutter && down == 0 ? "Canaletta…" : down == 0 ? "Niente" : down == 1 ? "Un birillo" : down + " birilli";
        boolean over = turn[0] == 10;
        state.standing = over || turn[1] == 0 || roll.standing == 0 ? 1023 : roll.standing;
        if (Arrays.stream(state.pins).allMatch(p -> BowlingPhysics.turn(Arrays.stream(p).boxed().toList())[0] == 10)) {
            if (state.score.length == 2) state.winner = state.score[0] == state.score[1] ? -1 : state.score[0] > state.score[1] ? 0 : 1;
            for (int i = 0; i < state.score.length; i++) record(i, state.score[i]);
            finish();
        } else next(over || turn[1] == 0);
    }

    // ---------------------------------------------------------------- billiards
    private boolean cue(double angle, double power, double side, double follow, double[] spot) {
        // the white may lie in the jaws of a pocket: from where it stopped it can always be played
        boolean moved = spot != null && Math.hypot(spot[0] - state.balls[0], spot[1] - state.balls[1]) > .001;
        if (state.hand && moved) { if (!allowed(spot[0], spot[1])) return false; state.balls[0] = spot[0]; state.balls[1] = spot[1]; }
        if (PoolPhysics.down(state.balls, 0)) return false;
        double[] p = {angle, Math.clamp(power, .02, 1), Math.clamp(side, -1, 1), Math.clamp(follow, -1, 1)}, before = state.balls.clone();
        pool = PoolPhysics.play(before, p[0], p[1], p[2], p[3], false);
        int ticks = (int) (pool.seconds * 20) + 12;
        send(1, ticks, p, before, 0);
        entityData.set(LIVE, 0L);
        state.phase = SHOT; state.hand = false; state.note = "";
        publish();
        wait(ticks, this::settled);
        return true;
    }
    private void settled() {
        int t = state.turn, group = state.group[t];
        boolean brk = state.breaking, versus = state.who.length == 2, scratch = pool.potted.contains(0);
        var before = state.balls;
        boolean ready = PoolPhysics.cleared(before, group);
        boolean foul = scratch || pool.first < 0 || versus && !brk && !PoolPhysics.legal(before, pool.first, group);
        state.balls = pool.end; state.breaking = false; state.hand = false;
        state.thrown++;
        if (!versus) state.score[0] = state.thrown;
        boolean eight = pool.potted.contains(8);
        if (eight && brk) { respot(); eight = false; }
        if (eight) {
            boolean all = !versus && java.util.stream.IntStream.range(1, 16).allMatch(b -> PoolPhysics.down(state.balls, b));
            boolean won = versus ? ready && !foul : all && !scratch;
            state.winner = versus ? won ? t : 1 - t : won ? 0 : -2;
            state.note = won ? "La otto è dentro!" : "La otto fuori turno: partita persa";
            finish();
            return;
        }
        boolean kept = false;
        for (int b : pool.potted) if (PoolPhysics.own(b, group)) kept = true;
        if (kept && group == 0 && versus && !brk && !foul) {
            int first = pool.potted.stream().filter(b -> b != 0 && b != 8).findFirst().orElse(1);
            state.group[t] = first < 8 ? 1 : 2; state.group[1 - t] = 3 - state.group[t];
            state.note = state.who[t] + ": le " + (first < 8 ? "piene" : "spezzate");
        }
        if (foul) {
            state.note = scratch ? "Bianca in buca: palla in mano" : pool.first < 0 ? "Nessuna palla toccata: palla in mano" : "Palla sbagliata: palla in mano";
            state.hand = true;
            if (scratch) { state.balls[0] = 0; state.balls[1] = .56; for (int i = 0; i < 60 && !PoolPhysics.free(state.balls, state.balls[0], state.balls[1], 0); i++) { state.balls[0] = (dice.nextDouble() - .5) * .8; state.balls[1] = .56 + (dice.nextDouble() - .5) * .6; } }
        }
        next(foul || !kept);
    }
    private void respot() {
        state.balls[16] = 0; state.balls[17] = -.56;
        while (!PoolPhysics.free(state.balls, state.balls[16], state.balls[17], 8) && state.balls[17] > -1.05) state.balls[17] -= .015;
    }

    // ---------------------------------------------------------------- batting
    private void pitch() {
        pitch = BattingPhysics.pitch(state.level, dice);
        state.phase = SHOT; state.note = "";
        publish();
        int ticks = (int) ((BattingPhysics.WINDUP + pitch.flight()) * 20) + 34;
        send(2, ticks, new double[] {pitch.kmh(), pitch.x(), pitch.y()}, new double[0], 0);
        wait(ticks, () -> batted(pitch, BattingPhysics.TAKEN));
    }
    private boolean bat(double when, double x, double y) {
        // nobody can have hit a ball the machine has not thrown yet
        if (now() - last().at < BattingPhysics.WINDUP * 20 - 6) return false;
        var thrown = pitch;
        var hit = BattingPhysics.swing(thrown, when, Math.clamp(x, -.6, .6), Math.clamp(y, .2, 1.6));
        send(3, 40, new double[] {when, x, y}, new double[] {thrown.kmh(), thrown.x(), thrown.y()}, 0);
        var p = player(0);
        if (p != null) p.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
        batted(thrown, hit);
        return true;
    }
    private void batted(BattingPhysics.Pitch thrown, BattingPhysics.Hit hit) {
        pitch = null;
        state.left--;
        state.score[0] += BattingPhysics.points(hit.outcome());
        state.note = switch (hit.outcome()) {
            case PRESA -> thrown.strike() ? "Guardata: era buona" : "Lasciata andare";
            case STRIKE -> "A vuoto";
            case FOUL -> "Foul";
            case A_TERRA -> "Palla a terra";
            case VALIDA -> "Valida! " + (int) hit.metres() + " m";
            case VOLATA -> "Volata, " + (int) hit.metres() + " m";
            case FUORICAMPO -> "FUORICAMPO! " + (int) hit.metres() + " m";
        };
        if (BattingPhysics.points(hit.outcome()) > 0) state.thrown = Math.max(state.thrown, (int) hit.metres());
        state.phase = PLAY;
        if (state.left <= 0) { publish(); wait(44, () -> { record(0, state.thrown); finish(); }); }
        else { publish(); wait(58, this::pitch); }
    }

    // ---------------------------------------------------------------- darts
    private boolean dart(double x, double y) {
        if (busy >= 0) return false;
        send(1, 14, new double[] {Math.clamp(x, -.6, .6), Math.clamp(y, -.6, .6)}, new double[0], 0);
        state.phase = SHOT;
        publish();
        wait(14, () -> landed(x, y));
        return true;
    }
    private void landed(double x, double y) {
        int t = state.turn;
        var hit = DartRules.score(x, y);
        int points = hit[0] * hit[1];
        state.balls = Arrays.copyOf(state.balls, state.balls.length + 2);
        state.balls[state.balls.length - 2] = x; state.balls[state.balls.length - 1] = y;
        state.left--; state.thrown++;
        state.note = DartRules.name(hit);
        boolean bust = points > state.score[t];
        if (bust) { state.score[t] = beforeTurn[t]; state.note = "Sballato!"; turnPoints = 0; }
        else { state.score[t] -= points; turnPoints += points; }
        if (state.score[t] == 0) { record(t, turnPoints); state.winner = t; state.note = "Chiuso con " + DartRules.name(hit) + "!"; finish(); return; }
        if (bust || state.left == 0) {
            if (!bust) { record(t, turnPoints); state.note = "Tre frecce: " + turnPoints; }
            state.phase = SHOT;
            publish();
            wait(34, () -> { state.balls = new double[0]; state.left = 3; turnPoints = 0; beforeTurn = state.score.clone(); state.note = ""; next(true); });
        } else next(false);
    }

    // ---------------------------------------------------------------- the basketball machine
    private boolean toss(double power, double aim) {
        long left = state.until - now();
        if (left <= 0 || left > HoopPhysics.SECONDS * 20 || busy >= 0) return false;
        var ball = HoopPhysics.play(power, aim);
        send(1, 40, new double[] {power, aim}, new double[0], 0);
        busy = now() + 7; then = null;
        if (ball.in) rewards.add(new long[] {now() + (long) (ball.when * 20), left <= HoopPhysics.LAST * 20 ? 3 : 2});
        return true;
    }
    private void hoop() {
        long left = state.until - now();
        if (left == HoopPhysics.SECONDS * 20) { state.note = "Via!"; publish(); }
        if (left == HoopPhysics.LAST * 20) { state.note = "Ultimi secondi: canestri da tre!"; publish(); }
        for (var it = rewards.iterator(); it.hasNext(); ) { var r = it.next(); if (now() >= r[0]) { state.score[0] += (int) r[1]; it.remove(); publish(); } }
        if (left < -30) { record(0, state.score[0]); state.note = state.score[0] + " punti"; finish(); }
    }

    // ---------------------------------------------------------------- table football
    private void football() {
        if (now() < state.until) { entityData.set(LIVE, football.pack()); return; }
        for (int s = 0; s < state.who.length; s++) if (regular(s)) football.think(s, skill);
        int goal = football.tick();
        entityData.set(LIVE, football.pack());
        if (football.knocked) playSound(football.kick[0] > 0 || football.kick[1] > 0 ? GameSounds.KICK : GameSounds.WOOD, .5f, .9f + dice.nextFloat() * .2f);
        if (football.walled) playSound(GameSounds.WOOD, .35f, 1.2f + dice.nextFloat() * .2f);
        if (goal < 0) return;
        state.score[goal]++;
        playSound(GameSounds.GOAL, .9f, 1);
        state.note = "Gol di " + state.who[goal] + "!";
        if (state.score[goal] >= FoosballPhysics.GOALS) { state.winner = goal; finish(); return; }
        football.serve(1 - goal);
        state.until = now() + 34;
        publish();
    }

    // ---------------------------------------------------------------- the end
    private void finish() {
        state.phase = OVER; busy = think = -1; then = null; pitch = null;
        entityData.set(LIVE, football == null ? 0L : football.pack());
        if (kind() == Kind.BILIARDO || kind() == Kind.BILIARDINO) for (int i = 0; i < state.ids.length; i++) {
            var p = player(i);
            if (p == null || state.ids.length < 2) continue;
            var all = new HashMap<>(p.getAttachedOrElse(STREAKS, Map.of()));
            int run = state.winner == i ? all.getOrDefault(kind().name(), 0) + 1 : 0;
            all.put(kind().name(), run);
            p.setAttached(STREAKS, Map.copyOf(all));
            record(i, run);
        }
        publish();
        // the place is free again when they walk away
        wait(20 * 25, this::reset);
    }
    private void record(int seat, int value) {
        var p = player(seat);
        if (p == null || value <= 0) return;
        if (GameRecords.submit(city(), kind().board, state.who[seat], value, blockPosition())) {
            state.note = "NUOVO RECORD: " + value + " " + kind().board.unit;
            p.sendSystemMessage(Component.literal("Nuovo record della sala, " + kind().board.label.toLowerCase(Locale.ROOT) + ": " + value + " " + kind().board.unit + ". Domani sei sul giornale."));
        }
    }
}
