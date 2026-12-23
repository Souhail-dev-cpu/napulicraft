package dev.napuli.client;

import static dev.napuli.CityText.t;

import dev.napuli.Napuli;
import dev.napuli.VicoliInventory;
import dev.napuli.VicoliItems;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class VicoliInventoryScreen extends NapoliScreen {
    private static final int ROW_HEIGHT = 36;
    private static AutoUse autoUse;
    private record Entry(Item item, int slot, int count) {}
    private record AutoUse(LocalPlayer player, InteractionHand hand, Item item, int deadline) {}
    private final Screen parent;
    private List<Entry> entries = List.of();
    private int page, rows, pendingTicks;
    private boolean coolingDown;
    private UUID pending;
    private Item requested;
    private Component status = Component.empty();

    VicoliInventoryScreen(Screen parent) {
        super(t("vicoli.title"));
        this.parent = parent;
    }

    static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen)
                    || !ClientPlayNetworking.canSend(VicoliInventory.Select.TYPE)) return;
            var button = Button.builder(t("vicoli.title"), b -> client.gui.setScreen(new VicoliInventoryScreen(screen)))
                    .bounds(width - 120, Math.max(2, (height - 166) / 2 - 23), 112, 20).build();
            Screens.getWidgets(screen).add(button);
        });
        ClientPlayNetworking.registerGlobalReceiver(VicoliInventory.Selection.TYPE, (packet, context) -> {
            if (context.client().gui.screen() instanceof VicoliInventoryScreen screen) screen.selected(packet);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (autoUse == null) return;
            var player = client.player;
            if (player != autoUse.player() || !player.isUsingItem()) {
                autoUse = null;
            } else if (client.gui.screen() != null || !holdMenuUse(player)) {
                autoUse = null;
                client.gameMode.releaseUsingItem(player);
            }
        });
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Napuli.id("vicoli_use_progress"),
                graphics -> drawProgress(graphics));
    }

    /** Keep only a menu-initiated use running without a held mouse button. */
    public static boolean holdMenuUse(Player player) {
        return autoUse != null && autoUse.player() == player && player.tickCount <= autoUse.deadline()
                && player.getUsedItemHand() == autoUse.hand() && player.getItemInHand(autoUse.hand()).is(autoUse.item())
                && player.getUseItem().is(autoUse.item());
    }

    private static void drawProgress(GuiGraphicsExtractor graphics) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.gui.screen() != null) return;
        var player = client.player;
        var stack = player.getUseItem();
        var profile = VicoliItems.profile(stack);
        if (!player.isUsingItem() || profile == null) return;
        int duration = stack.getUseDuration(player);
        float progress = Math.clamp(player.getTicksUsingItem() / (float) Math.max(1, duration), 0, 1);
        int x = graphics.guiWidth() / 2 - 65;
        int y = graphics.guiHeight() - 69;
        graphics.fill(x, y, x + 130, y + 20, PANEL);
        graphics.fill(x, y + 17, x + Math.round(130 * progress), y + 20, profile.color());
        var label = fit(client.font, stack.getHoverName().getString(), 116);
        graphics.text(client.font, label, x + (130 - client.font.width(label)) / 2, y + 4, TEXT, false);
    }

    @Override protected Component subtitle() { return t("vicoli.owned", entries.size()); }

    @Override protected void init() {
        entries = carried();
        layout(400, 290);
        rows = Math.max(1, (panelHeight - 87) / ROW_HEIGHT);
        page = Math.clamp(page, 0, pages() - 1);
        coolingDown = isCoolingDown(entries);
        int index = 0;
        for (var entry : visible()) {
            int y = top + 44 + (index++) * ROW_HEIGHT;
            var action = button(left + panelWidth - 76, y + 6, 54, 22, t("vicoli.use"), () -> select(entry));
            action.active = pending == null && !coolingDown;
            var stack = entry.item().getDefaultInstance();
            var detail = coolingDown ? t("vicoli.cooldown") : VicoliItems.profile(stack).label();
            action.setTooltip(net.minecraft.client.gui.components.Tooltip.create(stack.getHoverName().copy().append("\n").append(detail)));
        }
        button(left + 10, bottom - 26, 24, Component.literal("←"), () -> changePage(-1)).active = page > 0;
        button(left + 38, bottom - 26, 24, Component.literal("→"), () -> changePage(1)).active = page + 1 < pages();
        button(left + panelWidth - 76, bottom - 26, 64, t("screen.back"), this::onClose);
    }

    private List<Entry> carried() {
        if (minecraft.player == null) return List.of();
        var inventory = minecraft.player.getInventory();
        var found = new LinkedHashMap<Item, Entry>();
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) add(found, inventory, slot);
        add(found, inventory, Inventory.SLOT_OFFHAND);
        var order = new ArrayList<Entry>();
        for (var item : VicoliItems.all()) {
            var entry = found.get(item);
            if (entry != null) order.add(entry);
        }
        return List.copyOf(order);
    }

    private static void add(LinkedHashMap<Item, Entry> found, Inventory inventory, int slot) {
        var stack = inventory.getItem(slot);
        var item = VicoliItems.supply(stack);
        if (item != null) found.merge(item, new Entry(item, slot, stack.getCount()), (a, b) ->
                new Entry(item, slot == inventory.getSelectedSlot() ? slot : a.slot(), a.count() + b.count()));
    }

    private List<Entry> visible() {
        int start = page * rows;
        return entries.subList(start, Math.min(start + rows, entries.size()));
    }

    private int pages() { return Math.max(1, (entries.size() + rows - 1) / rows); }

    private void changePage(int offset) {
        int next = Math.clamp(page + offset, 0, pages() - 1);
        if (page != next) { page = next; rebuildWidgets(); }
    }

    private void select(Entry entry) {
        if (pending != null) return;
        requested = entry.item();
        pending = UUID.randomUUID();
        pendingTicks = 0;
        status = Component.empty();
        ClientPlayNetworking.send(new VicoliInventory.Select(pending, entry.slot(), BuiltInRegistries.ITEM.getKey(requested)));
        rebuildWidgets();
    }

    private void selected(VicoliInventory.Selection response) {
        if (!response.request().equals(pending)) return;
        pending = null;
        var player = minecraft.player;
        if (!response.accepted() || player == null || !player.getItemInHand(response.hand()).is(requested)) {
            status = response.accepted() ? t("vicoli.missing") : response.error();
            rebuildWidgets();
            return;
        }
        var hand = response.hand();
        int duration = player.getItemInHand(hand).getUseDuration(player);
        minecraft.gui.setScreen(null);
        minecraft.gameMode.useItem(player, hand);
        if (player.isUsingItem()) autoUse = new AutoUse(player, hand, requested, player.tickCount + duration + 10);
    }

    @Override public void tick() {
        if (pending != null && ++pendingTicks >= 100) {
            pending = null;
            status = t("vicoli.retry");
            rebuildWidgets();
        } else if (!carried().equals(entries) || coolingDown != isCoolingDown(entries)) {
            rebuildWidgets();
        }
    }

    private boolean isCoolingDown(List<Entry> supplies) {
        return minecraft.player != null && !supplies.isEmpty()
                && minecraft.player.getCooldowns().isOnCooldown(new ItemStack(supplies.getFirst().item()));
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP || event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN) {
            changePage(event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP ? -1 : 1);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        int index = 0;
        for (var entry : visible()) {
            int x = left + 10, y = top + 44 + (index++) * ROW_HEIGHT;
            var stack = new ItemStack(entry.item());
            var profile = VicoliItems.profile(stack);
            g.fill(x, y, x + panelWidth - 20, y + ROW_HEIGHT - 3, SURFACE);
            g.fill(x, y, x + 2, y + ROW_HEIGHT - 3, profile.color());
            g.item(stack, x + 8, y + 8);
            var name = t("vicoli.stack", stack.getHoverName(), entry.count());
            g.text(font, fit(font, name.getString(), panelWidth - 122), x + 30, y + 5, TEXT, false);
            g.text(font, fit(font, VicoliItems.effects(stack).getString(), panelWidth - 122), x + 30, y + 17, MUTED, false);
        }
        if (entries.isEmpty()) paragraph(g, t("vicoli.empty"), left + 12, top + 53, panelWidth - 24, 3, MUTED);
        if (!status.getString().isEmpty())
            g.text(font, fit(font, status.getString(), panelWidth - 24), left + 12, bottom - 46, ERROR, false);
        g.text(font, t("screen.pagination", page + 1, pages()), left + 70, bottom - 20, MUTED, false);
    }
}
