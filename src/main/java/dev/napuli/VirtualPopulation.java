package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

/** Indexed background population. Save size depends on exceptions, not the census capacity. */
final class VirtualPopulation {
    private static final String VISITOR_TAG = "napuli_virtual_pedestrian";
    static final int CAPACITY = 5_000_000;
    static final int ROSTER = RosterAppearance.CIVILIANS;
    private static final int SERVICE = CAPACITY + 1000;
    private static final int END = CAPACITY + 2*ROSTER;
    private static final class FoodJobs {
        static final int[] INDEX = java.util.stream.IntStream.range(0,CityJobCatalogue.size())
                .filter(i -> switch(CityJobCatalogue.at(i).base().category) {case FOOD -> true; default -> false;})
                .toArray();
    }
    private static final List<CityProfessions.Category> SECTORS=Arrays.stream(CityProfessions.Category.values())
            .filter(c->c!=CityProfessions.Category.SECURITY).toList();
    private static final class Sectors {
        static final List<int[]> JOBS=SECTORS.stream().map(c->java.util.stream.IntStream.range(0,CityJobCatalogue.size())
                .filter(i->CityJobCatalogue.at(i).base().category==c).toArray()).toList();
    }
    static int passerIndex(int n){return CAPACITY+n+(n>=1000?1000:0);}
    static int serviceIndex(int n){return n<1000?SERVICE+n:CAPACITY+ROSTER+n;}
    static boolean service(int index){return index>=SERVICE && index<SERVICE+1000 || index>=CAPACITY+ROSTER+1000;}
    static int ordinal(int index){
        if(service(index))return index< SERVICE+1000?index-SERVICE:index-CAPACITY-ROSTER;
        return index-CAPACITY-(index>=SERVICE+1000?1000:0);
    }
    private record Site(BlockPos pos,int sector){}
    private static List<Site> sites(ServerLevel city,BlockPos viewer,int radius){
        var result=new ArrayList<Site>();
        for(int i=0;i<SECTORS.size();i++){
            var c=SECTORS.get(i);
            String type=switch(c){
                case FOOD->"ristorante"; case TRADE->"negozio"; case HEALTH->"ospedale"; case TRANSPORT->"stazione";
                case BUILDING->"fabbrica"; case PUBLIC->"scuola"; default->"ufficio";
            };
            var marker=CityVenues.nearest(city,viewer,type,radius);
            if(marker!=null)result.add(new Site(marker,i));
            var entrance=c.site().offset(8,0,13);
            if(entrance.distSqr(viewer)<radius*radius)result.add(new Site(entrance,i));
        }
        for(var pos:List.of(NapoliInteriors.PIZZERIA,NapoliMap.CAFE))
            if(pos.distSqr(viewer)<radius*radius)result.add(new Site(pos,SECTORS.indexOf(CityProfessions.Category.FOOD)));
        result.sort(Comparator.comparingDouble(site->site.pos().distSqr(viewer)));
        return result;
    }
    private static boolean enabled(int index) {
        return index >= 0 && (index < size() || size() > 0 && index >= CAPACITY && index < END);
    }
    private static final long NAMESPACE = 0x4e4150554c494350L;
    private static final String[] MEN = {"Ciro","Salvatore","Alessandro","Alfonso","Luigi","Pasquale","Mario","Carlo","Domenico","Luca","Vincenzo","Antonio"};
    private static final String[] WOMEN = {"Lucia","Teresa","Bianca","Maria","Rita","Imma","Rosa","Anna","Paola","Carmela","Elena","Chiara"};
    private static final String[] SURNAMES = {"Amodio","Romano","Russo","Marino","Coppola","De Luca","Ferrara","Greco","Vitale","Caruso","Rizzo","Amato","Gallo","Santoro","Bruno","Ricci","Esposito","Palmieri"};

    private static final AttachmentType<Set<Integer>> DECEASED = AttachmentRegistry.<Set<Integer>>builder()
            .persistent(Codec.intRange(0,END-1).listOf().xmap(Set::copyOf,List::copyOf))
            .buildAndRegister(Napuli.id("demographic_deaths"));
    static final AttachmentType<Set<Integer>> SETTLED = AttachmentRegistry.<Set<Integer>>builder()
            .persistent(Codec.intRange(0,END-1).listOf().xmap(Set::copyOf,List::copyOf))
            .buildAndRegister(Napuli.id("demographic_settled"));
    private static final AttachmentType<Set<UUID>> ACTIVE = AttachmentRegistry.create(Napuli.id("demographic_visitors"));
    static final AttachmentType<Set<Integer>> ADMITTED = AttachmentRegistry.<Set<Integer>>builder()
            .persistent(Codec.INT.listOf().xmap(Set::copyOf,List::copyOf)).buildAndRegister(Napuli.id("demographic_arrivals"));

