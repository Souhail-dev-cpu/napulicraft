package dev.napuli;

import com.mojang.serialization.Codec;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerLevel;

/** Addressable population reserve. Only admissions enter the existing census and resident simulation. */
final class CityPopulationReserve {
    record Candidate(UUID id,String name,boolean woman,int age,NapoliCivicLife.Job profession,int savings) {}
    private static final String[] WOMEN={"Anna","Adele","Carmela","Chiara","Concetta","Elena","Giulia","Lucia","Maddalena","Marisa","Rosa","Teresa"};
    private static final String[] MEN={"Andrea","Antonio","Carlo","Ciro","Diego","Gaetano","Gennaro","Lorenzo","Luigi","Marco","Pasquale","Salvatore"};
    private static final String[] FAMILIES={"Amato","Caruso","Cirillo","De Luca","Esposito","Ferrara","Greco","Marino","Ricci","Romano","Russo","Sorrentino","Vitale"};
    private static final NapoliCivicLife.Job[] JOBS=NapoliCivicLife.Job.values();
    private static final AttachmentType<Set<Integer>> ADMITTED=AttachmentRegistry.<Set<Integer>>builder()
            .persistent(Codec.INT.listOf().xmap(Set::copyOf,List::copyOf)).buildAndRegister(Napuli.id("reserve_admissions"));

    static void register() {} // Register admission history before the level is deserialized.

    static int limit(){return CityLifeConfig.settings.virtualPopulation;}
    static int admissions(ServerLevel city){return city.getAttachedOrElse(ADMITTED,Set.of()).size();}

    static Candidate candidate(ServerLevel city,int number){
        if(number<1||number>limit())return null;
        var rng=new SplittableRandom(city.getSeed()^number*0x9e3779b97f4a7c15L);
        boolean woman=rng.nextBoolean();var names=woman?WOMEN:MEN;
        String name=names[rng.nextInt(names.length)]+" "+FAMILIES[rng.nextInt(FAMILIES.length)];
        var profession=JOBS[rng.nextInt(JOBS.length)];
        UUID id=UUID.nameUUIDFromBytes(("napuli:reserve:"+city.getSeed()+":"+number).getBytes(StandardCharsets.UTF_8));
        return new Candidate(id,name,woman,rng.nextInt(21,46),profession,rng.nextInt(20,81));
    }

    static boolean admit(ServerLevel city,int number,String homeId){
        var candidate=candidate(city,number);var home=CityLivingHomes.find(homeId);
        if(candidate==null||home==null||!CityAccessibility.walkable(city,home.inside())
                ||NapoliProperties.owner(city,home)!=null||city.getAttachedOrElse(CityHousingFinance.ACCOUNTS,java.util.Map.of()).containsKey(home.id()))return false;
        var used=city.getAttachedOrElse(ADMITTED,Set.of());
        if(used.contains(number)||NapoliCivicLife.profile(city,candidate.id())!=null)return false;
        var census=NapoliCivicLife.census(city);
        var existing=census==null?List.<NapoliCivicLife.Citizen>of():census.people();
        if(existing.size()>=CityLifeConfig.settings.maximumPopulation||NapoliCivicLife.household(city,homeId).size()>=HousingCapacity.MAX_OCCUPANTS)return false;
        var people=new ArrayList<>(existing);
        long day=census==null?NapoliBroadcast.day(city):census.day();
        long birth=day-(long)candidate.age()*CityLifeConfig.settings.daysPerYear;
        // Eligibility and assignment still go through the existing employment simulation.
        people.add(new NapoliCivicLife.Citizen(candidate.id(),candidate.name(),candidate.woman(),birth,candidate.savings(),-1,"",homeId,"",false));
        var next=new HashSet<>(used);next.add(number);
        city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(day,List.copyOf(people)));
        city.setAttached(ADMITTED,Set.copyOf(next));
        return true;
    }
    private CityPopulationReserve(){}
}
