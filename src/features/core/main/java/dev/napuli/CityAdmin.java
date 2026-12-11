package dev.napuli;

import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

/** Administrative entry points for the existing resident, property and economy systems. */
final class CityAdmin {
    private static final AttachmentType<Set<UUID>> MANUAL=AttachmentRegistry.<Set<UUID>>builder()
            .persistent(UUIDUtil.CODEC.listOf().xmap(Set::copyOf,List::copyOf)).buildAndRegister(Napuli.id("manual_residents"));
    private static final Set<NapoliResident.Role> SPAWNABLE=Set.of(NapoliResident.Role.PASSERBY,NapoliResident.Role.TURISTA,
            NapoliResident.Role.MUSICISTA,NapoliResident.Role.BUSKER,NapoliResident.Role.PIZZAIOLO,NapoliResident.Role.PESCATORE,
            NapoliResident.Role.MERCATANTE,NapoliResident.Role.SHIFT_WORKER,NapoliResident.Role.SHIFT_LEAD,NapoliResident.Role.CARABINIERE);

    static void register(){
        ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->{
            if(!(entity instanceof NapoliResident)||!(entity.level() instanceof ServerLevel city))return;
            var ids=city.getAttachedOrElse(MANUAL,Set.of());
            if(!ids.contains(entity.getUUID()))return;
            var remaining=new HashSet<>(ids);remaining.remove(entity.getUUID());city.setAttached(MANUAL,Set.copyOf(remaining));
        });
    }

    static LiteralArgumentBuilder<CommandSourceStack> addTo(LiteralArgumentBuilder<CommandSourceStack> root){
        java.util.function.Predicate<CommandSourceStack> operator=Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
        return root.then(CityPlaces.commands()).then(CityMarket.commands()).then(npcCommands())
                .then(Commands.literal("city").then(Commands.literal("stats").executes(c->stats(c.getSource())))
                        .then(Commands.literal("catalog").requires(operator).executes(c->CityCatalog.export(c.getSource()))))
                .then(Commands.literal("debug").requires(operator)
                        .then(Commands.literal("performance").executes(c->performance(c.getSource()))))
                .then(Commands.literal("config").requires(operator).executes(c->config(c.getSource())))
                .then(Commands.literal("economy").then(Commands.literal("balance").executes(c->{
                    var player=c.getSource().getPlayerOrException();
                    return CityPlaces.success(c.getSource(),"Portafoglio · "+NapoliStreet.cash(player)+" €.");
                })))
                .then(Commands.literal("property").then(Commands.literal("buy").then(Commands.argument("casa",StringArgument.word())
                        .executes(c->CompanionHousing.quote(c.getSource().getPlayerOrException(),"compra/"+StringArgument.getString(c,"casa"))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> npcCommands(){
        java.util.function.Predicate<CommandSourceStack> operator=Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
        var spawn=Commands.literal("spawn").requires(operator);
        for(var role:SPAWNABLE)spawn.then(Commands.literal(role.id()).then(Commands.argument("quantita",IntegerArgument.integer(1,8))
                .executes(c->spawn(c.getSource(),role,IntegerArgument.getInteger(c,"quantita")))));
        return Commands.literal("npc").then(spawn)
                .then(Commands.literal("remove").requires(operator).then(Commands.argument("raggio",IntegerArgument.integer(1,64))
                        .executes(c->remove(c.getSource(),IntegerArgument.getInteger(c,"raggio")))))
                .then(Commands.literal("info").executes(c->info(c.getSource())))
                .then(Commands.literal("profilo").then(Commands.argument("numero",IntegerArgument.integer(1,5_000_000))
                        .executes(c->candidate(c.getSource(),IntegerArgument.getInteger(c,"numero")))))
                .then(Commands.literal("ammetti").requires(operator).then(Commands.argument("numero",IntegerArgument.integer(1,5_000_000))
                        .then(Commands.argument("casa",StringArgument.word()).executes(c->{
                            var source=c.getSource();
                            boolean ok=source.getLevel().dimension()==NapoliMap.LEVEL&&CityPopulationReserve.admit(source.getLevel(),
                                    IntegerArgument.getInteger(c,"numero"),StringArgument.getString(c,"casa"));
                            return ok?CityPlaces.success(source,"Nuovo profilo ammesso. Seguirà la simulazione standard."):
                                    CityPlaces.fail(source,"Controlla il limite del censimento, il numero di riserva e la capienza della casa libera e caricata.");
                        }))));
    }

    private static int activeResidents(ServerLevel city){
        int count=0;
        for(var entity:city.getAllEntities())if(entity instanceof NapoliResident&&entity.isAlive())count++;
        return count;
    }

    private static int spawn(CommandSourceStack source,NapoliResident.Role role,int requested){
        var city=source.getLevel();
        if(city.dimension()!=NapoliMap.LEVEL)return CityPlaces.fail(source,"Il comando richiede una posizione a Napoli.");
        BlockPos at=BlockPos.containing(source.getPosition());
        var ids=new HashSet<>(city.getAttachedOrElse(MANUAL,Set.of()));
        int here=city.getEntitiesOfClass(NapoliResident.class,new AABB(at).inflate(24),NapoliResident::isAlive).size();
        int budget=Math.min(requested,Math.min(CityLifeConfig.settings.manualResidentLimit-ids.size(),
                Math.min(CityLifeConfig.settings.visibleResidentsMaximum-activeResidents(city),CityLifeConfig.settings.visibleResidentsPerPlayer-here)));
        if(budget<=0)return CityPlaces.fail(source,"Limite dei residenti raggiunto in questa zona o nel mondo.");
        int added=0;
        for(var cursor:BlockPos.spiralAround(at,8,net.minecraft.core.Direction.EAST,net.minecraft.core.Direction.SOUTH)){
            var pos=cursor.immutable();if(pos.equals(at)||!CityAccessibility.walkable(city,pos))continue;
            var npc=NapoliResident.create(city,role,pos,0);
            if(!city.noCollision(npc)||!city.addFreshEntity(npc))continue;
            ids.add(npc.getUUID());if(++added==budget)break;
        }
        if(added==0)return CityPlaces.fail(source,"Nessuno spazio percorribile e libero nei chunk caricati.");
        city.setAttached(MANUAL,Set.copyOf(ids));
        CityPlaces.success(source,"Creati "+added+" residenti manuali su "+requested+" richiesti.");
        return added;
    }

    private static int remove(CommandSourceStack source,int radius){
        var city=source.getLevel();if(city.dimension()!=NapoliMap.LEVEL)return CityPlaces.fail(source,"Esegui il comando a Napoli.");
        var ids=new HashSet<>(city.getAttachedOrElse(MANUAL,Set.of()));
        int removed=0;
        for(var npc:city.getEntitiesOfClass(NapoliResident.class,new AABB(BlockPos.containing(source.getPosition())).inflate(radius),
                n->n.distanceToSqr(source.getPosition())<=radius*radius&&(ids.contains(n.getUUID())||CityVenues.adminSpawned(n)))){
            ids.remove(npc.getUUID());npc.discard();removed++;
        }
        if(removed>0)city.setAttached(MANUAL,Set.copyOf(ids));
        CityPlaces.success(source,"Residenti manuali rimossi: "+removed+".");return removed;
    }

    private static int info(CommandSourceStack source){
        var city=source.getLevel();var at=BlockPos.containing(source.getPosition());
        if(city.dimension()!=NapoliMap.LEVEL)return CityPlaces.fail(source,"Esegui il comando a Napoli.");
        var npc=city.getEntitiesOfClass(NapoliResident.class,new AABB(at).inflate(8)).stream()
                .min(java.util.Comparator.comparingDouble(n->n.distanceToSqr(source.getPosition()))).orElse(null);
        if(npc==null)return CityPlaces.fail(source,"Avvicinati a un residente entro 8 blocchi.");
        var profile=NapoliCivicLife.profile(city,npc.getUUID());
        Component message=Component.literal(npc.getName().getString()+" · "+npc.role().id()+" · "+npc.getUUID());
        if(profile!=null){
            var trade=CityTrades.specialty(city,profile);
            var other=CityJobCatalogue.selectedSpecialty(city,profile);
            message=message.copy().append(" · ").append(trade!=null?trade.name():other!=null?Component.literal(other.label()):profession(profile.profession()))
                    .append(" · "+profile.property()+" · "+profile.balance()+" €");
        }
        Component description=message;source.sendSuccess(()->description,false);return 1;
    }

    private static int candidate(CommandSourceStack source,int number){
        var city=source.getServer().getLevel(NapoliMap.LEVEL);
        var profile=city==null?null:CityPopulationReserve.candidate(city,number);
        if(profile==null)return CityPlaces.fail(source,"Numero fuori dalla riserva configurata.");
        var message=Component.literal("Riserva n. "+number+" · "+profile.name()+" · "+profile.age()+" anni · mestiere preferito ")
                .append(profession(profile.profession())).append(" · "+profile.savings()+" €");
        source.sendSuccess(()->message,false);return 1;
    }

    static Component profession(NapoliCivicLife.Job job){return Component.translatable(job==null?"napuli.civic.no_job":job.key());}
    static int jobs(CommandSourceStack source,int page){
        var ids=CityTradesCatalog.ids();
        if(source.getEntity() instanceof ServerPlayer player)return CityTradeCommands.list(player,ids,page,"napuli job list");
        int first=CityTradeCommands.first(page,ids.size());
        for(String id:ids.subList(first,Math.min(first+CityPlaces.PAGE_SIZE,ids.size())))
            source.sendSuccess(()->CityTradeCommands.name(id).copy().append(" · ").append(CityTradeCommands.brief(id)),false);
        return 1;
    }

    static int assign(CommandSourceStack source,String value,String jobId){
        var city=source.getServer().getLevel(NapoliMap.LEVEL);
        if(city==null)return CityPlaces.fail(source,"Napoli non caricata.");
        var trade=CityTradesCatalog.trade(jobId);
        var job=trade==null?CityTradesCatalog.legacy(jobId):trade.base();
        if(job==null||trade!=null&&!trade.enabled(city))return CityPlaces.fail(source,"Mestiere sconosciuto o non disponibile.");
        UUID id;
        try{id=UUID.fromString(value);}catch(IllegalArgumentException invalid){return CityPlaces.fail(source,"UUID non valido. Usa /napuli npc info.");}
        var citizen=NapoliCivicLife.profile(city,id);var census=NapoliCivicLife.census(city);
        long day=NapoliBroadcast.day(city);
        if(citizen==null||!CityProfessions.eligible(job,citizen,CitySimulation.life(city,id),day)||citizen.age(day)>=CityLifeConfig.settings.retirementAge)
            return CityPlaces.fail(source,"Il residente non è nel censimento o non soddisfa i requisiti del mestiere.");
        if(CityJobCatalogue.contract(city,id)!=null)
            return CityPlaces.fail(source,"Esiste un contratto privato. Deve chiuderlo il titolare.");
        var pending=CityOccupations.task(city,id);
        if(pending!=null&&pending.cargo()>0)return CityPlaces.fail(source,"Attendi che il residente concluda l'incarico con merce in carico.");
        city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(census.day(),census.people().stream()
                .map(p->p.id().equals(id)?p.withMoney(p.balance(),job.ordinal()):p).toList()));
        CityJobCatalogue.forget(city,id);
        CityTrades.assign(city,citizen,trade);
        source.sendSuccess(()->Component.literal(citizen.name()+" · ").append(CityTradeCommands.name(jobId)),false);return 1;
    }

    private static int stats(CommandSourceStack source){
        var city=source.getServer().getLevel(NapoliMap.LEVEL);
        if(city==null)return CityPlaces.fail(source,"Napoli non caricata.");
        var census=NapoliCivicLife.census(city);
        return CityPlaces.success(source,"Napoli · censiti "+(census==null?0:census.people().size())+" · residenti attivi "+activeResidents(city)
                +" · residenti simulati "+VirtualPopulation.simulatedResidents(city)
                +" · riserva virtuale "+CityPopulationReserve.limit()+" · ammissioni "+CityPopulationReserve.admissions(city)
                +" · virtuali in strada "+VirtualPopulation.active(city)+" · giocatori "+city.players().size()
                +" · mestieri "+CityTradesCatalog.ids().size()+" · luoghi "+CityPlaces.list(city).size()+" · articoli "+CityMarket.catalogSize());
    }

    private static int performance(CommandSourceStack source){
        var server=source.getServer();var vm=Runtime.getRuntime();
        double mspt=server.getAverageTickTimeNanos()/1_000_000.0;
        double cpu=ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean bean?bean.getProcessCpuLoad():-1;
        return CityPlaces.success(source,String.format(Locale.ITALY,"Server · %.2f ms/tick medi · %d giocatori · heap %d/%d MiB · CPU JVM %s",
                mspt,server.getPlayerCount(),(vm.totalMemory()-vm.freeMemory())/1048576,vm.maxMemory()/1048576,
                cpu<0?"n/d":String.format(Locale.ITALY,"%.1f %%",100*cpu))+" · "+CityLoading.status()+" · profilazione "+CityPerformance.enabled());
    }

    private static int config(CommandSourceStack source){
        var settings=CityLifeConfig.settings;
        return CityPlaces.success(source,"config/napulicraft-city.json · mappa protetta "+settings.preserveExistingMap
                +" · luoghi max "+settings.maxRegisteredPlaces+" · attivi per giocatore "+settings.visibleResidentsPerPlayer
                +" · attivi max "+settings.visibleResidentsMaximum+" · mercato "+settings.marketEnabled+" · movida "+settings.nightlifeEnabled);
    }
    private CityAdmin(){}
}
