package dev.napuli;

import dev.napuli.mixin.SeatMarkerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Temporary server-side carrier. Clients follow a vanilla moving entity, including in first person. */
final class CityLift extends ArmorStand {
    private final Vec3 start, bottom, top, end;
    private final int enter, ride, leave;
    private final String label;
    private int elapsed;

    private CityLift(LivingEntity player, Vec3 from, Vec3 to, Vec3 exit, String label) {
        super(player.level(),player.getX(),player.getY(),player.getZ());
        this.label = label;
        start = player.position();
        bottom = from;
        top = to;
        end = exit;
        enter = Math.max(6,(int)Math.ceil(start.distanceTo(from)*9));
        ride = Math.clamp((int)Math.ceil(from.distanceTo(to)*4),16,200);
        leave = Math.max(6,(int)Math.ceil(exit.distanceTo(to)*9));
        setInvisible(true);
        setNoGravity(true);
        ((SeatMarkerAccessor)(Object)this).napuli$setMarker(true);
    }

    static boolean start(LivingEntity p, BlockPos from, BlockPos to, BlockPos exit, String label) {
        if (!(p.level() instanceof ServerLevel city)) return false;
        if (!p.isAlive() || p.isSpectator() || p.isPassenger() || p.isSleeping()
                || p instanceof ServerPlayer visitor && (Carabinieri.isJailed(visitor) || Carabinieri.restrained(visitor))
                || from.getX()!=to.getX() || from.getZ()!=to.getZ() || from.getY()==to.getY()
                || Math.abs(p.getY()-from.getY())>1.1 || from.distToCenterSqr(p.position())>4*4
                || !city.hasChunkAt(exit) || !city.getBlockState(exit.below()).isSolid()) return false;
        Vec3 a = Vec3.atBottomCenterOf(from), b = Vec3.atBottomCenterOf(to), c = Vec3.atBottomCenterOf(exit);
        if (!clear(city,p,p.position(),a) || !clear(city,p,a,b) || !clear(city,p,b,c)) return false;
        if (!city.getEntitiesOfClass(CityLift.class,new AABB(a,b).inflate(.8),lift->!lift.isRemoved()).isEmpty()) return false;
        var carrier = new CityLift(p,a,b,c,label);
        if (!city.addFreshEntity(carrier) || !p.startRiding(carrier,true,false)) {
            carrier.discard();
            return false;
        }
        city.playSound(null,from,SoundEvents.IRON_DOOR_CLOSE,SoundSource.BLOCKS,.56f,1);
        return true;
    }

    // Only the authored, clear shaft can carry riders. Do not tunnel through player construction.
    private static boolean clear(ServerLevel city, LivingEntity player, Vec3 a, Vec3 b) {
        var box = new AABB(a,b).inflate(.29,0,.29).expandTowards(0,1.8,0);
        return !city.getBlockCollisions(player,box).iterator().hasNext();
    }

    static Vec3 interpolate(Vec3 a, Vec3 b, int tick, int duration) {
        double f = Math.clamp((double)tick/duration,0,1);
        return a.lerp(b,f*f*(3-2*f));
    }

    @Override public boolean shouldBeSaved() { return false; }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) { return position(); }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel city) || !(getFirstPassenger() instanceof LivingEntity player)
                || !player.isAlive() || player.isSpectator() || player instanceof ServerPlayer visitor && Carabinieri.isJailed(visitor)) {
            discard();
            return;
        }
        elapsed++;
        var next = elapsed<=enter ? interpolate(start,bottom,elapsed,enter)
                : elapsed<=enter+ride ? interpolate(bottom,top,elapsed-enter,ride)
                : interpolate(top,end,elapsed-enter-ride,leave);
        if (!clear(city,player,position(),next)) {
            player.stopRiding();
            discard();
            return;
        }
        setPos(next);
        player.fallDistance = 0;
        if (elapsed==enter || elapsed%35==0)
            city.playSound(null,blockPosition(),SoundEvents.PISTON_EXTEND,SoundSource.BLOCKS,.14f,.72f);
        if (elapsed>=enter+ride+leave) {
            positionRider(player);
            player.stopRiding();
            city.playSound(null,blockPosition(),SoundEvents.IRON_DOOR_OPEN,SoundSource.BLOCKS,.55f,1);
            if (player instanceof ServerPlayer visitor) visitor.sendOverlayMessage(Component.literal(label));
            discard();
        }
    }
}
