package dev.napuli;

import java.util.*;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.BlockPos;

public final class CityVividGameTest {
    @GameTest public void dailyContactsMatchHouseholdsAndJobsAcrossTheWholeCensus(GameTestHelper h) {
        var city = h.getLevel();
        var saved = city.removeAttached(CitySimulation.LIFE);
        var people = new LinkedHashMap<UUID, NapoliCivicLife.Citizen>();
        try {
            for (int i = 0; i < 690; i++) {
                var id = new UUID(0, i + 1);
                var home = i % 11 == 0 ? "" : "family_" + i / 5;
                int job = i % 7 == 0 ? -1 : (i / 2) % 70;
                people.put(id, adult(id, false, home, 0, job));
            }
            var first = people.keySet().iterator().next();
            var other = UUID.randomUUID();
            CitySimulation.batch(city, () -> {
                CitySimulation.parentage(city, first, other, UUID.randomUUID());
                CitySimulation.relationships(city, people, 1);
                CitySimulation.relationships(city, people, 2);
                h.assertTrue(city.getAttached(CitySimulation.LIFE) == null,
                        "A nested update does not publish an intermediate census");
            });
            for (var c : people.values()) {
                var expected = new HashSet<String>();
                for (var peer : people.values()) {
                    if (c == peer) continue;
                    if ((!c.property().isEmpty() && c.property().equals(peer.property()))
                            || (c.job() >= 0 && c.job() == peer.job())) expected.add(peer.id().toString());
                }
                var relations = CitySimulation.life(city, c.id()).relations();
                h.assertTrue(relations.size() == expected.size() + (c.id().equals(first) ? 2 : 0)
                                && expected.stream().allMatch(id -> relations.getOrDefault(id, 0) == 52),
                        "Each colleague or housemate counts once per day, even with both roles");
            }
            h.assertTrue(CitySimulation.life(city, first).relations().get("parent:" + other) == 100,
                    "Daily updates retain family ties created in the same batch");
        } finally {
            restore(city, CitySimulation.LIFE, saved);
        }
        h.succeed();
    }

    @GameTest public void laterBirthCannotReplaceASiblingOrReuseAnArchivedIdentity(GameTestHelper h) {
        var city = h.getLevel();
        var census = city.removeAttached(NapoliCivicLife.CENSUS);
        var lives = city.removeAttached(CitySimulation.LIFE);
        var accounts = city.removeAttached(CityHousingFinance.ACCOUNTS);
        var events = city.removeAttached(CityRelationships.EVENTS);
        var addresses = city.removeAttached(CityRelationships.ADDRESSES);
        var strain = city.removeAttached(CityRelationships.STRAIN);
        var stocks = city.removeAttached(CityEconomy.STOCKS);
        try {
            UUID mother = UUID.randomUUID(), father = UUID.randomUUID();
            var a = adult(mother, true, "family_test", 0, 0).withHousehold(father.toString(), "family_test", 500);
            var b = adult(father, false, "family_test", 0, 1).withHousehold(mother.toString(), "family_test", 500);
            city.setAttached(NapoliCivicLife.CENSUS, new NapoliCivicLife.Census(0, List.of(a, b)));
            NapoliCivicLife.advance(city, 8);
            var family = NapoliCivicLife.census(city).people();
            h.assertTrue(family.size() == 4, "Both births were processed during the calendar jump");
            var older = family.get(2);
            var younger = family.get(3);
            var archived = CitySimulation.life(city, older.id());
            city.setAttached(NapoliCivicLife.CENSUS, new NapoliCivicLife.Census(8,
                    List.of(family.get(0), family.get(1), younger)));
            NapoliCivicLife.advance(city, 15);
            var updated = NapoliCivicLife.census(city).people();
            h.assertTrue(updated.size() == 4 && updated.get(2).id().equals(younger.id())
                    && updated.get(2).birth() == younger.birth() && updated.get(3).birth() == 15,
                    "The surviving sibling keeps its birthday and the newborn gets a new identity");
            h.assertTrue(NapoliCivicLife.profile(city, older.id()) == null
                    && archived.equals(CitySimulation.savedLife(city, older.id())), "An archived identity stays separate");
        } finally {
            restore(city, NapoliCivicLife.CENSUS, census);
            restore(city, CitySimulation.LIFE, lives);
            restore(city, CityHousingFinance.ACCOUNTS, accounts);
            restore(city, CityRelationships.EVENTS, events);
            restore(city, CityRelationships.ADDRESSES, addresses);
            restore(city, CityRelationships.STRAIN, strain);
            restore(city, CityEconomy.STOCKS, stocks);
        }
        h.succeed();
    }

    @GameTest public void birthdaysFollowTheSavedChildhoodRate(GameTestHelper h) {
        var city = h.getLevel();
        var saved = city.removeAttached(CitySimulation.LIFE);
        var events = city.removeAttached(CityRelationships.EVENTS);
        var addresses = city.removeAttached(CityRelationships.ADDRESSES);
        var strain = city.removeAttached(CityRelationships.STRAIN);
        try {
            int year = CityLifeConfig.settings.daysPerYear;
            var child = new NapoliCivicLife.Citizen(UUID.randomUUID(), "Lucia", true,
                    0, 0, -1, "", "public_0", "", false, 2 * year);
            var family = Map.of(child.id(), child);
            CityRelationships.daily(city, family, year);
            h.assertTrue(CitySimulation.life(city, child.id()).memories().isEmpty(),
                    "An adult year is only half of the child's first year");
            CityRelationships.daily(city, family, 2L * year);
            CityRelationships.daily(city, family, 2L * year);
            var memories = CitySimulation.life(city, child.id()).memories();
            h.assertTrue(memories.size() == 1 && memories.getFirst().contains("un anno"),
                    "The first birthday is remembered exactly once");
        } finally {
            restore(city, CitySimulation.LIFE, saved);
            restore(city, CityRelationships.EVENTS, events);
            restore(city, CityRelationships.ADDRESSES, addresses);
            restore(city, CityRelationships.STRAIN, strain);
        }
        h.succeed();
    }

