package dev.napuli;

import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A recorded specialty refines a census profession without changing its saved ordinal or AI. */
final class CityJobCatalogue {
    record Specialty(String id, NapoliCivicLife.Job base, String label) {}
    private static final Map<String,Specialty> BY_ID = load();
    private static final List<Specialty> ALL = List.copyOf(BY_ID.values());
    private static final Map<NapoliCivicLife.Job,List<Specialty>> BY_JOB = ALL.stream()
            .collect(java.util.stream.Collectors.groupingBy(Specialty::base));
    private static final AttachmentType<Map<String,String>> SPECIALTIES = AttachmentRegistry.<Map<String,String>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Codec.STRING)).buildAndRegister(Napuli.id("job_specialties"));

    /** Money for outstanding shifts remains in escrow even when the employer is offline. */
    record Contract(String employer,String specialty,int wage,int remaining,int worked,long firstDay,long settledDay,int previousJob,boolean active,int stocked) {
        static final Codec<Contract> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("employer").forGetter(Contract::employer),
                Codec.STRING.fieldOf("specialty").forGetter(Contract::specialty),
                Codec.intRange(1,1000).fieldOf("wage").forGetter(Contract::wage),
                Codec.intRange(0,7).fieldOf("remaining").forGetter(Contract::remaining),
                Codec.intRange(0,7).fieldOf("worked").forGetter(Contract::worked),
                Codec.LONG.fieldOf("first_day").forGetter(Contract::firstDay),
                Codec.LONG.fieldOf("settled_day").forGetter(Contract::settledDay),
                Codec.INT.fieldOf("previous_job").forGetter(Contract::previousJob),
                Codec.BOOL.fieldOf("active").forGetter(Contract::active),
                Codec.intRange(0,7).fieldOf("stocked").forGetter(Contract::stocked)).apply(i,Contract::new));
        boolean payable(long day) { return active && remaining > 0 && day >= firstDay && day > settledDay; }
        Contract paid(long day,boolean addedToShop) { return new Contract(employer,specialty,wage,remaining-1,worked+1,firstDay,day,previousJob,remaining>1,stocked+(addedToShop?1:0)); }
    }
    private static final AttachmentType<Map<String,Contract>> CONTRACTS = AttachmentRegistry.<Map<String,Contract>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Contract.CODEC)).buildAndRegister(Napuli.id("private_employment"));

    private static Map<String,Specialty> load() {
        var list = new LinkedHashMap<String,Specialty>();
        var resource = Objects.requireNonNull(CityJobCatalogue.class.getResourceAsStream("/data/napuli/city/jobs.txt"));
        try (var reader = new BufferedReader(new InputStreamReader(resource, StandardCharsets.UTF_8))) {
            for (String line; (line=reader.readLine())!=null;) {
                if (line.isBlank()) continue;
                String[] fields = line.split("\\|");
                var job = NapoliCivicLife.Job.valueOf(fields[0]);
                for (int i=1;i<fields.length;i++) {
                    String slug = Normalizer.normalize(fields[i],Normalizer.Form.NFD).replaceAll("\\p{M}","")
                            .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","_");
                    String id = fields[0].toLowerCase(Locale.ROOT)+"."+slug;
                    if (list.put(id,new Specialty(id,job,fields[i]))!=null) throw new IllegalStateException("Mansione duplicata: "+id);
                }
            }
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        return Collections.unmodifiableMap(list);
    }
    static int size() { return ALL.size(); }
    static Specialty at(int index) { return ALL.get(index); }
    static Specialty specialty(ServerLevel city,NapoliCivicLife.Citizen c) {
        if (c.profession()==null) return null;
        var selected=selectedSpecialty(city,c);
        if (selected!=null) return selected;
        var possible=BY_JOB.get(c.profession());
        return possible.get(Math.floorMod(c.id().hashCode(),possible.size()));
    }
    static Specialty selectedSpecialty(ServerLevel city,NapoliCivicLife.Citizen c) {
        var selected=BY_ID.get(city.getAttachedOrElse(SPECIALTIES,Map.of()).get(c.id().toString()));
        return selected!=null&&selected.base()==c.profession()?selected:null;
    }
    static boolean hasOperatorSpecialty(ServerLevel city,NapoliCivicLife.Citizen citizen) {
        var selected=selectedSpecialty(city,citizen);
        if(selected==null)return false;
        var agreement=contract(city,citizen.id());
        return agreement==null||!agreement.specialty().equals(selected.id());
    }
    static void remember(ServerLevel city,UUID id,Specialty s) { update(city,SPECIALTIES,id,s.id()); }
    static void forget(ServerLevel city,UUID id) {
        if(city.getAttachedOrElse(SPECIALTIES,Map.of()).containsKey(id.toString()))update(city,SPECIALTIES,id,null);
    }
    private static <T> void update(ServerLevel city,AttachmentType<Map<String,T>> type,UUID id,T value) {
        var entries=new HashMap<>(city.getAttachedOrElse(type,Map.of()));
        if(value==null) entries.remove(id.toString()); else entries.put(id.toString(),value);
        city.setAttached(type,Map.copyOf(entries));
    }
    static Contract contract(ServerLevel city,UUID id) { return city.getAttachedOrElse(CONTRACTS,Map.of()).get(id.toString()); }
    static Contract activeContract(ServerLevel city,UUID id) {
        var c=contract(city,id);
        return c!=null&&c.active()?c:null;
    }
    static void suspend(ServerLevel city,UUID id,Contract c) {
        update(city,CONTRACTS,id,new Contract(c.employer(),c.specialty(),c.wage(),c.remaining(),c.worked(),
                c.firstDay(),c.settledDay(),c.previousJob(),false,c.stocked()));
    }
    static void paid(ServerLevel city,UUID id,Contract contract,long day) {
        boolean stocked=CityPrivateWorkshop.production(city,contract,product(BY_ID.get(contract.specialty()).base()));
        update(city,CONTRACTS,id,contract.paid(day,stocked));
    }
    private static void changeJob(ServerLevel city,NapoliCivicLife.Citizen citizen,NapoliCivicLife.Job job) {
        var census=NapoliCivicLife.census(city);
        var people=new ArrayList<>(census.people());
        int index=people.indexOf(citizen);
        if(index<0) throw new IllegalStateException("Residente assente dal censimento");
        CityOccupations.normalize(city,citizen,"");
        people.set(index,citizen.withMoney(citizen.balance(),job==null ? -1 : job.ordinal()));
        city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(census.day(),List.copyOf(people)));
        if(citizen.profession()!=job) {
            var l=CitySimulation.life(city,citizen.id());
            CitySimulation.put(city,citizen.id(),l.career(l.health(),l.reputation(),0,0,0,l.memories()));
        }
    }
    private static int message(CommandSourceStack src,String text) {
        src.sendSuccess(()->Component.literal(text),false);return 1;
    }
    private static int fail(CommandSourceStack src,String text) {
        src.sendFailure(Component.literal(text));return 0;
    }
    static List<Specialty> page(String filter,int page) {
        String term=filter.toLowerCase(Locale.ROOT);
        return ALL.stream().filter(s->s.id().contains(term)||s.label().toLowerCase(Locale.ROOT).contains(term))
                .skip((long)(page-1)*10).limit(10).toList();
    }
    private static int list(CommandSourceStack source,String filter,int page) {
        var slice=page(filter,page);
        if(slice.isEmpty())return fail(source,"Nessun mestiere in questa pagina.");
        message(source,"Mestieri · pagina "+page+" · "+ALL.size()+" specializzazioni");
        for(var s:slice) source.sendSuccess(()->Component.translatable(s.base().key()).append(" · "+s.label()+" ["+s.id()+"]"),false);
        return slice.size();
    }
    private static int info(CommandSourceStack src,String id) {
        if(CityTradesCatalog.trade(id)!=null||CityTradesCatalog.legacy(id)!=null){
            src.sendSuccess(()->CityTradeCommands.name(id).copy().append(" · ").append(CityTradeCommands.brief(id)),false);
            return 1;
        }
        var s=BY_ID.get(id);if(s==null)return fail(src,"Mansione sconosciuta. Usa /napuli job list.");
        var j=s.base();
        src.sendSuccess(()->Component.translatable(j.key()).append(" · "+s.label()+" · "+CityProfessions.name(j.category)
                +" · "+(CityProfessions.night(j)?"18:30–04:30":"08:30–16:30")+" · €"+j.wage+"/turno · ")
                .append(new ItemStack(j.category.tool).getHoverName()),false);return 1;
    }
    private static UUID uuid(String text) {
        try{return UUID.fromString(text);}catch(IllegalArgumentException ex){return null;}
    }
    private static int set(CommandSourceStack src,String target,String id,int shifts,boolean privateHire) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return set(src,src.getServer().getLevel(NapoliMap.LEVEL),target,id,shifts,privateHire);
    }
    static int set(CommandSourceStack src,ServerLevel city,String target,String id,int shifts,boolean privateHire) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        UUID worker=uuid(target);var spec=BY_ID.get(id);
        if(city==null||worker==null||spec==null)return fail(src,"Indica l'UUID del residente e l'ID del mestiere dal catalogo.");
        var c=NapoliCivicLife.profile(city,worker);
        if(c==null)return fail(src,"Residente assente dal censimento.");
        long day=NapoliBroadcast.day(city);
        var life=CitySimulation.life(city,worker);
        if(c.age(day)>=CityLifeConfig.settings.retirementAge||!CityProfessions.eligible(spec.base(),c,life,day)
                ||CityResidentSafety.absent(city,worker))return fail(src,"Il residente non ha i requisiti per questo incarico.");
        if(contract(city,worker)!=null)return fail(src,"Esiste già un contratto privato. Deve chiuderlo il titolare.");
        if(privateHire) {
            if(shifts<1||shifts>7)return fail(src,"Sono ammessi contratti da uno a sette turni.");
            ServerPlayer owner=src.getPlayerOrException();
            var actor=city.getEntity(worker);
            if(owner.level()!=city||!(actor instanceof NapoliResident)||owner.distanceToSqr(actor)>64)
                return fail(src,"Parla con il residente da una distanza massima di otto blocchi.");
            if(DistrictLife.resident(c) && c.profession()!=null && c.profession()!=spec.base())
                return fail(src,"Questo residente presta già servizio in una bottega di quartiere.");
            int wage=CityProfessions.wage(spec.base(),c.profession()==spec.base()?life.rank():0);
            int cost=wage*shifts;
            if(NapoliStreet.cash(owner)<cost)return fail(src,"Servono €"+cost+" per anticipare "+shifts+" turni.");
            NapoliStreet.credit(owner,-cost,"expense","Anticipo a "+c.name());
            long firstDay=NapoliBroadcast.time(city)>CityProfessions.start(spec.base())?day+1:day;
            update(city,CONTRACTS,worker,new Contract(owner.getUUID().toString(),id,wage,shifts,0,firstDay,firstDay-1,c.job(),true,0));
        }
        changeJob(city,c,spec.base());
        remember(city,worker,spec);
        if(!privateHire)CityTrades.assign(city,c,null);
        return message(src,c.name()+" · "+spec.label()+(privateHire?" · "+shifts+" turni finanziati.":" · mansione assegnata."));
    }
    static Item product(NapoliCivicLife.Job job) {
        if(job==null)return null;
        return switch(job) {
            case BAKER,PASTRY_CHEF -> Items.BREAD;
            case PIZZA_MAKER -> Napuli.PIZZA;
            case BARISTA -> Napuli.CAFE;
            case FISHER,FISHMONGER -> Items.COD;
            case CARPENTER -> Items.OAK_PLANKS;
            case GARDENER,FLORIST -> Items.POPPY;
            case GROCER -> Items.CARROT;
            case TAILOR -> Items.STRING;
            default -> null;
        };
    }
    private static int close(CommandSourceStack src,String target) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return close(src,src.getServer().getLevel(NapoliMap.LEVEL),target);
    }
    static int close(CommandSourceStack src,ServerLevel city,String target) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer owner=src.getPlayerOrException();UUID worker=uuid(target);
        if(worker==null||city==null)return fail(src,"UUID del residente non valido.");
        var agreement=contract(city,worker);
        if(agreement==null||!agreement.employer().equals(owner.getUUID().toString()))return fail(src,"Questo contratto non è tuo.");
        int refund=agreement.remaining()*agreement.wage();
        if(!NapoliStreet.canCredit(owner,refund))return fail(src,"Il portafoglio non può contenere il rimborso.");
        var c=NapoliCivicLife.profile(city,worker);
        if(agreement.active()&&c!=null&&c.profession()==BY_ID.get(agreement.specialty()).base()) {
            int before=agreement.previousJob();
            changeJob(city,c,before<0||before>=NapoliCivicLife.Job.values().length?null:NapoliCivicLife.Job.values()[before]);
        }
        update(city,CONTRACTS,worker,null);
        update(city,SPECIALTIES,worker,null);
        if(refund>0)NapoliStreet.credit(owner,refund,"income","Restituzione anticipo");
        Item item=product(BY_ID.get(agreement.specialty()).base());
        int unstocked=agreement.worked()-agreement.stocked();
        if(item!=null&&unstocked>0){
            int remaining=unstocked*CityPrivateWorkshop.batchSize(item,agreement.wage());
            while(remaining>0){
                int count=Math.min(remaining,new ItemStack(item).getMaxStackSize());
                var batch=new ItemStack(item,count);owner.getInventory().add(batch);
                if(!batch.isEmpty())owner.spawnAtLocation(owner.level(),batch);
                remaining-=count;
            }
        }
        return message(src,"Contratto chiuso · "+agreement.worked()+" turni svolti · rimborso €"+refund+".");
    }
    private static int nearby(CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p=src.getPlayerOrException();
        for(var npc:p.level().getEntitiesOfClass(NapoliResident.class,p.getBoundingBox().inflate(8))) {
            var c=NapoliCivicLife.profile(p.level(),npc.getUUID());
            if(c!=null)message(src,c.name()+" · "+c.id());
        }
        return 1;
    }
    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,selection)->{
            var jobs=Commands.literal("job").executes(c->list(c.getSource(),"",1));
            jobs.then(Commands.literal("nearby").executes(c->nearby(c.getSource())));
            jobs.then(Commands.literal("list").executes(c->CityAdmin.jobs(c.getSource(),1))
                    .then(Commands.argument("pagina",IntegerArgument.integer(1)).executes(c->CityAdmin.jobs(c.getSource(),IntegerArgument.getInteger(c,"pagina"))))
                    .then(Commands.argument("filtro",StringArgument.word()).executes(c->list(c.getSource(),StringArgument.getString(c,"filtro"),1))
                    .then(Commands.argument("pagina",IntegerArgument.integer(1)).executes(c->list(c.getSource(),StringArgument.getString(c,"filtro"),IntegerArgument.getInteger(c,"pagina"))))));
            jobs.then(Commands.literal("info").then(Commands.argument("mansione",StringArgument.word())
                    .executes(c->info(c.getSource(),StringArgument.getString(c,"mansione")))));
            jobs.then(Commands.literal("assign").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                    .then(Commands.argument("npc",StringArgument.word()).then(Commands.argument("mansione",StringArgument.word())
                    .suggests(SuggestionProviders.serverOnly((server,c,b)->SuggestionContext.suggest(java.util.stream.Stream.concat(
                            CityTradesCatalog.ids().stream(),BY_ID.keySet().stream()),b)))
                    .executes(c->{
                        String npc=StringArgument.getString(c,"npc"), id=StringArgument.getString(c,"mansione");
                        return BY_ID.containsKey(id)?set(c.getSource(),npc,id,0,false):CityAdmin.assign(c.getSource(),npc,id);
                    }))));
            jobs.then(Commands.literal("hire").then(Commands.argument("npc",StringArgument.word()).then(Commands.argument("mansione",StringArgument.word())
                    .then(Commands.argument("turni",IntegerArgument.integer(1,7))
                    .executes(c->set(c.getSource(),StringArgument.getString(c,"npc"),StringArgument.getString(c,"mansione"),IntegerArgument.getInteger(c,"turni"),true))))));
            jobs.then(Commands.literal("fire").then(Commands.argument("npc",StringArgument.word()).executes(c->close(c.getSource(),StringArgument.getString(c,"npc")))));
            jobs.then(Commands.literal("contracts").executes(c->{
                var p=c.getSource().getPlayerOrException();
                var city=p.level().getServer().getLevel(NapoliMap.LEVEL);
                if(city==null)return fail(c.getSource(),"Napoli non è caricata.");
                var entries=city.getAttachedOrElse(CONTRACTS,Map.of()).entrySet().stream().filter(e->e.getValue().employer().equals(p.getUUID().toString())).toList();
                if(entries.isEmpty())return message(c.getSource(),"Nessun contratto privato.");
                for(var entry:entries){var a=entry.getValue();message(c.getSource(),entry.getKey()+" · "+a.specialty()+" · "+a.worked()+" conclusi, "+a.remaining()+" prepagati");}
                return entries.size();
            }));
            var root=Commands.literal("napuli").then(jobs);
            CityPrivateWorkshop.commands(root);
            dispatcher.register(root);
        });
    }
    private CityJobCatalogue() {}
}
