package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;

/** The census remains authoritative when entities or their chunks are absent. */
final class CitySimulation {
    // Register persistent needs before any world attachments are decoded.
    static void register() {}

    record Needs(int hunger,int sleep,int hygiene,int fun,int social,int bladder) {
        static final Codec<Needs> CODEC=RecordCodecBuilder.create(i->i.group(
                Codec.INT.fieldOf("hunger").forGetter(Needs::hunger),Codec.INT.fieldOf("sleep").forGetter(Needs::sleep),
                Codec.INT.fieldOf("hygiene").forGetter(Needs::hygiene),Codec.INT.fieldOf("fun").forGetter(Needs::fun),
                Codec.INT.fieldOf("social").forGetter(Needs::social),Codec.INT.fieldOf("bladder").forGetter(Needs::bladder)).apply(i,Needs::new));
        int mood() { return (hunger+sleep+hygiene+fun+social)/5; }
        Needs change(int a,int b,int c,int d,int e,int f) { return new Needs(clamp(hunger+a),clamp(sleep+b),clamp(hygiene+c),clamp(fun+d),clamp(social+e),clamp(bladder+f)); }
    }
    record Life(Needs needs,int health,int reputation,int experience,int rank,int absences,int food,long last,
                String personality,Map<String,Integer> relations,List<String> memories,int water,int energy,long lastBirth) {
        static final Codec<Life> CODEC=RecordCodecBuilder.create(i->i.group(
                Needs.CODEC.fieldOf("needs").forGetter(Life::needs),Codec.INT.fieldOf("health").forGetter(Life::health),
                Codec.INT.fieldOf("reputation").forGetter(Life::reputation),Codec.INT.fieldOf("experience").forGetter(Life::experience),
                Codec.INT.fieldOf("rank").forGetter(Life::rank),Codec.INT.fieldOf("absences").forGetter(Life::absences),
                Codec.INT.fieldOf("food").forGetter(Life::food),Codec.LONG.fieldOf("last").forGetter(Life::last),
                Codec.STRING.fieldOf("personality").forGetter(Life::personality),Codec.unboundedMap(Codec.STRING,Codec.INT).fieldOf("relations").forGetter(Life::relations),
                Codec.STRING.listOf().fieldOf("memories").forGetter(Life::memories),Codec.INT.fieldOf("water").forGetter(Life::water),
                Codec.INT.fieldOf("energy").forGetter(Life::energy),Codec.LONG.fieldOf("lastBirth").forGetter(Life::lastBirth)).apply(i,Life::new));
        Life withNeeds(Needs n,int meals,long now,int newWater,int newEnergy) { return new Life(n,health,reputation,experience,rank,absences,meals,now,personality,relations,memories,newWater,newEnergy,lastBirth); }
        Life career(int hp,int rep,int xp,int grade,int missing,List<String> news) { return new Life(needs,hp,rep,xp,grade,missing,food,last,personality,relations,news,water,energy,lastBirth); }
    }
    static final AttachmentType<Map<String,Life>> LIFE=AttachmentRegistry.<Map<String,Life>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING,Life.CODEC)).buildAndRegister(Napuli.id("city_life"));
    private static final AttachmentType<Map<String,Life>> PENDING = AttachmentRegistry.create(Napuli.id("city_life_batch"));
    private static final String[] PERSONALITIES = {"socievole","tranquillo","ambizioso","creativo","sportivo"};
    static Life fresh(UUID id) { return new Life(new Needs(85,85,85,75,75,85),100,50,0,0,0,8,0,
            PERSONALITIES[Math.floorMod(id.hashCode(),PERSONALITIES.length)],Map.of(),List.of(),0,0,-100); }
    static Life savedLife(ServerLevel city, UUID id) {
        var pending = city.getAttached(PENDING);
        return (pending == null ? city.getAttachedOrElse(LIFE, Map.of()) : pending).get(id.toString());
    }
    static Life life(ServerLevel city,UUID id) {
        var saved = savedLife(city, id);
        return saved == null ? fresh(id) : saved;
    }
    static void put(ServerLevel city,UUID id,Life state) {
        var pending = city.getAttached(PENDING);
        if (pending != null) {
            pending.put(id.toString(), state);
            return;
        }
        var copy=new HashMap<>(city.getAttachedOrElse(LIFE,Map.of()));copy.put(id.toString(),state);city.setAttached(LIFE,Map.copyOf(copy));
    }
    /** Later decisions in the same simulation step see earlier changes without copying the census per citizen. */
    static void batch(ServerLevel city, Runnable work) {
        if (city.hasAttached(PENDING)) {
            work.run();
            return;
        }
        var states = new HashMap<>(city.getAttachedOrElse(LIFE, Map.of()));
        city.setAttached(PENDING, states);
        try {
            work.run();
            city.setAttached(LIFE, Map.copyOf(states));
        } finally {
            city.removeAttached(PENDING);
        }
    }
    private static int clamp(int n) { return Math.clamp(n,0,100); }
    static List<String> memory(Life l,String message) {
        var list=new ArrayList<>(l.memories());list.add(message);while(list.size()>6)list.removeFirst();return List.copyOf(list);
    }
    static void birth(ServerLevel city,UUID id,long day) {
        var l=life(city,id);put(city,id,new Life(l.needs(),l.health(),l.reputation(),l.experience(),l.rank(),l.absences(),l.food()-2,l.last(),l.personality(),l.relations(),memory(l,"Nascita in famiglia, giorno "+day),l.water(),l.energy(),day));
    }
    static void inherit(ServerLevel city,Map<UUID,NapoliCivicLife.Citizen> people,long day) {
        for(var id:List.copyOf(people.keySet())) {
            // Earlier deaths in this batch may have changed this person's estate.
            var deceased=people.get(id);
            if(CityResidentSafety.absent(city,id))continue;
            var l=life(city,deceased.id());
            if(l.health()>0&&deceased.age(day)<CityLifeConfig.settings.maximumAge)continue;
            var heirs=people.values().stream().filter(p->!p.id().equals(deceased.id())&&
                    (p.id().toString().equals(deceased.partner())||p.parents().equals(deceased.id().toString())||life(city,p.id()).relations().containsKey("parent:"+deceased.id()))).toList();
            var spouse=heirs.stream().filter(p->p.id().toString().equals(deceased.partner())).findFirst();
            if(spouse.isPresent())heirs=List.of(spouse.get());
            var owners=new HashMap<>(city.getAttachedOrElse(NapoliProperties.OWNERS,Map.of()));
            var transferTo=heirs.isEmpty()?null:heirs.getFirst().id();
            for(var entry:List.copyOf(owners.entrySet()))if(entry.getValue().equals(deceased.id())) {
                HouseGuests.clear(city,entry.getKey());
                if(transferTo==null)owners.remove(entry.getKey());else owners.put(entry.getKey(),transferTo);
            }
            city.setAttached(NapoliProperties.OWNERS,Map.copyOf(owners));
            CityHousingFinance.inherit(city,deceased.id(),transferTo);
            for(int i=0;i<heirs.size();i++) {
                var heir=people.get(heirs.get(i).id());
                int share=deceased.balance()/heirs.size()+(i==0?deceased.balance()%heirs.size():0);
                people.put(heir.id(),heir.withHousehold(heir.partner().equals(deceased.id().toString())?"":heir.partner(),
                        heir.property().isEmpty()?deceased.property():heir.property(),Math.min(99999,heir.balance()+share)));
                var memory=life(city,heir.id());put(city,heir.id(),memory.career(memory.health(),memory.reputation(),memory.experience(),memory.rank(),memory.absences(),memory(memory,"Eredità di "+deceased.name())));
                CityRelationships.loss(city,heir.id(),deceased,day);
            }
            put(city,deceased.id(),l.career(0,l.reputation(),l.experience(),l.rank(),l.absences(),memory(l,"Decesso, giorno "+day)));
            people.remove(deceased.id());
            var entity=city.getEntity(deceased.id());if(entity!=null)entity.discard();
        }
    }
    static void parentage(ServerLevel city,UUID child,UUID mother,UUID father) {
        put(city, child, withParents(life(city, child), mother, father));
    }
    static Life withParents(Life life, UUID first, UUID second) {
        var family = new HashMap<>(life.relations());
        family.put("parent:" + first, 100);
        family.put("parent:" + second, 100);
        return new Life(life.needs(), life.health(), life.reputation(), life.experience(), life.rank(),
                life.absences(), life.food(), life.last(), life.personality(), Map.copyOf(family),
                life.memories(), life.water(), life.energy(), life.lastBirth());
    }
    static Set<String> ancestors(ServerLevel city,NapoliCivicLife.Citizen c,Map<UUID,NapoliCivicLife.Citizen> people,int depth) {
        var ids=new HashSet<String>();if(depth==0)return ids;
        if(!c.parents().isEmpty())ids.add(c.parents());
        for(var key:life(city,c.id()).relations().keySet())if(key.startsWith("parent:"))ids.add(key.substring(7));
        for(var id:List.copyOf(ids)){var parent=people.get(UUID.fromString(id));if(parent!=null)ids.addAll(ancestors(city,parent,people,depth-1));}
        return ids;
    }
    static void relationships(ServerLevel city,Map<UUID,NapoliCivicLife.Citizen> people,long day) {
        // Use the current day's households and jobs, including moves and births since the saved census.
        var homes = new HashMap<String, List<NapoliCivicLife.Citizen>>();
        var jobs = new HashMap<Integer, List<NapoliCivicLife.Citizen>>();
        for (var c : people.values()) {
            if (!c.property().isEmpty()) homes.computeIfAbsent(c.property(), k -> new ArrayList<>()).add(c);
            if (c.job() >= 0) jobs.computeIfAbsent(c.job(), k -> new ArrayList<>()).add(c);
        }
        batch(city, () -> {
            for (var c : people.values()) {
                var life = life(city, c.id());
                var relations = new HashMap<>(life.relations());
                int change = life.needs().mood() < 25 && Math.floorMod(day + c.id().hashCode(), 4) == 0 ? -3 : 1;
                for (var other : homes.getOrDefault(c.property(), List.of())) {
                    if (!other.id().equals(c.id())) adjustRelation(relations, other.id(), change);
                }
                for (var other : jobs.getOrDefault(c.job(), List.of())) {
                    // Co-workers who also live together have already met today.
                    if (other.id().equals(c.id()) || !c.property().isEmpty() && c.property().equals(other.property())) continue;
                    adjustRelation(relations, other.id(), change);
                }
                put(city, c.id(), new Life(life.needs(), life.health(), life.reputation(), life.experience(),
                        life.rank(), life.absences(), life.food(), life.last(), life.personality(), Map.copyOf(relations),
                        life.memories(), life.water(), life.energy(), life.lastBirth()));
            }
        });
    }
    private static void adjustRelation(Map<String, Integer> relations, UUID other, int change) {
        var key = other.toString();
        relations.put(key, clamp(relations.getOrDefault(key, 50) + change));
    }
    static void encounter(ServerLevel city,UUID a,UUID b,long day){
        for(var pair:List.of(List.of(a,b),List.of(b,a))){
            var l=life(city,pair.getFirst());var relations=new HashMap<>(l.relations());String other=pair.getLast().toString();
            if(relations.getOrDefault("met:"+other,-1)>=(int)day)continue;
            relations.put("met:"+other,(int)day);relations.put(other,clamp(relations.getOrDefault(other,50)+2));
            put(city,pair.getFirst(),new Life(l.needs(),l.health(),l.reputation(),l.experience(),l.rank(),l.absences(),l.food(),l.last(),l.personality(),Map.copyOf(relations),l.memories(),l.water(),l.energy(),l.lastBirth()));
        }
    }
    static void update(ServerLevel city) {
        var census=NapoliCivicLife.census(city);if(census==null)return;
        long now=city.getGameTime(), time=NapoliBroadcast.time(city);
        var saved = city.getAttachedOrElse(LIFE, Map.of());
        Map<String, Life> states = null;
        Map<String, CityRoutines.Work> attendance = null;
        List<UUID> shoppers = null;
        int interval = CityLifeConfig.settings.needsIntervalTicks;
        for(var person:census.people()) {
            if(CityResidentSafety.absent(city,person.id()))continue;
            String key = person.id().toString();
            Life l = (states == null ? saved : states).get(key);
            if (now - (l == null ? 0 : l.last()) < interval) continue;
            if (l == null) l = fresh(person.id());
            if (states == null) states = new HashMap<>(saved);
            // Bounded elapsed steps; every resident is updated, without requesting any chunks.
            int elapsed=(int)Math.clamp((now-l.last())/interval,1,12);
            Needs n=l.needs().change(-3*elapsed,-2*elapsed,-2*elapsed,-2*elapsed,-elapsed,-3*elapsed);
            var action=activity(city,person,l,time);
            if (action == NapoliHouseholds.Activity.WORK) {
                if (attendance == null) attendance = new HashMap<>(city.getAttachedOrElse(CityRoutines.WORK, Map.of()));
                CityRoutines.attendance(city, person, attendance);
            }
            int food=l.food(),water=l.water(),energy=l.energy();
            if(food==0&&CityJourneys.at(city,person,NapoliCivicLife.home(person),12)) {
                if (CityTraces.takePantry(city,person.property())
                        || shareMeal(city,person,l,states)) food=1;
            }
            switch(action) {
                case EAT,COOK -> {
                    // Visible meals are completed by the kitchen state machine, never by a timer alone.
                    var entity=city.getEntity(person.id());
                    if((!(entity instanceof NapoliResident)||CityLivingHomes.find(person.property())==null)&&CityJourneys.at(city,person,NapoliCivicLife.home(person),12))
                        if(food>0) { n=n.change(35,0,0,3,5,0);food--; }
                }
                case SLEEP -> {
                    var entity=city.getEntity(person.id());
                    boolean resting=entity instanceof NapoliResident npc
                            ?npc.isSleeping()&&npc.getSleepingPos().filter(p->city.hasChunkAt(p)&&city.getBlockState(p).getBlock() instanceof BedBlock).isPresent()
                            :CityJourneys.at(city,person,NapoliCivicLife.home(person),12);
                    if(resting)n=n.change(0,35,0,0,0,0);
                }
                case WASH -> {if(!(city.getEntity(person.id()) instanceof NapoliResident)&&CityJourneys.at(city,person,NapoliCivicLife.home(person),12)){n=n.change(0,0,45,0,0,45);water++;energy++;CityTraces.soiled(city,person.property());}}
                case SHOP -> {
                    if (city.getEntity(person.id()) == null && CityJourneys.at(city, person,
                            DistrictLife.resident(person) ? DistrictLife.shop(person)
                                    : CityProfessions.Category.TRADE.site().offset(8, 0, 7), 8)) {
                        if (shoppers == null) shoppers = new ArrayList<>();
                        shoppers.add(person.id());
                    }
                }
                case MATCH,REST -> {if(!(city.getEntity(person.id()) instanceof NapoliResident)||CityLivingHomes.find(person.property())==null)n=n.change(0,0,0,20,15,0);}
                case PLAY -> n=n.change(0,0,0,20,15,0);
                case CARE -> {} // Treatment is completed by an available clinician, with medicine and a saved visit.
                default -> {}
            }
            if(!person.partner().isEmpty()) n=n.change(0,0,0,0,8,0);
            states.put(key,l.withNeeds(n,food,now,water,energy));
        }
        if (states != null) city.setAttached(LIFE, Map.copyOf(states));
        if (attendance != null) city.setAttached(CityRoutines.WORK, Map.copyOf(attendance));
        if (shoppers != null) for (var id : shoppers) {
            var person = NapoliCivicLife.profile(city, id);
            if (person != null) CityEconomy.shopResident(city, person);
        }
    }
    private static boolean shareMeal(ServerLevel city,NapoliCivicLife.Citizen child,Life life,Map<String,Life> states) {
        long day = NapoliBroadcast.day(city);
        if (child.property().isEmpty() || child.age(day) >= NapoliCivicLife.ADULT_AGE) return false;
        for (var adult : NapoliCivicLife.household(city,child.property())) {
            String key = adult.id().toString();
            if (adult.age(day) < NapoliCivicLife.ADULT_AGE || !(key.equals(child.parents())
                    || life.relations().containsKey("parent:"+key))) continue;
            var stock = states.get(key);
            if (stock == null) stock = fresh(adult.id());
            if (stock.food() <= 1) continue;
            states.put(key, stock.withNeeds(stock.needs(),stock.food()-1,stock.last(),stock.water(),stock.energy()));
            return true;
        }
        return false;
    }

    static NapoliHouseholds.Activity activity(ServerLevel city,NapoliCivicLife.Citizen c,Life l,long time) {
        return CityHabits.choose(city,c,l,time);
    }
    static NapoliCivicLife.Citizen daily(ServerLevel city,NapoliCivicLife.Citizen c,long day,int wage) {
        Life l=life(city,c.id());
        boolean scheduled=CityNightlife.vendor(c)||c.profession()!=null&&CityProfessions.open(c.profession(),CityProfessions.start(c.profession())+1,day-1);
        boolean working=scheduled&&wage>0&&l.health()>=45&&l.needs().sleep()>10&&!CityPublicOrder.jailed(city,c.id());
        var contract=CityJobCatalogue.activeContract(city,c.id());
        int performance=CityRoutines.performance(city,c.id(),day-1);
        // Bill private employers only for a shift attended at a real or simulated workplace.
        if(contract!=null)working=working&&contract.payable(day-1)&&performance>0;
        int xp=l.experience()+(working&&performance>=3?1:0),absence=working?0:l.absences()+(scheduled?1:0);
        int rank=l.rank();
        var memories=l.memories();
        if(working&&performance>=3&&l.health()>=70&&l.needs().sleep()>=40&&xp>=(rank+1)*14&&l.reputation()>=45) {
            int max=c.profession()==NapoliCivicLife.Job.CARABINIERE?7:3;
            boolean vacancy=NapoliCivicLife.census(city).people().stream().filter(p->p.job()==c.job()&&life(city,p.id()).rank()>l.rank()).count()<2;
            if(rank<max&&vacancy) {rank++;memories=memory(l,"Promozione al giorno "+day);}
        }
        int hp=clamp(l.health()+(l.needs().hunger()<15||l.needs().hygiene()<10?-8:2));
        int job=c.job();
        if(absence>=4&&job>=0) {if(contract!=null)CityJobCatalogue.suspend(city,c.id(),contract);job=-1;rank=0;memories=memory(l,"Licenziamento per assenze ripetute");}
        int earnings=0;
        if(working) {
            earnings=contract==null?wage+l.rank()*8:contract.wage();
            if(contract!=null) {
                CityJobCatalogue.paid(city,c.id(),contract,day-1);
                if(contract.remaining()==1)job=contract.previousJob();
            }
        }
        // whoever is short saves on everything but the shopping
        int purse=c.balance()+earnings,money=Math.clamp(Math.max(purse-NapoliCivicLife.LIVING,Math.min(purse,12)),0,99999);
        int food=l.food();
        if(food<6&&money>=2&&CityJourneys.get(city,c.id())==null) {int bought=CityEconomy.buyMeals(city,"mercato",6-food,money);money-=bought*2;food+=bought;}
        int utilities=(l.water()+l.energy())/8;
        if(utilities>0&&money>=utilities) money-=utilities;
        Life next=new Life(l.needs(),hp,clamp(l.reputation()+(working?1:-1)),xp,rank,absence,food,l.last(),l.personality(),l.relations(),memories,l.water()%8,l.energy()%8,l.lastBirth());
        put(city,c.id(),next);
        return c.withMoney(money,job);
    }
    static void tickEntity(NapoliResident npc,ServerLevel city) {
        var c=NapoliCivicLife.profile(city,npc.getUUID());
        if(c==null) { if(life(city,npc.getUUID()).health()==0)npc.discard();return; }
        double distance=city.players().stream().mapToDouble(p->p.distanceToSqr(npc)).min().orElse(Double.MAX_VALUE);
        int interval=distance<32*32?40:distance<80*80?160:600;
        if((npc.tickCount+npc.getId())%interval!=0)return;
        int age=c.age(NapoliBroadcast.day(city));npc.setCivicAge(age);
        if(npc.role().civic())npc.setCivicAppearance(c.profession()==NapoliCivicLife.Job.INFLUENCER?10:c.profession()==null?11:c.profession().category.ordinal());
        var l=life(city,c.id());var action=activity(city,c,l,NapoliBroadcast.time(city));npc.setActivity(action);
        if(CityConversation.hold(npc,city,c,action))return;
        CityHomeUse.prepare(npc,city,action);
        if(!CityHomeUse.handles(action)&&action!=NapoliHouseholds.Activity.SOCIAL)CityMovement.stand(npc);
        if(distance>=128*128)return;
        if(action!=NapoliHouseholds.Activity.CARE && CityTraces.carry(npc,city,c))return;
        if(CityMobility.commute(npc,city,c,destination(city,c,action)))return;
        if(action==NapoliHouseholds.Activity.SCHOOL && CityNeighborhood.schoolEscort(npc,city,c))return;
        if(action==NapoliHouseholds.Activity.SOCIAL && CityRelationships.visit(npc,city,c))return;
        if(action==NapoliHouseholds.Activity.WORK) {
            var workshop=CityPrivateWorkshop.worksite(city,c);
            if(workshop!=null) {
                if(!city.hasChunkAt(workshop))return;
                if(workshop.distToCenterSqr(npc.position())>4)npc.getNavigation().moveTo(workshop.getX()+.5,workshop.getY(),workshop.getZ()+.5,.9);
                else {
                    npc.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(c.profession().category.tool));
                    npc.swing(InteractionHand.MAIN_HAND,net.minecraft.world.item.component.SwingAnimation.DEFAULT);
                }
                return;
            }
        }
        if(CityNeighborhood.tick(npc,city,c,action))return;
        if(CityNightlife.tick(npc,city,c,action))return;
        if(DistrictCulture.resident(npc,city,c,action))return;
        if(DistrictLife.tick(npc,city,c,action))return;
        if(CityServices.tick(npc,city,c,action))return;
        if(CityOccupations.delivering(city,c)&&CityOccupations.tick(npc,city,c))return;
        if(CityPersonalGoals.move(npc,city,c))return;
        if(CityTraces.chores(npc,city,c,action))return;
        if(action==NapoliHouseholds.Activity.WORK&&CityServices.work(npc,city,c))return;
        if(action==NapoliHouseholds.Activity.WORK&&CityOccupations.tick(npc,city,c))return;
        var house=CityLivingHomes.find(c.property());
        // Older censuses may only have a temporary public lodging for this resident.
        if(house==null && c.property().isEmpty() && CityHomeUse.handles(action))house=CityLivingHomes.at(NapoliCivicLife.home(c));
        var visit = visitingHouse(city,c);
        if(visit!=null) {house=visit;var party=CityGatherings.attending(city,c.id());action=party!=null?(city.getGameTime()<party.starts()?NapoliHouseholds.Activity.SOCIAL:CityGatherings.hasMeal(city,c.id())?NapoliHouseholds.Activity.EAT:NapoliHouseholds.Activity.MATCH):NapoliBroadcast.time(city)<11600?NapoliHouseholds.Activity.EAT:NapoliHouseholds.Activity.MATCH;npc.setActivity(action);}
        BlockPos home=NapoliCivicLife.home(c);
        BlockPos target=home;
        if(action!=NapoliHouseholds.Activity.WORK&&action!=NapoliHouseholds.Activity.CARE&&action!=NapoliHouseholds.Activity.SLEEP
                &&action!=NapoliHouseholds.Activity.SCHOOL&&action!=NapoliHouseholds.Activity.SHOP&&action!=NapoliHouseholds.Activity.SOCIAL&&action!=NapoliHouseholds.Activity.CELEBRATE&&house!=null){
            if(CityArrivals.waitOutside(npc,city,house))return;
            if(DomesticMeals.act(city,npc,house,l.food()))return;
        }
        if(CityHomeUse.tick(npc,city,c,house,action))return;
        if(action==NapoliHouseholds.Activity.WORK&&c.profession()!=null) target=CityOccupations.workplace(c);
        else if(action==NapoliHouseholds.Activity.CARE)target=CityProfessions.Category.HEALTH.site().offset(8,0,7);
        else if(action==NapoliHouseholds.Activity.SCHOOL)target=CityServices.waiting(c,"school");
        else if(action==NapoliHouseholds.Activity.SHOP)target=CityProfessions.Category.TRADE.site().offset(8,0,7);
        else if(action==NapoliHouseholds.Activity.CELEBRATE)target=house==null?home.south(5):house.street();
        else if(house!=null) {
            if(!HousingCapacity.canEnter(city,house.inside(),npc.getUUID())) { CityArrivals.waitOutside(npc,city,house);return; }
            var furniture=switch(action) {case COOK,EAT->CityLivingHomes.Furniture.STOVE;case WASH->CityLivingHomes.Furniture.SHOWER;case CLEAN,DISHES->CityLivingHomes.Furniture.SINK;
                case SLEEP->CityLivingHomes.Furniture.BED;case STUDY->CityLivingHomes.Furniture.DESK;default->CityLivingHomes.Furniture.SOFA;};
            var point=CityLivingHomes.use(house,furniture);
            if(action==NapoliHouseholds.Activity.SLEEP&&age<NapoliCivicLife.ADULT_AGE)point=CityLivingHomes.points(house).stream().filter(p->p.room()==CityLivingHomes.Room.CHILD_BEDROOM).findFirst().orElse(point);
            target=point.stand();
            if(action==NapoliHouseholds.Activity.SLEEP) {
                BlockPos bed=CityBeds.choose(npc,city,house,point.block().east(c.woman()?1:0));
                if(bed==null){target=CityLivingHomes.use(house,CityLivingHomes.Furniture.SOFA).stand();npc.setActivity(NapoliHouseholds.Activity.REST);}
                else{
                    target=bed.relative(city.getBlockState(bed).getValue(BedBlock.FACING).getOpposite());
                    if(!npc.isSleeping()&&npc.blockPosition().distSqr(bed)<9)npc.startSleeping(bed);
                }
            }
            if(action==NapoliHouseholds.Activity.MATCH) {
                var tv=CityLivingHomes.use(house,CityLivingHomes.Furniture.TV).block();
                if(NapoliBroadcast.channel(city,tv)==NapoliBroadcast.Channel.OFF)npc.setActivity(NapoliHouseholds.Activity.REST);
                NapoliHouseholds.paintTelevision(city,tv);
                npc.getLookControl().setLookAt(tv.getX()+.5,tv.getY()+.5,tv.getZ()+.5);
            }
        }
        if(action!=NapoliHouseholds.Activity.SLEEP&&npc.isSleeping())npc.stopSleeping();
        if(action==NapoliHouseholds.Activity.SHOP&&target.distToCenterSqr(npc.position())<36)CityEconomy.shopResident(city,c);
        if(action==NapoliHouseholds.Activity.SOCIAL&&visit==null)target=CityCharacter.leisure(city,c);
        if((action==NapoliHouseholds.Activity.WORK||action==NapoliHouseholds.Activity.SCHOOL)&&target.distToCenterSqr(npc.position())>64)npc.setActivity(NapoliHouseholds.Activity.COMMUTE);
        target=CityRoutines.sheltered(city,npc,CityRoutines.localGoal(city,npc,target));
        if(!city.hasChunkAt(target))return;
        if(!CityMovement.beforeMove(npc,target))return;
        if(house!=null&&(action==NapoliHouseholds.Activity.MATCH||action==NapoliHouseholds.Activity.REST)&&target.distToCenterSqr(npc.position())<=2)
            CityMovement.sit(npc,CityLivingHomes.use(house,CityLivingHomes.Furniture.SOFA).block());
        if(target.distToCenterSqr(npc.position())>2&&!npc.isSleeping()) {
            var path=npc.getNavigation().createPath(target,0);
            if(path!=null&&path.canReach())npc.getNavigation().moveTo(path,CityGestures.pace(npc));
              else if(npc.getNavigation() instanceof ResidentNavigation navigation)navigation.moveSmart(target,CityGestures.pace(npc));
              else npc.getNavigation().stop();
        } else if(action==NapoliHouseholds.Activity.COOK||action==NapoliHouseholds.Activity.WASH)npc.swingForAttack(InteractionHand.MAIN_HAND);
        var tool=action==NapoliHouseholds.Activity.WORK&&c.profession()!=null?c.profession().category.tool
                :action==NapoliHouseholds.Activity.EAT?Items.BREAD:action==NapoliHouseholds.Activity.STUDY?Items.BOOK:Items.AIR;
        if(npc.getMainHandItem().getItem()!=tool)npc.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(tool));
    }
    static void describe(ServerPlayer p,NapoliCivicLife.Citizen c) {
        if (p.level().getEntity(c.id()) instanceof NapoliResident npc) NeighbourMemory.greet(p, npc);
        var l=life(p.level(),c.id());var n=l.needs();
        p.sendSystemMessage(Component.literal("Fame "+n.hunger()+" · Riposo "+n.sleep()+" · Igiene "+n.hygiene()+" · Divertimento "+n.fun()+" · Socialità "+n.social()+" · Umore "+n.mood()+" · Salute "+l.health()));
        p.sendSystemMessage(Component.literal("Personalità: "+l.personality()+" · Reputazione: "+l.reputation()+" · Scorte: "+l.food()+" pasti"));
        if(c.profession()!=null)p.sendSystemMessage(Component.literal(CityProfessions.rank(c.profession(),l.rank())+" · esperienza "+l.experience()+" giorni"));
        if(!l.memories().isEmpty())p.sendSystemMessage(Component.literal(l.memories().getLast()));
        var entity=p.level().getEntity(c.id());var observed=entity instanceof NapoliResident npc?npc.activity():activity(p.level(),c,l,NapoliBroadcast.time(p.level()));
        p.sendSystemMessage(Component.translatable("napuli.family."+observed.name().toLowerCase(java.util.Locale.ROOT)));
        CitySocial.open(p,c);
    }
    static BlockPos location(ServerLevel city,NapoliCivicLife.Citizen c) {
        return CityJourneys.position(city,c,destination(city,c));
    }
    static BlockPos destination(ServerLevel city,NapoliCivicLife.Citizen c) {
        return destination(city,c,activity(city,c,life(city,c.id()),NapoliBroadcast.time(city)));
    }
    private static BlockPos destination(ServerLevel city,NapoliCivicLife.Citizen c,NapoliHouseholds.Activity action) {
        if(action==NapoliHouseholds.Activity.CARE)
            return DistrictLife.resident(c) ? DistrictLife.service(city,c,false) : CityServices.waiting(c,"doctor");
        var cargo=CityTraces.cargo(city,c.id());if(cargo!=null){var h=CityLivingHomes.find(cargo.home());if(h!=null)return h.inside();}
        if(action==NapoliHouseholds.Activity.SCHOOL) {
            var child = c.age(NapoliBroadcast.day(city)) < NapoliCivicLife.ADULT_AGE ? c
                    : CityRelationships.escortedChild(city,c,NapoliBroadcast.time(city));
            if (child != null) return CityRelationships.school(city,child);
        }
        if(CityOccupations.delivering(city,c))return CityOccupations.target(city,c);
        if(action==NapoliHouseholds.Activity.SOCIAL) {
            var meeting=CityRelationships.socialDestination(city,c);if(meeting!=null)return meeting;
        }
        var visit=visitingHouse(city,c);if(visit!=null)return visit.inside();
        if(action==NapoliHouseholds.Activity.WORK) {
            var workshop=CityPrivateWorkshop.worksite(city,c);
            if(workshop!=null)return workshop;
        }
        var cultural=DistrictCulture.destination(city,c,action);if(cultural!=null)return cultural;
        if(DistrictLife.resident(c))return DistrictLife.destination(city,c,action);
        if(action==NapoliHouseholds.Activity.SOCIAL)return CityCharacter.leisure(city,c);
        if(action==NapoliHouseholds.Activity.WORK&&c.profession()!=null)return CityOccupations.kind(c).isEmpty()?CityOccupations.workplace(c):CityOccupations.target(city,c);
        if(action==NapoliHouseholds.Activity.SHOP)return CityProfessions.Category.TRADE.site().offset(8,0,7);
        return NapoliCivicLife.home(c);
    }
    static NapoliMergellina.House visitingHouse(ServerLevel city,NapoliCivicLife.Citizen c) {
        var scheduled=CityGatherings.visitingHome(city,c.id());if(!scheduled.isEmpty())return CityLivingHomes.find(scheduled);
        if(CityGatherings.departing(city,c.id()))return null;
        long time=NapoliBroadcast.time(city);
        if(time<10500||time>=16000||life(city,c.id()).health()<45||CityPublicOrder.jailed(city,c.id())
                ||c.profession()!=null&&CityProfessions.open(c.profession(),time,NapoliBroadcast.day(city)))return null;
        return CityLivingHomes.find(HouseGuests.visitingHome(city,c.id()));
    }
    private CitySimulation() {}
}
