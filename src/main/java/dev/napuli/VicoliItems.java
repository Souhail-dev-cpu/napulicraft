package dev.napuli;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.level.Level;

/** Collectible supplies with timed gestures driven by the normal hand-use packets. */
public final class VicoliItems {
    private static final String PRODUCT_TAG = "vicoli_product";
    private static final String READY_TAG = "vicoli_ready";
    private static final Map<String, Supply> BY_PRODUCT = new LinkedHashMap<>();
    private static Item syringe;

    public enum Profile {
        STIMULANT(0xffe6aa62), DEPRESSANT(0xff93adf2), HALLUCINOGEN(0xffd5a4ec),
        DISSOCIATIVE(0xff7ac9da), OTHER(0xffaaca8a), TOBACCO(0xffd6c3a2);

        private final int color;
        Profile(int color) { this.color = color; }
        public int color() { return color; }
        private String key() { return "napuli.ui.vicoli." + name().toLowerCase(Locale.ROOT); }
        public Component label() { return Component.translatable(key()); }
        public Component effects() { return Component.translatable(key() + "_effects"); }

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

    public enum Form {
        SMOKE(72, "lit_roll"), NASAL(34, "opened_packet"), TABLET(30, "loose_tablet"),
        BUCCAL(32, "loose_strip"), ORAL(40, "open_vial"), INJECTION(54, "syringe"),
        SPRAY(36, "nasal_spray"), TOPICAL(46, "gel_tube");

        private final int ticks;
        private final Identifier model;

        Form(int ticks, String model) {
            this.ticks = ticks;
            this.model = Napuli.id("vicoli_" + model);
        }

        public int ticks() { return ticks; }
        public boolean usesBothArms() { return this == INJECTION || this == TOPICAL; }

        static Form forProduct(VicoliEffects.Reaction product) {
            return switch (product) {
                case SIGARETTE, TABACCO, CANNABIS, OPPIO, CRACK, DMT -> SMOKE;
                case COCAINA, METAMFETAMINE, KETAMINA, PCP -> NASAL;
                case AMFETAMINE, MDMA, BARBITURICI, BENZODIAZEPINE, MESCALINA -> TABLET;
                case LSD, KHAT, PSILOCIBINA -> BUCCAL;
                case GHB, METADONE, NPS -> ORAL;
                case EROINA, MORFINA, FENTANYL -> INJECTION;
            };
        }
    }

    static abstract class TimedSupply extends Item {
        final Form form;

        TimedSupply(Properties properties, Form form, int cooldown, String group) {
            super(properties.component(DataComponents.CONSUMABLE,
                            Consumable.builder().consumeSeconds(form.ticks / 20f).animation(ItemUseAnimation.NONE)
                                    .sound(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EMPTY))
                                    .hasConsumeParticles(false).build())
                    .component(DataComponents.USE_COOLDOWN, new UseCooldown(cooldown / 20f, Optional.of(Napuli.id(group)))));
            this.form = form;
        }

        @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            Component error = player instanceof ServerPlayer server ? unavailable(server, stack)
                    : form == Form.INJECTION && syringeSlot(player) < 0 ? CityText.t("vicoli.syringe_required") : null;
            if (error != null) {
                if (player instanceof ServerPlayer server) server.sendOverlayMessage(error);
                return InteractionResult.FAIL;
            }
            if (player.isUsingItem()) return InteractionResult.FAIL;
            return super.use(level, player, hand);
        }

        @Override public void onUseTick(Level level, LivingEntity consumer, ItemStack stack, int remaining) {
            if (!(consumer instanceof ServerPlayer player)) return;
            if (blocked(player) || form == Form.INJECTION && syringeSlot(player) < 0) {
                player.stopUsingItem();
                return;
            }
            int elapsed = form.ticks - remaining;
            if (form == Form.SMOKE && (elapsed == 32 || elapsed == 59)) smoke(player);
        }

