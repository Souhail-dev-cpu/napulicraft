package dev.napuli;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** Embedded peer exercises real server conversations while the graphical client drives its own packets. */
public final class PhoneClientFixture {
    public static volatile boolean ready;
    public static UUID peerId;
    public static String peerNumber;
    public static final String PEER="PhonePeer";
    private static ServerPlayer peer;
    private static EmbeddedChannel channel;
    public static volatile int pizzaActor,taxiActor;
    public static volatile boolean servicesReady,pizzaReady,pizzaPaid,policeCalled,taxiBooked,taxiPaid;
    public static final int VICOLI_SLOT = 12;
    private static int serviceWallet;
    private static int pharmacyWallet;
    public static final BlockPos CAR_PLACEMENT = new BlockPos(222, 63, 0);
    public static volatile int mechanicCar;
    public static void prepare(ServerPlayer p){
        if(!Boolean.getBoolean("napuli.phonetest"))throw new IllegalStateException("Phone fixture disabled");
        p.setGameMode(GameType.CREATIVE);p.getInventory().clearContent();int slot=0;
        for(var model:PhoneModel.values())p.getInventory().setItem(slot++,new ItemStack(Phones.ITEMS.get(model)));
        p.getInventory().setItem(slot,new ItemStack(Phones.CHARGER));Phones.account(p);
        var server=p.level().getServer();var profile=new GameProfile(UUID.randomUUID(),PEER);peerId=profile.id();peer=new ServerPlayer(server,p.level(),profile,ClientInformation.createDefault());
        var connection=new Connection(PacketFlow.SERVERBOUND);channel=new EmbeddedChannel(connection);server.getPlayerList().placeNewPlayer(connection,peer,CommonListenerCookie.createInitial(profile,false));
        peer.setGameMode(GameType.CREATIVE);peer.getInventory().clearContent();peer.getInventory().setItem(0,new ItemStack(Phones.ITEMS.get(PhoneModel.IQOO_16)));peerNumber=Phones.account(peer).number();ready=true;
    }
    public static void model(ServerPlayer p,int index){Phones.open(p,PhoneModel.values()[index]);}
    public static void reply(ServerPlayer p){check(Phones.mail(p).size()==1&&Phones.mail(peer).size()==1,"The actual client message reaches both saved mailboxes");check(Phones.message(peer,p.getUUID(),"Ricevuto, ci vediamo a Piazza Dante."),"The other player can reply");}
    public static void answer(ServerPlayer p){var call=Phones.snapshot(peer,false,Component.empty()).call();check(call!=null&&call.incoming()&&!call.active(),"Only the intended peer receives the ringing call");check(Phones.answer(peer,call.id().toString()),"The other player accepts the real client call");
        check(Phones.voiceTarget(p,new PhonePacket.Voice(call.id(),new byte[PhonePacket.Voice.FRAME_BYTES]))==peer,"Accepted microphone frames route to the peer");}
    public static void callBack(ServerPlayer p){check(Phones.snapshot(peer,false,Component.empty()).call()==null,"Hangup cleared the other endpoint");check(Phones.dial(peer,p.getUUID()),"A second player can ring the real client");}
    public static void pin(ServerPlayer p,String destination){check(CityCompanion.goal(p)!=null&&CityCompanion.destinations(p).stream().filter(d->d.id().equals(destination)).anyMatch(d->d.position().equals(CityCompanion.goal(p).position())),"The GPS selects the authoritative destination and walking tracker");}
    public static void emptyBattery(ServerPlayer p){p.setGameMode(GameType.SURVIVAL);Phones.charge(Phones.find(p,PhoneModel.ONEPLUS_15),1000);p.getInventory().setItem(PhoneModel.values().length+1,new ItemStack(Items.REDSTONE,2));Phones.open(p,PhoneModel.ONEPLUS_15);}
    public static void charged(ServerPlayer p){check(Phones.charge(Phones.find(p,PhoneModel.ONEPLUS_15))==3000&&p.getInventory().countItem(Items.REDSTONE)==1,"The charger adds 2000 mAh and consumes exactly one redstone through real client input");}
    public static void airplane(ServerPlayer p){check(p.getAttachedOrElse(Phones.AIRPLANE,false)&&!Phones.dial(peer,p.getUUID()),"Airplane mode rejects a call to the real client");}
    public static void prepareServices(ServerPlayer p){
        p.teleportTo(p.level(),-347.5,64,20.5,Set.of(),0,0,true);NapoliStreet.credit(p,100-NapoliStreet.cash(p));serviceWallet=NapoliStreet.cash(p);servicesReady=true;
    }
    public static void prepareTaxiOnly(ServerPlayer p){
        prepareServices(p);
        p.setGameMode(GameType.SURVIVAL);
        serviceWallet+=PhoneServices.PIZZA_PRICE;
        Phones.open(p,PhoneModel.ONEPLUS_16);
    }
    public static void preparePartenopeDelivery(ServerPlayer p) {
        p.setGameMode(GameType.SURVIVAL);
        prepareServices(p);
        check(PizzaDelivery.nearest(p).equals(PartenopePizzeria.ENTRANCE),
                "The road network in Rione Partenope has its own registered pizzeria");
        Phones.open(p, PhoneModel.ONEPLUS_16);
    }
    public static void awaitPizza(ServerPlayer p){
        var order=p.getAttached(PhoneServices.PIZZA);check(order!=null,"The phone button creates a pizza order: alive="+p.isAlive()+", available="+Phones.available(p)+", jailed="+Carabinieri.isJailed(p)+", airplane="+p.getAttachedOrElse(Phones.AIRPLANE,false)+", position="+p.blockPosition()+", dimension="+p.level().dimension()+", session="+p.hasAttached(Phones.SESSION));
        check(NapoliStreet.cash(p)==serviceWallet,"Ordering a pizza does not charge before delivery");
        if(p.level().getOverworldClockTime()<order.due())return;
        var entity=p.level().getEntity(order.id());
        if(entity instanceof NapoliResident npc&&PizzaDelivery.ready(npc)&&npc.distanceToSqr(p)<=9&&npc.hasLineOfSight(p)){
            pizzaActor=npc.getId();
            pizzaReady=true;
        }
    }
    public static void pizzaPaid(ServerPlayer p){
        check(!p.hasAttached(PhoneServices.PIZZA)&&WorkResources.count(p,Napuli.PIZZA)==1,"A native right-click receives the actual pizza");
        check(NapoliStreet.cash(p)==serviceWallet-PhoneServices.PIZZA_PRICE,"The courier charges exactly the displayed price");pizzaPaid=true;
    }
    public static void policeCalled(ServerPlayer p){
        check(!Carabinieri.isWanted(p),"Calling 112 does not report the caller as a criminal");
        check(Carabinieri.carabinieri(p.level(),p.blockPosition(),32).stream().anyMatch(n->n.entityTags().contains(PhoneServices.RESPONDER)),"The phone call dispatches an actual patrol");policeCalled=true;
    }
    public static void taxiBooked(ServerPlayer p){
        var ride=p.getAttached(PhoneServices.TAXI);check(ride!=null&&!ride.paid(),"The destination button books an unpaid taxi");
        check(NapoliStreet.cash(p)==serviceWallet-PhoneServices.PIZZA_PRICE,"Taxi booking does not charge before boarding");
        if(!(p.level().getEntity(ride.id()) instanceof CityVehicle cab)||!PhoneServices.waitingAtPickup(cab))return;
        check(cab.position().distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(ride.pickup()))<16,
                "The actual taxi reaches the published meeting point");
        if(cab.distanceToSqr(p)>9){
            var boarding=cab.getDismountLocationForPassenger(p);
            check(PlayerNavigator.free(p.level(),BlockPos.containing(boarding)),"The taxi has a usable boarding area");
            p.teleportTo(p.level(),boarding.x,boarding.y,boarding.z,Set.of(),cab.getYRot(),0,true);
        }
        taxiActor=cab.getId();
        taxiBooked=true;
    }
    public static void pinTaxiPickup(ServerPlayer p){
        var ride=p.getAttached(PhoneServices.TAXI);
        var goal=CityCompanion.goal(p);
        check(ride!=null&&goal!=null&&goal.position().equals(ride.pickup()),"The phone tracks the actual taxi meeting point");
    }
    public static void leavePaidTaxi(ServerPlayer p){
        var ride=p.getAttached(PhoneServices.TAXI);
        check(ride!=null&&ride.paid()&&p.getVehicle() instanceof CityVehicle,"The paid passenger rides the dispatched taxi");
        p.stopRiding();
    }
    public static void verifyPaidTaxiWaits(ServerPlayer p){
        var ride=p.getAttached(PhoneServices.TAXI);
        check(ride!=null&&ride.paid()&&ride.expires()!=Long.MAX_VALUE&&!p.isPassenger()
                &&p.level().getEntity(ride.id()) instanceof CityVehicle cab&&cab.blockPosition().equals(ride.pickup()),
                "The paid taxi stops at the new meeting point when the passenger steps out");
        check(NapoliStreet.cash(p)==serviceWallet-PhoneServices.PIZZA_PRICE-ride.fare(),"Waiting does not debit another fare");
    }
    public static void taxiPaid(ServerPlayer p){
        var ride=p.getAttached(PhoneServices.TAXI);check(ride!=null&&ride.paid()&&p.getVehicle() instanceof CityVehicle,"A native right-click boards the booked taxi");
        check(NapoliStreet.cash(p)==serviceWallet-PhoneServices.PIZZA_PRICE-ride.fare(),"Boarding charges the quoted taxi fare once");PhoneServices.cancel(p,"taxi");privateBedCrime(p);taxiPaid=true;
    }
    public static void prepareVicoli(ServerPlayer p) {
        Carabinieri.endPursuit(p);
        p.getInventory().setItem(p.getInventory().getSelectedSlot(), new ItemStack(Items.APPLE, 2));
        p.getInventory().setItem(VICOLI_SLOT, new ItemStack(VicoliItems.forProduct("Sigarette"), 2));
        p.inventoryMenu.broadcastChanges();
    }

    public static void prepareSupplyTest(ServerPlayer player) {
        player.setGameMode(GameType.SURVIVAL);
        var city = player.level();
        var platform = new net.minecraft.core.BlockPos(136, 121, 0);
        city.setBlockAndUpdate(platform, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        player.teleportTo(city, platform.getX() + .5, platform.getY() + 1, platform.getZ() + .5, Set.of(), 0, 0, true);
        prepareVicoli(player);
    }

    public static void verifyVicoli(ServerPlayer p) {
        var supply = p.getMainHandItem();
        var stored = p.getInventory().getItem(VICOLI_SLOT);
        check(supply.is(VicoliItems.forProduct("Sigarette")) && supply.getCount() == 1
                && stored.is(Items.APPLE) && stored.getCount() == 2, "Inventory use consumes one unit and preserves the previous held stack");
        check(p.getCooldowns().isOnCooldown(supply), "The completed hand animation enables the shared cooldown");
    }

    public static void prepareVision(ServerPlayer p) {
        var city = p.level();
        var platform = new net.minecraft.core.BlockPos(136, 121, 0);
        city.setBlockAndUpdate(platform, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        p.teleportTo(city, platform.getX() + .5, platform.getY() + 1, platform.getZ() + .5, Set.of(), 0, -10, true);
        p.getCooldowns().removeCooldown(Napuli.id("vicoli_use"));
        p.getInventory().setItem(p.getInventory().getSelectedSlot(), new ItemStack(Items.APPLE, 2));
        p.getInventory().setItem(VICOLI_SLOT, new ItemStack(VicoliItems.forProduct("LSD")));
        p.inventoryMenu.broadcastChanges();
    }

    public static void clearVision(ServerPlayer p) {
        check(VicoliEffects.Vision.DRAGONS.active(p) != null && VicoliEffects.Vision.DRAGONS.active(peer) == null,
                "Only the actual consumer is under a dragon vision");
        check(p.level().getEntities(net.minecraft.world.entity.EntityTypes.ENDER_DRAGON, dragon -> true).isEmpty(),
                "Graphics for the illusion create no dragon in the world");
        VicoliMarket.treat(p);
    }

    public static void prepareSyringe(ServerPlayer player) {
        player.getCooldowns().removeCooldown(Napuli.id("vicoli_use"));
        player.getInventory().setItem(VICOLI_SLOT, new ItemStack(VicoliItems.forProduct("Morfina"), 2));
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(VicoliItems.syringe(), 2));
        player.inventoryMenu.broadcastChanges();
    }

    public static void verifySyringeAndOpenPharmacy(ServerPlayer player) {
        check(player.getMainHandItem().is(VicoliItems.forProduct("Morfina")) && player.getMainHandItem().getCount() == 1
                && player.getOffhandItem().is(VicoliItems.syringe()) && player.getOffhandItem().getCount() == 1,
                "The real client completes the gesture and the server consumes one supply and one syringe");
        var city = player.level();
        var counter = net.minecraft.world.phys.Vec3.atBottomCenterOf(CityServices.place("doctor"));
        player.teleportTo(city, counter.x, counter.y, counter.z, Set.of(), 0, 0, true);
        NapoliStreet.credit(player, 10, "test");
        pharmacyWallet = NapoliStreet.cash(player);
        CityOccupations.supply(city, "medicine", 16);
        city.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "farmacia");
    }

    public static void verifyPharmacy(ServerPlayer player) {
        check(player.getInventory().contains(Pharmacy.Medicine.TACHIPIRINA.item.getDefaultInstance()),
                "The pharmacy sold a physical box of Tachipirina through its native dialog");
        check(CityOccupations.supply(player.level(), "medicine") == 15, "One purchase withdraws one package from stock");
        check(NapoliStreet.cash(player) == pharmacyWallet - Pharmacy.Medicine.TACHIPIRINA.price, "The listed price is charged once");
    }

    public static void prepareMechanic(ServerPlayer player) {
        var city = player.level();
        for (var at : BlockPos.betweenClosed(CAR_PLACEMENT.offset(-7,0,-4),CAR_PLACEMENT.offset(10,0,4)))
            city.setBlockAndUpdate(at, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        player.setGameMode(GameType.SURVIVAL);
        player.teleportTo(city, CAR_PLACEMENT.getX()+.5, CAR_PLACEMENT.getY()+1, CAR_PLACEMENT.getZ()+4, Set.of(), 180, 15, true);
        NapoliStreet.credit(player, 100-NapoliStreet.cash(player));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, Napuli.CAR_ITEM.getDefaultInstance());
        player.inventoryMenu.broadcastChanges();
    }

    public static void damageCar(ServerPlayer player) {
        var city = player.level();
        var car = city.getEntitiesOfClass(CityVehicle.class, new net.minecraft.world.phys.AABB(CAR_PLACEMENT).inflate(4),
                candidate -> candidate.isOwner(player)).stream().findFirst().orElseThrow();
        check(player.getMainHandItem().isEmpty(), "A real use-on-block packet deploys the personal car and consumes the item");
        car.setHealth(car.getMaxHealth()*.08f);
        mechanicCar = car.getId();
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, Phones.ITEMS.get(PhoneModel.ONEPLUS_16).getDefaultInstance());
        player.inventoryMenu.broadcastChanges();
    }

    public static void verifyMechanicOrder(ServerPlayer player) {
        check(RoadsideMechanic.pending(player) && NapoliStreet.cash(player)==100, "The service button books the mechanic without an advance");
    }

    public static void verifyMechanicCompleted(ServerPlayer player) {
        check(!RoadsideMechanic.pending(player) && NapoliStreet.cash(player)==100-PhoneServices.MECHANIC_PRICE,
                "The repair completes once and debits exactly the advertised price");
        check(player.level().getEntity(mechanicCar) instanceof CityVehicle car && car.isOwner(player) && !car.isPassenger()
                && RoadsideMechanic.WORKSHOP.distToCenterSqr(car.position()) < 12*12,
                "The tow truck unloads the same car at the actual Piazza Municipio workshop");
        if (player.level().getEntity(mechanicCar) instanceof CityVehicle car) car.discard();
        cleanup(player);
    }
    private static void privateBedCrime(ServerPlayer p){
        var city=p.level();var home=NapoliMergellina.PROPERTIES.stream().min(Comparator.comparingDouble(h->h.entrance().distToCenterSqr(p.position()))).orElseThrow();var bed=CityLivingHomes.use(home,CityLivingHomes.Furniture.BED).block();city.getChunkAt(bed);
        var original=city.getBlockState(bed);var owner=NapoliProperties.owner(city,home);check(!p.getUUID().equals(owner),"The fixture bed belongs to someone else");
        city.setBlock(bed,net.minecraft.world.level.block.Blocks.BED.blue().defaultBlockState(),2);p.teleportTo(city,bed.getX()+.5,bed.getY(),bed.getZ()+1.5,Set.of(),0,0,true);
        var officer=NapoliResident.spawn(city,NapoliResident.Role.CARABINIERE,bed.south(3),0);officer.setNoAi(true);
        try{
            check(city.getBlockState(bed).getBlock() instanceof net.minecraft.world.level.block.BedBlock,"The fixture contains a real bed: "+city.getBlockState(bed));
            check(!p.isCreative()&&!p.isSpectator()&&!Carabinieri.isJailed(p),"The unauthorized sleeper is subject to ordinary law");
            check(!CityProperty.sleepAllowed(p,bed),"The sleeper has no permission to use this bed");
            check(officer.hasLineOfSight(p),"The witness can see the unauthorized sleeper");
            check(Carabinieri.carabinieri(city,p.blockPosition(),32).contains(officer),"The witness is indexed in an already loaded city chunk");
            var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(bed),net.minecraft.core.Direction.UP,bed,false);
            var result=net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(p,city,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
            check(result==net.minecraft.world.InteractionResult.FAIL&&Carabinieri.isWanted(p),"Using a private bed is reported before the ordinary property handler blocks it: result="+result+", wanted="+Carabinieri.isWanted(p));
        }finally{officer.discard();city.setBlock(bed,original,2);}
    }
    public static void cleanup(ServerPlayer p){Phones.end(p,Component.empty());if(peer!=null){Phones.end(peer,Component.empty());p.level().getServer().getPlayerList().remove(peer);}if(channel!=null)channel.finishAndReleaseAll();}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private PhoneClientFixture(){}
}
