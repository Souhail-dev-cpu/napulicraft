package dev.napuli;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** When a first or an offscreen arrival needs an entity, introduce it outside the player's view. */
final class ResidentArrival {
    /** One count per viewer for a single pass of new arrivals, including overlapping neighbourhoods. */
    static final class Limits {
        private static final int RANGE_SQUARED = 96 * 96;
        private final List<ServerPlayer> viewers;
        private final int[] nearby;
        private int remaining;

        Limits(ServerLevel city) {
            viewers = city.players().stream().filter(p -> p.isAlive() && !p.isSpectator()).toList();
            nearby = new int[viewers.size()];
            if (viewers.isEmpty()) return;
            remaining = CityLifeConfig.settings.visibleResidentsMaximum;
            for (var npc : CityEntities.residents(city)) {
                if (VirtualPopulation.managed(npc) || NapoliCivicLife.profile(city, npc.getUUID()) != null) {
                    count(npc);
                }
            }
        }

        List<ServerPlayer> viewers() { return viewers; }
        int remaining() { return Math.max(0, remaining); }

        boolean hasSpace() {
            if (remaining <= 0) return false;
            for (int count : nearby) if (count < CityLifeConfig.settings.visibleResidentsPerPlayer) return true;
            return false;
        }

        void count(NapoliResident npc) {
            remaining--;
            for (int i = 0; i < viewers.size(); i++) {
                if (viewers.get(i).distanceToSqr(npc) < RANGE_SQUARED) nearby[i]++;
            }
        }

        boolean allows(BlockPos at, int radius) {
            if (remaining <= 0) return false;
            boolean inRange = false;
            for (int i = 0; i < viewers.size(); i++) {
                var viewer = viewers.get(i);
                if (nearby[i] >= CityLifeConfig.settings.visibleResidentsPerPlayer
                        && viewer.distanceToSqr(at.getX() + .5, at.getY(), at.getZ() + .5) < RANGE_SQUARED) return false;
                if (at.distToCenterSqr(viewer.position()) < radius * radius) inRange = true;
            }
            return inRange;
        }
    }

    static boolean unobserved(ServerLevel city, BlockPos pos) { return unobserved(city,pos,12); }
    static boolean unobserved(ServerLevel city, BlockPos pos, int space) {
        var target = Vec3.atBottomCenterOf(pos).add(0, 1, 0);
        for (var player : city.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            var eye = player.getEyePosition();
            var offset = target.subtract(eye);
            double distance = offset.lengthSqr();
            if (distance < space*space) return false;
            if (distance > 72*72 || player.getLookAngle().dot(offset.normalize()) < .35) continue;
            if (city.clip(new ClipContext(eye, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                    .getType() == HitResult.Type.MISS) return false;
        }
        return true;
    }

    private ResidentArrival() {}
}
