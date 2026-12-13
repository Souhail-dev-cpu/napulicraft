package dev.napuli;

import dev.napuli.CityGestures.Gesture;
import dev.napuli.NapoliResident.Role;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import java.util.Set;

/** Optional, isolated runNpcLifeTest recording. The server directs two actors, the client only captures frames. */
final class MotionPreview {
    static final boolean ENABLED = Boolean.getBoolean("napuli.motionPreview");
    private static volatile int frame = -1;
    private static int written = -1;
    private static NapoliResident visitor, cook;

    static boolean direct(ServerPlayer p, int tick) {
        var city = p.level();
        if (tick==1) {
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(city,-24.4,64,26.5,Set.of(),90,9,true);
            city.getServer().getCommands().performPrefixedCommand(city.getServer().createCommandSourceStack(),"time set 2000");
        }
        if (tick==36) {
            visitor = actor(p,Role.CIVIC_WOMAN,21);
            visitor.setRosterLook(41);
            visitor.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Napuli.PIZZA));
            cook = actor(p,Role.PIZZAIOLO,27);
        }
        if (tick<75) return false;
        int n = tick-75;
        if (n>=210) {
            frame = -1;
            visitor.discard();
            cook.discard();
            p.setGameMode(GameType.CREATIVE);
            return true;
        }
        if (n<42) visitor.move(MoverType.SELF,new Vec3(0,0,.112*Math.min(1,Math.min((n+1)/6.,(42-n)/6.))));
        if (n>=164) visitor.move(MoverType.SELF,new Vec3(0,0,-.116*Math.min(1,(n-163)/7.)));
        float toward = ease(n,32,49), away = ease(n,148,165);
        face(visitor,-51*toward-129*away,-28*toward-152*away);
        face(cook, -123-13*ease(n,45,63),-149+12*ease(n,35,60));
        visitor.animate(n<38 ? Gesture.NONE : n<63 ? Gesture.CARRY : n<80 ? Gesture.EXAMINE :
                n<110 ? Gesture.EAT : n<136 ? Gesture.HAPPY : n<157 ? Gesture.WAVE : Gesture.NONE,2);
        cook.animate(n<26 ? Gesture.NONE : n<59 ? Gesture.WAVE : n<99 ? Gesture.TEACH :
                n<139 ? Gesture.NONE : n<170 ? Gesture.WAVE : Gesture.NONE,2);
        if (n==95) {
            city.sendParticles(new net.minecraft.core.particles.ItemParticleOption(
                    net.minecraft.core.particles.ParticleTypes.ITEM,Napuli.PIZZA),
                    visitor.getX()+.2,visitor.getEyeY()-.22,visitor.getZ()+.25,8,.07,.08,.07,.025);
            visitor.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
        }
        frame = n;
        return false;
    }

    private static NapoliResident actor(ServerPlayer p, Role role, int z) {
        var actor = NapoliResident.create(p.level(),role,new BlockPos(-28,64,z),0);
        actor.setNoAi(true);
        actor.setCustomName(null);
        p.level().addFreshEntity(actor);
        return actor;
    }

    private static float ease(int tick,int from,int to) {
        float t=Math.clamp((float)(tick-from)/(to-from),0,1);
        return t*t*(3-2*t);
    }

    private static void face(NapoliResident actor,float body,float head) {
        actor.setYRot(body);
        actor.setYBodyRot(body);
        actor.setYHeadRot(head);
    }

    static void capture(Minecraft mc) {
        if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
        int n = frame;
        if (n<=written) return;
        written = n;
        Screenshot.grab(mc.gameDirectory,"motion-"+n+".png",mc.gameRenderer.mainRenderTarget(),1,message->{});
    }

    private MotionPreview() {}
}
