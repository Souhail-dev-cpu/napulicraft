package dev.napuli;

import net.minecraft.commands.arguments.IntegerArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.AABB;
import static net.minecraft.commands.Commands.*;

final class CityVenues {
    private static final AttachmentType<Map<String,String>> MARKERS = AttachmentRegistry
            .<Map<String,String>>builder().persistent(Codec.unboundedMap(Codec.STRING,Codec.STRING))
            .buildAndRegister(Napuli.id("registered_venues"));
    private static final Set<String> TYPES = Set.of("casa","negozio","ufficio","scuola","ospedale","stazione","fabbrica","discoteca","mercato","ristorante","pizzeria");
    private static final String STAFF = "napuli_admin_resident";
    static boolean adminSpawned(NapoliResident npc) { return npc.entityTags().contains(STAFF); }
    static void register() { CityDanceFloor.register(); }
    private record VenueIndex(Map<String,String> source,Map<String,List<BlockPos>> byType){}
    private static final Map<ServerLevel,VenueIndex> INDEX=new WeakHashMap<>();
    static BlockPos nearest(ServerLevel city, BlockPos center, String type, int radius) {
        var markers=city.getAttachedOrElse(MARKERS,Map.of());
        if(markers.isEmpty())return null;
        var index=INDEX.get(city);
        if(index==null||index.source()!=markers){
            var byType=new HashMap<String,List<BlockPos>>();
            for(var entry:markers.entrySet()){
                try{
                    var at=BlockPos.of(Long.parseLong(entry.getKey()));
                    byType.computeIfAbsent(entry.getValue(),ignored->new ArrayList<>()).add(at);
                }catch(NumberFormatException ex){Napuli.LOGGER.warn("Ingresso cittadino con coordinate non valide: {}",entry.getKey());}
            }
            index=new VenueIndex(markers,byType);INDEX.put(city,index);
        }
        BlockPos best=null;
        double distance=(double)radius*radius;
        for(var at:index.byType().getOrDefault(type,List.of())){
            double d=at.distSqr(center);
            if(d<distance || (d==distance && (best==null || at.asLong()<best.asLong()))){distance=d;best=at;}
        }
        return best;
    }
    static void registerPizzeria(ServerLevel city, BlockPos entrance) {
        var markers = city.getAttachedOrElse(MARKERS, Map.of());
        var key = Long.toString(entrance.asLong());
        if (markers.containsKey(key)) return;
        var copy = new HashMap<>(markers);
        copy.put(key, "pizzeria");
        city.setAttached(MARKERS, Map.copyOf(copy));
    }
    private static int reply(CommandSourceStack s,String message) {
        s.sendSuccess(() -> Component.literal(message),false);
        return 1;
    }
    private static int fail(CommandSourceStack s,String message) {
        s.sendFailure(Component.literal(message)); return 0;
    }
    static int mark(ServerPlayer player,String type) {
        var world=player.level();
        if(world.dimension()!=NapoliMap.LEVEL)return fail(player.createCommandSourceStack(),"Questo registro appartiene a Napoli.");
        var copy=new HashMap<>(world.getAttachedOrElse(MARKERS,Map.of()));
        var key=Long.toString(player.blockPosition().asLong());
        if(type==null){
            if(copy.remove(key)==null)return fail(player.createCommandSourceStack(),"Nessun ingresso registrato qui.");
        }
        else if(!NapoliResidentHomes.walkable(world,player.blockPosition()))return fail(player.createCommandSourceStack(),"Scegli un ingresso raggiungibile a piedi.");
        else if(copy.size()<4096 || copy.containsKey(key))copy.put(key,type);
        else return fail(player.createCommandSourceStack(),"Registro pieno (4096 ingressi).");
        world.setAttached(MARKERS,Map.copyOf(copy));
        return reply(player.createCommandSourceStack(),"Registro aggiornato a "+player.blockPosition().toShortString());
    }
    private static int analyze(CommandSourceStack s) {
        var city=s.getLevel();
        if(city.dimension()!=NapoliMap.LEVEL)return fail(s,"Entra nella città di Napoli.");
        var pos=BlockPos.containing(s.getPosition());
        var place=NapoliAtlas.nearest(pos.getX(),pos.getZ());
        var summary=new TreeMap<String,Integer>();
        city.getAttachedOrElse(MARKERS,Map.of()).values().forEach(type->summary.merge(type,1,Integer::sum));
        return reply(s,"Luogo più vicino: "+place.name()+" ("+place.district()+"). Luoghi nell’Atlante: "+NapoliAtlas.PLACES.size()+". Ingressi registrati: "+summary);
    }
    private static int spawn(CommandSourceStack s,NapoliResident.Role role,int amount) {
        var city=s.getLevel(); var origin=BlockPos.containing(s.getPosition());
        if(city.dimension()!=NapoliMap.LEVEL)return fail(s,"Entra nella città di Napoli.");
        int nearby=city.getEntitiesOfClass(NapoliResident.class,new AABB(origin).inflate(24)).size();
        int remaining=Math.min(amount,Math.max(0,32-nearby)),count=0;
        for(int z=-4;z<=4 && count<remaining;z+=2)for(int x=-4;x<=4 && count<remaining;x+=2){
            var at=origin.offset(x,0,z);
            if(!city.hasChunkAt(at)||!NapoliResidentHomes.walkable(city,at)
                    ||!city.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(at).inflate(.3)).isEmpty())continue;
            NapoliResident.spawn(city,role,at,0).addTag(STAFF);count++;
        }
        if(count==0)return fail(s,"Nessun posto libero o limite locale raggiunto.");
        return reply(s,"Residenti creati: "+count+" su "+amount);
    }
    static void commands(LiteralArgumentBuilder<CommandSourceStack> root) {
        java.util.function.Predicate<CommandSourceStack> admin=Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
        var map=literal("map").then(literal("analyze").executes(c->analyze(c.getSource())));
        var register=literal("register").requires(admin);
        for(String type:TYPES)register.then(literal(type).executes(c->mark(c.getSource().getPlayerOrException(),type)));
        root.then(map.then(register).then(literal("unregister").requires(admin).executes(c->mark(c.getSource().getPlayerOrException(),null))));
        var spawn=literal("spawn").requires(admin);
        for(var role:List.of(NapoliResident.Role.PASSERBY,NapoliResident.Role.BUSKER,NapoliResident.Role.TURISTA,NapoliResident.Role.PESCATORE,NapoliResident.Role.PRESEPAIO,NapoliResident.Role.TIFOSO))
            spawn.then(literal(role.id()).then(argument("quantita",IntegerArgument.integer(1,16)).executes(c->spawn(c.getSource(),role,IntegerArgument.getInteger(c,"quantita")))));
        root.then(literal("npc").then(spawn).then(literal("info").executes(c->{
            var s=c.getSource();var origin=BlockPos.containing(s.getPosition());
            var npc=s.getLevel().getEntitiesOfClass(NapoliResident.class,new AABB(origin).inflate(8)).stream()
                    .min(Comparator.comparingDouble(n->n.blockPosition().distSqr(origin))).orElse(null);
            return npc==null?fail(s,"Nessun residente entro 8 blocchi."):reply(s,npc.getName().getString()+" · "+npc.role().id()+" · "+npc.activity()+" · "+npc.getUUID());
        })).then(literal("remove").requires(admin).then(argument("raggio",IntegerArgument.integer(1,64)).executes(c->{
            var s=c.getSource();int radius=IntegerArgument.getInteger(c,"raggio");var at=s.getPosition();
            var list=s.getLevel().getEntitiesOfClass(NapoliResident.class,new AABB(BlockPos.containing(at)).inflate(radius),
                    n->n.entityTags().contains(STAFF)&&n.distanceToSqr(at)<=radius*radius);
            list.forEach(NapoliResident::discard);return reply(s,"Comparse amministrative rimosse: "+list.size());
        }))));
        root.then(literal("property").then(literal("buy").executes(c->{
            var p=c.getSource().getPlayerOrException();
            for(var h:NapoliMergellina.PROPERTIES)if(h.sign().distToCenterSqr(p.position())<=36)return NapoliProperties.buy(p,h.id());
            return fail(c.getSource(),"Avvicinati all’ingresso di una casa in vendita.");
        })));
        root.then(literal("economy").then(literal("balance").executes(c->reply(c.getSource(),"Saldo: € "+NapoliStreet.cash(c.getSource().getPlayerOrException())))));
        root.then(literal("city").then(literal("stats").executes(c->{
            var city=c.getSource().getServer().getLevel(NapoliMap.LEVEL);
            if(city==null)return fail(c.getSource(),"Napoli non caricata.");
            var census=NapoliCivicLife.census(city);
            return reply(c.getSource(),"Anagrafe familiare: "+(census==null?0:census.people().size())+" · Abitanti virtuali: "+VirtualPopulation.remaining(city)+" · Virtuali presenti in strada: "+VirtualPopulation.active(city)+" · Giocatori: "+city.players().size());
        })));
        root.then(literal("debug").requires(admin).then(literal("performance").executes(c->{
            var vm=Runtime.getRuntime();return reply(c.getSource(),"Heap usato: "+((vm.totalMemory()-vm.freeMemory())/1048576)+" MiB · CPU logiche: "+vm.availableProcessors()+" · "+CityLoading.status()+" · Profilazione CSV: "+CityPerformance.enabled());
        })));
        root.then(literal("catalogo").requires(admin).executes(c->{
            try{return reply(c.getSource(),"Catalogo scritto in "+CityInventoryReport.write());}
            catch(java.io.IOException e){Napuli.LOGGER.warn("Esportazione catalogo fallita",e);return fail(c.getSource(),"Impossibile scrivere il catalogo.");}
        }));
        root.then(literal("config").requires(admin).executes(c->reply(c.getSource(),"config/napulicraft-city.json · massimo residenti visibili: "+CityLifeConfig.settings.visibleResidentsMaximum)));
        root.then(literal("reload").requires(admin).executes(c->CityLifeConfig.load()?reply(c.getSource(),"Configurazione cittadina ricaricata."):fail(c.getSource(),"Impossibile ricaricare la configurazione. Restano attive le impostazioni precedenti. Controlla il log del server.")));
        CityDanceFloor.commands(root);
    }
    private CityVenues(){}
}