    @GameTest public void pedestriansAndReturningPassengersShareLimitsAcrossViewers(GameTestHelper h) {
        var city = h.getLevel();
        var cfg = CityLifeConfig.settings;
        int local = cfg.visibleResidentsPerPlayer, global = cfg.visibleResidentsMaximum;
        var admitted = city.removeAttached(VirtualPopulation.ADMITTED);
        var census = city.removeAttached(NapoliCivicLife.CENSUS);
        var origin = h.absolutePos(new BlockPos(2, 2, 2));
        var pedestrian = VirtualPopulation.visitorEntity(city, VirtualPopulation.profile(city.getSeed(), 98), origin, 0);
        try {
            cfg.visibleResidentsPerPlayer = 1;
            cfg.visibleResidentsMaximum = 2;
            city.setAttached(NapoliCivicLife.CENSUS, new NapoliCivicLife.Census(0, List.of()));
            h.assertTrue(city.addFreshEntity(pedestrian), "The virtual pedestrian is present");
            HousingCapacityGameTest.withPlayers(h, 2, players -> {
                players.getFirst().snapTo(origin.getX() + 40.5, origin.getY(), origin.getZ() + .5, 90, 0);
                players.getLast().snapTo(origin.getX() + 140.5, origin.getY(), origin.getZ() + .5, 90, 0);
                var limits = new ResidentArrival.Limits(city);
                h.assertTrue(limits.remaining() == 1 && !limits.allows(origin.east(110), 64),
                        "The first player is full even though the spawn is far from the pedestrian");
                h.assertTrue(ResidentArrival.unobserved(city, origin.east(66)) && !CityMobility.mayRestore(city, origin.east(66)),
                        "A returning driver cannot bypass the pedestrian limit");
                h.assertTrue(limits.allows(origin.east(170), 64), "A distant player can still receive arrivals");
                var arrival = NapoliResident.create(city, NapoliResident.Role.CIVIC_MAN, origin.east(170), 0);
                limits.count(arrival);
                h.assertTrue(limits.remaining() == 0 && !limits.allows(origin.east(170), 64),
                        "A successful arrival consumes the last global place immediately");
            });
        } finally {
            pedestrian.discard();
            cfg.visibleResidentsPerPlayer = local;
            cfg.visibleResidentsMaximum = global;
            restore(city, VirtualPopulation.ADMITTED, admitted);
            restore(city, NapoliCivicLife.CENSUS, census);
        }
        h.succeed();
    }

    @GameTest public void residentsAndRotatingPatrolsHaveThreeDistinctRosters(GameTestHelper h) {
        var people=new HashSet<UUID>();
        for(int i=0;i<1000;i++){
            var passer=VirtualPopulation.profile(42,VirtualPopulation.CAPACITY+i);
            var worker=VirtualPopulation.profile(42,VirtualPopulation.CAPACITY+1000+i);
            h.assertTrue(people.add(passer.id()) && people.add(worker.id()),"Each civilian has a unique identity");
            h.assertTrue(worker.job().category==CityProfessions.Category.FOOD,"Service roster has food occupations");
        }
        var silhouettes=new HashSet<Integer>();
        for(int group=0;group<3;group++)for(int n=0;n<(group==2?50_000:100_000);n++){
            int look=RosterAppearance.look(group,n);
            h.assertTrue(look>=0 && look<RosterAppearance.TOTAL && silhouettes.add(RosterAppearance.texture(look)*100+RosterAppearance.faceShape(look)),"Unique visible face");
            if(group<2){
                int index=group==0?VirtualPopulation.passerIndex(n):VirtualPopulation.serviceIndex(n);
                h.assertTrue(VirtualPopulation.service(index)==(group==1) && VirtualPopulation.ordinal(index)==n,"Correct census slot");
            }
        }
        var sectors=new HashSet<CityProfessions.Category>();
        for(int n=1000;n<1020;n++)sectors.add(VirtualPopulation.profile(42,VirtualPopulation.serviceIndex(n)).job().category);
        h.assertTrue(sectors.size()==9,"Workers represent nine sectors");
        var officers=new HashSet<UUID>();
        int days=(50_000+PolicePatrols.zones().size()-1)/PolicePatrols.zones().size();
        for(var zone:PolicePatrols.zones())for(int day=0;day<days;day++)for(int slot=0;slot<2;slot++)
            officers.add(PolicePatrols.onDuty(zone,slot,day));
        h.assertTrue(officers.size()==50_000 && Collections.disjoint(people,officers),"Patrol shifts cover exactly 50000 officers");
        h.succeed();
    }

    @GameTest public void loadingPressureHasSeparateEntryAndRecoveryThresholds(GameTestHelper h) {
        h.assertTrue(!CityLoading.pressureAt(.79,false) && CityLoading.pressureAt(.80,false)
                && CityLoading.pressureAt(.75,true) && !CityLoading.pressureAt(.74,true)
                && !CityLoading.pressureAt(-1,true),"CPU pressure enters at 80%, recovers below 75% and tolerates missing measurements");
        h.succeed();
    }

