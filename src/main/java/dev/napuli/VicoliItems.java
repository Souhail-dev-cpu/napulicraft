package dev.napuli;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.Level;

/** Collectible game items used through Minecraft's timed hand animations. */
public final class VicoliItems {
    private static final String PRODUCT_TAG = "vicoli_product";
    private static final String READY_TAG = "vicoli_ready";
    private static final UseCooldown COOLDOWN = new UseCooldown(5.0f, Optional.of(Napuli.id("vicoli_use")));
    private static final Map<String, Supply> BY_PRODUCT = new LinkedHashMap<>();

    public enum Profile {
        STIMULANT(0xffe6aa62), DEPRESSANT(0xff93adf2), HALLUCINOGEN(0xffd5a4ec),
        DISSOCIATIVE(0xff7ac9da), OTHER(0xffaaca8a), TOBACCO(0xffd6c3a2);

        private final int color;
        Profile(int color) { this.color = color; }
        public int color() { return color; }
        private String key() { return "napuli.ui.vicoli." + name().toLowerCase(Locale.ROOT); }
        public Component label() { return Component.translatable(key()); }
        public Component effects() { return Component.translatable(key() + "_effects"); }

        List<MobEffectInstance> effectsForUse() {
            return switch (this) {
                case STIMULANT -> List.of(new MobEffectInstance(MobEffects.SPEED, 240), new MobEffectInstance(MobEffects.NAUSEA, 180));
                case DEPRESSANT -> List.of(new MobEffectInstance(MobEffects.SLOWNESS, 300), new MobEffectInstance(MobEffects.WEAKNESS, 220));
                case HALLUCINOGEN -> List.of(new MobEffectInstance(MobEffects.NAUSEA, 260), new MobEffectInstance(MobEffects.DARKNESS, 150));
                case DISSOCIATIVE -> List.of(new MobEffectInstance(MobEffects.DARKNESS, 230), new MobEffectInstance(MobEffects.SLOWNESS, 180));
                case OTHER -> List.of(new MobEffectInstance(MobEffects.SLOWNESS, 180), new MobEffectInstance(MobEffects.NAUSEA, 140));
                case TOBACCO -> List.of();
            };
        }

        static Profile forProduct(VicoliMarket.Product product) {
            return switch (product.category()) {
                case "Stimolanti" -> STIMULANT;
                case "Depressori" -> DEPRESSANT;
                case "Allucinogeni" -> HALLUCINOGEN;
                case "Dissociativi" -> DISSOCIATIVE;
                case "Altre sostanze" -> OTHER;
                case "Tabacchi" -> TOBACCO;
                default -> throw new IllegalArgumentException("Unusable product: " + product.name());
            };
        }
    }

    private enum Form {
        PACKET(ItemUseAnimation.EAT, 1.65f),
        VIAL(ItemUseAnimation.DRINK, 2.0f),
        SMOKE(ItemUseAnimation.TOOT_HORN, 2.4f);

        final ItemUseAnimation animation;
        final float seconds;
        Form(ItemUseAnimation animation, float seconds) {
            this.animation = animation;
            this.seconds = seconds;
        }

        static Form forProduct(String name) {
            return switch (name) {
                case "GHB", "Morfina", "Metadone", "Ketamina", "Fentanyl", "NPS" -> VIAL;
                case "Sigarette", "Tabacco", "Cannabis", "Oppio" -> SMOKE;
                default -> PACKET;
            };
        }
    }

    private static final class Supply extends Item {
        final Profile profile;
        final Form form;

        Supply(Properties properties, Profile profile, Form form) {
            super(properties);
            this.profile = profile;
            this.form = form;
        }

