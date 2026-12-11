package dev.napuli;

import java.lang.management.ManagementFactory;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.server.level.ServerLevel;

/** Only initial map construction may yield the server thread. Live ticks reduce their work budget. */
public final class CityLoading {
    private static final com.sun.management.OperatingSystemMXBean CPU =
            ManagementFactory.getPlatformMXBean(com.sun.management.OperatingSystemMXBean.class);
    private static volatile ServerLevel building;
    private static int writes;
    private static long sampled, nextYield, pausedNanos;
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

    static void build(ServerLevel city, Runnable generation) {
        writes = 0;
        pausedNanos = 0;
        building = city;
        try { generation.run(); }
        finally {
            building = null;
            Napuli.LOGGER.info("Caricamento Napoli: {} scritture, {} ms di pausa per pressione CPU", writes, pausedNanos / 1_000_000);
        }
    }

    public static void checkpoint(Object level) {
        if (building != level || (++writes & 1023) != 0 || !pressure()) return;
        long now = System.nanoTime();
        if (now >= nextYield) {
            LockSupport.parkNanos(12_000_000L);
            long resumed = System.nanoTime();
            pausedNanos += resumed - now;
            nextYield = resumed + 16_000_000L;
        }
    }

    private CityLoading() {}
}
