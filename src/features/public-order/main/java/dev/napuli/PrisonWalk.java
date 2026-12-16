package dev.napuli;

import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

/** Collision-respecting steps for the escort, detainees and guards. Only complete routes are followed. */
final class PrisonWalk {
    private BlockPos goal, sent;
    private List<BlockPos> path = List.of();
    private int next;
    private long retry, refresh, lastAdvance;
    private Vec3 observed;

    static boolean near(Entity actor, BlockPos at) {
        var delta=Vec3.atBottomCenterOf(at).subtract(actor.position());
        return delta.horizontalDistanceSqr() < (actor instanceof ServerPlayer ? .012 : .0001) && Math.abs(delta.y) < slack(actor);
    }

    /** on a slanting street the feet are up to a block away from the level of the path */
    private static double slack(Entity actor) {
        return actor.level() instanceof ServerLevel level && LaneDriving.CITIES.contains(level.dimension()) ? 1.05 : .55;
    }

    static BlockPos floor(ServerLevel city, Entity actor) {
        var feet = actor.blockPosition();
        var slope = RealSlope.stand(city,feet);
        if (!slope.equals(feet)) return slope;
        if (city.getBlockState(feet).getBlock() instanceof StairBlock) return feet.above();
        if (!PlayerNavigator.free(city,feet)) {
            if (PlayerNavigator.free(city,feet.below())) return feet.below();
            // A half-height bed or bench can share the block containing the player's feet.
            if (PrisonCampus.inside(city) && PlayerNavigator.free(city,feet.above())) return feet.above();
        }
        return feet;
    }

    boolean step(ServerLevel city, Entity actor, BlockPos destination) {
        long now = city.getGameTime();
        if (!destination.equals(goal)) {
            goal = destination;
            path = List.of();
            retry = now;
            observed = null;
        }
        if (observed == null || observed.distanceToSqr(actor.position()) > .04) {
            observed = actor.position();
            lastAdvance = now;
        }
        if (near(actor,goal)) return true;
        boolean obstruction = false;
        for (int i=next; i<Math.min(path.size(),next+3); i++) {
            if (!PlayerNavigator.free(city,path.get(i))) { obstruction = true; break; }
        }
        if (next >= path.size() || actor.blockPosition().distSqr(path.get(next)) > 6
                || obstruction || now-lastAdvance >= 24) {
            if (!obstruction && now < retry) return false;
            if (obstruction) sent = null;
            retry = now+12;
            var route = PlayerNavigator.walking(city,floor(city,actor),goal,4096);
            path = route.reached() ? route.path() : List.of();
            next = 0;
            lastAdvance = now;
        }
        while (next < path.size() && (near(actor,path.get(next)) || passedOnStraight(actor))) next++;
        if (next >= path.size()) return false;
        var at = path.get(next);
        if (actor instanceof ServerPlayer player && ServerPlayNetworking.canSend(player,EscortStep.TYPE)) {
            // Give the client time to receive the next step before it has to brake. Stop at turns and stairs.
            if (next > 0) {
                var heading = at.subtract(path.get(next-1));
                for (int i=next+1; heading.getY()==0 && i<path.size() && i<=next+2; i++) {
                    if (!path.get(i).subtract(at).equals(heading) || !PlayerNavigator.free(city,path.get(i))) break;
                    at = path.get(i);
                }
            }
            if (!at.equals(sent) || now >= refresh) {
                ServerPlayNetworking.send(player,new EscortStep(at));
                sent = at;
                refresh = now+5;
            }
        } else {
            var move = EscortStep.pace(actor.position(),at,actor instanceof ServerPlayer ? .215 : .235);
            if (actor instanceof NapoliResident npc) {
                float yaw = move.horizontalDistanceSqr()<.0001 ? npc.getYRot() : (float)Math.toDegrees(Math.atan2(-move.x,move.z));
                npc.setYRot(yaw);
                npc.setYBodyRot(yaw);
                npc.setYHeadRot(yaw);
            }
            actor.move(MoverType.SELF,move.add(0,-.24,0));
            actor.setDeltaMovement(Vec3.ZERO);
        }
        return near(actor,goal);
    }

    private boolean passedOnStraight(Entity actor) {
        if (next+1>=path.size()) return false;
        var at=path.get(next);
        var heading=path.get(next+1).subtract(at);
        if (next>0 && !at.subtract(path.get(next-1)).equals(heading)) return false;
        var offset=actor.position().subtract(Vec3.atBottomCenterOf(at));
        if (Math.abs(offset.y)>slack(actor)) return false;
        return heading.getX()!=0 ? offset.x*heading.getX()>0 && Math.abs(offset.z)<.08
                : offset.z*heading.getZ()>0 && Math.abs(offset.x)<.08;
    }

    BlockPos lead() { return next < path.size() ? path.get(Math.min(next+1,path.size()-1)) : goal; }
}
