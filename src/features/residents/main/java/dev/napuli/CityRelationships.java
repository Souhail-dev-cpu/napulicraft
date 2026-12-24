package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;

/** Household agreements, voluntary meetings and events whose effects last beyond one conversation. */
final class CityRelationships {
    record Agreement(long day,String cook,String washer,String shopper,String carer){static final Codec<Agreement> CODEC=RecordCodecBuilder.create(i->i.group(Codec.LONG.fieldOf("day").forGetter(Agreement::day),Codec.STRING.fieldOf("cook").forGetter(Agreement::cook),Codec.STRING.fieldOf("washer").forGetter(Agreement::washer),Codec.STRING.fieldOf("shopper").forGetter(Agreement::shopper),Codec.STRING.fieldOf("carer").forGetter(Agreement::carer)).apply(i,Agreement::new));}
    record Event(String kind,String detail,long day,long until){static final Codec<Event> CODEC=RecordCodecBuilder.create(i->i.group(Codec.STRING.fieldOf("kind").forGetter(Event::kind),Codec.STRING.fieldOf("detail").forGetter(Event::detail),Codec.LONG.fieldOf("day").forGetter(Event::day),Codec.LONG.fieldOf("until").forGetter(Event::until)).apply(i,Event::new));}
    record Meeting(UUID first,UUID second,BlockPos place,long starts,long ends,boolean settled){static final Codec<Meeting> CODEC=RecordCodecBuilder.create(i->i.group(UUIDUtil.CODEC.fieldOf("first").forGetter(Meeting::first),UUIDUtil.CODEC.fieldOf("second").forGetter(Meeting::second),BlockPos.CODEC.fieldOf("place").forGetter(Meeting::place),Codec.LONG.fieldOf("starts").forGetter(Meeting::starts),Codec.LONG.fieldOf("ends").forGetter(Meeting::ends),Codec.BOOL.fieldOf("settled").forGetter(Meeting::settled)).apply(i,Meeting::new));}
    static final AttachmentType<Map<String,Agreement>> AGREEMENTS=AttachmentRegistry.<Map<String,Agreement>>builder().persistent(Codec.unboundedMap(Codec.STRING,Agreement.CODEC)).buildAndRegister(Napuli.id("family_agreements"));
    static final AttachmentType<Map<String,List<Event>>> EVENTS=AttachmentRegistry.<Map<String,List<Event>>>builder().persistent(Codec.unboundedMap(Codec.STRING,Event.CODEC.listOf())).buildAndRegister(Napuli.id("personal_life_events"));
    static final AttachmentType<Map<String,Meeting>> MEETINGS=AttachmentRegistry.<Map<String,Meeting>>builder().persistent(Codec.unboundedMap(Codec.STRING,Meeting.CODEC)).buildAndRegister(Napuli.id("neighbor_meetings"));
    static final AttachmentType<Map<String,Long>> STRAIN=AttachmentRegistry.<Map<String,Long>>builder().persistent(Codec.unboundedMap(Codec.STRING,Codec.LONG)).buildAndRegister(Napuli.id("couple_strain"));
    static final AttachmentType<Map<String,String>> ADDRESSES=AttachmentRegistry.<Map<String,String>>builder().persistent(Codec.unboundedMap(Codec.STRING,Codec.STRING)).buildAndRegister(Napuli.id("family_last_address"));
    static Agreement agreement(ServerLevel city,NapoliCivicLife.Citizen c){
        if(c.property().isEmpty()||NapoliCivicLife.census(city)==null)return null;long day=NapoliBroadcast.day(city);var saved=city.getAttachedOrElse(AGREEMENTS,Map.of());var previous=saved.get(c.property());if(previous!=null&&previous.day()==day)return previous;var all=new HashMap<>(saved);
        var adults=NapoliCivicLife.household(city,c.property()).stream().filter(p->p.age(day)>=18&&CitySimulation.life(city,p.id()).health()>=45&&!CityPublicOrder.jailed(city,p.id())).sorted(Comparator.comparing(p->p.id().toString())).toList();if(adults.isEmpty())return null;
        var cook=adults.stream().filter(p->!CityHabits.working(p,11000,day)).max(Comparator.comparingInt((NapoliCivicLife.Citizen p)->CityHabits.cooking(city,p.id())).thenComparing(p->p.id().toString())).orElse(adults.getFirst());
        var other=adults.stream().filter(p->!p.id().equals(cook.id())).toList();var washer=other.isEmpty()?cook:other.get(Math.floorMod((int)day,other.size()));
        var shopper=adults.stream().filter(p->!CityHabits.working(p,9700,day)).findFirst().orElse(washer);
        var carer=adults.stream().filter(p->!CityNightlife.nightWorker(p)&&!CityHabits.working(p,2500,day)).findFirst()
                .orElseGet(()->adults.stream().filter(p->!CityNightlife.nightWorker(p)).findFirst().orElse(washer));
        var result=new Agreement(day,cook.id().toString(),washer.id().toString(),shopper.id().toString(),carer.id().toString());all.put(c.property(),result);city.setAttached(AGREEMENTS,Map.copyOf(all));return result;
    }
    static void event(ServerLevel city,UUID person,String kind,String detail,long day,int days){
        var all = new HashMap<>(city.getAttachedOrElse(EVENTS, Map.of()));
        recordEvent(city, all, person, kind, detail, day, days);
        city.setAttached(EVENTS, Map.copyOf(all));
    }

