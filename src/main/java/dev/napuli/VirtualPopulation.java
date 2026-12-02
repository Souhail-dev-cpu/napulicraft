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
    private static final long NAMESPACE = 0x4e4150554c494350L;
    private static final String[] MEN = {"Ciro","Salvatore","Alessandro","Alfonso","Luigi","Pasquale","Mario","Carlo","Domenico","Luca","Vincenzo","Antonio"};
    private static final String[] WOMEN = {"Lucia","Teresa","Bianca","Maria","Rita","Imma","Rosa","Anna","Paola","Carmela","Elena","Chiara"};
    private static final String[] SURNAMES = {"Amodio","Romano","Russo","Marino","Coppola","De Luca","Ferrara","Greco","Vitale","Caruso","Rizzo","Amato","Gallo","Santoro","Bruno","Ricci","Esposito","Palmieri"};

    private static final AttachmentType<Set<Integer>> DECEASED = AttachmentRegistry.<Set<Integer>>builder()
            .persistent(Codec.intRange(0,CAPACITY-1).listOf().xmap(Set::copyOf,List::copyOf))
            .buildAndRegister(Napuli.id("demographic_deaths"));
    static final AttachmentType<Set<Integer>> SETTLED = AttachmentRegistry.<Set<Integer>>builder()
            .persistent(Codec.intRange(0,CAPACITY-1).listOf().xmap(Set::copyOf,List::copyOf))
            .buildAndRegister(Napuli.id("demographic_settled"));
    private static final AttachmentType<Set<UUID>> ACTIVE = AttachmentRegistry.create(Napuli.id("demographic_visitors"));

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
        return size()-city.getAttachedOrElse(SETTLED,Set.of()).stream().filter(i->i<size()).count()
                -city.getAttachedOrElse(DECEASED,Set.of()).stream().filter(i->i<size()).count();
    }
    static int active(ServerLevel city) { return city.getAttachedOrElse(ACTIVE,Set.of()).size(); }

    static Profile profile(long seed,int index) {
        if (index < 0 || index >= CAPACITY) throw new IllegalArgumentException("Invalid census index: "+index);
        var random = new SplittableRandom(seed ^ (index * 0x9e3779b97f4a7c15L));
        var names = random.nextBoolean() ? WOMEN : MEN;
        String name = names[random.nextInt(names.length)]+" "+SURNAMES[random.nextInt(SURNAMES.length)];
        return new Profile(index,new UUID(NAMESPACE,index),name,random.nextInt(18,76),random.nextInt(CityJobCatalogue.size()),
                random.nextInt(15,301),random.nextInt(NapoliResident.Role.PASSERBY.variants()/2)*2+(names == WOMEN ? 1 : 0));
    }

    static boolean managed(NapoliResident npc) { return npc.getUUID().getMostSignificantBits() == NAMESPACE && npc.entityTags().contains(VISITOR_TAG); }
    static void register() {
        ServerEntityEvents.ENTITY_UNLOAD.register((e,city)->{
            if (e instanceof NapoliResident n && managed(n) && city.hasAttached(ACTIVE)) city.getAttached(ACTIVE).remove(n.getUUID());
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e,source)->{
            if (e instanceof NapoliResident n && managed(n) && n.level() instanceof ServerLevel city) {
                var dead = new HashSet<>(city.getAttachedOrElse(DECEASED,Set.of()));
                dead.add((int)n.getUUID().getLeastSignificantBits());
                city.setAttached(DECEASED,Set.copyOf(dead));
            }
        });
    }

    // Strided cohorts partition the entire registry. Consecutive days expose consecutive windows.
    static int visitor(int zone,int zones,int capacity,long day,int seat) {
        if (zone < 0 || zone >= zones || zone >= capacity) return -1;
        int available=1+(capacity-1-zone)/zones;
        return zone+zones*Math.floorMod(Math.floorMod(day,available)*8L+seat,available);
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
        return index>=0 && index<size() && !city.getAttachedOrElse(DECEASED,Set.of()).contains(index)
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

    /** Physical visitors follow marked entrances only within the loaded, walkable neighbourhood. */
    static boolean followSchedule(ServerLevel city,NapoliResident npc) {
        if(!managed(npc))return false;
        if((npc.tickCount+npc.getId())%100!=0)return npc.hasAttached(DESTINATION);
        var where=npc.returnPost();
        var profile=profile(city.getSeed(),(int)npc.getUUID().getLeastSignificantBits());
        String type=venue(profile,NapoliBroadcast.time(city),NapoliBroadcast.day(city));
        var target=CityVenues.nearest(city,where,type,40);
        if(target==null) { npc.removeAttached(DESTINATION); return false; }
        npc.setAttached(DESTINATION,target);
        if(!city.hasChunkAt(target) || !HousingCapacity.canEnter(city,target,npc.getUUID()))return true;
        if(target.distToCenterSqr(npc.position())>9) {
            npc.setActivity(NapoliHouseholds.Activity.COMMUTE);
            npc.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,1.0);
        } else {
            npc.setActivity(switch(type) {
                case "casa" -> NapoliHouseholds.Activity.REST;
                case "mercato" -> NapoliHouseholds.Activity.SHOP;
                case "discoteca" -> NapoliHouseholds.Activity.SOCIAL;
                default -> NapoliHouseholds.Activity.WORK;
            });
        }
        return true;
    }

    private record Zone(int id,int window,BlockPos entrance) {}
    private static Zone zone(ServerPlayer viewer,int radius) {
        int x=viewer.getBlockX(),z=viewer.getBlockZ();
        if(!NapoliAtlas.EXPANDED.contains(x,z))return null;
        var places=NapoliAtlas.PLACES;
        var place=NapoliAtlas.nearest(x,z);
        var entrance=place.arrival();
        if(entrance.distToCenterSqr(viewer.position())<=radius*radius)return new Zone(places.indexOf(place),0,entrance);
        if(!NapoliExpansion.writable(x,z))return null;
        int gx=Math.floorDiv(x,40),gz=Math.floorDiv(z,40);
        int sx=gx*40+2,sz=gz*40+20;
        if(!NapoliExpansion.writable(sx,sz)||NapoliExpansion.water(sx,sz))return null;
        var sidewalk=new BlockPos(sx,NapoliExpansion.height(sx,sz)+1,sz);
        // Secondary streets display a different cohort from the same neighbourhood registry.
        int window=8*(1+Math.floorMod(gx*137+gz,4096));
        return new Zone(places.indexOf(place),window,sidewalk);
    }

    static void update(ServerLevel city,int freeSlots) {
        // Existing civic families take priority. A few new arrivals per second suffice for crowds.
        var viewers=city.players().stream().filter(p->!p.isSpectator()).toList();
        var active=city.getAttached(ACTIVE);
        if (active==null) { active=new HashSet<>(); city.setAttached(ACTIVE,active); }
        var config=CityLifeConfig.settings;
        int radius=config.virtualActivationRadius;
        int leaveRadius=radius+32;
        var chunkCounts=new HashMap<Long,Integer>();
        for(var id:List.copyOf(active)) {
            var e=city.getEntity(id);
            if (!(e instanceof NapoliResident)) { active.remove(id); continue; }
            long chunk=e.chunkPosition().pack();
            if (id.getLeastSignificantBits() >= size() || active.size()>config.virtualResidentsMaximum
                    || chunkCounts.getOrDefault(chunk,0)>=config.virtualResidentsPerChunk
                    || viewers.stream().noneMatch(p->p.distanceToSqr(e)<leaveRadius*leaveRadius)) {
                active.remove(id);
                e.discard();
            } else chunkCounts.merge(chunk,1,Integer::sum);
        }
        if(viewers.isEmpty() || size()==0 || active.size()>=config.virtualResidentsMaximum)return;
        long day=NapoliBroadcast.day(city),time=NapoliBroadcast.time(city);
        int zones=NapoliAtlas.PLACES.size();
        int budget=Math.min(2,Math.min(freeSlots,config.virtualResidentsMaximum-active.size()));
        int first=Math.floorMod(city.getServer().getTickCount()/20,viewers.size());
        for(int i=0;i<viewers.size();i++) {
            var player=viewers.get((first+i)%viewers.size());
            if(budget==0)break;
            var zone=zone(player,radius);
            if(zone==null)continue;
            var entrance=zone.entrance();
            for(int seat=0;seat<8 && budget>0;seat++){
                int index=visitor(zone.id(),zones,size(),day,zone.window()+seat);
                if(!available(city,index))continue;
                var profile=profile(city.getSeed(),index);
                if(active.contains(profile.id()) || CityJourneys.known(city,profile.id()))continue;
                String venue=venue(profile,time,day);
                if(time>=13500 && seat>=2)continue;
                var marker=CityVenues.nearest(city,entrance,venue,40);
                var desired=marker == null ? entrance.offset((seat%4)*2-3,0,(seat/4)*3-1) : marker;
                if(!city.hasChunkAt(desired) || desired.distToCenterSqr(player.position())>=radius*radius)continue;
                var at=CityJourneys.spawn(city,desired);
                if(at==null || !HousingCapacity.canEnter(city,at,profile.id()))continue;
                var box=new AABB(at);
                int chunkX=(at.getX()>>4)<<4,chunkZ=(at.getZ()>>4)<<4;
                var chunkBox=new AABB(chunkX,city.getMinY(),chunkZ,chunkX+16,city.getMaxY()+1,chunkZ+16);
                if(city.getEntitiesOfClass(NapoliResident.class,chunkBox,VirtualPopulation::managed).size()>=config.virtualResidentsPerChunk)continue;
                if(city.getEntitiesOfClass(NapoliResident.class,box.inflate(96)).size()>=config.visibleResidentsPerPlayer)continue;
                var npc=visitorEntity(city,profile,at,seat*45);
                if(city.addFreshEntity(npc)){active.add(profile.id());budget--;}
            }
        }
    }

    static NapoliResident visitorEntity(ServerLevel city,Profile profile,BlockPos at,float yaw) {
        var npc=NapoliResident.create(city,NapoliResident.Role.PASSERBY,at,yaw);
        npc.setUUID(profile.id());
        npc.addTag(VISITOR_TAG);
        npc.setEmploymentAppearance(NapoliResident.Role.PASSERBY,profile.appearance());
        npc.setCustomName(Component.literal(profile.name()));
        return npc;
    }

    private VirtualPopulation() {}
}
