package dev.napuli;

import java.util.LinkedHashMap;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

public final class FootballKits {
    private static final LinkedHashMap<String, Item> SHIRTS = new LinkedHashMap<>();
    private static final String KEEPER = "maglia_portiere";

    private FootballKits() {}

    static void register() {
        for (String club : FootballCardBook.LEGACY_CLUBS) {
            register(id(club, false));
            register(id(club, true));
        }
        for (int index = 0; index < 8; index++) {
            register(id("lega_" + index, false));
            register(id("lega_" + index, true));
        }
        register(KEEPER);
    }

    private static void register(String name) {
        var asset = Napuli.id(name);
        var item = Registry.register(BuiltInRegistries.ITEM, asset, new Item(new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, asset)).stacksTo(1)
                .component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.CHEST)
                        .setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, asset)).build())));
        SHIRTS.put(name, item);
    }

    static void addCreativeItems(net.minecraft.world.item.CreativeModeTab.Output output) {
        SHIRTS.values().forEach(output::accept);
    }

    static String id(String club, boolean away) {
        return "maglia_" + club + (away ? "_trasferta" : "_casa");
    }

    public static String visualId(String club, boolean away) {
        return id(FootballCardBook.LEGACY_CLUBS.contains(club) ? club : "lega_" + Math.floorMod(club.hashCode(), 8), away);
    }

    static ItemStack shirt(String club, boolean away, boolean keeper) {
        var shirt = new ItemStack(SHIRTS.get(keeper ? KEEPER : visualId(club, away)));
        if (!keeper && !FootballCardBook.LEGACY_CLUBS.contains(club))
            shirt.set(DataComponents.CUSTOM_NAME, Component.literal("Maglia " + CityLeague.name(club) + (away ? " · trasferta" : " · casa")));
        return shirt;
    }

    static int collect(ServerPlayer player, boolean away) {
        if (player.level().dimension() != NapoliMap.LEVEL) return 0;
        var member = player.getAttached(CityLeague.MEMBER);
        if (member == null || FootballDivisions.club(member.team()) == null) {
            NapoliNotice.show(player, Component.translatable("napuli.football.cards.choose_club"));
            return 0;
        }
        var shirt = shirt(member.team(), away, false);
        if (player.getInventory().contains(shirt)) return 0;
        var name = shirt.getHoverName();
        if (!player.getInventory().add(shirt)) return 0;
        NapoliNotice.show(player, Component.translatable("napuli.football.cards.shirt_ready", name));
        return 1;
    }
}
