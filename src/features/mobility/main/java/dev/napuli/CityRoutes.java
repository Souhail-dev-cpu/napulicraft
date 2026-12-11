package dev.napuli;

import java.util.*;
import java.util.function.ToIntBiFunction;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** Pure street graph: no world or chunk reads. Surface routes avoid monuments, houses and the old core. */
final class CityRoutes {
    private static final int GRID_STEP=40, MIN_X=-2038, MAX_X=2002, MIN_Z=-798, MAX_Z=522;
    record Node(int x,int z){BlockPos position(){return new BlockPos(x,CityStreets.walkingHeight(x,z)+1,z);}}
    private record Route(Node from,Node to){}
    private static final class Graph {
        static final Long2ObjectOpenHashMap<Node> NODES=nodes();
        static final Map<Node,List<Node>> EDGES=edges();
        static final Set<Node> MAIN=main();
    }
    private static Set<Node> main(){var remaining=new HashSet<>(Graph.NODES.values());Set<Node> best=Set.of();while(!remaining.isEmpty()){var component=new HashSet<Node>();var todo=new ArrayDeque<Node>();todo.add(remaining.iterator().next());while(!todo.isEmpty()){var n=todo.remove();if(!remaining.remove(n))continue;component.add(n);todo.addAll(Graph.EDGES.getOrDefault(n,List.of()));}if(component.size()>best.size())best=component;}return Set.copyOf(best);}
    private static Long2ObjectOpenHashMap<Node> nodes(){
        var all=new Long2ObjectOpenHashMap<Node>();
        for(int x=MIN_X;x<=MAX_X;x+=GRID_STEP)for(int z=MIN_Z;z<=MAX_Z;z+=GRID_STEP)
            if(clear(x,z))all.put(ChunkPos.pack(x,z),new Node(x,z));
        return all;
    }
    static boolean clear(int x,int z){
        return NapoliExpansion.writable(x,z)&&!NapoliExpansion.water(x,z)&&!NapoliExpansion.nearPlace(x,z,7);
    }
    private static boolean edge(Node a,Node b){for(int i=1;i<10;i++){int x=a.x()+(b.x()-a.x())*i/10,z=a.z()+(b.z()-a.z())*i/10;if(!clear(x,z))return false;}return true;}
    private static Map<Node,List<Node>> edges(){
        var all=new HashMap<Node,List<Node>>();
        int[][] directions={{GRID_STEP,0},{-GRID_STEP,0},{0,GRID_STEP},{0,-GRID_STEP}};
        for(var node:Graph.NODES.values()){
            var neighbors=new ArrayList<Node>();
            for(var offset:directions){
                var next=Graph.NODES.get(ChunkPos.pack(node.x()+offset[0],node.z()+offset[1]));
                if(next!=null&&edge(node,next))neighbors.add(next);
            }
            all.put(node,List.copyOf(neighbors));
        }
        return Map.copyOf(all);
    }

    static Node nearest(BlockPos p){
        int centerX=nearestGrid(p.getX(),MIN_X,MAX_X);
        int centerZ=nearestGrid(p.getZ(),MIN_Z,MAX_Z);
        double closest=Double.POSITIVE_INFINITY;
        Node best=null;
        for(int radius=0;;radius+=GRID_STEP){
            int west=centerX-radius,east=centerX+radius,north=centerZ-radius,south=centerZ+radius;
            for(int x=Math.max(MIN_X,west);x<=Math.min(MAX_X,east);x+=GRID_STEP){
                for(int z=Math.max(MIN_Z,north);z<=Math.min(MAX_Z,south);z+=GRID_STEP){
                    if(x!=west&&x!=east&&z!=north&&z!=south)continue;
                    var node=Graph.NODES.get(ChunkPos.pack(x,z));
                    if(node==null||!Graph.MAIN.contains(node))continue;
                    double distance=squared(x,p.getX())+squared(z,p.getZ());
                    if(distance>closest||distance==closest&&(x>best.x()||x==best.x()&&z>=best.z()))continue;
                    best=node;
                    closest=distance;
                }
            }
            double outside=Double.POSITIVE_INFINITY;
            if(west>MIN_X)outside=Math.min(outside,squared(west-GRID_STEP,p.getX()));
            if(east<MAX_X)outside=Math.min(outside,squared(east+GRID_STEP,p.getX()));
            if(north>MIN_Z)outside=Math.min(outside,squared(north-GRID_STEP,p.getZ()));
            if(south<MAX_Z)outside=Math.min(outside,squared(south+GRID_STEP,p.getZ()));
            if(closest<outside||Double.isInfinite(outside))return Objects.requireNonNull(best);
        }
    }
    private static int nearestGrid(int coordinate,int min,int max){
        if(coordinate<=min)return min;
        if(coordinate>=max)return max;
        return min+Math.floorDiv(coordinate-min+GRID_STEP/2,GRID_STEP)*GRID_STEP;
    }
    private static double squared(int a,int b){
        double distance=(double)a-b;
        return distance*distance;
    }

