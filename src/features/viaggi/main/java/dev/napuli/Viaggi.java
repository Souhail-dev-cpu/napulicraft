package dev.napuli;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.world.phys.Vec3;

/**
 * Timetable of the ships and aeroplanes that call at Naples. Everything about them follows from the time of day,
 * so the server and every client know where each one is without a word between them. Made and checked by tools/viaggi/rotte.mjs.
 */
public final class Viaggi {
    public static final int DAY = 24000;
    private static final double WATER = 62.88;
    /** how the ship or plane lies: middle, heading of the bow and tilt, metres a second and whether it stands still */
    public record Pose(double x, double y, double z, float yaw, float pitch, float roll, double speed) {
        public Vec3 at() { return new Vec3(x, y, z); }
        /** a point of the model (x right, y up, z towards the stern) in the world */
        public Vec3 point(double right, double up, double aft) {
            double a = Math.toRadians(yaw), fx = -Math.sin(a), fz = Math.cos(a);
            return new Vec3(x - fx * aft - fz * right, y + up, z - fz * aft + fx * right);
        }
    }
    public record Parked(String mesh, String look, Pose pose) {}
    public static final class Voyage {
        public String id, kind, mesh, look, name, line, from, to;
        public int arrive, leave;
        int step, inTicks, outTicks, air, off;
        float[] in, out;
        double[] berth;
        public boolean plane() { return kind.equals("aereo"); }
        public int length() { return inTicks + leave - arrive + outTicks; }
        /** ticks since the start of the trip, or -1 on the part of the day it is elsewhere */
        public double phase(double time) {
            double t = (time - (arrive - inTicks)) % DAY;
            if (t < 0) t += DAY;
            return t <= length() ? t : -1;
        }
        public boolean docked(double time) { double t = phase(time); return t >= inTicks && t <= inTicks + leave - arrive; }
        /** ticks spent alongside so far, negative before mooring; -99999 when away */
        public int alongside(double time) { double t = phase(time); return t < 0 ? -99999 : (int) t - inTicks; }
        public int left(double time) { return leave - arrive - alongside(time); }
        public boolean flying(double time) { double t = phase(time); return plane() && t >= 0 && (t < air || t > inTicks + leave - arrive + off); }
        /** wheels down on the ground, in the last seconds of the approach and just after leaving the runway */
        public boolean wheels(double time) { double t = phase(time); return t > air - 700 && t < inTicks + leave - arrive + off + 70; }
        public Pose berth() { return pose(berth[0], berth[1], berth[2], berth[3], 0, 0, 0); }
        public Pose at(double time) {
            double t = phase(time);
            if (t < 0) return null;
            if (t < inTicks) return on(in, t, inTicks);
            t -= inTicks;
            if (t <= leave - arrive) return berth();
            return on(out, t - (leave - arrive), outTicks);
        }
        private Pose on(float[] f, double t, int ticks) {
            int last = f.length / 6 - 1;
            double k = Math.clamp(t / step, 0, last);
            int i = Math.min((int) k, last - 1), a = i * 6, b = a + 6;
            double u = k - i, dx = f[b] - f[a], dz = f[b + 2] - f[a + 2];
            return pose(f[a] + dx * u, f[a + 1] + (f[b + 1] - f[a + 1]) * u, f[a + 2] + dz * u, f[a + 3] + (f[b + 3] - f[a + 3]) * u,
                    f[a + 4] + (f[b + 4] - f[a + 4]) * u, f[a + 5] + (f[b + 5] - f[a + 5]) * u, Math.sqrt(dx * dx + dz * dz) * 20 / step);
        }
        private Pose pose(double x, double y, double z, double yaw, double pitch, double roll, double speed) {
            if (!plane()) { y += WATER; if (kind.equals("aliscafo")) { double lift = Math.clamp((speed - 9) / 7, 0, 1); y += 1.45 * lift * lift * (3 - 2 * lift); } }
            return new Pose(x, y, z, (float) yaw, (float) pitch, (float) roll, speed);
        }
        /** half length and half width of the part one can bump into */
        public double halfLength() { return switch (kind) { case "crociera" -> 145; case "traghetto" -> 34.8; case "aliscafo" -> 17; default -> 18.8; }; }
        public double halfWidth() { return switch (kind) { case "crociera" -> 18; case "traghetto" -> 7; case "aliscafo" -> 3.5; default -> 2; }; }
    }

