package dev.napuli;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

/** The noises of the games hall, made by tools/audio/sala.cjs. */
public final class GameSounds {
    public static final SoundEvent BALL = add("biglia"), CUSHION = add("sponda"), POCKET = add("buca"), CUE = add("stecca"), ROLL = add("palla_rotola"), PINS = add("birilli"), PIN = add("birillo"), GUTTER = add("canaletta"),
            BAT = add("mazza"), MISS = add("mazza_vuoto"), MACHINE = add("lanciapalle"), DART = add("freccetta"), RIM = add("ferro"), SWISH = add("retina"), BOUNCE = add("rimbalzo"), WOOD = add("biliardino_legno"), KICK = add("biliardino_tiro"), GOAL = add("biliardino_gol");
    private static SoundEvent add(String id) { var key = Napuli.id("sala." + id); return Registry.register(BuiltInRegistries.SOUND_EVENT, key, SoundEvent.createVariableRangeEvent(key)); }
    static void register() {}
    private GameSounds() {}
}
