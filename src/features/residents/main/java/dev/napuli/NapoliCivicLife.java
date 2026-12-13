package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

final class NapoliCivicLife {
    static final int ADULT_AGE = 18;
    private static final int DAILY_COST = 3, CHILD_RESERVE = 24;
    private static final int HOME_X = -148, HOME_Z = 12;

    enum Job {
        PORTER(10, -222, 62), BAKER(12, -151, 45), MERCHANT(11, -186, 50),
        CLEANER(9, -166, 53), GARDENER(10, -219, 51),
        FISHER(11, -302, 69), COURIER(10, -265, 47), CARPENTER(13, -309, 54),
        PIZZA_MAKER(12, CityProfessions.Category.FOOD),
        COOK(13, CityProfessions.Category.FOOD),
        WAITER(14, CityProfessions.Category.FOOD),
        PASTRY_CHEF(15, CityProfessions.Category.FOOD),
        ICE_CREAM_MAKER(16, CityProfessions.Category.FOOD),
        BARISTA(17, CityProfessions.Category.FOOD),
        BUTCHER(18, CityProfessions.Category.FOOD),
        FISHMONGER(19, CityProfessions.Category.FOOD),
        PASTA_MAKER(20, CityProfessions.Category.FOOD),
        FRY_COOK(21, CityProfessions.Category.FOOD),
        GROCER(22, CityProfessions.Category.TRADE),
        SHOP_ASSISTANT(23, CityProfessions.Category.TRADE),
        CASHIER(24, CityProfessions.Category.TRADE),
        BOOKSELLER(12, CityProfessions.Category.TRADE),
        FLORIST(13, CityProfessions.Category.TRADE),
        NEWSAGENT(14, CityProfessions.Category.TRADE),
        ANTIQUE_DEALER(15, CityProfessions.Category.TRADE),
        AIR_SELLER(16, CityProfessions.Category.TRADE),
        SOUVENIR_SELLER(17, CityProfessions.Category.TRADE),
        MARKET_TRADER(18, CityProfessions.Category.TRADE),
        HAIRDRESSER(19, CityProfessions.Category.SERVICES),
        BARBER(20, CityProfessions.Category.SERVICES),
        MECHANIC(21, CityProfessions.Category.SERVICES),
        RECEPTIONIST(22, CityProfessions.Category.SERVICES),
        CARETAKER(23, CityProfessions.Category.SERVICES),
        LAUNDERER(24, CityProfessions.Category.SERVICES),
        TAILOR(12, CityProfessions.Category.SERVICES),
        COBBLER(13, CityProfessions.Category.SERVICES),
        BEAUTICIAN(14, CityProfessions.Category.SERVICES),
        PLUMBER(15, CityProfessions.Category.SERVICES),
        TEACHER(16, CityProfessions.Category.PUBLIC),
        LIBRARIAN(17, CityProfessions.Category.PUBLIC),
        POSTAL_CLERK(18, CityProfessions.Category.PUBLIC),
        SOCIAL_WORKER(19, CityProfessions.Category.PUBLIC),
        TOUR_GUIDE(20, CityProfessions.Category.PUBLIC),
        MUSEUM_KEEPER(21, CityProfessions.Category.PUBLIC),
        BUS_DRIVER(22, CityProfessions.Category.TRANSPORT),
        TAXI_DRIVER(23, CityProfessions.Category.TRANSPORT),
        TRAIN_DRIVER(24, CityProfessions.Category.TRANSPORT),
        TRAM_DRIVER(12, CityProfessions.Category.TRANSPORT),
        SAILOR(13, CityProfessions.Category.TRANSPORT),
        DOCK_WORKER(14, CityProfessions.Category.TRANSPORT),
        POSTMAN(15, CityProfessions.Category.TRANSPORT),
        DELIVERY_RIDER(16, CityProfessions.Category.TRANSPORT),
        NIGHT_DRIVER(17, CityProfessions.Category.TRANSPORT),
        INFLUENCER(18, CityProfessions.Category.MEDIA),
        JOURNALIST(19, CityProfessions.Category.MEDIA),
        MUSICIAN(20, CityProfessions.Category.MEDIA),
        TATTOO_ARTIST(21, CityProfessions.Category.MEDIA),
        PHOTOGRAPHER(22, CityProfessions.Category.MEDIA),
        STREET_ARTIST(23, CityProfessions.Category.MEDIA),
        ACTOR(24, CityProfessions.Category.MEDIA),
        RADIO_HOST(12, CityProfessions.Category.MEDIA),
        BRICKLAYER(13, CityProfessions.Category.BUILDING),
        ELECTRICIAN(14, CityProfessions.Category.BUILDING),
        PAINTER(15, CityProfessions.Category.BUILDING),
        WORKER(16, CityProfessions.Category.BUILDING),
        ARCHITECT(17, CityProfessions.Category.BUILDING),
        ENGINEER(18, CityProfessions.Category.BUILDING),
        CLERK(19, CityProfessions.Category.OFFICE),
        ACCOUNTANT(20, CityProfessions.Category.OFFICE),
        LAWYER(21, CityProfessions.Category.OFFICE),
        SECRETARY(22, CityProfessions.Category.OFFICE),
        MANAGER(23, CityProfessions.Category.OFFICE),
        PROGRAMMER(24, CityProfessions.Category.OFFICE),
        ESTATE_AGENT(12, CityProfessions.Category.OFFICE),
        DOCTOR(13, CityProfessions.Category.HEALTH),
        NURSE(14, CityProfessions.Category.HEALTH),
        PHARMACIST(15, CityProfessions.Category.HEALTH),
        DENTIST(16, CityProfessions.Category.HEALTH),
        PHYSIOTHERAPIST(17, CityProfessions.Category.HEALTH),
        NIGHT_DOCTOR(18, CityProfessions.Category.HEALTH),
        NIGHT_NURSE(19, CityProfessions.Category.HEALTH),
        CARABINIERE(20, CityProfessions.Category.SECURITY),
        TRAFFIC_OFFICER(21, CityProfessions.Category.SECURITY),
        GUARD(22, CityProfessions.Category.SECURITY),
        FIREFIGHTER(23, CityProfessions.Category.SECURITY);
        final CityProfessions.Category category;
        final int wage;
        final BlockPos site;

