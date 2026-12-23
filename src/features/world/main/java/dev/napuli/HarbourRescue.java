package dev.napuli;

import com.mojang.math.Transformation;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

final class HarbourRescue extends NeighbourGroup {
    static final BlockPos QUAY=new BlockPos(536,65,114);
    static final List<BlockPos> OFFICES=List.of(new BlockPos(248,77,-312),new BlockPos(904,66,-824));
    static final String[] TITLES={"Il Golfo","Il Vicolo"};
    private static final AttachmentType<List<BlockPos>> BUILT=AttachmentRegistry.<List<BlockPos>>builder()
            .persistent(BlockPos.CODEC.listOf()).buildAndRegister(Napuli.id("newsrooms"));
    private static final Map<BlockPos,HarbourRescue> groups=new HashMap<>();
    private static HarbourRescue incident;
    private static long next;
    private Display.ItemDisplay plane,heli;
    private boolean realFire;
    private double orbitHeight=15,passHeight=24;

    private void flightClearance(){
        var map=RealMap.get();
        for(int dx=-18;dx<=18;dx+=2) for(int dz=-52;dz<=52;dz+=2){
            int x=at.getX()+dx,z=at.getZ()+dz;
            if(!map.inside(x,z)) continue;
            var b=map.building(x,z);
            int top=RealNaplesGenerator.SEA+(b==null?map.ground(x,z):b.base()+b.height())-at.getY();
            // the bucket hangs nine metres below the cabin
            if(Math.abs(dz)<=18) orbitHeight=Math.max(orbitHeight,top+12);
            passHeight=Math.max(passHeight,top+5-Math.abs(dz)*.18);
        }
        passHeight=Math.max(passHeight,orbitHeight+8);
    }

