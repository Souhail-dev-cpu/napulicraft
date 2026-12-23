package dev.napuli;

import net.minecraft.world.entity.Entity;

/** Anything with a radio on board: scooters and cars. The set is synced on the vehicle, and every client nearby hears it from there. */
public interface RadioVehicle {
    int station();
    void setStation(int station);
    long talkCue();
    /** the next listener on the talk show */
    void nextTalkCall();
    /** who may turn the knob: the driver, or whoever pays the taxi */
    boolean tunes(Entity who);
    /** a parade scooter plays its own song */
    default boolean inParade() { return false; }
    /** a car keeps most of the music inside */
    default boolean closed() { return false; }
    default boolean radioOn() { return station() != Radio.OFF; }
    default Entity body() { return (Entity) this; }
    static RadioVehicle of(Entity entity) { return entity instanceof RadioVehicle set ? set : null; }
}
