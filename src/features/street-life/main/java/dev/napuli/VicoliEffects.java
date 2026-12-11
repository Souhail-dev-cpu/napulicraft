package dev.napuli;

import java.util.List;
import java.util.Locale;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

import static net.minecraft.world.effect.MobEffects.*;

/** Time and severity are expressed in game units. */
public final class VicoliEffects {
    public enum Vision {
        DRAGONS(0x9c6eb9), BREATHING(0x8cbe8c), HALOS(0xe4b385), FRACTALS(0x75b6d2),
        DETACHED(0x91a6b0), SHADOWS(0x4e465c), SOFT(0xb7bd79);

        private final int color;
        private Holder<MobEffect> status;

        Vision(int color) { this.color = color; }
        public int color() { return color; }
        public MobEffectInstance active(LivingEntity player) { return player.getEffect(status); }
        String id() { return "vicoli_" + name().toLowerCase(Locale.ROOT); }
    }

    enum Reaction {
        COCAINA(fx(SPEED, 12, 1), fx(WEAKNESS, 18), fx(NAUSEA, 5)),
        CRACK(fx(SPEED, 7, 2), fx(WEAKNESS, 16, 1), fx(NAUSEA, 8)),
        AMFETAMINE(fx(SPEED, 24), fx(WEAKNESS, 28)),
        METAMFETAMINE(fx(SPEED, 30, 1), fx(WEAKNESS, 36, 1), fx(NAUSEA, 12)),
        MDMA(Vision.HALOS, 24, fx(SPEED, 18), fx(WEAKNESS, 26)),
        KHAT(fx(SPEED, 10), fx(NAUSEA, 3)),
        EROINA(Vision.DETACHED, 20, fx(SLOWNESS, 25, 1), fx(WEAKNESS, 25)),
        MORFINA(fx(SLOWNESS, 20), fx(WEAKNESS, 14)),
        OPPIO(fx(SLOWNESS, 16), fx(WEAKNESS, 16), fx(NAUSEA, 6)),
        FENTANYL(Vision.DETACHED, 20, fx(SLOWNESS, 28, 2), fx(WEAKNESS, 28, 1)),
        METADONE(fx(SLOWNESS, 30), fx(WEAKNESS, 22)),
        BARBITURICI(Vision.DETACHED, 15, fx(SLOWNESS, 24, 1), fx(MINING_FATIGUE, 24)),
        BENZODIAZEPINE(Vision.SOFT, 16, fx(SLOWNESS, 19), fx(MINING_FATIGUE, 14)),
        GHB(Vision.DETACHED, 14, fx(SLOWNESS, 19, 1), fx(NAUSEA, 10)),
        LSD(Vision.DRAGONS, 38, fx(NAUSEA, 6)),
        MESCALINA(Vision.HALOS, 28, fx(NAUSEA, 12), fx(SLOWNESS, 8)),
        PSILOCIBINA(Vision.BREATHING, 26, fx(NAUSEA, 8), fx(SLOWNESS, 12)),
        DMT(Vision.FRACTALS, 14, fx(SLOWNESS, 10)),
        KETAMINA(Vision.DETACHED, 22, fx(SLOWNESS, 20, 1), fx(MINING_FATIGUE, 16)),
        PCP(Vision.SHADOWS, 25, fx(SLOWNESS, 22), fx(NAUSEA, 11), fx(MINING_FATIGUE, 14)),
        NPS(null, 17, fx(NAUSEA, 10), fx(SLOWNESS, 14)),
        CANNABIS(Vision.SOFT, 21, fx(SLOWNESS, 16), fx(MINING_FATIGUE, 10), fx(HUNGER, 12)),
        SIGARETTE(), TABACCO();

        private final Vision vision;
        private final int visionTicks;
        private final List<MobEffectInstance> effects;

        Reaction(MobEffectInstance... effects) { this(null, 0, effects); }

        Reaction(Vision vision, int seconds, MobEffectInstance... effects) {
            this.vision = vision;
            this.visionTicks = seconds * 20;
            this.effects = List.of(effects);
        }

        List<MobEffectInstance> effects() { return effects; }
        String id() { return name().toLowerCase(Locale.ROOT); }

        void applyVision(ServerPlayer player) {
            Vision scene = this == NPS ? switch (player.getRandom().nextInt(3)) {
                case 0 -> Vision.SHADOWS;
                case 1 -> Vision.DETACHED;
                default -> Vision.FRACTALS;
            } : vision;
            if (scene == null) return;
            clearVision(player);
            player.addEffect(new MobEffectInstance(scene.status, visionTicks, 0, false, false, false));
        }

        int duration() {
            return Math.max(visionTicks, effects.stream().mapToInt(MobEffectInstance::getDuration).max().orElse(0));
        }
    }

    static void register() {
        for (Vision vision : Vision.values()) {
            vision.status = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, Napuli.id(vision.id()),
                    new MobEffect(MobEffectCategory.NEUTRAL, vision.color) {});
        }
    }

    static void clearVision(ServerPlayer player) {
        for (Vision vision : Vision.values()) player.removeEffect(vision.status);
    }

    private static MobEffectInstance fx(Holder<MobEffect> type, int seconds) { return fx(type, seconds, 0); }

    private static MobEffectInstance fx(Holder<MobEffect> type, int seconds, int level) {
        return new MobEffectInstance(type, seconds * 20, level, false, false, true);
    }

    private VicoliEffects() {}
}