    static void register(){
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{groups.clear();incident=null;next=0;});
    }

    HarbourRescue(ServerLevel city,BlockPos pos){super(city,pos);}

    /** Vehicles are modelled at real size and seen from far away. They point along their yaw. */
    private Display.ItemDisplay vehicle(String id,double x,double y,double z,float yaw){
        var item=model(id,x,y,z,1);
        item.setViewRange(4);
        item.setYRot(yaw);
        return item;
    }

    private Display.ItemDisplay model(String id,double x,double y,double z,float scale){
        var item=prop(id,x,y,z);
        item.setTransformation(new Transformation(null,null,new Vector3f(scale),null));
        item.setPosRotInterpolationDuration(2);
        item.setPermanentlyInvulnerable(true);
        return item;
    }

    private static boolean near(ServerLevel city,BlockPos p,int radius){
        return city.hasChunkAt(p) && city.players().stream().anyMatch(a->a.blockPosition().closerThan(p,radius));
    }

    private static void scene(ServerLevel city,BlockPos p,int index){
        if(!near(city,p,index>=0?40:p.getX()>=FERRY.getX()?150:76)){
            var old=groups.remove(p);
            if(old!=null) old.close();
            return;
        }
        var active=groups.get(p);
        if(active!=null){
            if(index<0 || active.people.getFirst().isAlive()) return;
            active.close();
            groups.remove(p);
        }
        var scene=new HarbourRescue(city,p);
        if(index<0){
            // Berths have independent lifetimes so distant ships never load their own chunks.
            if(!city.getBlockState(p.below()).is(Blocks.WATER)) return;
            String name=p.equals(FERRY)?"traghetto":p.equals(CARGO)?"mercantile":p.getX()==510||p.getX()==522?"gozzo":"motoscafo";
            // stern to the quay, except one dinghy that came in bow first
            scene.vehicle(name,0,-.17,0,p.getX()==522?180:0);
        } else {
            if(!scene.office(index)) return;
            var clerk=scene.actor(p.north(),0,NapoliResident.Role.EMPLOYMENT_CLERK,0,
                    index==0?"Lina - Il Golfo":"Gino - Il Vicolo","Apri il giornale di oggi.");
            clerk.staff(index==0?NapoliResident.Staff.LINA:NapoliResident.Staff.GINO);
            if(city.getBlockState(p.above(7)).is(roof(index))){
                String paper=index==0?"golfo_":"vicolo_";
                scene.model(paper+"testata",0,3.5,3.56,7.9f);
                scene.model(paper+"testata",0,2.38,-2.42,4f);
                scene.model(paper+"testata",0,6.37,-2.42,5f);
                for(int s:new int[]{-1,1}) scene.model(paper+"copia",s*3,5.92,-2.41,1.08f);
                for(int s:new int[]{-1,1}) scene.model(paper+"copia",s*(index==0?3:2.5),1.66,3.51,index==0?1.08f:1.55f);
            }
        }
        groups.put(p,scene);
    }

    private boolean office(int index){
        return office(index,level.getAttachedOrElse(BUILT,List.of()));
    }

    boolean office(int index,List<BlockPos> done){
        boolean existing=done.contains(at);
        if(existing && !level.getBlockState(at).is(Blocks.LECTERN)) return false;
        if(existing && level.getBlockState(at.above(7)).is(roof(index))) return true;
        var old=kiosk(index);
        var plan=index==0?golfo():vicolo();
        // The entire volume must still match the old kiosk or be a vacant plot.
        var sign=at.offset(0,3,4);
        var plate=StreetFurniture.state("insegna_negozio",2);
        if(existing && (!(level.getBlockEntity(sign) instanceof StreetFurniture.Name label)
                || !label.text().equals("Redazione "+TITLES[index]) || !level.getBlockState(sign).equals(plate))) return true;
        for(var p:BlockPos.betweenClosed(at.offset(-4,-1,-3),at.offset(4,8,3))){
            var b=level.getBlockState(p);
            if(existing){
                if(!b.equals(old.getOrDefault(p,Blocks.AIR.defaultBlockState()))) return true;
                if(level.getBlockEntity(p) instanceof net.minecraft.world.Container storage && !storage.isEmpty()) return true;
            }else if(p.getY()<at.getY()?!(b.getBlock() instanceof RealGround.Sloped):
                    !b.isAir()&&!b.is(Blocks.SHORT_GRASS)&&!b.is(Blocks.POPPY)&&!b.is(Blocks.DANDELION)) return false;
        }
        if(existing) level.removeBlock(sign,false);
        else {
            // Clear vegetation before replacing its support, or it drops seeds inside the office.
            for(var p:BlockPos.betweenClosed(at.offset(-4,0,-3),at.offset(4,0,3)))
                if(!level.getBlockState(p).isAir()) level.removeBlock(p,false);
        }
        for(var p:BlockPos.betweenClosed(at.offset(-4,-1,-3),at.offset(4,8,3))){
            var state=plan.getOrDefault(p,Blocks.AIR.defaultBlockState());
            if(!state.equals(level.getBlockState(p))) level.setBlockAndUpdate(p,state);
        }
        if(!existing){
            var list=new ArrayList<>(done);
            list.add(at);
            level.setAttached(BUILT,List.copyOf(list));
        }
        return true;
    }

    Map<BlockPos,BlockState> golfo(){
        Map<BlockPos,BlockState> plan=new HashMap<>();
        var white=Blocks.SMOOTH_QUARTZ.defaultBlockState();
        var backdrop=Blocks.SMOOTH_SANDSTONE.defaultBlockState();
        var frame=Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        var glass=Blocks.GLASS.defaultBlockState();
        for(int x=-4;x<=4;x++) for(int z=-3;z<=3;z++){
            var p=at.offset(x,0,z);
            boolean outer=Math.abs(x)==4 || Math.abs(z)==3;
            plan.put(p.below(),Blocks.POLISHED_ANDESITE.defaultBlockState());
            plan.put(p.above(3),outer?frame:white);
            plan.put(p.above(7),white);
            if(!outer) continue;
            boolean post=Math.abs(x)==4 && (Math.abs(z)==3 || z==0);
            for(int y:new int[]{0,1,2,4,5,6}){
                if(z==3 && Math.abs(x)<=1 && y<3) continue;
                boolean pier=post || z==3 && Math.abs(x)==2 && y<3;
                plan.put(p.above(y),pier?white:y==0 || y==4?frame:z==-3?backdrop:glass);
            }
            if(z==3) plan.put(p.above(3),Blocks.POLISHED_BLACKSTONE.defaultBlockState());
        }
        stairs(plan,-1);
        for(int s:new int[]{-1,1}){
            plan.put(at.offset(s,0,0),RealDecor.get("bancone",Direction.SOUTH));
            plan.put(at.offset(s,1,0),RealInteriors.own(s<0?"kit_scrivania":"computer_scrivania",Direction.NORTH));
            for(int y:new int[]{2,6}) plan.put(at.offset(s*2,y,0),RealDecor.get("plafoniera"));
            for(int x:new int[]{0,2}){
                var desk=at.offset(x,4,2*s);
                var dir=s<0?Direction.SOUTH:Direction.NORTH;
                plan.put(desk,RealDecor.get("scrivania",dir));
                plan.put(desk.above(),RealInteriors.own("computer_scrivania",dir));
                plan.put(desk.relative(dir),RealInteriors.own("sedia_scrivania",dir.getOpposite()));
            }
        }
        plan.put(at,Blocks.LECTERN.defaultBlockState());
        for(int x=-1;x<=1;x++)for(int z=1;z<=3;z++) plan.put(at.offset(x,0,z),RealDecor.get("tappeto_blu"));
        for(int x=-2;x<=3;x++) plan.put(at.offset(x,0,-2),RealDecor.get("scrivania",Direction.SOUTH));
        for(int x:new int[]{-2,2}) plan.put(at.offset(x,1,-2),RealInteriors.own("computer_scrivania",Direction.SOUTH));
        plan.put(at.offset(3,1,-2),RealInteriors.own("kit_scrivania",Direction.SOUTH));
        for(int z=0;z<=1;z++) plan.put(at.offset(3,0,z),RealInteriors.own("poltrona",Direction.WEST));
        plan.put(at.offset(3,0,2),RealDecor.get("palma_in_vaso"));
        for(int x:new int[]{1,3}) plan.put(at.offset(x,4,-2),Blocks.BOOKSHELF.defaultBlockState());
        plan.put(at.offset(-2,8,0),RealDecor.get("antenna"));
        plan.put(at.offset(2,8,1),RealDecor.get("parabola"));
        return plan;
    }

    private static net.minecraft.world.level.block.Block roof(int index){
        return index==0?Blocks.SMOOTH_QUARTZ:Blocks.SMOOTH_SANDSTONE;
    }

    private void stairs(Map<BlockPos,BlockState> plan,int side){
        for(int i=0;i<4;i++){
            var step=at.offset(3*side,i,2-i);
            plan.remove(at.offset(3*side,3,2-i));
            plan.put(step,RealDecor.get("scala_di_marmo").setValue(
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH));
            for(int j=1;j<=i;j++) plan.put(step.below(j),Blocks.SMOOTH_QUARTZ.defaultBlockState());
        }
        for(int z=0;z<=2;z++) plan.put(at.offset(2*side,4,z),Blocks.IRON_BARS.defaultBlockState());
    }

    Map<BlockPos,BlockState> vicolo(){
        Map<BlockPos,BlockState> plan=new HashMap<>();
        var brick=Blocks.BRICKS.defaultBlockState();
        var stone=Blocks.SMOOTH_SANDSTONE.defaultBlockState();
        var wood=Blocks.DARK_OAK_PLANKS.defaultBlockState();
        var glass=Blocks.GLASS.defaultBlockState();
        for(int x=-4;x<=4;x++) for(int z=-3;z<=3;z++){
            var p=at.offset(x,0,z);
            boolean outer=Math.abs(x)==4 || Math.abs(z)==3;
            plan.put(p.below(),Blocks.POLISHED_ANDESITE.defaultBlockState());
            plan.put(p.above(3),outer?wood:Blocks.OAK_PLANKS.defaultBlockState());
            plan.put(p.above(7),stone);
            if(!outer) continue;
            plan.put(p.above(8),Blocks.BRICK_SLAB.defaultBlockState());
            for(int y:new int[]{0,1,2,4,5,6}){
                if(z==3 && Math.abs(x)<=1 && y<3) continue;
                boolean pier=Math.abs(x)==4 && (Math.abs(z)==3 || z==0)
                        || z==3 && y>=4 && Math.abs(x)==2;
                plan.put(p.above(y),pier?brick:y==0 || y==4?stone:z==-3?wood:glass);
            }
        }
        stairs(plan,1);
        plan.put(at,Blocks.LECTERN.defaultBlockState());
        for(int s:new int[]{-1,1}){
            plan.put(at.offset(s,0,0),RealDecor.get("bancone",Direction.SOUTH));
            plan.put(at.offset(s,1,0),RealInteriors.own(s<0?"computer_scrivania":"kit_scrivania",Direction.NORTH));
            for(int y:new int[]{2,6}) plan.put(at.offset(s*2,y,0),RealDecor.get("plafoniera"));
            for(int x=1;x<=2;x++) for(int y=0;y<=1;y++) plan.put(at.offset(s*x,y,-2),Blocks.BOOKSHELF.defaultBlockState());
        }
        for(int z=0;z<2;z++) plan.put(at.offset(-3,0,z),RealInteriors.own("poltrona",Direction.EAST));
        plan.put(at.offset(-3,0,2),RealDecor.get("palma_in_vaso"));
        for(int z=1;z<=3;z++) plan.put(at.offset(0,0,z),RealDecor.get("tappeto_rosso"));
        // Clear landing to the east, copy desks along the back, editorial meeting by the windows.
        for(int x:new int[]{-3,-1,1}){
            var desk=at.offset(x,4,-2);
            plan.put(desk,RealDecor.get("scrivania",Direction.SOUTH));
            plan.put(desk.above(),RealInteriors.own("computer_scrivania",Direction.SOUTH));
            plan.put(desk.south(),RealInteriors.own("sedia_scrivania",Direction.NORTH));
        }
        for(int x=-2;x<=0;x++){
            plan.put(at.offset(x,4,1),RealDecor.get("scrivania",Direction.NORTH));
            plan.put(at.offset(x,4,2),RealInteriors.own("sedia_imbottita",Direction.NORTH));
        }
        plan.put(at.offset(-1,5,1),RealInteriors.own("kit_scrivania",Direction.SOUTH));
        plan.put(at.offset(-3,4,1),RealInteriors.own("sedia_imbottita",Direction.EAST));
        plan.put(at.offset(-2,8,1),RealDecor.get("parabola"));
        plan.put(at.offset(2,8,-1),RealDecor.get("antenna"));
        return plan;
    }

    Map<BlockPos,BlockState> kiosk(int index){
        Map<BlockPos,BlockState> plan=new HashMap<>();
        var wood=index==0?Blocks.WARPED_PLANKS:Blocks.MANGROVE_PLANKS;
        for(int x=-4;x<=4;x++) for(int z=-3;z<=3;z++){
            var p=at.offset(x,0,z);

            plan.put(p.below(),Blocks.OAK_PLANKS.defaultBlockState());
            plan.put(p.above(4),Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState());
            if(Math.abs(x)==4 || Math.abs(z)==3){
                for(int y=0;y<4;y++) {
                    if(z==3 && Math.abs(x)<=1 && y<3) continue;
                    boolean pillar=Math.abs(x)==4 && Math.abs(z)==3;
                    var wall=y==0||y==3||pillar?wood:z==-3?Blocks.BOOKSHELF:Blocks.GLASS;
                    plan.put(p.above(y),wall.defaultBlockState());
                }
            }
        }
        for(int s:new int[]{-1,1}){
            plan.put(at.offset(s*2,3,0),Blocks.SHROOMLIGHT.defaultBlockState());
            plan.put(at.offset(s,0,0),wood.defaultBlockState());
            plan.put(at.offset(s*3,0,-2),Blocks.BARREL.defaultBlockState());
            plan.put(at.offset(s*2,0,-2),Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
            plan.put(at.offset(s*2,0,-1),RealInteriors.own("sedia_imbottita",Direction.NORTH));
            plan.put(at.offset(s*3,0,2),RealDecor.get("palma_in_vaso"));
        }
        plan.put(at,Blocks.LECTERN.defaultBlockState());
        return plan;
    }

    /** centres of the two ships: the hulls reach 35 and 40 metres north and south */
    static final BlockPos FERRY=new BlockPos(551,63,154),CARGO=new BlockPos(599,63,169);
    static final List<BlockPos> BERTHS=List.of(new BlockPos(510,63,135),new BlockPos(516,63,132),
            new BlockPos(522,63,131),new BlockPos(529,63,129),FERRY,CARGO);

    static void tick(ServerLevel city){
        long now=city.getGameTime();
        if(now%20==0){
            for(var p:BERTHS) scene(city,p,-1);
            for(int i=0;i<OFFICES.size();i++) scene(city,OFFICES.get(i),i);
            if(next==0) next=now+2400;
            if(incident==null && !city.players().isEmpty()) scan(city,now);
        }
        for(var group:groups.values()){
            group.tick();
            if(group.at.getY()==63 && now%5==0){
                var boat=group.props.getFirst();
                boat.setPos(boat.getX(),62.83+.055*Math.sin((now+group.at.getX())*.055),boat.getZ());
            }
        }
        if(incident!=null) incident.respond();
    }

    private static void scan(ServerLevel city,long now){
        for(var player:city.players()){
            var base=player.blockPosition();
            for(int i=-8;i<=8;i++) for(int j=-8;j<=8;j++){
                var p=base.offset(i,(int)(now/20%5)-2,j);
                if(city.hasChunkAt(p)&&city.getBlockState(p).is(Blocks.FIRE) && start(city,p,true)) return;
            }
            if(now<next || city.isRaining()) continue;
            var map=RealMap.get();
            for(int i=0;i<32;i++){
                int x=base.getX()+city.getRandom().nextInt(49)-24,z=base.getZ()+city.getRandom().nextInt(49)-24;
                if(!map.inside(x,z)||map.buildingId(x,z)!=0) continue;
                var p=new BlockPos(x,63+map.ground(x,z),z);
                if(Math.abs(base.getY()-p.getY())<6 && !base.closerThan(p,10) && start(city,p,false)) return;
            }
        }
    }

    static boolean start(ServerLevel city,BlockPos fire,boolean real){
        if(incident!=null) return false;
        // Only stage a response in an open, level space. Simulated flames cannot spread.
        for(var p:BlockPos.betweenClosed(fire.offset(-6,0,-4),fire.offset(1,0,4))){
            if(!city.hasChunkAt(p)||!(city.getBlockState(p.below()).getBlock() instanceof RealGround.Sloped)
                    ||!city.canSeeSky(p.above())||(!p.equals(fire)||!real)&&!city.getBlockState(p).isAir()
                    &&!city.getBlockState(p).is(Blocks.SHORT_GRASS)) return false;
        }
        var call=new HarbourRescue(city,fire);
        call.realFire=real;
        call.flightClearance();
        incident=call;
        CityPress.report(city,"Cronaca",fire,"Incendio segnalato. Vigili del fuoco in arrivo.");
        return true;
    }

    private void fireman(int z){
        var npc=actor(at.offset(-2,0,z),z>0?-116.565f:-63.435f,NapoliResident.Role.SHIFT_WORKER,z>0?1:2,
                "Vigile del fuoco","Lasciate spazio ai soccorsi!");
        npc.staff(z>0?NapoliResident.Staff.FIRE_CHIEF:NapoliResident.Staff.FIREFIGHTER);
    }

    private void respond(){
        tick();
        double x=at.getX()+.5,y=at.getY(),z=at.getZ()+.5;
        if(!near(level,at,64) || age>=600 || realFire && !level.getBlockState(at).is(Blocks.FIRE)){
            boolean out=age>=600 || level.hasChunkAt(at) && realFire && !level.getBlockState(at).is(Blocks.FIRE);
            if(age>=600 && realFire && level.hasChunkAt(at) && level.getBlockState(at).is(Blocks.FIRE)) level.removeBlock(at,false);
            CityPress.report(level,"Cronaca",at,out?"Rogo spento. Intervento concluso.":"Squadra richiamata. Verifica sospesa.");
            close();
            incident=null;
            next=level.getGameTime()+7200;
            return;
        }
        if(age%4==0){
            CityEffects.particles(level,ParticleTypes.FLAME,x,y+.55,z,age<410?24:6,.49,.5,.49,.035);
            CityEffects.particles(level,ParticleTypes.CAMPFIRE_COSY_SMOKE,x,y+1,z,4,.28,.18,.28,.045);
        }
        if(age==60){
            vehicle("autopompa",-4.6,0,0,0);
            fireman(-1); fireman(1);
            say(0,"Manichetta pronta!",CityGestures.Gesture.SHOUT);
        }
        if(age>=90 && age%3==0){
            for(int side:new int[]{-1,1}) for(int i=1;i<=9;i++){
                double t=.41+.59*i/9.;
                CityEffects.particles(level,ParticleTypes.SPLASH,x-2+2*t,y+1.15+.16*Math.sin((t-.41)*Math.PI/.59)-1.3*(t-.41),z+side*(1-t),2,.05,.05,.05,.01);
            }
        }
        if(age==110){
            heli=vehicle("elicottero_vvf",11,orbitHeight,0,0);
            plane=vehicle("canadair",0,passHeight+7,41,180);
            CityPress.report(level,"Cronaca",at,"In volo elicottero e Canadair. Squadra a terra sul posto.");
        }
        if(age>=110 && age%2==0){
            double a=age*.012;
            heli.setPos(x+11*Math.cos(a),y+orbitHeight,z+11*Math.sin(a));
            heli.setYRot((float)Math.toDegrees(a));
            heli.setXRot(4);
            double distance=(age-350)*.17;
            plane.setPos(x,y+passHeight+Math.abs(distance)*.18,z-distance);
            // dives towards the fire, pulls up after the drop
            plane.setXRot((float)Math.clamp(-distance*.9,-10,10));
            if(age>=328 && age<410){
                for(int i=0;i<8;i++){
                    double t=level.getRandom().nextDouble()*Math.min(1,(age-328)/38.);
                    CityEffects.particles(level,ParticleTypes.SPLASH,x,y+passHeight*(1-t*t),z-distance*(1-t),8,.7,.33,.72,.035);
                }
            }
        }
    }
}
