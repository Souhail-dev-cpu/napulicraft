package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** Furniture is bought as a real item and moved atomically; containers and multipart blocks stay intact. */
final class HomeCustomization {
    record Product(String id,String name,Block block,int price){}
    record Selected(BlockPos at,BlockState state){}
    record Placement(UUID player,BlockPos at){}
    static final AttachmentType<Map<String,List<BlockPos>>> FURNITURE=AttachmentRegistry.<Map<String,List<BlockPos>>>builder().persistent(Codec.unboundedMap(Codec.STRING,BlockPos.CODEC.listOf())).buildAndRegister(Napuli.id("custom_home_furniture"));
    private static final AttachmentType<Selected> SELECTED=AttachmentRegistry.create(Napuli.id("selected_home_furniture"));
    private static final Map<ServerLevel,List<Placement>> PENDING=new WeakHashMap<>();
    static List<Product> catalog(){return List.of(new Product("poltrona","Poltrona",NapoliFurniture.POLTRONA,180),new Product("divano","Divano",NapoliFurniture.DIVANO,420),new Product("sedia","Sedia imbottita",NapoliFurniture.SEDIA_IMBOTTITA,45),new Product("studio","Sedia da studio",NapoliFurniture.SEDIA_SCRIVANIA,90),new Product("scrivania","Tavolo da lavoro",NapoliFurniture.WORKTOP,130),new Product("lavello","Lavello",NapoliFurniture.SINK,160),new Product("lampada","Lampada",NapoliFurniture.LAMP,30),new Product("frigo","Frigorifero",NapoliFurniture.FRIGORIFERO,450));}
    static boolean editable(ServerPlayer p,BlockPos pos){return p.level().dimension()==NapoliMap.LEVEL&&editableAt(p,pos);}
    static boolean editableAt(ServerPlayer p,BlockPos pos){return p.isAlive()&&!p.isSpectator()&&!Carabinieri.isJailed(p)&&CityLivingHomes.at(pos) instanceof NapoliMergellina.House h&&HouseGuests.host(p.level(),h.id(),p.getUUID());}
    static boolean fixture(Block block){return catalog().stream().anyMatch(v->v.block()==block)||block instanceof CraftingTableBlock;}
    static void index(ServerLevel city,String home,BlockPos removed,BlockPos added){
        var all=new HashMap<>(city.getAttachedOrElse(FURNITURE,Map.of()));var points=new ArrayList<>(all.getOrDefault(home,List.of()));points.removeIf(p->p.equals(removed)||city.hasChunkAt(p)&&!fixture(city.getBlockState(p).getBlock()));if(added!=null&&!points.contains(added)&&points.size()<64)points.add(added.immutable());all.put(home,List.copyOf(points));city.setAttached(FURNITURE,Map.copyOf(all));
    }
    static List<CityHomeStations.Station> stations(ServerLevel city,NapoliMergellina.House home,CityLivingHomes.Furniture kind){
        var result=new ArrayList<CityHomeStations.Station>();for(var pos:city.getAttachedOrElse(FURNITURE,Map.of()).getOrDefault(home.id(),List.of())){
            if(!city.hasChunkAt(pos)||!home.contains(pos))continue;var block=city.getBlockState(pos).getBlock();boolean matches=kind==CityLivingHomes.Furniture.SOFA?CityHomeStations.seat(block):kind==CityLivingHomes.Furniture.DESK&&block instanceof CraftingTableBlock;if(!matches)continue;
            for(var stand:List.of(pos.north(),pos.south(),pos.east(),pos.west()))if(home.contains(stand)&&NapoliResidentHomes.walkable(city,stand)){var point=new CityHomeStations.Station(kind,pos,stand,kind==CityLivingHomes.Furniture.SOFA?pos:null);if(CityHomeStations.valid(city,point))result.add(point);}
        }return List.copyOf(result);
    }
    static boolean buy(ServerPlayer p,String id){
        return p.level().dimension()==NapoliMap.LEVEL&&buyAt(p,id);
    }
    static boolean buyAt(ServerPlayer p,String id){
        if(!p.isAlive()||p.isSpectator()||Carabinieri.isJailed(p))return false;var product=catalog().stream().filter(v->v.id().equals(id)).findFirst().orElse(null);if(product==null||NapoliStreet.cash(p)<product.price())return false;
        var plan=PlayerInventoryPlan.copy(p);if(!PlayerInventoryPlan.add(plan,new ItemStack(product.block())))return false;NapoliStreet.credit(p,-product.price(),"furniture",id);PlayerInventoryPlan.apply(p,plan);WorkEconomy.revenue(p.level(),product.price());return true;
    }
    static BlockHitResult looking(ServerPlayer p){var hit=p.pick(5,0,false);return hit instanceof BlockHitResult block&&hit.getType()==HitResult.Type.BLOCK?block:null;}
    static boolean select(ServerPlayer p){var hit=looking(p);return hit!=null&&select(p,hit.getBlockPos());}
    static boolean select(ServerPlayer p,BlockPos at){return p.level().dimension()==NapoliMap.LEVEL&&selectAt(p,at);}
    static boolean selectAt(ServerPlayer p,BlockPos at){if(at.distToCenterSqr(p.position())>36||!editableAt(p,at))return false;var state=p.level().getBlockState(at);if(!fixture(state.getBlock())||state.hasBlockEntity()||CityHomeStations.occupied(p.level(),at,null))return false;p.setAttached(SELECTED,new Selected(at.immutable(),state));return true;}
    static boolean move(ServerPlayer p,BlockPos destination){
        return p.level().dimension()==NapoliMap.LEVEL&&moveAt(p,destination);
    }
    static boolean moveAt(ServerPlayer p,BlockPos destination){
        var chosen=p.getAttached(SELECTED);if(chosen==null||chosen.at().distToCenterSqr(p.position())>36||destination.distToCenterSqr(p.position())>36||!editableAt(p,chosen.at())||!editableAt(p,destination))return false;var city=p.level();var home=CityLivingHomes.at(chosen.at());if(!home.contains(destination)||!city.getBlockState(chosen.at()).equals(chosen.state())||chosen.state().hasBlockEntity()||!city.getBlockState(destination).isAir()||!chosen.state().canSurvive(city,destination)||CityHomeStations.occupied(city,chosen.at(),null)||!city.getEntities(p,new AABB(destination),e->e.isAlive()&&!e.isSpectator()).isEmpty())return false;
        if(!city.setBlock(chosen.at(),Blocks.AIR.defaultBlockState(),3))return false;if(!city.setBlock(destination,chosen.state(),3)){city.setBlock(chosen.at(),chosen.state(),3);return false;}
        CityProperty.placed(city,chosen.at());CityProperty.placed(city,destination);index(city,home.id(),chosen.at(),destination);p.removeAttached(SELECTED);return true;
    }
    static boolean floor(BlockState state){return !state.hasBlockEntity()&&(state.is(BlockTags.PLANKS)||state.is(CityMaterials.MAJOLICA)||state.is(Blocks.STONE)||state.is(Blocks.STONE_BRICKS)||state.is(Blocks.SMOOTH_STONE)||state.is(Blocks.POLISHED_ANDESITE)||state.is(Blocks.TERRACOTTA)||state.is(Blocks.BRICKS)||state.is(Blocks.QUARTZ_BLOCK)||state.is(Blocks.SMOOTH_QUARTZ));}
    static boolean renovate(ServerPlayer p,boolean warm){
        return p.level().dimension()==NapoliMap.LEVEL&&renovateAt(p,warm);
    }
    static boolean renovateAt(ServerPlayer p,boolean warm){
        if(!editableAt(p,p.blockPosition()))return false;var city=p.level();var home=CityLivingHomes.at(p.blockPosition());var points=new ArrayList<BlockPos>();var replacement=(warm?Blocks.SPRUCE_PLANKS:Blocks.POLISHED_ANDESITE).defaultBlockState();
        for(var at:BlockPos.betweenClosed(p.blockPosition().offset(-1,-1,-1),p.blockPosition().offset(1,-1,1)))if(home.contains(at.above())&&city.hasChunkAt(at)&&floor(city.getBlockState(at))&&!city.getBlockState(at).equals(replacement))points.add(at.immutable());int cost=points.size()*12;if(cost==0||NapoliStreet.cash(p)<cost)return false;
        NapoliStreet.credit(p,-cost,"renovation",home.id());WorkEconomy.revenue(city,cost);for(var at:points){city.setBlock(at,replacement,3);CityProperty.placed(city,at);}return true;
    }
    static int menu(ServerPlayer p){var rows=new ArrayList<CompanionBoard.Entry>();for(var product:catalog())rows.add(CityCompanionship.row(product.name()+" · €"+product.price(),"Acquista e colloca il mobile con il normale tasto d'uso.","arreda compra "+product.id()));rows.add(CityCompanionship.row("Seleziona un mobile","Guarda un tuo mobile senza contenitore; sedute occupate escluse.","arreda seleziona"));rows.add(CityCompanionship.row("Sposta il mobile selezionato","Guarda una superficie libera nella stessa casa.","arreda sposta"));rows.add(CityCompanionship.row("Pavimento in legno","Rinnova fino a 3 × 3 piastrelle sotto di te, €3 ciascuna.","arreda legno"));rows.add(CityCompanionship.row("Pavimento in pietra","Rinnova fino a 3 × 3 piastrelle sotto di te, €3 ciascuna.","arreda pietra"));return CityCompanion.show(p,"arredamento",Component.literal("La tua casa"),rows);}
    static int feedback(ServerPlayer p,boolean ok){p.sendOverlayMessage(Component.literal(ok?"Casa aggiornata.":"Operazione non disponibile: controlla proprietà, spazio e portafoglio."));return ok?1:0;}
    static void register(){
        CommandRegistrationCallback.EVENT.register((d,a,e)->{var command=Commands.literal("arreda").executes(c->menu(c.getSource().getPlayerOrException()));command.then(Commands.literal("compra").then(Commands.argument("mobile",net.minecraft.commands.arguments.StringArgument.word()).executes(c->feedback(c.getSource().getPlayerOrException(),buy(c.getSource().getPlayerOrException(),net.minecraft.commands.arguments.StringArgument.getString(c,"mobile"))))));for(String action:List.of("seleziona","sposta","legno","pietra"))command.then(Commands.literal(action).executes(c->{var p=c.getSource().getPlayerOrException();var hit=looking(p);return feedback(p,switch(action){case "seleziona"->select(p);case "sposta"->hit!=null&&move(p,hit.getBlockPos().relative(hit.getDirection()));default->renovate(p,action.equals("legno"));});}));d.register(command);});
        UseBlockCallback.EVENT.register((actor,level,hand,hit)->{if(actor instanceof ServerPlayer p&&hand==InteractionHand.MAIN_HAND&&p.getItemInHand(hand).getItem() instanceof BlockItem item&&fixture(item.getBlock())){var at=level.getBlockState(hit.getBlockPos()).canBeReplaced()?hit.getBlockPos():hit.getBlockPos().relative(hit.getDirection());if(editable(p,at))PENDING.computeIfAbsent(p.level(),k->new ArrayList<>()).add(new Placement(p.getUUID(),at.immutable()));}return InteractionResult.PASS;});
        ServerTickEvents.END_SERVER_TICK.register(s->{for(var city:s.getAllLevels()){var pending=PENDING.remove(city);if(pending==null)continue;for(var placed:pending){var p=s.getPlayerList().getPlayer(placed.player());if(p!=null&&p.level()==city&&editable(p,placed.at())&&fixture(city.getBlockState(placed.at()).getBlock()))index(city,CityLivingHomes.at(placed.at()).id(),null,placed.at());}}});
    }
    private HomeCustomization(){}
}