    private static final LinkedHashMap<Route,List<BlockPos>> CACHE=new LinkedHashMap<>(128,.75f,true);
    static List<BlockPos> between(BlockPos from,BlockPos to){
        var start=nearest(from);var end=nearest(to);
        var key=new Route(start,end);
        synchronized(CACHE){
            var cached=CACHE.get(key);
            if(cached!=null)return cached;
        }
        var result=search(start,end,(a,b)->0);
        synchronized(CACHE){
            CACHE.put(key,result);
            if(CACHE.size()>512)CACHE.pollFirstEntry();
        }
        return result;
    }

    static List<BlockPos> between(BlockPos from, BlockPos to, ToIntBiFunction<BlockPos, BlockPos> delay) {
        Map<Node, BlockPos> positions = new HashMap<>();
        return search(nearest(from), nearest(to), (a, b) ->
                delay.applyAsInt(positions.computeIfAbsent(a, Node::position), positions.computeIfAbsent(b, Node::position)));
    }

    private static List<BlockPos> search(Node start, Node end, ToIntBiFunction<Node, Node> delay) {
        record Cost(Node node, int time, int estimate) {}
        var open=new PriorityQueue<Cost>(Comparator.comparingInt(Cost::estimate));
        var distance=new HashMap<Node,Integer>();
        var previous=new HashMap<Node,Node>();
        distance.put(start,0);
        open.add(new Cost(start,0,0));
        while(!open.isEmpty()){
            var cost=open.remove();
            var at=cost.node();
            if(cost.time()!=distance.get(at))continue;
            if(at.equals(end))break;
            for(var next:Graph.EDGES.getOrDefault(at,List.of())){
                int time=cost.time()+40+delay.applyAsInt(at,next);
                if(time>=distance.getOrDefault(next,Integer.MAX_VALUE))continue;
                distance.put(next,time);
                previous.put(next,at);
                open.add(new Cost(next,time,time+Math.abs(next.x()-end.x())+Math.abs(next.z()-end.z())));
            }
        }
        if(!distance.containsKey(end))return List.of();
        var reversed=new ArrayList<BlockPos>();
        for(Node at=end;at!=null;at=previous.get(at))reversed.add(at.position());
        Collections.reverse(reversed);
        return List.copyOf(reversed);
    }
    static List<BlockPos> walk(BlockPos from,BlockPos to){
        if(from.distSqr(to)<24*24)return List.of(from,to);
        var points=new ArrayList<BlockPos>();
        var origin=CityLivingHomes.at(from);
        var destination=CityLivingHomes.at(to);
        points.add(from);
        if(origin!=null&&origin.id().startsWith("atlas_home_")&&!origin.contains(to))points.add(origin.approach(1));
        points.addAll(between(from,to));
        if(destination!=null&&destination.id().startsWith("atlas_home_")&&!destination.contains(from))points.add(destination.approach(1));
        points.add(to);
        return List.copyOf(points);
    }
    private CityRoutes(){}
}
