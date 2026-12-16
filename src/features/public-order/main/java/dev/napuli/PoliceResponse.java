package dev.napuli;

import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;

/** One encounter per wanted player. NPC props are cosmetic and never run player item actions. */
public final class PoliceResponse {
    private static final int LOW_HEALTH=6, STUN_TICKS=60;
    private static final AttachmentType<Long> STUN=AttachmentRegistry.create(Napuli.id("police_stun"));
    private static final AttachmentType<Costume> COSTUME=AttachmentRegistry.create(Napuli.id("police_costume"));
    private static final AttributeModifier PAUSE=new AttributeModifier(Napuli.id("police_stun"),-1,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private enum Look { STANDARD, SHIELD, ALERT, STUN }
    private record Costume(ItemStack main,ItemStack other) {}
    private record Reply(UUID speaker,String key,long at) {}

    private long shotAt=-1, officerHitAt=-1, alertUntil, nextBeat, nextStun, nextConversation;
    private String scene="";
    private Reply reply;
    private boolean ambulanceRequested;

    boolean needsAmbulance() { return ambulanceRequested; }
    static boolean critical(ServerPlayer p) { return p.getHealth()<=LOW_HEALTH && !p.isCreative() && !p.isSpectator(); }

    static void initialize() {
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((p,world,hand)->
                p instanceof ServerPlayer player && stunned(player)
                        ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((p,world,hand,hit)->
                p instanceof ServerPlayer player && stunned(player)
                        ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((p,world,hand,target,hit)->
                p instanceof ServerPlayer player && stunned(player)
                        ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->
                clearStun(handler.getPlayer()));
    }

    // The existing shooting offence and the damage callback may arrive in either order in the same game tick.
    void officerHit(long now,boolean projectile) {
        officerHitAt=now;
        if (projectile || shotAt==now) alert(now);
    }

    void shooting(long now) {
        shotAt=now;
        if (officerHitAt==now) alert(now);
    }

    private void alert(long now) {
        if (now>=alertUntil) nextBeat=now+14;
        alertUntil=now+160;
    }

    static boolean stunned(ServerPlayer p) { return p.hasAttached(STUN); }

    static boolean readyForCustody(ServerPlayer p,long now) {
        Long until=p.getAttached(STUN);
        return until==null || now>=until-STUN_TICKS+12;
    }

    static void updateStun(ServerPlayer p,long now) {
        Long until=p.getAttached(STUN);
        if (until==null) return;
        if (now>=until || !p.isAlive() || p.isSpectator() || p.isCreative()
                || !Carabinieri.isWanted(p) || p.level().dimension()!=NapoliMap.LEVEL) {
            clearStun(p);
            return;
        }
        p.setSprinting(false);
        var motion=p.getDeltaMovement();
        p.setDeltaMovement(0,motion.y,0);
        if (now%6==0) CityEffects.particles(p.level(),ParticleTypes.ELECTRIC_SPARK,
                p.getX(),p.getY()+1,p.getZ(),5,.3,.45,.3,.05);
    }

    static void clearStun(ServerPlayer p) {
        if (p.removeAttached(STUN)==null) return;
        p.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(PAUSE.id());
        p.getAttribute(Attributes.JUMP_STRENGTH).removeModifier(PAUSE.id());
    }

    private void stun(ServerPlayer p,NapoliResident speaker,long now) {
        nextStun=now+140;
        p.setAttached(STUN,now+STUN_TICKS);
        p.stopUsingItem();
        if (p.isPassenger()) p.stopRiding();
        p.setSprinting(false);
        p.getAttribute(Attributes.MOVEMENT_SPEED).addOrUpdateTransientModifier(PAUSE);
        p.getAttribute(Attributes.JUMP_STRENGTH).addOrUpdateTransientModifier(PAUSE);
        speaker.swing(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT);
        p.sendSystemMessage(Component.translatable("napuli.cc.response.stunned"));
        CityEffects.sound(p.level(),null,p.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.HOSTILE,1,1.8f);
        CityEffects.particles(p.level(),ParticleTypes.ELECTRIC_SPARK,p.getX(),p.getY()+1,p.getZ(),18,.4,.6,.4,.05);
    }

    void tick(ServerPlayer p,List<NapoliResident> team,long now,int gravity) {
        if (team.isEmpty() || !p.isAlive() || p.isSpectator()) return;
        var actors=team.stream().filter(n->n.isAlive() && !n.isPassenger() && !PoliceTactics.breaching(n)
                && n.distanceToSqr(p)<=NpcSpeech.RANGE*NpcSpeech.RANGE && PoliceSearch.sees(n,p)).toList();
        if (actors.isEmpty()) {
            for (var n:team) if (!PoliceTactics.breaching(n)) restore(n);
            reply=null;
            return;
        }
        var lead=actors.getFirst();
        boolean critical=gravity>=2 && (critical(p) || ambulanceRequested);
        if (critical && !ambulanceRequested) {
            ambulanceRequested=true;
            lead.animate(CityGestures.Gesture.PHONE_CALL,40);
        }
        boolean paused=stunned(p);
        if (critical || paused) alertUntil=0;
        boolean alert=now<alertUntil;
        for (var n:team) {
            if (PoliceTactics.breaching(n)) continue;
            int index=actors.indexOf(n);
            Look look=index<0 ? Look.STANDARD : index==1 ? Look.SHIELD
                    : index==0 && (critical || paused) ? Look.STUN
                    : index==0 && alert ? Look.ALERT
                    : index==2 && gravity>=2 ? Look.STUN : Look.STANDARD;
            dress(n,look);
        }
        if (critical && !paused && !p.isCreative() && now>=nextStun && lead.distanceToSqr(p)<=100) {
            stun(p,lead,now);
            paused=true;
        }
        String action=critical ? "injured" : paused ? "stop" : alert ? "hit" :
                p.isPassenger() ? "vehicle" : p.isSprinting() ? "run" : p.isShiftKeyDown() ? "calm" : "call";
        converse(p,actors,now,action);
        if (alert && !p.isCreative() && now>=nextBeat) {
            nextBeat=now+45;
            // A single, non-lethal game event shared by the whole team. No projectile or collateral damage.
            lead.swing(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT);
            CityEffects.sound(p.level(),null,lead.blockPosition(),SoundEvents.FIREWORK_ROCKET_BLAST,SoundSource.HOSTILE,.75f,1.5f);
            CityEffects.particles(p.level(),ParticleTypes.POOF,lead.getX(),lead.getY()+1.3,lead.getZ(),4,.2,.1,.2,.04);
            float points=Math.min(4,p.getHealth()-LOW_HEALTH);
            if (points>0) p.hurtServer(p.level(),p.damageSources().generic(),points);
        }
    }

    private void converse(ServerPlayer player,List<NapoliResident> actors,long now,String action) {
        if (!scene.equals(action) && (now>=nextConversation || action.equals("hit") || action.equals("injured") || action.equals("stop"))) {
            scene=action;
            nextConversation=now+70;
            String key="napuli.cc.response."+action;
            NpcSpeech.reply(player,actors.getFirst(),Component.translatable(key));
            reply=actors.size()>1 ? new Reply(actors.get(1).getUUID(),key+".reply",now+(action.equals("stop") ? 8 : 20)) : null;
        }
        if (reply!=null && now>=reply.at) {
            for (var n:actors) if (n.getUUID().equals(reply.speaker)) {
                NpcSpeech.reply(player,n,Component.translatable(reply.key));
                break;
            }
            reply=null;
        }
    }

    static void shield(NapoliResident npc) {
        npc.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.SHIELD));
        npc.setDropChance(EquipmentSlot.OFFHAND,0);
    }

    private static void dress(NapoliResident npc,Look look) {
        if (look==Look.STANDARD) { restore(npc); return; }
        npc.getAttachedOrCreate(COSTUME,()->new Costume(npc.getMainHandItem().copy(),npc.getOffhandItem().copy()));
        if (look==Look.SHIELD) {
            if (!npc.getOffhandItem().is(Items.SHIELD)) shield(npc);
            if (!npc.getMainHandItem().is(Napuli.BATON)) npc.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Napuli.BATON));
            return;
        }
        if (!npc.getOffhandItem().isEmpty()) npc.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
        var model=Napuli.id(look==Look.ALERT ? "pistola" : "police_stun");
        if (model.equals(npc.getMainHandItem().get(DataComponents.ITEM_MODEL))) return;
        var prop=new ItemStack(Items.STICK);
        prop.set(DataComponents.ITEM_MODEL,model);
        prop.set(DataComponents.CUSTOM_NAME,Component.translatable(look==Look.ALERT ? "item.napuli.pistola" : "napuli.cc.response.taser"));
        npc.setItemSlot(EquipmentSlot.MAINHAND,prop);
    }

    public static boolean prop(ItemStack stack) {
        var model=stack.get(DataComponents.ITEM_MODEL);
        return stack.is(Items.STICK) && (Napuli.id("pistola").equals(model) || Napuli.id("police_stun").equals(model));
    }

    static void restore(NapoliResident npc) {
        var saved=npc.removeAttached(COSTUME);
        if (saved!=null) {
            npc.setItemSlot(EquipmentSlot.MAINHAND,saved.main);
            npc.setItemSlot(EquipmentSlot.OFFHAND,saved.other);
        } else if (prop(npc.getMainHandItem())) {
            npc.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Napuli.BATON));
        }
    }
}
