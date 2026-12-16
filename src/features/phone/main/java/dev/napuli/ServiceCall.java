package dev.napuli;

import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** A live view of a booking. Only free crews rank calls, never those carrying a passenger or cargo. */
record ServiceCall<T>(ServerPlayer customer, T job, BlockPos pickup, long bookedAt) {
    private static final int PRIORITY_WAIT = 30 * 20;

    static <T> Comparator<ServiceCall<T>> priority(Vec3 origin, long now) {
        // Recent bookings compete by distance. Older ones go first in order of arrival.
        return Comparator.<ServiceCall<T>>comparingLong(call -> call.bookedAt <= now - PRIORITY_WAIT
                        ? call.bookedAt : Long.MAX_VALUE)
                .thenComparingDouble(call -> call.pickup.distToCenterSqr(origin))
                .thenComparingLong(ServiceCall::bookedAt)
                .thenComparing(call -> call.customer.getUUID());
    }
}