        Job(int wage, int x, int z) {
            this.category = switch(name()) {case "BAKER","FISHER" -> CityProfessions.Category.FOOD;case "MERCHANT" -> CityProfessions.Category.TRADE;case "PORTER","COURIER" -> CityProfessions.Category.TRANSPORT;case "CARPENTER" -> CityProfessions.Category.BUILDING;default -> CityProfessions.Category.SERVICES;};
            this.wage = wage;
            this.site = new BlockPos(x, 64, z);
        }

        Job(int wage, CityProfessions.Category category) { this.wage=wage; this.category=category; this.site=category.site().offset(8,0,7); }

        String key() { return "napuli.civic.job." + name().toLowerCase(java.util.Locale.ROOT); }
    }

    record Citizen(UUID id, String name, boolean woman, long birth, int balance, int job,
                   String partner, String property, String parents, boolean spawned, int childhoodDays) {
        private static final Job[] JOBS = Job.values();

        Citizen(UUID id, String name, boolean woman, long birth, int balance, int job,
                String partner, String property, String parents, boolean spawned) {
            this(id, name, woman, birth, balance, job, partner, property, parents, spawned, 0);
        }
        private static final Codec<Citizen> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Citizen::id),
                Codec.STRING.fieldOf("name").forGetter(Citizen::name),
                Codec.BOOL.fieldOf("woman").forGetter(Citizen::woman),
                Codec.LONG.fieldOf("birth").forGetter(Citizen::birth),
                Codec.INT.fieldOf("balance").forGetter(Citizen::balance),
                Codec.INT.fieldOf("job").forGetter(Citizen::job),
                Codec.STRING.optionalFieldOf("partner", "").forGetter(Citizen::partner),
                Codec.STRING.optionalFieldOf("property", "").forGetter(Citizen::property),
                Codec.STRING.optionalFieldOf("parents", "").forGetter(Citizen::parents),
                Codec.BOOL.optionalFieldOf("spawned", false).forGetter(Citizen::spawned),
            Codec.INT.optionalFieldOf("childhood_days", 0).forGetter(Citizen::childhoodDays)
        ).apply(i, Citizen::new));

        int age(long day) {
            int adultRate = CityLifeConfig.settings.daysPerYear;
            long lived = Math.max(0, day - birth);
            if (childhoodDays <= 0) return (int) Math.min(999, lived / adultRate);
            long youth = (long) childhoodDays * ADULT_AGE;
            return lived < youth ? (int) (lived / childhoodDays)
                    : (int) Math.min(999, ADULT_AGE + (lived - youth) / adultRate);
        }
        Job profession() { return job < 0 || job >= JOBS.length ? null : JOBS[job]; }
        Citizen withMoney(int money, int newJob) {
            return new Citizen(id, name, woman, birth, money, newJob, partner, property, parents, spawned, childhoodDays);
        }
        Citizen withHousehold(String companion, String home, int money) {
            return new Citizen(id, name, woman, birth, money, job, companion, home, parents, spawned, childhoodDays);
        }
        Citizen materialized() {
            return new Citizen(id, name, woman, birth, balance, job, partner, property, parents, true, childhoodDays);
        }
    }

    record Census(long day, List<Citizen> people) {
        static final Codec<Census> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("day").forGetter(Census::day),
                Citizen.CODEC.listOf().fieldOf("people").forGetter(Census::people)
        ).apply(i, Census::new));
    }

    static final AttachmentType<Census> CENSUS = AttachmentRegistry.<Census>builder()
            .persistent(Census.CODEC).buildAndRegister(Napuli.id("civic_census"));

    private NapoliCivicLife() {}

    static void register() {
        VirtualPopulation.register();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) return;
            var city = server.getLevel(NapoliMap.LEVEL);
            if (city == null || city.getAttached(CENSUS) == null) return;
            CityCalendar.sync(city);
            advance(city, NapoliBroadcast.day(city));
            CitySimulation.update(city);
            var limits = materializeNearby(city);
            VirtualPopulation.update(city, limits);
        });
    }

    static void seed(ServerLevel city) {
        if (city.getAttached(CENSUS) != null) return;
        long day = NapoliBroadcast.day(city);
        city.setAttached(CENSUS, new Census(day, List.of(
                founder("Assunta Esposito", true, day, Job.BAKER),
                founder("Ciro Romano", false, day, Job.PORTER),
                founder("Rosa Sorrentino", true, day, Job.MERCHANT),
                founder("Gennaro Rizzo", false, day, Job.CLEANER))));
    }

    static void expand(ServerLevel city) {
        Census census = census(city);
        if (census == null || census.people().stream().anyMatch(c -> c.id().equals(identity("Lucia De Luca")))) return;
        var people = new ArrayList<>(census.people());
        people.add(founder("Lucia De Luca", true, census.day(), Job.COURIER));
        people.add(founder("Salvatore Russo", false, census.day(), Job.FISHER));
        people.add(founder("Teresa Marino", true, census.day(), Job.CARPENTER));
        people.add(founder("Antonio De Rosa", false, census.day(), Job.GARDENER));
        city.setAttached(CENSUS, new Census(census.day(), List.copyOf(people)));
    }

    static void populate(ServerLevel city) {
        seed(city); expand(city);
        var before=census(city); var people=new ArrayList<>(before.people());
        var existing = new java.util.HashSet<UUID>();
        for (var person : people) existing.add(person.id());
        String[] women={"Maria","Anna","Concetta","Francesca","Imma","Nunzia","Chiara","Paola"};
        String[] men={"Vincenzo","Pasquale","Luigi","Raffaele","Domenico","Giuseppe","Michele","Mario"};
        String[] surnames={"Esposito","Romano","Russo","Marino","Coppola","De Luca","Ferrara","Greco","Vitale","Caruso","Rizzo","Sorrentino","Amato","Gallo"};
        long day=before.day();
        for(int n=0;people.size()<CityLifeConfig.settings.population;n++) {
            UUID id=identity("population:"+n);if(!existing.add(id))continue;
            int member=n%4,group=n/4; boolean woman=member==0||member==3;
            int age=householdAge(group, member);
            String name=(woman?women:men)[(group+member)%8]+" "+surnames[group%surnames.length];
            String partner=member<2?identity("population:"+(member==0?n+1:n-1)).toString():"";
            String parents=member>=2?identity("population:"+(n-member)).toString():"";
            int job=age>=ADULT_AGE&&age<CityLifeConfig.settings.retirementAge?Math.floorMod(group*3+member+8,Citizen.JOBS.length):-1;
            if(group==0&&member==0)job=Job.INFLUENCER.ordinal();
            if(group==0&&member==1)job=Job.AIR_SELLER.ordinal();
            people.add(new Citizen(id,name,woman,day-(long)age*CityLifeConfig.settings.daysPerYear,member<2?8:0,job,partner,"public_"+group%28,parents,false));
            if(member>=2)CitySimulation.parentage(city,id,identity("population:"+(n-member)),identity("population:"+(n-member+1)));
        }
        city.setAttached(CENSUS,new Census(day,List.copyOf(people)));
    }

    static int householdAge(int group, int member) {
        if (group % 7 == 2) return member < 2 ? 68 + group % 12 + member * 3 : 35 + (member - 2) * 5;
        // Keep both parents adults at the oldest child's birth.
        int family = group - (group + 4) / 7; // Skip the multigenerational households above.
        int son = 1 + Math.floorMod(5 + family * 7, 17);
        int daughter = 1 + Math.floorMod(11 + family * 7, 17);
        return switch (member) {
            case 2 -> son;
            case 3 -> daughter;
            default -> Math.max(son, daughter) + 19 + group % 17 + member * 2;
        };
    }

    private static Citizen founder(String name, boolean woman, long day, Job job) {
        return new Citizen(identity(name), name, woman, day - 22L * CityLifeConfig.settings.daysPerYear, 8, job.ordinal(), "", "", "", false);
    }

    private static UUID identity(String key) {
        return UUID.nameUUIDFromBytes(("napulicraft:civic:" + key).getBytes(StandardCharsets.UTF_8));
    }

    static Census census(ServerLevel city) { return city.getAttached(CENSUS); }

    static void advance(ServerLevel city, long today) {
        Census before = census(city);
        if (before == null || today <= before.day()) return;
        // Process a bounded batch so jumping the clock cannot block the server.
        long last = Math.min(today, before.day() + 32);
        var people = new LinkedHashMap<UUID, Citizen>();
        for (Citizen citizen : before.people()) people.put(citizen.id(), citizen);
        CitySimulation.batch(city, () -> {
            for (long day = before.day() + 1; day <= last; day++) {
                payWorkers(city, people, day);
                CityHousingFinance.settleResidents(city,people,day);
                formHouseholds(city, people, day);
                CitySimulation.inherit(city, people, day);
                CitySimulation.relationships(city,people,day);
                CityRelationships.daily(city,people,day);
            }
        });
        for(var child:List.copyOf(people.values())) if(!child.parents().isEmpty()) {
            var parent=people.get(UUID.fromString(child.parents()));
            if(parent!=null && child.age(last)<ADULT_AGE) people.put(child.id(),child.withHousehold(child.partner(),parent.property(),child.balance()));
        }
        city.setAttached(CENSUS, new Census(last, List.copyOf(people.values())));
    }

    private static void payWorkers(ServerLevel city, Map<UUID, Citizen> people, long day) {
        var filled = new int[Citizen.JOBS.length];
        for (Citizen c : people.values()) if (c.profession() != null) filled[c.job()]++;
        for (var entry : people.entrySet()) {
            Citizen c = entry.getValue();
            if (c.age(day) < ADULT_AGE||CityResidentSafety.absent(city,c.id())) continue;
            int index = c.profession() == null ? -1 : c.job();
            if (index < 0 && c.age(day)<CityLifeConfig.settings.retirementAge && CityJobCatalogue.activeContract(city,c.id())==null) {
                var life = CitySimulation.life(city,c.id());
                for (Job job : Citizen.JOBS) if (filled[job.ordinal()] < 3 && CityProfessions.eligible(job,c,life,day)) {
                    index = job.ordinal();
                    filled[index]++;
                    break;
                }
            }
            int pay = index < 0 || c.age(day) >= CityLifeConfig.settings.retirementAge ? 0 : Citizen.JOBS[index].wage;
            Citizen next = CitySimulation.daily(city,c.withMoney(c.balance(), index),day,pay);
            if(c.age(day)>=CityLifeConfig.settings.retirementAge) next=next.withMoney(Math.min(99999,next.balance()+8),-1);
            entry.setValue(next);
        }
    }

    private static void formHouseholds(ServerLevel city, Map<UUID, Citizen> people, long day) {
        var available = List.copyOf(people.values());
        for (Citizen candidate : available) {
            Citizen first = people.get(candidate.id());
            if (!first.woman() || first.age(day) < ADULT_AGE || !first.partner().isEmpty()
                    || day < first.birth() + ADULT_AGE + 1) continue;
            var relations = CitySimulation.life(city, first.id()).relations();
            if (relations.isEmpty()) continue;
            for (Citizen other : available) {
                Citizen second = people.get(other.id());
                if (second.woman() || !second.partner().isEmpty() || second.age(day) < ADULT_AGE || Math.abs(second.age(day)-first.age(day))>20
                        || relations.getOrDefault(second.id().toString(), 0) < 60
                        || CitySimulation.life(city,second.id()).relations().getOrDefault(first.id().toString(),0)<60
                        || related(city,first, second, people)) continue;
                String address=!first.property().isEmpty()&&!first.property().startsWith("public_")?first.property():second.property();
                people.put(first.id(), first.withHousehold(second.id().toString(), address, first.balance()));
                people.put(second.id(), second.withHousehold(first.id().toString(), address, second.balance()));
                break;
            }
        }
        for (Citizen candidate : List.copyOf(people.values())) {
            Citizen a = people.get(candidate.id());
            if (!a.woman() || a.partner().isEmpty()) continue;
            Citizen b = people.get(UUID.fromString(a.partner()));
            if (b == null) continue;
            if (a.property().isEmpty() || a.property().startsWith("public_")) {
                for (var house : NapoliMergellina.PROPERTIES) {
                    int cost=house.price();
                    boolean mortgage=a.balance()+b.balance()<cost && a.age(day)>=25;
                    if(mortgage)cost=(cost+4)/5;
                    if (a.balance() + b.balance() < cost
                            || !NapoliProperties.claimForResident(city, house, a.id())) continue;
                    if(mortgage)CityHousingFinance.mortgageForResident(city,house,a.id(),day,cost);
                    int firstShare = Math.min(a.balance(), (cost + 1) / 2);
                    firstShare = Math.max(firstShare, cost - b.balance());
                    a = a.withHousehold(a.partner(), house.id(), a.balance() - firstShare);
                    b = b.withHousehold(b.partner(), house.id(), b.balance() - (cost - firstShare));
                    people.put(a.id(), a);
                    people.put(b.id(), b);
                    break;
                }
            }
            if (a.property().isEmpty() || a.property().startsWith("public_") || a.balance() + b.balance() < CHILD_RESERVE) continue;
            if (people.size() >= CityLifeConfig.settings.maximumPopulation || a.age(day) >= 50) continue;
            var life = CitySimulation.life(city, a.id());
            if (day - life.lastBirth() < 7 || life.food() < 2) continue;
            String family = a.id().toString();
            long children=people.values().stream().filter(child -> child.parents().equals(family)).limit(2).count();
            if (children >= 2) continue;
            String familyHome=a.property();
            var familyHouse=CityLivingHomes.find(familyHome);
            long occupants=familyHouse==null?people.values().stream().filter(person->person.property().equals(familyHome)).count()
                    :HousingCapacity.reservedOccupants(city,familyHouse,people.values());
            if (occupants >= HousingCapacity.MAX_OCCUPANTS) continue;
            int contribution = Math.min(a.balance(), CHILD_RESERVE / 2);
            contribution = Math.max(contribution, CHILD_RESERVE - b.balance());
            people.put(a.id(), a.withMoney(a.balance() - contribution, a.job()));
            people.put(b.id(), b.withMoney(b.balance() - (CHILD_RESERVE - contribution), b.job()));
            // A sibling may have left the census. Never reuse their saved life or overwrite a younger sibling.
            UUID childId;
            do {
                childId = identity(family + ":child:" + children++);
            } while (people.containsKey(childId) || CitySimulation.savedLife(city, childId) != null);
            boolean daughter = (childId.hashCode() & 1) == 0;
            String surname = b.name().substring(b.name().lastIndexOf(' ') + 1);
            CitySimulation.birth(city,a.id(),day);
            CitySimulation.parentage(city,childId,a.id(),b.id());
            people.put(childId, new Citizen(childId, (daughter ? "Lucia " : "Antonio ") + surname, daughter,
                    day, 0, -1, "", a.property(), family, false, 2 * CityLifeConfig.settings.daysPerYear));
        }
    }

    private static boolean related(ServerLevel city,Citizen a, Citizen b, Map<UUID, Citizen> people) {
        var aa=CitySimulation.ancestors(city,a,people,4);var ba=CitySimulation.ancestors(city,b,people,4);
        if(aa.contains(b.id().toString())||ba.contains(a.id().toString())||aa.stream().anyMatch(ba::contains))return true;
        return (!a.parents().isEmpty() && a.parents().equals(b.parents()))
                || parentOf(a, b, people) || parentOf(b, a, people);
    }

    private static boolean parentOf(Citizen adult, Citizen child, Map<UUID, Citizen> people) {
        if (child.parents().isEmpty()) return false;
        Citizen mother = people.get(UUID.fromString(child.parents()));
        return mother != null && (mother.id().equals(adult.id()) || mother.partner().equals(adult.id().toString()));
    }

    static Citizen profile(ServerLevel city, UUID id) {
        var index=index(city);return index==null?null:index.people().get(id);
    }
    static List<Citizen> household(ServerLevel city,String home){var index=index(city);return index==null?List.of():index.homes().getOrDefault(home,List.of());}
    private static ProfileIndex index(ServerLevel city){
        Census data=census(city);if(data==null)return null;var index=PROFILE_INDEX.get(city);
        if(index==null||index.census()!=data){var people=new java.util.HashMap<UUID,Citizen>();var groups=new java.util.HashMap<String,java.util.ArrayList<Citizen>>();
            for(var c:data.people()){people.putIfAbsent(c.id(),c);groups.computeIfAbsent(c.property(),key->new java.util.ArrayList<>()).add(c);}
            var homes=new java.util.HashMap<String,List<Citizen>>();groups.forEach((home,residents)->homes.put(home,List.copyOf(residents)));
            index=new ProfileIndex(data,Map.copyOf(people),Map.copyOf(homes));PROFILE_INDEX.put(city,index);
        }return index;
    }
    private record ProfileIndex(Census census,Map<UUID,Citizen> people,Map<String,List<Citizen>> homes){}
    private static final Map<ServerLevel,ProfileIndex> PROFILE_INDEX=new java.util.WeakHashMap<>();

    static BlockPos home(Citizen citizen) {
        var registered=CityLivingHomes.find(citizen.property());
        if(registered!=null)return registered.inside();
        for (var house : NapoliMergellina.PROPERTIES) if (house.id().equals(citizen.property())) return house.inside();
        int index = Math.floorMod(citizen.id().hashCode(), 3) - 1;
        if (citizen.profession() != null && citizen.profession().site.getX() < -247)
            return new BlockPos(-273 + index, 64, 17);
        return new BlockPos(HOME_X + index, 64, HOME_Z);
    }

    private static final Map<ServerLevel,Integer> ARRIVAL_CURSOR=new java.util.WeakHashMap<>();
    static ResidentArrival.Limits materializeNearby(ServerLevel city) {
        var limits = new ResidentArrival.Limits(city);
        Census before = census(city);
        if (before != null && !before.people().isEmpty() && limits.hasSpace()) {
            CityJourneys.batch(city, () -> materializeNearby(city, before, limits));
        }
        return limits;
    }

    private static void materializeNearby(ServerLevel city, Census before, ResidentArrival.Limits limits) {
        int budget = Math.min(8, limits.remaining());
        ArrayList<Citizen> updated = null;
        var arrivals = new java.util.HashSet<BlockPos>();
        int population = before.people().size();
        int start = Math.floorMod(ARRIVAL_CURSOR.getOrDefault(city, 0), population), examined = 0;
        for (; examined < population && budget > 0; examined++) {
            int i = (start + examined) % population;
            Citizen c = before.people().get(i);
            if (c.spawned()||CityResidentSafety.absent(city,c.id())) continue;
            if(CityNetwork.inTransit(city,c.id())||CityMobility.inTransit(city,c.id()))continue;
            BlockPos desired = CitySimulation.location(city,c);
            var targetHome=CityLivingHomes.at(desired);
            BlockPos approach = targetHome!=null&&!HousingCapacity.canEnter(city,desired,c.id())?targetHome.approach(1):desired;
            if (!city.hasChunkAt(approach) || !limits.allows(approach, 68)) continue;
            BlockPos spawn = CityJourneys.spawn(city,approach,arrivals);
            if (spawn == null || !limits.allows(spawn, 64) || !ResidentArrival.unobserved(city, spawn)
                    || !HousingCapacity.canEnter(city, spawn, c.id())) continue;
            if (city.getEntity(c.id()) == null) {
                if(CityJourneys.known(city,c.id()))continue;
                var npc = NapoliResident.create(city, c.profession()==Job.CARABINIERE ? NapoliResident.Role.CARABINIERE : c.woman() ? NapoliResident.Role.CIVIC_WOMAN : NapoliResident.Role.CIVIC_MAN, spawn, 0);
                npc.setUUID(c.id());
                npc.setCustomName(Component.literal(c.name()));
                npc.setCivicAge(c.age(before.day()));
                if (!city.addFreshEntity(npc)) continue;
                arrivals.add(spawn);
                budget--;
                limits.count(npc);
                if (!limits.hasSpace()) budget = 0;
            }
            if (updated == null) updated = new ArrayList<>(before.people());
            updated.set(i, c.materialized());
        }
        ARRIVAL_CURSOR.put(city,(start+Math.max(1,examined))%population);
        if (updated != null) city.setAttached(CENSUS, new Census(before.day(), List.copyOf(updated)));
    }

    static void commute(NapoliResident npc, ServerLevel city) { CitySimulation.tickEntity(npc, city); }

    static void describe(ServerPlayer player, NapoliResident npc) {
        Citizen c = profile(player.level(), npc.getUUID());
        if (c == null) return;
        CitySimulation.describe(player,c);
        Job job = c.profession();
        NpcSpeech.say(player,npc, Component.translatable("napuli.civic.profile", c.name(), c.age(Math.max(census(player.level()).day(), NapoliBroadcast.day(player.level()))),
                job == null ? Component.translatable("napuli.civic.no_job") : Component.translatable(job.key()).append(" · "+CityJobCatalogue.specialty(player.level(),c).label()),
                job == null ? 0 : CityProfessions.wage(job,CitySimulation.life(player.level(),c.id()).rank()), c.balance()));
        if (!c.partner().isEmpty()) {
            Citizen partner = profile(player.level(), UUID.fromString(c.partner()));
            if (partner != null) NpcSpeech.say(player,npc, Component.translatable("napuli.civic.partner", partner.name()));
        }
        if (!c.parents().isEmpty()) {
            Citizen parent = profile(player.level(), UUID.fromString(c.parents()));
            if (parent != null) NpcSpeech.say(player,npc, Component.translatable("napuli.civic.parent", parent.name()));
        }
        for (var house : NapoliMergellina.PROPERTIES) if (house.id().equals(c.property()))
            NpcSpeech.say(player,npc, Component.translatable("napuli.civic.house", house.name()));
    }
}
