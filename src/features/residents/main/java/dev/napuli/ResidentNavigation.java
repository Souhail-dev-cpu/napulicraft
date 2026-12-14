package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

/** Ground paths with real vertical ladder edges; residents still need an actual climbable block. */
final class ResidentNavigation extends GroundPathNavigation {
    private BlockPos requested;
    private long nextPlan;
    private Vec3 checkpoint;
    private int stalled;
    ResidentNavigation(Mob mob, Level level) { super(mob, level); setMaxVisitedNodesMultiplier(1.5f); }

    /** A distant destination is approached one loaded street at a time, regardless of the resident's role. */
    static BlockPos streetGoal(ServerLevel city,NapoliResident npc,BlockPos goal) {
        var street = CityRoutes.streets(npc.blockPosition(),goal,null);
        if (street.size()<2) return null;
        var first = street.getFirst();
        var next = street.get(1);
        var edge = Vec3.atLowerCornerOf(next.subtract(first)).multiply(1,0,1).normalize();
        var offset = npc.position().subtract(Vec3.atBottomCenterOf(first));
        boolean onStreet = offset.horizontalDistanceSqr()<36
                || offset.dot(edge)>0 && Math.abs(RoadTraffic.cross(edge,offset))<5;
        var at = onStreet ? next : first;
        if (at.distSqr(npc.blockPosition())>44*44) {
            var along=Vec3.atBottomCenterOf(at).subtract(npc.position()).normalize();
            var point=npc.position().add(along.scale(20));
            at=BlockPos.containing(point);
        }
        if (!city.hasChunkAt(at)) return null;
        var path = npc.getNavigation().createPath(at,0);
        if (path!=null && path.canReach()) return at;
        // A blocked intersection can still be passed on either sidewalk.
        var side = Direction.getApproximateNearest(edge).getClockWise();
        for (int distance : new int[]{3,-3}) {
            var option = at.relative(side,distance);
            if (!city.hasChunkAt(option) || CityLivingHomes.at(option)!=null || CityProperty.home(city,option)) continue;
            path = npc.getNavigation().createPath(option,0);
            if (path!=null && path.canReach()) return option;
        }
        return null;
    }

    private BlockPos local(BlockPos goal) {
        if (level instanceof ServerLevel city && mob instanceof NapoliResident npc
                && city.dimension()==NapoliMap.LEVEL && goal.distSqr(mob.blockPosition())>40*40)
            return CityRoutines.localGoal(city,npc,goal);
        return goal;
    }