    @GameTest public void demographicPopulationIsIndexedAndPartitionedAcrossDistricts(GameTestHelper h) {
        int count=VirtualPopulation.CAPACITY, zones=NapoliAtlas.PLACES.size();
        var last=VirtualPopulation.profile(447,count-1);
        h.assertTrue(last.equals(VirtualPopulation.profile(447,count-1)), "Reconstructing a distant resident keeps identity, occupation and appearance");
        h.assertTrue(!last.id().equals(VirtualPopulation.profile(447,0).id()),"Registry endpoints have independent identities");
        h.assertTrue(last.balance(0)==last.savings() && last.balance(7)>=last.balance(0)
                && last.balance(Long.MAX_VALUE)<=2_000_000,"Unloaded citizens settle a week of wages and expenses in constant time");
        var seen=new HashSet<Integer>();
        for(int zone=0;zone<zones;zone++)for(int day=0;day<2;day++)for(int seat=0;seat<14;seat++) {
            int index=VirtualPopulation.visitor(zone,zones,count,day,seat);
            h.assertTrue(index>=0 && index<count && seen.add(index),"Cohorts at different landmarks or on consecutive days cannot duplicate a visitor");
        }
        h.assertTrue(VirtualPopulation.visitor(2,zones,2,0,0)==-1 && VirtualPopulation.visitor(0,zones,0,0,0)==-1,
                "Lowering the configurable population introduces no ghost visitors");
        h.succeed();
    }

