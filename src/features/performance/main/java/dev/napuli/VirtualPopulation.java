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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;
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
            var entrance=c.street();
            if(entrance.distSqr(viewer)<radius*radius)result.add(new Site(entrance,i));
        }
        for(var pos:List.of(NapoliCast.PIZZERIA,NapoliMap.CAFE))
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
        boolean student() { return age < NapoliCivicLife.ADULT_AGE; }
        boolean retired() { return age >= CityLifeConfig.settings.retirementAge; }
        boolean female() { return (appearance & 1) != 0; }
        NapoliCivicLife.Job job() { return student() ? null : CityJobCatalogue.at(occupation).base(); }
        int balance(long day) {
            if (student()) return savings;
            // Compute settled wages and ordinary expenses in closed form for unobserved weeks.
            long elapsed=Math.clamp(day,0,10_000_000);
            if (retired()) return (int)Math.min(99999,savings+elapsed*(8-3));
            long workdays=CityProfessions.night(job())?elapsed:elapsed/7*5+Math.min(elapsed%7,5);
            long basicExpenses=job().wage*2L/3;
            return (int)Math.clamp(savings+workdays*job().wage-elapsed*basicExpenses,0,2_000_000);
        }
    }
    private static final AttachmentType<Profile> ACTIVE_PROFILE = AttachmentRegistry.create(Napuli.id("demographic_active_profile"));
    private static final EntityTypeTest<Entity, NapoliResident> RESIDENTS = EntityTypeTest.forClass(NapoliResident.class);
    static int size() { return CityLifeConfig.settings.virtualPopulation; }
    static int districtResidents() {
        var config = CityLifeConfig.settings;
        int detailed = Math.min(config.maximumPopulation, config.population + config.districtPopulation);
        return Math.clamp(config.simulatedPopulation - detailed, 0, config.virtualPopulation);
    }

    static long simulatedResidents(ServerLevel city) {
        var census = NapoliCivicLife.census(city);
        int residents = districtResidents();
        return (census == null ? 0 : census.people().size()) + residents
                - city.getAttachedOrElse(SETTLED, Set.of()).stream().filter(i -> i < residents).count()
                - city.getAttachedOrElse(DECEASED, Set.of()).stream().filter(i -> i < residents).count();
    }
    static long remaining(ServerLevel city) {
        return size()+(size()>0?2*ROSTER:0)-city.getAttachedOrElse(SETTLED,Set.of()).stream().filter(VirtualPopulation::enabled).count()
                -city.getAttachedOrElse(DECEASED,Set.of()).stream().filter(VirtualPopulation::enabled).count();
    }
    static int active(ServerLevel city) { return city.getAttachedOrElse(ACTIVE,Set.of()).size(); }

    static Profile profile(long seed,int index) {
        if (index < 0 || index >= END) throw new IllegalArgumentException("Invalid census index: "+index);
        var random = new SplittableRandom(seed ^ (index * 0x9e3779b97f4a7c15L));
        boolean female = random.nextBoolean();
        boolean pedestrian = index >= CAPACITY && !service(index);
        // The baked pedestrian outfits alternate between masculine and feminine silhouettes.
        if (pedestrian) female = (ordinal(index) & 1) != 0;
        var names = female ? WOMEN : MEN;
        String name = names[random.nextInt(names.length)]+" "+SURNAMES[random.nextInt(SURNAMES.length)];
        int age=random.nextInt(18,76);
        int occupation=random.nextInt(CityJobCatalogue.size());
        if(service(index)){
            int n=ordinal(index);
            var jobs=n<1000?FoodJobs.INDEX:Sectors.JOBS.get((n-1000)%SECTORS.size());
            occupation=jobs[(n<1000?n:(n-1000)/SECTORS.size())%jobs.length];
        }
        int savings = random.nextInt(150,4001);
        int appearance = random.nextInt(NapoliResident.Role.PASSERBY.variants()/2)*2+(female ? 1 : 0);
        if (pedestrian) {
            int cohort = random.nextInt(10);
            if (cohort < 3) {
                age = cohort == 0 ? random.nextInt(6,13) : random.nextInt(13,18);
                occupation = -1;
                savings = random.nextInt(1,21);
            } else if (cohort == 3) age = random.nextInt(65,90);
            name = StreetNames.choose(random, female, name);
        }
        return new Profile(index,new UUID(NAMESPACE,index),name,age,occupation,savings,appearance);
    }

    static boolean managed(NapoliResident npc) { return npc.getUUID().getMostSignificantBits() == NAMESPACE && npc.entityTags().contains(VISITOR_TAG); }
    static int originalLook(UUID id) {
        long index = id.getLeastSignificantBits();
        if (id.getMostSignificantBits() != NAMESPACE || index < CAPACITY || index >= END) return -1;
        return RosterAppearance.look(service((int)index) ? 1 : 0,ordinal((int)index));
    }

    private static void joinHousehold(NapoliResident npc,NapoliCivicLife.Citizen citizen,long day) {
        // A SHIFT_WORKER would keep intercepting clicks at the employment desk,
        // and a PASSERBY would stop following its timetable as soon as it sat down.
        var role = citizen.woman() ? NapoliResident.Role.CIVIC_WOMAN : NapoliResident.Role.CIVIC_MAN;
        npc.setEmploymentAppearance(role,citizen.profession()==null ? 11 : citizen.profession().category.ordinal());
        npc.setCivicAge(citizen.age(day));
    }
    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((e,city)->{
            if (e instanceof NapoliResident n && managed(n)) {
                n.setCivicAge(activeProfile(city,n).age());
                city.getAttachedOrCreate(ACTIVE, HashSet::new).add(n.getUUID());
                remember(city, (int)n.getUUID().getLeastSignificantBits(), true);
            } else if (e instanceof NapoliResident n && n.getUUID().getMostSignificantBits() == NAMESPACE
                    && (n.role() == NapoliResident.Role.SHIFT_WORKER || n.role() == NapoliResident.Role.PASSERBY)) {
                var citizen = NapoliCivicLife.profile(city,n.getUUID());
                if (citizen != null) joinHousehold(n,citizen,NapoliBroadcast.day(city));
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
        var p=activeProfile(city,resident);
        if (player.isShiftKeyDown()) {
            if (settle(city,resident,p)) CityConversation.talk(player,p.id(),"ciao");
            else NpcSpeech.say(player,resident,Component.literal("Al momento non trovo un alloggio libero."));
            return;
        }
        CityConversation.open(player,resident);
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
        var citizen=new NapoliCivicLife.Citizen(p.id(),p.name(),p.female(),
                day-(long)p.age()*CityLifeConfig.settings.daysPerYear,p.balance(day),p.student() || p.retired() ? -1 : p.job().ordinal(),"",home.id(),"",true);
        var updated=new ArrayList<>(census.people());
        updated.add(citizen);
        city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(census.day(),List.copyOf(updated)));
        if (citizen.profession() != null) CityJobCatalogue.remember(city,p.id(),CityJobCatalogue.at(p.occupation()));
        var recruited=new HashSet<>(city.getAttachedOrElse(SETTLED,Set.of()));
        recruited.add(p.index());
        city.setAttached(SETTLED,Set.copyOf(recruited));
        var active=city.getAttached(ACTIVE);
        if(active!=null)active.remove(p.id());
        remember(city, p.index(), false);
        npc.removeAttached(ACTIVE_PROFILE);
        npc.removeTag(VISITOR_TAG);
        joinHousehold(npc,citizen,day);
        var life = CitySimulation.life(city,citizen.id());
        CitySimulation.put(city,citizen.id(),life.withNeeds(life.needs(),life.food(),city.getGameTime(),life.water(),life.energy()));
        CityRelationships.event(city,citizen.id(),"home","Ho trovato casa a " + home.name() + ".",day,3);
        return true;
    }

    private static String workplace(NapoliCivicLife.Job job) {
        if (job==NapoliCivicLife.Job.TEACHER) return "scuola";
        return switch(job.category) {
            case FOOD -> "ristorante"; case TRADE -> "negozio"; case BUILDING -> "fabbrica";
            case TRANSPORT -> "stazione"; case HEALTH -> "ospedale"; default -> "ufficio";
        };
    }

    static String venue(Profile person,long time,long day) {
        if (person.student()) return time < 1000 || time >= 13000 ? "casa"
                : Math.floorMod(day,7) < 5 && time >= 2500 && time < 8000 ? "scuola" : "mercato";
        if (person.retired()) return time < 1500 || time >= 16500 ? "casa" : "mercato";
        if(CityProfessions.open(person.job(),time,day))return workplace(person.job());
        if(time<1500 || time>=18000)return "casa";
        return time>=13500?"discoteca":"mercato";
    }

    static boolean street(ServerLevel city,BlockPos at){
        return city.hasChunkAt(at) && CityStreets.paved(at.getX(),at.getZ()) && RealMap.get().surface(at.getX(),at.getZ())!=RealMap.ROAD && Math.abs(CityStreets.walkingHeight(at.getX(),at.getZ())+1-at.getY())<=1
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
        if ((npc.tickCount+npc.getId())%30!=0) return true;
        var start=npc.blockPosition();
        int heading=npc.getRandom().nextInt(4);
        var person=activeProfile(city,npc);
        var type=venue(person,NapoliBroadcast.time(city),NapoliBroadcast.day(city));
        if (type.equals("casa")) {
            var home = ShopHours.nearbyHome(npc.returnPost(), person.index());
            if (home.distToCenterSqr(npc.position()) <= 1.6) {
                npc.getNavigation().stop();
                npc.setActivity(NapoliHouseholds.Activity.REST);
            } else if (HousingCapacity.canEnter(city,home,npc.getUUID())) {
                npc.setActivity(NapoliHouseholds.Activity.COMMUTE);
                CityDomestic.move(npc,RealWay.step(start,home));
            }
            return true;
        }
        if (!npc.getNavigation().isDone()) return true;
        if (npc.activity()==NapoliHouseholds.Activity.REST && start.distSqr(npc.returnPost())>9) {
            CityDomestic.move(npc,RealWay.step(start,npc.returnPost()));
            return true;
        }
        var target=CityVenues.nearest(city,start,type,64);
        if (target!=null && start.distSqr(target)<=9) {
            npc.setActivity(person.student() && type.equals("scuola") ? NapoliHouseholds.Activity.SCHOOL :
                    type.equals("mercato") ? NapoliHouseholds.Activity.SHOP : NapoliHouseholds.Activity.WORK);
            return true;
        }
        if (target!=null && city.hasChunkAt(target) && HousingCapacity.canEnter(city,target,npc.getUUID())) {
            npc.setActivity(NapoliHouseholds.Activity.COMMUTE);
            CityDomestic.move(npc,RealWay.step(start,target));
            return true;
        }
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

    static void update(ServerLevel city, ResidentArrival.Limits limits) {
        // Existing civic families take priority. A few new arrivals per second suffice for crowds.
        var active = city.getAttached(ACTIVE);
        if (active != null) active.removeIf(id -> !(city.getEntity(id) instanceof NapoliResident));
        var config = CityLifeConfig.settings;
        int population = config.virtualPopulation;
        int residents = districtResidents();
        int slots = config.virtualResidentsMaximum - (active == null ? 0 : active.size());
        if (!limits.hasSpace() || slots <= 0 || population == 0) return;
        var viewers = limits.viewers();
        long day=NapoliBroadcast.day(city),time=NapoliBroadcast.time(city);
        int zones=NapoliAtlas.PLACES.size();
        var admitted = city.getAttachedOrElse(ADMITTED, Set.of());
        int remaining = Math.min(config.maximumPopulation, population) - admitted.size();
        int budget = Math.min(remaining, Math.min(limits.remaining(), slots));
        if (budget <= 0) return;
        budget = Math.min(budget, CityLoading.pressure() ? 1 : 4);
        if (active == null) active = city.getAttachedOrCreate(ACTIVE, HashSet::new);
        int radius = config.virtualActivationRadius;
        int phase = city.getServer().getTickCount() / 20;
        int first = Math.floorMod(phase, viewers.size());
        int seats = time >= 13500 ? 4 : 14;
        var nearbyResidents=new ArrayList<NapoliResident>();
        for(int i=0;i<viewers.size();i++) {
            var player=viewers.get((first+i)%viewers.size());
            if(budget==0)break;
            var zone=zone(player,radius);
            var sites=sites(city,player.blockPosition(),radius);
            if(zone==null && sites.isEmpty())continue;
            var entrance=zone==null?sites.getFirst().pos():zone.entrance();
            BlockPos sidewalk = null;
            for(int seat=0;seat<seats && budget>0;seat++){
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
                else if (seat % 4 == 2 && residents > zone.id())
                    index = visitor(zone.id(), zones, residents, day, zone.window() + seat);
                else if(seat%4!=3)index=passerIndex(Math.floorMod(zone.id()*1567L+zone.window()+day+251L*seat,ROSTER));
                else {
                    int visitor = visitor(zone.id(), zones, population - residents, day, zone.window() + seat);
                    if (visitor < 0) continue;
                    index = residents + visitor;
                }
                if (!available(city, index) || admitted.contains(index)) continue;
                var id = new UUID(NAMESPACE, index);
                if (active.contains(id) || CityJourneys.known(city, id)) continue;
                if (sidewalk == null && !worker && seat != 0)
                    sidewalk = new BlockPos(player.getBlockX(), CityStreets.walkingHeight(player.getBlockX(),
                            player.getBlockZ()) + 1, player.getBlockZ());
                var center = worker ? site.pos() : seat == 0 ? entrance : sidewalk;
                var at=streetArrival(city,center,seat,phase);
                if(at==null || at.distToCenterSqr(player.position())>=radius*radius
                        || !limits.allows(at, radius) || !HousingCapacity.canEnter(city,at,id))continue;
                int chunkX=(at.getX()>>4)<<4,chunkZ=(at.getZ()>>4)<<4;
                var chunkBox=new AABB(chunkX,city.getMinY(),chunkZ,chunkX+16,city.getMaxY()+1,chunkZ+16);
                nearbyResidents.clear();
                city.getEntities(RESIDENTS,chunkBox,VirtualPopulation::managed,nearbyResidents,config.virtualResidentsPerChunk);
                if(nearbyResidents.size()>=config.virtualResidentsPerChunk)continue;
                var person = profile(city.getSeed(), index);
                if (venue(person,time,day).equals("casa")) continue;
                var npc = visitorEntity(city, person, at, seat * 45);
                if (city.addFreshEntity(npc)) {
                    active.add(id);
                    limits.count(npc);
                    if (!limits.hasSpace()) return;
                    budget--;
                }
            }
        }
    }

    static NapoliResident visitorEntity(ServerLevel city,Profile profile,BlockPos at,float yaw) {
        var role=service(profile.index())?NapoliResident.Role.SHIFT_WORKER:NapoliResident.Role.PASSERBY;
        var npc=NapoliResident.create(city,role,at,yaw);
        npc.setUUID(profile.id());
        npc.setAttached(ACTIVE_PROFILE,profile);
        npc.setRosterLook(originalLook(profile.id()));
        npc.addTag(VISITOR_TAG);
        npc.setEmploymentAppearance(role,profile.appearance()%role.variants());
        npc.setCivicAge(profile.age());
        npc.setCustomName(Component.literal(profile.name()));
        return npc;
    }

    static Profile activeProfile(ServerLevel city,NapoliResident npc) {
        var cached=npc.getAttached(ACTIVE_PROFILE);
        if(cached!=null)return cached;
        var profile=profile(city.getSeed(),(int)npc.getUUID().getLeastSignificantBits());
        npc.setAttached(ACTIVE_PROFILE,profile);
        return profile;
    }

    private VirtualPopulation() {}
}