    private static void recordEvent(ServerLevel city, Map<String,List<Event>> all, UUID person,
                                    String kind, String detail, long day, int days) {
        var events = new ArrayList<>(all.getOrDefault(person.toString(), List.of()));
        if (events.stream().anyMatch(e -> e.kind().equals(kind) && e.day() == day)) return;
        events.add(new Event(kind, detail, day, day + days));
        while (events.size() > 8) events.removeFirst();
        all.put(person.toString(), List.copyOf(events));
        var life=CitySimulation.life(city,person);CitySimulation.put(city,person,life.career(life.health(),life.reputation(),life.experience(),life.rank(),life.absences(),CitySimulation.memory(life,detail)));
    }
    static String recent(ServerLevel city,UUID person,String kind){long day=NapoliBroadcast.day(city);return city.getAttachedOrElse(EVENTS,Map.of()).getOrDefault(person.toString(),List.of()).stream().filter(e->e.kind().equals(kind)&&e.until()>=day).reduce((a,b)->b).map(Event::detail).orElse("");}
    static void loss(ServerLevel city,UUID heir,NapoliCivicLife.Citizen deceased,long day){event(city,heir,"grief","Mi manca "+deceased.name()+". Per qualche giorno preferisco stare con la famiglia.",day,3);var l=CitySimulation.life(city,heir);CitySimulation.put(city,heir,l.withNeeds(l.needs().change(0,0,0,-15,-15,0),l.food(),l.last(),l.water(),l.energy()));}
    static void daily(ServerLevel city,Map<UUID,NapoliCivicLife.Citizen> people,long day){
        var strain=new HashMap<>(city.getAttachedOrElse(STRAIN,Map.of()));var addresses=new HashMap<>(city.getAttachedOrElse(ADDRESSES,Map.of()));
        var events = new HashMap<>(city.getAttachedOrElse(EVENTS, Map.of()));
        for(var c:List.copyOf(people.values())){
            int age = c.age(day);
            if (age > c.age(day - 1)) {
                String years = age == 1 ? "un anno" : age + " anni";
                recordEvent(city, events, c.id(), "birthday", "Oggi compio " + years
                        + ". Mi piacerebbe incontrare qualcuno davanti a casa.", day, 1);
            }
            String previous=addresses.put(c.id().toString(),c.property());
            if (previous != null && !c.property().isEmpty() && !previous.equals(c.property())) {
                var residence = CityLivingHomes.find(c.property());
                recordEvent(city, events, c.id(), "home", "Mi sono trasferito "
                        + (residence == null ? "in una nuova casa." : "a " + residence.name() + "."), day, 3);
            }
            if(c.partner().isEmpty()||c.id().toString().compareTo(c.partner())>0)continue;var partner=people.get(UUID.fromString(c.partner()));if(partner==null)continue;
            int a=CitySimulation.life(city,c.id()).relations().getOrDefault(partner.id().toString(),50),b=CitySimulation.life(city,partner.id()).relations().getOrDefault(c.id().toString(),50);String key=c.id()+"/"+partner.id();
            if(a>=25||b>=25){strain.remove(key);continue;}long began=strain.computeIfAbsent(key,k->day);if(day-began<3)continue;
            var leaver=partner;var home=CityLivingHomes.find(c.property());if(home!=null&&partner.id().equals(NapoliProperties.owner(city,home)))leaver=c;var staying=leaver.id().equals(c.id())?partner:c;
            String destination=CityLivingHomes.PUBLIC_HOMES.stream().filter(h->!h.id().equals(staying.property())&&HousingCapacity.reservedOccupants(city,h,people.values())<HousingCapacity.MAX_OCCUPANTS).map(NapoliMergellina.House::id).findFirst().orElse(leaver.property());
            people.put(leaver.id(),leaver.withHousehold("",destination,leaver.balance()));people.put(staying.id(),staying.withHousehold("",staying.property(),staying.balance()));
            recordEvent(city, events, leaver.id(), "separation", "Abbiamo deciso di vivere separati dopo diversi giorni difficili.", day, 4);
            recordEvent(city, events, staying.id(), "separation", "La nostra relazione è finita: sto cambiando le mie abitudini.", day, 4);
            strain.remove(key);
        }
        city.setAttached(EVENTS, Map.copyOf(events));
        city.setAttached(STRAIN,Map.copyOf(strain));
        city.setAttached(ADDRESSES,Map.copyOf(addresses));
    }
    static Meeting attending(ServerLevel city,UUID id) {
        long now = city.getGameTime();
        for (var m : city.getAttachedOrElse(MEETINGS,Map.of()).values()) {
            if (!m.settled() && now >= m.starts()-2000 && now < m.ends()
                    && (m.first().equals(id) || m.second().equals(id))) return m;
        }
        return null;
    }
    static BlockPos socialDestination(ServerLevel city,NapoliCivicLife.Citizen c) {
        var meeting = attending(city,c.id());
        if (meeting == null || !freeForMeeting(city,c,NapoliBroadcast.time(city))) return null;
        var other = NapoliCivicLife.profile(city,meeting.first().equals(c.id()) ? meeting.second() : meeting.first());
        return other != null && freeForMeeting(city,other,NapoliBroadcast.time(city)) ? meeting.place() : null;
    }
    private static boolean freeForMeeting(ServerLevel city,NapoliCivicLife.Citizen person,long time) {
        var life = CitySimulation.life(city,person.id());
        var needs = life.needs();
        return life.health() >= 45 && needs.sleep() >= 35 && needs.hunger() >= 35
                && needs.bladder() >= 30 && needs.hygiene() >= 40 && !CityServices.needsVisit(city,person)
                && !CityResidentSafety.absent(city,person.id()) && !CityPublicOrder.jailed(city,person.id())
                && !CityHabits.working(person,time,NapoliBroadcast.day(city))
                && recent(city,person.id(),"grief").isEmpty() && !CityEvents.danger(city)
                && CityTraces.cargo(city,person.id()) == null && !CityOccupations.delivering(city,person)
                && CitySimulation.visitingHouse(city,person) == null;
    }