    @GameTest public void meetingAVirtualVisitorJoinsTheExistingCareerAndHouseholdSystems(GameTestHelper h) {
        var city=h.getLevel(); var before=city.getAttached(NapoliCivicLife.CENSUS);
        var settled=city.removeAttached(VirtualPopulation.SETTLED);
        var savedLives=city.removeAttached(CitySimulation.LIFE);
        var savedEvents=city.removeAttached(CityRelationships.EVENTS);
        var p=VirtualPopulation.profile(city.getSeed(),VirtualPopulation.size()-1);
        var npc=VirtualPopulation.visitorEntity(city,p,h.absolutePos(new BlockPos(1,2,1)),90);
        try {
            city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(0,List.of()));
            h.assertTrue(VirtualPopulation.managed(npc) && npc.shouldBeSaved(),"A visitor keeps its entity and position through chunk storage");
            h.assertTrue(VirtualPopulation.settle(city,npc,p),"The same visitor can become a permanent contact");
            var citizen=NapoliCivicLife.profile(city,p.id());
            h.assertTrue(citizen!=null && citizen.balance()==p.balance(NapoliBroadcast.day(city)) && citizen.profession()==(p.retired()?null:p.job())
                    && CityLivingHomes.find(citizen.property())!=null && !VirtualPopulation.managed(npc),
                    "The civic simulation retains their identity, savings, occupation and an existing dwelling");
            h.assertTrue(!VirtualPopulation.available(city,p.index()) && !VirtualPopulation.settle(city,npc,p) && NapoliCivicLife.census(city).people().size()==1,
                    "Repeated introductions cannot duplicate a household or reset its wallet");
            var worker=VirtualPopulation.profile(city.getSeed(),VirtualPopulation.serviceIndex(13));
            var recruit=VirtualPopulation.visitorEntity(city,worker,npc.blockPosition(),0);
            try {
                int look=recruit.rosterLook();
                h.assertTrue(recruit.role()==NapoliResident.Role.SHIFT_WORKER && VirtualPopulation.settle(city,recruit,worker),
                        "A familiar shift worker can move into an available home");
                h.assertTrue(recruit.role().civic() && look>=0 && recruit.rosterLook()==look
                        && CitySimulation.life(city,worker.id()).last()==city.getGameTime()
                        && CityDialogue.answer(city,NapoliCivicLife.profile(city,worker.id()),"stai").contains("Ho trovato casa"),
                        "A new neighbour keeps their face, joins ordinary dialogue and remembers the move");
            } finally { recruit.discard(); }
        } finally {
            npc.discard();
            restore(city,CitySimulation.LIFE,savedLives);
            restore(city,CityRelationships.EVENTS,savedEvents);
            if(before==null)city.removeAttached(NapoliCivicLife.CENSUS);else city.setAttached(NapoliCivicLife.CENSUS,before);
            if(settled==null)city.removeAttached(VirtualPopulation.SETTLED);else city.setAttached(VirtualPopulation.SETTLED,settled);
        }
        h.succeed();
    }

    @GameTest public void youngAndRetiredPassersFollowTheirLifeStage(GameTestHelper h) {
        var student=new VirtualPopulation.Profile(1,UUID.randomUUID(),"Carla",10,-1,8,1);
        var senior=new VirtualPopulation.Profile(2,UUID.randomUUID(),"Gino",CityLifeConfig.settings.retirementAge,1,50,0);
        h.assertTrue(VirtualPopulation.venue(student,5000,0).equals("scuola")
                && !VirtualPopulation.venue(student,5000,6).equals("scuola")
                && VirtualPopulation.venue(student,18000,0).equals("casa"),"Pupils have weekends and evenings off");
        h.assertTrue(VirtualPopulation.venue(senior,5000,0).equals("mercato")
                && VirtualPopulation.venue(senior,18500,0).equals("casa")
                && senior.balance(7)==85,"Pension and daily expenses continue without a work shift");
        h.succeed();
    }

    @GameTest(maxTicks=2400) public void twoViewersShareAPedestrianWhoStaysWhenNewArrivalsAreDisabled(GameTestHelper h) {
        var city=h.getLevel(); var venue=NapoliAtlas.find("duomo"); var arrival=venue.arrival();
        var forced=new HashSet<net.minecraft.world.level.ChunkPos>();
        var needed=new HashSet<net.minecraft.world.level.ChunkPos>();
        for(int dx:new int[]{-8,8})for(int dz:new int[]{-8,8}){
            var chunk=net.minecraft.world.level.ChunkPos.containing(arrival.offset(dx,0,dz));needed.add(chunk);
            if(city.setChunkForced(chunk.x(),chunk.z(),true))forced.add(chunk);
            city.getChunkAt(arrival.offset(dx,0,dz));
        }
        h.runBeforeTestEnd(()->forced.forEach(c->city.setChunkForced(c.x(),c.z(),false)));
        h.startSequence().thenWaitUntil(()->{
            for(var c:needed)h.assertTrue(city.areEntitiesActuallyLoadedAndTicking(c),"Wait for the visitor neighbourhood to load");
        }).thenExecute(()->{
            var saved=new HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
            var cfg=CityLifeConfig.settings; int maximum=cfg.virtualResidentsMaximum;
            var admitted=city.removeAttached(VirtualPopulation.ADMITTED);
            try {
                for(var at:BlockPos.betweenClosed(arrival.offset(-4,-1,-3),arrival.offset(4,1,3))){
                    saved.put(at.immutable(),city.getBlockState(at));
                    city.setBlock(at,at.getY()<arrival.getY()?net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()
                            :net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),2);
                }
                HousingCapacityGameTest.withPlayers(h,2,players->{
                    for(var player:players){
                        player.setPos(arrival.getX()+.5,arrival.getY(),arrival.getZ()-18.5);
                        player.setYRot(180);
                    }
                    cfg.virtualResidentsMaximum=1;
                    VirtualPopulation.update(city,new ResidentArrival.Limits(city));
                    var box=new net.minecraft.world.phys.AABB(arrival).inflate(9);
                    var arrivals=city.getEntitiesOfClass(NapoliResident.class,box,VirtualPopulation::managed);
                    h.assertTrue(arrivals.size()==1,"Nearby co-op players must see the same single physical representative");
                    var first=arrivals.getFirst().getUUID();
                    VirtualPopulation.update(city,new ResidentArrival.Limits(city));
                    h.assertTrue(VirtualPopulation.active(city)==1 && city.getEntity(first)!=null,"Subsequent scans keep the original representative");
                    cfg.virtualResidentsMaximum=0;
                    VirtualPopulation.update(city,new ResidentArrival.Limits(city));
                    h.assertTrue(VirtualPopulation.active(city)==1 && city.getEntity(first)==arrivals.getFirst(),
                            "Disabling new arrivals leaves the same physical pedestrian in the world");
                    cfg.virtualResidentsMaximum=1;
                    VirtualPopulation.update(city,new ResidentArrival.Limits(city));
                    h.assertTrue(city.getEntity(first)==arrivals.getFirst(),"Resuming arrivals does not duplicate that identity");
                });
            } finally {
                city.getEntitiesOfClass(NapoliResident.class,new net.minecraft.world.phys.AABB(arrival).inflate(9),
                        VirtualPopulation::managed).forEach(NapoliResident::discard);
                cfg.virtualResidentsMaximum=maximum;
                restore(city,VirtualPopulation.ADMITTED,admitted);
                saved.forEach((at,state)->city.setBlock(at,state,2));
            }
        }).thenSucceed();
    }

    @GameTest public void leavingAShopUsesTheDoorBeforeTurningTowardHome(GameTestHelper h){
        var city=h.getLevel();var unit=CityProfessions.Category.TRADE.unit();RealCityFixture.draw(city,unit);var npc=NapoliResident.spawn(city,NapoliResident.Role.PASSERBY,unit.at(8,2),0);npc.setNoAi(true);
        try{var home=CityLivingHomes.find("viva_7").inside();var exit=CityRoutines.localGoal(city,npc,home);h.assertTrue(exit.equals(unit.door()),"A shopper can temporarily walk away from home to get through the shop's door");h.assertTrue(CityJourneys.route(npc.blockPosition(),home).contains(exit),"The abstract journey uses the same exit as the physical actor");}finally{npc.discard();}h.succeed();
    }
    @GameTest public void gesturesDescribeDifferentPhysicalActions(GameTestHelper h){
        h.assertTrue(CityGestures.action(NapoliHouseholds.Activity.PREPARE)==CityGestures.Gesture.CHOP&&CityGestures.action(NapoliHouseholds.Activity.COOK)==CityGestures.Gesture.STIR,"Cutting and stirring have distinct animations");
        var npc=NapoliResident.spawn(h.getLevel(),NapoliResident.Role.PASSERBY,h.absolutePos(new BlockPos(1,2,1)),0);
        try{npc.setExpression(-4,150);npc.animate(CityGestures.Gesture.WAVE,60);h.assertTrue(npc.mood()==0&&npc.vitality()==100&&npc.gesture()==CityGestures.Gesture.WAVE,"Expressions are bounded and gestures are synchronized entity data");npc.setExpression(40,10);double tired=CityGestures.pace(npc);npc.setExpression(80,100);h.assertTrue(CityGestures.pace(npc)>tired,"Fatigue affects actual walking speed");}finally{npc.discard();}h.succeed();
    }
    @GameTest public void urgentNeedsCanChangeAPersonalSchedule(GameTestHelper h){
        var city = h.getLevel();
        var server = city.getServer();
        var source = server.createCommandSourceStack().withSuppressedOutput();
        long clock = city.getOverworldClockTime();
        try {
            server.getCommands().performPrefixedCommand(source, "time set 5000");
            var c = adult(UUID.randomUUID(), false, "public_0", NapoliBroadcast.day(city), NapoliCivicLife.Job.COOK.ordinal());
            var l = CitySimulation.fresh(c.id());
            h.assertTrue(CityHabits.choose(city,c,l,5000)==NapoliHouseholds.Activity.WORK,"A rested employed adult follows the work schedule");
            var hungry=l.withNeeds(new CitySimulation.Needs(5,80,80,70,70,80),8,l.last(),0,0);h.assertTrue(CityHabits.choose(city,c,hungry,5000)==NapoliHouseholds.Activity.EAT,"Acute hunger interrupts the usual work schedule");
            var exhausted=l.withNeeds(new CitySimulation.Needs(80,5,80,70,70,80),8,l.last(),0,0);h.assertTrue(CityHabits.choose(city,c,exhausted,5000)==NapoliHouseholds.Activity.SLEEP,"Exhaustion changes the plan instead of replaying a fixed timetable");
            h.assertTrue(CityHabits.offset(c.id())==CityHabits.offset(c.id())&&Math.abs(CityHabits.offset(c.id()))<=180,"Personal timing is reproducible across reloads");
        } finally {
            server.getCommands().performPrefixedCommand(source, "time set " + clock);
        }
        h.succeed();
    }
    @GameTest public void householdCookingUsesAbilityAndAvailability(GameTestHelper h){
        var city=h.getLevel();var census=city.removeAttached(NapoliCivicLife.CENSUS);var practice=city.removeAttached(CityHabits.PRACTICE);var agreements=city.removeAttached(CityRelationships.AGREEMENTS);long day=NapoliBroadcast.day(city);
        try{var man=adult(UUID.randomUUID(),false,"public_1",day,-1);var woman=adult(UUID.randomUUID(),true,"public_1",day,-1);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(day,List.of(man,woman)));city.setAttached(CityHabits.PRACTICE,Map.of(man.id().toString(),100));
            h.assertTrue(CityHabits.cook(city,woman,11000).equals(man.id()),"The most capable available adult cooks regardless of gender");
        }finally{restore(city,NapoliCivicLife.CENSUS,census);restore(city,CityHabits.PRACTICE,practice);restore(city,CityRelationships.AGREEMENTS,agreements);}h.succeed();
    }
    @GameTest public void aBakerReservesOneIngredientAndSettlesOneOutputAfterReload(GameTestHelper h){
        var city=h.getLevel();var stocks=city.removeAttached(CityEconomy.STOCKS);var tasks=city.removeAttached(CityOccupations.TASKS);var goals=city.removeAttached(CityPersonalGoals.GOALS);var id=UUID.randomUUID();
        try{CityEconomy.put(city,"forno",new CityEconomy.Stock(0,1,0,0,0));h.assertTrue(CityOccupations.reserveDough(city,id)&&CityOccupations.reserveDough(city,id)&&CityEconomy.stock(city,"forno").flour()==0,"Repeated task ticks cannot take another ingredient for the same dough");
            var saved=CityOccupations.Task.CODEC.encodeStart(JsonOps.INSTANCE,CityOccupations.task(city,id)).getOrThrow();var t=CityOccupations.Task.CODEC.parse(JsonOps.INSTANCE,saved).getOrThrow();CityOccupations.put(city,id,new CityOccupations.Task(t.kind(),2,120,t.cargo(),t.recipient(),t.last()));
            h.assertTrue(CityOccupations.finishBread(city,id)&&!CityOccupations.finishBread(city,id)&&CityEconomy.stock(city,"forno").bread()==1,"A completed batch produces exactly one loaf even if settlement is replayed");
        }finally{restore(city,CityEconomy.STOCKS,stocks);restore(city,CityOccupations.TASKS,tasks);restore(city,CityPersonalGoals.GOALS,goals);}h.succeed();
    }
    @GameTest public void directionsRequireAnActualDatedSighting(GameTestHelper h){
        var city=h.getLevel();var old=city.removeAttached(CityDialogue.SIGHTINGS);var speaker=UUID.randomUUID();var subject=UUID.randomUUID();
        try{h.assertTrue(CityDialogue.where(city,speaker,subject).startsWith("Non lo so"),"The speaker cannot retrieve another citizen's live location from the census");CityDialogue.remember(city,speaker,subject,new BlockPos(-417,64,-28),"WORK");
            h.assertTrue(CityDialogue.where(city,speaker,subject).contains("Ho visto")&&CityDialogue.where(city,speaker,subject).contains("potrebbe essersi spostato")&&CityDialogue.where(city,UUID.randomUUID(),subject).startsWith("Non lo so"),"The dated report belongs only to its observer and acknowledges uncertainty");
        }finally{restore(city,CityDialogue.SIGHTINGS,old);}h.succeed();
    }
    @GameTest public void aPersistentCoupleConflictNeedsSeveralDaysBeforeSeparation(GameTestHelper h){
        var city=h.getLevel();var lives=city.removeAttached(CitySimulation.LIFE);var strain=city.removeAttached(CityRelationships.STRAIN);var events=city.removeAttached(CityRelationships.EVENTS);var addresses=city.removeAttached(CityRelationships.ADDRESSES);long day=NapoliBroadcast.day(city);
        try{var a=adult(UUID.randomUUID(),false,"public_2",day,-1);var b=adult(UUID.randomUUID(),true,"public_2",day,-1);a=a.withHousehold(b.id().toString(),a.property(),100);b=b.withHousehold(a.id().toString(),b.property(),100);var people=new LinkedHashMap<UUID,NapoliCivicLife.Citizen>();people.put(a.id(),a);people.put(b.id(),b);
            for(var pair:List.of(List.of(a,b),List.of(b,a))){var person=pair.getFirst();var l=CitySimulation.fresh(person.id());CitySimulation.put(city,person.id(),new CitySimulation.Life(l.needs(),l.health(),l.reputation(),l.experience(),l.rank(),l.absences(),l.food(),l.last(),l.personality(),Map.of(pair.getLast().id().toString(),15),l.memories(),0,0,-100));}
            for(int i=0;i<3;i++)CityRelationships.daily(city,people,day+i);h.assertTrue(!people.get(a.id()).partner().isEmpty(),"One bad conversation does not end a relationship");CityRelationships.daily(city,people,day+3);
            h.assertTrue(people.get(a.id()).partner().isEmpty()&&people.get(b.id()).partner().isEmpty()&&!people.get(a.id()).property().equals(people.get(b.id()).property()),"A sustained mutual conflict changes both partnership and residence");
        }finally{restore(city,CitySimulation.LIFE,lives);restore(city,CityRelationships.STRAIN,strain);restore(city,CityRelationships.EVENTS,events);restore(city,CityRelationships.ADDRESSES,addresses);}h.succeed();
    }
    @GameTest public void aSavedJourneyHasTravelTimeAndCannotArriveInstantly(GameTestHelper h){
        var from=new BlockPos(-417,64,-67);var to=CityProfessions.Category.PUBLIC.site().offset(8,0,7);var j=CityJourneys.plan(from,to,1000,80);
        h.assertTrue(j.arrives()>1000&&CityJourneys.sample(j,1000).equals(from),"A journey starts at the actual previous position");
        var middle=CityJourneys.sample(j,(j.departed()+j.arrives())/2);h.assertTrue(!middle.equals(to),"Changing the schedule does not teleport the resident to work");
        var json=CityJourneys.Journey.CODEC.encodeStart(JsonOps.INSTANCE,j).getOrThrow();var loaded=CityJourneys.Journey.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();h.assertTrue(loaded.equals(j)&&CityJourneys.sample(loaded,j.arrives()).equals(to),"Route and ETA survive disk serialization");h.succeed();
    }
    @GameTest public void groceriesRemainReservedUntilTheyReachTheHomePantry(GameTestHelper h){
        var city=h.getLevel();var lives=city.removeAttached(CitySimulation.LIFE);var cargo=city.removeAttached(CityTraces.CARGO);var pantry=city.removeAttached(CityTraces.PANTRIES);var journeys=city.removeAttached(CityJourneys.JOURNEYS);long day=NapoliBroadcast.day(city);var c=adult(UUID.randomUUID(),false,"public_4",day,-1);var home=CityLivingHomes.find(c.property());
        try{var l=CitySimulation.fresh(c.id());CitySimulation.put(city,c.id(),l.withNeeds(l.needs(),6,city.getGameTime(),0,0));h.assertTrue(CityTraces.shopping(city,c,6)&&!CityTraces.shopping(city,c,6)&&CitySimulation.life(city,c.id()).food()==0,"Purchased groceries are carried once instead of being duplicated in the pantry");
            // with the real fridge in the house (another test may have built it) the meals go straight in there
            var target=home.inside();int before=bread(city,home);CityJourneys.put(city,c.id(),new CityJourneys.Journey(List.of(target),0,0,target,0));h.assertTrue(CityTraces.unload(city,c)&&!CityTraces.unload(city,c)&&CityTraces.pantry(city,home.id())+bread(city,home)-before==6,"Arrival transfers all six meals to the household budget once");
        }finally{restore(city,CitySimulation.LIFE,lives);restore(city,CityTraces.CARGO,cargo);restore(city,CityTraces.PANTRIES,pantry);restore(city,CityJourneys.JOURNEYS,journeys);}h.succeed();
    }
    @GameTest public void civicServicesExplainClosureAndDifferentSchoolStages(GameTestHelper h){
        h.assertTrue(!CityServices.open("municipality",5000,5)&&CityServices.open("municipality",5000,4),"The municipality follows real opening days");
        h.assertTrue(!CityServices.schoolClass(4).equals(CityServices.schoolClass(9))&&!CityServices.schoolClass(12).equals(CityServices.schoolClass(16)),"Schooling changes as a child grows");
        h.succeed();
    }
    @GameTest public void eachDistrictCanMeetAndRememberOnlyRealEncounters(GameTestHelper h) {
        var city = h.getLevel();
        var server = city.getServer();
        long clock = city.getOverworldClockTime();
        var census = city.removeAttached(NapoliCivicLife.CENSUS);
        var lives = city.removeAttached(CitySimulation.LIFE);
        var meetings = city.removeAttached(CityRelationships.MEETINGS);
        var events = city.removeAttached(CityRelationships.EVENTS);
        var journeys = city.removeAttached(CityJourneys.JOURNEYS);
        try {
            var source = server.createCommandSourceStack().withSuppressedOutput();
            server.getCommands().performPrefixedCommand(source,"time set 9000");
            long day = NapoliBroadcast.day(city), now = city.getGameTime();
            var people = new ArrayList<NapoliCivicLife.Citizen>();
            for (var district : DistrictLife.districts().subList(0,2)) {
                var home = district.homes().getFirst().id();
                var a = adult(UUID.randomUUID(),false,home,day,-1);
                var b = adult(UUID.randomUUID(),true,home,day,-1);
                people.add(a.withHousehold(b.id().toString(),home,100));
                people.add(b.withHousehold(a.id().toString(),home,100));
            }
            city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(day,List.copyOf(people)));
            CityRelationships.tick(city);
            CityRelationships.tick(city);
            var scheduled = city.getAttachedOrElse(CityRelationships.MEETINGS,Map.of());
            h.assertTrue(scheduled.size()==2,"Two neighbourhoods can each arrange an outing on the same day");
            var active = new HashMap<String,CityRelationships.Meeting>();
            var ids = new HashSet<UUID>();
            scheduled.forEach((key,m) -> {
                h.assertTrue(ids.add(m.first()) && ids.add(m.second()),"Nobody is double-booked");
                var saved = CityRelationships.Meeting.CODEC.encodeStart(JsonOps.INSTANCE,m).getOrThrow();
                var copy = CityRelationships.Meeting.CODEC.parse(JsonOps.INSTANCE,saved).getOrThrow();
                active.put(key,new CityRelationships.Meeting(copy.first(),copy.second(),copy.place(),now,now+2400,false));
            });
            server.getCommands().performPrefixedCommand(source,"time set 12500");
            city.setAttached(CityRelationships.MEETINGS,Map.copyOf(active));
            var pair = active.values().iterator().next();
            var first = NapoliCivicLife.profile(city,pair.first());
            var second = NapoliCivicLife.profile(city,pair.second());
            arrive(city,first,pair.place());
            arrive(city,second,pair.place().east(50));
            CityRelationships.tick(city);
            h.assertTrue(CitySimulation.destination(city,second).equals(pair.place())
                    && CityDialogue.answer(city,second,"piani").contains(first.name())
                    && CityRelationships.recent(city,first.id(),"meeting").isEmpty(),"The plan is known but a lone arrival is not an encounter");
            var healthy = CitySimulation.life(city,second.id());
            CitySimulation.put(city,second.id(),healthy.career(30,50,0,0,0,List.of()));
            h.assertTrue(!CitySimulation.destination(city,second).equals(pair.place()),"Medical care overrides an outing");
            CitySimulation.put(city,second.id(),healthy);
            arrive(city,second,pair.place());
            CityRelationships.tick(city);
            CityRelationships.tick(city);
            for (var c : List.of(first,second)) {
                var after = CitySimulation.life(city,c.id());
                h.assertTrue(after.needs().social()==90 && after.memories().size()==1
                        && CityDialogue.answer(city,c,"stai").contains("Ho passato del tempo con"),
                        "Both people remember their meeting and gain companionship exactly once");
            }
        } finally {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),"time set "+clock);
            restore(city,NapoliCivicLife.CENSUS,census);
            restore(city,CitySimulation.LIFE,lives);
            restore(city,CityRelationships.MEETINGS,meetings);
            restore(city,CityRelationships.EVENTS,events);
            restore(city,CityJourneys.JOURNEYS,journeys);
        }
        h.succeed();
    }

    @GameTest public void parentsShareOneMealAndEscortOnlyWhenNeeded(GameTestHelper h) {
        var city=h.getLevel();
        var server=city.getServer();
        long clock=city.getOverworldClockTime();
        var census=city.removeAttached(NapoliCivicLife.CENSUS);
        var lives=city.removeAttached(CitySimulation.LIFE);
        var journeys=city.removeAttached(CityJourneys.JOURNEYS);
        var pantries=city.removeAttached(CityTraces.PANTRIES);
        var agreements=city.removeAttached(CityRelationships.AGREEMENTS);
        try {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),"time set 3300");
            long day=NapoliBroadcast.day(city), now=city.getGameTime();
            var district=DistrictLife.districts().getFirst();
            var home=district.homes().getFirst();
            var a=adult(UUID.randomUUID(),false,home.id(),day,-1);
            var b=adult(UUID.randomUUID(),true,home.id(),day,-1);
            var teacher=adult(UUID.randomUUID(),true,district.homes().getLast().id(),day,NapoliCivicLife.Job.TEACHER.ordinal());
            var child=new NapoliCivicLife.Citizen(UUID.randomUUID(),"Ciro",false,day-8L*CityLifeConfig.settings.daysPerYear,
                    0,-1,"",home.id(),a.id().toString(),false);
            city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(day,List.of(a,b,teacher,child)));
            for(var adult:List.of(a,b,teacher)){
                var life=CitySimulation.fresh(adult.id());
                CitySimulation.put(city,adult.id(),life.withNeeds(life.needs(),adult==a?1:3,now,0,0));
            }
            var hungry=CitySimulation.fresh(child.id()).withNeeds(new CitySimulation.Needs(5,90,90,80,80,90),
                    0,now-CityLifeConfig.settings.needsIntervalTicks,0,0);
            CitySimulation.put(city,child.id(),CitySimulation.withParents(hungry,a.id(),b.id()));
            arrive(city,child,home.inside());
            h.assertTrue(CitySimulation.destination(city,child).equals(home.inside()),"A hungry child without cash eats at home");
            CitySimulation.update(city);
            h.assertTrue(CitySimulation.life(city,child.id()).needs().hunger()==37 && CitySimulation.life(city,a.id()).food()==1
                    && CitySimulation.life(city,b.id()).food()==2,"A meal comes from the second parent's stock without taking the last ration");
            var carer=NapoliCivicLife.profile(city,CityRelationships.carer(city,child));
            var school=district.business().inside();
            arrive(city,child,school.east(20));
            h.assertTrue(CitySimulation.destination(city,child).equals(school) && CitySimulation.destination(city,carer).equals(school)
                    && CityHabits.reason(city,carer).contains(child.name()),"Child and caregiver share the same local school");
            arrive(city,child,school);
            h.assertTrue(CityRelationships.escortedChild(city,carer,3300)==null,"The adult resumes the day once the pupil arrives");
        } finally {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),"time set "+clock);
            restore(city,NapoliCivicLife.CENSUS,census);
            restore(city,CitySimulation.LIFE,lives);
            restore(city,CityJourneys.JOURNEYS,journeys);
            restore(city,CityTraces.PANTRIES,pantries);
            restore(city,CityRelationships.AGREEMENTS,agreements);
        }
        h.succeed();
    }

    @GameTest public void childrenAttendClassAndReceiveCareEvenOutOfSight(GameTestHelper h) {
        var city = h.getLevel();
        var server = city.getServer();
        long clock = city.getOverworldClockTime();
        var census = city.removeAttached(NapoliCivicLife.CENSUS);
        var lives = city.removeAttached(CitySimulation.LIFE);
        var visits = city.removeAttached(CityServices.VISITS);
        var journeys = city.removeAttached(CityJourneys.JOURNEYS);
        var supplies = city.removeAttached(CityOccupations.SUPPLIES);
        try {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set 5000");
            long day = NapoliBroadcast.day(city), now = city.getGameTime();
            var district = DistrictLife.districts().getFirst();
            var home = district.homes().getFirst().id();
            var doctor = adult(UUID.randomUUID(),true,home,day,NapoliCivicLife.Job.DOCTOR.ordinal());
            var teacher = adult(UUID.randomUUID(),false,home,day,NapoliCivicLife.Job.TEACHER.ordinal());
            var child = new NapoliCivicLife.Citizen(UUID.randomUUID(),"Rosa",true,day-8L*CityLifeConfig.settings.daysPerYear,
                    0,-1,"",home,doctor.id().toString(),false);
            city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(day,List.of(doctor,teacher,child)));
            var life = CitySimulation.fresh(child.id());
            CitySimulation.put(city,child.id(),life.career(30,50,0,0,0,List.of()));
            CityOccupations.supply(city,"medicine",1);
            var location = district.business().inside();
            for (var c : List.of(teacher,child)) arrive(city,c,location);
            var action = CitySimulation.activity(city,child,CitySimulation.life(city,child.id()),5000);
            h.assertTrue(action == NapoliHouseholds.Activity.CARE,"An ill pupil leaves school to get medical care");
            CityServices.put(city,child.id(),new CityServices.Visit("doctor",day,0,0,"waiting",120,"",now-40));
            arrive(city,doctor,location.east(60));
            DistrictLife.visit(city,child,action,district,40);
            h.assertTrue(CityServices.visit(city,child.id()).kind().equals("doctor") && CitySimulation.life(city,child.id()).health()==30,
                    "The teacher cannot perform an examination in the doctor's absence");
            arrive(city,doctor,location);
            DistrictLife.visit(city,child,action,district,40);
            DistrictLife.visit(city,child,action,district,40);
            var healed = CitySimulation.life(city,child.id());
            h.assertTrue(healed.health()==55 && healed.experience()==0 && CityOccupations.supply(city,"medicine")==0
                    && CityServices.visit(city,child.id()).provider().equals(doctor.id().toString()),"One treatment, no accidental lesson");

            var pupil = child.withHousehold("","public_1",0);
            var tutor = teacher.withHousehold("","public_2",0);
            city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(day,List.of(tutor,pupil)));
            arrive(city,pupil,CityServices.waiting(pupil,"school"));
            arrive(city,tutor,CityServices.place("school"));
            CityServices.tick(city);
            h.assertTrue(CityServices.visit(city,pupil.id()).kind().equals("school"),"An unseen pupil books a lesson after recovery");
            CityServices.put(city,pupil.id(),new CityServices.Visit("school",day,0,0,"waiting",1160,"",now-40));
            CityServices.tick(city);
            CityServices.tick(city);
            h.assertTrue(CitySimulation.life(city,pupil.id()).experience()==1
                    && CityServices.visit(city,pupil.id()).state().equals("completed"),"School progress is credited once without entities");
            DistrictLife.visit(city,doctor,NapoliHouseholds.Activity.SCHOOL,district,40);
            h.assertTrue(CityServices.visit(city,doctor.id())==null,"An accompanying adult is neither a patient nor a pupil");
        } finally {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set "+clock);
            restore(city,NapoliCivicLife.CENSUS,census);
            restore(city,CitySimulation.LIFE,lives);
            restore(city,CityServices.VISITS,visits);
            restore(city,CityJourneys.JOURNEYS,journeys);
            restore(city,CityOccupations.SUPPLIES,supplies);
        }
        h.succeed();
    }

    private static void arrive(net.minecraft.server.level.ServerLevel city, NapoliCivicLife.Citizen c, BlockPos at) {
        CityJourneys.put(city,c.id(),new CityJourneys.Journey(List.of(at),0,0,at,0));
    }

    @GameTest public void aCompletedMedicalVisitConsumesMedicineAndChargesOnlyOnce(GameTestHelper h){
        var city=h.getLevel();var server=city.getServer();long clock=city.getOverworldClockTime();var census=city.removeAttached(NapoliCivicLife.CENSUS);var lives=city.removeAttached(CitySimulation.LIFE);var visits=city.removeAttached(CityServices.VISITS);var journeys=city.removeAttached(CityJourneys.JOURNEYS);var supplies=city.removeAttached(CityOccupations.SUPPLIES);
        try{server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set 5000");long day=NapoliBroadcast.day(city);var doctor=adult(UUID.randomUUID(),false,"public_4",day,NapoliCivicLife.Job.DOCTOR.ordinal());var patient=adult(UUID.randomUUID(),false,"public_5",day,-1);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(day,List.of(doctor,patient)));var l=CitySimulation.fresh(patient.id());CitySimulation.put(city,patient.id(),l.career(30,50,0,0,0,List.of()));
            for(var person:List.of(doctor,patient)){var pos=CityServices.place("doctor");CityJourneys.put(city,person.id(),new CityJourneys.Journey(List.of(pos),0,0,pos,0));}CityOccupations.supply(city,"medicine",1);
            city.setAttached(CityServices.VISITS,Map.of(patient.id().toString(),new CityServices.Visit("doctor",day,0,0,"waiting",120,doctor.id().toString(),city.getGameTime()-40)));
            h.assertTrue(CityServices.examine(city,doctor,patient)&&!CityServices.examine(city,doctor,patient),"A restored examination settles exactly once");h.assertTrue(CitySimulation.life(city,patient.id()).health()==55&&CityOccupations.supply(city,"medicine")==0&&NapoliCivicLife.profile(city,patient.id()).balance()==98&&NapoliCivicLife.profile(city,doctor.id()).balance()==102,"Treatment uses one medicine and transfers the two-euro fee without duplication");
        }finally{server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set "+clock);restore(city,NapoliCivicLife.CENSUS,census);restore(city,CitySimulation.LIFE,lives);restore(city,CityServices.VISITS,visits);restore(city,CityJourneys.JOURNEYS,journeys);restore(city,CityOccupations.SUPPLIES,supplies);}h.succeed();
    }
    private static int bread(net.minecraft.server.level.ServerLevel city,NapoliMergellina.House home){
        var at=CityLivingHomes.use(home,CityLivingHomes.Furniture.FRIDGE).block();int n=0;
        if(city.hasChunkAt(at)&&city.getBlockEntity(at) instanceof net.minecraft.world.Container fridge)for(int i=0;i<fridge.getContainerSize();i++)if(fridge.getItem(i).is(net.minecraft.world.item.Items.BREAD))n+=fridge.getItem(i).getCount();
        return n;
    }
    private static NapoliCivicLife.Citizen adult(UUID id,boolean woman,String home,long day,int job){return new NapoliCivicLife.Citizen(id,"Vicino",woman,day-30L*CityLifeConfig.settings.daysPerYear,100,job,"",home,"",false);}
    private static <T> void restore(net.minecraft.server.level.ServerLevel city,net.fabricmc.fabric.api.attachment.v1.AttachmentType<T> type,T old){if(old==null)city.removeAttached(type);else city.setAttached(type,old);}
}
