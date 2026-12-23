package dev.napuli;

import java.util.*;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import static dev.napuli.CityText.t;

/** Bounded loaded-world pedestrian search over street waypoints. Never loads, edits or teleports. */
final class PlayerNavigator {
    record Search(List<BlockPos> path,boolean reached) {}
    record Instruction(Component text,BlockPos target) {}
    private static final int[] STEP_HEIGHTS={0,1,-1};
    private record Node(BlockPos at,int cost,int score){}
    private static final class Route {
        ServerLevel level;
        BlockPos goal,plannedFrom;
        List<BlockPos> macro=List.of(),path=List.of();
        int next,failures,passed;
        long replanAt;
    }
    /** the screen and the phone can lead to different places at the same time: each goal keeps its own way, the last few are remembered */
    private static final Map<UUID,LinkedHashMap<BlockPos,Route>> ROUTES=new HashMap<>();
    static Object way(ServerPlayer p,BlockPos goal){return route(p,goal).path;}
    private static Route route(ServerPlayer p,BlockPos goal){
        var mine=ROUTES.computeIfAbsent(p.getUUID(),id->new LinkedHashMap<>(8,.75f,true));
        var route=mine.computeIfAbsent(goal.immutable(),g->new Route());
        if(mine.size()>4)mine.pollFirstEntry();
        return route;
    }
    static boolean clear(ServerLevel city,BlockPos p){if(!city.hasChunkAt(p))return false;BlockState s=city.getBlockState(p);return s.is(Blocks.LADDER)||s.is(Blocks.VINE)||s.is(BlockTags.WOODEN_DOORS)||s.getBlock() instanceof DoorBlock&&s.getValue(DoorBlock.OPEN)||s.getCollisionShape(city,p).isEmpty();}
    static boolean free(ServerLevel city,BlockPos p){if(!city.hasChunkAt(p))return false;var s=city.getBlockState(p);return !s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)&&!s.is(BlockTags.FIRE)&&(s.is(Blocks.LADDER)||s.is(Blocks.VINE)||!city.getBlockState(p.below()).getCollisionShape(city,p.below()).isEmpty())&&clear(city,p)&&clear(city,p.above());}
    static Search search(ServerLevel city,BlockPos start,BlockPos goal,int budget){
        return explore(city,start,goal,null,budget,true);
    }

    static Search walking(ServerLevel city,BlockPos start,BlockPos goal,int budget) {
        return explore(city,start,goal,null,budget,false);
    }

    static BlockPos reachable(ServerLevel city,BlockPos start,Collection<BlockPos> options,int budget){
        return reachable(city,start,options,budget,true);
    }

    static BlockPos walkingToAny(ServerLevel city,BlockPos start,Collection<BlockPos> options,int budget){
        return reachable(city,start,options,budget,false);
    }

    private static BlockPos reachable(ServerLevel city,BlockPos start,Collection<BlockPos> options,int budget,boolean climb){
        if(options.isEmpty())return null;
        var goals=new LongOpenHashSet(options.size());
        for(var option:options)goals.add(RealSlope.stand(city,option).asLong());
        var found=explore(city,start,null,goals,budget,climb);
        return found.reached()?found.path().getLast():null;
    }

    private static Search explore(ServerLevel city,BlockPos from,BlockPos to,LongOpenHashSet goals,int budget,boolean climb){
        var start=RealSlope.stand(city,from);
        var goal=to==null ? null : RealSlope.stand(city,to);
        if(!free(city,start))return new Search(List.of(),false);
        var queue=new PriorityQueue<Node>(Comparator.comparingInt(Node::score).thenComparing(Comparator.comparingInt(Node::cost).reversed()));
        var costs=new Long2IntOpenHashMap();
        costs.defaultReturnValue(Integer.MAX_VALUE);
        var previous=new Long2LongOpenHashMap();
        long first=start.asLong();
        costs.put(first,0);queue.add(new Node(start,0,heuristic(start,goal)));
        BlockPos best=start;
        int closest=heuristic(start,goal),examined=0;
        boolean reached=false;
        while(!queue.isEmpty()&&examined<budget){
            var current=queue.remove();
            if(current.cost()!=costs.get(current.at().asLong()))continue;
            examined++;
            int distance=heuristic(current.at(),goal);
            if(distance<closest){closest=distance;best=current.at();}
            if(current.at().equals(goal)||goals!=null&&goals.contains(current.at().asLong())){
                best=current.at();
                reached=true;
                break;
            }
            for(var d:Direction.Plane.HORIZONTAL)for(int dy:STEP_HEIGHTS){
                var next=current.at().relative(d).offset(0,dy,0);
                if(Math.abs(next.getX()-start.getX())>48||Math.abs(next.getZ()-start.getZ())>48||Math.abs(next.getY()-start.getY())>64)continue;
                if(dy>0&&!clear(city,current.at().above(2))||dy<0&&!clear(city,next.above(2)))continue;
                boolean stepOffFurniture=dy<0 && !climb && PrisonCampus.inside(city)
                        && (PrisonCampus.common(current.at()) || current.at().getY()==NapoliPrison.UPPER+1
                        || current.at().getY()==NapoliPrison.GROUND+1);
                if (!climb && dy != 0 && !stepOffFurniture && !RealSlope.joined(city, current.at(), next)) {
                    var step = (dy > 0 ? next : current.at()).below();
                    if (!city.hasChunkAt(step)) continue;
                    var stair = city.getBlockState(step);
                    if (!(stair.getBlock() instanceof StairBlock)
                            || stair.getValue(StairBlock.FACING) != (dy > 0 ? d : d.getOpposite())) continue;
                }
                if(free(city,next))relax(current,next,goal,queue,costs,previous);
            }
            var state=city.getBlockState(current.at());
            if(climb && (state.is(Blocks.LADDER)||state.is(Blocks.VINE))){
                for(int dy=-1;dy<=1;dy+=2){
                    var next=current.at().offset(0,dy,0);
                    if(Math.abs(next.getY()-start.getY())<=64&&free(city,next))relax(current,next,goal,queue,costs,previous);
                }
            }
        }
        if(best.equals(start)&&!reached)return new Search(List.of(),false);
        var ordered=new ArrayList<BlockPos>();
        for(long at=best.asLong();at!=first;at=previous.get(at))ordered.add(BlockPos.of(at));
        ordered.add(start.immutable());
        Collections.reverse(ordered);
        return new Search(List.copyOf(ordered),reached);
    }
    private static void relax(Node current,BlockPos next,BlockPos goal,PriorityQueue<Node> queue,
            Long2IntOpenHashMap costs,Long2LongOpenHashMap previous){
        long key=next.asLong();
        int cost=current.cost()+10+Math.abs(next.getY()-current.at().getY())*3;
        if(cost>=costs.get(key))return;
        costs.put(key,cost);
        previous.put(key,current.at().asLong());
        queue.add(new Node(next,cost,cost+heuristic(next,goal)));
    }
    private static int heuristic(BlockPos a,BlockPos b){
        if(b==null)return 0;
        int horizontal=Math.abs(a.getX()-b.getX())+Math.abs(a.getZ()-b.getZ());
        int vertical=Math.abs(a.getY()-b.getY());
        return Math.max(horizontal,vertical)*10+vertical*3;
    }
    private static List<BlockPos> macro(ServerLevel city,BlockPos from,BlockPos goal){
        // straight there when one can: the way by the streets can be many times longer
        // out of a home and into one along its own stairs, straight in between
        var home=RealWay.unit(from);var there=RealWay.unit(goal);
        var start=home==null||home==there?from:home.street();var end=there==null||home==there?goal:there.street();
        if(start.distSqr(end)<64*64){
            var straight=search(city,start,end,12288);
            if(straight.reached()){
                var points=new ArrayList<BlockPos>();
                if(start!=from){points.addAll(home.path());Collections.reverse(points);}
                for(int i=6;i<straight.path().size()-3;i+=6)points.add(straight.path().get(i));
                if(end!=goal)points.addAll(there.path());
                points.add(goal);
                return List.copyOf(points);
            }
        }
        return macro(from,goal);
    }
    static List<BlockPos> macro(BlockPos from,BlockPos goal){
        if(from.distSqr(goal)<96*96&&!RealWay.closed(from)&&!RealWay.closed(goal))return List.of(goal);
        return CityRoutes.walk(from,goal);
    }
    static Instruction guide(ServerPlayer p,BlockPos goal){
        var city=p.level();var route=route(p,goal);var start=p.blockPosition();
        if(start.equals(goal)&&free(city,start)||goal.distToCenterSqr(p.position())<2.3*2.3
                &&search(city,start,goal,128).reached())return new Instruction(t("nav.finished"),goal);
        if(route.level!=city||!goal.equals(route.goal)){
            route.level=city;route.goal=goal.immutable();route.macro=macro(city,start,goal);route.path=List.of();
            route.next=0;route.passed=0;route.replanAt=0;route.plannedFrom=null;route.failures=0;
        }
        while(route.next<route.path.size()&&route.path.get(route.next).distToCenterSqr(p.position())<2.3*2.3)route.next++;
        boolean blocked=route.next<route.path.size()&&!free(city,route.path.get(route.next));
        boolean deviated=route.next<route.path.size()&&route.path.get(route.next).distSqr(start)>10*10;
        boolean movedSinceFailure=route.failures>0&&route.plannedFrom!=null&&route.plannedFrom.distSqr(start)>4*4;
        if((route.next>=route.path.size()||blocked||deviated)&&(city.getGameTime()>=route.replanAt||movedSinceFailure)){
            if(deviated||movedSinceFailure){route.macro=macro(city,start,goal);route.passed=0;}
            route.plannedFrom=start.immutable();
            BlockPos focus=goal;
            if(!route.macro.isEmpty()){
                // only a little ahead: a later stretch of the way can pass closer, on the other side of a wall
                int nearest=Math.min(route.passed,route.macro.size()-1);for(int i=nearest+1;i<Math.min(route.macro.size(),route.passed+4);i++)if(route.macro.get(i).distSqr(start)<route.macro.get(nearest).distSqr(start))nearest=i;
                route.passed=nearest;
                int ahead=Math.min(route.macro.size()-1,nearest+(route.macro.get(nearest).distSqr(start)<8*8?1:0));
                // where one already stands is no direction
                while(ahead<route.macro.size()-1&&route.macro.get(ahead).distSqr(start)<3*3)ahead++;
                // neither is a point behind one's back
                if(ahead<route.macro.size()-1&&route.macro.get(ahead).distSqr(start)<8*8&&route.macro.get(ahead+1).distSqr(start)<route.macro.get(ahead+1).distSqr(route.macro.get(ahead)))ahead++;
                focus=route.macro.get(ahead);
            }
            BlockPos floor=start;for(int dy:STEP_HEIGHTS)if(free(city,start.offset(0,dy,0))){floor=start.offset(0,dy,0);break;}
            var path=search(city,floor,focus,4096);
            // a point of the way that something covers is left out
            for(int i=route.passed+1;!path.reached()&&!focus.equals(goal)&&i<Math.min(route.macro.size(),route.passed+5);i++){
                var other=search(city,floor,route.macro.get(i),4096);
                if(other.reached()){path=other;route.passed=i;}
            }
            route.path=path.path();route.next=route.path.size()>1?1:route.path.size();
            route.failures=route.path.size()<2?Math.min(5,route.failures+1):0;
            route.replanAt=city.getGameTime()+20+20L*route.failures;
        }
        if(route.next>=route.path.size()){
            // at the end of a stretch the next one is a moment away: that is no closed road
            if(route.failures>0||route.path.isEmpty())return new Instruction(t("nav.blocked"),null);
            route.next=route.path.size()-1;
        }
        int next=route.next;var target=route.path.get(next);int dx=Integer.signum(target.getX()-start.getX()),dz=Integer.signum(target.getZ()-start.getZ());
        while(next+1<route.path.size()&&next-route.next<12){var a=route.path.get(next);var b=route.path.get(next+1);if(Integer.signum(b.getX()-a.getX())!=dx||Integer.signum(b.getZ()-a.getZ())!=dz)break;target=b;next++;}
        Component text=t("nav.straight",Math.max(1,(int)Math.sqrt(target.distSqr(start))));
        if(target.getY()>start.getY()+1)text=t("nav.up");else if(target.getY()<start.getY()-1)text=t("nav.down");
        else if(next+1<route.path.size()){var after=route.path.get(next+1);int cross=dx*(after.getZ()-target.getZ())-dz*(after.getX()-target.getX());if(cross!=0)text=t(cross>0?"nav.right":"nav.left",Math.max(1,(int)Math.sqrt(target.distSqr(start))));}
        return new Instruction(text,target);
    }
    /** for the tests: what it was trying to do */
    static String trouble(ServerPlayer p,BlockPos goal){
        var route=route(p,goal);var b=new StringBuilder("passed "+route.passed+" failures "+route.failures+" path "+route.path.size());
        for(int i=0;i<Math.min(14,route.macro.size());i++){var s=search(p.level(),p.blockPosition(),route.macro.get(i),4096);b.append(" | ").append(route.macro.get(i).toShortString()).append(s.reached()?" ok ":" NO ").append(free(p.level(),route.macro.get(i))?"":"covered ").append(s.path().size());}
        return b.toString();
    }
    /** the cell to step on next, one at a time */
    static BlockPos step(ServerPlayer p,BlockPos goal){
        var route=route(p,goal);if(route.path.isEmpty())return null;
        int near=0;for(int i=1;i<route.path.size();i++)if(route.path.get(i).distToCenterSqr(p.position())<=route.path.get(near).distToCenterSqr(p.position()))near=i;
        return route.path.get(Math.min(route.path.size()-1,near+1));
    }
    static void register(){ServerLifecycleEvents.SERVER_STOPPED.register(s->ROUTES.clear());net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((h,s)->ROUTES.remove(h.player.getUUID()));}
    private PlayerNavigator(){}
}