        @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity consumer) {
            if (!(consumer instanceof ServerPlayer player)) return super.finishUsingItem(stack, level, consumer);
            if (blocked(player)) return stack;
            if (form == Form.INJECTION) {
                int slot = syringeSlot(player);
                if (slot < 0) return stack;
                if (!player.hasInfiniteMaterials()) player.getInventory().removeItem(slot, 1);
            }
            Component name = stack.getHoverName();
            var remaining = super.finishUsingItem(stack, level, consumer);
            apply(player);
            player.sendOverlayMessage(CityText.t("vicoli.used", name));
            return remaining;
        }

        abstract void apply(ServerPlayer player);
    }

    private static final class Supply extends TimedSupply {
        final Profile profile;
        final VicoliEffects.Reaction reaction;

        Supply(Properties properties, Profile profile, Form form, VicoliEffects.Reaction reaction) {
            super(properties, form, 100, "vicoli_use");
            this.profile = profile;
            this.reaction = reaction;
        }

        @Override void apply(ServerPlayer player) {
            for (var effect : reaction.effects()) player.addEffect(new MobEffectInstance(effect));
            if (profile == Profile.TOBACCO) return;
            reaction.applyVision(player);
            VicoliMarket.markImpaired(player, reaction.duration());
        }
    }

    static void register() {
        var syringeKey = ResourceKey.create(Registries.ITEM, Napuli.id("vicoli_syringe"));
        syringe = Registry.register(BuiltInRegistries.ITEM, syringeKey, new Item(new Item.Properties().setId(syringeKey)));
        for (var product : VicoliMarket.PRODUCTS) {
            if (product.category().equals("Armeria")) continue;
            Profile profile = Profile.forProduct(product);
            var reaction = VicoliEffects.Reaction.valueOf(product.name().toUpperCase(Locale.ROOT));
            Form form = Form.forProduct(reaction);
            String path = "vicoli_" + reaction.id();
            var key = ResourceKey.create(Registries.ITEM, Napuli.id(path));
            var lore = new ArrayList<Component>();
            lore.add(effectText(reaction));
            if (form == Form.INJECTION) lore.add(CityText.t("vicoli.syringe_required"));
            var properties = new Item.Properties().setId(key).component(DataComponents.LORE, new ItemLore(lore));
            var supply = new Supply(properties, profile, form, reaction);
            Registry.register(BuiltInRegistries.ITEM, key, supply);
            BY_PRODUCT.put(product.name(), supply);
        }
    }

    public static List<Item> all() { return new ArrayList<>(BY_PRODUCT.values()); }
    static Item syringe() { return syringe; }
    static Item forProduct(String name) { return BY_PRODUCT.get(name); }

    public static Form form(ItemStack stack) {
        return stack.getItem() instanceof TimedSupply item ? item.form : null;
    }

    public static ItemStack handModel(ItemStack stack, Form form) {
        var prop = stack.copyWithCount(1);
        prop.set(DataComponents.ITEM_MODEL, switch (form) {
            case SMOKE -> stack.is(forProduct("Crack")) || stack.is(forProduct("DMT")) || stack.is(forProduct("Oppio"))
                    ? Napuli.id("vicoli_glass_pipe") : form.model;
            case BUCCAL -> stack.is(forProduct("Khat")) || stack.is(forProduct("Psilocibina"))
                    ? stack.get(DataComponents.ITEM_MODEL) : form.model;
            default -> form.model;
        });
        return prop;
    }

    private static int syringeSlot(Player player) {
        var inventory = player.getInventory();
        if (inventory.getItem(Inventory.SLOT_OFFHAND).is(syringe)) return Inventory.SLOT_OFFHAND;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (inventory.getItem(slot).is(syringe)) return slot;
        }
        return -1;
    }

    private static void smoke(ServerPlayer player) {
        var forward = player.getLookAngle();
        var puff = player.getEyePosition().add(forward.scale(.71)).add(0, -.20, 0);
        CityEffects.particles(player.level(), ParticleTypes.WHITE_SMOKE, puff.x, puff.y, puff.z,
                3, .075, .04, .075, .016);
    }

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

    public static Component effects(ItemStack stack) {
        return supply(stack) instanceof Supply item ? effectText(item.reaction) : Component.empty();
    }

    private static Component effectText(VicoliEffects.Reaction reaction) {
        return CityText.t("vicoli.effects." + reaction.id());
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
        if (form(stack) == Form.INJECTION && syringeSlot(player) < 0) return CityText.t("vicoli.syringe_required");
        return null;
    }

    private VicoliItems() {}
}