    static UUID carer(ServerLevel city,NapoliCivicLife.Citizen child){var agreement=agreement(city,child);return agreement!=null?UUID.fromString(agreement.carer()):child.parents().isEmpty()?child.id():UUID.fromString(child.parents());}
    static NapoliCivicLife.Citizen escortedChild(ServerLevel city,NapoliCivicLife.Citizen adult,long time) {
        long day = NapoliBroadcast.day(city);
        if (time < 2200 || time > 4000 || Math.floorMod(day,7) >= 5 || adult.property().isEmpty()) return null;
        for (var child : NapoliCivicLife.household(city,adult.property())) {
            int age = child.age(day);
            if (age < 3 || age >= 12 || child.parents().isEmpty() || !carer(city,child).equals(adult.id())
                    || CityResidentSafety.absent(city,child.id()) || CityPublicOrder.jailed(city,child.id())) continue;
            var life = CitySimulation.life(city,child.id());
            if (CityHabits.choose(city,child,life,time) != NapoliHouseholds.Activity.SCHOOL) continue;
            if (!CityJourneys.at(city,child,school(city,child),7)) return child;
        }
        return null;
    }
    static BlockPos school(ServerLevel city,NapoliCivicLife.Citizen pupil) {
        return DistrictLife.resident(pupil) ? DistrictLife.service(city,pupil,true) : CityServices.waiting(pupil,"school");
    }
    private static void arrange(ServerLevel city,NapoliCivicLife.Census census,Map<String,Meeting> all,long day,long starts) {
        // At most one pair per district and one in the centre. Rotate the first
        // invitation so the order of the saved census never decides who gets to go.
        var groups = new LinkedHashMap<String,List<NapoliCivicLife.Citizen>>();
        var busy = new HashSet<UUID>();
        for (var meeting : all.values()) if (!meeting.settled() && meeting.ends() > city.getGameTime()) {
            busy.add(meeting.first());
            busy.add(meeting.second());
        }
        for (var c : census.people()) {
            if (c.age(day) < 12 || busy.contains(c.id()) || CityLivingHomes.find(c.property()) == null
                    || !freeForMeeting(city,c,12500)) continue;
            var district = DistrictLife.district(c);
            groups.computeIfAbsent(district == null ? "" : district.id(),k -> new ArrayList<>()).add(c);
        }
        for (var group : groups.values()) {
            Collections.rotate(group, -Math.floorMod(day, group.size()));
            group.sort(Comparator.comparing(c -> recent(city,c.id(),"birthday").isEmpty()));
            for (var c : group) {
                var home = CityLivingHomes.find(c.property());
                var relations = CitySimulation.life(city,c.id()).relations();
                boolean birthday = !recent(city,c.id(),"birthday").isEmpty();
                NapoliCivicLife.Citizen friend = null;
                int highest = -1;
                for (var other : group) {
                    if (c.id().equals(other.id())) continue;
                    boolean family = c.partner().equals(other.id().toString()) || other.parents().equals(c.id().toString())
                            || c.parents().equals(other.id().toString()) || !c.parents().isEmpty() && c.parents().equals(other.parents());
                    int affinity = relations.getOrDefault(other.id().toString(),50);
                    if (affinity < 60 && !(family && affinity >= 45) && !(birthday && c.property().equals(other.property()))) continue;
                    if (affinity <= highest || NapoliCivicLife.home(other).distSqr(home.street()) > 100*100
                            || CitySimulation.life(city,other.id()).relations().getOrDefault(c.id().toString(),50) < 40) continue;
                    friend = other;
                    highest = affinity;
                }
                if (friend != null) {
                    all.put(day+"/"+c.id(),new Meeting(c.id(),friend.id(),home.street(),starts,starts+2400,false));
                    break;
                }
            }
        }
    }

