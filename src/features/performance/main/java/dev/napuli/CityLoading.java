package dev.napuli;

import java.lang.management.ManagementFactory;

/** Live ticks reduce their work budget while the processor is busy. */
public final class CityLoading {
    private static final com.sun.management.OperatingSystemMXBean CPU =
            ManagementFactory.getPlatformMXBean(com.sun.management.OperatingSystemMXBean.class);
    private static long sampled;
    private static boolean busy;
    private static double load = -1;

    static boolean pressure() {
        long now = System.nanoTime();
        if (now - sampled >= 500_000_000L || sampled == 0) {
            sampled = now;
            load = CPU == null ? -1 : CPU.getCpuLoad();
            if (load < 0 && CPU != null) load = CPU.getProcessCpuLoad();
            busy = pressureAt(load,busy);
        }
        return busy;
    }

    static boolean pressureAt(double fraction, boolean previouslyBusy) {
        return fraction >= (previouslyBusy ? .75 : .80);
    }

    static String status() {
        pressure();
        return load < 0 ? "CPU n/d" : "CPU " + Math.round(load * 100) + "% · " + (busy ? "caricamento ridotto" : "caricamento normale");
    }

    private CityLoading() {}
}
