package dev.napuli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.Identifier;

/** The station's programme and its server-synchronised cue clock. */
public final class RadioTalk {
    public static final int NO_CALL = -1;
    private static final int ID_BITS = 16;
    private static final int ID_MASK = (1 << ID_BITS) - 1;

    public record Call(String caller, String district, Identifier intro, Identifier voice,
                       int introTicks, int voiceTicks) {
        public int length() { return introTicks + voiceTicks + 16; }

        public Segment segment(int elapsed) {
            if (elapsed < introTicks) return new Segment(intro, 0);
            if (elapsed < introTicks + voiceTicks) return new Segment(voice, introTicks);
            return null;
        }
    }

    public record Segment(Identifier sound, int startTick) {}

    public static final List<Call> CALLS = loadCalls();
    static final int MODEL_RECORDING_TICKS = CALLS.stream()
            .filter(call -> call.intro().equals(Napuli.id("radio_signora")))
            .findFirst().orElseThrow().voiceTicks();

    private RadioTalk() {}

    private static List<Call> loadCalls() {
        var stream = Objects.requireNonNull(RadioTalk.class.getResourceAsStream("/assets/napuli/radio/programme.tsv"),
                "Missing Radio Vicoli programme");
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            List<Call> calls = new ArrayList<>();
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] columns = line.split("\t");
                var voice = Napuli.id("radio_" + columns[0]);
                int voiceTicks = Integer.parseInt(columns[1]);
                var call = switch (columns[2]) {
                    case "gennaro" -> new Call("Gennaro", "Palazzo Reale", Napuli.id("radio_gennaro"), voice, 121, voiceTicks);
                    case "signora" -> new Call("La signora al telefono", "", Napuli.id("radio_signora"), voice, 151, voiceTicks);
                    case "maria" -> new Call("Maria", "Quartieri Spagnoli", Napuli.id("radio_maria"), voice, 133, voiceTicks);
                    case "listener" -> new Call("", "", Napuli.id("radio_ascoltatori"), voice, 109, voiceTicks);
                    default -> throw new IllegalStateException("Unknown Radio Vicoli caller: " + columns[2]);
                };
                calls.add(call);
            }
            if (calls.size() < 2 || calls.size() > ID_MASK + 1)
                throw new IllegalStateException("Invalid Radio Vicoli programme size: " + calls.size());
            return List.copyOf(calls);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read Radio Vicoli programme", ex);
        }
    }

    static long cue(long started, int call) { return started << ID_BITS | call; }

    public static long started(long cue) { return cue >>> ID_BITS; }

    public static int index(long cue) { return cue == NO_CALL ? -1 : (int) (cue & ID_MASK); }

    /** every listener once before anyone calls again, and never the same twice in a row */
    static final class Round {
        private final java.util.BitSet left = new java.util.BitSet();
        private int previous = -1;
        int next(net.minecraft.util.RandomSource random) {
            boolean fresh = left.isEmpty();
            if (fresh) left.set(0, CALLS.size());
            boolean skipPrevious = fresh && previous >= 0;
            if (skipPrevious) left.clear(previous);
            int skip = random.nextInt(left.cardinality()), choice = left.nextSetBit(0);
            for (int i = 0; i < skip; i++) choice = left.nextSetBit(choice + 1);
            if (skipPrevious) left.set(previous);
            left.clear(choice);
            previous = choice;
            return choice;
        }
        /** the call on the air is over */
        static boolean over(long cue, long now) {
            int call = index(cue);
            return call < 0 || now - started(cue) >= CALLS.get(call).length();
        }
    }
}
