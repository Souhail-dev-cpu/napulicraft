package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Weekly local habits reuse the same residents and real shop stock; temporary scenery never overwrites a build. */
final class DistrictCulture {
    private static String trade(DistrictLife.District district) {
        String name = district.name().toLowerCase(java.util.Locale.ITALIAN);
        if (name.contains("posillipo") || name.contains("chiaia") || name.contains("bagnoli")) return "Alimentari del mare";
        if (name.contains("vomero") || name.contains("arenella") || name.contains("capodimonte")) return "Bottega della collina";
        if (name.contains("direzionale") || name.contains("fuorigrotta") || name.contains("ponticelli")) return "Emporio del quartiere";
        return "Bottega del vicolo";
    }
    record Part(BlockPos at,BlockState state){static final Codec<Part> CODEC=RecordCodecBuilder.create(i->i.group(BlockPos.CODEC.fieldOf("at").forGetter(Part::at),BlockState.CODEC.fieldOf("state").forGetter(Part::state)).apply(i,Part::new));}
    record Stall(BlockPos center,long day,List<Part> parts){static final Codec<Stall> CODEC=RecordCodecBuilder.create(i->i.group(BlockPos.CODEC.fieldOf("center").forGetter(Stall::center),Codec.LONG.fieldOf("day").forGetter(Stall::day),Part.CODEC.listOf().fieldOf("parts").forGetter(Stall::parts)).apply(i,Stall::new));}
    static final AttachmentType<Map<String,Stall>> STALLS=AttachmentRegistry.<Map<String,Stall>>builder().persistent(Codec.unboundedMap(Codec.STRING,Stall.CODEC)).buildAndRegister(Napuli.id("district_market_stalls"));
    private static final AttachmentType<Long> SPOKE=AttachmentRegistry.create(Napuli.id("district_culture_speech"));
    private record Vendor(UUID id,long until){}
    private static final Map<ServerLevel,Map<String,Vendor>> VENDORS=new WeakHashMap<>();
    static int marketDay(DistrictLife.District d){return Math.floorMod(d.id().hashCode(),7);}
    static String occasion(ServerLevel city,DistrictLife.District d){long day=NapoliBroadcast.day(city),time=NapoliBroadcast.time(city);return Math.floorMod(day,7)==marketDay(d)&&time>=4000&&time<9500?"market":Math.floorMod(day,7)==(marketDay(d)+3)%7&&time>=11500&&time<16000?"festival":"";}
    static String name(DistrictLife.District d,String occasion){var business=trade(d);return occasion.equals("festival")?"Festa di "+d.name():business.contains("mare")?"Mercato del mare":business.contains("collina")?"Mercatino della collina":business.contains("vicolo")?"Mercato dei vicoli":"Mercato degli artigiani";}
    static NapoliCivicLife.Citizen regular(ServerLevel city,DistrictLife.District d){var census=NapoliCivicLife.census(city);return census==null?null:census.people().stream().filter(c->d.equals(DistrictLife.district(c))&&c.age(NapoliBroadcast.day(city))>=18).min(Comparator.comparingInt(c->Math.floorMod(c.id().hashCode(),100000))).orElse(null);}
    static NapoliCivicLife.Citizen vendor(ServerLevel city,DistrictLife.District d){var cache=VENDORS.computeIfAbsent(city,k->new HashMap<>());var saved=cache.get(d.id());if(saved!=null&&saved.until()>city.getGameTime()){var c=NapoliCivicLife.profile(city,saved.id());if(c!=null)return c;}var census=NapoliCivicLife.census(city);var c=census==null?null:census.people().stream().filter(p->d.equals(DistrictLife.district(p))&&(p.profession()==NapoliCivicLife.Job.BAKER||CityNightlife.vendor(p))).min(Comparator.comparing(p->p.id().toString())).orElse(null);if(c!=null)cache.put(d.id(),new Vendor(c.id(),city.getGameTime()+200));return c;}
    static boolean selling(ServerLevel city,NapoliCivicLife.Citizen c,DistrictLife.District d){if(!occasion(city,d).equals("market")||!city.getAttachedOrElse(STALLS,Map.of()).containsKey(d.id()))return false;var seller=vendor(city,d);var e=city.getEntity(c.id());return seller!=null&&seller.id().equals(c.id())&&e instanceof NapoliResident npc&&npc.isAlive()&&!npc.isSleeping()&&!npc.isPassenger()&&point(city,d).distToCenterSqr(npc.position())<=100;}
    static boolean shopHere(ServerPlayer p,DistrictLife.District d){return occasion(p.level(),d).equals("market")&&p.level().getAttachedOrElse(STALLS,Map.of()).containsKey(d.id())&&point(p.level(),d).distToCenterSqr(p.position())<=14*14;}
    static BlockPos destination(ServerLevel city,NapoliCivicLife.Citizen c,NapoliHouseholds.Activity activity){var d=DistrictLife.district(c);if(d==null||occasion(city,d).isEmpty()||!city.getAttachedOrElse(STALLS,Map.of()).containsKey(d.id()))return null;boolean work=activity==NapoliHouseholds.Activity.WORK&&occasion(city,d).equals("market");if(work){var seller=vendor(city,d);return seller!=null&&seller.id().equals(c.id())?point(city,d):null;}return (activity==NapoliHouseholds.Activity.SOCIAL||activity==NapoliHouseholds.Activity.PLAY||activity==NapoliHouseholds.Activity.SHOP)&&Math.floorMod(c.id().hashCode(),3)!=0&&CitySimulation.visitingHouse(city,c)==null&&CityRelationships.socialDestination(city,c)==null?point(city,d):null;}
    static BlockPos point(ServerLevel city,DistrictLife.District d){var stall=city.getAttachedOrElse(STALLS,Map.of()).get(d.id());return stall==null?DistrictLife.square(d).arrival():stall.center().south(2);}
    private static net.minecraft.world.level.block.Block awning(DistrictLife.District d){
        String name=d.name().toLowerCase(Locale.ROOT);
        return CityBlocks.vanilla(name.contains("posillipo")||name.contains("chiaia")||name.contains("bagnoli")?"light_blue_wool":name.contains("vomero")||name.contains("arenella")||name.contains("capodimonte")?"green_wool"
                :name.contains("direzionale")||name.contains("fuorigrotta")||name.contains("ponticelli")?"orange_wool":"red_wool");
    }
    static boolean install(ServerLevel city,DistrictLife.District d,BlockPos at){
        if(city.getAttachedOrElse(STALLS,Map.of()).containsKey(d.id()))return false;var parts=new ArrayList<Part>();for(int dx=-1;dx<=1;dx++){parts.add(new Part(at.offset(dx,0,0),Blocks.OAK_SLAB.defaultBlockState()));parts.add(new Part(at.offset(dx,3,0),awning(d).defaultBlockState()));}parts.add(new Part(at.offset(-1,1,0),Blocks.OAK_FENCE.defaultBlockState()));parts.add(new Part(at.offset(-1,2,0),Blocks.OAK_FENCE.defaultBlockState()));parts.add(new Part(at.offset(1,1,0),Blocks.OAK_FENCE.defaultBlockState()));parts.add(new Part(at.offset(1,2,0),Blocks.OAK_FENCE.defaultBlockState()));
        for(var part:parts)if(!city.hasChunkAt(part.at())||!city.isEmptyBlock(part.at())||CityProperty.playerPlaced(city,part.at())||CityProperty.home(city,part.at())||CityLivingHomes.at(part.at())!=null||!city.getEntities((net.minecraft.world.entity.Entity)null,new net.minecraft.world.phys.AABB(part.at()),e->e.isAlive()&&!e.isSpectator()).isEmpty())return false;
        for(int dx=-1;dx<=1;dx++)if(city.getBlockState(at.offset(dx,-1,0)).getCollisionShape(city,at.offset(dx,-1,0)).isEmpty())return false;
        var all=new HashMap<>(city.getAttachedOrElse(STALLS,Map.of()));all.put(d.id(),new Stall(at.immutable(),NapoliBroadcast.day(city),List.copyOf(parts)));city.setAttached(STALLS,Map.copyOf(all));for(var part:parts)city.setBlock(part.at(),part.state(),3);return true;
    }
    static boolean retire(ServerLevel city,String id){
        var all=new HashMap<>(city.getAttachedOrElse(STALLS,Map.of()));var stall=all.get(id);if(stall==null)return true;var unloaded=new ArrayList<Part>();for(var part:stall.parts()){if(!city.hasChunkAt(part.at())){unloaded.add(part);continue;}if(!CityProperty.playerPlaced(city,part.at())&&city.getBlockState(part.at()).equals(part.state()))city.setBlock(part.at(),Blocks.AIR.defaultBlockState(),3);}if(unloaded.isEmpty())all.remove(id);else all.put(id,new Stall(stall.center(),stall.day(),List.copyOf(unloaded)));city.setAttached(STALLS,Map.copyOf(all));return unloaded.isEmpty();
    }
    static void tick(ServerLevel city){
        for(var id:List.copyOf(city.getAttachedOrElse(STALLS,Map.of()).keySet())){var d=DistrictLife.byId(id);var stall=city.getAttachedOrElse(STALLS,Map.of()).get(id);if(d==null||occasion(city,d).isEmpty()||stall.day()!=NapoliBroadcast.day(city))retire(city,id);}
        int budget=2;for(var d:DistrictLife.districts()){if(budget<=0)break;var where=DistrictLife.square(d).arrival();if(occasion(city,d).isEmpty()||city.getAttachedOrElse(STALLS,Map.of()).containsKey(d.id())||city.players().stream().noneMatch(p->where.distToCenterSqr(p.position())<64*64))continue;budget--;for(int[] offset:new int[][]{{6,6},{-6,6},{6,-6},{-6,-6}}){var at=where.offset(offset[0],0,offset[1]);if(!PoliceVehicles.road(city,at)&&install(city,d,at))break;}}
    }
    static boolean resident(NapoliResident npc,ServerLevel city,NapoliCivicLife.Citizen c,NapoliHouseholds.Activity activity){
        var d=DistrictLife.district(c);var goal=destination(city,c,activity);if(d==null||goal==null||!city.hasChunkAt(goal)||goal.distToCenterSqr(npc.position())>96*96)return false;CityMovement.stand(npc);if(goal.distToCenterSqr(npc.position())>16){npc.setActivity(NapoliHouseholds.Activity.COMMUTE);CityDomestic.move(npc,CityRoutines.localGoal(city,npc,goal));}else{npc.setActivity(activity==NapoliHouseholds.Activity.WORK?activity:NapoliHouseholds.Activity.SOCIAL);npc.getNavigation().stop();npc.animate(CityGestures.Gesture.WAVE,40);if(city.getGameTime()>=npc.getAttachedOrElse(SPOKE,0L)){npc.setAttached(SPOKE,city.getGameTime()+1200);var regular=regular(city,d);for(var p:city.players())if(p.distanceToSqr(npc)<12*12)NpcSpeech.reply(p,npc,Component.literal(name(d,occasion(city,d))+": "+(regular==null?"ci ritroviamo sempre qui.":"qui incontro spesso "+regular.name()+".")));}}return true;
    }
    static int menu(ServerPlayer p){var rows=new ArrayList<CompanionBoard.Entry>();for(var d:DistrictLife.districts().stream().sorted(Comparator.comparingDouble(d->point(p.level(),d).distSqr(p.blockPosition()))).limit(8).toList()){String event=occasion(p.level(),d);var regular=regular(p.level(),d);rows.add(CityCompanionship.row(d.name()+" · "+(event.isEmpty()?"prossimo mercato: giorno settimanale "+marketDay(d):name(d,event)),trade(d)+(regular==null?"":" · volto abituale: "+regular.name()),"quartiere vai "+d.id()));rows.add(CityCompanionship.row("Bottega di "+d.name(),"Scorte reali, orari e fiducia del negoziante.","negozio apri "+d.id()));}return CityCompanion.show(p,"quartieri","Mercati e feste locali",rows);}
    static void register(){CommandRegistrationCallback.EVENT.register((d,a,e)->d.register(Commands.literal("quartiere").executes(c->menu(c.getSource().getPlayerOrException())).then(Commands.literal("vai").then(Commands.argument("zona",net.minecraft.commands.arguments.StringArgument.word()).executes(c->{var p=c.getSource().getPlayerOrException();var district=DistrictLife.byId(net.minecraft.commands.arguments.StringArgument.getString(c,"zona"));if(district==null||!CityCompanion.inCity(p))return 0;CityCompanion.pin(p,new CityCompanion.Goal("quartiere",point(p.level(),district),Component.literal(district.name())));return 1;})))));ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%200==0){var city=s.getLevel(NapoliMap.LEVEL);if(city!=null)tick(city);}});}
    private DistrictCulture(){}
}
