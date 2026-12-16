package dev.napuli;

import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

/** Registers uses for existing buildings using level data. Registration never changes blocks. */
final class CityPlaces {
    enum Type {
        CASA, NEGOZIO, UFFICIO, SCUOLA, OSPEDALE, STAZIONE, MERCATO, PORTO,
        CHIESA, FABBRICA, RISTORANTE, BAR, DISCOTECA, PIAZZA, STRADA;

        static final Codec<Type> CODEC=Codec.STRING.comapFlatMap(value->{
            try{return DataResult.success(valueOf(value));}
            catch(IllegalArgumentException invalid){return DataResult.error(()->"Tipo di luogo sconosciuto: "+value);}
        },Type::name);

        String id() { return name().toLowerCase(Locale.ROOT); }
        boolean nightlife() { return this == BAR || this == DISCOTECA; }
        boolean business() { return this == NEGOZIO || this == MERCATO || this == RISTORANTE || this == FABBRICA || nightlife(); }
    }

    record Place(String id, Type type, String name, BlockPos entrance, BlockPos min, BlockPos max) {
        static final Codec<Place> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Place::id),
                Type.CODEC.fieldOf("tipo").forGetter(Place::type),
                Codec.STRING.fieldOf("nome").forGetter(Place::name),
                BlockPos.CODEC.fieldOf("ingresso").forGetter(Place::entrance),
                BlockPos.CODEC.fieldOf("min").forGetter(Place::min),
                BlockPos.CODEC.fieldOf("max").forGetter(Place::max)).apply(i, Place::new));

        boolean contains(BlockPos at) {
            return at.getX() >= min.getX() && at.getX() <= max.getX()
                    && at.getY() >= min.getY() && at.getY() <= max.getY()
                    && at.getZ() >= min.getZ() && at.getZ() <= max.getZ();
        }

        AABB bounds() { return new AABB(min.getX(), min.getY(), min.getZ(), max.getX()+1, max.getY()+1, max.getZ()+1); }
        long volume() { return (1L+max.getX()-min.getX())*(1L+max.getY()-min.getY())*(1L+max.getZ()-min.getZ()); }
    }

    static final AttachmentType<Map<String,Place>> PLACES = AttachmentRegistry.<Map<String,Place>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Place.CODEC)).buildAndRegister(Napuli.id("registered_places"));
    static final AttachmentType<Map<String,UUID>> STAFF = AttachmentRegistry.<Map<String,UUID>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, UUIDUtil.CODEC)).buildAndRegister(Napuli.id("registered_place_staff"));
    static final AttachmentType<Map<String,String>> PROPERTY = AttachmentRegistry.<Map<String,String>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Codec.STRING)).buildAndRegister(Napuli.id("registered_place_property"));
    private static final String DEFAULT_CLUB = "serata_umberto";
    static final int PAGE_SIZE = 24;
    private static final class DefaultPlaces {
        static final Map<String,Place> ALL=defaults();
    }

    static void register() {} // Register level attachments before any save is opened.

    static List<Place> list(ServerLevel city) {
        var saved=city.getAttachedOrElse(PLACES,Map.of());
        var all=new ArrayList<>(saved.values());
        if(!CityLifeConfig.settings.preserveExistingMap)all.addAll(DefaultPlaces.ALL.values());
        return all.stream().sorted(Comparator.comparing(Place::id)).toList();
    }

    private static Place builtInClub() {
        BlockPos at=NapoliMap.GALLERY;
        return new Place(DEFAULT_CLUB,Type.DISCOTECA,"Serata alla Galleria Umberto I",at,at.offset(-9,0,-9),at.offset(9,7,9));
    }

    private static Map<String,Place> defaults(){
        var defaults=new HashMap<String,Place>();
        var club=builtInClub();defaults.put(club.id(),club);
        var sectors=CityMarket.Sector.values();int index=0;
        for(var district:DistrictLife.districts()){
            var sector=sectors[index++%(sectors.length-1)];
            var shop=district.business();var entrance=shop.entrance();
            var box=net.minecraft.world.level.levelgen.structure.BoundingBox.encapsulatingPositions(List.of(entrance,shop.inside(),shop.counter())).orElseThrow();
            String category=sector.name().toLowerCase(Locale.ROOT);
            String id="banco_"+sector.ordinal()+"_"+district.id();
            defaults.put(id,new Place(id,Type.NEGOZIO,category.substring(0,1).toUpperCase(Locale.ROOT)+category.substring(1)+" · "+district.name(),
                    entrance,new BlockPos(box.minX()-2,box.minY()-1,box.minZ()-2),
                    new BlockPos(box.maxX()+2,box.maxY()+4,box.maxZ()+2)));
        }
        return Map.copyOf(defaults);
    }

    static Place find(ServerLevel city,String id) {
        var place=city.getAttachedOrElse(PLACES,Map.of()).get(id);
        if(place==null&&!CityLifeConfig.settings.preserveExistingMap)return DefaultPlaces.ALL.get(id);
        return place;
    }

    static Place nearestInside(ServerLevel city,BlockPos at,boolean clubsOnly) {
        return list(city).stream().filter(p->(!clubsOnly||p.type().nightlife())&&p.contains(at))
                .min(Comparator.comparingLong(Place::volume)).orElse(null);
    }

    static boolean insert(ServerLevel city,String id,Type type,String name,BlockPos entrance,BlockPos first,BlockPos second) {
        if(!id.matches("[a-z0-9_]{1,28}")||id.equals(DEFAULT_CLUB)||id.startsWith("banco_")||name.isBlank()||name.length()>64)return false;
        BlockPos min=new BlockPos(Math.min(first.getX(),second.getX()),Math.min(first.getY(),second.getY()),Math.min(first.getZ(),second.getZ()));
        BlockPos max=new BlockPos(Math.max(first.getX(),second.getX()),Math.max(first.getY(),second.getY()),Math.max(first.getZ(),second.getZ()));
        var place=new Place(id,type,name.strip(),entrance.immutable(),min,max);
        if(!place.contains(entrance)||max.getX()-min.getX()>127||max.getZ()-min.getZ()>127||max.getY()-min.getY()>47
                ||!city.isInWorldBounds(min)||!city.isInWorldBounds(max)||!CityAccessibility.walkable(city,entrance))return false;
        var places=new HashMap<>(city.getAttachedOrElse(PLACES,Map.of()));
        if(places.size()>=CityLifeConfig.settings.maxRegisteredPlaces||places.containsKey(id))return false;
        places.put(id,place);
        city.setAttached(PLACES,Map.copyOf(places));
        return true;
    }

    static boolean remove(ServerLevel city,String id) {
        if(CityMarket.hasBusiness(city,id))return false;
        var places=new HashMap<>(city.getAttachedOrElse(PLACES,Map.of()));
        if(places.remove(id)==null)return false;
        city.setAttached(PLACES,Map.copyOf(places));
        CityMarket.removeData(city,id);
        var staff=new HashMap<>(city.getAttachedOrElse(STAFF,Map.of()));staff.remove(id);city.setAttached(STAFF,Map.copyOf(staff));
        var homes=new HashMap<>(city.getAttachedOrElse(PROPERTY,Map.of()));homes.remove(id);city.setAttached(PROPERTY,Map.copyOf(homes));
        return true;
    }

    static int catalog(ServerPlayer player,int page,boolean nightlife) {
        var city=player.level().getServer().getLevel(NapoliMap.LEVEL);
        var places=city==null?List.<Place>of():list(city).stream().filter(p->!nightlife||p.type().nightlife()).toList();
        var rows=new ArrayList<CompanionBoard.Entry>();
        int first=Math.min(Math.max(0,page-1),(Math.max(1,places.size())-1)/PAGE_SIZE)*PAGE_SIZE;
        for(var place:places.subList(first,Math.min(first+PAGE_SIZE,places.size()))){
            String detail=place.type().id()+" · "+place.id()+" · "+place.entrance().toShortString();
            if(place.type().nightlife())detail+=" · "+CityMovida.hours(city,place);
            rows.add(new CompanionBoard.Entry(place.name(),detail,"luoghi info "+place.id()));
        }
        String command=nightlife?"movida elenco ":"luoghi pagina ";
        if(first>0)rows.add(new CompanionBoard.Entry("Pagina precedente","",command+(first/PAGE_SIZE)));
        if(first+PAGE_SIZE<places.size())rows.add(new CompanionBoard.Entry("Pagina successiva","",command+(first/PAGE_SIZE+2)));
        if(rows.isEmpty())rows.add(new CompanionBoard.Entry("Nessun luogo registrato","I luoghi della mappa possono essere registrati dagli operatori.",""));
        return CityCompanion.show(player,nightlife?"movida":"luoghi",nightlife?"Locali e serate":"Edifici registrati",rows);
    }

    static int detail(ServerPlayer player,String id) {
        var city=player.level().getServer().getLevel(NapoliMap.LEVEL);
        var place=city==null?null:find(city,id);
        if(place==null)return CityCompanion.fail(player,"Luogo sconosciuto.");
        var rows=new ArrayList<CompanionBoard.Entry>();
        rows.add(new CompanionBoard.Entry("Segui a piedi",place.entrance().toShortString(),"luoghi vai "+id));
        if(place.type().business())rows.add(new CompanionBoard.Entry("Banco e catalogo","Prezzi, scorte e ritiro ordini.","attivita apri "+id));
        if(place.type().nightlife())rows.add(new CompanionBoard.Entry("Serata",CityMovida.hours(city,place),"movida entra "+id));
        var home=city.getAttachedOrElse(PROPERTY,Map.of()).get(id);
        if(home!=null)rows.add(new CompanionBoard.Entry("Proprietà","Apri la scheda della casa collegata.","compagno casa "+home));
        return CityCompanion.show(player,"luogo_registrato",place.name(),rows);
    }

    static void register(com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("luoghi").executes(c->catalog(c.getSource().getPlayerOrException(),1,false))
                .then(Commands.literal("pagina").then(Commands.argument("pagina",IntegerArgument.integer(1))
                        .executes(c->catalog(c.getSource().getPlayerOrException(),IntegerArgument.getInteger(c,"pagina"),false))))
                .then(Commands.literal("info").then(Commands.argument("id",StringArgument.word())
                        .executes(c->detail(c.getSource().getPlayerOrException(),StringArgument.getString(c,"id")))))
                .then(Commands.literal("vai").then(Commands.argument("id",StringArgument.word()).executes(c->{
                    var player=c.getSource().getPlayerOrException();
                    var place=CityCompanion.inCity(player)?find(player.level(),StringArgument.getString(c,"id")):null;
                    if(place==null)return CityCompanion.fail(player,"Per seguire il percorso, entra a Napoli e scegli un luogo valido.");
                    CityCompanion.pin(player,new CityCompanion.Goal(place.name(),place.entrance()));
                    return 1;
                }))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> commands() {
        java.util.function.Predicate<CommandSourceStack> operator=Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
        var register=Commands.literal("register").requires(operator);
        for(var type:Type.values()){
            var name=Commands.argument("nome",StringArgument.greedyString()).executes(c->{
                var source=c.getSource();var city=source.getLevel();
                if(city.dimension()!=NapoliMap.LEVEL)return fail(source,"Registra gli edifici dalla dimensione Napoli.");
                String id=StringArgument.getString(c,"id");
                boolean ok=insert(city,id,type,StringArgument.getString(c,"nome"),BlockPos.containing(source.getPosition()),
                        BlockPosArgument.getBlockPos(c,"angolo1"),BlockPosArgument.getBlockPos(c,"angolo2"));
                return ok?success(source,"Registrato "+id+". Il tuo blocco è l'ingresso.")
                        :fail(source,"Controlla ID, limite della mappa registrata, dimensione dell'area e ingresso percorribile dentro gli angoli.");
            });
            var corners=Commands.argument("angolo1",BlockPosArgument.blockPos())
                    .then(Commands.argument("angolo2",BlockPosArgument.blockPos()).then(name));
            register.then(Commands.literal(type.id()).then(Commands.argument("id",StringArgument.word()).then(corners)));
        }
        return Commands.literal("map").then(register).then(Commands.literal("analyze").executes(c->analyze(c.getSource())))
                .then(Commands.literal("remove").requires(operator).then(Commands.argument("id",StringArgument.word()).executes(c->{
                    var source=c.getSource();var id=StringArgument.getString(c,"id");
                    return source.getLevel().dimension()==NapoliMap.LEVEL&&remove(source.getLevel(),id)
                            ?success(source,"Rimosso il riferimento "+id):fail(source,"Luogo non trovato oppure attività in gestione.");
                })))
                .then(Commands.literal("staff").requires(operator).then(Commands.argument("id",StringArgument.word())
                        .then(Commands.argument("npc",StringArgument.word()).executes(c->staff(c.getSource(),StringArgument.getString(c,"id"),StringArgument.getString(c,"npc"))))))
                .then(Commands.literal("property").requires(operator).then(Commands.argument("id",StringArgument.word())
                        .then(Commands.argument("casa",StringArgument.word()).executes(c->property(c.getSource(),StringArgument.getString(c,"id"),StringArgument.getString(c,"casa"))))));
    }

    private static int staff(CommandSourceStack source,String id,String target) {
        var city=source.getLevel();var place=find(city,id);
        if(city.dimension()!=NapoliMap.LEVEL||place==null||!place.type().business())return fail(source,"Indica un'attività registrata a Napoli.");
        var staff=new HashMap<>(city.getAttachedOrElse(STAFF,Map.of()));
        if(target.equals("nessuno"))staff.remove(id);
        else{
            UUID uuid;
            try{uuid=UUID.fromString(target);}catch(IllegalArgumentException invalid){return fail(source,"Usa l'UUID del residente indicato da /napuli npc info.");}
            if(NapoliCivicLife.profile(city,uuid)==null&&!(city.getEntity(uuid) instanceof NapoliResident))return fail(source,"Residente non trovato.");
            staff.put(id,uuid);
        }
        city.setAttached(STAFF,Map.copyOf(staff));
        CityMarket.resetStaffRank(city,id);
        return success(source,"Personale collegato per "+place.name()+".");
    }

    private static int property(CommandSourceStack source,String id,String home) {
        var city=source.getLevel();var place=find(city,id);
        if(city.dimension()!=NapoliMap.LEVEL||place==null||place.type()!=Type.CASA||CityLivingHomes.find(home)==null)
            return fail(source,"Indica un edificio registrato come casa e un ID della proprietà esistente.");
        var linked=new HashMap<>(city.getAttachedOrElse(PROPERTY,Map.of()));linked.put(id,home);city.setAttached(PROPERTY,Map.copyOf(linked));
        return success(source,"Proprietà "+home+" collegata a "+place.name()+".");
    }

    private static int analyze(CommandSourceStack source) {
        var city=source.getServer().getLevel(NapoliMap.LEVEL);
        if(city==null)return fail(source,"La dimensione Napoli non è caricata.");
        var places=list(city);int checked=0,blocked=0;
        for(var place:places){
            if(!city.hasChunkAt(place.entrance()))continue;
            checked++;
            if(!CityAccessibility.walkable(city,place.entrance())){
                blocked++;
                if(blocked<=8)success(source,"Ingresso da controllare · "+place.id()+" · "+place.entrance().toShortString());
            }
        }
        return success(source,"Mappa · "+NapoliAtlas.PLACES.size()+" mete dell'atlante · "+CityLivingHomes.all().size()+" abitazioni note · "
                +places.size()+" luoghi registrati · "+checked+" accessi caricati, "+blocked+" da controllare. "+(places.size()-checked)+" accessi fuori dai chunk caricati.");
    }

    static int success(CommandSourceStack source,String message){source.sendSuccess(()->Component.literal(message),false);return 1;}
    static int fail(CommandSourceStack source,String message){source.sendFailure(Component.literal(message));return 0;}
    private CityPlaces(){}
}
