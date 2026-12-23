package dev.napuli;

import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The radio of scooters and cars, GTA style: the driver picks a station on the radio wheel (key R), the station is synced on
 * the vehicle itself, and every client near it plays that station from there (the sound follows it and dies with it). The songs and station names live in the songs resource pack (assets/napuli/radio/stations.json).
 */
public final class Radio {
	private Radio() {}

	public static final int OFF = -1, PARADE = 99, MAX_STATIONS = 16;
	// Saved motorini and multiplayer clients use channel 16 for Radio Vicoli.
	public static final int TALK = 16, BELLA = 20, RADIO24 = 21;

	public static boolean isLive(int channel) { return channel == BELLA || channel == RADIO24; }

	/** client -> server: the driver tuned to a station (OFF to switch the radio off) */
	public record Tune(int station) implements CustomPacketPayload {
		public static final Type<Tune> TYPE = new Type<>(Napuli.id("radio_tune"));
		public static final StreamCodec<ByteBuf, Tune> CODEC = ByteBufCodecs.VAR_INT.map(Tune::new, Tune::station);
		@Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	static void register() {
		Songs.register();
		PayloadTypeRegistry.serverboundPlay().register(Tune.TYPE, Tune.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Tune.TYPE, (payload, ctx) -> {
			tune(ctx.player(), payload.station());
		});
	}

	/** All clients, including passengers, must pass this server-side driver check. */
	static boolean tune(net.minecraft.server.level.ServerPlayer player, int station) {
		boolean music = station >= 0 && station < MAX_STATIONS;
		if (!music && !isLive(station) && station != OFF && station != TALK) return false;
		if (!(player.getVehicle() instanceof RadioVehicle set) || !set.tunes(player) || set.inParade()) return false;
		if (station == TALK && set.station() == TALK) {
			set.nextTalkCall();
			return true;
		}
		if (set instanceof CityVehicle car) car.tune(station);
		else set.setStation(station);
		return true;
	}
}
