import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/** Original synthesized game effects. Run with the path to a Vorbis-enabled ffmpeg. */
public final class GenWeaponAudio {
    private static final int RATE = 48_000;
    private static final double TAU = Math.PI * 2;
    private record Style(String id, double length, double body, double tail, double bite,
                         double reloadLength, double[] clicks, double ring) {}

    private static final Style[] STYLES = {
            new Style("pistol", .31, 155, 16, .69, 1.15, new double[]{.13, .32, .61, .83}, 1570),
            new Style("revolver", .47, 94, 10, .45, 1.50, new double[]{.19, .40, .54, .69, .97, 1.22}, 1090),
            new Style("carbine", .38, 118, 13, .56, 1.70, new double[]{.20, .45, .90, 1.15, 1.40}, 820)
    };

    public static void main(String[] args) throws Exception {
        String ffmpeg = args.length == 0 ? "ffmpeg" : args[0];
        var directory = Path.of("src/features/weapons/main/resources/assets/napuli/sounds/weapon");
        Files.createDirectories(directory);
        for (int i = 0; i < STYLES.length; i++) {
            var style = STYLES[i];
            encode(ffmpeg, shot(style, i), directory.resolve(style.id() + "_shot.ogg"));
            encode(ffmpeg, reload(style, i), directory.resolve(style.id() + "_reload.ogg"));
        }
    }

    private static byte[] shot(Style style, int variant) {
        var random = new Random(7531L + variant);
        double low = 0, mid = 0;
        double[] signal = new double[(int) (style.length() * RATE)];
        for (int i = 0; i < signal.length; i++) {
            double t = (double) i / RATE;
            double noise = random.nextDouble(-1, 1);
            low += .015 * (noise - low);
            mid += .22 * (noise - mid);
            double crack = (noise - mid) * style.bite() * Math.exp(-t * 58);
            double pulse = Math.sin(TAU * (style.body() * t - 120 * t * t)) * Math.exp(-t * 36) * .8;
            double body = (mid * .7 + low * 1.6) * Math.exp(-t * style.tail());
            signal[i] = Math.tanh((crack + pulse + body) * 1.6)
                    * Math.min(1, t / .0007) * Math.min(1, (style.length() - t) / .037);
        }
        int echo = (int) (RATE * (.032 + variant * .009));
        for (int i = signal.length - 1; i >= echo; i--) {
            signal[i] += signal[i - echo] * .18 * Math.min(1, (signal.length - i) / (RATE * .037));
        }
        return pcm(signal, .86);
    }

    private static byte[] reload(Style style, int variant) {
        var random = new Random(9223L + variant);
        double[] signal = new double[(int) (style.reloadLength() * RATE)];
        for (int click = 0; click < style.clicks().length; click++) {
            int start = (int) (style.clicks()[click] * RATE);
            double gain = click == style.clicks().length - 1 ? 1 : .52 + .1 * (click % 3);
            double low = 0;
            for (int i = 0; i < RATE / 9 && start + i < signal.length; i++) {
                double t = (double) i / RATE;
                double noise = random.nextDouble(-1, 1);
                low += .16 * (noise - low);
                double metal = Math.sin(TAU * (style.ring() + click * 117) * t) * Math.exp(-t * 62);
                double tooth = Math.sin(TAU * (style.ring() * 1.72) * t) * Math.exp(-t * 101);
                double sample = (noise - low) * .55 * Math.exp(-t * 78) + metal * .22 + tooth * .12;
                signal[start + i] += sample * gain * Math.min(1, t / .001);
            }
        }
        return pcm(signal, .62);
    }

    private static byte[] pcm(double[] signal, double volume) {
        var data = ByteBuffer.allocate(44 + signal.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        data.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + signal.length * 2);
        data.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
        data.putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2);
        data.putShort((short) 2).putShort((short) 16);
        data.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(signal.length * 2);
        for (double sample : signal) data.putShort((short) (Math.clamp(sample * volume, -1, 1) * 32767));
        return data.array();
    }

    private static void encode(String ffmpeg, byte[] wav, Path target) throws Exception {
        var process = new ProcessBuilder(ffmpeg, "-hide_banner", "-loglevel", "error", "-f", "wav", "-i", "pipe:0",
                "-map_metadata", "-1", "-fflags", "+bitexact", "-flags", "+bitexact",
                "-c:a", "libvorbis", "-q:a", "4", "-y", target.toString())
                .redirectOutput(ProcessBuilder.Redirect.INHERIT).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try (var input = process.getOutputStream()) {
            input.write(wav);
        }
        if (process.waitFor() != 0) throw new IllegalStateException("Could not encode " + target);
    }
}
