package dev.napuli.client;

import dev.napuli.ServerBeat;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Time as the server lives it: it stops when the server does. Used to know when a match is really over. */
public final class ServerPulse {
    private static int ticks;
    /** the moment so many server ticks from now */
    public static int in(int more) { return ticks + more; }
    public static boolean before(int moment) { return moment - ticks > 0; }
    static void register() { ClientPlayNetworking.registerGlobalReceiver(ServerBeat.TYPE, (packet, ctx) -> ticks += ServerBeat.EVERY); }
    private ServerPulse() {}
}
