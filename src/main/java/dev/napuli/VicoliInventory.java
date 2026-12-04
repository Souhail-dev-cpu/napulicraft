package dev.napuli;

import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;

/** The menu equips an existing stack. Vanilla use packets still drive and complete the animation. */
public final class VicoliInventory {
    public record Select(UUID request, int slot, Identifier item) implements CustomPacketPayload {
        public static final Type<Select> TYPE = new Type<>(Napuli.id("vicoli_select"));
        static final StreamCodec<RegistryFriendlyByteBuf, Select> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeUUID(value.request());
            buf.writeVarInt(value.slot());
            buf.writeIdentifier(value.item());
        }, buf -> new Select(buf.readUUID(), buf.readVarInt(), buf.readIdentifier()));
        @Override public Type<Select> type() { return TYPE; }
    }

    public record Selection(UUID request, InteractionHand hand, Component error) implements CustomPacketPayload {
        public static final Type<Selection> TYPE = new Type<>(Napuli.id("vicoli_selection"));
        static final StreamCodec<RegistryFriendlyByteBuf, Selection> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeUUID(value.request());
            buf.writeEnum(value.hand());
            ComponentSerialization.STREAM_CODEC.encode(buf, value.error());
        }, buf -> new Selection(buf.readUUID(), buf.readEnum(InteractionHand.class), ComponentSerialization.STREAM_CODEC.decode(buf)));
        @Override public Type<Selection> type() { return TYPE; }
        public boolean accepted() { return error.getString().isEmpty(); }
    }

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(Select.TYPE, Select.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Selection.TYPE, Selection.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Select.TYPE, (request, context) -> {
            var player = context.player();
            if (ServerPlayNetworking.canSend(player, Selection.TYPE))
                ServerPlayNetworking.send(player, equip(player, request));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) return;
            for (var player : server.getPlayerList().getPlayers()) upgradePockets(player);
        });
    }

    static Selection equip(ServerPlayer player, Select request) {
        var inventory = player.getInventory();
        int slot = request.slot();
        if (VicoliItems.blocked(player) || player.isUsingItem() || player.containerMenu != player.inventoryMenu)
            return reject(request, CityText.t("vicoli.unavailable"));
        if (slot != Inventory.SLOT_OFFHAND && (slot < 0 || slot >= Inventory.INVENTORY_SIZE))
            return reject(request, CityText.t("vicoli.missing"));
        var stack = inventory.getItem(slot);
        var item = VicoliItems.supply(stack);
        if (item == null || !request.item().equals(BuiltInRegistries.ITEM.getKey(item)))
            return reject(request, CityText.t("vicoli.missing"));
        var usable = VicoliItems.upgrade(stack);
        Component unavailable = VicoliItems.unavailable(player, usable);
        if (unavailable != null) return reject(request, unavailable);

        if (usable != stack) inventory.setItem(slot, usable);
        if (Inventory.isHotbarSlot(slot)) {
            inventory.setSelectedSlot(slot);
            player.connection.send(new ClientboundSetHeldSlotPacket(slot));
        } else if (slot != Inventory.SLOT_OFFHAND) {
            int held = inventory.getSelectedSlot();
            inventory.setItem(slot, inventory.getItem(held));
            inventory.setItem(held, usable);
        }
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
        return new Selection(request.request(), slot == Inventory.SLOT_OFFHAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, Component.empty());
    }

    private static Selection reject(Select request, Component error) {
        return new Selection(request.request(), InteractionHand.MAIN_HAND, error);
    }

    static void upgradePockets(ServerPlayer player) {
        var inventory = player.getInventory();
        boolean changed = false;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) changed |= upgradeSlot(inventory, slot);
        changed |= upgradeSlot(inventory, Inventory.SLOT_OFFHAND);
        if (changed) {
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
        }
    }

    private static boolean upgradeSlot(Inventory inventory, int slot) {
        var current = inventory.getItem(slot);
        var converted = VicoliItems.upgrade(current);
        if (converted == current) return false;
        inventory.setItem(slot, converted);
        return true;
    }

    private VicoliInventory() {}
}
