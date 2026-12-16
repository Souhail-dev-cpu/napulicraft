package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static dev.napuli.CityText.t;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

/** Shared scheduled public transport for players and census citizens. Empty distant vehicles are virtual. */
final class CityNetwork {
    enum Mode { BUS, TRAM, METRO }
    /** street = the carriageway, curb = where one waits for a bus, post = its sign, lift = the metro shaft at street level, or null */
    record Stop(String id,String name,BlockPos street,BlockPos curb,BlockPos post,BlockPos lift){
        boolean metro(){return lift!=null;}
        /** middle of the station hall, whatever its level */
        BlockPos centre(){return lift.offset(-CityRailway.LIFT,0,-CityRailway.LIFT);}
        BlockPos boarding(Line line){return line.mode()==Mode.METRO?lift.north(3).atY(line.level()+1):curb;}
        BlockPos entrance(){return metro()?lift.north(2):curb;}
        BlockPos sign(){return metro()?lift.offset(2,1,-2):post.above();}
        double away(net.minecraft.world.entity.Entity e){double d=Double.MAX_VALUE;for(var p:metro()?List.of(curb,street,entrance()):List.of(curb,street))d=Math.min(d,Math.hypot(p.getX()+.5-e.getX(),p.getZ()+.5-e.getZ()));return d;}
    }
    record Line(String id,String name,Mode mode,List<String> stops,double speed,int capacity,int level,boolean night){}
    record Leg(String line,String from,String to){static final Codec<Leg> CODEC=RecordCodecBuilder.create(i->i.group(Codec.STRING.fieldOf("line").forGetter(Leg::line),Codec.STRING.fieldOf("from").forGetter(Leg::from),Codec.STRING.fieldOf("to").forGetter(Leg::to)).apply(i,Leg::new));}
    record Ticket(List<Leg> legs,String state,String vehicle,long created,long due,long delay,boolean paid){static final Codec<Ticket> CODEC=RecordCodecBuilder.create(i->i.group(Leg.CODEC.listOf().fieldOf("legs").forGetter(Ticket::legs),Codec.STRING.fieldOf("state").forGetter(Ticket::state),Codec.STRING.fieldOf("vehicle").forGetter(Ticket::vehicle),Codec.LONG.fieldOf("created").forGetter(Ticket::created),Codec.LONG.fieldOf("due").forGetter(Ticket::due),Codec.LONG.fieldOf("delay").forGetter(Ticket::delay),Codec.BOOL.fieldOf("paid").forGetter(Ticket::paid)).apply(i,Ticket::new));}
    record Frame(Vec3 from,Vec3 to,int start,int end,String stop){}
    record Position(Vec3 point,String stop,int phase){}
    record Plan(List<Frame> frames,int cycle,int fleet){}
    private record Edge(String to,Line line,double cost){}
    static final AttachmentType<Ticket> TICKET=AttachmentRegistry.<Ticket>builder().persistent(Ticket.CODEC).buildAndRegister(Napuli.id("public_transport_ticket"));
    static final AttachmentType<Long> PASS=AttachmentRegistry.<Long>builder().persistent(Codec.LONG).copyOnDeath().buildAndRegister(Napuli.id("urban_transfer_valid_until"));
    static final AttachmentType<String> WAYPOINT=AttachmentRegistry.<String>builder().persistent(Codec.STRING).buildAndRegister(Napuli.id("transport_stop_waypoint"));
    static final AttachmentType<Map<String,Ticket>> NPC=AttachmentRegistry.<Map<String,Ticket>>builder().persistent(Codec.unboundedMap(Codec.STRING,Ticket.CODEC)).buildAndRegister(Napuli.id("citizen_transport_tickets"));
    static final AttachmentType<Map<String,Long>> NPC_PASSES=AttachmentRegistry.<Map<String,Long>>builder().persistent(Codec.unboundedMap(Codec.STRING,Codec.LONG)).buildAndRegister(Napuli.id("citizen_transfer_passes"));
    static final AttachmentType<Map<String,Long>> DELAYS=AttachmentRegistry.<Map<String,Long>>builder().persistent(Codec.unboundedMap(Codec.STRING,Codec.LONG)).buildAndRegister(Napuli.id("public_transport_delays"));
    static final AttachmentType<Long> EPOCH=AttachmentRegistry.<Long>builder().persistent(Codec.LONG).buildAndRegister(Napuli.id("public_transport_epoch"));
    private static final Map<ServerLevel,Map<String,Long>> LIVE_DELAYS=new WeakHashMap<>();
    private record CachedPosition(long clock,Position position){}
    private static final Map<ServerLevel,Map<String,CachedPosition>> POSITIONS=new WeakHashMap<>();
    private static final Map<ServerLevel,Map<String,Long>> RESPAWN_AFTER=new WeakHashMap<>();
    private static final int EMPTY_COACH_STALL=160;
    private static final int EMPTY_COACH_COOLDOWN=200;
    private static final Set<UUID> ABOARD=new HashSet<>();
    private static final Map<UUID,Long> WALK_UNTIL=new HashMap<>();
    private static final class Data {static final Map<String,Stop> STOPS=makeStops();static final List<Line> LINES=makeLines();static final Map<String,Plan> PLANS=makePlans();}
    private static final class Connections {
        static final Map<String,Line> BY_ID=lines().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(Line::id,l->l));
        static final Map<String,List<Edge>> EDGES=indexEdges();
        static final List<Stop> ACTIVE_STOPS=stops().stream().filter(s->EDGES.containsKey(s.id())).toList();
    }
    static Collection<Stop> stops(){return Data.STOPS.values();}static List<Line> lines(){return Data.LINES;}static Stop stop(String id){return Data.STOPS.get(id);}static Line line(String id){return id==null?null:Connections.BY_ID.get(id);}static Plan plan(Line line){return Data.PLANS.get(line.id());}
    private static final Map<String,String> METRO_NAMES=Map.ofEntries(Map.entry("scampia_m1","Piscinola - Scampia"),Map.entry("chiaiano","Chiaiano"),Map.entry("frullone","Frullone - San Rocco"),Map.entry("colli_aminei","Colli Aminei"),
        Map.entry("policlinico","Policlinico"),Map.entry("rione_alto","Rione Alto"),Map.entry("montedonzelli","Montedonzelli"),Map.entry("quattro_giornate","Quattro Giornate"),Map.entry("salvator_rosa","Salvator Rosa"),Map.entry("materdei","Materdei"),
        Map.entry("toledo_metro","Toledo"),Map.entry("universita","Università"),Map.entry("duomo_metro","Duomo"),Map.entry("mostra_metro","Mostra"),Map.entry("augusto","Augusto"),Map.entry("lala","Lala"),Map.entry("mergellina_metro","Mergellina"),
        Map.entry("arco_mirelli","Arco Mirelli"),Map.entry("san_pasquale","San Pasquale"),Map.entry("chiaia_metro","Chiaia - Monte di Dio"));
    /** worked out on the real map by tools/real-map/fermate.mjs */
    private static Map<String,Stop> makeStops(){var all=new LinkedHashMap<String,Stop>();
        try(var in=new java.io.InputStreamReader(Objects.requireNonNull(CityNetwork.class.getResourceAsStream("/data/napuli/real_map/fermate.json")),StandardCharsets.UTF_8)){
            for(var e:com.google.gson.JsonParser.parseReader(in).getAsJsonObject().entrySet()){
                if(e.getKey().equals("nisida"))continue;var place=NapoliAtlas.find(e.getKey());var s=e.getValue().getAsJsonObject();
                all.put(e.getKey(),new Stop(e.getKey(),place==null?METRO_NAMES.getOrDefault(e.getKey(),e.getKey()):place.name(),spot(s,"strada"),spot(s,"marciapiede"),spot(s,"palina"),s.has("ascensore")?spot(s,"ascensore"):null));
            }
        }catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
        return Collections.unmodifiableMap(all);
    }
    private static BlockPos spot(com.google.gson.JsonObject stop,String name){var a=stop.getAsJsonArray(name);return new BlockPos(a.get(0).getAsInt(),a.get(1).getAsInt(),a.get(2).getAsInt());}
    private static Line route(String id,String name,Mode mode,int level,String... stops){return new Line(id,name,mode,List.of(stops),mode==Mode.BUS?.51:mode==Mode.TRAM?.62:1.15,mode==Mode.BUS?8:mode==Mode.TRAM?12:16,level,id.equals("N7"));}
    private static List<Line> makeLines(){return List.of(
        route("M1","Metro M1 · Scampia–Direzionale",Mode.METRO,18,"scampia_m1","chiaiano","frullone","colli_aminei","policlinico","rione_alto","montedonzelli","medaglie","vanvitelli","quattro_giornate","salvator_rosa","materdei","mann","dante","toledo_metro","municipio","universita","duomo_metro","garibaldi","direzionale"),
        route("M6","Metro M6 · Mostra–Municipio",Mode.METRO,10,"mostra_metro","augusto","lala","mergellina_metro","arco_mirelli","san_pasquale","chiaia_metro","municipio"),
        route("B1","Bus B1 · Pianura, Soccavo e stadio",Mode.BUS,0,"dante","medaglie","soccavo","pianura","maradona","mostra"),
        route("B2","Bus B2 · Posillipo e Bagnoli",Mode.BUS,0,"mostra","sannazaro","donnanna","marechiaro","virgiliano","pausilypon","scienza","pontile"),
        route("B3","Bus B3 · Sanità e Capodimonte",Mode.BUS,0,"dante","sanita","fontanelle","san_gennaro","capodimonte","secondigliano","scampia"),
        route("B4","Bus B4 · Foria e Centrale",Mode.BUS,0,"dante","mann","cavour","orto","carlo_iii","albergo","duomo","capuana","nazionale","garibaldi"),
        route("B5","Bus B5 · quartieri orientali",Mode.BUS,0,"garibaldi","direzionale","ponticelli","barra","san_giovanni","pietrarsa"),
        route("B6","Bus B6 · Vomero e Chiaia",Mode.BUS,0,"dante","artisti","vanvitelli","santelmo","san_martino","floridiana","amedeo","martiri","vittoria","villa_comunale","sannazaro"),
        route("N7","Bus N7 · collegamento notturno",Mode.BUS,0,"secondigliano","garibaldi","municipio","mercato","carmine"),
        route("T1","Tram T1 · porto e Napoli est",Mode.TRAM,0,"municipio","mercato","carmine","san_giovanni","pietrarsa")
    );}
    static List<BlockPos> walkRoute(BlockPos from,BlockPos to){return CityRoutes.walk(from,to);}
    private static Map<String,Plan> makePlans(){var all=new HashMap<String,Plan>();for(var l:lines()){
        var frames=new ArrayList<Frame>();int clock=0;Vec3 cursor=null;var visits=new ArrayList<String>(l.stops());for(int i=l.stops().size()-2;i>=0;i--)visits.add(l.stops().get(i));
        for(int i=0;i<visits.size()-1;i++){var a=stop(visits.get(i));var b=stop(visits.get(i+1));var lane=l.mode()==Mode.METRO?tunnel(a,b,l.level()):lanes(l.mode()==Mode.BUS?2:1.35,1.6,CityRoutes.driveNodes(a.street(),b.street()));if(lane.isEmpty())throw new IllegalStateException("Disconnected route "+l.id()+": "+a.id()+" -> "+b.id());
            if(cursor==null)cursor=lane.getFirst();if(cursor.distanceTo(lane.getFirst())>.01){int ticks=Math.max(1,(int)Math.ceil(cursor.distanceTo(lane.getFirst())/l.speed()));frames.add(new Frame(cursor,lane.getFirst(),clock,clock+ticks,""));clock+=ticks;cursor=lane.getFirst();}
            frames.add(new Frame(cursor,cursor,clock,clock+80,a.id()));clock+=80;
            for(var next:lane){if(next.distanceTo(cursor)<.01)continue;int ticks=Math.max(1,(int)Math.ceil(cursor.distanceTo(next)/l.speed()));frames.add(new Frame(cursor,next,clock,clock+ticks,""));clock+=ticks;cursor=next;}
        }
        // The terminal dwell and the short lane change close a continuous round trip.
        frames.add(new Frame(cursor,cursor,clock,clock+80,l.stops().getFirst()));clock+=80;Vec3 first=frames.getFirst().from();int last=Math.max(1,(int)Math.ceil(cursor.distanceTo(first)/l.speed()));frames.add(new Frame(cursor,first,clock,clock+last,""));clock+=last;
        all.put(l.id(),new Plan(List.copyOf(frames),clock,Math.clamp((clock+399)/400,2,32)));
    }return Map.copyOf(all);}

    /** to the right of the street line, as far as the street is free */
    static List<Vec3> lanes(double offset, double margin, List<CityRoutes.Node> nodes) {
        return shift(nodes.stream().map(CityRoutes.Node::position).toList(), i -> Math.clamp(nodes.get(i).clear() - margin, 0, offset));
    }
    private static List<Vec3> tunnel(Stop a, Stop b, int level) {
        BlockPos from = a.centre().atY(level + 1), to = b.centre().atY(level + 1);
        return shift(List.of(from, new BlockPos(to.getX(), level + 1, from.getZ()), to), i -> 1.35);
    }
    private static List<Vec3> shift(List<BlockPos> points, java.util.function.IntToDoubleFunction offset) {
        var lane = new ArrayList<Vec3>(points.size());
        for (int j = 0; j < points.size(); j++) {
            var point = points.get(j);
            var before = points.get(Math.max(0, j - 1));
            var after = points.get(Math.min(points.size() - 1, j + 1));
            double dx = after.getX() - before.getX(), dz = after.getZ() - before.getZ();
            double length = Math.max(1, Math.hypot(dx, dz)), aside = offset.applyAsDouble(j);
            lane.add(new Vec3(point.getX() + .5 - dz / length * aside, point.getY(), point.getZ() + .5 + dx / length * aside));
        }
        return lane;
    }
    static Frame frameAt(Plan plan,int phase){int low=0,high=plan.frames().size()-1;while(low<=high){int mid=(low+high)>>>1;var f=plan.frames().get(mid);if(phase<f.start())high=mid-1;else if(phase>=f.end())low=mid+1;else return f;}throw new IllegalStateException("Incomplete transport clock");}
    static Position sample(Line l,int slot,long time){var p=plan(l);int phase=(int)Math.floorMod(time+(long)slot*p.cycle()/p.fleet(),p.cycle());var f=frameAt(p,phase);double t=(double)(phase-f.start())/Math.max(1,f.end()-f.start());var v=f.from().lerp(f.to(),t);return new Position(v,f.stop(),phase);}
    static String vehicleKey(Line l,int slot){return l.id()+"/"+slot;}static UUID vehicleId(String key){return UUID.nameUUIDFromBytes(("napuli:network:"+key).getBytes(StandardCharsets.UTF_8));}
    static long epoch(ServerLevel city){return city.getAttachedOrSet(EPOCH,city.getGameTime());}static Map<String,Long> delays(ServerLevel city){return LIVE_DELAYS.computeIfAbsent(city,k->new HashMap<>(city.getAttachedOrElse(DELAYS,Map.of())));}static long delay(ServerLevel city,String key){return delays(city).getOrDefault(key,0L);}static void delay(ServerLevel city,String key,long amount){delays(city).merge(key,amount,Long::sum);}
    static Position position(ServerLevel city,Line l,int slot){String key=vehicleKey(l,slot);long clock=city.getGameTime()-epoch(city)-delay(city,key);var cache=POSITIONS.computeIfAbsent(city,k->new HashMap<>());var old=cache.get(key);if(old!=null&&old.clock()==clock)return old.position();var result=sample(l,slot,clock);cache.put(key,new CachedPosition(clock,result));return result;}
    static boolean open(ServerLevel city,Line l){long time=NapoliBroadcast.time(city);return !CityWorkIncidents.stopped(city,l.id())&&(l.night()||time>=500&&time<19000)&&!(CityEvents.active(city)&&CityEvents.event(NapoliBroadcast.day(city))==CityEvents.Event.STRIKE);}
    static long until(Line l,int phase,String stop){int best=Integer.MAX_VALUE;for(var f:plan(l).frames())if(f.stop().equals(stop)){if(phase>=f.start()&&phase<f.end())return 0;best=Math.min(best,Math.floorMod(f.start()-phase,plan(l).cycle()));}return best==Integer.MAX_VALUE?-1:best;}
    static long eta(ServerLevel city,Line l,String origin){
        if(!open(city,l))return -1;
        long best=Long.MAX_VALUE,now=city.getGameTime();
        var cooldowns=RESPAWN_AFTER.getOrDefault(city,Map.of());
        for(int slot=0;slot<plan(l).fleet();slot++){
            long cooldown=Math.max(0,cooldowns.getOrDefault(vehicleKey(l,slot),0L)-now);
            int phase=Math.floorMod(position(city,l,slot).phase()+cooldown,plan(l).cycle());
            long wait=until(l,phase,origin);
            if(wait>=0)best=Math.min(best,cooldown+wait);
        }
        return best==Long.MAX_VALUE?-1:best;
    }
    private static Map<String,List<Edge>> indexEdges(){
        var result=new HashMap<String,List<Edge>>();
        for(var line:lines()){
            for(int i=1;i<line.stops().size();i++){
                String from=line.stops().get(i-1),to=line.stops().get(i);
                double cost=Math.sqrt(stop(from).street().distSqr(stop(to).street()))/line.speed()+160;
                result.computeIfAbsent(from,ignored->new ArrayList<>()).add(new Edge(to,line,cost));
                result.computeIfAbsent(to,ignored->new ArrayList<>()).add(new Edge(from,line,cost));
            }
        }
        result.replaceAll((id,edges)->List.copyOf(edges));
        return Map.copyOf(result);
    }

    static List<Leg> itinerary(String from,String to){return itinerary(from,to,line->true);}
    static List<Leg> itinerary(ServerLevel city,String from,String to){
        var open=new HashSet<Line>();
        for(var line:lines())if(open(city,line))open.add(line);
        return itinerary(from,to,open::contains);
    }
    private static List<Leg> itinerary(String from,String to,java.util.function.Predicate<Line> available){
        if(from.equals(to)||!Connections.EDGES.containsKey(from)||!Connections.EDGES.containsKey(to))return List.of();
        record Candidate(String stop,double cost){}
        var queue=new PriorityQueue<Candidate>(Comparator.comparingDouble(Candidate::cost).thenComparing(Candidate::stop));
        var costs=new HashMap<String,Double>();
        var previous=new HashMap<String,Leg>();
        costs.put(from,0.0);
        queue.add(new Candidate(from,0));
        while(!queue.isEmpty()){
            var candidate=queue.remove();
            if(candidate.stop().equals(to))break;
            if(candidate.cost()>costs.getOrDefault(candidate.stop(),Double.MAX_VALUE))continue;
            for(var edge:Connections.EDGES.get(candidate.stop())){
                if(!available.test(edge.line()))continue;
                double cost=candidate.cost()+edge.cost();
                if(cost>=costs.getOrDefault(edge.to(),Double.MAX_VALUE))continue;
                costs.put(edge.to(),cost);
                previous.put(edge.to(),new Leg(edge.line().id(),candidate.stop(),edge.to()));
                queue.add(new Candidate(edge.to(),cost));
            }
        }
        if(!previous.containsKey(to))return List.of();
        var route=new ArrayList<Leg>();
        for(String at=to;!at.equals(from);){
            var leg=previous.get(at);
            if(leg==null)return List.of();
            route.add(leg);
            at=leg.from();
        }
        Collections.reverse(route);
        var merged=new ArrayList<Leg>();
        for(var leg:route){
            if(!merged.isEmpty()&&merged.getLast().line().equals(leg.line())){
                var first=merged.removeLast();
                merged.add(new Leg(first.line(),first.from(),leg.to()));
            }else merged.add(leg);
        }
        return List.copyOf(merged);
    }
    static Stop nearest(BlockPos p){
        Stop nearest=null;
        double closest=Double.POSITIVE_INFINITY;
        for(var stop:Connections.ACTIVE_STOPS){
            double dx=(double)stop.street().getX()-p.getX(),dz=(double)stop.street().getZ()-p.getZ();
            double distance=dx*dx+dz*dz;
            if(distance<closest){closest=distance;nearest=stop;}
        }
        return Objects.requireNonNull(nearest);
    }
    static void npcTicket(ServerLevel city,UUID id,Ticket ticket){
        var current=city.getAttachedOrElse(NPC,Map.of());
        String key=id.toString();
        if(Objects.equals(current.get(key),ticket))return;
        var updated=new HashMap<>(current);
        if(ticket==null)updated.remove(key);else updated.put(key,ticket);
        city.setAttached(NPC,Map.copyOf(updated));
    }
    static boolean inTransit(ServerLevel city,UUID id){var t=city.getAttachedOrElse(NPC,Map.of()).get(id.toString());return t!=null&&(t.state().equals("riding")||t.state().equals("exit"));}
    static boolean commute(NapoliResident npc,ServerLevel city,BlockPos goal){var ticket=city.getAttachedOrElse(NPC,Map.of()).get(npc.getUUID().toString());long now=city.getGameTime();if(ticket!=null){if(ticket.state().equals("riding")||ticket.state().equals("exit")){npc.setActivity(NapoliHouseholds.Activity.COMMUTE);return true;}if(ticket.legs().isEmpty()||line(ticket.legs().getFirst().line())==null){npcTicket(city,npc.getUUID(),null);return false;}var leg=ticket.legs().getFirst();var l=line(leg.line());
            if(!open(city,l)||!nearest(goal).id().equals(ticket.legs().getLast().to())){npcTicket(city,npc.getUUID(),null);return false;}
            long patience=Math.max(1200,Math.min(2400,eta(city,l,leg.from())+400));if(now-ticket.created()>patience){npcTicket(city,npc.getUUID(),null);WALK_UNTIL.put(npc.getUUID(),now+2400);return false;}
            var origin=stop(leg.from());var target=origin.boarding(l);npc.setActivity(NapoliHouseholds.Activity.WAIT);
            if(l.mode()==Mode.METRO&&npc.getY()<target.getY()+5)CityDomestic.move(npc,target);
            else if(l.mode()==Mode.METRO&&origin.entrance().distToCenterSqr(npc.position())<3*3)ride(npc,target);
            else CityDomestic.move(npc,CityRoutines.localGoal(city,npc,l.mode()==Mode.METRO?origin.entrance():target));
            return true;}
        if(goal.distToCenterSqr(npc.position())<96*96||WALK_UNTIL.getOrDefault(npc.getUUID(),0L)>now)return false;var citizen=NapoliCivicLife.profile(city,npc.getUUID());if(citizen==null||citizen.balance()<2&&!hasPass(city,npc.getUUID()))return false;
        var from=nearest(npc.blockPosition());var to=nearest(goal);if(from.street().distToCenterSqr(npc.position())>180*180||to.street().distSqr(goal)>180*180)return false;var route=itinerary(city,from.id(),to.id());if(route.isEmpty()||!open(city,line(route.getFirst().line())))return false;npcTicket(city,npc.getUUID(),new Ticket(route,"waiting","",now,0,0,false));return true;
    }
    static boolean virtualize(NapoliResident npc,ServerLevel city){
        if(!inTransit(city,npc.getUUID()))return false;npc.stopRiding();CityJourneys.unmaterialized(city,npc.getUUID());npc.discard();return true;
    }
    static BlockPos passengerPosition(ServerLevel city,UUID id){
        var ticket=city.getAttachedOrElse(NPC,Map.of()).get(id.toString());if(ticket==null||ticket.legs().isEmpty())return null;var leg=ticket.legs().getFirst();var line=line(leg.line());if(line==null)return null;
        if(ticket.state().equals("riding"))return BlockPos.containing(position(city,line,Integer.parseInt(ticket.vehicle().split("/")[1])).point());
        var at=stop(ticket.state().equals("exit")?leg.to():leg.from());return at==null?null:at.entrance();
    }
    private static boolean restorePassenger(ServerLevel city,NapoliCivicLife.Citizen c,Ticket ticket){
        if(CityJourneys.known(city,c.id())||ticket.legs().isEmpty())return false;var line=line(ticket.legs().getFirst().line());if(line==null)return false;
        int slot=Integer.parseInt(ticket.vehicle().split("/")[1]);var at=BlockPos.containing(position(city,line,slot).point());if(!CityMobility.mayRestore(city,at)||!city.hasChunkAt(at))return false;
        var vehicle=spawn(city,line,slot,false);if(vehicle==null)return false;
        var npc=NapoliResident.create(city,c.profession()==NapoliCivicLife.Job.CARABINIERE?NapoliResident.Role.CARABINIERE:c.woman()?NapoliResident.Role.CIVIC_WOMAN:NapoliResident.Role.CIVIC_MAN,at,0);npc.setUUID(c.id());npc.setCustomName(Component.literal(c.name()));npc.setCivicAge(c.age(NapoliBroadcast.day(city)));
        if(!vehicle.canAddPassenger(npc)||!city.addFreshEntity(npc))return false;
        if(!npc.startRiding(vehicle,true,false)){npc.discard();return false;}CityMobility.markMaterialized(city,c.id());return true;
    }
    private static void virtualTransfer(ServerLevel city,NapoliCivicLife.Citizen c,Ticket ticket){
        long now=city.getGameTime();if(now<ticket.due()||now%20!=0)return;var leg=ticket.legs().getFirst();var l=line(leg.line());var origin=stop(leg.from());
        if(l==null||origin==null||!open(city,l)||now-ticket.created()>2400){npcTicket(city,c.id(),null);if(origin!=null)CityJourneys.put(city,c.id(),CityJourneys.plan(origin.entrance(),CitySimulation.destination(city,c),now,80));return;}
        for(int slot=0;slot<plan(l).fleet();slot++){var at=position(city,l,slot);if(!at.stop().equals(origin.id())||!towards(l,at.phase(),leg.from(),leg.to())||!hasSeat(city,l,vehicleKey(l,slot),c.id()))continue;
            if(!ticket.paid()&&!hasPass(city,c.id())){if(c.balance()<2){npcTicket(city,c.id(),null);return;}buyPass(city,c.id());}
            String key=vehicleKey(l,slot);npcTicket(city,c.id(),new Ticket(ticket.legs(),"riding",key,ticket.created(),arrivalDue(city,l,key,leg.to()),delay(city,key),true));return;
        }
    }
    private static boolean hasPass(ServerLevel city,UUID id){return city.getAttachedOrElse(NPC_PASSES,Map.of()).getOrDefault(id.toString(),0L)>city.getGameTime();}
    private static void buyPass(ServerLevel city,UUID id){var all=new HashMap<>(city.getAttachedOrElse(NPC_PASSES,Map.of()));long now=city.getGameTime();all.values().removeIf(expiry->expiry<=now);all.put(id.toString(),now+6000);city.setAttached(NPC_PASSES,Map.copyOf(all));CityOccupations.money(city,id,-2);WorkEconomy.revenue(city,2);}
    private static boolean human(CityVehicle v){return v.getPassengers().stream().anyMatch(p->p instanceof ServerPlayer);}
    private static boolean hasSeat(ServerLevel city,Line line,String key,UUID passenger){
        var riders=new HashSet<UUID>();var actual=vehicle(city,key);if(actual!=null)for(var actor:actual.getPassengers())
            if(!CityVehicle.serviceDriver(actor))riders.add(actor.getUUID());
        for(var e:city.getAttachedOrElse(NPC,Map.of()).entrySet())if(e.getValue().state().equals("riding")&&e.getValue().vehicle().equals(key))riders.add(UUID.fromString(e.getKey()));
        for(var player:city.players()){var ticket=player.getAttached(TICKET);if(ticket!=null&&ticket.state().equals("riding")&&ticket.vehicle().equals(key))riders.add(player.getUUID());}
        return riders.contains(passenger)||riders.size()<line.capacity();
    }
    private static void remote(ServerLevel city,CityVehicle v){v.discardServiceDrivers();for(var p:List.copyOf(v.getPassengers()))if(p instanceof NapoliResident npc)virtualize(npc,city);v.discard();}
    static CityVehicle vehicle(ServerLevel city,String key){return city.getEntity(vehicleId(key)) instanceof CityVehicle v?v:null;}
    static void ensureStation(ServerLevel city,Stop s){for(var p:s.metro()?List.of(s.curb(),s.lift(),s.centre()):List.of(s.curb()))for(int x=(p.getX()-10)>>4;x<=(p.getX()+10)>>4;x++)for(int z=(p.getZ()-10)>>4;z<=(p.getZ()+10)>>4;z++)city.getChunk(x,z);}
    /** the timetable knows the streets only at their corners: between them the height comes from the paving itself */
    private static Vec3 grounded(ServerLevel city,Line line,Vec3 p,double y){if(line.mode()==Mode.METRO)return p;double ground=LaneDriving.surface(city,p.x,p.z,y);return new Vec3(p.x,Double.isNaN(ground)?y:ground,p.z);}
    private static CityVehicle spawn(ServerLevel city,Line l,int slot,boolean passenger){
        String key=vehicleKey(l,slot);
        var existing=vehicle(city,key);
        if(existing!=null)return existing.ensureRouteDriver(city)?existing:null;
        var cooldowns=RESPAWN_AFTER.get(city);
        if(cooldowns!=null&&cooldowns.getOrDefault(key,0L)>city.getGameTime())return null;
        if(CityJourneys.known(city,vehicleId(key)))return null;
        var position=position(city,l,slot);
        var pos=position.point();
        if(passenger)city.getChunkAt(BlockPos.containing(pos));
        if(!city.hasChunkAt(BlockPos.containing(pos)))return null;
        if(l.mode()!=Mode.METRO)pos=new Vec3(pos.x,CityStreets.walkingHeight((int)Math.floor(pos.x),(int)Math.floor(pos.z))+1,pos.z);
        int kind=l.mode()==Mode.METRO?3:l.mode()==Mode.TRAM?2:1;
        float yaw=coachHeading(l,position.phase());
        var body=CityVehicle.roadBox(pos,yaw,kind);
        if(!city.getEntities((Entity)null,body.inflate(.1,0,.1),RoadTraffic::vehicle).isEmpty())return null;
        var v=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
        if(v==null)return null;
        v.configureNetwork(key,kind);
        v.setUUID(vehicleId(key));v.setPos(pos);v.setYRot(yaw);v.setYHeadRot(yaw);v.setYBodyRot(yaw);
        v.setCustomName(Component.literal(l.name()));v.setCustomNameVisible(true);
        if(!city.addFreshEntity(v))return null;
        if(cooldowns!=null)cooldowns.remove(key);
        if(v.ensureRouteDriver(city))return v;
        v.discard();
        return null;
    }
    private static float coachHeading(Line line,int phase){
        var plan=plan(line);
        var frame=frameAt(plan,phase);
        while(frame.from().distanceToSqr(frame.to())<.0001)
            frame=frameAt(plan,Math.floorMod(frame.start()-1,plan.cycle()));
        var delta=frame.to().subtract(frame.from());
        return (float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
    }

    static void drive(CityVehicle v,ServerLevel city){var pieces=v.networkKey().split("/");var l=line(pieces[0]);if(l==null){remote(city,v);return;}int slot=Integer.parseInt(pieces[1]);long elapsed=city.getGameTime()-v.networkTick;if(elapsed>1)delay(city,v.networkKey(),elapsed-1);v.networkTick=city.getGameTime();if(CityWorkIncidents.stopped(city,l.id())){v.networkBlockedSince=-1;delay(city,v.networkKey(),1);return;}var sample=position(city,l,slot);var target=sample.point();boolean playerAboard=human(v);if(!playerAboard&&city.players().stream().noneMatch(p->p.distanceToSqr(v)<112*112)){remote(city,v);return;}
        var at=BlockPos.containing(target);if(playerAboard)city.getChunkAt(at);
        if(!city.hasChunkAt(at)){if(!playerAboard)remote(city,v);else delay(city,v.networkKey(),1);return;}
        // Extend just the end of the dwell if a late passenger is still in the doorway.
        if (v.boarding() && !sample.stop().isEmpty() && sample.phase()+1 == frameAt(plan(l),sample.phase()).end()) {
            delay(city,v.networkKey(),1);
            RoadDriving.stop(v);
            return;
        }
        if(!open(city,l)&&v.passengerCount()==0){remote(city,v);return;}
        if(!v.ensureRouteDriver(city)){RoadDriving.stop(v);delay(city,v.networkKey(),1);return;}
        var motion=target.subtract(v.position());
        if (l.mode()==Mode.BUS && divertBus(city,v,l,sample,motion)) return;
        if(motion.horizontalDistance()>3){alignClock(city,v,l,sample.phase());return;}
        if (motion.horizontalDistanceSqr() > .0001) {
            var direction = motion.multiply(1, 0, 1).normalize();
            RoadTraffic.signal(v, direction, city.getGameTime());
            var pedestrians = RoadTraffic.watchPedestrians(city, v, direction, 4 + motion.horizontalDistance() * 4,
                    motion.horizontalDistance());
            var frame = frameAt(plan(l), sample.phase());
            float yaw = l.mode() != Mode.METRO || frame.from().distanceTo(frame.to()) > 8
                    ? (float)Math.toDegrees(Math.atan2(-motion.x,motion.z)) : v.getYRot();
            var rotated = CityVehicle.roadBox(v.position(), yaw, v.kind());
            var ground = grounded(city,l,target,v.getY());
            motion = new Vec3(motion.x, Math.clamp(ground.y - v.getY(), -.4, .4), motion.z);
            boolean walled = l.mode() != Mode.METRO && !LaneDriving.bodyFits(city, v, v.position().add(motion), direction, Math.max(ground.y, v.getY()));
            boolean pedestriansAhead = pedestrians.gap() < .75 + motion.horizontalDistance() * 2;
            var crossing = pedestriansAhead ? RoadTraffic.Crossing.CLEAR : RoadTraffic.crossing(city, v, direction);
            if (walled || pedestriansAhead || crossing != RoadTraffic.Crossing.CLEAR
                    || !RoadTraffic.clearStep(city, v, v.getBoundingBox(), rotated.move(motion), .07)) {
                waitForClearance(city,v);
                return;
            }
            LaneDriving.glide(v, motion, yaw);
        } else v.setDeltaMovement(Vec3.ZERO);
        if(v.position().subtract(target).horizontalDistanceSqr()>.35*.35)waitForClearance(city,v);
        else v.networkBlockedSince=-1;
    }

    record Diversion(BlockPos rejoin, int ticksAhead, long started) {}

    static Diversion rejoin(Line line, Position current, long now) {
        int limit=(int)Math.ceil(22/line.speed());
        for (int ticks=1; ; ticks++) {
            var next=sample(line,0,current.phase()+ticks);
            if (!next.stop().isEmpty() || ticks>=limit)
                return new Diversion(BlockPos.containing(next.point()),ticks,now);
        }
    }

    private static boolean divertBus(ServerLevel city,CityVehicle bus,Line line,Position current,Vec3 motion) {
        long now=city.getGameTime();
        if (bus.diversion==null) {
            if (!current.stop().isEmpty() || motion.horizontalDistanceSqr()<.0001 || motion.horizontalDistance()>3) return false;
            var frame=frameAt(plan(line),current.phase());
            double remaining=frame.to().subtract(bus.position()).horizontalDistance();
            if (remaining>=14 && EmergencyTraffic.giveWay(city,bus,line.speed())) {
                bus.diversion=rejoin(line,current,now);
                bus.networkBlockedSince=-1;
                delay(city,bus.networkKey(),1);
                return true;
            }
            double ahead=Math.min(6,remaining);
            if (!RoadDriving.closedAhead(city,bus,motion.normalize().scale(ahead))) return false;
            bus.diversion=rejoin(line,current,now);
        }
        // Hold the timetable while off the line. Only credit the bypassed travel
        // time once physically back on the route, never bypass a scheduled stop.
        var trip=bus.diversion;
        var result=RoadDriving.advance(bus,city,trip.rejoin(),line.speed(),.23);
        if (result==RoadDriving.Result.WAITING && !EmergencyTraffic.yielding(bus)) {
            waitForClearance(city,bus);
            return true;
        }
        bus.networkBlockedSince=-1;
        if (result==RoadDriving.Result.ARRIVED && now-trip.started()>=trip.ticksAhead()) {
            delay(city,bus.networkKey(),-trip.ticksAhead());
            bus.diversion=null;
        } else delay(city,bus.networkKey(),1);
        return true;
    }

    private static void waitForClearance(ServerLevel city,CityVehicle vehicle){
        String key=vehicle.networkKey();
        delay(city,key,1);
        long now=city.getGameTime();
        if(vehicle.networkBlockedSince<0)vehicle.networkBlockedSince=now;
        if(now-vehicle.networkBlockedSince<EMPTY_COACH_STALL||vehicle.passengerCount()>0)return;
        // The schedule advances while the empty vehicle is virtual, so it cannot reappear in the queue.
        RESPAWN_AFTER.computeIfAbsent(city,ignored->new HashMap<>()).put(key,now+EMPTY_COACH_COOLDOWN);
        remote(city,vehicle);
    }
    private static void alignClock(ServerLevel city,CityVehicle vehicle,Line line,int currentPhase){
        double best=Double.MAX_VALUE;int phase=currentPhase;
        for(var frame:plan(line).frames()){var delta=frame.to().subtract(frame.from());double fraction=Math.clamp(vehicle.position().subtract(frame.from()).dot(delta)/Math.max(.0001,delta.lengthSqr()),0,1);var point=frame.from().lerp(frame.to(),fraction);int candidate=frame.start()+(int)(fraction*Math.max(1,frame.end()-frame.start()-1));int behind=Math.floorMod(currentPhase-candidate,plan(line).cycle());double distance=point.subtract(vehicle.position()).horizontalDistanceSqr()+behind*.000001;if(distance<best){best=distance;phase=candidate;}}
        delay(city,vehicle.networkKey(),Math.max(1,Math.floorMod(currentPhase-phase,plan(line).cycle())));
    }
    private static long arrivalDue(ServerLevel city,Line l,String key,String destination){int slot=Integer.parseInt(key.split("/")[1]);var p=position(city,l,slot);long wait=until(l,p.phase(),destination);return city.getGameTime()+Math.max(1,wait);}
    private static Ticket advance(Ticket t,long now){return t.legs().size()==1?null:new Ticket(List.copyOf(t.legs().subList(1,t.legs().size())),"transfer","",now,now+40,0,t.paid());}
    static Ticket process(ServerLevel city,LivingEntity actor,Ticket t,boolean player){if(t.legs().isEmpty())return null;var leg=t.legs().getFirst();var l=line(leg.line());var origin=stop(leg.from());var destination=stop(leg.to());long now=city.getGameTime();if(l==null||origin==null||destination==null)return null;
        if(actor instanceof NapoliResident npc){
            if(t.state().equals("exit")){
                var exit=destination.entrance();
                if(npc.getY()>=exit.getY()-.2&&exit.distToCenterSqr(npc.position())<=4||now-t.created()>1200)return null;
                if(npc.getY()<exit.getY()-5){var foot=exit.atY(npc.getBlockY());if(foot.distToCenterSqr(npc.position())<3*3||now-t.created()>160)ride(npc,exit);else CityDomestic.move(npc,foot);}
                else CityDomestic.move(npc,CityRoutines.localGoal(city,npc,exit));
                return t;
            }
            if(t.state().equals("riding")){
                if(!(npc.getVehicle() instanceof CityVehicle v) || !v.networkKey().equals(t.vehicle()))return null;
                if(now<t.due()+Math.max(0,delay(city,t.vehicle())-t.delay())
                        || destination.boarding(l).distToCenterSqr(v.position())>16*16)return t;
                var where = position(city, l, Integer.parseInt(t.vehicle().split("/")[1]));
                if (!destination.id().equals(where.stop()) || !v.atPlatform()
                        || !VehicleAccess.leave(npc, v, destination.boarding(l))) return t;
                return t.legs().size()==1&&l.mode()==Mode.METRO
                        ?new Ticket(t.legs(),"exit","",now,now,0,true):advance(t,now);
            }
            if(t.state().equals("transfer") || t.state().equals("lift")){
                t=new Ticket(t.legs(),"waiting","",t.created(),0,0,t.paid());
            }
        }
        var board = origin.boarding(l);
        if (actor instanceof ServerPlayer p) {
            if (p.getVehicle() instanceof CityLift) return t;
            if (t.state().equals("exit")) {
                CityCompanion.pin(p,new CityCompanion.Goal(destination.name(),destination.entrance()));
                return null;
            }
            if (t.state().equals("riding")) {
                if (!(p.getVehicle() instanceof CityVehicle car) || !car.networkKey().equals(t.vehicle())) {
                    if (ABOARD.remove(p.getUUID()) || p.isPassenger()) return null;
                    // Reconnect only to a nearby carriage. Never drag a passenger across the map.
                    var v = spawn(city,l,Integer.parseInt(t.vehicle().split("/")[1]),true);
                    if (v!=null && v.distanceToSqr(p)<16*16 && v.canAddPassenger(p) && p.startRiding(v,true,false)) {
                        ABOARD.add(p.getUUID());
                        return t;
                    }
                    if (v==null && now<t.due()) return t;
                    CityCompanion.pin(p,new CityCompanion.Goal(origin.name(),board));
                    return new Ticket(t.legs(),"waiting","",now,0,0,t.paid());
                }
                if (now<t.due()+Math.max(0,delay(city,t.vehicle())-t.delay())
                        || destination.boarding(l).distToCenterSqr(car.position())>16*16) return t;
                var outside = car.getDismountLocationForPassenger(p);
                if (!NapoliResidentHomes.walkable(city,BlockPos.containing(outside))) return t;
                p.stopRiding();
                ABOARD.remove(p.getUUID());
                return advance(t,now);
            }
            if (p.isPassenger()) return t;
            if (Math.abs(p.getY()-board.getY())>5 && (l.mode()==Mode.METRO
                    || p.getY()<origin.entrance().getY()-5 && t.paid())) {
                if (!t.state().equals("lift") || now%20==0) {
                    if (!stationLift(p,origin,board.getY())) {
                        var entry = origin.entrance().atY(p.getBlockY());
                        CityCompanion.pin(p,new CityCompanion.Goal("Ascensore · "+origin.name(),entry));
                    }
                }
                return t.state().equals("lift") ? t : new Ticket(t.legs(),"lift","",t.created(),0,0,t.paid());
            }
            if (t.state().equals("transfer") || t.state().equals("lift")) {
                if (now<t.due()) return t;
                CityCompanion.pin(p,new CityCompanion.Goal(origin.name(),board));
                t = new Ticket(t.legs(),"waiting","",t.created(),0,0,t.paid());
            }
        }
        if(!open(city,l)||actor.blockPosition().distSqr(board)>(player?12*12:4*4))return t;
        for(int slot=0;slot<plan(l).fleet();slot++){var where=position(city,l,slot);if(!where.stop().equals(origin.id())||!towards(l,where.phase(),origin.id(),destination.id()))continue;String key=vehicleKey(l,slot);if(!hasSeat(city,l,key,actor.getUUID()))continue;var v=spawn(city,l,slot,player);if(v==null||!v.canAddPassenger(actor)||!player&&!actor.hasLineOfSight(v))continue;
            int fare=t.paid()?0:player&&((ServerPlayer)actor).getAttachedOrElse(PASS,0L)>now||!player&&hasPass(city,actor.getUUID())?0:2;var citizen=player?null:NapoliCivicLife.profile(city,actor.getUUID());if((player?NapoliStreet.cash((ServerPlayer)actor):citizen==null?0:citizen.balance())<fare){if(player)((ServerPlayer)actor).sendOverlayMessage(t("travel.fare_needed"));else WALK_UNTIL.put(actor.getUUID(),now+2400);return null;}
            boolean boarded = actor instanceof NapoliResident npc ? VehicleAccess.board(npc,v) : actor.startRiding(v,true,false);
            if (!boarded) continue;
            if (player) {
                var p=(ServerPlayer)actor;
                if(fare>0){NapoliStreet.credit(p,-fare,"transport",l.id());WorkEconomy.revenue(city,fare);p.setAttached(PASS,now+6000);}
                CityOnboarding.event(p,CityOnboarding.TRANSIT);
                ABOARD.add(p.getUUID());
            } else if (fare>0) buyPass(city,actor.getUUID());
            return new Ticket(t.legs(),"riding",key,t.created(),arrivalDue(city,l,key,destination.id()),delay(city,key),true);
        }return t;
    }

    /** residents step into the lift and out of it at the other end */
    private static void ride(NapoliResident npc,BlockPos to){
        if(!npc.level().hasChunkAt(to))return;
        npc.getNavigation().stop();npc.teleportTo(to.getX()+.5,to.getY(),to.getZ()+.5);
        npc.level().playSound(null,to,net.minecraft.sounds.SoundEvents.IRON_DOOR_OPEN,net.minecraft.sounds.SoundSource.BLOCKS,.3f,1);
    }
    private static void tick(ServerLevel city){long now=city.getGameTime();epoch(city);
        if(now%20==0)for(var l:lines())if(open(city,l))for(int slot=0;slot<plan(l).fleet();slot++){var pos=position(city,l,slot).point();if(city.players().stream().anyMatch(p->p.distanceToSqr(pos)<96*96))spawn(city,l,slot,false);}
        for(var p:city.players()){var t=p.getAttached(TICKET);if(t!=null){if(!p.isAlive()||p.isSpectator()||Carabinieri.isJailed(p)){p.removeAttached(TICKET);continue;}var changed=process(city,p,t,true);if(changed==null)p.removeAttached(TICKET);else if(!changed.equals(t))p.setAttached(TICKET,changed);}
            if(now%40==0){var destination=stop(p.getAttachedOrElse(WAYPOINT,""));if(destination!=null){int d=(int)Math.sqrt(p.blockPosition().distSqr(destination.entrance()));if(d<8)p.removeAttached(WAYPOINT);else if(p.getAttachedOrElse(CityCompanion.TRACK,"auto").equals("auto"))p.sendOverlayMessage(Component.literal(destination.name()+" · "+d+" m · "+NapoliAtlasGuide.direction(destination.street().getX()-p.getX(),destination.street().getZ()-p.getZ())));}}
        }
        int restored=0;
        for(var entry:city.getAttachedOrElse(NPC,Map.of()).entrySet()){var uuid=UUID.fromString(entry.getKey());var t=entry.getValue();var c=NapoliCivicLife.profile(city,uuid);if(c==null){npcTicket(city,uuid,null);continue;}var entity=city.getEntity(uuid);
            if(entity instanceof NapoliResident npc){var changed=process(city,npc,t,false);if(!Objects.equals(changed,t))npcTicket(city,uuid,changed);}
            else if(t.state().equals("riding")&&now>=t.due()+Math.max(0,delay(city,t.vehicle())-t.delay())){var leg=t.legs().getFirst();var pos=stop(leg.to()).entrance();CityJourneys.put(city,uuid,CityJourneys.plan(pos,CitySimulation.destination(city,c),now,80));npcTicket(city,uuid,advance(t,now));}
            else if(entity==null&&t.state().equals("riding")&&now%20==0&&restored<4){if(restorePassenger(city,c,t))restored++;}
            else if(entity==null&&t.state().equals("exit")){if(now>=t.due()){var pos=stop(t.legs().getFirst().to()).entrance();CityJourneys.put(city,uuid,CityJourneys.plan(pos,CitySimulation.destination(city,c),now,80));npcTicket(city,uuid,null);}}
            else if(entity==null&&t.state().equals("transfer"))virtualTransfer(city,c,t);
            else if(!t.state().equals("riding")&&entity==null)npcTicket(city,uuid,null);
        }
        if(city.isRaining()&&now%5==0)for(var l:lines())if(l.mode()!=Mode.METRO)for(int slot=0;slot<plan(l).fleet();slot++)delay(city,vehicleKey(l,slot),1);
        if(now%200==0&&!delays(city).equals(city.getAttachedOrElse(DELAYS,Map.of())))city.setAttached(DELAYS,Map.copyOf(delays(city)));
    }
    static Component lineLabel(Line l){return t("travel.line",l.id(),stop(l.stops().getFirst()).name(),stop(l.stops().getLast()).name());}
    static int menu(ServerPlayer p){var buttons=new ArrayList<ActionButton>();var close=nearest(p.blockPosition());buttons.add(CitySocial.button(t("atlas.near_stop",close.name()),"/trasporti fermata "+close.id()));for(var l:lines())buttons.add(CitySocial.button(lineLabel(l),"/trasporti linea "+l.id()));
        p.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(t("menu.travel"),Optional.empty(),true,false,DialogAction.CLOSE,List.of(new PlainMessage(t("travel.network_info"),300)),List.of()),buttons,Optional.empty(),1)));return 1;}
    static int lineMenu(ServerPlayer p,String id){var l=line(id);if(l==null)return 0;var buttons=new ArrayList<ActionButton>();for(var s:l.stops())buttons.add(CitySocial.button(Component.literal(stop(s).name()),"/trasporti fermata "+s));
        p.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(lineLabel(l),Optional.empty(),true,false,DialogAction.CLOSE,List.of(new PlainMessage(t(l.mode()==Mode.METRO?"travel.metro_info":"travel.surface_info"),290)),List.of()),buttons,Optional.empty(),1)));return 1;}
    static int stopMenu(ServerPlayer p,String id){return stopMenu(p,id,0);}
    static int stopMenu(ServerPlayer p,String id,int page){var s=stop(id);if(s==null)return 0;var buttons=new ArrayList<ActionButton>();var body=new ArrayList<net.minecraft.server.dialog.body.DialogBody>();
        buttons.add(CitySocial.button(t("travel.live"),"/compagno corse "+id));
        for(var l:lines())if(l.stops().contains(id)){long eta=eta(p.level(),l,id);body.add(new PlainMessage(t("travel.native_eta",lineLabel(l),eta<0?CompanionTravel.unavailableText(p.level(),l):t("travel.eta",(eta+19)/20)),280));}
        buttons.add(CitySocial.button(t("travel.reach"),"/trasporti cerca "+id));
        if(lines().stream().anyMatch(l->l.mode()==Mode.METRO&&l.stops().contains(id)))buttons.add(CitySocial.button(t("travel.lift"),"/trasporti ascensore "+id));
        var destinations=lines().stream().flatMap(l->l.stops().stream()).distinct().filter(t->!t.equals(id)).toList();int first=Math.clamp(page,0,(destinations.size()-1)/8)*8;
        for(var target:destinations.subList(first,Math.min(first+8,destinations.size())))buttons.add(CitySocial.button(t("travel.go",stop(target).name()),"/trasporti viaggia "+target));
        if(first>0)buttons.add(CitySocial.button(t("previous"),"/trasporti pagina "+id+" "+(page-1)));if(first+8<destinations.size())buttons.add(CitySocial.button(t("next"),"/trasporti pagina "+id+" "+(page+1)));
        p.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(Component.literal(s.name()),Optional.empty(),true,false,DialogAction.CLOSE,body,List.of()),buttons,Optional.empty(),1)));return 1;}
    static int lift(ServerPlayer p,String id){
        var s=stop(id);if(s==null||p.level().dimension()!=NapoliMap.LEVEL||!p.isAlive()||p.isSpectator()||Carabinieri.isJailed(p)||p.isPassenger()||s.away(p)>16)return 0;
        var metro=lines().stream().filter(l->l.mode()==Mode.METRO&&l.stops().contains(id)).findFirst();
        if (metro.isEmpty()) return 0;
        ensureStation(p.level(),s);
        int target = p.getY()<s.entrance().getY()-5 ? s.entrance().getY() : s.boarding(metro.get()).getY();
        if (stationLift(p,s,target)) return 1;
        CityCompanion.pin(p,new CityCompanion.Goal("Ascensore · "+s.name(),s.entrance().atY(p.getBlockY())));
        p.sendOverlayMessage(Component.literal("Avvicinati all’ingresso dell’ascensore e riprova."));
        return 0;
    }

    private static boolean stationLift(ServerPlayer player, Stop station, int destinationY) {
        if (!station.metro()) return false;
        BlockPos shaft = station.lift();
        int street = shaft.getY();
        int originY = Math.abs(player.getY()-street)<1.1 ? street : Integer.MIN_VALUE;
        boolean destinationValid = destinationY==street;
        for (var route : lines()) {
            if (route.mode()!=Mode.METRO || !route.stops().contains(station.id())) continue;
            if (Math.abs(player.getY()-route.level()-1)<1.1) originY = route.level()+1;
            if (destinationY==route.level()+1) destinationValid = true;
        }
        if (originY==Integer.MIN_VALUE || !destinationValid) return false;
        var end = shaft.atY(destinationY);
        return CityLift.start(player,shaft.atY(originY),end,end.north(2),station.name());
    }
    // Opposite-direction vehicles must not take a passenger the long way around.
    static boolean towards(Line l,int phase,String origin,String destination){long arrival=until(l,phase,destination);long nextOrigin=Long.MAX_VALUE;for(var f:plan(l).frames())if(f.stop().equals(origin)&&!(phase>=f.start()&&phase<f.end())){long d=Math.floorMod(f.start()-phase,plan(l).cycle());if(d>0)nextOrigin=Math.min(nextOrigin,d);}return arrival>=0&&arrival<nextOrigin;}
    static int book(ServerPlayer p,String destination){return book(p,destination,"");}
    static int book(ServerPlayer p,String destination,String preferred){
        if(p.level().dimension()!=NapoliMap.LEVEL||p.isSpectator()||!p.isAlive()||Carabinieri.isJailed(p))return CityCompanion.fail(p,t("travel.not_allowed"));
        var origin=nearest(p.blockPosition());
        if(origin.away(p)>16)return CityCompanion.fail(p,t("travel.at_stop"));
        if(stop(destination)==null)return CityCompanion.fail(p,t("travel.unknown"));
        if(origin.id().equals(destination))return CityCompanion.fail(p,t("atlas.same_stop"));
        if(p.getAttached(TICKET)!=null)return CityCompanion.fail(p,t("travel.already"));
        var chosen=line(preferred);var route=preferred.isEmpty()?itinerary(p.level(),origin.id(),destination):chosen!=null&&open(p.level(),chosen)&&chosen.stops().contains(origin.id())&&chosen.stops().contains(destination)?List.of(new Leg(preferred,origin.id(),destination)):List.<Leg>of();
        if(route.isEmpty())return CityCompanion.fail(p,t("atlas.no_route"));
        p.setAttached(TICKET,new Ticket(route,"waiting","",p.level().getGameTime(),0,0,false));
        p.sendSystemMessage(t("travel.booked",origin.name()));return 1;
    }
    static void register(){
        ServerTickEvents.END_SERVER_TICK.register(s->{var city=s.getLevel(NapoliMap.LEVEL);if(city!=null&&NapoliCivicLife.census(city)!=null)tick(city);});
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{
            var city=s.getLevel(NapoliMap.LEVEL);
            if(city!=null){
                city.setAttached(DELAYS,Map.copyOf(delays(city)));
                for(var p:city.players())if(p.getAttached(TICKET)!=null)p.stopRiding();
                for(var entity:CityEntities.vehicles(city))if(entity instanceof CityVehicle vehicle && !vehicle.networkKey().isEmpty())
                    for(var passenger:List.copyOf(vehicle.getPassengers()))if(passenger instanceof NapoliResident npc && !CityVehicle.serviceDriver(npc))virtualize(npc,city);
            }
            ABOARD.clear();
        });ServerLifecycleEvents.SERVER_STOPPED.register(s->{LIVE_DELAYS.clear();WALK_UNTIL.clear();});
        ServerPlayConnectionEvents.DISCONNECT.register((handler,s)->ABOARD.remove(handler.player.getUUID()));
        UseBlockCallback.EVENT.register((p,level,hand,hit)->{if(!(p instanceof ServerPlayer player)||hand!=InteractionHand.MAIN_HAND||level.dimension()!=NapoliMap.LEVEL)return InteractionResult.PASS;for(var s:stops())if(touched(s,hit.getBlockPos())){stopMenu(player,s.id());return InteractionResult.SUCCESS;}return InteractionResult.PASS;});
        CommandRegistrationCallback.EVENT.register((d,r,e)->{var root=Commands.literal("trasporti").executes(c->menu(c.getSource().getPlayerOrException()));for(var action:List.of("linea","fermata","cerca","viaggia","ascensore"))root.then(Commands.literal(action).then(Commands.argument("id",StringArgument.word()).executes(c->{var p=c.getSource().getPlayerOrException();String id=StringArgument.getString(c,"id");return switch(action){case "linea"->lineMenu(p,id);case "fermata"->stopMenu(p,id);case "viaggia"->book(p,id);case "ascensore"->lift(p,id);default->{if(stop(id)==null)yield 0;p.removeAttached(NapoliAtlasGuide.TARGET);p.removeAttached(CityCompanion.GOAL);p.setAttached(CityCompanion.TRACK,"meta");p.setAttached(WAYPOINT,id);yield 1;}};})));root.then(Commands.literal("corsa").then(Commands.argument("linea",StringArgument.word()).then(Commands.argument("destinazione",StringArgument.word()).executes(c->book(c.getSource().getPlayerOrException(),StringArgument.getString(c,"destinazione"),StringArgument.getString(c,"linea"))))));root.then(Commands.literal("pagina").then(Commands.argument("fermata",StringArgument.word()).then(Commands.argument("numero",net.minecraft.commands.arguments.IntegerArgument.integer(0)).executes(c->stopMenu(c.getSource().getPlayerOrException(),StringArgument.getString(c,"fermata"),net.minecraft.commands.arguments.IntegerArgument.getInteger(c,"numero"))))));root.then(Commands.literal("annulla").executes(c->{var p=c.getSource().getPlayerOrException();p.removeAttached(TICKET);p.removeAttached(WAYPOINT);ABOARD.remove(p.getUUID());p.stopRiding();return 1;}));d.register(root);});
    }
    /** the signs of a stop: at the kerb, by the lift and on each platform */
    private static boolean touched(Stop s,BlockPos at){
        if(at.equals(s.post())||at.equals(s.post().above()))return true;
        if(!s.metro())return false;
        if(at.equals(s.sign())||at.equals(s.sign().below()))return true;
        if(at.getX()!=s.lift().getX()-3||at.getZ()!=s.lift().getZ())return false;
        return lines().stream().anyMatch(l->l.mode()==Mode.METRO&&l.stops().contains(s.id())&&(at.getY()==l.level()+1||at.getY()==l.level()+2));
    }
    private CityNetwork(){}
}
