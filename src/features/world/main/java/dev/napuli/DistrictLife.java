package dev.napuli;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.LevelChunk;

/** Six real households per district; legacy addresses remain stable when new lots are assigned. */
final class DistrictLife {
    private static final int FAMILIES_PER_DISTRICT = 6;
    private static final int LEGACY_FAMILY_SIZE = 4;
    private static final int LEGACY_SLOTS = FAMILIES_PER_DISTRICT * LEGACY_FAMILY_SIZE;
    private static final int SLOTS = LEGACY_SLOTS + FAMILIES_PER_DISTRICT;
    static final int MAX_DISTRICT_RESIDENTS = 19 * SLOTS;
    private static final String[] WOMEN = {"Anna","Carmela","Rosa","Lucia","Teresa","Giulia"};
    private static final String[] MEN = {"Antonio","Ciro","Gennaro","Salvatore","Marco","Luigi"};
    private static final String[] SURNAMES = {"Esposito","Russo","Romano","Ferrara","De Luca","Marino","Greco","Rizzo"};

    record District(String id,String name,NapoliAtlas.Place landmark,List<NapoliMergellina.House> homes,NapoliMergellina.House business){}
    private static final class Layout {
        static final List<District> ALL=layout();
        static final List<NapoliMergellina.House> HOMES=ALL.stream().flatMap(d->d.homes().stream()).toList();
        static final Map<String,District> BY_ID=ALL.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(District::id,d->d));
        static final Map<String,District> BY_HOME=ALL.stream().flatMap(d->d.homes().stream().map(h->Map.entry(h.id(),d))).collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey,Map.Entry::getValue));
        static final List<UUID> RESIDENT_IDS = java.util.stream.IntStream.range(0, SLOTS)
                .boxed().flatMap(slot -> ALL.stream().map(district -> identity(district, slot))).toList();
        static final List<String> RESIDENT_KEYS = RESIDENT_IDS.stream().map(UUID::toString).toList();
        static final List<UUID> LEGACY_WALKERS = NapoliAtlas.PLACES.stream().filter(place -> !place.original())
                .flatMap(place -> java.util.stream.IntStream.range(0, 2).mapToObj(slot -> UUID.nameUUIDFromBytes(
                        ("napuli:atlas-walker:" + place.id() + "/" + slot).getBytes(StandardCharsets.UTF_8))))
                .toList();
    }
    static List<District> districts(){return Layout.ALL;}
    static List<NapoliMergellina.House> homes(){return Layout.HOMES;}
    static final AttachmentType<Set<String>> SETTLED=AttachmentRegistry.<Set<String>>builder().persistent(Codec.STRING.listOf().xmap(Set::copyOf,List::copyOf)).buildAndRegister(Napuli.id("district_households_settled"));
    private static final AttachmentType<Set<String>> FITTED=AttachmentRegistry.<Set<String>>builder().persistent(Codec.STRING.listOf().xmap(Set::copyOf,List::copyOf)).buildAndRegister(Napuli.id("district_fitted_chunks"));
    private static final AttachmentType<Set<String>> EXTRA_FITTED=AttachmentRegistry.<Set<String>>builder().persistent(Codec.STRING.listOf().xmap(Set::copyOf,List::copyOf)).buildAndRegister(Napuli.id("district_extra_homes_v1"));
    private static final AttachmentType<Boolean> INTERIORS = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_interiors_v2"));
    // Older chunks store this flag alongside the revision. Only INTERIORS completes the current refit.
    private static final AttachmentType<Boolean> LEGACY_KITCHEN_STORAGE = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_kitchen_storage_v1"));
    static boolean additional(NapoliMergellina.House h){return h.id().startsWith("atlas_home_")&&!h.id().endsWith("_0")&&!h.id().endsWith("_1");}
    private static List<District> layout(){
        var anchors=new LinkedHashMap<String,NapoliAtlas.Place>();for(var p:NapoliAtlas.PLACES)if(!p.original())anchors.putIfAbsent(p.district(),p);
        var candidates = new ArrayList<BlockPos>();
        for (int x = -2040; x < 2030; x += 40) {
            for (int z = -800; z < 520; z += 40) {
                int hx = Math.floorDiv(x, 40) * 40 + 9, hz = Math.floorDiv(z, 40) * 40 + 9;
                if (NapoliExpansion.houseAllowed(hx, hz)) candidates.add(new BlockPos(hx, 64, hz));
            }
        }
        var used = new HashSet<BlockPos>();
        var result = new ArrayList<District>();
        for(var anchor:anchors.values()){
            var lots = reserveLots(candidates, used, anchor, 3);
            var houses=new ArrayList<NapoliMergellina.House>();NapoliMergellina.House business=null;
            for(int i=0;i<3;i++){var p=lots.get(i);var h=new NapoliMergellina.House((i==2?"atlas_shop_":"atlas_home_")+anchor.id()+"_"+i,(i==2?"Bottega di ":"Casa "+(i+1)+" · ")+anchor.district(),p.getX(),p.getZ(),0,Blocks.SMOOTH_SANDSTONE,22,24,3+Math.floorMod(Math.floorDiv(p.getX()-9,40)*31+Math.floorDiv(p.getZ()-9,40),3),1000+i);if(i==2)business=h;else houses.add(h);}
            result.add(new District(anchor.id(),anchor.district(),anchor,List.copyOf(houses),business));
        }
        // Allocate the extra lots only after ALL legacy lots, including shops, have been reserved.
        // Inserting them in the first pass would move every subsequent district in existing saves.
        for(int n=0;n<result.size();n++){
            var d=result.get(n);var houses=new ArrayList<>(d.homes());
            var lots = reserveLots(candidates, used, d.landmark(), 4);
            for(int i=0;i<4;i++){var p=lots.get(i);int slot=i+3;houses.add(new NapoliMergellina.House("atlas_home_"+d.id()+"_"+slot,"Casa "+slot+" · "+d.name(),p.getX(),p.getZ(),0,Blocks.SMOOTH_SANDSTONE,22,24,3+Math.floorMod(Math.floorDiv(p.getX()-9,40)*31+Math.floorDiv(p.getZ()-9,40),3),1000+slot));}
            result.set(n,new District(d.id(),d.name(),d.landmark(),List.copyOf(houses),d.business()));
        }
        return List.copyOf(result);
    }

    private static List<BlockPos> reserveLots(List<BlockPos> candidates, Set<BlockPos> used,
                                               NapoliAtlas.Place anchor, int count) {
        var selected = new ArrayList<BlockPos>(count + 1);
        var origin = anchor.arrival();
        for (var candidate : candidates) {
            if (used.contains(candidate)) continue;
            double distance = candidate.distSqr(origin);
            int index = selected.size();
            // Keep the original grid order for lots at the same distance.
            while (index > 0 && distance < selected.get(index - 1).distSqr(origin)) index--;
            if (index == count) continue;
            selected.add(index, candidate);
            if (selected.size() > count) selected.removeLast();
        }
        if (selected.size() < count) throw new IllegalStateException("No housing sites for " + anchor.id());
        used.addAll(selected);
        return selected;
    }
    static boolean resident(NapoliCivicLife.Citizen c){return district(c)!=null;}
    static District district(NapoliCivicLife.Citizen c){return c==null||!c.property().startsWith("atlas_home_")?null:Layout.BY_HOME.get(c.property());}
    static District byId(String id){return id==null?null:Layout.BY_ID.get(id);}
    static int floor(NapoliMergellina.House h){return h.id().startsWith("atlas_")?NapoliExpansion.legacyHeight(h.x()+11,h.z()+24)+1:64;}
    static UUID identity(District d,int slot){return UUID.nameUUIDFromBytes(("napuli:district:"+d.id()+":"+slot).getBytes(StandardCharsets.UTF_8));}
    static BlockPos work(NapoliCivicLife.Citizen c){var d=district(c);if(d==null)return null;var h=d.business();boolean service=c.profession()==NapoliCivicLife.Job.TEACHER||c.profession()==NapoliCivicLife.Job.DOCTOR;return new BlockPos(h.x()+(service?16:9),h.ground(),h.z()+(service?10:17));}
    static BlockPos shop(NapoliCivicLife.Citizen c){var d=district(c);return d==null?null:d.business().approach(2);}
    static District provider(ServerLevel city,NapoliCivicLife.Citizen c,boolean school){var census=NapoliCivicLife.census(city);if(census==null)return null;return census.people().stream().filter(p->resident(p)&&p.profession()==(school?NapoliCivicLife.Job.TEACHER:NapoliCivicLife.Job.DOCTOR)).min(Comparator.comparingDouble(p->work(p).distSqr(NapoliCivicLife.home(c)))).map(DistrictLife::district).orElse(null);}
    static BlockPos service(ServerLevel city,NapoliCivicLife.Citizen c,boolean school){var d=provider(city,c,school);return d==null?CityServices.place(school?"school":"doctor"):new BlockPos(d.business().x()+14,d.business().ground(),d.business().z()+14);}
    static NapoliAtlas.Place square(District d){return d.landmark().id().equals("nisida")?NapoliAtlas.find("scienza"):d.landmark();}
    static BlockPos destination(ServerLevel city,NapoliCivicLife.Citizen c,NapoliHouseholds.Activity action){return switch(action){case WORK->CityOccupations.kind(c).equals("courier")||CityOccupations.kind(c).equals("cleaner")?CityOccupations.target(city,c):work(c);case SHOP->shop(c);case SCHOOL,CARE->service(city,c,action==NapoliHouseholds.Activity.SCHOOL);case SOCIAL->CityCharacter.leisure(city,c);case PLAY,REST->square(district(c)).arrival();default->NapoliCivicLife.home(c);};}
    static int seed(ServerLevel city) {
        var census = NapoliCivicLife.census(city);
        var config = CityLifeConfig.settings;
        if (census == null || config.districtPopulation == 0 || census.people().size() >= config.maximumPopulation) return 0;
        int target = Math.min(config.districtPopulation, Layout.RESIDENT_IDS.size());
        var history = city.getAttachedOrElse(SETTLED, Set.of());
        if (history.containsAll(Layout.RESIDENT_KEYS.subList(0, target))) return 0;

        var people = new ArrayList<>(census.people());
        var existing = new HashMap<UUID, NapoliCivicLife.Citizen>();
        var occupants = new HashMap<String, Integer>();
        for (var person : people) {
            existing.put(person.id(), person);
            occupants.merge(person.property(), 1, Integer::sum);
        }
        var settled = new HashSet<>(history);
        var owners = new HashMap<>(city.getAttachedOrElse(NapoliProperties.OWNERS, Map.of()));
        var newLives = new HashMap<String, CitySimulation.Life>();
        var newJourneys = new HashMap<UUID, CityJourneys.Journey>();
        var partners = new HashMap<UUID, UUID>();
        int count = districts().size(), rate = config.daysPerYear;
        long day = NapoliBroadcast.day(city), now = city.getGameTime();
        for (int i = 0; i < target && people.size() < config.maximumPopulation; i++) {
            String key = Layout.RESIDENT_KEYS.get(i);
            UUID id = Layout.RESIDENT_IDS.get(i);
            if (settled.contains(key) || existing.containsKey(id)) continue;
            int slot = i / count, districtIndex = i % count;
            boolean extra = slot >= LEGACY_SLOTS;
            int family = extra ? slot - LEGACY_SLOTS : slot / LEGACY_FAMILY_SIZE;
            int member = extra ? LEGACY_FAMILY_SIZE : slot % LEGACY_FAMILY_SIZE;
            int firstParent = family * LEGACY_FAMILY_SIZE * count + districtIndex;
            UUID first = Layout.RESIDENT_IDS.get(firstParent);
            UUID second = Layout.RESIDENT_IDS.get(firstParent + count);
            var home = districts().get(districtIndex).homes().get(family);
            var owner = owners.get(home.id());
            if (owner != null && !owner.equals(first)) continue;
            if (CityProperty.playerBuiltInChunk(city, ChunkPos.containing(home.inside()))) continue;
            if (extra && (!livesAt(existing.get(first), home) || !livesAt(existing.get(second), home)
                    || occupants.getOrDefault(home.id(), 0) >= HousingCapacity.MAX_OCCUPANTS)) continue;

            int age = switch (member) { case 0 -> 34 + family * 4; case 1 -> 32 + family * 4;
                case 2 -> 12; case 3 -> 8; default -> 15; };
            boolean adult = member < 2;
            boolean woman = (districtIndex + slot) % 2 == 0;
            var names = woman ? WOMEN : MEN;
            int hash = Math.floorMod(id.hashCode(), 10000);
            var person = new NapoliCivicLife.Citizen(id, names[hash % names.length] + " " + SURNAMES[(hash / 7) % SURNAMES.length],
                    woman, day - (long) age * rate * (adult ? 1 : 2), adult ? 64 : 0,
                    initialJob(member, family, districtIndex), "", home.id(), adult ? "" : first.toString(),
                    false, adult ? 0 : rate * 2);
            people.add(person);
            existing.put(id, person);
            occupants.merge(home.id(), 1, Integer::sum);
            settled.add(key);
            if (member == 0) owners.putIfAbsent(home.id(), id);
            var life = CitySimulation.fresh(id).withNeeds(new CitySimulation.Needs(90, 95, 95, 80, 85, 90), 8, now, 0, 0);
            if (adult) partners.put(id, member == 0 ? second : first);
            else life = CitySimulation.withParents(life, first, second);
            newLives.put(key, life);
            var inside = home.inside();
            newJourneys.put(id, CityJourneys.plan(inside, inside, now, 95));
        }
        int added = people.size() - census.people().size();
        if (added == 0) return 0;
        for (int i = census.people().size(); i < people.size(); i++) {
            var person = people.get(i);
            var partner = partners.get(person.id());
            if (partner != null && existing.containsKey(partner))
                people.set(i, person.withHousehold(partner.toString(), person.property(), person.balance()));
        }
        var life = new HashMap<>(city.getAttachedOrElse(CitySimulation.LIFE, Map.of()));
        life.putAll(newLives);
        city.setAttached(CitySimulation.LIFE, Map.copyOf(life));
        CityJourneys.batch(city, () -> newJourneys.forEach((id, journey) -> CityJourneys.put(city, id, journey)));
        city.setAttached(NapoliCivicLife.CENSUS, new NapoliCivicLife.Census(census.day(), List.copyOf(people)));
        city.setAttached(SETTLED, Set.copyOf(settled));
        city.setAttached(NapoliProperties.OWNERS, Map.copyOf(owners));
        return added;
    }

    private static boolean livesAt(NapoliCivicLife.Citizen person, NapoliMergellina.House home) {
        return person != null && person.property().equals(home.id());
    }

    private static int initialJob(int member, int family, int district) {
        var job = switch (member) {
            case 0 -> switch (family) {
                case 0 -> NapoliCivicLife.Job.BAKER;
                case 1 -> NapoliCivicLife.Job.CARPENTER;
                case 2 -> NapoliCivicLife.Job.MERCHANT;
                case 3 -> NapoliCivicLife.Job.GARDENER;
                case 4 -> NapoliCivicLife.Job.FISHER;
                default -> NapoliCivicLife.Job.CARABINIERE;
            };
            case 1 -> switch ((district + family) % 4) {
                case 0 -> NapoliCivicLife.Job.TEACHER;
                case 1 -> NapoliCivicLife.Job.DOCTOR;
                case 2 -> NapoliCivicLife.Job.CLEANER;
                default -> NapoliCivicLife.Job.COURIER;
            };
            default -> null;
        };
        return job == null ? -1 : job.ordinal();
    }
    static boolean tick(NapoliResident npc,ServerLevel city,NapoliCivicLife.Citizen c,NapoliHouseholds.Activity action){
        if(!resident(c))return false;
        if(action==NapoliHouseholds.Activity.SHOP){var goal=shop(c);move(npc,city,goal);if(goal.distToCenterSqr(npc.position())<16)DistrictShops.shopResident(city,c);return true;}
        if(action==NapoliHouseholds.Activity.SCHOOL||action==NapoliHouseholds.Activity.CARE){if(provider(city,c,action==NapoliHouseholds.Activity.SCHOOL)==null)return false;var goal=service(city,c,action==NapoliHouseholds.Activity.SCHOOL);move(npc,city,goal);if(goal.distToCenterSqr(npc.position())<9){npc.getNavigation().stop();npc.setActivity(action==NapoliHouseholds.Activity.SCHOOL?NapoliHouseholds.Activity.STUDY:NapoliHouseholds.Activity.WAIT);npc.animate(action==NapoliHouseholds.Activity.SCHOOL?CityGestures.Gesture.WRITE:CityGestures.Gesture.SAD,50);if(action!=NapoliHouseholds.Activity.SCHOOL||c.age(NapoliBroadcast.day(city))<18)visit(city,c,40);}return true;}
        if(action==NapoliHouseholds.Activity.WORK){if(c.profession()==NapoliCivicLife.Job.BAKER)return CityOccupations.tick(npc,city,c);if(c.profession()==NapoliCivicLife.Job.CLEANER||c.profession()==NapoliCivicLife.Job.COURIER)return CityOccupations.tick(npc,city,c);var goal=work(c);move(npc,city,goal);if(goal.distToCenterSqr(npc.position())<9){npc.getNavigation().stop();npc.setActivity(action);npc.animate(c.profession()==NapoliCivicLife.Job.TEACHER?CityGestures.Gesture.TEACH:c.profession()==NapoliCivicLife.Job.DOCTOR?CityGestures.Gesture.EXAMINE:CityGestures.Gesture.WRITE,50);}return true;}
        if(action==NapoliHouseholds.Activity.SOCIAL||action==NapoliHouseholds.Activity.PLAY){var meeting=CityRelationships.socialDestination(city,c);var visiting=CitySimulation.visitingHouse(city,c);move(npc,city,visiting!=null?visiting.inside():meeting!=null?meeting:action==NapoliHouseholds.Activity.SOCIAL?CityCharacter.leisure(city,c):square(district(c)).arrival());return true;}
        return false;
    }
    private static void move(NapoliResident npc,ServerLevel city,BlockPos goal){npc.setActivity(NapoliHouseholds.Activity.COMMUTE);if(npc.isSleeping())npc.stopSleeping();CityMovement.stand(npc);CityDomestic.move(npc,localGoal(city,npc,goal));}
    static BlockPos localGoal(ServerLevel city,NapoliResident npc,BlockPos goal){
        var origin=CityLivingHomes.at(npc.blockPosition());
        if(origin!=null&&origin.id().startsWith("atlas_home_")&&!origin.contains(goal))
            return CityHomeStations.waypoint(npc,origin,origin.approach(1));
        if(goal.distToCenterSqr(npc.position())<40*40&&city.hasChunkAt(goal)){
            var direct=npc.getNavigation().createPath(goal,0);
            if(direct!=null&&direct.canReach())return goal;
        }
        // Follow the generated street grid and approach the destination's doorway from the frontage.
        var house=CityLivingHomes.at(goal);
        if(house!=null&&house.id().startsWith("atlas_home_")&&house.entrance().distToCenterSqr(npc.position())<32*32)return house.approach(1);
        var street=CityRoutes.between(npc.blockPosition(),goal);
        if(!street.isEmpty()){var first=street.getFirst();var next=street.size()>1?street.get(1):first;double dx=next.getX()-first.getX(),dz=next.getZ()-first.getZ(),length=Math.max(1,Math.hypot(dx,dz));double along=((npc.getX()-first.getX())*dx+(npc.getZ()-first.getZ())*dz)/length;double cross=Math.abs((npc.getX()-first.getX())*dz-(npc.getZ()-first.getZ())*dx)/length;var at=along>0&&cross<5||first.distToCenterSqr(npc.position())<6*6?next:first;if(city.hasChunkAt(at)){var path=npc.getNavigation().createPath(at,0);if(path!=null&&path.canReach())return at;}}
        double angle=Math.atan2(goal.getZ()-npc.getZ(),goal.getX()-npc.getX());BlockPos best=npc.blockPosition();double score=best.distSqr(goal);
        for(int turn:new int[]{0,1,-1,2,-2}){double a=angle+turn*Math.PI/4;int x=npc.getBlockX()+(int)Math.round(Math.cos(a)*12),z=npc.getBlockZ()+(int)Math.round(Math.sin(a)*12);var p=new BlockPos(x,CityStreets.walkingHeight(x,z)+1,z);if(!city.hasChunkAt(p)||p.distSqr(goal)>=score||!NapoliResidentHomes.walkable(city,p))continue;var path=npc.getNavigation().createPath(p,0);if(path!=null&&path.canReach()){best=p;score=p.distSqr(goal);}}return best;
    }
    private static void visit(ServerLevel city,NapoliCivicLife.Citizen c,int increment){
        boolean school=c.age(NapoliBroadcast.day(city))<18;var kind=school?"school":"doctor";var target=service(city,c,school);if(!CityJourneys.at(city,c,target,12))return;
        var staff=NapoliCivicLife.census(city).people().stream().filter(p->resident(p)&&p.profession()==(school?NapoliCivicLife.Job.TEACHER:NapoliCivicLife.Job.DOCTOR)&&work(p).distSqr(target)<24*24&&CityHabits.working(p,NapoliBroadcast.time(city),NapoliBroadcast.day(city))&&CityJourneys.at(city,p,work(p),12)&&CitySimulation.life(city,p.id()).health()>=45).findFirst().orElse(null);if(staff==null)return;
        var v=CityServices.book(city,c,kind);if(v.state().equals("completed")||city.getGameTime()-v.last()<increment)return;int progress=v.progress()+increment;boolean complete=progress>=(school?1200:160);if(complete&&!school&&CityOccupations.supply(city,"medicine")==0)return;
        CityServices.put(city,c.id(),new CityServices.Visit(kind,v.day(),v.booked(),v.due(),complete?"completed":"waiting",progress,staff.id().toString(),city.getGameTime()));
        if(complete){var l=CitySimulation.life(city,c.id());if(school)CitySimulation.put(city,c.id(),l.career(l.health(),l.reputation(),l.experience()+1,l.rank(),l.absences(),CitySimulation.memory(l,"Lezione nel quartiere: "+provider(city,c,true).name())));else{CityOccupations.supply(city,"medicine",CityOccupations.supply(city,"medicine")-1);CitySimulation.put(city,c.id(),l.career(Math.min(100,l.health()+25),l.reputation(),l.experience(),l.rank(),l.absences(),CitySimulation.memory(l,"Visita da "+staff.name())));if(c.balance()>=2){CityOccupations.money(city,c.id(),-2);CityOccupations.money(city,staff.id(),2);}}}
    }
    static void fit(ServerLevel city,LevelChunk chunk){
        if(CityLifeConfig.settings.preserveExistingMap||chunk.getAttachedOrElse(INTERIORS,false)
                ||NapoliExpansion.revision(chunk)<1||CityProperty.playerBuiltInChunk(city,chunk.getPos()))return;
        var chunkPos=chunk.getPos();
        String key=chunkPos.x()+"/"+chunkPos.z();
        boolean legacyDone=city.getAttachedOrElse(FITTED,Set.of()).contains(key);
        boolean extraDone=city.getAttachedOrElse(EXTRA_FITTED,Set.of()).contains(key);
        for (var home : CityLivingHomes.inChunk(chunk.getPos())) {
            if (!home.id().startsWith("atlas_home_")) continue;
            var fridge = CityLivingHomes.use(home, CityLivingHomes.Furniture.FRIDGE).block();
            if(!legacyDone||additional(home)&&!extraDone){
                furnish(city,chunk,home);
                if(legacyDone){
                    CityArchitecture.fitAddedHome(city,chunk,home);
                    NapoliHomeDecor.fitAddedHome(city,chunk,home);
                }
            }else if(ChunkPos.containing(fridge).equals(chunkPos)&&chunk.getBlockState(fridge).is(Blocks.CRAFTING_TABLE)
                    &&chunk.getBlockState(fridge.below()).isFaceSturdy(city,fridge.below(),Direction.UP)){
                install(city,chunk,fridge,CityLivingHomes.facing(CityLivingHomes.use(home,CityLivingHomes.Furniture.FRIDGE),
                        NapoliFurniture.FRIGORIFERO.defaultBlockState()),Blocks.CRAFTING_TABLE);
            }
        }
        if(!legacyDone)DistrictShops.fit(city,chunk);
        chunk.setAttached(INTERIORS,true);
        chunk.removeAttached(LEGACY_KITCHEN_STORAGE);
    }

    private static void furnish(ServerLevel city,LevelChunk chunk,NapoliMergellina.House home){
        for(var point:CityLivingHomes.points(home)){
            var pos=point.block();
            switch(point.furniture()){
                case BED -> {
                    Block block=CityBlocks.vanilla(point.room()==CityLivingHomes.Room.CHILD_BEDROOM?"light_blue_bed":"white_bed");
                    var state=block.defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH);
                    for(var foot:List.of(pos,pos.east())){
                        install(city,chunk,foot,state.setValue(BedBlock.PART,BedPart.FOOT));
                        install(city,chunk,foot.north(),state.setValue(BedBlock.PART,BedPart.HEAD));
                    }
                }
                case SHOWER -> {
                    if(ChunkPos.containing(pos).equals(chunk.getPos())&&chunk.getBlockState(pos).isAir()
                            &&chunk.getBlockState(pos.above()).isAir()
                            &&!CityProperty.playerPlaced(city,pos)&&!CityProperty.playerPlaced(city,pos.above()))
                        NapoliShower.place(city,pos);
                }
                default -> {
                    Block block=switch(point.furniture()){
                        case FRIDGE -> NapoliFurniture.FRIGORIFERO;
                        case STOVE -> Blocks.SMOKER;
                        case SINK -> NapoliFurniture.SINK;
                        case TOILET -> NapoliFurniture.WC;
                        case SOFA -> NapoliFurniture.DIVANO;
                        case TV -> CityBlocks.vanilla("black_concrete");
                        case DESK,TABLE -> NapoliFurniture.WORKTOP;
                        case WASHER -> NapoliFurniture.LAVATRICE;
                        case WARDROBE -> Blocks.BARREL;
                        default -> throw new IllegalStateException("Unsupported Atlas furniture "+point.furniture());
                    };
                    var state=CityLivingHomes.facing(point,block.defaultBlockState());
                    if(point.furniture()==CityLivingHomes.Furniture.FRIDGE)install(city,chunk,pos,state,Blocks.BARREL,Blocks.CRAFTING_TABLE);
                    else install(city,chunk,pos,state,block);
                }
            }
        }
        var prep=CityDomestic.point(home,1).block();
        install(city,chunk,prep,NapoliFurniture.WORKTOP.defaultBlockState(),Blocks.BARREL);
        var meal=CityDomestic.point(home,3).block();
        install(city,chunk,meal.below(),Blocks.OAK_FENCE.defaultBlockState());
        install(city,chunk,meal,Blocks.OAK_PRESSURE_PLATE.defaultBlockState());
        install(city,chunk,CityAtmosphere.lamp(home),Blocks.REDSTONE_LAMP.defaultBlockState());
    }

    private static void install(ServerLevel city,LevelChunk chunk,BlockPos pos,BlockState state,Block... replaceable){
        if(!ChunkPos.containing(pos).equals(chunk.getPos()))return;
        var old=chunk.getBlockState(pos);
        if(old==state||CityProperty.playerPlaced(city,pos))return;
        if(!old.isAir()){
            boolean matching=false;
            for(var block:replaceable)matching|=old.is(block);
            if(!matching)return;
        }
        if(old.getBlock()!=state.getBlock()&&chunk.getBlockEntity(pos) instanceof net.minecraft.world.Container storage
                &&!storage.isEmpty())return;
        city.setBlock(pos,state,Block.UPDATE_CLIENTS);
    }

    private static void retireDecorations(ServerLevel city) {
        for (var id : Layout.LEGACY_WALKERS) {
            var entity = city.getEntity(id);
            if (entity instanceof NapoliResident && NapoliCivicLife.profile(city, id) == null) entity.discard();
        }
    }

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 100 != 0) return;
            var city = server.getLevel(NapoliMap.LEVEL);
            if (city == null) return;
            seed(city);
            retireDecorations(city);
            var census = NapoliCivicLife.census(city);
            if (census == null) return;
            for (var citizen : census.people()) {
                if (!resident(citizen) || city.getEntity(citizen.id()) != null) continue;
                var activity = CitySimulation.activity(city, citizen, CitySimulation.life(city, citizen.id()), NapoliBroadcast.time(city));
                if (activity == NapoliHouseholds.Activity.CARE
                        || activity == NapoliHouseholds.Activity.SCHOOL && citizen.age(NapoliBroadcast.day(city)) < 18) {
                    visit(city, citizen, 100);
                }
            }
            if (city.players().isEmpty()) return;
            var visited = new LongOpenHashSet();
            var chunks = city.getChunkSource();
            for (var player : city.players()) {
                int playerX = player.getBlockX() >> 4;
                int playerZ = player.getBlockZ() >> 4;
                for (int x = playerX - 2; x <= playerX + 2; x++) {
                    for (int z = playerZ - 2; z <= playerZ + 2; z++) {
                        long key = ChunkPos.pack(x, z);
                        if (!visited.add(key)) continue;
                        var chunk = chunks.getChunkNow(x, z);
                        if (chunk == null) {
                            visited.remove(key);
                            continue;
                        }
                        fit(city, chunk);
                        NapoliFurniture.fit(city, chunk);
                        CityArchitecture.fit(city, chunk);
                        NapoliHomeDecor.fit(city, chunk);
                    }
                }
            }
        });
    }
    private DistrictLife(){}
}
