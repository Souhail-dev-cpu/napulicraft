package dev.napuli;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import static dev.napuli.CityText.t;
import static dev.napuli.VicoliItems.Form.*;

/** The neighborhood pharmacy shares the clinic's simulated stock. */
final class Pharmacy {
    enum Medicine {
        TACHIPIRINA(TABLET, 6, p -> p.heal(4)),
        ASPIRINA(TABLET, 6, p -> { p.heal(2); p.removeEffect(MobEffects.WEAKNESS); }),
        MOMENT(TABLET, 9, p -> { p.heal(2); p.removeEffect(MobEffects.MINING_FATIGUE); }),
        OKI(ORAL, 9, p -> p.heal(5)),
        GAVISCON(ORAL, 6, p -> p.removeEffect(MobEffects.NAUSEA)),
        IMODIUM(TABLET, 6, p -> p.removeEffect(MobEffects.HUNGER)),
        ZIRTEC(TABLET, 9, p -> p.removeEffect(MobEffects.POISON)),
        BUSCOPAN(TABLET, 9, p -> { p.removeEffect(MobEffects.NAUSEA); p.removeEffect(MobEffects.SLOWNESS); }),
        RINAZINA(SPRAY, 6, p -> p.removeEffect(MobEffects.BLINDNESS)),
        VOLTAREN(TOPICAL, 9, p -> p.removeEffect(MobEffects.SLOWNESS));

        final VicoliItems.Form form;
        final int price;
        final Consumer<ServerPlayer> effect;
        Item item;

        Medicine(VicoliItems.Form form, int price, Consumer<ServerPlayer> effect) {
            this.form = form;
            this.price = price;
            this.effect = effect;
        }

        String id() { return name().toLowerCase(Locale.ROOT); }
        Component lore() { return t("pharmacy.effect." + id()); }
    }

    static void register() {
        for (var medicine : Medicine.values()) {
            var key = ResourceKey.create(Registries.ITEM, Napuli.id("medicine_" + medicine.id()));
            var properties = new Item.Properties().setId(key)
                    .component(DataComponents.LORE, new ItemLore(List.of(medicine.lore())));
            medicine.item = Registry.register(BuiltInRegistries.ITEM, key, new VicoliItems.TimedSupply(
                    properties, medicine.form, 120, "medicine_use") {
                @Override void apply(ServerPlayer player) { medicine.effect.accept(player); Salute.medicine(player, medicine.id()); }
            });
        }
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            var root = Commands.literal("farmacia").executes(context -> open(context.getSource().getPlayerOrException()));
            var buy = Commands.literal("compra");
            for (var medicine : Medicine.values()) {
                buy.then(Commands.literal(medicine.id()).executes(context ->
                        buy(context.getSource().getPlayerOrException(), medicine.item, medicine.price)));
            }
            buy.then(Commands.literal("siringa").executes(context ->
                    buy(context.getSource().getPlayerOrException(), VicoliItems.syringe(), 2)));
            dispatcher.register(root.then(buy));
        });
    }

    static List<Item> items() {
        var items = new ArrayList<Item>();
        for (var medicine : Medicine.values()) items.add(medicine.item);
        items.add(VicoliItems.syringe());
        return items;
    }

    private static boolean atCounter(ServerPlayer player) {
        return player.level().dimension().equals(NapoliMap.LEVEL) && !VicoliItems.blocked(player)
                && CityServices.place("doctor").distToCenterSqr(player.position()) <= 12 * 12;
    }

    private static int open(ServerPlayer player) {
        if (!atCounter(player)) return fail(player, "counter");
        var choices = new ArrayList<ActionButton>();
        for (var medicine : Medicine.values()) {
            choices.add(choice(medicine.item, medicine.price, medicine.id(), medicine.lore()));
        }
        choices.add(choice(VicoliItems.syringe(), 2, "siringa", t("vicoli.syringe_required")));
        int stock = CityOccupations.supply(player.level(), "medicine");
        var body = List.<DialogBody>of(new PlainMessage(t("pharmacy.stock", stock), 254));
        player.openDialog(Holder.direct(new MultiActionDialog(
                new CommonDialogData(t("pharmacy.title"), Optional.empty(), true, false, DialogAction.CLOSE, body, List.of()),
                choices, Optional.empty(), 2)));
        return 1;
    }

    private static ActionButton choice(Item item, int price, String id, Component tooltip) {
        var label = t("pharmacy.product", item.getDefaultInstance().getHoverName(), price);
        return new ActionButton(new CommonButtonData(label, Optional.of(tooltip), 124),
                Optional.of(new StaticAction(new ClickEvent.RunCommand("/farmacia compra " + id))));
    }

    private static int buy(ServerPlayer player, Item item, int price) {
        if (!atCounter(player)) return fail(player, "counter");
        var city = player.level();
        int stock = CityOccupations.supply(city, "medicine");
        if (stock <= 0) return fail(player, "out_of_stock");
        if (NapoliStreet.cash(player) < price) return fail(player, "cash");
        var stack = item.getDefaultInstance();
        var inventory = player.getInventory();
        if (inventory.getSlotWithRemainingSpace(stack) < 0 && inventory.getFreeSlot() < 0) return fail(player, "full");
        Component name = stack.getHoverName();
        if (!inventory.add(stack)) return fail(player, "full");
        NapoliStreet.credit(player, -price, "pharmacy");
        CityOccupations.supply(city, "medicine", stock - 1);
        player.sendSystemMessage(t("pharmacy.bought", name, price));
        return open(player);
    }

    private static int fail(ServerPlayer player, String reason) {
        player.sendSystemMessage(t("pharmacy." + reason));
        return 0;
    }

    private Pharmacy() {}
}
