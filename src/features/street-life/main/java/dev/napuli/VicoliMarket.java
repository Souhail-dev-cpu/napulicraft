package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;

public final class VicoliMarket {
    public record Product(String name, String category, int price) {}
    public static final List<Product> PRODUCTS = catalog();
    private static final AttachmentType<Integer> CREDIT = AttachmentRegistry.<Integer>builder()
            .persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("market_xmr_cents"));
    private static final AttachmentType<Long> IMPAIRED = AttachmentRegistry.<Long>builder()
            .persistent(Codec.LONG).buildAndRegister(Napuli.id("market_impaired_until"));
    private static List<Product> catalog() {
        var list = new ArrayList<Product>();
        add(list, "Stimolanti", 14, "Cocaina", "Crack", "Amfetamine", "Metamfetamine", "MDMA", "Khat");
        add(list, "Depressori", 18, "Eroina", "Morfina", "Oppio", "Fentanyl", "Metadone", "Barbiturici", "Benzodiazepine", "GHB");
        add(list, "Allucinogeni", 16, "LSD", "Mescalina", "Psilocibina", "DMT");
        add(list, "Dissociativi", 16, "Ketamina", "PCP");
        add(list, "Altre sostanze", 12, "NPS", "Cannabis");
        add(list, "Armeria", 450, "Tirapugni");
        add(list, "Armeria", 600, "Coltellino");
        add(list, "Armeria", 750, "Manganello");
        add(list, "Armeria", 1800, "Pistola");
        add(list, "Armeria", 800, "Mazza da strada");
        add(list, "Armeria", 1250, "Sciabola");
        add(list, "Armeria", 900, "Balestra");
        add(list, "Armeria", 1100, "Mazza");
        add(list, "Armeria", 2500, "Revolver");
        add(list, "Armeria", 3400, "Carabina");
        add(list, "Armeria", 950, "Spranga");
        add(list, "Armeria", 400, "Munizioni");
        add(list, "Tabacchi", 6, "Sigarette");
        add(list, "Tabacchi", 8, "Tabacco");
        return List.copyOf(list);
    }
    private static void add(List<Product> list, String category, int price, String... names) {
        for (String name : names) list.add(new Product(name, category, price));
    }
    public static String xmr(int cents) { return String.format(Locale.ROOT, "%d,%02d XMR", cents / 100, cents % 100); }
    private static Product find(String name) { return PRODUCTS.stream().filter(p -> p.name().equals(name)).findFirst().orElse(null); }

    static void action(ServerPlayer p, String action, String name) {
        if (!CityCompanion.inCity(p) || Carabinieri.isJailed(p) || Carabinieri.restrained(p)) return;
        int balance = p.getAttachedOrElse(CREDIT, 0);
        String message;
        if (action.equals("saldo")) message = "Portafoglio simulato · " + xmr(balance);
        else if (action.equals("consegna") || action.equals("ritiro")) {
            VicoliDelivery.status(p);
            return;
        } else if (action.equals("cambio")) {
            if (NapoliStreet.cash(p) < 10 || balance > Integer.MAX_VALUE - 10) message = "Cambio non disponibile";
            else {
                NapoliStreet.credit(p, -10, "market_exchange");
                p.setAttached(CREDIT, balance + 10);
                message = "Cambio eseguito · saldo " + xmr(balance + 10);
            }
        } else {
            var product = find(name);
            if (product == null || !action.equals("compra")) return;
            if (order(p, product)) VicoliDelivery.status(p);
            return;
        }
        tell(p,message);
    }
    private static void tell(ServerPlayer p, String message) { Phones.feedback(p,Component.literal(message)); }
    static boolean order(ServerPlayer p, Product product) {
        boolean tobacco = product.category().equals("Tabacchi");
        int funds = tobacco ? NapoliStreet.cash(p) : p.getAttachedOrElse(CREDIT, 0);
        if (funds < product.price()) { tell(p, "Saldo insufficiente"); return false; }
        if (p.hasAttached(PARCEL)) { tell(p, "Ritira prima il pacco precedente"); return false; }
        p.setAttached(PARCEL, product.name());
        if (tobacco) NapoliStreet.credit(p, -product.price(), "tobacco");
        else p.setAttached(CREDIT, funds - product.price());
        return true;
    }
    public static ItemStack stack(Product product) {
        var supply = VicoliItems.forProduct(product.name());
        if (supply != null) return new ItemStack(supply, product.name().equals("Sigarette") ? 20 : 1);
        Item item = switch(product.name()) {
            case "Pistola" -> Napuli.PISTOL; case "Tirapugni" -> Napuli.KNUCKLES;
            case "Coltellino" -> Napuli.KNIFE; case "Manganello" -> Napuli.BATON;
            case "Sciabola" -> Napuli.SABRE; case "Mazza da strada" -> Napuli.CLUB;
            case "Balestra" -> Items.CROSSBOW; case "Mazza" -> Items.MACE;
            case "Revolver" -> Napuli.REVOLVER; case "Carabina" -> Napuli.CARBINE;
            case "Spranga" -> Napuli.CROWBAR; case "Munizioni" -> Napuli.AMMO;
            default -> Items.PAPER;
        };
        var stack = new ItemStack(item, item == Napuli.AMMO ? 12 : 1);
        if (item != Napuli.AMMO) stack.set(DataComponents.CUSTOM_NAME, Component.literal(product.name()));
        var tag = new CompoundTag(); tag.putString("vicoli_product", product.name());
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        return stack;
    }
    private static final AttachmentType<String> PARCEL = AttachmentRegistry.<String>builder()
            .persistent(Codec.STRING).copyOnDeath().buildAndRegister(Napuli.id("market_parcel"));
    static boolean hasParcel(ServerPlayer p) { return p.hasAttached(PARCEL); }
    static boolean handOver(ServerPlayer p) {
        var product = find(p.getAttachedOrElse(PARCEL, ""));
        if (product == null) return false;
        var inventory = PlayerInventoryPlan.copy(p);
        if (!PlayerInventoryPlan.add(inventory, stack(product))) {
            Phones.feedback(p, CityText.t("phone.delivery_inventory"));
            return false;
        }
        PlayerInventoryPlan.apply(p, inventory);
        p.removeAttached(PARCEL);
        Phones.feedback(p, CityText.t("phone.delivery_received"));
        return true;
    }
    static void register() {
        VicoliEffects.register();
        VicoliItems.register();
        VicoliInventory.register();
        VicoliDelivery.register();
    }
    static void markImpaired(ServerPlayer p, int duration) {
        long until = p.level().getGameTime() + Math.max(600, duration);
        p.setAttached(IMPAIRED, Math.max(until, p.getAttachedOrElse(IMPAIRED, 0L)));
    }
    static boolean impaired(ServerPlayer p) {
        return p.getAttachedOrElse(IMPAIRED, 0L) > p.level().getGameTime();
    }
    static void clearImpairment(ServerPlayer p) {
        p.removeAttached(IMPAIRED);
    }
    static void treat(ServerPlayer p) {
        clearImpairment(p);
        PoliceInspection.cancel(p, "interrupted");
        VicoliEffects.clearVision(p);
    }
}