    private static final class Data {
        static final List<Voyage> VOYAGES = new ArrayList<>();
        static final List<Parked> PARKED = new ArrayList<>();
        static final Map<String, List<Vec3>> WALKS = new HashMap<>();
        static final Map<String, List<Vec3>> SIGHTS = new LinkedHashMap<>();
        static {
            var root = read("viaggi");
            var routes = new HashMap<String, float[]>();
            for (var e : root.getAsJsonObject("routes").entrySet()) {
                var a = e.getValue().getAsJsonArray(); var f = new float[a.size()];
                for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
                routes.put(e.getKey(), f);
            }
            for (var e : root.getAsJsonArray("voyages")) {
                var o = e.getAsJsonObject(); var v = new Voyage();
                v.id = o.get("id").getAsString(); v.kind = o.get("kind").getAsString(); v.mesh = o.get("mesh").getAsString(); v.look = o.get("look").getAsString();
                v.name = o.get("name").getAsString(); v.line = o.get("line").getAsString(); v.from = o.get("from").getAsString(); v.to = o.get("to").getAsString();
                if (v.line.isEmpty()) v.line = v.kind.equals("crociera") ? "Partenope Crociere" : v.kind.equals("aliscafo") ? "Golfo Jet" : "Golfo Linee";
                v.arrive = o.get("arrive").getAsInt(); v.leave = o.get("leave").getAsInt(); v.step = o.get("step").getAsInt();
                v.inTicks = o.get("inTicks").getAsInt(); v.outTicks = o.get("outTicks").getAsInt(); v.air = o.get("air").getAsInt(); v.off = o.get("off").getAsInt();
                v.in = routes.get(o.get("in").getAsString()); v.out = routes.get(o.get("out").getAsString());
                var b = o.getAsJsonArray("berth"); v.berth = new double[4]; for (int i = 0; i < 4; i++) v.berth[i] = b.get(i).getAsDouble();
                VOYAGES.add(v);
            }
            for (var e : root.getAsJsonArray("parked")) {
                var o = e.getAsJsonObject(); var a = o.getAsJsonArray("at");
                PARKED.add(new Parked(o.get("mesh").getAsString(), o.get("look").getAsString(), new Pose(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble(), a.get(3).getAsFloat(), 0, 0, 0)));
            }
            var ways = read("passeggiate");
            for (var e : ways.getAsJsonObject("walks").entrySet()) WALKS.put(e.getKey(), points(e.getValue().getAsJsonArray()));
            for (var e : ways.getAsJsonArray("sights")) SIGHTS.put(e.getAsJsonObject().get("id").getAsString(), points(e.getAsJsonObject().getAsJsonArray("at")));
        }
        private static List<Vec3> points(JsonArray a) {
            var out = new ArrayList<Vec3>();
            for (var p : a) { int x = p.getAsJsonArray().get(0).getAsInt(), z = p.getAsJsonArray().get(1).getAsInt(); out.add(new Vec3(x + .5, 63 + RealMap.get().street(x, z), z + .5)); }
            return List.copyOf(out);
        }
        private static JsonObject read(String name) {
            try (var in = new InputStreamReader(Viaggi.class.getResourceAsStream("/data/napuli/" + name + ".json"), StandardCharsets.UTF_8)) { return JsonParser.parseReader(in).getAsJsonObject(); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        }
    }
    public static List<Voyage> voyages() { return Data.VOYAGES; }
    public static List<Parked> parked() { return Data.PARKED; }
    static List<Vec3> walk(String id) { return Data.WALKS.get(id); }
    static Map<String, List<Vec3>> sights() { return Data.SIGHTS; }
    static Voyage voyage(String id) { for (var v : Data.VOYAGES) if (v.id.equals(id)) return v; return null; }

    /** 0 = six in the morning, as in the game */
    public static String clock(int tick) { int m = Math.floorMod(tick + 6000, DAY) * 60 / 1000; return String.format(Locale.ROOT, "%02d:%02d", m / 60, m % 60); }

    private Viaggi() {}
}