    @Override public boolean moveTo(double x,double y,double z,double speed) {
        var goal=BlockPos.containing(x,y,z);
        var at=local(goal);
        return at.equals(goal) ? super.moveTo(x,y,z,speed) : super.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,speed);
    }

    @Override public boolean moveTo(net.minecraft.world.entity.Entity entity,double speed) {
        if (mob.distanceToSqr(entity)>40*40) return moveTo(entity.getX(),entity.getY(),entity.getZ(),speed);
        return super.moveTo(entity,speed);
    }

    /** Keep useful partial paths and try a lateral detour when the direct route is blocked. */
    void moveSmart(BlockPos target, double speed) {
        target=local(target);
        long now = level.getGameTime();
        boolean same=target.equals(requested);
        if(same&&now<nextPlan){
            if(!isDone())setSpeedModifier(speed);
            return;
        }
        if(!same)stalled=0;
        else if (checkpoint != null && checkpoint.distanceToSqr(mob.position()) < .09) stalled++;
        else stalled = 0;
        checkpoint = mob.position();
        requested = target.immutable();
        nextPlan = now + 20;
        if(same&&stalled==0&&!isDone()&&target.equals(getPath().getTarget())){
            setSpeedModifier(speed);
            return;
        }
        var direct = createPath(target, 0);
        if (stalled < 3 && direct != null && (direct.canReach() || direct.getNodeCount() > 1
                && direct.getEndNode().asBlockPos().distToCenterSqr(mob.position()) > 2)) {
            moveTo(direct, speed);
            return;
        }
        double angle = Math.atan2(target.getZ() - mob.getZ(), target.getX() - mob.getX());
        int side = (mob.getUUID().hashCode() & 1) == 0 ? 1 : -1;
        for (int turn : new int[] {side, -side, 2 * side, -2 * side, 3 * side, -3 * side}) {
            double heading = angle + turn * Math.PI / 4;
            var candidate = mob.blockPosition().offset((int)Math.round(Math.cos(heading) * 5), 0,
                    (int)Math.round(Math.sin(heading) * 5));
            if (!level.hasChunkAt(candidate)) continue;
            var detour = createPath(candidate, 1);
            if (detour != null && detour.canReach() && detour.getNodeCount() > 1) {
                moveTo(detour, speed); stalled = 0; nextPlan = now + 40; return;
            }
        }
        // Spread failed searches over time. A sealed room must not trigger six paths every second forever.
        nextPlan=now+Math.min(160,40+stalled*20)+Math.floorMod(mob.getUUID().hashCode(),13);
        stop();
    }

    @Override protected PathFinder createPathFinder(int maxNodes) {
        nodeEvaluator = new LadderEvaluator();
        nodeEvaluator.setCanPassDoors(true);
        nodeEvaluator.setCanOpenDoors(true);
        nodeEvaluator.setCanFloat(true);
        return new PathFinder(nodeEvaluator, maxNodes);
    }

    @Override protected boolean canUpdatePath() {
        return mob.onClimbable() || level.getBlockState(mob.blockPosition().below()).is(BlockTags.CLIMBABLE) || super.canUpdatePath();
    }

    @Override public void tick() {
        if (path != null && !path.isDone() && !mob.isPassenger() && canUpdatePath() && blockedAhead()) {
            // createPath caches a path to the same target. Invalidate it before
            // asking Minecraft to find a way around a newly placed obstacle.
            var destination = path.getTarget();
            stop();
            nextPlan = 0;
            moveSmart(destination,speedModifier);
        }
        super.tick();
        if (path == null || path.isDone() || !mob.onClimbable()) return;
        // A wooden hatch at a ladder exit is a passage, rather than a reason to abandon the route.
        for (int dy = 0; dy <= 2; dy++) {
            var pos = mob.blockPosition().above(dy);
            var state = level.getBlockState(pos);
            if (state.is(BlockTags.WOODEN_TRAPDOORS) && !state.getValue(BlockStateProperties.OPEN))
                level.setBlock(pos, state.setValue(BlockStateProperties.OPEN, true), 3);
        }
    }

    private boolean blockedAhead() {
        int next = path.getNextNodeIndex();
        for (int i=next; i<Math.min(next+4,path.getNodeCount()); i++) {
            var at = path.getNodePos(i);
            if (!level.hasChunkAt(at)) break;
            for (int y=0;y<2;y++) {
                var p = at.above(y);
                var state = level.getBlockState(p);
                if (state.isCollisionShapeFullBlock(level,p) || state.is(BlockTags.FENCES)
                        || state.is(BlockTags.WALLS) || state.is(BlockTags.FIRE)
                        || state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) return true;
            }
        }
        return false;
    }

    @Override public boolean canCutCorner(PathType type) {
        if (mob.onClimbable() || level.getBlockState(mob.blockPosition().below()).is(BlockTags.CLIMBABLE)) return false;
        return super.canCutCorner(type);
    }

    private record ClimbMotion(Vec3 motion, boolean centerOnLadder) {}
    private ClimbMotion climbingMotion() {
        if (path == null || path.isDone()) return null;
        var feet = mob.blockPosition();
        var ladder = level.getBlockState(feet).is(BlockTags.CLIMBABLE) ? feet
                : level.getBlockState(feet.below()).is(BlockTags.CLIMBABLE) ? feet.below() : null;
        if (ladder == null) return null;
        var next = path.getNextEntityPos(mob);
        double vertical = next.y - mob.getY();
        boolean leavingColumn = Math.abs(next.x-ladder.getX()-.5) > .3 || Math.abs(next.z-ladder.getZ()-.5) > .3;
        if (leavingColumn && vertical >= -.5) {
            var previous = mob.getDeltaMovement();
            // Keep the feet above the landing while stepping off. Faster walkers otherwise
            // alternate between the last ladder node and the edge, losing all sideways momentum.
            return new ClimbMotion(new Vec3(Math.clamp((next.x-mob.getX())*.25,-.14,.14),
                    vertical>-.08?Math.max(previous.y,.22):previous.y,Math.clamp((next.z-mob.getZ())*.25,-.14,.14)),false);
        }
        if (Math.abs(vertical) <= .15) return null;
        // Ordinary walking momentum must not carry an airborne resident off the ladder column.
        return new ClimbMotion(new Vec3(Math.clamp((ladder.getX()+.5-mob.getX())*.4,-.12,.12),
                vertical > 0 ? .22 : -.15, Math.clamp((ladder.getZ()+.5-mob.getZ())*.4,-.12,.12)),true);
    }

    static final class LadderMoveControl extends MoveControl {
        LadderMoveControl(Mob mob) { super(mob); }
        @Override public void tick() {
            if (mob.getNavigation() instanceof ResidentNavigation navigation) {
                var command = navigation.climbingMotion();
                if (command != null) {
                    if (command.centerOnLadder()) { mob.setSpeed(0); mob.setZza(0); mob.setXxa(0); }
                    else super.tick();
                    mob.setDeltaMovement(command.motion()); return;
                }
            }
            super.tick();
        }
    }

    private static final class LadderEvaluator extends WalkNodeEvaluator {
        private boolean ladder(BlockPos pos) { return currentContext.getBlockState(pos).is(BlockTags.CLIMBABLE); }
        private boolean clear(BlockPos pos) {
            var state = currentContext.getBlockState(pos);
            if (state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) || state.is(BlockTags.FIRE)) return false;
            return state.is(BlockTags.CLIMBABLE) || state.is(BlockTags.WOODEN_TRAPDOORS)
                    || state.getCollisionShape(currentContext.level(), pos).isEmpty();
        }
        private boolean room(BlockPos pos) { return clear(pos) && clear(pos.above()); }
        private Node climbingNode(BlockPos pos) {
            var node = getNode(pos);
            node.type = PathType.WALKABLE;
            node.costMalus = Math.max(0, node.costMalus);
            return node;
        }
        @Override public Node getStart() {
            var pos = mob.blockPosition();
            return ladder(pos) && room(pos) ? climbingNode(pos) : super.getStart();
        }
        @Override public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, Mob mob) {
            var pos = new BlockPos(x, y, z);
            if ((ladder(pos) || ladder(pos.below())) && room(pos)) return PathType.WALKABLE;
            return super.getPathTypeOfMob(context, x, y, z, mob);
        }
        @Override public int getNeighbors(Node[] neighbors, Node node) {
            int count = super.getNeighbors(neighbors, node);
            var pos = node.asBlockPos();
            if ((ladder(pos) || ladder(pos.above())) && room(pos.above())) count = add(neighbors, count, pos.above());
            if ((ladder(pos) || ladder(pos.below())) && room(pos.below())) count = add(neighbors, count, pos.below());
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                var side = pos.relative(direction);
                if ((ladder(side) || ladder(side.below())) && room(side)) count = add(neighbors, count, side);
            }
            return count;
        }
        private int add(Node[] neighbors, int count, BlockPos pos) {
            if (count >= neighbors.length) return count;
            Node candidate = climbingNode(pos);
            if (candidate.closed) return count;
            for (int i = 0; i < count; i++) if (neighbors[i] == candidate) return count;
            neighbors[count] = candidate;
            return count + 1;
        }
    }
}