        @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer server && unavailable(server, player.getItemInHand(hand)) != null)
                return InteractionResult.FAIL;
            return super.use(level, player, hand);
        }

        @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity consumer) {
            if (!(consumer instanceof ServerPlayer player)) return super.finishUsingItem(stack, level, consumer);
            if (blocked(player)) return stack;
            Component name = stack.getHoverName();
            ItemStack remaining = super.finishUsingItem(stack, level, consumer);
            if (profile != Profile.TOBACCO) VicoliMarket.markImpaired(player);
            var particle = form == Form.SMOKE ? ParticleTypes.SMOKE
                    : form == Form.VIAL ? ParticleTypes.BUBBLE_POP : ParticleTypes.POOF;
            CityEffects.particles(player.level(), particle, player.getX(), player.getEyeY(), player.getZ(),
                    5, .15, .12, .15, .02);
            player.sendOverlayMessage(CityText.t("vicoli.used", name));
            return remaining;
        }
    }

    static void register() {
        for (var product : VicoliMarket.PRODUCTS) {
            if (product.category().equals("Armeria")) continue;
            Profile profile = Profile.forProduct(product);
            Form form = Form.forProduct(product.name());
            String path = "vicoli_" + product.name().toLowerCase(Locale.ROOT).replace(' ', '_');
            var key = ResourceKey.create(Registries.ITEM, Napuli.id(path));
            var consumable = Consumable.builder().consumeSeconds(form.seconds).animation(form.animation)
                    .sound(form == Form.VIAL ? SoundEvents.GENERIC_DRINK : SoundEvents.GENERIC_EAT)
                    .hasConsumeParticles(form == Form.PACKET);
            var effects = profile.effectsForUse();
            if (!effects.isEmpty()) consumable.onConsume(new ApplyStatusEffectsConsumeEffect(effects));
            var properties = new Item.Properties().setId(key)
                    .component(DataComponents.CONSUMABLE, consumable.build())
                    .component(DataComponents.USE_COOLDOWN, COOLDOWN)
                    .component(DataComponents.LORE, new ItemLore(List.of(profile.effects())));
            var supply = new Supply(properties, profile, form);
            net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, key, supply);
            BY_PRODUCT.put(product.name(), supply);
        }
    }

    public static List<Item> all() { return new ArrayList<>(BY_PRODUCT.values()); }
    static Item forProduct(String name) { return BY_PRODUCT.get(name); }

    private static Supply legacySupply(ItemStack stack) {
        if (!stack.is(Items.PAPER)) return null;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : BY_PRODUCT.get(data.copyTag().getStringOr(PRODUCT_TAG, ""));
    }

    public static Item supply(ItemStack stack) {
        return stack.getItem() instanceof Supply item ? item : legacySupply(stack);
    }

    public static Profile profile(ItemStack stack) {
        return supply(stack) instanceof Supply item ? item.profile : null;
    }

    /** Convert the saved paper representation in place, keeping counts and unrelated metadata. */
    static ItemStack upgrade(ItemStack stack) {
        var item = legacySupply(stack);
        if (item == null) return stack;
        var tag = stack.get(DataComponents.CUSTOM_DATA).copyTag();
        String oldName = tag.getStringOr(PRODUCT_TAG, "");
        var converted = stack.transmuteCopy(item);
        tag.remove(PRODUCT_TAG);
        tag.remove(READY_TAG);
        if (tag.isEmpty()) converted.remove(DataComponents.CUSTOM_DATA);
        else converted.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        var customName = converted.get(DataComponents.CUSTOM_NAME);
        if (customName != null && (customName.getString().equals(oldName) || customName.getString().equals(oldName + " · rollato")))
            converted.remove(DataComponents.CUSTOM_NAME);
        return converted;
    }

    static boolean blocked(ServerPlayer player) {
        return !player.isAlive() || player.isSpectator() || Carabinieri.isJailed(player) || Carabinieri.restrained(player);
    }

    static Component unavailable(ServerPlayer player, ItemStack stack) {
        if (blocked(player)) return CityText.t("vicoli.unavailable");
        if (player.getCooldowns().isOnCooldown(stack)) return CityText.t("vicoli.cooldown");
        return null;
    }

    private VicoliItems() {}
}
