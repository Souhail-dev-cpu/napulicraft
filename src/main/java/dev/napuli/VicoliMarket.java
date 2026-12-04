package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.item.ItemEntity;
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
        else if (action.equals("consegna")) {
            boolean next=!p.getAttachedOrElse(CONTACT,false);
            p.setAttached(CONTACT,next); message=next?"Consegna tramite contatto":"Consegna aerea";
        } else if (action.equals("ritiro")) {
            if (p.hasAttached(PARCEL)) contact(p); else tell(p,"Nessun pacco da ritirare");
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
            boolean tobacco = product.category().equals("Tabacchi");
            if ((tobacco ? NapoliStreet.cash(p) : balance) < product.price()) message = "Saldo insufficiente";
            else {
                var stack = stack(product);
                if (tobacco) {
                    var inventory = new ArrayList<ItemStack>();
                    for (int i=0;i<36;i++) inventory.add(p.getInventory().getItem(i).copy());
                    if (!PlayerInventoryPlan.add(inventory,stack)) { tell(p,"Inventario pieno"); return; }
                    for (int i=0;i<36;i++) p.getInventory().setItem(i,inventory.get(i));
                    NapoliStreet.credit(p, -product.price(), "tobacco");
                    message = "Acquisto completato";
                } else {
                    if (p.getAttachedOrElse(CONTACT,false)) {
                        if (p.hasAttached(PARCEL)) { tell(p,"Ritira prima il pacco precedente"); return; }
                        p.setAttached(PARCEL,product.name()); p.setAttached(CREDIT,balance-product.price());
                        contact(p); return;
                    }
                    var pos = p.blockPosition();
                    if (!p.level().canSeeSky(pos.above()) || !NapoliResidentHomes.walkable(p.level(), pos)) {
                        tell(p,"Per la consegna raggiungi uno spazio aperto e asciutto"); return;
                    }
                    var drop = new ItemEntity(p.level(), p.getX(), p.getY()+4, p.getZ(), stack);
                    drop.setTarget(p.getUUID()); drop.setDeltaMovement(0,0,0);
                    if (!p.level().addFreshEntity(drop)) return;
                    p.setAttached(CREDIT, balance - product.price());
                    message = "Pacco in arrivo · saldo " + xmr(balance - product.price());
                }
            }
        }
        tell(p,message);
    }
    private static void tell(ServerPlayer p, String message) { Phones.feedback(p,Component.literal(message)); }
    private static ItemStack stack(Product product) {
        Item item = switch(product.name()) {
            case "Pistola" -> Napuli.PISTOL; case "Tirapugni" -> Napuli.KNUCKLES;
            case "Coltellino" -> Napuli.KNIFE; case "Manganello" -> Napuli.BATON;
            case "Sciabola" -> Napuli.SABRE; case "Mazza da strada" -> Napuli.CLUB;
            case "Balestra" -> Items.CROSSBOW; case "Mazza" -> Items.MACE;
            default -> Items.PAPER;
        };
        var stack = new ItemStack(item, product.name().equals("Sigarette") ? 20 : 1);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(product.name()));
        var tag = new CompoundTag(); tag.putString("vicoli_product", product.name());
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        return stack;
    }
    private static final AttachmentType<String> PARCEL = AttachmentRegistry.<String>builder()
            .persistent(Codec.STRING).copyOnDeath().buildAndRegister(Napuli.id("market_parcel"));
    private static final AttachmentType<Boolean> CONTACT = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).copyOnDeath().buildAndRegister(Napuli.id("market_contact_delivery"));
    private static java.util.UUID contactId(ServerPlayer p) {
        return java.util.UUID.nameUUIDFromBytes(("napuli_market/"+p.getUUID()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    private static void contact(ServerPlayer p) {
        var id=contactId(p);
        if (p.level().getEntity(id) instanceof NapoliResident n) {
            tell(p,"Il tuo contatto aspetta a "+n.blockPosition().toShortString()); return;
        }
        var at=PhoneServices.streetStop(p.level(),p.blockPosition());
        if (at==null) { tell(p,"Raggiungi una strada e premi Cerca contatto"); return; }
        var npc=NapoliResident.create(p.level(),NapoliResident.Role.PASSERBY,at,0);
        var purchase=find(p.getAttachedOrElse(PARCEL,""));
        boolean collector=(id.getLeastSignificantBits() & 1)==0;
        npc.setUUID(id); npc.addTag("napuli_market_contact");
        npc.setCustomName(Component.literal(collector ? "Totonno · recupera pacchi" : purchase!=null && !purchase.category().equals("Armeria") ? "Spacciatore del vicolo" : "Corriere del vicolo")); npc.setCustomNameVisible(true); npc.setNoAi(true);
        if (p.level().addFreshEntity(npc)) tell(p,"Ritira dal contatto a "+at.toShortString());
    }
    static void register() {
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player,world,hand,entity,hit)->{
            if (!entity.entityTags().contains("napuli_market_contact")) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p && entity.getUUID().equals(contactId(p)) && entity.distanceToSqr(p)<25) {
                var product=find(p.getAttachedOrElse(PARCEL,""));
                if (product!=null && p.getInventory().add(stack(product))) {
                    p.removeAttached(PARCEL); entity.discard(); tell(p,"Pacco ritirato");
                } else tell(p,"Verifica ordine e spazio in inventario");
            }
            return InteractionResult.SUCCESS;
        });
        UseItemCallback.EVENT.register((player,level,hand)->{
            var stack = player.getItemInHand(hand);
            if (!stack.is(Items.PAPER)) return InteractionResult.PASS;
            var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            var product = find(tag.getStringOr("vicoli_product",""));
            if (product == null) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p && !p.isSpectator()) {
                boolean prepare = product.name().equals("Tabacco") || product.name().equals("Cannabis");
                if (prepare && !tag.getBooleanOr("vicoli_ready",false)) {
                    var one = stack.copyWithCount(1); tag.putBoolean("vicoli_ready",true);
                    one.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
                    one.set(DataComponents.CUSTOM_NAME,Component.literal(product.name()+" · rollato"));
                    if (stack.getCount()==1) p.setItemInHand(hand,one);
                    else if (p.getInventory().add(one)) stack.shrink(1);
                    else { tell(p,"Libera uno spazio per prepararlo"); return InteractionResult.SUCCESS; }
                    p.swing(hand,net.minecraft.world.item.component.SwingAnimation.DEFAULT,true);
                } else {
                    stack.shrink(1);
                    if (!product.category().equals("Tabacchi")) {
                        p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 240));
                        var effect = switch(product.category()) {
                            case "Stimolanti" -> MobEffects.SPEED;
                            case "Allucinogeni", "Dissociativi" -> MobEffects.DARKNESS;
                            default -> MobEffects.SLOWNESS;
                        };
                        p.addEffect(new MobEffectInstance(effect,300));
                        p.setAttached(IMPAIRED,level.getGameTime()+600);
                    }
                    p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,p.getX(),p.getEyeY(),p.getZ(),3,.1,.1,.1,.01);
                }
            }
            return InteractionResult.SUCCESS;
        });
    }
    private static final AttachmentType<Long> TEST_STARTED=AttachmentRegistry.create(Napuli.id("market_police_test"));
    static void treat(ServerPlayer p) { p.removeAttached(IMPAIRED); p.removeAttached(TEST_STARTED); }
    static void inspect(ServerPlayer p) {
        if (p.getAttachedOrElse(IMPAIRED,0L) <= p.level().getGameTime() || Carabinieri.isWanted(p)) return;
        var officer = Carabinieri.carabinieri(p.level(),p.blockPosition(),5).stream().filter(n->n.hasLineOfSight(p)).findFirst();
        if (officer.isEmpty()) { p.removeAttached(TEST_STARTED); return; }
        long now=p.level().getGameTime();
        Long started=p.getAttached(TEST_STARTED);
        if (started==null) {
            p.setAttached(TEST_STARTED,now);
            p.sendSystemMessage(Component.literal("Carabinieri: fermati per un controllo."));
            return;
        }
        if (now-started<60) return;
        p.removeAttached(TEST_STARTED);
        p.removeAttached(IMPAIRED);
        p.sendSystemMessage(Component.literal("Controllo dei Carabinieri · test di gioco positivo"));
        Carabinieri.denounce(p,Carabinieri.Crime.CONTRABAND,p.blockPosition());
    }
}