    record Profile(int index, UUID id, String name, int age, int occupation, int savings, int appearance) {
        NapoliCivicLife.Job job() { return CityJobCatalogue.at(occupation).base(); }
        int balance(long day) {
            // Compute settled wages and ordinary expenses in closed form for unobserved weeks.
            long elapsed=Math.clamp(day,0,10_000_000);
            long workdays=CityProfessions.night(job())?elapsed:elapsed/7*5+Math.min(elapsed%7,5);
            long basicExpenses=job().wage*2L/3;
            return (int)Math.clamp(savings+workdays*job().wage-elapsed*basicExpenses,0,2_000_000);
        }
    }
    private static final AttachmentType<BlockPos> DESTINATION = AttachmentRegistry.create(Napuli.id("demographic_destination"));
    static int size() { return CityLifeConfig.settings.virtualPopulation; }
    static long remaining(ServerLevel city) {
        return size()+(size()>0?2*ROSTER:0)-city.getAttachedOrElse(SETTLED,Set.of()).stream().filter(VirtualPopulation::enabled).count()
                -city.getAttachedOrElse(DECEASED,Set.of()).stream().filter(VirtualPopulation::enabled).count();
    }
    static int active(ServerLevel city) { return city.getAttachedOrElse(ACTIVE,Set.of()).size(); }

    static Profile profile(long seed,int index) {
        if (index < 0 || index >= END) throw new IllegalArgumentException("Invalid census index: "+index);
        var random = new SplittableRandom(seed ^ (index * 0x9e3779b97f4a7c15L));
        var names = random.nextBoolean() ? WOMEN : MEN;
        String name = names[random.nextInt(names.length)]+" "+SURNAMES[random.nextInt(SURNAMES.length)];
        int age=random.nextInt(18,76);
        int occupation=random.nextInt(CityJobCatalogue.size());
        if(service(index)){
            int n=ordinal(index);
            var jobs=n<1000?FoodJobs.INDEX:Sectors.JOBS.get((n-1000)%SECTORS.size());
            occupation=jobs[(n<1000?n:(n-1000)/SECTORS.size())%jobs.length];
        }
        return new Profile(index,new UUID(NAMESPACE,index),name,age,occupation,
                random.nextInt(15,301),random.nextInt(NapoliResident.Role.PASSERBY.variants()/2)*2+(names == WOMEN ? 1 : 0));
    }

