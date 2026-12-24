package dev.napuli.client;

import dev.napuli.Napuli;
import java.lang.management.ManagementFactory;
import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.Minecraft;

/** Only for the measuring tour: frame times, tick times, and who keeps the two threads busy. */
final class NovitaPerf {
    private static final class Line {
        final String name; final Map<String, Integer> own = new HashMap<>(), whole = new HashMap<>(), stall = new HashMap<>();
        long quiet = System.nanoTime(), worst; int samples, busy;
        Line(String name) { this.name = name; }
    }
    private static final List<Long> FRAMES = new ArrayList<>(), TICKS = new ArrayList<>(), GAPS = new ArrayList<>();
    private static Line server, render; private static long lastFrame, tickStart, lastStart, gc; private static volatile long frameAt; private static Thread serverThread, renderThread; private static boolean ready; private static volatile boolean on;

    static void start(Minecraft mc) {
        if (!ready) {
            ready = true; renderThread = Thread.currentThread();
            LevelRenderEvents.COLLECT_SUBMITS.register(c -> { long t = System.nanoTime(); frameAt = t; if (on && lastFrame != 0) synchronized (FRAMES) { FRAMES.add(t - lastFrame); } lastFrame = t; });
            ServerTickEvents.START_SERVER_TICK.register(s -> { serverThread = Thread.currentThread(); long t = System.nanoTime(); if (on && lastStart != 0) synchronized (FRAMES) { GAPS.add(t - lastStart); } lastStart = tickStart = t; });
            ServerTickEvents.END_SERVER_TICK.register(s -> { if (on) synchronized (FRAMES) { TICKS.add(System.nanoTime() - tickStart); } });
            var sampler = new Thread(NovitaPerf::sample, "napuli-perf"); sampler.setDaemon(true); sampler.setPriority(Thread.MAX_PRIORITY); sampler.start();
        }
        synchronized (FRAMES) { FRAMES.clear(); TICKS.clear(); GAPS.clear(); lastFrame = lastStart = 0; server = new Line("server"); render = new Line("render"); gc = gc(); on = true; }
    }
    private static long gc() { long n = 0; for (var b : ManagementFactory.getGarbageCollectorMXBeans()) if (!b.getName().contains("Concurrent")) n += Math.max(0, b.getCollectionTime()); return n; }
    private static void sample() {
        while (true) {
            try { Thread.sleep(4); } catch (InterruptedException e) { return; }
            if (!on) continue;
            try { if (serverThread != null) take(server, serverThread.getStackTrace(), false); take(render, renderThread.getStackTrace(), true); } catch (RuntimeException e) { /* a thread that ends */ }
        }
    }
    private static String at(StackTraceElement e) { String c = e.getClassName(); return c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName() + ":" + e.getLineNumber(); }
    private static void take(Line l, StackTraceElement[] s, boolean drawing) {
        l.samples++; long now = System.nanoTime(); boolean idle = s.length == 0; int depth = 0;
        for (var e : s) { if (depth++ > 9) break; if (e.getMethodName().contains("waitUntilNextTick") || e.getMethodName().contains("waitForTasks") && !waiting(s)) { idle = true; break; } }
        if (drawing) { l.quiet = frameAt; }
        else if (idle) { l.quiet = now; return; }
        l.busy++;
        String own = null, whole = null; var chain = new StringBuilder(); int kept = 0; String before = "";
        for (var e : s) {
            boolean ours = e.getClassName().startsWith("dev.napuli") && !e.getClassName().contains("NovitaPerf");
            if (ours) { if (own == null) own = at(e); whole = at(e); }
            if ((ours || kept < 6 && e.getClassName().startsWith("net.minecraft")) && kept < 16) { String a = at(e); if (!a.equals(before)) { chain.append(a).append(" < "); kept++; } before = a; }
        }
        if (own == null) { own = whole = "mc " + first(s); }
        l.own.merge(own, 1, Integer::sum); l.whole.merge(whole, 1, Integer::sum);
        if (now - l.quiet > (drawing ? 50 : 120) * 1_000_000L) { l.stall.merge(chain.toString(), 1, Integer::sum); l.worst = Math.max(l.worst, now - l.quiet); }
    }
    private static boolean waiting(StackTraceElement[] s) { for (var e : s) if (e.getMethodName().equals("getChunk") || e.getMethodName().equals("executeBlocking")) return true; return false; }
    private static String first(StackTraceElement[] s) { var b = new StringBuilder(); int n = 0; for (var e : s) if (e.getClassName().startsWith("net.minecraft") || e.getClassName().startsWith("com.mojang")) { b.append(at(e)).append(" < "); if (++n == 4) break; } return b.toString(); }
    private static String stats(List<Long> v) {
        if (v.isEmpty()) return "none"; var s = new ArrayList<>(v); Collections.sort(s); double sum = 0; int fifty = 0, hundred = 0, half = 0; for (long x : s) { sum += x; if (x > 50_500_000) fifty++; if (x > 100_000_000) hundred++; if (x > 500_000_000) half++; }
        return String.format(Locale.ROOT, "n %d mean %.1f p50 %.1f p95 %.1f p99 %.1f max %.0f ms, over 50: %d, over 100: %d, over 500: %d", s.size(), sum / s.size() / 1e6, s.get(s.size() / 2) / 1e6, s.get(s.size() * 95 / 100) / 1e6, s.get(s.size() * 99 / 100) / 1e6, s.getLast() / 1e6, fifty, hundred, half);
    }
    private static void top(String what, Map<String, Integer> m, int of, int n) { m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(n).forEach(e -> Napuli.LOGGER.info("[PERF]   {} {}% {}", what, String.format(Locale.ROOT, "%.1f", 100. * e.getValue() / Math.max(1, of)), e.getKey())); }
    static void stop(String name) {
        on = false; synchronized (FRAMES) {
            double seconds = FRAMES.stream().mapToLong(x -> x).sum() / 1e9; var r = Runtime.getRuntime();
            Napuli.LOGGER.info("[PERF] ==== {}: {} fps over {} s, gc {} ms, heap {} of {} MB", name, String.format(Locale.ROOT, "%.0f", FRAMES.size() / Math.max(.01, seconds)), (int) seconds, gc() - gc, (r.totalMemory() - r.freeMemory()) >> 20, r.maxMemory() >> 20);
            Napuli.LOGGER.info("[PERF] frames {}", stats(FRAMES)); Napuli.LOGGER.info("[PERF] ticks  {}", stats(TICKS)); Napuli.LOGGER.info("[PERF] between ticks {}", stats(GAPS));
            for (var l : List.of(server, render)) {
                Napuli.LOGGER.info("[PERF] {}: busy {}% worst stall {} ms", l.name, 100 * l.busy / Math.max(1, l.samples), l.worst / 1_000_000);
                top(l.name + " own", l.own, l.samples, 14); top(l.name + " from", l.whole, l.samples, 14); top(l.name + " STALL", l.stall, l.samples, 7);
            }
        }
    }
    private NovitaPerf() {}
}
