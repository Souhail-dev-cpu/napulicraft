package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;
import static dev.napuli.NapoliResident.Role.*;
import static dev.napuli.CityGestures.Gesture.*;

final class RoadWorks extends NeighbourGroup {
    record Job(BlockPos hole, boolean east, long start) {
        static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("hole").forGetter(Job::hole),
            Codec.BOOL.fieldOf("east").forGetter(Job::east),
            Codec.LONG.fieldOf("start").forGetter(Job::start)).apply(i,Job::new));
        BlockPos spot(int x,int z) { return east ? hole.offset(z,1,-x) : hole.offset(x,1,z); }
    }

    private static final AttachmentType<List<Job>> JOBS = AttachmentRegistry.<List<Job>>builder()
            .persistent(Job.CODEC.listOf()).buildAndRegister(Napuli.id("lavori_stradali"));
    private static final Map<Job,RoadWorks> crews = new HashMap<>();
    private static final int[][] POSITIONS = {{0,-2},{0,2},{-1,0},{1,0},{-1,3},{0,3},{1,3}};
    private static final String[] ADVICE = {
        "Guaglio', prima leva tutta 'a ghiaia!", "Don Peppi', ci penso io. Mi passate la pala?",
        "Io ci metterei un altro poco di asfalto.", "Qua ci passava il tram quando ero ragazzo!",
        "Piano col bordo, che domani piove!", "Ingegne', vi assumiamo al Comune?",
        "Il livello! Avete controllato il livello?", "Mo' si ragiona. Domani torno a controllare!"
    };

    static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> crews.clear());
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            var city = s.getLevel(RealNaples.LEVEL);
            if (city == null) return;
            for (var crew : crews.values()) crew.tick();
            if (s.getTickCount()%10 == 0) update(city,s.getTickCount()/10);
        });
    }

    private static void update(ServerLevel city,int step) {
        var old = city.getAttachedOrElse(JOBS,List.of());
        var jobs = new ArrayList<>(old);
        for (var j : old) {
            boolean loaded = city.hasChunkAt(j.hole.offset(-3,0,-3)) && city.hasChunkAt(j.hole.offset(3,0,3))
                    && city.hasChunkAt(j.hole.offset(-3,0,3)) && city.hasChunkAt(j.hole.offset(3,0,-3));
            boolean near = loaded && city.players().stream().anyMatch(p -> p.blockPosition().closerThan(j.hole,48));
            boolean done = loaded && (city.getGameTime()-j.start >= 1200 || !broken(city,j.hole));
            if (!near || done) {
                var crew = crews.remove(j);
                if (crew != null) crew.close();
            }
            if (done) {
                for (int z : new int[]{-2,2}) {
                    var p = j.spot(0,z);
                    if (city.getBlockState(p).is(RealDecor.get("transenna_comunale").getBlock())) city.removeBlock(p,false);
                }
                if (broken(city,j.hole)) city.setBlockAndUpdate(j.hole,RealGround.ASPHALT);
                CityPress.report(city,"Strade",j.hole,"Fine dei lavori. Transenne rimosse.");
                jobs.remove(j);
            } else if (near && !crews.containsKey(j) && clear(city,j,2)) crews.put(j,new RoadWorks(city,j));
        }
        for (var player : city.players()) {
            if (crews.size() >= 8) break;
            var center = player.blockPosition();
            if (jobs.stream().anyMatch(j -> j.hole.closerThan(center,32))) continue;
            // Each sweep covers a 33x33 square in 5.5 seconds, independent of world size.
            boolean wear = step>=480 && step%480 < 11;
            outer: for (int dz = (step%11)*3-16; dz < (step%11)*3-13; dz++)
                for (int dx=-16;dx<=16;dx++) {
                    var job = locate(city,center.getX()+dx,center.getZ()+dz,wear && dx*dx+dz*dz>=81);
                    if (job == null || Math.abs(center.getY()-job.hole.getY())>9
                            || jobs.stream().anyMatch(j -> j.hole.closerThan(job.hole,28))) continue;
                    if (!broken(city,job.hole)) city.setBlockAndUpdate(job.hole,RealDecor.get("buca_stradale"));
                    for (int z : new int[]{-2,2})
                        city.setBlockAndUpdate(job.spot(0,z),RealDecor.get("transenna_comunale",job.east?Direction.EAST:Direction.NORTH));
                    jobs.add(job);
                    CityPress.report(city,"Strade",job.hole,"Buca sulla carreggiata. Operai al lavoro.");
                    break outer;
                }
        }
        if (!jobs.equals(old)) city.setAttached(JOBS,List.copyOf(jobs));
    }

    private static boolean broken(ServerLevel city,BlockPos pos) {
        var state=city.getBlockState(pos);
        return state.isAir() || state.is(RealDecor.get("buca_stradale").getBlock());
    }

    static Job locate(ServerLevel city,int x,int z,boolean wear) {
        var map=RealMap.get();
        if (!map.inside(x,z) || map.surface(x,z)!=RealMap.ROAD || map.buildingId(x,z)!=0) return null;
        var pos=new BlockPos(x,RealNaplesGenerator.SEA+map.ground(x,z),z);
        if (!city.hasChunkAt(pos) || !(broken(city,pos) || wear && city.getBlockState(pos).equals(RealGround.ASPHALT))
                || !city.getBlockState(pos.above()).isAir() || !city.getBlockState(pos.below()).isSolidRender()
                || RealNaplesGenerator.halfStep(map,x,z,RealMap.ROAD)) return null;
        for (boolean east : new boolean[]{false,true}) {
            var job = new Job(pos,east,city.getGameTime());
            if (clear(city,job,0) && city.getEntities(null,new AABB(pos).inflate(3,2,3)).isEmpty()) return job;
        }
        return null;
    }

    private static boolean clear(ServerLevel city, Job j,int start) {
        for (int i=start;i<POSITIONS.length;i++) {
            var p=j.spot(POSITIONS[i][0],POSITIONS[i][1]);
            if (!city.hasChunkAt(p) || !city.getBlockState(p).isAir() || !city.getBlockState(p.above()).isAir()
                    || !(city.getBlockState(p.below()).getBlock() instanceof RealGround.Sloped)) return false;
        }
        return true;
    }

    RoadWorks(ServerLevel city,Job j) {
        super(city,j.hole);
        int yaw=j.east?-90:0;
        for (int i=0;i<2;i++) {
            var worker=actor(j.spot(i*2-1,0),yaw+i*180-90,SHIFT_WORKER,i,i==0?"Ciro":"Nando","Stiamo sistemando la strada.");
            worker.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(i==0?Items.IRON_SHOVEL:Items.IRON_PICKAXE));
            worker.setDropChance(EquipmentSlot.MAINHAND,0);
            worker.setXRot(45);
        }
        actor(j.spot(-1,3),yaw+196,PASSERBY,0,"Don Peppe",ADVICE[0]);
        actor(j.spot(0,3),yaw+180,PASSERBY,6,"Don Mimmo",ADVICE[2]);
        actor(j.spot(1,3),yaw+164,PASSERBY,14,"Don Luigi",ADVICE[3]);
    }

    @Override void tick() {
        super.tick();
        if (age%16==0) {
            people.get(age/16%2).animate(CHOP,16);
            people.get(1-age/16%2).animate(NONE,0);
        }
        if (age%120==1) {
            int n=(age/120)%ADVICE.length;
            say(new int[]{2,0,3,4,2,1,3,4}[n],ADVICE[n],TEACH);
        }
    }
}
