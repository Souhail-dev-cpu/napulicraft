package dev.napuli.client;

import dev.napuli.SportAction.Move;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Key frames of the sports gestures. Written like a stage direction: tick, then "channel value" pairs; what is not named is neutral.
 * Angles in degrees, lengths in metres. The right side does the action; {@link #mirror} makes the left one.
 * <pre>
 * X right  Y up  Z forward          the whole body moves
 * LEAN forward  TURN left  ROLL right   the whole body turns around the hips
 * BOW forward  TWIST left  BANK right   chest over the hips
 * HP up  HY left  HR right           head
 * RA/LA raise (0 hanging, 90 in front, 180 overhead)  RO/LO away from the body  RY/LY inwards  RE/LE elbow
 * RL/LL leg forward  RS/LS leg sideways  RF/LF foot turned out  RK/LK knee
 * </pre>
 */
final class SportMotion {
    static final String[] NAMES = {"X", "Y", "Z", "LEAN", "TURN", "ROLL", "BOW", "TWIST", "BANK", "HP", "HY", "HR",
            "RA", "RO", "RY", "RE", "LA", "LO", "LY", "LE", "RL", "RS", "RF", "RK", "LL", "LS", "LF", "LK"};
    static final int X = 0, Y = 1, Z = 2, LEAN = 3, TURN = 4, ROLL = 5, BOW = 6, TWIST = 7, BANK = 8, HP = 9, HY = 10, HR = 11, RA = 12, LA = 16, RL = 20, LL = 24, SIZE = 28;
    private static final Map<String, Integer> INDEX = new java.util.HashMap<>();
    static { for (int i = 0; i < SIZE; i++) INDEX.put(NAMES[i], i); }

    private record Key(float at, float[] pose) {}
    static final class Clip {
        final List<Key> keys = new ArrayList<>();
        boolean loop;
        Clip key(double at, String pose) {
            var values = new float[SIZE];
            if (!pose.isBlank()) { var words = pose.trim().split("\\s+"); for (int i = 0; i < words.length; i += 2) values[INDEX.get(words[i])] = Float.parseFloat(words[i + 1]); }
            keys.add(new Key((float) at, values));
            return this;
        }
        Clip loop() { loop = true; return this; }
        private float slope(int i, int c) { var a = keys.get(i); var b = keys.get(i + 1); return (b.pose[c] - a.pose[c]) / (b.at - a.at); }
        /** speed at a key: smooth through it, but still where the movement turns back, so nothing overshoots */
        private float tangent(int i, int c) {
            int last = keys.size() - 1;
            float before, after;
            if (loop && (i == 0 || i == last)) { before = slope(last - 1, c); after = slope(0, c); }
            else if (i == 0 || i == last) return 0;
            else { before = slope(i - 1, c); after = slope(i, c); }
            return before * after <= 0 ? 0 : 2 * before * after / (before + after);
        }
        void sample(float t, float[] out) {
            int last = keys.size() - 1;
            t = Math.clamp(t, keys.getFirst().at, keys.get(last).at);
            int i = 0;
            while (i < last - 1 && t > keys.get(i + 1).at) i++;
            var a = keys.get(i); var b = keys.get(i + 1);
            float h = b.at - a.at, s = (t - a.at) / h, s2 = s * s, s3 = s2 * s;
            for (int c = 0; c < SIZE; c++)
                out[c] = (2 * s3 - 3 * s2 + 1) * a.pose[c] + (s3 - 2 * s2 + s) * h * tangent(i, c) + (3 * s2 - 2 * s3) * b.pose[c] + (s3 - s2) * h * tangent(i + 1, c);
        }
    }
    private static final Map<Move, Clip> CLIPS = new EnumMap<>(Move.class);
    static Clip clip(Move move) { return CLIPS.get(move); }
    private static Clip clip(Move move, Clip clip) { CLIPS.put(move, clip); return clip; }
    private static Clip of(Move move) { return clip(move, new Clip()); }

    /** the same gesture done with the other side */
    static void mirror(float[] p) {
        for (int c : new int[] {X, TURN, ROLL, TWIST, BANK, HY, HR}) p[c] = -p[c];
        for (int k = 0; k < 4; k++) { float a = p[RA + k]; p[RA + k] = p[LA + k]; p[LA + k] = a; float l = p[RL + k]; p[RL + k] = p[LL + k]; p[LL + k] = l; }
    }

    static {
        // ---------------------------------------------------------------- football: the ball leaves the foot at Move.contact
        of(Move.PASS).key(0, "").key(1.6, "Y -.03 BOW 6 TWIST -14 RL -34 RF 40 RS 8 RK 52 LL 8 LK 20 LA 34 LO 42 LE 25 RA -18 RO 14 RE 25")
                .key(3, "Y -.03 BOW 10 TWIST 4 HP -10 RL 24 RF 62 RS 5 RK 16 LL 0 LK 18 LA 10 LO 38 LE 25 RA 6 RO 16 RE 25")
                .key(5, "BOW 6 TWIST 16 RL 46 RF 50 RK 12 LK 12 LA -14 LO 30 LE 20 RA 24 RO 14 RE 25").key(10, "");
        of(Move.DRIVE).key(0, "").key(2.4, "Y -.05 LEAN -6 BOW 8 TWIST -26 HP -12 RL -52 RS 12 RK 98 LL 16 LK 26 LA 66 LO 62 LE 22 RA -34 RO 26 RE 30")
                .key(4, "Y -.05 LEAN -4 BOW 20 TWIST 4 HP -16 RL 22 RK 26 LL 2 LK 24 LA 22 LO 62 LE 18 RA -8 RO 26 RE 25")
                .key(6.2, "Y .04 LEAN -8 BOW 18 TWIST 30 RL 92 RS -10 RK 6 LL -8 LK 6 LA -22 LO 34 LE 22 RA 36 RO 22 RE 28")
                .key(9.5, "BOW 10 TWIST 14 RL 44 RK 46 LK 10 LA 8 LO 22 LE 18 RA 6 RO 14 RE 22").key(15, "");
        of(Move.CURL).key(0, "").key(2.4, "Y -.05 LEAN -4 ROLL -10 BOW 6 TWIST -32 HP -12 RL -46 RS 28 RF 30 RK 92 LL 14 LK 26 LA 60 LO 74 LE 18 RA -34 RO 30 RE 30")
                .key(4, "Y -.05 ROLL -13 BOW 16 TWIST 2 HP -14 RL 20 RS 16 RF 42 RK 24 LL 2 LK 24 LA 26 LO 72 LE 18 RA -8 RO 26 RE 25")
                .key(6.4, "ROLL -8 BOW 12 TWIST 40 RL 74 RS -26 RF 16 RK 14 LK 10 LA -26 LO 42 LE 24 RA 34 RO 26 RE 26")
                .key(10, "BOW 6 TWIST 18 RL 34 RS -8 RK 40 LK 10 LA 4 LO 22 LE 18 RA 6 RO 14 RE 20").key(15, "");
        of(Move.CHIP).key(0, "").key(2.2, "Y -.06 BOW 14 TWIST -10 HP -18 RL -26 RK 84 LL 12 LK 34 LA 34 LO 48 LE 25 RA -22 RO 24 RE 28")
                .key(4, "Y -.06 BOW 4 HP -14 RL 18 RK 40 LL 4 LK 32 LA 30 LO 56 LE 22 RA 4 RO 32 RE 25")
                .key(6, "BOW -12 HP 8 RL 44 RK 34 LL 2 LK 18 LA 30 LO 62 LE 20 RA 28 RO 40 RE 22").key(13, "");
        of(Move.CROSS).key(0, "").key(2.4, "Y -.06 ROLL -14 TURN -14 BOW 8 TWIST -34 HP -12 RL -48 RS 30 RF 26 RK 96 LL 18 LK 30 LA 58 LO 84 LE 14 RA -36 RO 32 RE 28")
                .key(4, "Y -.06 ROLL -19 TURN 2 BOW 14 TWIST 2 HP -14 RL 24 RS 22 RF 40 RK 20 LL 4 LK 28 LA 28 LO 84 LE 14 RA -8 RO 30 RE 25")
                .key(6.8, "ROLL -10 TURN 24 BOW 8 TWIST 40 RL 82 RS -28 RF 12 RK 12 LK 12 LA -20 LO 50 LE 22 RA 34 RO 30 RE 26")
                .key(10.5, "TURN 14 BOW 4 TWIST 16 HP 8 RL 30 RS -6 RK 42 LK 10 LA 6 LO 26 LE 16 RA 8 RO 16 RE 20").key(16, "");
        // the skills: a full turn over the ball, a dropped shoulder, a step across
        of(Move.ROULETTE).key(0, "").key(3, "Y -.07 TURN -86 BOW 8 HP -14 RL 40 RK 26 LL 6 LK 30 RA 20 RO 56 RE 30 LA 20 LO 56 LE 30").key(6.5, "Y -.04 TURN -190 BOW 6 HP -14 RL -24 RK 44 LL 24 LK 30 RA 14 RO 66 RE 24 LA 14 LO 66 LE 24")
                .key(10, "Y -.05 TURN -300 BOW 10 HP -8 RL 30 RK 34 LL -16 LK 26 RA 16 RO 46 RE 30 LA 16 LO 46 LE 30").key(13, "TURN -360");
        of(Move.FEINT).key(0, "").key(3, "Y -.12 ROLL 16 BOW 16 TWIST -16 BANK 14 HP -8 RL 20 RS 22 RK 30 LL 24 LK 58 RA 12 RO 46 RE 40 LA 34 LO 30 LE 50").key(6, "Y -.08 ROLL -14 BOW 14 TWIST 12 BANK -8 RL 40 RS -8 RK 40 LL -8 LS 16 LK 30 RA 34 RO 26 RE 50 LA 4 LO 46 LE 40").key(10, "");
        of(Move.SIDE_STEP).key(0, "").key(2.5, "Y -.07 ROLL 12 BOW 14 HP -14 RL 26 RS 26 RF 34 RK 22 LL 10 LK 44 RA 4 RO 54 RE 24 LA 22 LO 40 LE 40").key(5.5, "Y -.05 ROLL 9 BOW 12 RL 10 RS -14 RK 34 LL 20 LS 20 LK 26 RA 26 RO 36 RE 30 LA 0 LO 46 LE 30").key(9, "");
        of(Move.VOLLEY).key(0, "").key(2.2, "Y -.04 ROLL -18 BOW -4 TWIST -30 HP -8 RL 24 RS 46 RK 104 LL 6 LK 24 LA 50 LO 80 LE 16 RA -20 RO 50 RE 30")
                .key(4, "Y -.02 ROLL -32 BANK -8 TWIST 6 HP -10 HR 14 RL 62 RS 52 RK 12 LL 4 LK 22 LA 30 LO 92 LE 12 RA 6 RO 58 RE 25")
                .key(6.4, "Y .02 ROLL -22 TWIST 38 RL 84 RS 10 RK 10 LK 12 LA -10 LO 66 LE 20 RA 40 RO 40 RE 25").key(10, "TWIST 12 RL 26 RK 40 LK 14 LO 24 RO 20 LE 15 RE 15").key(15, "");
        of(Move.HEADER).key(0, "").key(2.5, "Y -.2 BOW 22 RL 40 RK 72 LL 30 LK 66 RA -46 RO 14 RE 22 LA -46 LO 14 LE 22 HP 22")
                .key(5, "Y .42 BOW -20 HP 6 RL -26 RK 62 LL -16 LK 50 RA 62 RO 46 RE 74 LA 62 LO 46 LE 74")
                .key(7, "Y .58 BOW 30 HP -26 RL 22 RK 30 LL 18 LK 26 RA -30 RO 44 RE 62 LA -30 LO 44 LE 62")
                .key(10, "Y .3 BOW 20 HP -8 RL 10 RK 18 LL 6 LK 12 RA -8 RO 36 RE 40 LA -8 LO 36 LE 40")
                .key(12.5, "Y -.12 BOW 16 RL 30 RK 58 LL 28 LK 54 RA 14 RO 30 RE 30 LA 14 LO 30 LE 30").key(19, "");
        // one leg folded under, the other stretched towards the ball, a hand on the grass
        of(Move.SLIDE).key(0, "").key(2, "Y -.28 LEAN -26 BOW 18 RL 46 RK 30 LL -8 LK 66 RA 20 RO 40 RE 40 LA -26 LO 34 LE 20")
                .key(5, "Y -.58 LEAN -58 ROLL -14 BOW 28 HP 16 RL 32 RS 4 RK 4 LL 40 LS 26 LK 116 RA 52 RO 62 RE 26 LA -46 LO 42 LE 8")
                .key(13, "Y -.6 LEAN -56 ROLL -16 BOW 30 HP 14 RL 34 RS 2 RK 10 LL 42 LS 28 LK 118 RA 42 RO 56 RE 30 LA -44 LO 40 LE 10")
                .key(18, "Y -.44 LEAN -6 BOW 38 RL 62 RK 88 LL -2 LK 92 RA 22 RO 24 RE 20 LA 34 LO 16 LE 12").key(24, "");
        of(Move.TACKLE).key(0, "").key(3, "Y -.13 LEAN -6 BOW 16 TWIST 16 HP -12 RL 50 RF 34 RK 14 LL 12 LK 46 RA -14 RO 40 RE 30 LA 26 LO 46 LE 34")
                .key(5, "Y -.1 BOW 14 TWIST 10 RL 34 RF 26 RK 26 LL 8 LK 36 RA -4 RO 34 RE 30 LA 16 LO 36 LE 30").key(10, "");
        of(Move.THROW_IN).key(0, "RA 60 RE 60 LA 60 LE 60 RY 12 LY 12").key(6, "Y -.04 LEAN -4 BOW -24 HP 6 RA 168 RE 104 RY 10 LA 168 LE 104 LY 10 RL -24 RK 34 LL 18 LK 24")
                .key(10, "BOW 18 HP 0 RA 146 RE 16 RY 8 LA 146 LE 16 LY 8 RL -20 RK 22 LL 10 LK 12").key(13, "BOW 26 RA 84 RE 10 LA 84 LE 10 RL -8 RK 30 LL 8 LK 14").key(19, "");
        // the push-off step, the far leg first and the near one after it, full stretch, landing on the side, up from the knee
        of(Move.DIVE_HIGH).key(0, "Y -.06 BOW 16 RL 14 RK 28 LL 14 LK 28 RA 30 RO 30 RE 50 LA 30 LO 30 LE 50")
                .key(2.2, "Y -.2 ROLL 14 BOW 20 RL 38 RS 20 RK 66 LL 6 LS 12 LK 34 RA 26 RO 34 RE 50 LA 10 LO 24 LE 40")
                .key(5, "Y .02 ROLL 46 BOW 4 RL -4 RS 6 RK 12 LL 44 LK 78 RA 138 RO 6 RE 26 LA 130 LE 30 HR -14")
                .key(8, "Y .16 ROLL 78 BOW -6 RL -12 RK 6 LL 34 LK 62 RA 176 RE 2 LA 172 LO -8 LE 6 HR -20")
                .key(12, "Y -.22 ROLL 90 RL -2 RK 14 LL 30 LK 54 RA 174 RE 6 LA 164 LO -8 LE 16 HR -14")
                .key(15, "Y -.56 ROLL 92 BOW 8 RL 18 RK 30 LL 38 LK 60 RA 160 RE 22 LA 128 LO -6 LE 48 HR -10")
                .key(22, "Y -.58 ROLL 90 BOW 18 RL 32 RK 48 LL 46 LK 70 RA 128 RE 54 LA 96 LE 78 HR -6")
                .key(29, "Y -.4 ROLL 18 BOW 34 RL 12 RK 104 LL 70 LK 84 RA 40 RO 24 RE 20 LA 42 LO 10 LE 30").key(36, "");
        of(Move.DIVE_LOW).key(0, "Y -.06 BOW 16 RL 14 RK 28 LL 14 LK 28 RA 30 RO 30 RE 50 LA 30 LO 30 LE 50")
                .key(2, "Y -.3 ROLL 30 BOW 22 RL 34 RS 8 RK 92 LL 4 LS 24 LK 26 RA 66 RO 20 RE 20 LA 60 LO 10 LE 30")
                .key(4, "Y -.46 ROLL 66 BOW 14 RL 24 RK 62 LL 18 LK 34 RA 132 RE 8 LA 124 LO -6 LE 14 HR -20")
                .key(6, "Y -.57 ROLL 88 BOW 8 RL 12 RK 34 LL 28 LK 42 RA 168 RE 2 LA 156 LO -8 LE 8 HR -18")
                .key(10, "Y -.58 ROLL 92 BOW 12 RL 22 RK 38 LL 38 LK 56 RA 152 RE 24 LA 120 LO -6 LE 50 HR -10")
                .key(17, "Y -.58 ROLL 90 BOW 20 RL 34 RK 50 LL 48 LK 72 RA 122 RE 58 LA 92 LE 80 HR -6")
                .key(24, "Y -.4 ROLL 16 BOW 34 RL 12 RK 104 LL 70 LK 84 RA 40 RO 24 RE 20 LA 42 LO 10 LE 30").key(31, "");
        of(Move.CATCH_HIGH).key(0, "").key(2.4, "Y -.18 BOW 14 RL 34 RK 64 LL 26 LK 58 RA 40 RE 60 LA 40 LE 60 HP 24")
                .key(5, "Y .44 BOW -4 HP 22 RL 62 RK 86 LL -8 LK 14 RA 170 RY 6 RE 8 LA 170 LY 6 LE 8").key(8, "Y .3 HP 6 RL 40 RK 66 LL -4 LK 18 RA 130 RE 70 RY 14 LA 130 LE 70 LY 14")
                .key(11, "Y -.12 BOW 16 RL 30 RK 58 LL 26 LK 52 RA 54 RE 104 RY 30 LA 54 LE 104 LY 30").key(18, "BOW 6 RA 48 RE 100 RY 30 LA 48 LE 100 LY 30");
        of(Move.CATCH_LOW).key(0, "").key(4, "Y -.24 BOW 46 HP -6 RL 48 RK 84 LL 40 LK 78 RA 62 RE 14 RY 10 LA 62 LE 14 LY 10")
                .key(8, "Y -.12 BOW 28 RL 30 RK 58 LL 26 LK 52 RA 54 RE 86 RY 26 LA 54 LE 86 LY 26").key(15, "BOW 6 RA 48 RE 100 RY 30 LA 48 LE 100 LY 30");
        of(Move.GOAL_THROW).key(0, "RA 48 RE 100 RY 30 LA 48 LE 100 LY 30").key(5, "LEAN -8 BOW -8 TWIST -44 HY 30 RA -96 RO 24 RE 6 LA 84 LO 10 LE 14 RL -22 RK 30 LL 26 LK 16")
                .key(8, "BOW 14 TWIST 14 RA 150 RO 6 RE 4 LA 20 LO 30 LE 40 RL -14 RK 30 LL 14 LK 26").key(11, "BOW 26 TWIST 34 RA 56 RE 14 LA -26 LO 22 LE 40 RL 4 RK 34 LL 10 LK 22").key(17, "");
        of(Move.KEEPER_READY).loop().key(0, "Y -.1 BOW 20 RL 24 RS 9 RK 46 LL 24 LS 9 LK 46 RA 34 RO 32 RE 46 LA 34 LO 32 LE 46 HP 12")
                .key(6, "Y -.07 BOW 18 RL 20 RS 9 RK 38 LL 20 LS 9 LK 38 RA 38 RO 36 RE 42 LA 38 LO 36 LE 42 HP 12").key(12, "Y -.1 BOW 20 RL 24 RS 9 RK 46 LL 24 LS 9 LK 46 RA 34 RO 32 RE 46 LA 34 LO 32 LE 46 HP 12");
        // the fist in the air twice, then the arms wide to the crowd
        of(Move.CELEBRATE).key(0, "").key(4, "Y -.12 BOW 14 RL 30 RK 58 LL 26 LK 54 RA 30 RE 100 LA -20 LO 20 LE 50").key(8, "Y .46 BOW -8 HP 18 TWIST 12 RL 48 RK 92 LL -14 LK 40 RA 176 RE 12 LA 26 LO 34 LE 84")
                .key(12, "Y -.1 BOW 12 RL 28 RK 54 LL 26 LK 52 RA 96 RE 104 LA 10 LO 26 LE 70").key(16, "Y .46 BOW -8 HP 18 TWIST -12 RL -14 RK 40 LL 48 LK 92 RA 176 RE 12 LA 26 LO 34 LE 84")
                .key(21, "Y -.06 BOW -6 HP 14 RL 14 RK 30 LL 12 LK 26 RA 60 RO 84 RE 8 LA 60 LO 84 LE 8").key(29, "BOW -12 HP 20 BANK 8 RA 70 RO 92 RE 10 LA 70 LO 92 LE 10 RL 6 RK 10")
                .key(37, "BOW -12 HP 20 BANK -8 RA 70 RO 92 RE 10 LA 70 LO 92 LE 10 LL 6 LK 10").key(44, "");
        of(Move.DESPAIR).key(0, "").key(8, "BOW 14 HP -24 RA 146 RO 26 RY 34 RE 128 LA 146 LO 26 LY 34 LE 128 RL 8 RK 14 LL 8 LK 14")
                .key(30, "BOW 22 HP -32 HR 6 RA 144 RO 26 RY 34 RE 130 LA 144 LO 26 LY 34 LE 130 RL 12 RK 22 LL 10 LK 20").key(44, "");

        // ---------------------------------------------------------------- basketball
        of(Move.DRIBBLE).loop().key(0, "Y -.08 BOW 16 TWIST 6 RL 22 RS 6 RK 40 LL 14 LS 6 LK 32 RA 34 RO 16 RE 62 LA 36 LO 34 LE 78 HP 12")
                .key(3, "Y -.1 BOW 18 TWIST 6 RL 24 RS 6 RK 44 LL 16 LS 6 LK 36 RA 28 RO 14 RE 22 LA 36 LO 34 LE 78 HP 12")
                .key(6, "Y -.08 BOW 16 TWIST 6 RL 22 RS 6 RK 40 LL 14 LS 6 LK 32 RA 32 RO 15 RE 40 LA 38 LO 36 LE 76 HP 12")
                .key(10, "Y -.08 BOW 16 TWIST 6 RL 22 RS 6 RK 40 LL 14 LS 6 LK 32 RA 34 RO 16 RE 62 LA 36 LO 34 LE 78 HP 12");
        of(Move.DEFEND).loop().key(0, "Y -.14 BOW 16 RL 30 RS 16 RK 58 LL 30 LS 16 LK 58 RA 52 RO 60 RE 24 LA 40 LO 66 LE 20 HP 12")
                .key(7, "Y -.11 BOW 14 RL 26 RS 18 RK 50 LL 26 LS 18 LK 50 RA 78 RO 48 RE 20 LA 24 LO 70 LE 16 HP 12").key(14, "Y -.14 BOW 16 RL 30 RS 16 RK 58 LL 30 LS 16 LK 58 RA 52 RO 60 RE 24 LA 40 LO 66 LE 20 HP 12");
        of(Move.HOLD_BALL).loop().key(0, "Y -.06 BOW 10 RL 16 RK 30 LL 12 LK 26 RA 42 RY 22 RE 78 LA 42 LY 22 LE 78").key(6, "Y -.05 BOW 9 RL 14 RK 27 LL 11 LK 24 RA 45 RY 22 RE 76 LA 45 LY 22 LE 76").key(12, "Y -.06 BOW 10 RL 16 RK 30 LL 12 LK 26 RA 42 RY 22 RE 78 LA 42 LY 22 LE 78");
        // dip, set point over the forehead, release at the top with the arm straight, the hand left hanging
        of(Move.JUMP_SHOT).key(0, "RA 42 RY 22 RE 78 LA 42 LY 22 LE 78 RL 12 RK 24 LL 10 LK 20").key(3, "Y -.2 BOW 16 HP 12 RL 38 RK 74 LL 34 LK 70 RA 34 RY 20 RE 74 LA 34 LY 20 LE 74")
                .key(6, "Y .12 BOW -2 HP 14 RL 4 RK 10 LL 4 LK 10 RA 128 RY 6 RE 96 LA 122 LY 16 LE 78").key(9, "Y .5 BOW -4 HP 16 RL -4 RK 8 LL -4 LK 8 RA 162 RY 2 RE 6 LA 142 LO 6 LE 46")
                .key(12, "Y .34 BOW -2 HP 14 RL -2 RK 10 LL -2 LK 10 RA 158 RE 4 LA 120 LO 14 LE 54").key(15, "Y -.12 BOW 8 HP 12 RL 26 RK 50 LL 24 LK 46 RA 148 RE 8 LA 70 LO 18 LE 50").key(18, "Y -.02 RA 120 RE 20 LA 20 LO 12 LE 20 RL 8 RK 14").key(23, "");
        of(Move.LAYUP).key(0, "RA 42 RY 22 RE 78 LA 42 LY 22 LE 78").key(3, "BOW 12 TWIST -8 RL 48 RK 40 LL -26 LK 36 RA 40 RY 16 RE 74 LA 40 LY 20 LE 74").key(6, "Y -.16 BOW 14 HP 14 RL 6 RK 58 LL 34 LK 58 RA 58 RE 78 LA 54 LY 18 LE 76")
                .key(10, "Y .62 BOW -4 BANK -6 HP 26 RL 84 RK 96 LL -14 LK 8 RA 172 RE 8 LA 92 LO 14 LE 66").key(13, "Y .42 HP 18 RL 56 RK 78 LL -6 LK 12 RA 160 RE 10 LA 56 LO 22 LE 50")
                .key(16, "Y -.14 BOW 14 RL 30 RK 56 LL 26 LK 52 RA 60 RO 22 RE 30 LA 30 LO 26 LE 30").key(23, "");
        of(Move.DUNK).key(0, "RA 42 RY 22 RE 78 LA 42 LY 22 LE 78").key(3.5, "Y -.24 BOW 26 HP 16 RL 42 RK 84 LL 34 LK 76 RA -10 RE 60 LA -10 LE 60")
                .key(8, "Y 1.02 BOW -18 HP 20 RL 34 RK 96 LL 14 LK 82 RA 172 RE 62 RY 8 LA 172 LE 62 LY 8").key(10, "Y 1.04 BOW 18 HP -6 RL 40 RK 70 LL 28 LK 62 RA 128 RE 4 RY 8 LA 128 LE 4 LY 8")
                .key(14, "Y .84 BOW 6 RL 16 RK 40 LL 8 LK 30 RA 164 RE 6 LA 164 LE 6").key(18, "Y -.16 BOW 18 RL 34 RK 64 LL 30 LK 60 RA 40 RO 30 RE 30 LA 40 LO 30 LE 30").key(26, "");
        of(Move.BLOCK).key(0, "").key(2.5, "Y -.2 BOW 14 HP 18 RL 36 RK 70 LL 32 LK 66 RA 40 RO 20 RE 40 LA 40 LO 20 LE 40").key(6, "Y .6 BOW -4 BANK -8 HP 22 RL -8 RK 26 LL -2 LK 34 RA 178 RE 2 LA 74 LO 40 LE 40")
                .key(9, "Y .4 BOW 8 HP 10 RL 2 RK 20 LL 4 LK 26 RA 138 RE 6 LA 50 LO 40 LE 40").key(12, "Y -.12 BOW 14 RL 28 RK 54 LL 26 LK 50 RA 60 RO 30 RE 20 LA 30 LO 30 LE 30").key(18, "");
        of(Move.STEAL).key(0, "").key(3, "Y -.2 LEAN 10 BOW 30 TWIST 22 HP 8 RL 46 RK 54 LL -18 LK 40 RA 62 RO -6 RE 4 LA 10 LO 46 LE 40").key(6, "Y -.14 BOW 22 TWIST 30 RL 34 RK 46 LL -10 LK 34 RA 44 RO -20 RE 10 LA 4 LO 40 LE 36").key(11, "");
        of(Move.CHEST_PASS).key(0, "RA 42 RY 22 RE 78 LA 42 LY 22 LE 78").key(2, "BOW -2 RL 14 RK 20 RA 40 RY 26 RE 116 LA 40 LY 26 LE 116").key(4, "BOW 14 RL 34 RK 26 LL -16 LK 14 RA 84 RY 4 RE 4 LA 84 LY 4 LE 4").key(7, "BOW 10 RL 24 RK 24 LL -10 LK 14 RA 78 RE 8 LA 78 LE 8").key(12, "");

        // ---------------------------------------------------------------- the pump attendant
        var cap = of(Move.CAP).key(0, "").key(4, "Y -.08 BOW 30 TWIST 14 HP -10 RL 14 RK 26 LL 10 LK 20 RA 66 RE 24 LA 62 LO 12 LE 34");
        for (int i = 0; i < 5; i++) cap.key(6.5 + i * 3, "Y -.08 BOW " + (31 + i % 2 * 2) + " TWIST " + (i % 2 == 0 ? 8 : 17) + " HP -10 RL 14 RK 26 LL 10 LK 20 RA " + (i % 2 == 0 ? 60 : 68) + " RO " + (i % 2 == 0 ? -10 : 12) + " RE " + (i % 2 == 0 ? 34 : 18) + " LA 62 LO 12 LE 34");
        cap.key(21.5, "Y -.04 BOW 18 TWIST -8 HP -8 RA 48 RO 12 RE 64 LA 20 LE 20").key(26, "");
        of(Move.NOZZLE_CARRY).loop().key(0, "BOW 5 RA 22 RO 10 RE 52 LA 14 LE 20").key(6, "BOW 6 RA 25 RO 10 RE 50 LA 10 LE 20").key(12, "BOW 5 RA 22 RO 10 RE 52 LA 14 LE 20");
        of(Move.NOZZLE_IN).key(0, "BOW 5 RA 22 RO 10 RE 52 LA 14 LE 20").key(5, "Y -.06 BOW 24 TWIST -8 HP -10 RL 10 RK 20 LL 12 LK 22 RA 40 RO 8 RE 58 LA 58 LO 12 LE 34").key(9, "Y -.1 BOW 32 TWIST 12 HP -12 RL 18 RK 32 LL 10 LK 22 RA 64 RE 14 LA 62 LO 12 LE 32")
                .key(14, "Y -.08 BOW 28 TWIST 10 HP -8 RL 14 RK 26 LL 8 LK 18 RA 60 RE 20 LA 46 LO 14 LE 40");
        of(Move.NOZZLE_HOLD).loop().key(0, "Y -.08 BOW 28 TWIST 10 HY 10 RL 14 RK 26 LL 8 LK 18 RA 60 RE 20 LA 46 LO 14 LE 40").key(7, "Y -.07 BOW 27 TWIST 10 HY 16 HP 4 RL 13 RK 24 LL 8 LK 18 RA 60 RE 21 LA 44 LO 14 LE 42").key(14, "Y -.08 BOW 28 TWIST 10 HY 10 RL 14 RK 26 LL 8 LK 18 RA 60 RE 20 LA 46 LO 14 LE 40");
        var wipe = of(Move.WIPE).key(0, "").key(5, "BOW 26 TWIST -14 HP 6 RA 104 RO 26 RE 10 LA 50 LO 10 LE 30");
        for (int i = 0; i < 4; i++) wipe.key(12 + i * 7, "BOW " + (24 + i % 2 * 6) + " TWIST " + (i % 2 == 0 ? 26 : -14) + " HP 4 RA " + (106 - i * 6) + " RO " + (i % 2 == 0 ? -30 : 26) + " RE " + (i % 2 == 0 ? 24 : 10) + " LA 50 LO 10 LE 30");
        wipe.key(44, "");
        of(Move.HAND_OVER).key(0, "").key(7, "BOW 8 HP 4 RA 70 RE 18 LA 6 LE 12").key(12, "BOW 6 RA 66 RE 24 LA 6 LE 12").key(18, "");

        // ---------------------------------------------------------------- boxing: left foot and left hand in front, every blow starts from the guard and goes back to it
        final String G = "Y -.06 BOW 8 TWIST -26 HY 20 HP 4 RL -18 RS 8 RF 24 RK 24 LL 20 LS 4 LK 22 RA 58 RO 10 RE 122 RY 8 LA 72 LO 6 LE 96 LY 8",
                J = "Y -.1 BOW 12 HP 8 RL 14 RS 11 RK 34 LL 18 LS 11 LK 36 RA 62 RO 12 RE 46 LA 56 LO 16 LE 50",
                H = "Y -.1 BOW 14 HP 10 RL -10 RS 10 RK 26 LL 22 LS 8 LK 32 RA 84 RO 4 RE 24 LA 66 LO 14 LE 36",
                L = "Y -.6 LEAN -90 BOW 4 RL 8 RS 6 RK 14 LL 20 LS 8 LK 44 RA 14 RO 62 RE 20 LA 8 LO 50 LE 30";
        of(Move.STANCE).loop().key(0, G + "").key(4, G + " Y -.02 X .03 RA 60 LA 76 RL -15 LL 17 RK 16 LK 16").key(7, G + " Y -.07 RA 56 LA 70").key(11, G + " Y -.02 X -.03 RA 60 LA 74 RK 17 LK 15")
                .key(14, G + "");
        of(Move.GUARD).loop().key(0, G + " Y -.12 BOW 18 TWIST -12 HY 10 HP -8 RA 74 RO 2 RE 134 RY 14 LA 76 LO 2 LE 132 LY 14 RK 36 LK 36 LL 26").key(5, G + " Y -.1 BOW 17 TWIST -12 HY 10 HP -8 RA 75 RO 2 RE 133 RY 14 LA 77 LO 2 LE 131 LY 14 RK 33 LK 33 LL 25").key(10, G + " Y -.12 BOW 18 TWIST -12 HY 10 HP -8 RA 74 RO 2 RE 134 RY 14 LA 76 LO 2 LE 132 LY 14 RK 36 LK 36 LL 26");
        of(Move.JAB).key(0, G + "").key(1.3, G + " TWIST -18 LA 74 LE 104").key(3, G + " Z .1 BOW 11 TWIST -46 HY 42 LA 93 LO -2 LE 2 LY 0 LL 30 LK 26 RL -22").key(4.6, G + " Z .06 TWIST -38 HY 32 LA 86 LE 46")
                .key(9, G + "");
        of(Move.STRAIGHT).key(0, G + "").key(1.5, G + " Y -.1 TWIST -38 HY 34 RA 48 RE 122 RK 34").key(4, G + " Z .16 BOW 14 TWIST 38 HY -34 RA 94 RO -2 RE 2 RY 0 LA 58 LE 126 RL -26 RF 48 RK 34 LL 30 LK 32").key(6, G + " Z .1 TWIST 24 HY -20 RA 84 RE 52 LA 60 LE 120")
                .key(12, G + "");
        of(Move.HOOK).key(0, G + "").key(2, G + " Y -.12 TWIST 8 HY -6 LA 56 LO 34 LE 96 LK 34").key(5, G + " Y -.05 Z .1 BOW 10 TWIST -62 HY 56 LA 86 LO 44 LE 88 LY 6 LL 24 LF 40 RL -20").key(7, G + " TWIST -56 HY 44 LA 80 LO 22 LE 100")
                .key(13, G + "");
        of(Move.UPPERCUT).key(0, G + "").key(2.4, G + " Y -.22 BOW 24 TWIST -40 HY 32 RA 6 RO 10 RE 100 RK 56 LK 48 LL 32").key(5, G + " Y .05 Z .12 BOW -6 TWIST 32 HY -26 HP 8 RA 100 RO -6 RE 92 RY 4 LA 54 LE 122 RL -24 RF 40 RK 18 LK 8").key(7.5, G + " Y .02 BOW -2 TWIST 22 HY -16 RA 122 RE 100")
                .key(14, G + "");
        of(Move.BODY_HOOK).key(0, G + "").key(2, G + " Y -.2 BOW 22 TWIST 10 BANK -8 LA 26 LO 30 LE 92 RK 46 LK 50").key(5, G + " Y -.2 Z .12 BOW 26 TWIST -52 BANK -14 HY 46 HP 14 LA 62 LO 36 LE 78 RK 46 LK 52 LL 34").key(7.5, G + " Y -.14 BOW 18 TWIST -42 HY 32 LA 56 LE 100")
                .key(13, G + "");
        // kicks: the knee comes up first, then the shin, and back the same way
        of(Move.FRONT_KICK).key(0, G + "").key(3, G + " Y .02 BOW 6 TWIST 6 HY -4 RL 100 RS 0 RF 0 RK 118 LL -4 LK 16").key(6, G + " Z .12 LEAN -12 BOW -8 TWIST 14 HY -10 HP -6 RL 104 RS 0 RF 0 RK 4 LL -6 LK 8 RA 30 RE 90 LA 66").key(9, G + " LEAN -4 BOW 2 RL 88 RK 92 RF 0 LL -2 LK 14")
                .key(15, G + "");
        of(Move.LOW_KICK).key(0, G + "").key(2.2, G + " Y -.05 TURN 20 TWIST -34 HY 22 RL 6 RS 30 RK 70 LL 10 LK 24 LF 30").key(5, G + " Y -.05 TURN 62 ROLL -10 BOW 10 TWIST 0 HY -52 RL 20 RS 50 RF 0 RK 14 LL 4 LK 22 RA 0 RO 40 RE 20 LA 60 LE 124").key(8, G + " TURN 40 HY -30 RL 24 RS 30 RK 60 RA 30 RE 70")
                .key(14, G + "");
        of(Move.ROUND_KICK).key(0, G + "").key(3, G + " Y .02 TURN 40 ROLL -8 TWIST -14 HY -14 RL 54 RS 48 RK 104 LL 2 LK 18 RA 40 RO 20").key(6, G + " Y .03 TURN 80 ROLL -28 BOW 4 TWIST 4 HY -72 RL 14 RS 82 RF 0 RK 6 LL 0 LK 10 RA -10 RO 46 RE 16 LA 62 LE 124").key(9.5, G + " TURN 54 ROLL -12 HY -44 RL 50 RS 46 RK 92 LK 14 RA 20 RE 60")
                .key(17, G + "");
        of(Move.HIGH_KICK).key(0, G + "").key(3, G + " Y .02 TURN 44 ROLL -14 TWIST -12 HY -18 RL 74 RS 50 RK 116 LL 0 LK 16 RA 40 RO 24").key(7, G + " Y .06 TURN 84 ROLL -56 BOW 2 TWIST 6 HY -70 HR 30 RL 10 RS 96 RF 0 RK 4 LL 0 LS 4 LK 6 RA -20 RO 56 RE 12 LA 60 LE 124").key(10.5, G + " TURN 56 ROLL -20 HY -44 RL 60 RS 48 RK 100 LK 14 RA 16 RE 60")
                .key(19, G + "");
        of(Move.SPIN_KICK).key(0, G + "").key(4, G + " Y -.08 TURN -110 BOW 16 HY 60 RL 20 RK 40 LL 4 LK 34").key(6.5, G + " Y .02 TURN -176 BOW 40 TWIST 0 HY 50 RL 60 RS 0 RF 0 RK 118 LL 0 LK 16 RA 40 LA 40").key(9, G + " Z .1 TURN -184 LEAN 24 BOW 46 TWIST -8 HY 60 RL -98 RS 4 RF 0 RK 4 LL -24 LK 6 RA 50 LA 40 RE 90 LE 90")
                .key(12.5, G + " TURN -230 LEAN 6 BOW 24 HY 30 RL 20 RK 70 LL 0 LK 20").key(20, G + " TURN -360");
        of(Move.SLIP).key(0, G + "").key(3, G + " Y -.18 X .12 ROLL 10 BOW 20 BANK 20 TWIST -14 HR -14 RK 48 LK 46 LL 28 RA 66 RE 130 LA 70 LE 120").key(6, G + " Y -.14 X .06 BOW 16 BANK 12 RK 40 LK 38").key(10, G + "")
                ;
        of(Move.BACK_STEP).key(0, G + "").key(3, G + " Y -.04 LEAN -14 BOW 2 HP 8 RL -34 RK 34 LL 30 LK 8 RA 62 LA 78").key(6, G + " LEAN -8 BOW 6 RL -24 LL 22").key(10, G + "")
                ;
        of(Move.HIT_HEAD).key(0, G + "").key(2, G + " Z -.08 LEAN -10 BOW -14 TWIST 4 HP 30 HY 26 HR 10 RA 44 RO 22 RE 96 LA 50 LO 24 LE 80").key(5, G + " LEAN -4 BOW -2 HP 14 HY 14 RA 52 LA 60").key(10, G + "")
                ;
        of(Move.HIT_BODY).key(0, G + "").key(2.5, G + " Y -.12 Z -.1 BOW 42 TWIST -10 BANK 8 HP -18 RA 40 RE 112 LA 34 LE 116 RK 40 LK 40 LL 28").key(6, G + " Y -.1 BOW 30 HP -6 RA 48 LA 50 RK 34 LK 34").key(11, G + "")
                ;
        of(Move.STAGGER).key(0, G + "").key(4, G + " Z -.12 LEAN -12 BOW -8 BANK 10 HP 22 HR 14 RA 12 RO 34 RE 40 LA 10 LO 38 LE 36 RL -26 RK 40").key(10, G + " Y -.12 BOW 16 BANK -14 TWIST 6 HP -14 HR -12 RA 16 RO 26 RE 44 LA 20 LO 22 LE 50 RK 44 LK 40").key(17, G + " Y -.08 BOW 14 BANK 10 HP -6 HR 8 RA 34 RE 80 LA 40 LE 70 RK 34 LK 32")
                .key(24, G + "");
        of(Move.KNOCKDOWN).key(0, G + "").key(4, "Y -.04 LEAN -16 BOW -14 HP 28 HR 12 RL -10 RK 26 LL 24 LK 20 RA 30 RO 50 RE 30 LA 36 LO 54 LE 24").key(9, "Y -.34 LEAN -58 BOW -4 HP 10 RL 40 RK 60 LL 46 LK 50 RA 46 RO 66 RE 20 LA 40 LO 70 LE 20").key(13, L + " Y -.63 RL 26 LL 34 HP -12")
                .key(16, L + " Y -.58 RL 14 LL 26").key(24, L + "");
        of(Move.LYING).loop().key(0, L + "").key(10, L + " BOW 7 HP 4").key(20, L + "");
        of(Move.GET_UP).key(0, L + "").key(7, "Y -.52 LEAN -44 BOW 44 HP -10 RL 58 RK 96 LL 34 LK 70 RA -46 RO 24 RE 14 LA 20 LO 20 LE 40").key(14, "Y -.36 LEAN 4 BOW 38 HP 6 RL 78 RK 92 LL -14 LK 104 RA 52 RE 20 LA 26 LO 20 LE 30").key(19, G + " Y -.14 BOW 20")
                .key(24, G + "");
        // ---------------------------------------------------------------- karate: long and low, on the toes; one long step in, the hand comes back to the hip
        final String K = "Y -.1 BOW 4 TWIST -34 HY 30 HP 2 RL -26 RS 10 RF 34 RK 22 LL 30 LS 4 LK 34 RA 34 RO 10 RE 112 RY 10 LA 62 LO 4 LE 62 LY 4", Z = "Y -.2 BOW 0 RL -36 RS 6 RF 20 RK 8 LL 46 LK 62";
        of(Move.KARATE_STANCE).loop().key(0, K + "").key(3.5, K + " Y -.02 Z .04 RK 12 LK 22").key(7, K + " Y -.13 RK 28 LK 40 LA 58").key(10.5, K + " Y -.02 Z -.04 RK 12 LK 22").key(14, K + "");
        of(Move.KARATE_GUARD).loop().key(0, K + " Y -.13 LA 84 LE 96 LY 18 RA 66 RE 116 RY 20 BOW 10").key(6, K + " Y -.1 LA 86 LE 94 LY 18 RA 68 RE 114 RY 20 BOW 9").key(12, K + " Y -.13 LA 84 LE 96 LY 18 RA 66 RE 116 RY 20 BOW 10");
        of(Move.KIZAMI).key(0, K + "").key(1.4, K + " Z .05 LA 70 LE 80 RL -34").key(3, K + " Y -.14 Z .22 BOW 10 TWIST -62 HY 58 LA 94 LO 0 LE 0 LY 0 RA 10 RE 120 LL 48 LK 44 RL -44 RK 6").key(5, K + " Y -.12 Z .14 TWIST -46 HY 42 LA 80 LE 50 LL 38 LK 40").key(11, K + "");
        of(Move.GYAKU).key(0, K + "").key(1.6, K + " Y -.14 TWIST -44 RA 10 RE 122").key(4, K + " Y -.24 Z .24 BOW 12 TWIST 34 HY -30 RA 92 RO 0 RE 0 RY 0 LA 6 LO 8 LE 120 LL 58 LK 70 RL -48 RK 6 RF 50").key(6.5, K + " Y -.2 Z .16 TWIST 18 HY -14 RA 76 RE 60 LA 30 LE 96 LL 48 LK 60 RL -40").key(14, K + "");
        of(Move.DOWN_PUNCH).key(0, K + "").key(3, K + " Y -.2 BOW 24 HP -16 TWIST -30 RA 6 RE 124 LA 74 LE 20 LL 56 LK 74").key(6, K + " Y -.4 BOW 52 HP -14 TWIST 26 HY -20 RA 66 RO 0 RE 0 LA 6 LE 120 LL 74 LK 104 RL -20 RK 70").key(10, K + " Y -.38 BOW 48 HP -14 TWIST 20 RA 60 RE 14 LA 8 LE 118 LL 72 LK 102 RL -18 RK 68").key(20, K + "");
        of(Move.AGE_UKE).key(0, K + "").key(1.4, K + " LA 40 LE 100 LY 40 RA 60 RE 40").key(3, Z + " TWIST -30 HY 28 LA 128 LO -16 LE 72 LY 30 RA 6 RO 8 RE 120").key(9, Z + " TWIST -30 HY 28 LA 128 LO -16 LE 72 LY 30 RA 6 RO 8 RE 120").key(14, K + "");
        of(Move.GEDAN_BARAI).key(0, K + "").key(2.4, K + " Y -.12 TWIST -40 LA 96 LO -40 LE 96 LY 40 RA 46 RE 10").key(5, Z + " TWIST -34 HY 32 LA 38 LO 10 LE 4 RA 4 RO 8 RE 118").key(11, Z + " TWIST -34 HY 32 LA 38 LO 10 LE 4 RA 4 RO 8 RE 118").key(16, K + "");
        of(Move.SHUTO_UKE).key(0, K + "").key(3, K + " Y -.12 TWIST 14 LA 110 LO -44 LE 110 LY 40 RA 74 RE 6").key(6, "Y -.2 BOW 0 TWIST -44 HY 42 RL -30 RS 12 RF 60 RK 58 LL 34 LK 20 LA 74 LO 4 LE 62 RA 38 RO -14 RE 102 RY 40").key(12, "Y -.2 BOW 0 TWIST -44 HY 42 RL -30 RS 12 RF 60 RK 58 LL 34 LK 20 LA 74 LO 4 LE 62 RA 38 RO -14 RE 102 RY 40").key(17, K + "");
        of(Move.OI_ZUKI).key(0, K + "").key(2.4, "Y -.12 BOW 0 RL 14 RK 60 LL 4 LK 30 RA 6 RE 120 LA 86 LE 6").key(5, "Y -.2 BOW 2 TWIST 16 HY -14 RL 46 RK 62 LL -36 LS 6 LF 20 LK 8 RA 90 RO 0 RE 0 LA 4 LO 8 LE 118").key(11, "Y -.2 BOW 2 TWIST 16 HY -14 RL 46 RK 62 LL -36 LS 6 LF 20 LK 8 RA 90 RO 0 RE 0 LA 4 LO 8 LE 118").key(16, K + "");
        // ---------------------------------------------------------------- judo
        of(Move.JUDO_STANCE).loop().key(0, J + "").key(8, J + " Y -.07 X .03 RA 66 LA 60 RK 28 LK 30").key(16, J + "");
        of(Move.REACH).key(0, J + "").key(5, J + " Z .16 LEAN 6 BOW 18 RA 88 RO 2 RE 8 LA 78 LO 6 LE 12 LL 32 LK 30 RL -14").key(8, J + " BOW 14 RA 80 RE 30 LA 70 LE 34").key(12, J + "")
                ;
        of(Move.GRIP).loop().key(0, H + "").key(8, H + " X .03 BOW 12 RA 82 RE 30 LA 68 LE 32 HR 4").key(16, H + "");
        of(Move.PULL).key(0, H + "").key(4, H + " Y -.16 LEAN -14 BOW 4 TWIST 22 RA 70 RE 78 LA 58 LE 80 LK 44 RK 36").key(10, H + "");
        of(Move.SWAY).key(0, H + "").key(4, H + " Z .1 LEAN 16 BOW 20 BANK 8 HP -10 RL -26 LL 10 RA 74 LA 80 LE 20").key(10, H + "");
        of(Move.BRACE).key(0, H + "").key(3, H + " Y -.24 LEAN -6 BOW 26 HP 16 RL 16 RS 20 RK 62 LL 26 LS 20 LK 62 RA 78 RE 10 LA 72 LE 10").key(9, H + " Y -.2 BOW 22 RS 18 LS 18 RK 52 LK 52 RA 80 RE 12 LA 74 LE 12").key(12, H + "")
                ;
        of(Move.SEOI).key(0, H + "").key(4, H + " Y -.14 Z .2 TURN 96 BOW 10 RA 96 RE 60 LA 74 LE 60 RK 40 LK 44").key(8, "Y -.26 Z .34 TURN 180 BOW 30 HP -6 RL 32 RK 66 LL 32 LK 66 RA 150 RE 84 RY 10 LA 120 LE 40").key(12, "Y -.04 Z .34 TURN 180 BOW 74 HP -10 RL 14 RK 14 LL 14 LK 14 RA 128 RE 40 LA 108 LE 20")
                .key(16, "Y -.1 Z .3 TURN 180 BOW 86 HP -4 RL 20 RK 26 LL 20 LK 26 RA 60 RE 16 LA 54 LE 16").key(23, "Y -.04 Z .1 TURN 190 BOW 34 RA 30 RE 20 LA 30 LE 20 RK 14 LK 14").key(32, J + " TURN 360");
        of(Move.FALL_OVER).key(0, H + "").key(4, H + " Z .1 LEAN 8 BOW 10 LA 80 RA 90").key(8, "Z .34 Y .22 LEAN 52 BOW 26 RL -8 RK 20 LL -14 LK 24 RA 110 RE 20 LA 110 LE 20").key(12, "Z .95 Y .62 LEAN 158 BOW 20 RL 4 RK 24 LL -6 LK 30 RA 90 RO 20 LA 80 LO 30")
                .key(16, "Z 1.75 Y -.6 LEAN 272 BOW 10 RL 30 RK 40 LL 20 LK 34 RA 30 RO 70 LA 20 LO 70").key(19, L + " Z 1.75 LEAN 270 RL 18 LL 28").key(24, L + " Z 1.75 LEAN 270");
        of(Move.OSOTO).key(0, H + "").key(4, H + " Z .22 X .12 TWIST 14 LEAN 4 RL 66 RS 4 RK 30 LL -6 LK 26 RA 100 RE 40 LA 60 LE 80").key(9, H + " Z .3 X .12 LEAN 26 BOW 34 TWIST 24 RL -84 RS 0 RF 0 RK 10 LL 8 LK 20 RA 84 RE 14 LA 40 LE 60").key(13, H + " Z .3 LEAN 16 BOW 50 TWIST 20 RL -40 RK 20 LL 16 LK 34 RA 60 RE 10 LA 40 LE 30")
                .key(24, J + "");
        of(Move.FALL_BACK).key(0, H + "").key(4, H + " LEAN -10 BOW -8 HP 10 BANK -8 LL 14").key(8, "Y -.02 LEAN -44 BOW -4 HP -6 RL 66 RK 10 LL 40 LK 16 RA 60 RE 40 LA 60 LE 40").key(12, L + " Y -.62 HP -20 RL 46 RK 20 LL 38 LK 26 RO 76 LO 76")
                .key(15, L + " Y -.58 RL 20 LL 28").key(20, L + "");
        of(Move.SWEEP).key(0, H + "").key(3, H + " X .06 BANK -8 TWIST -14 RL 14 RS 22 RK 14 LK 30").key(6, H + " ROLL -12 BANK -10 TWIST 20 RL 34 RS -34 RF 30 RK 4 LL 0 LK 26 RA 70 RE 60 LA 74 LE 76").key(10, H + " BOW 26 TWIST 14 RL 20 RS -14 RK 14 RA 56 LA 50")
                .key(18, J + "");
        of(Move.FALL_SIDE).key(0, H + "").key(4, H + " ROLL 8 LL 10 LS -26 LK 6").key(8, "Y .02 ROLL 48 LEAN -20 RL 30 RS 10 LL 34 LS -30 LK 8 RA 70 RO 40 LA 70 LO 30").key(11, "Y -.6 ROLL 60 LEAN -72 RL 30 RK 30 LL 40 LK 30 RA 40 RO 70 LA 40 LO 40 HR -14")
                .key(15, L + " ROLL 20").key(20, L + "");
        of(Move.REI).key(0, "RA 4 LA 4").key(8, "BOW 40 HP -12 RA 34 RE 4 RY 6 LA 34 LE 4 LY 6").key(16, "BOW 42 HP -12 RA 36 RE 4 RY 6 LA 36 LE 4 LY 6").key(28, "RA 4 LA 4")
                ;
        // ---------------------------------------------------------------- volleyball
        of(Move.VOLLEY_READY).loop().key(0, "Y -.14 BOW 18 HP 14 RL 24 RS 12 RK 50 LL 26 LS 12 LK 52 RA 46 RO 10 RE 44 LA 46 LO 10 LE 44").key(7, "Y -.11 BOW 16 HP 14 RL 24 RS 12 RK 50 LL 26 LS 12 LK 52 RA 46 RO 10 RE 44 LA 46 LO 10 LE 44").key(14, "Y -.14 BOW 18 HP 14 RL 24 RS 12 RK 50 LL 26 LS 12 LK 52 RA 46 RO 10 RE 44 LA 46 LO 10 LE 44")
                ;
        of(Move.BUMP).key(0, "Y -.14 BOW 18 HP 14 RL 24 RS 12 RK 50 LL 26 LS 12 LK 52 RA 46 RO 10 RE 44 LA 46 LO 10 LE 44").key(2.5, "Y -.26 BOW 20 HP 18 RL 30 RS 12 RK 62 LL 22 LS 12 LK 54 RA 34 RY 26 RE 4 LA 34 LY 26 LE 4").key(5, "Y -.08 BOW 20 HP 18 RL 30 RS 12 RK 62 LL 22 LS 12 LK 54 RA 62 RY 26 RE 4 LA 62 LY 26 LE 4")
                .key(8, "Y -.1 BOW 20 HP 18 RL 30 RS 12 RK 62 LL 22 LS 12 LK 54 RA 66 RY 26 RE 4 LA 66 LY 26 LE 4").key(14, "");
        of(Move.VOLLEY_SET).key(0, "Y -.14 BOW 18 HP 14 RL 24 RS 12 RK 50 LL 26 LS 12 LK 52 RA 46 RO 10 RE 44 LA 46 LO 10 LE 44").key(2.5, "Y -.16 BOW -4 HP 34 RL 18 RS 8 RK 44 LL 22 LS 8 LK 48 RA 138 RO 16 RE 84 LA 138 LO 16 LE 84").key(5, "Y .02 BOW -6 HP 36 RL -2 RK 6 LL 6 LK 6 RA 158 RO 12 RE 34 LA 158 LO 12 LE 34")
                .key(7.5, "Y .04 BOW -4 HP 34 RL -4 LL 6 RA 168 RO 8 RE 4 LA 168 LO 8 LE 4").key(15, "");
        of(Move.SPIKE).key(0, "Y -.14 BOW 18 HP 14 RL 24 RS 12 RK 50 LL 26 LS 12 LK 52 RA 46 RO 10 RE 44 LA 46 LO 10 LE 44").key(3, "Y -.24 BOW 30 HP 24 RL 36 RK 78 LL 28 LK 70 RA -46 RO 16 RE 10 LA -46 LO 16 LE 10").key(6, "Y .5 BOW -20 TWIST -38 HP 30 HY 26 RL -26 RK 60 LL -12 LK 66 RA 128 RO 44 RE 104 LA 162 LO 10 LE 6")
                .key(8, "Y .64 BOW 10 TWIST 20 HP 14 HY -14 RL 6 RK 40 LL 10 LK 44 RA 170 RO 2 RE 4 LA 70 LO 14 LE 60").key(10.5, "Y .46 BOW 28 TWIST 30 HP 8 RL 22 RK 30 LL 18 LK 34 RA 62 RO -10 RE 14 LA 30 LO 20 LE 60").key(14, "Y -.18 BOW 24 RL 34 RK 66 LL 30 LK 62 RA 24 RO 20 RE 30 LA 24 LO 24 LE 40")
                .key(24, "");
        of(Move.BUMP_DIVE).key(0, "Y -.14 BOW 18 HP 14 RL 24 RS 12 RK 50 LL 26 LS 12 LK 52 RA 46 RO 10 RE 44 LA 46 LO 10 LE 44").key(3, "Y -.24 Z .12 LEAN 40 BOW 10 HP 30 RL -20 RK 40 LL 30 LK 60 RA 90 RY 20 RE 6 LA 90 LY 20 LE 6").key(6, "Y -.5 Z .3 LEAN 80 BOW -8 HP 44 RL -4 RS 6 RK 20 LL 4 LS 8 LK 34 RA 146 RY 14 RE 2 LA 146 LY 14 LE 2")
                .key(11, "Y -.6 Z .34 LEAN 88 BOW -12 HP 40 RL -2 RS 6 RK 30 LL 0 LS 8 LK 40 RA 138 RY 6 RE 10 LA 138 LY 6 LE 10").key(18, "Y -.56 Z .3 LEAN 80 BOW -4 HP 30 RL 20 RK 60 LL 6 LK 40 RA 70 RO 26 RE 60 LA 70 LO 26 LE 60").key(26, "Y -.34 LEAN 20 BOW 30 HP 10 RL 80 RK 100 LL -10 LK 96 RA 40 RE 30 LA 40 LE 30")
                .key(34, "");
        of(Move.TOSS).key(0, "BOW 8 HP 6 RA 30 RO 10 RE 50 LA 46 LE 40 LY 10").key(2.5, "Y -.1 BOW 14 HP 8 RL 10 RK 30 LL 20 LK 34 RA 4 RO 20 RE 40 LA 40 LE 10 LY 6").key(6, "BOW -4 TWIST -20 HP 30 HY 16 RA 60 RO 56 RE 70 LA 156 LO 4 LE 2 LL 14 RL -10 RK 12 LK 12")
                .key(11, "Y -.02 BOW -10 TWIST -34 HP 26 HY 24 RA 96 RO 62 RE 100 LA 158 LO 8 LE 6 RL -14 RK 16 LL 14 LK 12").key(18, "Y -.02 BOW -10 TWIST -34 HP 26 HY 24 RA 96 RO 62 RE 100 LA 120 LO 8 LE 6 RL -14 RK 16 LL 14 LK 12").key(22, "")
                ;
        of(Move.SERVE_HIT).key(0, "Y -.02 BOW -10 TWIST -34 HP 26 HY 24 RA 96 RO 62 RE 100 LA 158 LO 8 LE 6 RL -14 RK 16 LL 14 LK 12").key(2, "Y .06 BOW 8 TWIST 24 HP 16 HY -18 RA 172 RO 0 RE 4 LA 70 LO 20 LE 50 RL 4 RK 10 LL 8 LK 8").key(5, "BOW 30 TWIST 40 HP 6 HY -20 RA 66 RO -14 RE 8 LA 30 LO 26 LE 70 RL 30 RK 30 LL 14 LK 24")
                .key(9, "BOW 16 TWIST 16 RA 24 RO -6 RE 14 LA 20 LO 16 LE 40 RL 14 RK 20 LK 14").key(14, "");
        // ---------------------------------------------------------------- tennis: turn first, then the arm
        of(Move.TENNIS_READY).loop().key(0, "Y -.1 BOW 14 HP 12 RL 20 RS 14 RK 40 LL 20 LS 14 LK 40 RA 48 RO 6 RE 60 RY 20 LA 52 LO 4 LE 74 LY 26").key(4, "Y -.07 BOW 14 HP 12 RL 20 RS 14 RK 40 LL 20 LS 14 LK 40 RA 48 RO 6 RE 60 RY 20 LA 52 LO 4 LE 74 LY 26 X .03").key(10, "Y -.07 BOW 14 HP 12 RL 20 RS 14 RK 40 LL 20 LS 14 LK 40 RA 48 RO 6 RE 60 RY 20 LA 52 LO 4 LE 74 LY 26 X -.03")
                .key(14, "Y -.1 BOW 14 HP 12 RL 20 RS 14 RK 40 LL 20 LS 14 LK 40 RA 48 RO 6 RE 60 RY 20 LA 52 LO 4 LE 74 LY 26");
        of(Move.FOREHAND).key(0, "Y -.1 BOW 14 HP 12 RL 20 RS 14 RK 40 LL 20 LS 14 LK 40 RA 48 RO 6 RE 60 RY 20 LA 52 LO 4 LE 74 LY 26").key(3, "Y -.14 TURN -30 BOW 10 TWIST -54 HP 8 HY 70 RL 6 RS 14 RF 40 RK 44 LL 34 LK 40 RA 52 RO 66 RE 40 LA 84 LO -20 LE 30").key(6, "Y -.08 Z .1 TURN -6 BOW 12 TWIST 6 HP 8 HY 0 RL -10 RF 30 RK 40 LL 34 LK 40 RA 66 RO 50 RY 0 RE 22 LA 50 LO 30 LE 80")
                .key(9.5, "Y -.04 Z .08 TURN 14 BOW 8 TWIST 50 HY -50 HP 10 RL -20 RK 40 LL 24 LK 24 RA 118 RO -34 RE 74 LA 30 LO 30 LE 80").key(13, "TURN 4 TWIST 26 HY -24 RA 100 RO -30 RE 90 LA 40 LE 70 RL -6 RK 24 LL 14 LK 20").key(17, "")
                ;
        of(Move.BACKHAND).key(0, "Y -.1 BOW 14 HP 12 RL 20 RS 14 RK 40 LL 20 LS 14 LK 40 RA 48 RO 6 RE 60 RY 20 LA 52 LO 4 LE 74 LY 26").key(3, "Y -.14 TURN 40 BOW 14 TWIST 50 HP 8 HY -80 LL 6 LS 10 LF 30 LK 44 RL 36 RK 44 RA 60 RO -52 RE 50 LA 60 LO 10 LE 70 LY 10").key(6, "Y -.08 Z .1 TURN 24 BOW 14 TWIST 0 HP 8 HY -24 RL 34 RK 40 LL -8 LK 40 RA 66 RO 14 RE 6 LA 30 LO 40 LE 50")
                .key(9.5, "Y -.04 Z .08 TURN 8 BOW 4 TWIST -34 HP 10 HY 26 RL 26 RK 26 LL -16 LK 36 RA 122 RO 46 RE 12 LA -20 LO 50 LE 20").key(13, "TWIST -16 HY 12 RA 100 RO 40 RE 50 LA 10 LO 24 LE 50 RL 12 RK 20 LK 24").key(17, "")
                ;
        of(Move.SMASH).key(0, "Y -.1 BOW 14 HP 12 RL 20 RS 14 RK 40 LL 20 LS 14 LK 40 RA 48 RO 6 RE 60 RY 20 LA 52 LO 4 LE 74 LY 26").key(3, "Y -.02 BOW -10 TWIST -34 HP 26 HY 24 RA 96 RO 62 RE 100 LA 158 LO 8 LE 6 RL -14 RK 16 LL 14 LK 12").key(6, "Y .16 BOW 8 TWIST 22 HP 18 HY -18 RA 172 RO 2 RE 4 LA 80 LO 20 LE 50 RL -10 RK 30 LL 20 LK 40")
                .key(9, "Y -.08 BOW 32 TWIST 40 HP 8 HY -24 RA 62 RO -20 RE 8 LA 30 LO 26 LE 70 RL 30 RK 44 LL 16 LK 36").key(13, "BOW 14 TWIST 14 RA 30 RO -4 RE 30 LA 30 LE 50 RL 14 RK 24 LL 10 LK 20").key(18, "")
                ;
    }
    private SportMotion() {}
}