    static void tick(ServerLevel city) {
        var census = NapoliCivicLife.census(city);
        if (census == null) return;
        long now = city.getGameTime(), day = NapoliBroadcast.day(city), clock = NapoliBroadcast.time(city);
        var previous = city.getAttachedOrElse(MEETINGS,Map.of());
        var all = new HashMap<>(previous);
        all.values().removeIf(m -> now-m.ends() > 48000);
        for (var entry : all.entrySet()) {
            var m = entry.getValue();
            if (m.settled() || now < m.starts()) continue;
            var a = NapoliCivicLife.profile(city,m.first());
            var b = NapoliCivicLife.profile(city,m.second());
            boolean met = now < m.ends() && a != null && b != null && socialDestination(city,a) != null
                    && CityJourneys.at(city,a,m.place(),5) && CityJourneys.at(city,b,m.place(),5);
            if (met) {
                CitySimulation.encounter(city,a.id(),b.id(),day);
                for (var person : List.of(a,b)) {
                    var life = CitySimulation.life(city,person.id());
                    CitySimulation.put(city,person.id(),life.withNeeds(life.needs().change(0,0,0,10,15,0),
                            life.food(),life.last(),life.water(),life.energy()));
                    event(city,person.id(),"meeting","Ho passato del tempo con "+(person == a ? b.name() : a.name())+".",day,2);
                }
            }
            if (met || now >= m.ends()) entry.setValue(new Meeting(m.first(),m.second(),m.place(),m.starts(),m.ends(),true));
        }
        if (clock >= 8500 && clock < 11000 && all.keySet().stream().noneMatch(k -> k.startsWith(day+"/")))
            arrange(city,census,all,day,now+12500-clock);
        if (!all.equals(previous)) city.setAttached(MEETINGS,Map.copyOf(all));
    }
    static boolean visit(NapoliResident npc,ServerLevel city,NapoliCivicLife.Citizen c) {
        var target = socialDestination(city,c);
        if (target == null) return false;
        CityNeighborhood.leave(city,c.id());
        CityMovement.stand(npc);
        npc.setActivity(NapoliHouseholds.Activity.SOCIAL);
        CityDomestic.move(npc,CityRoutines.localGoal(city,npc,target));
        if (target.distToCenterSqr(npc.position()) < 16) {
            var m = attending(city,c.id());
            var other = city.getEntity(m.first().equals(c.id()) ? m.second() : m.first());
            if (other != null) npc.getLookControl().setLookAt(other,30,30);
        }
        return true;
    }
    static void register(){ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%200==0){var city=s.getLevel(NapoliMap.LEVEL);if(city!=null)tick(city);}});}
    private CityRelationships(){}
}
