package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;

/** A service has an appointment, a physical waiting place and an available member of staff. */
final class CityServices {
    record Visit(String kind,long day,long booked,long due,String state,int progress,String provider,long last) {
        static final Codec<Visit> CODEC=RecordCodecBuilder.create(i->i.group(Codec.STRING.fieldOf("kind").forGetter(Visit::kind),Codec.LONG.fieldOf("day").forGetter(Visit::day),Codec.LONG.fieldOf("booked").forGetter(Visit::booked),Codec.LONG.fieldOf("due").forGetter(Visit::due),Codec.STRING.fieldOf("state").forGetter(Visit::state),Codec.INT.fieldOf("progress").forGetter(Visit::progress),Codec.STRING.fieldOf("provider").forGetter(Visit::provider),Codec.LONG.fieldOf("last").forGetter(Visit::last)).apply(i,Visit::new));
    }
    static final AttachmentType<Map<String,Visit>> VISITS=AttachmentRegistry.<Map<String,Visit>>builder().persistent(Codec.unboundedMap(Codec.STRING,Visit.CODEC)).buildAndRegister(Napuli.id("civic_service_visits"));
    static Visit visit(ServerLevel city,UUID id){return city.getAttachedOrElse(VISITS,Map.of()).get(id.toString());}
    static void put(ServerLevel city,UUID id,Visit visit){var all=new HashMap<>(city.getAttachedOrElse(VISITS,Map.of()));all.put(id.toString(),visit);city.setAttached(VISITS,Map.copyOf(all));}
    static BlockPos place(String kind){return (kind.equals("doctor")?CityProfessions.Category.HEALTH:CityProfessions.Category.PUBLIC).site().offset(8,0,7);}
    static String schoolClass(int age){return age<6?"scuola dell'infanzia":age<11?"scuola primaria":age<14?"scuola media":"scuola superiore";}
    static boolean open(String kind,long clock,long day){return kind.equals("doctor")||Math.floorMod(day,7)<5&&clock>=2200&&clock<10500;}
    static boolean provider(NapoliCivicLife.Citizen c,String kind){if(c.profession()==null)return false;return switch(kind){case "doctor"->CityOccupations.kind(c).equals("doctor");case "school"->c.profession()==NapoliCivicLife.Job.TEACHER;default->c.profession()==NapoliCivicLife.Job.SOCIAL_WORKER||c.profession()==NapoliCivicLife.Job.POSTAL_CLERK||c.profession()==NapoliCivicLife.Job.LIBRARIAN;};}
    static boolean onDuty(ServerLevel city,NapoliCivicLife.Citizen c,String kind,BlockPos at) {
        return provider(c, kind) && CityHabits.working(c, NapoliBroadcast.time(city), NapoliBroadcast.day(city))
                && CitySimulation.life(city,c.id()).health() >= 45 && !CityPublicOrder.jailed(city,c.id())
                && CityJourneys.at(city,c,at,14);
    }
    static NapoliCivicLife.Citizen staff(ServerLevel city,String kind) {
        var census = NapoliCivicLife.census(city);
        if (census == null || !open(kind,NapoliBroadcast.time(city),NapoliBroadcast.day(city))) return null;
        var at = place(kind);
        return census.people().stream().filter(c -> onDuty(city,c,kind,at)).findFirst().orElse(null);
    }
    static Visit book(ServerLevel city,NapoliCivicLife.Citizen c,String kind){
        long day=NapoliBroadcast.day(city),now=city.getGameTime();var old=visit(city,c.id());if(old!=null&&old.day()==day&&old.kind().equals(kind))return old;
        long due=now;if(!kind.equals("doctor")&&NapoliBroadcast.time(city)<2500)due+=2500-NapoliBroadcast.time(city);
        var result=new Visit(kind,day,now,due,"booked",0,"",now);put(city,c.id(),result);return result;
    }
    static boolean needsVisit(ServerLevel city,NapoliCivicLife.Citizen c){var v=visit(city,c.id());return v!=null&&v.kind().equals("doctor")&&!v.state().equals("completed")&&city.getGameTime()>=v.due()-1200;}
    static boolean work(NapoliResident npc,ServerLevel city,NapoliCivicLife.Citizen c){if(c.profession()!=NapoliCivicLife.Job.TEACHER&&c.profession()!=NapoliCivicLife.Job.SOCIAL_WORKER&&c.profession()!=NapoliCivicLife.Job.POSTAL_CLERK)return false;
        var goal=place("school");if(goal.distToCenterSqr(npc.position())>9){npc.setActivity(NapoliHouseholds.Activity.COMMUTE);CityDomestic.move(npc,CityRoutines.localGoal(city,npc,goal));}else{npc.setActivity(NapoliHouseholds.Activity.WORK);npc.getNavigation().stop();npc.animate(c.profession()==NapoliCivicLife.Job.TEACHER?CityGestures.Gesture.TEACH:CityGestures.Gesture.WRITE,50);}return true;}
    static BlockPos waiting(NapoliCivicLife.Citizen c,String kind){if(kind.equals("school")){int desk=Math.floorMod(c.id().hashCode(),24);return place(kind).offset((desk%6)*2-5,0,(desk/6)*2-2);}return place(kind).offset(Math.floorMod(c.id().hashCode(),3)*2-2,0,2);}
    static boolean tick(NapoliResident npc,ServerLevel city,NapoliCivicLife.Citizen c,NapoliHouseholds.Activity wanted){
        String kind=wanted==NapoliHouseholds.Activity.CARE?"doctor":wanted==NapoliHouseholds.Activity.SCHOOL&&c.age(NapoliBroadcast.day(city))<18?"school":"";if(kind.isEmpty())return false;
        var v=book(city,c,kind);if(v.state().equals("completed")&&kind.equals("doctor"))return false;var goal=waiting(c,kind);CityMovement.stand(npc);if(npc.isSleeping())npc.stopSleeping();
        npc.setActivity(wanted);if(goal.distToCenterSqr(npc.position())>3){CityDomestic.move(npc,CityRoutines.localGoal(city,npc,goal));return true;}
        npc.getNavigation().stop();if(v.state().equals("booked")){v=new Visit(kind,v.day(),v.booked(),v.due(),"waiting",0,"",city.getGameTime());put(city,c.id(),v);}
        if(staff(city,kind)==null){npc.setActivity(NapoliHouseholds.Activity.WAIT);return true;}
        if(kind.equals("school")){npc.setActivity(NapoliHouseholds.Activity.STUDY);npc.animate(CityGestures.Gesture.WRITE,50);npc.setDropChance(EquipmentSlot.MAINHAND,0);npc.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.WRITABLE_BOOK));advanceSchool(city,c,v);}
        else{npc.setActivity(NapoliHouseholds.Activity.WAIT);npc.animate(CityGestures.Gesture.SAD,40);}
        return true;
    }
    static void advanceSchool(ServerLevel city,NapoliCivicLife.Citizen c,Visit v) {
        if (!v.kind().equals("school") || v.state().equals("completed") || !CityJourneys.at(city,c,place("school"),12)) return;
        var teacher = staff(city,"school");
        if (teacher != null) advance(city,c,teacher,v,40,"Lezione frequentata alla " + schoolClass(c.age(NapoliBroadcast.day(city))));
    }
    /** Both local and central services credit time spent together, including off-screen visits. */
    static boolean advance(ServerLevel city, NapoliCivicLife.Citizen person, NapoliCivicLife.Citizen staff,
                           Visit visit, int increment, String lesson) {
        long now = city.getGameTime();
        if (visit.state().equals("completed") || !visit.equals(visit(city, person.id())) || visit.day() != NapoliBroadcast.day(city)
                || now < visit.due() || now - visit.last() < increment || person.id().equals(staff.id())) return false;
        boolean school = visit.kind().equals("school");
        if (!school && (!visit.kind().equals("doctor") || CityOccupations.supply(city,"medicine") < 1)) return false;
        int progress = Math.min(school ? 1200 : 160, visit.progress() + increment);
        boolean complete = progress == (school ? 1200 : 160);
        put(city,person.id(),new Visit(visit.kind(),visit.day(),visit.booked(),visit.due(),
                complete ? "completed" : "waiting",progress,staff.id().toString(),now));
        if (!complete) return false;
        var life = CitySimulation.life(city,person.id());
        if (!school) {
            CityOccupations.supply(city,"medicine",CityOccupations.supply(city,"medicine")-1);
            if (person.balance() >= 2) {
                CityOccupations.money(city,person.id(),-2);
                CityOccupations.money(city,staff.id(),2);
            }
        }
        CitySimulation.put(city,person.id(),life.career(school ? life.health() : Math.min(100,life.health()+25),
                life.reputation(),life.experience() + (school ? 1 : 0),life.rank(),life.absences(),
                CitySimulation.memory(life,school ? lesson : "Visita medica con " + staff.name())));
        return true;
    }
    static NapoliCivicLife.Citizen patient(ServerLevel city,UUID doctor){return city.getAttachedOrElse(VISITS,Map.of()).entrySet().stream().filter(e->e.getValue().kind().equals("doctor")&&e.getValue().state().equals("waiting")&&(e.getValue().provider().isEmpty()||e.getValue().provider().equals(doctor.toString())))
            .sorted(Comparator.comparingLong(e->e.getValue().booked())).map(e->NapoliCivicLife.profile(city,UUID.fromString(e.getKey()))).filter(Objects::nonNull).filter(c->CityJourneys.at(city,c,place("doctor"),12)).findFirst().orElse(null);}
    static boolean examine(ServerLevel city,NapoliCivicLife.Citizen doctor,NapoliCivicLife.Citizen patient) {
        var v = visit(city,patient.id());
        if (v == null || !v.state().equals("waiting") || !v.kind().equals("doctor")
                || !CityJourneys.at(city,patient,place("doctor"),12) || !onDuty(city,doctor,"doctor",place("doctor"))) return false;
        return advance(city,patient,doctor,v,40,"");
    }
    static boolean municipalityReady(ServerLevel city,NapoliCivicLife.Citizen c){var v=visit(city,c.id());if(v==null||!v.kind().equals("municipality"))v=book(city,c,"municipality");return open("municipality",NapoliBroadcast.time(city),NapoliBroadcast.day(city))&&staff(city,"municipality")!=null&&CityJourneys.at(city,c,place("municipality"),8);}
    static void completeMunicipality(ServerLevel city,NapoliCivicLife.Citizen c){var v=visit(city,c.id());var worker=staff(city,"municipality");if(v!=null&&v.kind().equals("municipality")&&worker!=null)put(city,c.id(),new Visit(v.kind(),v.day(),v.booked(),v.due(),"completed",160,worker.id().toString(),city.getGameTime()));}
    static int menu(ServerPlayer p){if(p.level().dimension()!=NapoliMap.LEVEL)return 0;var body=new ArrayList<net.minecraft.server.dialog.body.DialogBody>();for(var entry:Map.of("doctor","Ambulatorio","school","Scuola","municipality","Municipio").entrySet()){
            boolean open=open(entry.getKey(),NapoliBroadcast.time(p.level()),NapoliBroadcast.day(p.level()));body.add(new PlainMessage(Component.literal(entry.getValue()+": "+(!open?"chiuso":staff(p.level(),entry.getKey())==null?"personale momentaneamente assente":"servizio disponibile")),270));}
        p.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(Component.literal("Servizi del quartiere"),Optional.empty(),true,false,DialogAction.CLOSE,body,List.of()),List.of(CitySocial.button("Fermate e prossimi passaggi","/servizi trasporti"), CitySocial.button(CityText.t("pharmacy.title"), "/farmacia")),Optional.empty(),1)));return 1;}
    static void tick(ServerLevel city) {
        var census = NapoliCivicLife.census(city);
        if (census == null) return;
        long day = NapoliBroadcast.day(city), clock = NapoliBroadcast.time(city);
        for (var c : census.people()) {
            if (CityResidentSafety.absent(city,c.id()) || CityPublicOrder.jailed(city,c.id())) continue;
            var life = CitySimulation.life(city,c.id());
            var v = visit(city,c.id());
            if (life.health() < 65 && (v == null || v.day() != day || life.health() < 45 && !v.kind().equals("doctor")))
                v = book(city,c,"doctor");
            if (v != null && v.kind().equals("doctor") && !v.state().equals("completed")) {
                if (!CityJourneys.at(city,c,place("doctor"),12)) continue;
                if (v.day() != day) v = book(city,c,"doctor");
                if (v.state().equals("booked")) {
                    v = new Visit(v.kind(),v.day(),v.booked(),v.due(),"waiting",v.progress(),v.provider(),city.getGameTime());
                    put(city,c.id(),v);
                }
                var doctor = staff(city,"doctor");
                if (doctor != null) examine(city,doctor,c);
                continue;
            }
            // A pupil who never materializes has no entity tick to book the lesson.
            if (city.getEntity(c.id()) == null && c.age(day) >= 3 && c.age(day) < NapoliCivicLife.ADULT_AGE
                    && open("school",clock,day) && CityJourneys.at(city,c,place("school"),12)
                    && CitySimulation.activity(city,c,life,clock) == NapoliHouseholds.Activity.SCHOOL
                    && (!DistrictLife.resident(c) || DistrictLife.provider(city,c,true) == null)) {
                advanceSchool(city,c,book(city,c,"school"));
            }
        }
    }
    static void register(){ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%40==0){var city=s.getLevel(NapoliMap.LEVEL);if(city!=null)tick(city);}});CommandRegistrationCallback.EVENT.register((d,a,e)->d.register(Commands.literal("servizi").executes(c->menu(c.getSource().getPlayerOrException()))));}
    private CityServices(){}
}