    static boolean managed(NapoliResident npc) { return npc.getUUID().getMostSignificantBits() == NAMESPACE && npc.entityTags().contains(VISITOR_TAG); }
    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((e,city)->{
            if (e instanceof NapoliResident n && managed(n)) {
                city.getAttachedOrCreate(ACTIVE, HashSet::new).add(n.getUUID());
                remember(city, (int)n.getUUID().getLeastSignificantBits(), true);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((e,city)->{
            if (e instanceof NapoliResident n && managed(n) && city.hasAttached(ACTIVE)) city.getAttached(ACTIVE).remove(n.getUUID());
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e,source)->{
            if (e instanceof NapoliResident n && managed(n) && n.level() instanceof ServerLevel city) {
                var dead = new HashSet<>(city.getAttachedOrElse(DECEASED,Set.of()));
                dead.add((int)n.getUUID().getLeastSignificantBits());
                city.setAttached(DECEASED,Set.copyOf(dead));
                remember(city, (int)n.getUUID().getLeastSignificantBits(), false);
            }
        });
    }

    private static void remember(ServerLevel city, int index, boolean added) {
        var present = city.getAttachedOrElse(ADMITTED, Set.of());
        if (present.contains(index) == added) return;
        var updated = new HashSet<>(present);
        if (added) updated.add(index);
        else updated.remove(index);
        city.setAttached(ADMITTED, Set.copyOf(updated));
    }

    // Strided cohorts partition the entire registry. Consecutive days expose consecutive windows.
    static int visitor(int zone,int zones,int capacity,long day,int seat) {
        if (zone < 0 || zone >= zones || zone >= capacity) return -1;
        int available=1+(capacity-1-zone)/zones;
        return zone+zones*Math.floorMod(Math.floorMod(day,available)*14L+seat,available);
    }

    static void greet(ServerPlayer player,NapoliResident resident) {
        var city=player.level();
        var p=profile(city.getSeed(),(int)resident.getUUID().getLeastSignificantBits());
        if (player.isShiftKeyDown()) {
            if (settle(city,resident,p)) CityConversation.talk(player,p.id(),"ciao");
            else NpcSpeech.say(player,resident,Component.literal("Al momento non trovo un alloggio libero."));
            return;
        }
        var place=NapoliAtlas.nearest(resident.getBlockX(),resident.getBlockZ());
        NpcSpeech.say(player,resident,Component.literal("Mi chiamo "+p.name()+", ho "+p.age()+" anni. ")
                .append(CityJobCatalogue.at(p.occupation()).label()).append(" · "+place.district()+". Accovacciati e interagisci per presentarti."));
    }

    static boolean available(ServerLevel city,int index) {
        return enabled(index) && !city.getAttachedOrElse(DECEASED,Set.of()).contains(index)
                && !city.getAttachedOrElse(SETTLED,Set.of()).contains(index);
    }

    static boolean settle(ServerLevel city,NapoliResident npc,Profile p) {
        var census=NapoliCivicLife.census(city);
        if(census==null || !managed(npc) || !available(city,p.index()) || !p.id().equals(npc.getUUID()) ||
                census.people().size()>=CityLifeConfig.settings.maximumPopulation) return false;
        var home=CityLivingHomes.all().stream().filter(h->h.id().startsWith("public_")||h.id().startsWith("atlas_home_"))
                .filter(h->NapoliProperties.owner(city,h)==null && !city.getAttachedOrElse(CityHousingFinance.ACCOUNTS,Map.of()).containsKey(h.id()))
                .filter(h->NapoliCivicLife.household(city,h.id()).size()<HousingCapacity.MAX_OCCUPANTS)
                .min(Comparator.comparingDouble(h->h.entrance().distSqr(npc.blockPosition()))).orElse(null);
        if(home==null)return false;
        long day=NapoliBroadcast.day(city);
        var citizen=new NapoliCivicLife.Citizen(p.id(),p.name(),(p.appearance()&1)==1,
                day-(long)p.age()*CityLifeConfig.settings.daysPerYear,p.balance(day),p.job().ordinal(),"",home.id(),"",true);
        var updated=new ArrayList<>(census.people());
        updated.add(citizen);
        city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(census.day(),List.copyOf(updated)));
        CityJobCatalogue.remember(city,p.id(),CityJobCatalogue.at(p.occupation()));
        var recruited=new HashSet<>(city.getAttachedOrElse(SETTLED,Set.of()));
        recruited.add(p.index());
        city.setAttached(SETTLED,Set.copyOf(recruited));
        var active=city.getAttached(ACTIVE);
        if(active!=null)active.remove(p.id());
        remember(city, p.index(), false);
        npc.removeTag(VISITOR_TAG);
        npc.setCivicAge(p.age());
        return true;
    }

    private static String workplace(NapoliCivicLife.Job job) {
        if (job==NapoliCivicLife.Job.TEACHER) return "scuola";
        return switch(job.category) {
            case FOOD -> "ristorante"; case TRADE -> "negozio"; case BUILDING -> "fabbrica";
            case TRANSPORT -> "stazione"; case HEALTH -> "ospedale"; default -> "ufficio";
        };
    }

    private static String venue(Profile person,long time,long day) {
        if(CityProfessions.open(person.job(),time,day))return workplace(person.job());
        if(time<1500 || time>=18000)return "casa";
        return time>=13500?"discoteca":"mercato";
    }

    private static final Set<net.minecraft.world.level.block.Block> PAVING=Set.of(
            net.minecraft.world.level.block.Blocks.STONE, net.minecraft.world.level.block.Blocks.SMOOTH_STONE,
            net.minecraft.world.level.block.Blocks.POLISHED_ANDESITE, net.minecraft.world.level.block.Blocks.ANDESITE,
            net.minecraft.world.level.block.Blocks.STONE_BRICKS, net.minecraft.world.level.block.Blocks.POLISHED_DIORITE,
            net.minecraft.world.level.block.Blocks.POLISHED_DEEPSLATE, net.minecraft.world.level.block.Blocks.DEEPSLATE_TILES,
            net.minecraft.world.level.block.Blocks.COBBLESTONE, net.minecraft.world.level.block.Blocks.STONE_BRICK_STAIRS);

    static boolean street(ServerLevel city,BlockPos at){
        return city.hasChunkAt(at) && PAVING.contains(city.getBlockState(at.below()).getBlock())
                && NapoliResidentHomes.walkable(city,at) && city.canSeeSky(at);
    }

    private static final int[] HEIGHT_OFFSETS={0,1,-1,2,-2};
    private static final List<net.minecraft.core.Direction> DIRECTIONS=net.minecraft.core.Direction.Plane.HORIZONTAL.stream().toList();

    private static BlockPos pavement(ServerLevel city,int x,int z,int ground){
        for(int dy:HEIGHT_OFFSETS){
            var at=new BlockPos(x,ground+dy,z);
            if(street(city,at))return at;
        }
        return null;
    }

    // Follow consecutive sidewalk blocks; never aim through a wall or across a lawn.
    static boolean followSchedule(ServerLevel city,NapoliResident npc){
        if(!managed(npc))return false;
        if(!npc.getNavigation().isDone() || (npc.tickCount+npc.getId())%30!=0)return true;
        var start=npc.blockPosition();
        int heading=npc.getRandom().nextInt(4);
        var person=profile(city.getSeed(),(int)npc.getUUID().getLeastSignificantBits());
        var type=venue(person,NapoliBroadcast.time(city),NapoliBroadcast.day(city));
        var target=CityVenues.nearest(city,start,type,40);
        if(target!=null && start.distSqr(target)>25 && npc.getRandom().nextBoolean()){
            int dx=target.getX()-start.getX(),dz=target.getZ()-start.getZ();
            var towards=Math.abs(dx)>Math.abs(dz)?(dx>0?net.minecraft.core.Direction.EAST:net.minecraft.core.Direction.WEST)
                    :(dz>0?net.minecraft.core.Direction.SOUTH:net.minecraft.core.Direction.NORTH);
            heading=DIRECTIONS.indexOf(towards);
        }
        for(int i=0;i<4;i++){
            var dir=DIRECTIONS.get((heading+i)%4);
            var end=start;
            for(int step=0;step<10;step++){
                var next=pavement(city,end.getX()+dir.getStepX(),end.getZ()+dir.getStepZ(),end.getY());
                if(next==null)break;
                end=next;
            }
            if(start.distSqr(end)<9)continue;
            var path=npc.getNavigation().createPath(end,0);
            if(path!=null && path.canReach() && npc.getNavigation().moveTo(path,.95)){
                npc.setActivity(NapoliHouseholds.Activity.COMMUTE);
                break;
            }
        }
        return true;
    }

    private record Zone(int id,int window,BlockPos entrance) {}
    private static Zone zone(ServerPlayer viewer,int radius){
        int x=viewer.getBlockX(),z=viewer.getBlockZ();
        if(!NapoliAtlas.EXPANDED.contains(x,z))return null;
        var place=NapoliAtlas.nearest(x,z);
        var anchor=place.arrival();
        boolean close=PolicePatrols.horizontal(anchor,viewer.blockPosition())<=radius*radius;
        int cell=14*(1+Math.floorMod(Math.floorDiv(x,32)*137+Math.floorDiv(z,32),4096));
        return new Zone(NapoliAtlas.PLACES.indexOf(place),close?0:cell,
                close?anchor:new BlockPos(x,CityStreets.walkingHeight(x,z)+1,z));
    }

    private static BlockPos streetArrival(ServerLevel city,BlockPos center,int seat,int phase){
        // Spread the search through several blocks of the neighbourhood, even in the original city.
        for(int probe=0;probe<24;probe++){
            int n=seat*31+probe*17+phase*13;
            int x=center.getX()+Math.floorMod(n*13,57)-28;
            int z=center.getZ()+Math.floorMod(n*7+probe*probe,53)-26;
            if(!city.hasChunkAt(new BlockPos(x,center.getY(),z)))continue;
            var at=pavement(city,x,z,CityStreets.walkingHeight(x,z)+1);
            if(at!=null && clearArrival(city,at))return at;
        }
        var at=pavement(city,center.getX(),center.getZ(),center.getY());
        return at!=null && clearArrival(city,at)?at:null;
    }

    private static boolean clearArrival(ServerLevel city,BlockPos at){
        return ResidentArrival.unobserved(city,at) && city.getEntitiesOfClass(NapoliResident.class,new AABB(at).inflate(3,1,3)).isEmpty()
                && net.minecraft.core.Direction.Plane.HORIZONTAL.stream().anyMatch(dir->street(city,at.relative(dir)));
    }

    static void update(ServerLevel city,int freeSlots) {
        // Existing civic families take priority. A few new arrivals per second suffice for crowds.
        var viewers=city.players().stream().filter(p->!p.isSpectator()).toList();
        var active=city.getAttached(ACTIVE);
        if (active==null) { active=new HashSet<>(); city.setAttached(ACTIVE,active); }
        var config=CityLifeConfig.settings;
        int radius=config.virtualActivationRadius;
        active.removeIf(id -> !(city.getEntity(id) instanceof NapoliResident));
        if(viewers.isEmpty() || size()==0 || active.size()>=config.virtualResidentsMaximum)return;
        long day=NapoliBroadcast.day(city),time=NapoliBroadcast.time(city);
        int zones=NapoliAtlas.PLACES.size();
        int remaining = Math.min(config.maximumPopulation, size()) - city.getAttachedOrElse(ADMITTED, Set.of()).size();
        int budget=Math.min(CityLoading.pressure() ? 1 : 4,Math.min(remaining,Math.min(freeSlots,config.virtualResidentsMaximum-active.size())));
        if (budget <= 0) return;
        int first=Math.floorMod(city.getServer().getTickCount()/20,viewers.size());
        for(int i=0;i<viewers.size();i++) {
            var player=viewers.get((first+i)%viewers.size());
            if(budget==0)break;
            var zone=zone(player,radius);
            var sites=sites(city,player.blockPosition(),radius);
            if(zone==null && sites.isEmpty())continue;
            var entrance=zone==null?sites.getFirst().pos():zone.entrance();
            for(int seat=0;seat<14 && budget>0;seat++){
                boolean worker=!sites.isEmpty() && seat%4==1;
                Site site=worker?sites.get(Math.floorMod(day+seat/4,sites.size())):null;
                if(zone==null && !worker)continue;
                int index;
                if(worker){
                    long rotation=site.pos().asLong()+day+251L*(seat/4);
                    int sector=site.sector(), count=1+(ROSTER-1001-sector)/SECTORS.size();
                    int n=1000+sector+SECTORS.size()*Math.floorMod(rotation,count);
                    if(SECTORS.get(sector)==CityProfessions.Category.FOOD && (seat/4)%2==0)n=Math.floorMod(rotation,1000);
                    index=serviceIndex(n);
                }
                else if(seat%4!=3)index=passerIndex(Math.floorMod(zone.id()*1567L+zone.window()+day+251L*seat,ROSTER));
                else index=visitor(zone.id(),zones,size(),day,zone.window()+seat);
                if(!available(city,index) || city.getAttachedOrElse(ADMITTED,Set.of()).contains(index))continue;
                var profile=profile(city.getSeed(),index);
                if(active.contains(profile.id()) || CityJourneys.known(city,profile.id()))continue;
                if(time>=13500 && seat>=4)continue;
                int phase=city.getServer().getTickCount()/20;
                var center=worker?site.pos():seat==0?entrance:
                        new BlockPos(player.getBlockX(),CityStreets.walkingHeight(player.getBlockX(),player.getBlockZ())+1,player.getBlockZ());
                var at=streetArrival(city,center,seat,phase);
                if(at==null || at.distToCenterSqr(player.position())>=radius*radius || !HousingCapacity.canEnter(city,at,profile.id()))continue;
                var box=new AABB(at);
                int chunkX=(at.getX()>>4)<<4,chunkZ=(at.getZ()>>4)<<4;
                var chunkBox=new AABB(chunkX,city.getMinY(),chunkZ,chunkX+16,city.getMaxY()+1,chunkZ+16);
                if(city.getEntitiesOfClass(NapoliResident.class,chunkBox,VirtualPopulation::managed).size()>=config.virtualResidentsPerChunk)continue;
                if(city.getEntitiesOfClass(NapoliResident.class,box.inflate(96),n->managed(n)||NapoliCivicLife.profile(city,n.getUUID())!=null).size()>=config.visibleResidentsPerPlayer)continue;
                var npc=visitorEntity(city,profile,at,seat*45);
                if(city.addFreshEntity(npc)){active.add(profile.id());budget--;}
            }
        }
    }

    static NapoliResident visitorEntity(ServerLevel city,Profile profile,BlockPos at,float yaw) {
        var role=service(profile.index())?NapoliResident.Role.SHIFT_WORKER:NapoliResident.Role.PASSERBY;
        var npc=NapoliResident.create(city,role,at,yaw);
        npc.setUUID(profile.id());
        if(profile.index()>=CAPACITY)npc.setRosterLook(RosterAppearance.look(service(profile.index())?1:0,ordinal(profile.index())));
        npc.addTag(VISITOR_TAG);
        npc.setEmploymentAppearance(role,profile.appearance()%role.variants());
        npc.setCustomName(Component.literal(profile.name()));
        return npc;
    }

    private VirtualPopulation() {}
}
