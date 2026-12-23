package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * The bulletin of the Gulf. Every day has a plan of four parts (morning, afternoon, evening, night) worked out from the seed of
 * the world and the climate of Naples month by month; the sky of the game follows that plan, so the forecast is worth reading.
 */
public final class CityWeather {
    public enum Sky {
        SERENO("Sereno"), VELATO("Poco nuvoloso"), NUVOLOSO("Nuvoloso"), PIOGGIA("Pioggia"), TEMPORALE("Temporale");
        public final String label;
        Sky(String label) { this.label = label; }
        public boolean wet() { return ordinal() >= PIOGGIA.ordinal(); }
    }
    public enum Alert {
        VERDE("verde", 0xff4f9d57), GIALLA("gialla", 0xffe3b322), ARANCIONE("arancione", 0xffe07b26), ROSSA("rossa", 0xffc3322d);
        public final String label;
        public final int color;
        Alert(String label, int color) { this.label = label; this.color = color; }
    }
    public static final String[] PARTS = {"Mattina", "Pomeriggio", "Sera", "Notte"};
    public static final String[] ZONES = {"Vomero e Camaldoli", "Centro e Porto", "Fuorigrotta e Bagnoli", "Posillipo e Nisida", "Napoli Est"};
    private static final String[] WINDS = {"Tramontana", "Grecale", "Levante", "Scirocco", "Ostro", "Libeccio", "Ponente", "Maestrale"};
    private static final String[] SEAS = {"calmo", "quasi calmo", "poco mosso", "mosso", "molto mosso", "agitato", "molto agitato"};
    static final int PART = 6000;

