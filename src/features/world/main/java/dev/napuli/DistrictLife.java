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

    record District(String id,String name,NapoliAtlas.Place landmark,List<NapoliMergellina.House> homes,RealPlaces.Shop business){}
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
    /** The shop keeps the number 2 that it had in older saves, so the register of who lives where stays valid. */
    private static List<District> layout(){
        var anchors=new LinkedHashMap<String,NapoliAtlas.Place>();for(var p:NapoliAtlas.PLACES)if(!p.original())anchors.putIfAbsent(p.district(),p);
        var result = new ArrayList<District>();
        for(var anchor:anchors.values()){
            var houses=new ArrayList<NapoliMergellina.House>();
            for(int slot:new int[]{0,1,3,4,5,6})houses.add(new NapoliMergellina.House("atlas_home_"+anchor.id()+"_"+slot,"Casa "+(slot<2?slot+1:slot)+" · "+anchor.district(),0));
            result.add(new District(anchor.id(),anchor.district(),anchor,List.copyOf(houses),RealPlaces.shop("atlas_shop_"+anchor.id()+"_2")));
        }
        return List.copyOf(result);
    }

    static boolean resident(NapoliCivicLife.Citizen c){return district(c)!=null;}
    static District district(NapoliCivicLife.Citizen c){return c==null||!c.property().startsWith("atlas_home_")?null:Layout.BY_HOME.get(c.property());}
    static District byId(String id){return id==null?null:Layout.BY_ID.get(id);}
    static UUID identity(District d,int slot){return UUID.nameUUIDFromBytes(("napuli:district:"+d.id()+":"+slot).getBytes(StandardCharsets.UTF_8));}
    static BlockPos work(NapoliCivicLife.Citizen c){var d=district(c);if(d==null)return null;var h=d.business();boolean service=c.profession()==NapoliCivicLife.Job.TEACHER||c.profession()==NapoliCivicLife.Job.DOCTOR;return service?h.inside():h.counter();}
    static BlockPos shop(NapoliCivicLife.Citizen c){var d=district(c);return d==null?null:d.business().inside();}
    static District provider(ServerLevel city,NapoliCivicLife.Citizen c,boolean school) {
        var census = NapoliCivicLife.census(city);
        if (census == null) return null;
        var home = NapoliCivicLife.home(c);
        var job = school ? NapoliCivicLife.Job.TEACHER : NapoliCivicLife.Job.DOCTOR;
        return census.people().stream().filter(p -> p.profession() == job && resident(p) && !p.id().equals(c.id())
                && CitySimulation.life(city,p.id()).health() >= 45 && !CityResidentSafety.absent(city,p.id())
                && !CityPublicOrder.jailed(city,p.id()))
                .min(Comparator.comparingDouble(p -> work(p).distSqr(home))).map(DistrictLife::district).orElse(null);
    }
    static BlockPos service(ServerLevel city,NapoliCivicLife.Citizen c,boolean school){var d=provider(city,c,school);return d==null?CityServices.place(school?"school":"doctor"):d.business().inside();}
    /** where the neighbourhood meets: for Bagnoli the pier, Nisida is too far out */
    static NapoliAtlas.Place square(District d){return d.id().equals("nisida")?NapoliAtlas.find("pontile"):d.landmark();}
    static BlockPos destination(ServerLevel city,NapoliCivicLife.Citizen c,NapoliHouseholds.Activity action){return switch(action){case WORK->CityOccupations.kind(c).equals("courier")||CityOccupations.kind(c).equals("cleaner")?CityOccupations.target(city,c):work(c);case SHOP->shop(c);case SCHOOL,CARE->service(city,c,action==NapoliHouseholds.Activity.SCHOOL);case SOCIAL->CityCharacter.leisure(city,c);case PLAY->square(district(c)).arrival();default->NapoliCivicLife.home(c);};}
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
        if (action == NapoliHouseholds.Activity.SCHOOL || action == NapoliHouseholds.Activity.CARE) {
            var district = provider(city, c, action == NapoliHouseholds.Activity.SCHOOL);
            if (district == null) return false;
            var goal = district.business().inside();
            move(npc, city, goal);
            if (goal.distToCenterSqr(npc.position()) < 9) {
                npc.getNavigation().stop();
                boolean student = action == NapoliHouseholds.Activity.SCHOOL && c.age(NapoliBroadcast.day(city)) < NapoliCivicLife.ADULT_AGE;
                npc.setActivity(student ? NapoliHouseholds.Activity.STUDY : NapoliHouseholds.Activity.WAIT);
                if (student || action == NapoliHouseholds.Activity.CARE) {
                    npc.animate(student ? CityGestures.Gesture.WRITE : CityGestures.Gesture.SAD, 50);
                    visit(city, c, action, district, 40);
                }
            }
            return true;
        }
        if(action==NapoliHouseholds.Activity.WORK){if(c.profession()==NapoliCivicLife.Job.BAKER)return CityOccupations.tick(npc,city,c);if(c.profession()==NapoliCivicLife.Job.CLEANER||c.profession()==NapoliCivicLife.Job.COURIER)return CityOccupations.tick(npc,city,c);var goal=work(c);move(npc,city,goal);if(goal.distToCenterSqr(npc.position())<9){npc.getNavigation().stop();npc.setActivity(action);npc.animate(c.profession()==NapoliCivicLife.Job.TEACHER?CityGestures.Gesture.TEACH:c.profession()==NapoliCivicLife.Job.DOCTOR?CityGestures.Gesture.EXAMINE:CityGestures.Gesture.WRITE,50);}return true;}
        if(action==NapoliHouseholds.Activity.SOCIAL||action==NapoliHouseholds.Activity.PLAY){var meeting=CityRelationships.socialDestination(city,c);var visiting=CitySimulation.visitingHouse(city,c);move(npc,city,visiting!=null?visiting.inside():meeting!=null?meeting:action==NapoliHouseholds.Activity.SOCIAL?CityCharacter.leisure(city,c):square(district(c)).arrival());return true;}
        return false;
    }
    private static void move(NapoliResident npc,ServerLevel city,BlockPos goal){npc.setActivity(NapoliHouseholds.Activity.COMMUTE);if(npc.isSleeping())npc.stopSleeping();CityMovement.stand(npc);CityDomestic.move(npc,localGoal(city,npc,goal));}
    static BlockPos localGoal(ServerLevel city,NapoliResident npc,BlockPos goal){return RealWay.step(npc.blockPosition(),goal);}
    static void visit(ServerLevel city, NapoliCivicLife.Citizen c, NapoliHouseholds.Activity action, District district, int increment) {
        boolean school = action == NapoliHouseholds.Activity.SCHOOL;
        if (district == null || !school && action != NapoliHouseholds.Activity.CARE) return;
        long day = NapoliBroadcast.day(city), clock = NapoliBroadcast.time(city);
        if (school && (c.age(day) < 3 || c.age(day) >= NapoliCivicLife.ADULT_AGE)) return;
        String kind = school ? "school" : "doctor";
        var target = district.business().inside();
        if (!CityServices.open(kind, clock, day) || !CityJourneys.at(city, c, target, 12)) return;
        var job = school ? NapoliCivicLife.Job.TEACHER : NapoliCivicLife.Job.DOCTOR;
        var staff = NapoliCivicLife.census(city).people().stream()
                .filter(p -> p.profession() == job && district(p) == district && !p.id().equals(c.id())
                        && CityServices.onDuty(city, p, kind, target)).findFirst().orElse(null);
        if (staff == null) return;
        var v = CityServices.book(city, c, kind);
        CityServices.advance(city, c, staff, v, increment, "Lezione nel quartiere di " + district.name());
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
                    visit(city, citizen, activity, provider(city, citizen, activity == NapoliHouseholds.Activity.SCHOOL), 100);
                }
            }
        });
    }
    private DistrictLife(){}
}