    /** One part of a day. wind points where it comes from, in eighths of a turn starting from the north. */
    public record Part(Sky sky, int degrees, int chance, int rain, int wind, int from, int sea, int humidity) {
        static final Codec<Part> CODEC = Codec.INT.listOf().xmap(Part::of, Part::numbers);
        static Part of(List<Integer> n) { return new Part(Sky.values()[Math.clamp(n.get(0), 0, 4)], n.get(1), n.get(2), n.get(3), n.get(4), Math.floorMod(n.get(5), 8), n.get(6), n.get(7)); }
        List<Integer> numbers() { return List.of(sky.ordinal(), degrees, chance, rain, wind, from, sea, humidity); }
        public String windName() { return wind < 6 ? "Calma di vento" : WINDS[from]; }
        public String seaName() { return SEAS[Math.clamp(sea, 0, SEAS.length - 1)]; }
    }
    /** A whole day; trust is how far the forecasters believe it, in percent. */
    public record Day(long day, int min, int max, Alert alert, int trust, List<Part> parts) {
        static final Codec<Day> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(Day::day), Codec.INT.fieldOf("min").forGetter(Day::min),
                Codec.INT.fieldOf("max").forGetter(Day::max), Codec.INT.xmap(n -> Alert.values()[Math.clamp(n, 0, 3)], Alert::ordinal).fieldOf("alert").forGetter(Day::alert),
                Codec.INT.fieldOf("trust").forGetter(Day::trust), Part.CODEC.listOf(4, 4).fieldOf("parts").forGetter(Day::parts)).apply(i, Day::new));
        /** the sky people remember of that day: the worst of the daylight hours, or of the night when only the night is wet */
        public Sky sky() {
            var worst = parts.stream().map(Part::sky).max(java.util.Comparator.naturalOrder()).orElse(Sky.SERENO);
            return worst.wet() ? worst : parts.get(1).sky;
        }
        public int chance() { return parts.stream().mapToInt(Part::chance).max().orElse(0); }
        public int rain() { return parts.stream().mapToInt(Part::rain).sum(); }
        static void write(FriendlyByteBuf b, Day d) {
            b.writeVarLong(d.day); b.writeInt(d.min); b.writeInt(d.max); b.writeVarInt(d.alert.ordinal()); b.writeVarInt(d.trust);
            for (var p : d.parts) for (int n : p.numbers()) b.writeInt(n);
        }
        static Day read(FriendlyByteBuf b) {
            long day = b.readVarLong();
            int min = b.readInt(), max = b.readInt(), alert = Math.clamp(b.readVarInt(), 0, 3), trust = b.readVarInt();
            var parts = new ArrayList<Part>();
            for (int k = 0; k < 4; k++) {
                var n = new ArrayList<Integer>();
                for (int i = 0; i < 8; i++) n.add(b.readInt());
                parts.add(Part.of(n));
            }
            return new Day(day, min, max, Alert.values()[alert], trust, List.copyOf(parts));
        }
    }

    // Capodichino, month by month: mean lowest, mean highest, days with rain
    private static final double[] LOW = {4.6, 4.7, 7.0, 9.7, 13.9, 17.8, 20.3, 20.4, 16.9, 13.2, 9.0, 5.7};
    private static final double[] HIGH = {13.1, 13.7, 16.4, 19.5, 24.0, 28.0, 30.8, 31.2, 27.1, 22.7, 17.7, 14.0};
    private static final double[] RAINY = {9.5, 8.7, 8.6, 9.1, 6.0, 4.0, 2.4, 3.4, 6.6, 8.3, 10.7, 10.8};

    private static double noise(long seed, long day, int what) {
        long h = seed * 0x9E3779B97F4A7C15L + day * 0xBF58476D1CE4E5B9L + what * 0x94D049BB133111EBL;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
    }
    /** the pressure of the day between 0 (a deep low) and 1 (high): even over the year, but it takes a day or two to change */
    private static double pressure(long seed, long day) {
        double a = .62, b = .38, t = a * noise(seed, day, 1) + b * noise(seed, day - 1, 1);
        if (t < b) return t * t / (2 * a * b);
        if (t <= a) return (t - b / 2) / a;
        return 1 - (1 - t) * (1 - t) / (2 * a * b);
    }
    private static double month(double[] table, java.time.LocalDate date) {
        double at = date.getMonthValue() - 1 + (date.getDayOfMonth() - 15.5) / date.lengthOfMonth();
        int first = (int) Math.floor(at);
        double t = at - first;
        return table[Math.floorMod(first, 12)] * (1 - t) + table[Math.floorMod(first + 1, 12)] * t;
    }

    /** what the sky really does on that day */
    static Day day(long seed, long day) { return day(seed, day, pressure(seed, day), 100); }

    /** what the bulletin of a given number of days before says: sure for two days, then the weathermen start to guess */
    static Day forecast(long seed, long day, int ahead) {
        double p = pressure(seed, day);
        if (ahead > 2) p = Math.clamp(p + (noise(seed, day * 31 + ahead, 9) - .5) * .11 * (ahead - 2), 0, 1);
        return day(seed, day, p, ahead <= 2 ? 98 - ahead * 3 : Math.max(45, 92 - ahead * 8));
    }

    private static Day day(long seed, long day, double pressure, int trust) {
        var date = Hud.FIRST_DAY.plusDays(day);
        double wet = month(RAINY, date) / 30;
        boolean summer = date.getMonthValue() >= 5 && date.getMonthValue() <= 9;
        boolean rainy = pressure < wet;
        double force = rainy ? 1 - pressure / wet : 0;
        double shift = (noise(seed, day, 2) + noise(seed, day - 1, 2) - 1) * 5;
        int min = (int) Math.round(month(LOW, date) + shift * .7 + (rainy ? 1.2 : pressure > .75 ? -1 : 0));
        int max = (int) Math.round(month(HIGH, date) + shift - (rainy ? 1.5 + 2.5 * force : 0) + (pressure > .75 ? 1 : 0));
        max = Math.max(max, min + 3);
        int from = rainy ? noise(seed, day, 3) < .55 ? 3 : 5 : summer ? noise(seed, day, 3) < .6 ? 6 : 7 : noise(seed, day, 3) < .5 ? 0 : noise(seed, day, 3) < .75 ? 1 : 7;
        int anchor = (int) (noise(seed, day, 4) * 4);
        var parts = new ArrayList<Part>();
        for (int k = 0; k < 4; k++) {
            double n = noise(seed, day, 10 + k);
            boolean rain = rainy && (k == anchor || n < .25 + .7 * force);
            boolean storm = rain && force > (summer ? .42 : .66) && noise(seed, day, 20 + k) < (k == 1 || k == 2 ? .8 : .45);
            double clouds = (pressure - wet) / (1 - wet) + (n - .5) * .3;
            var sky = storm ? Sky.TEMPORALE : rain ? Sky.PIOGGIA : rainy || clouds < .28 ? Sky.NUVOLOSO : clouds < .55 ? Sky.VELATO : Sky.SERENO;
            int chance = rain ? 70 + (int) (force * 28) : rainy ? 35 + (int) (n * 20) : sky == Sky.NUVOLOSO ? 12 + (int) (n * 14) : sky == Sky.VELATO ? 5 : 0;
            int amount = rain ? 1 + (int) Math.round((storm ? 16 : 7) * (force + .25) * (.6 + noise(seed, day, 30 + k) * .8)) : 0;
            double degrees = k == 0 ? min + (max - min) * .55 : k == 1 ? max : k == 2 ? min + (max - min) * .42 : min;
            int wind = (int) Math.round(3 + n * 13 + (rainy ? 12 + 26 * force : 0) + (storm ? 14 : 0) + (k == 1 ? 4 : 0) + (pressure > .9 && !summer ? 12 : 0));
            int sea = Math.clamp((wind + (from >= 3 && from <= 6 ? 7 : -3)) / 10, 0, 6);
            int humid = (int) Math.clamp(82 - (degrees - min) * 2.4 + (rain ? 14 : 0) - (from == 0 ? 14 : 0) + n * 6, 32, 98);
            parts.add(new Part(sky, (int) Math.round(degrees), chance, amount, wind, from, sea, humid));
        }
        int mm = parts.stream().mapToInt(Part::rain).sum(), gust = parts.stream().mapToInt(Part::wind).max().orElse(0);
        var alert = mm >= 73 || gust >= 67 ? Alert.ROSSA : mm >= 44 || gust >= 59 ? Alert.ARANCIONE
                : mm >= 15 || gust >= 45 || parts.stream().anyMatch(p -> p.sky == Sky.TEMPORALE) ? Alert.GIALLA : Alert.VERDE;
        return new Day(day, min, max, alert, trust, List.copyOf(parts));
    }

    static int part(long time) { return (int) Math.clamp(time / PART, 0, 3); }
    static List<Day> bulletin(long seed, long today) {
        var days = new ArrayList<Day>();
        for (int i = 0; i < 5; i++) days.add(forecast(seed, today + i, i));
        return List.copyOf(days);
    }
    /** degrees now: warmest in the afternoon, lowest just before dawn */
    static int degrees(long seed, long day, long time) {
        var now = day(seed, day);
        int k = part(time);
        double t = time % PART / (double) PART;
        double start = k == 0 ? day(seed, day - 1).min : now.parts.get(k - 1).degrees, end = now.parts.get(k).degrees;
        return (int) Math.round(start + (end - start) * Math.min(1, t * 1.6));
    }

    /** the sky people see now. An operator can still change it by hand: then the plan waits for the next part of the day. */
    static Sky now(ServerLevel city) {
        var weather = city.getServer().getWeatherData();
        if (weather.isRaining()) return weather.isThundering() ? Sky.TEMPORALE : Sky.PIOGGIA;
        var planned = day(city.getSeed(), NapoliBroadcast.day(city)).parts.get(part(NapoliBroadcast.time(city))).sky;
        return planned.wet() ? Sky.NUVOLOSO : planned;
    }

    private static final AttachmentType<Long> APPLIED = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).buildAndRegister(Napuli.id("weather_part"));

    static boolean running(ServerLevel city) { return city.canHaveWeather() && city.getGameRules().get(GameRules.ADVANCE_WEATHER); }

    /** the sky changes with the part of the day, never in between */
    static void tick(ServerLevel city) {
        if (city.players().isEmpty() || !running(city)) return;
        long day = NapoliBroadcast.day(city), slot = day * 4 + part(NapoliBroadcast.time(city));
        if (city.getAttachedOrElse(APPLIED, Long.MIN_VALUE) == slot) return;
        city.setAttached(APPLIED, slot);
        var today = day(city.getSeed(), day);
        var part = today.parts.get((int) Math.floorMod(slot, 4));
        // longer than any part of a day, whatever number of worlds advances the shared clock
        city.getServer().setWeatherParameters(part.sky.wet() ? 0 : 400000, part.sky.wet() ? 400000 : 0, part.sky.wet(), part.sky == Sky.TEMPORALE);
        if (part.sky.wet() && today.alert.ordinal() >= Alert.ARANCIONE.ordinal()) {
            String text = "Allerta meteo " + today.alert.label + " su Napoli: " + part.sky.label.toLowerCase(java.util.Locale.ROOT) + " e " + part.windName().toLowerCase(java.util.Locale.ROOT) + " fino a " + part.wind + " km/h.";
            for (var p : city.players()) NapoliNotice.show(p, Component.literal("Protezione Civile. " + text));
            CityPress.report(city, "Meteo", new BlockPos(385, 70, -275), text);
        }
    }

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 7) return;
            var city = server.getLevel(RealNaples.LEVEL);
            if (city != null) tick(city);
        });
    }

    /** one line for the phone and for people who have no time to read */
    public static String line(Sky sky, int degrees) { return sky.label + ", " + degrees + "°"; }

    /** the bulletin as the announcer reads it */
    public static String speech(List<Day> days, long time) {
        var today = days.getFirst();
        int k = part(time);
        var now = today.parts.get(k);
        var s = new StringBuilder();
        s.append(switch (now.sky) {
            case SERENO -> "Cielo sereno su tutto il Golfo";
            case VELATO -> "Qualche nube di passaggio, ma il sole tiene";
            case NUVOLOSO -> "Cielo coperto sulla città";
            case PIOGGIA -> "Piove su Napoli: ombrello obbligatorio";
            case TEMPORALE -> "Temporali sul Golfo: meglio restare al coperto";
        }).append(k < 3 ? switch (k) { case 0 -> " questa mattina. "; case 1 -> " nel pomeriggio. "; default -> " in serata. "; } : " nella notte. ");
        int turn = -1;
        for (int i = k + 1; i < 4 && turn < 0; i++) if (today.parts.get(i).sky.wet() != now.sky.wet()) turn = i;
        if (turn > 0) s.append(now.sky.wet() ? "Schiarite " : "Piogge in arrivo ").append(turn == 1 ? "nel pomeriggio. " : turn == 2 ? "in serata. " : "nella notte. ");
        s.append("Massima di ").append(today.max).append(" gradi, minima di ").append(today.min).append(". ");
        s.append(now.wind < 6 ? "Venti deboli" : now.windName() + " a " + now.wind + " km/h").append(", mare ").append(now.seaName()).append(". ");
        var next = days.get(1);
        s.append("Domani ").append(next.sky().label.toLowerCase(java.util.Locale.ROOT)).append(", fra ").append(next.min).append(" e ").append(next.max).append(" gradi.");
        return s.toString();
    }
    private CityWeather() {}
}
