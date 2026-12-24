package dev.napuli;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class PhoneServicesGameTest {
    @GameTest public void waitingCallsTakePrecedenceOverNearbyNewcomers(GameTestHelper h) {
        var caller = player(h, "Dispatch");
        var origin = new BlockPos(10, 64, 10);
        var order = ServiceCall.<String>priority(net.minecraft.world.phys.Vec3.atBottomCenterOf(origin), 1000);
        var close = new ServiceCall<>(caller, "near", origin.east(3), 980L);
        var far = new ServiceCall<>(caller, "far", origin.west(60), 870L);
        var waiting = new ServiceCall<>(caller, "waiting", origin.west(90), 400L);
        var oldest = new ServiceCall<>(caller, "oldest", origin.west(120), 250L);
        h.assertTrue(List.of(far, close, oldest, waiting).stream().sorted(order).toList().equals(
                List.of(oldest, waiting, close, far)), "Serve long waits in order, then minimize travel from the crew's position");
        h.succeed();
    }

    @GameTest(structure="napuli:police_arena", maxTicks=320, padding=32)
    public void nextCallReusesTheTaxiAndDriverAtDropOff(GameTestHelper h) {
        backToBackRides(h, false);
    }

    @GameTest(structure="napuli:police_arena", maxTicks=320, padding=32)
    public void nextCallReusesAnOrdinaryAmbulanceOnlyAfterArrival(GameTestHelper h) {
        backToBackRides(h, true);
    }

    private static void backToBackRides(GameTestHelper h, boolean medical) {
        var city = h.getLevel();
        var start = h.absolutePos(new BlockPos(8, 77, 5));
        var drop = start.south(8);
        var pickup = drop.south(12);
        var goal = pickup.south(9);
        var min = start.offset(-7, -1, -5);
        var max = goal.offset(7, -1, 5);
        for (var at : BlockPos.betweenClosed(min, max)) city.setBlockAndUpdate(at, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        var forced = ChunkPos.rangeClosed(ChunkPos.containing(min), ChunkPos.containing(max))
                .filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false)));
        var first = player(h, "FirstRide");
        var next = player(h, "NextRide");
        var other = player(h, "WrongService");
        next.setGameMode(GameType.SURVIVAL);
        next.teleportTo(city, pickup.getX()+4.5, pickup.getY(), pickup.getZ()+.5, Set.of(), 0, 0, true);
        NapoliStreet.credit(next, 100 - NapoliStreet.cash(next));
        if (medical) first.setHealth(6);
        var vehicle = trafficRide(h, first, start, drop, 0, medical ? PhoneServices.MEDICAL : "A");
        var driver = vehicle.serviceDriver();
        var responder = AmbulanceCrew.responder(vehicle);
        h.runBeforeTestEnd(vehicle::discardServiceDrivers);
        long now = city.getGameTime();
        int fare = medical ? 0 : 7;
        var booking = new PhoneServices.Taxi(UUID.randomUUID(), pickup, goal,
                medical ? PhoneServices.MEDICAL : "B", fare, now + 3600, false, now + 100);
        next.setAttached(PhoneServices.TAXI, booking);
        var wrong = new PhoneServices.Taxi(UUID.randomUUID(), drop, goal,
                medical ? "C" : PhoneServices.MEDICAL, 0, now + 3600, false, now + 100);
        other.setAttached(PhoneServices.TAXI, wrong);
        var boarded = new boolean[1];
        h.onEachTick(() -> {
            h.assertTrue(other.getAttached(PhoneServices.TAXI).equals(wrong), "Crews stay in their own service");
            if (first.isPassenger()) {
                h.assertTrue(next.getAttached(PhoneServices.TAXI).equals(booking), "No diversion with a passenger aboard");
            } else if (!boarded[0] && PhoneServices.waitingAtPickup(vehicle)) {
                var ride = next.getAttached(PhoneServices.TAXI);
                if (medical) h.assertTrue(responder!=null && responder==PoliceRescue.paramedic(next)
                        && responder.getVehicle()==vehicle && PoliceRescue.paramedic(first)==null,
                        "The ambulance keeps the same responder and releases the previous patient");
                h.assertTrue(driver == vehicle.serviceDriver() && next.getUUID().equals(vehicle.taxiOwner())
                        && ride.id().equals(vehicle.getUUID()) && ride.goal().equals(goal) && ride.pickup().equals(pickup)
                        && ride.expires() == booking.expires() && ride.fare() == fare && !ride.paid()
                        && NapoliStreet.cash(next) == 100, "Same driver and vehicle, with the new customer's unpaid booking");
                h.assertTrue(PhoneServices.boardTaxi(next, vehicle), "The second passenger boards the same vehicle");
                boarded[0] = true;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(boarded[0] && ServiceReturn.active(vehicle) && goal.distToCenterSqr(ServiceReturn.handover(vehicle))<16 && !next.hasAttached(PhoneServices.TAXI)
                    && !first.hasAttached(PhoneServices.TAXI), "The second trip also reaches its destination");
            h.assertTrue(NapoliStreet.cash(next) == 100 - fare && (!medical || first.getHealth() >= 14),
                    "The first passenger receives treatment and the second pays only their own fare");
        });
    }

    @GameTest public void emergencyRequestsSurviveReloadWithoutChargingTaxiFare(GameTestHelper h) {
        BlockPos at=h.absolutePos(BlockPos.ZERO);
        for (String service : List.of(PhoneServices.ESCORT,PhoneServices.MEDICAL)) {
            var ride=new PhoneServices.Taxi(UUID.randomUUID(),at,at.north(12),service,0,Long.MAX_VALUE,true);
            var saved=PhoneServices.Taxi.CODEC.encodeStart(JsonOps.INSTANCE,ride).getOrThrow();
            var restored=PhoneServices.Taxi.CODEC.parse(JsonOps.INSTANCE,saved).getOrThrow();
            h.assertTrue(ride.equals(restored),"A service vehicle retains its destination, owner booking ID and zero fare");
        }
        h.succeed();
    }

    @GameTest public void theServiceTrackerKeepsOnlyActiveRequestsAndTheirPickup(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h,1,players->{
            var city=h.getLevel();
            var player=players.getFirst();
            var pickup=h.absolutePos(new BlockPos(2,1,2));
            player.setAttached(PhoneServices.TAXI,new PhoneServices.Taxi(UUID.randomUUID(),pickup,
                    pickup.north(120),"Museo",9,city.getGameTime()+300,false));
            player.setAttached(PhoneServices.PIZZA,new PhoneServices.Pizza(UUID.randomUUID(),city.getOverworldClockTime()+240));
            var active=PhoneServices.active(player);
            h.assertTrue(active.size()==2&&active.stream().anyMatch(s->pickup.equals(s.pickup())),
                    "The services view includes only this player's active ride and order");
            var payload=new PhonePacket.Services(UUID.randomUUID(),active);
            var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),city.registryAccess());
            try{
                PhonePacket.Services.CODEC.encode(buffer,payload);
                h.assertTrue(PhonePacket.Services.CODEC.decode(buffer).equals(payload),"The service rows round trip with their private pickup");
            }finally{buffer.release();}
            player.removeAttached(PhoneServices.TAXI);
            h.assertTrue(PhoneServices.active(player).stream().noneMatch(s->s.id().equals("taxi")),
                    "A cancelled pickup no longer appears in the activity view");
        });
        h.succeed();
    }
    @GameTest public void marketListsDistinctProductsAndUsesExactCreditUnits(GameTestHelper h) {
        var products=VicoliMarket.PRODUCTS;
        h.assertTrue(products.size()==products.stream().map(VicoliMarket.Product::name).distinct().count(),"Each order name selects one product");
        h.assertTrue(products.stream().allMatch(v->v.price()>0),"Orders cannot create credit");
        h.assertTrue(VicoliMarket.xmr(10).equals("0,10 XMR") && VicoliMarket.xmr(1800).equals("18,00 XMR"),"Exchange and weapon prices use the same integer unit");
        h.succeed();
    }

    private static void startDeliveryWhenReady(GameTestHelper h, BlockPos from, BlockPos to, Runnable start) {
        var city = h.getLevel();
        var chunks = ChunkPos.rangeClosed(ChunkPos.containing(from), ChunkPos.containing(to)).toList();
        var forced = chunks.stream().filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false)));

        // Entity ticking needs two full rings of neighbors. Fast test ticks can outrun async chunk loading.
        chunks.stream().flatMap(chunk -> ChunkPos.rangeClosed(chunk, 2)).distinct()
                .forEach(chunk -> city.getChunk(chunk.x(), chunk.z()));
        h.startSequence().thenWaitUntil(() -> {
            for (var chunk : chunks) h.assertTrue(city.areEntitiesActuallyLoadedAndTicking(chunk),
                    "The delivery route is ticking in chunk " + chunk);
        }).thenExecute(start);
    }

    @GameTest(maxTicks=500)
    public void aMarketOrderIsCarriedAroundAnObstacleByAnExistingCitizen(GameTestHelper h) {
        var city=h.getLevel();
        var fixture=h.absolutePos(new BlockPos(512,0,512));
        var origin=new BlockPos(fixture.getX(),120,fixture.getZ());
        for (int x=1; x<=31; x++) for (int z=4; z<=12; z++) {
            city.setBlockAndUpdate(origin.offset(x,0,z),Blocks.STONE_BRICKS.defaultBlockState());
            for (int y=1; y<=3; y++) city.setBlockAndUpdate(origin.offset(x,y,z),Blocks.AIR.defaultBlockState());
        }
        for (int z=7; z<=9; z++) for (int y=1; y<=3; y++) city.setBlockAndUpdate(origin.offset(14,y,z),Blocks.STONE.defaultBlockState());
        startDeliveryWhenReady(h, origin, origin.offset(32, 0, 13), () -> verifyMarketDelivery(h, origin));
    }

    private static void verifyMarketDelivery(GameTestHelper h, BlockPos origin) {
        var city = h.getLevel();
        var p=player(h,"MarketDelivery");
        var customer=origin.offset(4,1,8);
        p.teleportTo(city,customer.getX()+.5,customer.getY(),customer.getZ()+.5,Set.of(),0,0,true);
        p.setGameMode(GameType.SURVIVAL);
        var start=origin.offset(25,1,8);
        var courier=NapoliResident.create(city,NapoliResident.Role.PASSERBY,start,0);
        h.assertTrue(city.addFreshEntity(courier),"The existing courier is present on the far side of the street");
        courier.setOnGround(true);
        h.runBeforeTestEnd(courier::discard);
        NapoliStreet.credit(p,100-NapoliStreet.cash(p));
        var product=VicoliMarket.PRODUCTS.stream().filter(item->item.name().equals("Sigarette")).findFirst().orElseThrow();
        h.assertTrue(VicoliMarket.order(p,product),"The order creates a parcel for hand-off");
        h.assertTrue(PlayerNavigator.search(city,courier.blockPosition(),p.blockPosition(),1800).reached(),
                "The loaded fixture has a walkable route around the obstacle");
        var before=courier.position();
        h.assertTrue(VicoliDelivery.assign(p)==courier,"Dispatch selects the existing NPC in the street");
        h.assertTrue(courier.position().equals(before),"Dispatch keeps the chosen NPC in their present location");
        h.assertTrue(!VicoliDelivery.receive(p,courier),"The parcel cannot cross the distance remotely");
        var progress=new ArrayList<net.minecraft.world.phys.Vec3>();
        progress.add(courier.position());
        h.onEachTick(()->{
            var old=progress.getLast();
            var next=courier.position();
            h.assertTrue(old.distanceToSqr(next)<1,"The NPC reaches every intermediate position through movement");
            progress.add(next);
        });
        h.succeedWhen(()->{
            h.assertTrue(courier.distanceToSqr(p)<12 && courier.hasLineOfSight(p),
                    "The courier walks around the wall. Courier "+courier.blockPosition()+", customer "+p.blockPosition());
            h.assertTrue(VicoliDelivery.receive(p,courier),"The nearby NPC hands over the parcel");
            h.assertTrue(courier.isAlive() && !VicoliMarket.hasParcel(p) && NapoliStreet.cash(p)==94,
                    "The same NPC stays in the world and the order is charged once");
        });
    }

    @GameTest public void lsdVisionsBeginAfterUseAndBelongToTheConsumer(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h, 2, players -> {
            var consumer = players.getFirst();
            var observer = players.getLast();
            consumer.setGameMode(GameType.SURVIVAL);
            var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
            var vision = VicoliEffects.Vision.DRAGONS;
            var stack = new ItemStack(VicoliItems.forProduct("LSD"), 2);
            consumer.setItemInHand(hand, stack);
            stack.use(h.getLevel(), consumer, hand);
            h.assertTrue(consumer.isUsingItem() && vision.active(consumer) == null, "The sight effect waits for the full hand animation");
            consumer.stopUsingItem();
            h.assertTrue(stack.getCount() == 2 && vision.active(consumer) == null, "Cancelling neither consumes an item nor begins an illusion");
            var remaining = stack.finishUsingItem(h.getLevel(), consumer);
            consumer.setItemInHand(hand, remaining);
            h.assertTrue(remaining.getCount() == 1 && vision.active(consumer) != null && vision.active(observer) == null,
                    "Only the consumer receives the vision after use");
            h.assertTrue(h.getLevel().getEntities(net.minecraft.world.entity.EntityTypes.ENDER_DRAGON, dragon -> true).isEmpty(),
                    "Perception cannot spawn an actual dragon on the server");
            VicoliMarket.treat(consumer);
            h.assertTrue(vision.active(consumer) == null, "Treatment ends the hallucination");
        });
        h.succeed();
    }

    @GameTest public void vicoliUsesRealItemsAndMigratesSavedPockets(GameTestHelper h) {
        var catalog = VicoliMarket.PRODUCTS.stream().filter(p -> !p.category().equals("Armeria")).toList();
        h.assertTrue(VicoliItems.all().size() == catalog.size(), "Every existing substance and tobacco product has a distinct item");
        for (var product : catalog) {
            var stack = VicoliMarket.stack(product);
            String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            h.assertTrue(VicoliItems.profile(stack) != null && PhoneServicesGameTest.class.getResource("/assets/napuli/textures/item/" + id + ".png") != null,
                    "The parcel delivers a usable item with a packaged texture: " + id);
            var form = VicoliItems.form(stack);
            var prop = VicoliItems.handModel(stack, form).get(net.minecraft.core.component.DataComponents.ITEM_MODEL);
            h.assertTrue(stack.getUseAnimation() == ItemUseAnimation.NONE
                            && PhoneServicesGameTest.class.getResource("/assets/napuli/items/" + prop.getPath() + ".json") != null,
                    "Every supply has a dedicated gesture and a held prop: " + id);
        }
        HousingCapacityGameTest.withPlayers(h, 1, players -> {
            var player = players.getFirst();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            var inventory = player.getInventory();
            inventory.clearContent();
            int held = inventory.getSelectedSlot();
            inventory.setItem(held, new ItemStack(Items.APPLE, 2));
            var legacy = new ItemStack(Items.PAPER, 3);
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putString("vicoli_product", "Cocaina");
            tag.putBoolean("vicoli_ready", true);
            tag.putString("provenance", "saved");
            legacy.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(tag));
            legacy.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Cocaina · rollato"));
            inventory.setItem(12, legacy);
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(VicoliItems.forProduct("Cocaina"));
            var token = java.util.UUID.randomUUID();
            h.assertTrue(!VicoliInventory.equip(player, new VicoliInventory.Select(token, 500, id)).accepted()
                    && !VicoliInventory.equip(player, new VicoliInventory.Select(token, held, id)).accepted(),
                    "Out-of-bounds slots and forged items cannot be equipped");
            h.assertTrue(VicoliInventory.equip(player, new VicoliInventory.Select(token, 12, id)).accepted(), "The saved item can be selected immediately");
            var equipped = player.getMainHandItem();
            h.assertTrue(equipped.getCount() == 3 && inventory.getItem(12).is(Items.APPLE)
                    && inventory.getItem(12).getCount() == 2, "Conversion and the swap preserve both stacks");
            h.assertTrue(equipped.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().getStringOr("provenance", "").equals("saved")
                    && equipped.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME) == null, "Old data is migrated without discarding unrelated metadata");

            equipped.use(player.level(), player, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(player.isUsingItem() && equipped.getUseDuration(player) > 20, "Consumption starts a timed hand animation");
            player.stopUsingItem();
            h.assertTrue(equipped.getCount() == 3 && !player.hasEffect(net.minecraft.world.effect.MobEffects.SPEED), "Cancelling does not consume or apply effects");
            var remaining = equipped.finishUsingItem(player.level(), player);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, remaining);
            h.assertTrue(remaining.getCount() == 2, "A finished use consumes exactly one unit in survival");
            h.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.SPEED)
                    && player.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA), "A finished use applies its game effects");
            h.assertTrue(!VicoliInventory.equip(player, new VicoliInventory.Select(token, held, id)).accepted(),
                    "The shared cooldown blocks immediate menu reuse");
        });
        h.succeed();
    }

    @GameTest public void syringeUseAndMedicinesCompleteAtomically(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h, 1, players -> {
            var player = players.getFirst();
            player.setGameMode(GameType.SURVIVAL);
            var main = net.minecraft.world.InteractionHand.MAIN_HAND;
            var other = net.minecraft.world.InteractionHand.OFF_HAND;
            var dose = new ItemStack(VicoliItems.forProduct("Morfina"), 2);
            player.setItemInHand(main, dose);
            dose.use(player.level(), player, main);
            h.assertTrue(!player.isUsingItem(), "An injection requires a syringe");
            player.setItemInHand(other, new ItemStack(VicoliItems.syringe(), 2));
            dose.use(player.level(), player, main);
            h.assertTrue(player.isUsingItem(), "The syringe in the support hand enables the gesture");
            player.stopUsingItem();
            h.assertTrue(dose.getCount() == 2 && player.getOffhandItem().getCount() == 2,
                    "Releasing the use key keeps both items");
            dose.use(player.level(), player, main);
            var syringe = player.getOffhandItem();
            player.setItemInHand(other, ItemStack.EMPTY);
            dose.onUseTick(player.level(), player, dose.getUseDuration(player) - 1);
            h.assertTrue(!player.isUsingItem() && dose.getCount() == 2,
                    "Losing the syringe interrupts the gesture before either item is charged");
            player.setItemInHand(other, syringe);
            dose.use(player.level(), player, main);
            player.setItemInHand(main, dose.finishUsingItem(player.level(), player));
            player.stopUsingItem();
            h.assertTrue(dose.getCount() == 1 && player.getOffhandItem().getCount() == 1
                            && player.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS),
                    "Completion consumes exactly one item of each kind and applies the reaction");

            h.assertTrue(Pharmacy.Medicine.values().length == 10, "The pharmacy stocks ten distinct medicines");
            var medicine = Pharmacy.Medicine.TACHIPIRINA.item.getDefaultInstance();
            player.setHealth(10f);
            player.setItemInHand(main, medicine);
            medicine.use(player.level(), player, main);
            h.assertTrue(player.isUsingItem() && player.getHealth() == 10f,
                    "The medicine uses its own cooldown and waits for the gesture");
            player.setItemInHand(main, medicine.finishUsingItem(player.level(), player));
            player.stopUsingItem();
            h.assertTrue(player.getMainHandItem().isEmpty() && player.getHealth() == 14f,
                    "Tachipirina is consumed once and applies its in-game healing effect");
        });
        h.succeed();
    }
    @GameTest public void pizzaClockAndBookingsSurviveSaving(GameTestHelper h){
        h.assertTrue(PhoneServices.PIZZA_DELAY==334,"Twenty game minutes take 334 clock ticks, rather than twenty real minutes");
        var pizza=new PhoneServices.Pizza(UUID.randomUUID(),24334);
        var json=PhoneServices.Pizza.CODEC.encodeStart(JsonOps.INSTANCE,pizza).getOrThrow();
        h.assertTrue(PhoneServices.Pizza.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow().equals(pizza),"Pizza identity and midnight delivery deadline survive restart");
        var taxi=new PhoneServices.Taxi(UUID.randomUUID(),BlockPos.ZERO,new BlockPos(160,64,0),"Porto",8,Long.MAX_VALUE,true);
        var saved=PhoneServices.Taxi.CODEC.encodeStart(JsonOps.INSTANCE,taxi).getOrThrow();
        h.assertTrue(PhoneServices.Taxi.CODEC.parse(JsonOps.INSTANCE,saved).getOrThrow().equals(taxi),"A resumed taxi retains its prepaid fare and destination");h.succeed();
    }
    @GameTest public void pizzaPaymentRequiresTheOwnerDueTimeMoneyAndInventorySpace(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,2,ps->{var p=ps.getFirst();var other=ps.getLast();var city=h.getLevel();
            var at=h.absolutePos(new BlockPos(1,100,1));p.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);other.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
            var npc=NapoliResident.spawn(city,NapoliResident.Role.SHIFT_WORKER,at.east(),0);npc.addTag(PhoneServices.COURIER);npc.addTag("napuli_service_owner:"+p.getUUID());
            npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Napuli.PIZZA));
            try{
                p.getInventory().clearContent();NapoliStreet.credit(p,50-NapoliStreet.cash(p));int money=NapoliStreet.cash(p);long now=city.getOverworldClockTime();
                var order=new PhoneServices.Pizza(npc.getUUID(),now+1);p.setAttached(PhoneServices.PIZZA,order);
                h.assertTrue(!PhoneServices.payPizza(p,npc)&&NapoliStreet.cash(p)==money,"Early collection never charges the customer");
                p.setAttached(PhoneServices.PIZZA,new PhoneServices.Pizza(npc.getUUID(),now));other.setAttached(PhoneServices.PIZZA,new PhoneServices.Pizza(npc.getUUID(),now));
                h.assertTrue(!PhoneServices.payPizza(other,npc),"Another player cannot collect or pay for this order");
                for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
                h.assertTrue(!PhoneServices.payPizza(p,npc)&&NapoliStreet.cash(p)==money&&p.hasAttached(PhoneServices.PIZZA),"A full inventory preserves both order and wallet");
                p.getInventory().setItem(0,ItemStack.EMPTY);NapoliStreet.credit(p,-NapoliStreet.cash(p));
                h.assertTrue(!PhoneServices.payPizza(p,npc)&&p.hasAttached(PhoneServices.PIZZA),"Insufficient money leaves the pizza with its courier");
                NapoliStreet.credit(p,money);
                h.assertTrue(PhoneServices.payPizza(p,npc)&&WorkResources.count(p,Napuli.PIZZA)==1&&NapoliStreet.cash(p)==money-PhoneServices.PIZZA_PRICE,"Payment and delivery exchange exactly one pizza for the quoted fare");
                h.assertTrue(!PhoneServices.payPizza(p,npc)&&WorkResources.count(p,Napuli.PIZZA)==1,"Repeating the interaction cannot duplicate a pizza or payment");
                h.assertTrue(!npc.shouldBeSaved(),"A courier is recreated from the saved order instead of being duplicated in chunks");
            }finally{npc.discard();}
        });h.succeed();
    }

    @GameTest(structure = "napuli:police_arena", maxTicks = 750, padding = 28)
    public void pizzaScooterLoadsAtTheShopHandsOverAndReturns(GameTestHelper h) {
        // The delivery road extends beyond the 16x16 arena loaded by GameTest.
        var roadEnd = new BlockPos(16, 130, 42);
        for (int x = 0; x <= roadEnd.getX(); x++) for (int z = 0; z <= roadEnd.getZ(); z++)
            h.setBlock(x, roadEnd.getY(), z, Blocks.POLISHED_DEEPSLATE);
        startDeliveryWhenReady(h, h.absolutePos(BlockPos.ZERO), h.absolutePos(roadEnd), () -> verifyPizzaDelivery(h));
    }

    private static void verifyPizzaDelivery(GameTestHelper h) {
        var city = h.getLevel();
        var depot = h.absolutePos(new BlockPos(8, 131, 5));
        var delivery = h.absolutePos(new BlockPos(11, 131, 35));
        var customer = player(h, "PizzaScooterCustomer");
        customer.setGameMode(GameType.SURVIVAL);
        var feet = net.minecraft.world.phys.Vec3.atBottomCenterOf(delivery);
        customer.teleportTo(city, feet.x, feet.y, feet.z, Set.of(), 0, 0, true);
        customer.getInventory().clearContent();
        NapoliStreet.credit(customer, 100 - NapoliStreet.cash(customer));
        var order = new PhoneServices.Pizza(UUID.randomUUID(), city.getOverworldClockTime(), depot);
        customer.setAttached(PhoneServices.PIZZA, order);
        var observed = new Motorino[1];
        var boxOpened = new boolean[1];
        var handover = new boolean[1];
        var reboarded = new boolean[1];
        h.runBeforeTestEnd(() -> {
            customer.removeAttached(PhoneServices.PIZZA);
            if (city.getEntity(order.id()) instanceof NapoliResident courier) courier.discard();
            if (observed[0] != null) observed[0].discard();
        });
        h.onEachTick(() -> {
            if (!handover[0] && h.getTick() % 10 == 0) PizzaDelivery.dispatch(customer);
            if (!(city.getEntity(order.id()) instanceof NapoliResident courier)) return;
            if (courier.getVehicle() instanceof Motorino bike) {
                if (observed[0] == null) {
                    h.assertTrue(depot.distToCenterSqr(bike.position()) <= 7 * 7
                            && bike.deliveryScooter() && courier.getMainHandItem().isEmpty(),
                            "The courier leaves the chosen pizzeria with the order in the box");
                    observed[0] = bike;
                }
                if (handover[0]) reboarded[0] = true;
            }
            if (observed[0] != null && observed[0].deliveryBoxOpen() && !courier.isPassenger()) boxOpened[0] = true;
            if (!handover[0] && PizzaDelivery.ready(courier) && customer.distanceToSqr(courier) <= 16
                    && courier.hasLineOfSight(customer)) {
                h.assertTrue(boxOpened[0] && NapoliStreet.cash(customer) == 100,
                        "The box opens after dismount and the order stays unpaid");
                h.assertTrue(PhoneServices.payPizza(customer, courier), "The courier hands a real pizza to the customer");
                handover[0] = true;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(observed[0] != null, "A scooter leaves the pizzeria at " + depot);
            h.assertTrue(boxOpened[0], "The courier arrives, dismounts and opens the box. Scooter " + observed[0].blockPosition()
                    + ", customer " + customer.blockPosition());
            h.assertTrue(handover[0], "The courier reaches the customer with the pizza. Courier "
                    + city.getEntity(order.id()) + ", customer " + customer.blockPosition());
            h.assertTrue(reboarded[0], "The courier boards the same scooter again. Courier "
                    + city.getEntity(order.id()) + ", scooter " + observed[0].blockPosition());
            h.assertTrue(observed[0].isRemoved() && depot.distToCenterSqr(observed[0].position()) <= 7 * 7,
                    "The scooter returns to its pizzeria at " + depot + ". Scooter " + observed[0].blockPosition());
            h.assertTrue(WorkResources.count(customer, Napuli.PIZZA) == 1
                    && NapoliStreet.cash(customer) == 100 - PhoneServices.PIZZA_PRICE, "Exactly one pizza and one charge");
        });
    }
    @GameTest public void sleepingRespectsOwnershipInvitationsAndRevokedPermissions(GameTestHelper h){
        var city=h.getLevel();var home=NapoliMergellina.PROPERTIES.getFirst();var host=UUID.randomUUID();var guest=UUID.randomUUID();var bed=home.inside();
        var owners=city.getAttached(NapoliProperties.OWNERS);var invitations=city.getAttached(HouseGuests.INVITATIONS);var grants=city.getAttached(HomePermissions.GRANTS);
        try{
            var all=new HashMap<>(city.getAttachedOrElse(NapoliProperties.OWNERS,Map.of()));all.put(home.id(),host);city.setAttached(NapoliProperties.OWNERS,Map.copyOf(all));
            h.assertTrue(CityProperty.sleepAllowed(city,host,bed,false)&&!CityProperty.sleepAllowed(city,guest,bed,false),"An owner may sleep at home, a stranger may not");
            var invites=new HashMap<>(city.getAttachedOrElse(HouseGuests.INVITATIONS,Map.of()));invites.put(home.id(),List.of(new HouseGuests.Invitation(host,guest,"Guest")));city.setAttached(HouseGuests.INVITATIONS,Map.copyOf(invites));
            HomePermissions.put(city,home.id(),guest,new HomePermissions.Grant(host,"roommate",true,true,true));
            h.assertTrue(CityProperty.sleepAllowed(city,guest,bed,false),"An invited roommate with household permissions may sleep");
            HomePermissions.put(city,home.id(),guest,new HomePermissions.Grant(host,"guest",true,false,false));
            h.assertTrue(!CityProperty.sleepAllowed(city,guest,bed,false),"Door access alone does not grant permission to use the beds");
            h.assertTrue(!CityProperty.sleepAllowed(city,guest,DistrictLife.homes().getFirst().inside(),false),"Homes in the other neighbourhoods are private too");
            h.assertTrue(CityProperty.sleepAllowed(city,guest,new BlockPos(2800,80,2800),false),"A bed outside a private city home remains legal");
        }finally{restore(city,NapoliProperties.OWNERS,owners);restore(city,HouseGuests.INVITATIONS,invitations);restore(city,HomePermissions.GRANTS,grants);}h.succeed();
    }
    @GameTest(structure="napuli:police_arena",maxTicks=180) public void aTaxiActuallyDrivesAndNeverChargesTwice(GameTestHelper h){
        for(int x=0;x<16;x++)for(int z=0;z<16;z++){h.setBlock(x,0,z,Blocks.POLISHED_DEEPSLATE);for(int y=1;y<=5;y++)h.setBlock(x,y,z,Blocks.AIR);}
        var p=player(h);var city=h.getLevel();var start=h.absolutePos(new BlockPos(3,1,3));var goal=h.absolutePos(new BlockPos(13,1,13));
        p.snapTo(start.getX()+.5,start.getY(),start.getZ()+.5,0,0);NapoliStreet.credit(p,100-NapoliStreet.cash(p));
        var vehicle=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);var id=UUID.randomUUID();vehicle.setUUID(id);vehicle.configureTaxi(id,p.getUUID());vehicle.snapTo(p.getX(),p.getY(),p.getZ(),0,0);city.addFreshEntity(vehicle);
        p.setAttached(PhoneServices.TAXI,new PhoneServices.Taxi(id,start,goal,"Arrivo",7,city.getGameTime()+2400,false));
        h.assertTrue(PhoneServices.boardTaxi(p,vehicle)&&NapoliStreet.cash(p)==93,"Boarding charges the quoted fare once");
        var firstDriver = vehicle.serviceDriver();
        h.assertTrue(firstDriver!=null&&firstDriver.getVehicle()==vehicle&&vehicle.passengerCount()==1,
                "The taxi arrives with an NPC at the wheel and a place for its customer");
        firstDriver.discard();
        p.stopRiding();h.assertTrue(PhoneServices.boardTaxi(p,vehicle)&&NapoliStreet.cash(p)==93,"Getting back in continues the prepaid journey");
        var replacement = vehicle.serviceDriver();
        h.assertTrue(replacement!=null&&replacement!=firstDriver&&vehicle.getPassengers().size()==2,"The taxi replaces its missing driver");
        h.runBeforeTestEnd(()->{vehicle.discardServiceDrivers();vehicle.discard();});
        h.runAtTickTime(140,()->{
            h.assertTrue(!p.hasAttached(PhoneServices.TAXI)&&!p.isPassenger(),"The taxi drives to its destination and lets the passenger out");
            h.assertTrue(start.distToCenterSqr(p.position())>9&&goal.distToCenterSqr(p.position())<12*12,"Arrival follows physical vehicle movement");
            h.assertTrue(NapoliStreet.cash(p)==93,"Arrival never charges a second fare");h.succeed();
        });
    }

    @GameTest(structure="napuli:police_arena",maxTicks=360)
    public void nearestAvailablePatrolWalksToThePrisonerAndBoardsThem(GameTestHelper h) {
        var city=h.getLevel();
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            h.setBlock(x,0,z,z<=8 ? Blocks.POLISHED_DEEPSLATE : Blocks.STONE);
            for(int y=1;y<=4;y++) h.setBlock(x,y,z,Blocks.AIR);
        }
        var p=player(h,"PickupTest");
        var arrest=h.absolutePos(new BlockPos(10,1,14));
        p.snapTo(arrest.getX()+.5,arrest.getY(),arrest.getZ()+.5,0,0);
        var start=p.position();
        var funds=NapoliStreet.cash(p);
        var far=patrolCar(h,2,3,p);
        var nearest=patrolCar(h,6,5,p);
        var other=player(h,"OtherPrisoner");
        var busy=patrolCar(h,13,7,other);
        var original=nearest.position();
        Carabinieri.beginCustody(p,60);
        h.assertTrue(nearest.getUUID().equals(p.getAttached(PhoneServices.TAXI).id()) && !nearest.isRemoved()
                && ServiceReturn.active(far) && !busy.isRemoved() && busy.taxiId()==null,"Only the closest car on this arrest changes duty");
        var collected=new java.util.concurrent.atomic.AtomicBoolean();
        var previous=new java.util.concurrent.atomic.AtomicReference<>(start);
        h.onEachTick(()->{
            if (p.isPassenger()) return;
            if (PatrolPickup.collecting(nearest) && PatrolPickup.position(nearest).distanceToSqr(start)<4)
                collected.set(true);
            if (!collected.get()) h.assertTrue(start.distanceToSqr(p.position())<.05,"The officer goes to the stationary player first");
            h.assertTrue(previous.getAndSet(p.position()).distanceToSqr(p.position())<.5,"The player walks back to the car");
        });
        h.succeedWhen(()->{
            h.assertTrue(p.getVehicle()==nearest,"Player boards automatically. Car "+nearest.position()+" officer "+PatrolPickup.position(nearest)+" player "+p.position());
            h.assertTrue(collected.get() && original.distanceToSqr(nearest.position())>1,"The car and its driver both approach");
            h.assertTrue(nearest.serviceDriver()!=null && nearest.passengerCount()==1 && !nearest.isDriverSeat(p),"Driver and passenger have separate seats");
            h.assertTrue(NapoliStreet.cash(p)==funds && !Carabinieri.isJailed(p),"No fare or premature prison sentence");
        });
    }

    @GameTest(structure="napuli:police_arena",padding=32)
    public void ambulanceChoosesACriticalPatientAfterDischargingTheCurrentOne(GameTestHelper h) {
        var city=h.getLevel();
        var here=h.absolutePos(new BlockPos(6,1,6));
        // Both calls must be reachable, including the urgent one beyond the arena.
        for (int x=1;x<=34;x++) for (int z=2;z<=10;z++) {
            h.setBlock(x,0,z,Blocks.POLISHED_DEEPSLATE);
            for (int y=1;y<=4;y++) h.setBlock(x,y,z,Blocks.AIR);
        }
        var current=player(h,"Current118");
        var stable=player(h,"Stable118");
        var critical=player(h,"Critical118");
        critical.setGameMode(GameType.SURVIVAL);
        critical.setHealth(5);
        var van=trafficRide(h,current,here,here,0,PhoneServices.MEDICAL);
        var medic=AmbulanceCrew.responder(van);
        long expiry=city.getGameTime()+3600;
        var first=new PhoneServices.Taxi(UUID.randomUUID(),here.east(4),here,PhoneServices.MEDICAL,0,expiry,false);
        stable.setAttached(PhoneServices.TAXI,first);
        critical.setAttached(PhoneServices.TAXI,new PhoneServices.Taxi(UUID.randomUUID(),here.east(25),here,
                PhoneServices.MEDICAL,0,expiry,false));
        try {
            PhoneServices.tickTaxi(van,city);
            h.assertTrue(!current.hasAttached(PhoneServices.TAXI) && !current.isPassenger()
                    && stable.getAttached(PhoneServices.TAXI).equals(first) && critical.getUUID().equals(van.taxiOwner())
                    && medic!=null && PoliceRescue.paramedic(critical)==medic,
                    "The free team takes a critical call before a closer routine pickup");
        } finally {
            PhoneServices.endService(critical,PhoneServices.MEDICAL);
            PhoneServices.endService(stable,PhoneServices.MEDICAL);
            PhoneServices.endService(current,PhoneServices.MEDICAL);
        }
        h.succeed();
    }

    @GameTest(structure="napuli:police_arena",maxTicks=500)
    public void ambulanceFindsAPedestrianEntranceWhenTheDrivewayIsClosed(GameTestHelper h) {
        var city=h.getLevel();
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            h.setBlock(x,0,z,z<10 ? Blocks.POLISHED_DEEPSLATE : Blocks.STONE);
            for (int y=1;y<=4;y++) h.setBlock(x,y,z,z==10 && x!=13 ? Blocks.STONE : Blocks.AIR);
        }
        var start=h.absolutePos(new BlockPos(6,1,3));
        var entrance=h.absolutePos(new BlockPos(6,1,14));
        var p=player(h,"Curb118");
        p.setHealth(10);
        p.getFoodData().setFoodLevel(10);
        var van=trafficRide(h,p,start,entrance,0,PhoneServices.MEDICAL);
        h.runBeforeTestEnd(()->PhoneServices.endService(p,PhoneServices.MEDICAL));
        h.succeedWhen(()->{
            h.assertTrue(!p.hasAttached(PhoneServices.TAXI) && ServiceReturn.active(van) && p.getHealth()>=18,
                    "An alternative stop is used when a wall blocks the hospital ramp, van at "+van.position());
            h.assertTrue(van.getZ()>start.getZ()+2 && van.getZ()<entrance.getZ()-4
                    && PlayerNavigator.walking(city,van.blockPosition(),entrance,1024).reached(),
                    "The chosen stop has pedestrian access and the ambulance stays on its side of the wall");
        });
    }

    @GameTest(structure="napuli:police_arena",maxTicks=520)
    public void civilianAmbulanceFollowsTheCallerAndWaitsForConsent(GameTestHelper h) {
        civilianRescue(h, false, false);
    }

    @GameTest(structure="napuli:police_arena",maxTicks=520)
    public void civilianAmbulanceAssistsACriticalCallerWithoutCustody(GameTestHelper h) {
        civilianRescue(h, true, false);
    }

    @GameTest(structure="napuli:police_arena",maxTicks=520)
    public void civilianAmbulanceCancellationRecallsBothCrewMembers(GameTestHelper h) {
        civilianRescue(h, false, true);
    }

    private static void civilianRescue(GameTestHelper h, boolean critical, boolean cancel) {
        var city = h.getLevel();
        for (int x=0; x<16; x++) for (int z=0; z<16; z++) {
            h.setBlock(x,0,z,z<=10 ? Blocks.POLISHED_DEEPSLATE : Blocks.STONE);
            for (int y=1; y<=4; y++) h.setBlock(x,y,z,Blocks.AIR);
        }
        var p = player(h, "Caller118");
        var from = h.absolutePos(new BlockPos(3,1,14));
        var target = h.absolutePos(new BlockPos(12,1,14));
        p.setGameMode(GameType.SURVIVAL);
        p.snapTo(from.getX()+.5,from.getY(),from.getZ()+.5,0,0);
        p.setHealth(critical ? 5 : 12);
        p.getFoodData().setFoodLevel(10);
        int funds = NapoliStreet.cash(p);
        long now = city.getGameTime();
        h.assertTrue(PhoneServices.serviceRide(p,PhoneServices.MEDICAL,PhoneServices.clinicEntrance()), "A civilian requests 118");
        var booking = p.getAttached(PhoneServices.TAXI);
        h.assertTrue(booking.readyAt()-now == (critical ? 40 : RoadDriving.AMBULANCE_DISPATCH_TICKS),
                "A critical call has shorter dispatch time");
        var tracked = new CityCompanion.Goal("servizio/taxi", booking.pickup(), CityText.t("phone.service.ambulance_button"));
        p.setAttached(CityCompanion.GOAL, tracked);
        var reached = new boolean[1];
        var crew = new NapoliResident[2];
        h.runBeforeTestEnd(() -> PhoneServices.endService(p,PhoneServices.MEDICAL));
        h.onEachTick(() -> {
            PhoneServices.spawnRide(p);
            if (!(city.getEntity(booking.id()) instanceof CityVehicle van)) return;
            var medic = PoliceRescue.paramedic(p);
            if (crew[0] == null) {
                crew[0] = van.serviceDriver();
                crew[1] = medic;
                h.assertTrue(medic != null && medic.getVehicle()==van && !medic.getMainHandItem().isEmpty(),
                        "A responder with a rescue bag leaves with the ambulance");
                p.snapTo(target.getX()+.5,target.getY(),target.getZ()+.5,0,0);
            }
            h.assertTrue(crew[0]!=null && crew[0].getVehicle()==van && crew[1]==medic && medic!=crew[0],
                    "The driver remains behind the wheel and the same responder handles the call");
            h.assertTrue(!Carabinieri.restrained(p) && !PoliceRescue.active(p) && NapoliStreet.cash(p)==funds,
                    "Ordinary rescue never creates custody or charges a fare");
            if (!medic.isPassenger() && medic.distanceToSqr(p)<4 && medic.hasLineOfSight(p)) reached[0]=true;
            if (cancel && reached[0]) {
                PhoneServices.cancel(p,"taxi");
                h.assertTrue(!p.hasAttached(PhoneServices.TAXI) && !p.hasAttached(CityCompanion.GOAL)
                        && ServiceReturn.active(van) && ServiceReturn.returning(medic) && crew[0].getVehicle()==van && !p.isPassenger(),
                        "Cancelling recalls the same team and clears the booking and tracker");
                h.succeed();
            }
        });
        if (cancel) return;
        h.succeedWhen(() -> {
            var van = (CityVehicle)city.getEntity(booking.id());
            h.assertTrue(van!=null && reached[0] && crew[1].getVehicle()==van && p.getHealth()>=(critical ? 9 : 16),
                      "The responder reaches the new location, treats the patient in person and gets back in. Van "
                              +van+", booking "+p.getAttached(PhoneServices.TAXI)+", medic "+crew[1]);
            if (critical) {
                h.assertTrue(p.getVehicle()==van && !p.hasAttached(CityCompanion.GOAL) && van.passengerCount()==1,
                        "The critical caller walks back with assistance and boards automatically");
            } else {
                var pickup = p.getAttached(PhoneServices.TAXI).pickup();
                h.assertTrue(PhoneServices.waitingAtPickup(van) && !p.isPassenger() && p.blockPosition().equals(target)
                        && pickup.equals(p.getAttached(CityCompanion.GOAL).position()) && !pickup.equals(booking.pickup())
                        && pickup.distToCenterSqr(van.position())<16, "The GPS follows the new stop and the player remains free to board");
            }
        });
    }

    @GameTest(structure="napuli:police_arena",maxTicks=360)
    public void criticallyInjuredPrisonerReceivesAnAutomaticAmbulanceAndAid(GameTestHelper h) {
        var city=h.getLevel();
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            h.setBlock(x,0,z,z<=10 ? Blocks.POLISHED_DEEPSLATE : Blocks.STONE);
            for(int y=1;y<=4;y++) h.setBlock(x,y,z,Blocks.AIR);
        }
        var p=player(h,"RescuePatient");
        var arrest=h.absolutePos(new BlockPos(12,1,14));
        p.snapTo(arrest.getX()+.5,arrest.getY(),arrest.getZ()+.5,0,0);
        p.setGameMode(GameType.SURVIVAL);
        p.setHealth(6);
        var cash=NapoliStreet.cash(p);
        Carabinieri.completeInspection(p);
        var ride=p.getAttached(PhoneServices.TAXI);
        h.assertTrue(Carabinieri.restrained(p) && PoliceRescue.active(p) && ride!=null
                && ride.label().equals(PhoneServices.MEDICAL) && ride.fare()==0,"118 takes priority over patrol pickup");
        PhoneServices.cancel(p,"taxi");
        h.assertTrue(ride.equals(p.getAttached(PhoneServices.TAXI)) && PhoneServices.active(p).isEmpty(),
                "The patient cannot accidentally cancel a medical transfer from the phone");
        var aided=new java.util.concurrent.atomic.AtomicBoolean();
        h.runBeforeTestEnd(()->PhoneServices.endService(p,PhoneServices.MEDICAL));
        h.onEachTick(()->{
            Carabinieri.tickCustody(city,p);
            PhoneServices.spawnRide(p);
            var medic=PoliceRescue.paramedic(p);
            if (medic!=null && !medic.isPassenger() && medic.distanceToSqr(p)<4) aided.set(true);
            h.assertTrue(!Carabinieri.isJailed(p) && Carabinieri.jailSecondsLeft(p)==0,"Care never consumes prison time");
        });
        h.succeedWhen(()->{
            h.assertTrue(p.getVehicle() instanceof CityVehicle,"The crew reaches the patient and boards them automatically");
            var car=(CityVehicle)p.getVehicle();
            h.assertTrue(aided.get() && p.getHealth()>=10 && car.ambulance() && car.serviceDriver()!=null
                    && PoliceRescue.paramedic(p).getVehicle()==car && !car.isDriverSeat(p),"Driver, responder and treated passenger ride together");
            h.assertTrue(!car.passengerLocation(p).equals(car.passengerLocation(PoliceRescue.paramedic(p))),
                    "The paramedic and the patient have distinct seats in the rear cabin");
            h.assertTrue(NapoliStreet.cash(p)==cash,"No charge for medical transport");
        });
    }

    @GameTest(structure="napuli:police_arena",maxTicks=320)
    public void dispatchedEscortUpdatesItsStopWhenThePlayerMoves(GameTestHelper h) {
        var city=h.getLevel();
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            h.setBlock(x,0,z,Blocks.POLISHED_DEEPSLATE);
            for(int y=1;y<=4;y++) h.setBlock(x,y,z,Blocks.AIR);
        }
        var p=player(h,"PickupMoved");
        var start=h.absolutePos(new BlockPos(3,1,3));
        p.snapTo(start.getX()+.5,start.getY(),start.getZ()+.5,0,0);
        Carabinieri.beginCustody(p,60);
        PhoneServices.spawnRide(p);
        var ride=p.getAttached(PhoneServices.TAXI);
        var vehicle=(CityVehicle)city.getEntity(ride.id());
        h.assertTrue(vehicle!=null && vehicle.serviceKind()==2 && !p.isPassenger(),"A patrol is dispatched on a short road");
        h.assertTrue(vehicle.distanceToSqr(p)>=64 && vehicle.blockPosition().distSqr(ride.pickup())>=36,"Patrol starts away from the caller and the pickup");
        h.runBeforeTestEnd(()->PhoneServices.endEscort(p));
        var target=h.absolutePos(new BlockPos(3,1,13));
        h.runAtTickTime(5,()->p.snapTo(target.getX()+.5,target.getY(),target.getZ()+.5,0,0));
        h.succeedWhen(()->{
            h.assertTrue(p.getVehicle()==vehicle,"The same patrol picks the player up after a change of position");
            h.assertTrue(vehicle.blockPosition().distSqr(target)<25,"Boarding takes place at the updated location");
        });
    }

    private static CityVehicle patrolCar(GameTestHelper h,int x,int z,ServerPlayer suspect) {
        var city=h.getLevel();
        var at=h.absolutePos(new BlockPos(x,1,z));
        var officer=NapoliResident.spawn(city,NapoliResident.Role.CARABINIERE,at,0);
        var vehicle=(CityVehicle)PoliceVehicles.create(city,officer,"car");
        h.assertTrue(vehicle!=null && officer.startRiding(vehicle),"An available patrol starts on the road");
        PoliceVehicles.course(vehicle,suspect,suspect.blockPosition(),city.getGameTime(),List.of(at,suspect.blockPosition()));
        h.runBeforeTestEnd(()->{
            PatrolPickup.clear(vehicle);
            vehicle.discardServiceDrivers();
            officer.discard();
            vehicle.discard();
        });
        return vehicle;
    }

    @GameTest(structure="napuli:police_arena", maxTicks=720)
    public void anEscortDrivesPastItsInitialSearchRange(GameTestHelper h) {
        for (int x = 0; x <= 93; x++)
            for (int z = 2; z <= 14; z++) h.setBlock(x, 20, z, Blocks.POLISHED_DEEPSLATE);
        for (int y = 21; y <= 24; y++)
            for (int z = 6; z <= 10; z++) h.setBlock(42, y, z, Blocks.STONE);
        var start = h.absolutePos(new BlockPos(4, 21, 8));
        var goal = h.absolutePos(new BlockPos(89, 21, 8));
        var city = h.getLevel();
        var forced = ChunkPos.rangeClosed(ChunkPos.containing(h.absolutePos(new BlockPos(0, 20, 2))),
                ChunkPos.containing(h.absolutePos(new BlockPos(93, 20, 14))))
                .filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false)));
        var p = player(h, "EscortDrive");
        var vehicle = boardEscort(h, p, start, goal);
        h.onEachTick(() -> {
            if (Carabinieri.restrained(p)) Carabinieri.tickCustody(city, p);
        });
        h.succeedWhen(() -> {
            h.assertTrue(Carabinieri.isJailed(p), "The escort reaches the prison and starts the sentence");
            h.assertTrue(goal.distToCenterSqr(vehicle.position()) < 100 && vehicle.distanceToSqr(start.getX(), start.getY(), start.getZ()) > 64 * 64,
                    "The patrol drives around the wall and beyond the initial navigation range. Last position " + vehicle.position()
                            + ", distance from start " + Math.sqrt(start.distToCenterSqr(vehicle.position())) + ", goal " + goal);
            assertCustodyComplete(h, p, vehicle);
        });
    }

    @GameTest(structure="napuli:police_arena", maxTicks=260, padding=20)
    public void escortCanWalkPastAnObstructionWithoutStartingTheSentence(GameTestHelper h) {
        var city=h.getLevel();
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            h.setBlock(x,0,z,Blocks.POLISHED_DEEPSLATE);
            for (int y=1;y<=4;y++) h.setBlock(x,y,z,Blocks.AIR);
        }
        var start=h.absolutePos(new BlockPos(8,1,8));
        var p=player(h,"EscortBypass");
        var patrol=boardEscort(h,p,start,start.east(90));
        var officer=PhoneServices.dismountEscort(p);
        var cell=NapoliPrison.CELLS.getFirst();
        p.setAttached(PrisonEscort.CELL,cell);
        var origin=p.position();
        var target=PrisonEscort.bypass(city,p,officer);
        var previous=new net.minecraft.world.phys.Vec3[]{origin};
        h.assertTrue(ServiceReturn.active(patrol) && !p.isPassenger() && target.distToCenterSqr(origin)>9,
                "The old patrol leaves and the original driver walks the passenger to a reachable pickup");
        h.onEachTick(()->{
            boolean reached=PrisonEscort.accompany(city,p,target);
            h.assertTrue(p.position().distanceToSqr(previous[0])<1 && Carabinieri.restrained(p)
                    && !Carabinieri.isJailed(p) && Carabinieri.jailSecondsLeft(p)==0,"The bypass is walked without starting prison time");
            previous[0]=p.position();
            if (reached) {
                h.assertTrue(officer!=null && officer.distanceToSqr(p)<9,"The same officer accompanied the player");
                PrisonEscort.endWalk(city,p);
                h.assertTrue(ServiceReturn.returning(officer) && cell.equals(PrisonEscort.assignedCell(p))
                        && PhoneServices.serviceRide(p,PhoneServices.ESCORT,start),"The next patrol takes over with the same assigned cell");
                h.succeed();
            }
        });
    }

    @GameTest(structure="napuli:police_arena", maxTicks=1100)
    public void aTrappedEscortDeliversThePassengerAndCleansUp(GameTestHelper h) {
        for (int x = 3; x <= 11; x++)
            for (int z = 3; z <= 11; z++) h.setBlock(x, 0, z, Blocks.POLISHED_DEEPSLATE);
        for (int y = 1; y <= 4; y++) {
            for (int side = 5; side <= 9; side++) {
                h.setBlock(5, y, side, Blocks.STONE);
                h.setBlock(9, y, side, Blocks.STONE);
                h.setBlock(side, y, 5, Blocks.STONE);
                h.setBlock(side, y, 9, Blocks.STONE);
            }
        }
        var start = h.absolutePos(new BlockPos(7, 1, 7));
        var p = player(h, "EscortStalled");
        var vehicle = boardEscort(h, p, start, start.east(90));
        h.onEachTick(() -> {
            if (Carabinieri.restrained(p)) Carabinieri.tickCustody(h.getLevel(), p);
        });
        h.runAtTickTime(100, () -> h.assertTrue(p.getVehicle() == vehicle && Carabinieri.restrained(p),
                "A temporarily blocked patrol gets time to resume its route"));
        h.succeedWhen(() -> {
            h.assertTrue(Carabinieri.isJailed(p), "A permanently blocked patrol transfers the prisoner into a cell");
            assertCustodyComplete(h, p, vehicle);
        });
    }

    @GameTest(structure="napuli:police_arena", maxTicks=410)
    public void theDriverWalksThePrisonerToTheirCellDoor(GameTestHelper h) {
        var city = h.getLevel();
        var gate = NapoliPrison.GATE;
        var original = new HashMap<BlockPos, BlockState>();
        for (var pos : BlockPos.betweenClosed(gate.offset(-3, -1, -3), gate.offset(3, 2, 31))) {
            original.put(pos.immutable(), city.getBlockState(pos));
            city.setBlock(pos, pos.getY() < gate.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
        }
        var forced = ChunkPos.rangeClosed(ChunkPos.containing(gate.offset(-3,0,-3)), ChunkPos.containing(gate.offset(3,0,31)))
                .filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> {
            original.forEach((pos, state) -> city.setBlock(pos, state, Block.UPDATE_KNOWN_SHAPE));
            forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false));
        });
        var p = player(h, "EscortFoot");
        p.teleportTo(city, gate.getX() + .5, gate.getY(), gate.getZ() + .5, Set.of(), 0, 0, true);
        var car = boardEscort(h, p, gate, gate);
        var officer = (NapoliResident)car.getPassengers().stream().filter(NapoliResident.class::isInstance).findFirst().orElseThrow();
        var reachedDoor = new HashSet<BlockPos>();
        h.onEachTick(() -> {
            if (!Carabinieri.restrained(p)) return;
            if (!p.isPassenger() && PrisonEscort.officer(officer) && !officer.isRemoved() && officer.distanceToSqr(p) < 9) {
                for (var cell : Carabinieri.CELLS) {
                    if (p.blockPosition().equals(PrisonEscort.front(cell)) && !Carabinieri.isJailed(p)) reachedDoor.add(cell);
                }
            }
            Carabinieri.tickCustody(city, p);
        });
        h.succeedWhen(() -> {
            h.assertTrue(Carabinieri.isJailed(p), "The sentence begins after the escort");
            h.assertTrue(reachedDoor.contains(p.blockPosition()), "The driver stays with the player in the corridor before admission to the assigned cell");
            h.assertTrue(ServiceReturn.returning(officer) || officer.getVehicle()==car, "The officer returns to the patrol after admission");
            assertCustodyComplete(h, p, car);
        });
    }

    private static CityVehicle boardEscort(GameTestHelper h, ServerPlayer p, BlockPos start, BlockPos goal) {
        var city = h.getLevel();
        p.snapTo(start.getX() + .5, start.getY(), start.getZ() + .5, 0, 0);
        NapoliStreet.credit(p, 100 - NapoliStreet.cash(p));
        Carabinieri.beginCustody(p, Carabinieri.JAIL_SECONDS);
        var id = UUID.randomUUID();
        var vehicle = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT);
        vehicle.setUUID(id);
        vehicle.configureTaxi(id, p.getUUID());
        vehicle.serviceKind(2);
        vehicle.snapTo(p.getX(), p.getY(), p.getZ(), 0, 0);
        h.assertTrue(city.addFreshEntity(vehicle), "The patrol vehicle spawns");
        var officer = NapoliResident.create(city, NapoliResident.Role.CARABINIERE, start, 0);
        officer.addTag(CityVehicle.SERVICE_DRIVER);
        officer.setNoAi(true);
        h.assertTrue(city.addFreshEntity(officer) && officer.startRiding(vehicle), "The officer occupies the driver's seat");
        p.setAttached(PhoneServices.TAXI, new PhoneServices.Taxi(id, start, goal, PhoneServices.ESCORT, 0, Long.MAX_VALUE, true));
        h.assertTrue(PhoneServices.boardTaxi(p, vehicle), "The player boards the resumed prepaid escort");
        h.runBeforeTestEnd(() -> { officer.discard(); vehicle.discard(); });
        return vehicle;
    }

    private static void assertCustodyComplete(GameTestHelper h, ServerPlayer p, CityVehicle vehicle) {
        h.assertTrue(!p.isPassenger() && !Carabinieri.restrained(p) && !p.hasAttached(PhoneServices.TAXI) && ServiceReturn.active(vehicle),
                "Delivery releases the passenger and starts the return trip");
        h.assertTrue(Carabinieri.CELLS.contains(p.blockPosition()) && p.gameMode() == GameType.ADVENTURE,
                "The player waits out the original sentence in a prison cell");
        h.assertTrue(NapoliStreet.cash(p) == 100, "Custody never charges a taxi fare");
    }

    // Reserve room for the whole road so nearby tests cannot add a second passing lane.
    @GameTest(structure="napuli:police_arena", maxTicks=500, padding=20)
    public void aTaxiBacksIntoABayAndAnOncomingAmbulancePasses(GameTestHelper h) {
        var city = h.getLevel();
        var chunks = ChunkPos.rangeClosed(ChunkPos.containing(h.absolutePos(new BlockPos(-2, 20, -12))),
                ChunkPos.containing(h.absolutePos(new BlockPos(11, 20, 36)))).toList();
        var forced = chunks.stream().filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false)));
        for (int x = 1; x <= 8; x++) for (int z = -9; z <= 33; z++) {
            boolean road = x >= 5 || z >= 3 && z <= 8;
            h.setBlock(x, 20, z, road ? Blocks.POLISHED_DEEPSLATE : Blocks.GRASS_BLOCK);
        }
        h.startSequence().thenWaitUntil(() -> {
            for (var chunk : chunks) h.assertTrue(city.areEntitiesActuallyLoadedAndTicking(chunk),
                    "The whole road is loaded for entities");
        }).thenExecute(() -> verifyTrafficPullOver(h));
    }

    @GameTest(structure="napuli:police_arena", maxTicks=500, padding=42)
    public void taxiPullsAsideForAnAmbulanceFromBehindThenResumesItsTrip(GameTestHelper h) {
        var city=h.getLevel();
        var from=h.absolutePos(new BlockPos(0,30,0));
        var to=h.absolutePos(new BlockPos(16,30,56));
        var forced=ChunkPos.rangeClosed(ChunkPos.containing(from),ChunkPos.containing(to))
                .filter(c -> city.setChunkForced(c.x(),c.z(),true)).toList();
        h.runBeforeTestEnd(()->forced.forEach(c->city.setChunkForced(c.x(),c.z(),false)));
        for (int x=0;x<=16;x++) for (int z=0;z<=56;z++) h.setBlock(x,30,z,Blocks.POLISHED_DEEPSLATE);
        var start=from.offset(8,1,16);
        var goal=from.offset(8,1,52);
        var passenger=player(h,"SirenTaxi");
        var patient=player(h,"Siren118");
        patient.setHealth(6);
        var taxi=trafficRide(h,passenger,start,goal,0,"Taxi");
        var van=trafficRide(h,patient,start.north(12),goal.north(7),0,PhoneServices.MEDICAL);
        boolean[] pulledOver={false}, passed={false}, resumed={false};
        h.onEachTick(()->{
            if (taxi.isRemoved()) return;
            double offset=start.getX()+.5-taxi.getX();
            h.assertTrue(ServiceReturn.active(taxi) ? !passenger.isPassenger() : passenger.getVehicle()==taxi,"The taxi keeps its passenger through re-entry");
            if (!van.isRemoved()) {
                h.assertTrue(!taxi.getBoundingBox().intersects(van.getBoundingBox()),"No overlap at any point in the pass");
                h.assertTrue(ServiceReturn.active(van) ? !patient.isPassenger() : patient.getVehicle()==van,"The patient remains aboard during the pass");
                if (offset>2.5 && van.mechanics().siren() && van.getZ()<taxi.getZ()) pulledOver[0]=true;
                if (pulledOver[0] && van.getZ()>taxi.getZ()+5) passed[0]=true;
                if (pulledOver[0] && !passed[0]) h.assertTrue(offset>2.5,"Stay aside until the entire ambulance has passed");
            }
            if (passed[0] && Math.abs(offset)<.25 && taxi.getZ()>start.getZ()+9) resumed[0]=true;
        });
        h.succeedWhen(()->{
            h.assertTrue(pulledOver[0] && passed[0] && resumed[0],"Pull over, wait and merge in order. Taxi "
                    +taxi.position()+", ambulance "+van.position()+", stages "+pulledOver[0]+"/"+passed[0]+"/"+resumed[0]);
            h.assertTrue(ServiceReturn.active(taxi) && ServiceReturn.active(van) && goal.distToCenterSqr(ServiceReturn.handover(taxi))<16
                    && goal.north(7).distToCenterSqr(ServiceReturn.handover(van))<16 && patient.getHealth()>=14,
                    "Both original trips finish after the pass");
        });
    }

    @GameTest(structure="napuli:police_arena", maxTicks=540, padding=52)
    public void occupiedTaxisKeepACorridorOpenForTheWholeAmbulance(GameTestHelper h) {
        var city=h.getLevel();
        var from=h.absolutePos(new BlockPos(0,40,0));
        var chunks=ChunkPos.rangeClosed(ChunkPos.containing(from),ChunkPos.containing(from.offset(18,0,62))).toList();
        var forced=chunks.stream().filter(c->city.setChunkForced(c.x(),c.z(),true)).toList();
        h.runBeforeTestEnd(()->forced.forEach(c->city.setChunkForced(c.x(),c.z(),false)));
        for (int x=0;x<=18;x++) for (int z=0;z<=62;z++) h.setBlock(x,40,z,Blocks.POLISHED_DEEPSLATE);
        var start=from.offset(10,1,4);
        double centre=from.getX()+9;
        var patient=player(h,"Corridor118");
        patient.setHealth(6);
        var van=trafficRide(h,patient,start,start.south(39),0,PhoneServices.MEDICAL);
        var taxis=new CityVehicle[4];
        var riders=new ServerPlayer[4];
        var goals=new BlockPos[4];
        for (int i=0;i<4;i++) {
            var at=from.offset(i%2==0?7:10,1,i<2?14:20);
            riders[i]=player(h,"Queue"+i);
            goals[i]=at.south(i<2?35:37);
            taxis[i]=trafficRide(h,riders[i],at,goals[i],0,"Taxi");
        }
        boolean[] passed=new boolean[4];
        h.onEachTick(()->{
            for (int i=0;i<taxis.length;i++) {
                var taxi=taxis[i];
                if (taxi.isRemoved()) continue;
                h.assertTrue(ServiceReturn.active(taxi) ? !riders[i].isPassenger() : riders[i].getVehicle()==taxi,"Passengers remain in their own taxi");
                for (int j=0;j<i;j++) h.assertTrue(taxis[j].isRemoved() || !taxi.getBoundingBox().intersects(taxis[j].getBoundingBox()),
                        "The queue never overlaps, taxis "+i+" and "+j);
                if (van.isRemoved()) continue;
                h.assertTrue(!taxi.getBoundingBox().intersects(van.getBoundingBox()),"Clearance along both rows");
                if (!ServiceReturn.active(van) && Math.abs(taxi.getZ()-van.getZ())<.6) {
                    h.assertTrue(Math.abs(van.getX()-centre)<.3 && (taxi.getX()-centre)*(i%2==0?-1:1)>2.4,
                            "The ambulance is centred as it passes taxi "+i+", van "+van.position()+", taxi "+taxi.position());
                    passed[i]=true;
                }
            }
        });
        h.succeedWhen(()->{
            h.assertTrue(ServiceReturn.active(van) && patient.getHealth()>=14,"The ambulance delivers the patient, van "+van.position());
            for (int i=0;i<4;i++) h.assertTrue(passed[i] && ServiceReturn.active(taxis[i]) && !riders[i].hasAttached(PhoneServices.TAXI)
                    && goals[i].distToCenterSqr(ServiceReturn.handover(taxis[i]))<16,"Taxi "+i+" resumes the same trip, passed="
                    +passed[i]+", position "+taxis[i].position()+", goal "+goals[i]);
        });
    }

    private static void verifyTrafficPullOver(GameTestHelper h) {
        var taxiStart = h.absolutePos(new BlockPos(6, 21, 9));
        var ambulanceStart = h.absolutePos(new BlockPos(6, 21, 17));
        var taxiGoal = h.absolutePos(new BlockPos(6, 21, 32));
        var clinic = h.absolutePos(new BlockPos(6, 21, -6));
        var taxiPassenger = player(h, "YieldTaxi");
        var patient = player(h, "YieldMedical");
        patient.setHealth(6);
        patient.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NAUSEA, 1000));
        var taxi = trafficRide(h, taxiPassenger, taxiStart, taxiGoal, 0, "Destinazione");
        var ambulance = trafficRide(h, patient, ambulanceStart, clinic, 180, PhoneServices.MEDICAL);
        var backedIntoBay = new boolean[1];
        h.onEachTick(() -> {
            if (taxi.getX() < taxiStart.getX() - 2 && taxi.getZ() < taxiStart.getZ()) backedIntoBay[0] = true;
            h.assertTrue(taxi.isRemoved() || ambulance.isRemoved() || !taxi.getBoundingBox().intersects(ambulance.getBoundingBox()),
                    "The vehicles keep their full bodies apart throughout the maneuver");
        });
        h.succeedWhen(() -> {
            h.assertTrue(!taxiPassenger.hasAttached(PhoneServices.TAXI) && !patient.hasAttached(PhoneServices.TAXI),
                    "Both vehicles deliver their passengers after the head-on encounter");
            h.assertTrue(backedIntoBay[0], "The civilian ride backs into a bay before continuing");
            h.assertTrue(ServiceReturn.active(taxi) && ServiceReturn.handover(taxi).distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(taxiGoal)) < 100,
                    "The taxi resumes its trip and reaches its destination after yielding");
            h.assertTrue(ServiceReturn.active(ambulance) && ServiceReturn.handover(ambulance).distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(clinic)) < 100
                    && patient.getHealth() >= 14 && !patient.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA),
                    "The ambulance crosses the conflict and treats the patient once at arrival");
        });
    }

    @GameTest(structure="napuli:police_arena",maxTicks=600,padding=60)
    public void sameAmbulanceDrivesBackAfterTreatment(GameTestHelper h) {
        var city=h.getLevel();
        var start=h.absolutePos(new BlockPos(7,51,4));
        var goal=start.south(35);
        RealCityFixture.keep(h,city,start.west(7),goal.east(7));
        for (var at:BlockPos.betweenClosed(start.offset(-7,-1,-4),goal.offset(7,-1,6)))
            city.setBlockAndUpdate(at,Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        var patient=player(h,"Return118");
        patient.setHealth(6);
        var van=trafficRide(h,patient,start,goal,0,PhoneServices.MEDICAL);
        var driver=van.serviceDriver();
        var medic=AmbulanceCrew.responder(van);
        var previous=new net.minecraft.world.phys.Vec3[]{van.position()};
        h.onEachTick(()->{
            h.assertTrue(previous[0].distanceToSqr(van.position())<1,"No jump on either leg");
            previous[0]=van.position();
            if (!van.isRemoved()) h.assertTrue(driver.getVehicle()==van && medic.getVehicle()==van,"Original crew on board");
            else h.assertTrue(start.distToCenterSqr(van.position())<16,"Vehicle can only leave the simulation at its base");
        });
        h.succeedWhen(()->h.assertTrue(ServiceReturn.active(van) && goal.distToCenterSqr(ServiceReturn.handover(van))<16
                && patient.getHealth()>=14 && !patient.isPassenger() && start.distToCenterSqr(van.position())<16,
                "Ambulance travels to the clinic and returns to dispatch, now at "+van.position()));
    }

    private static CityVehicle trafficRide(GameTestHelper h, ServerPlayer p, BlockPos start, BlockPos goal, float yaw, String label) {
        var city = h.getLevel();
        var id = UUID.randomUUID();
        var position = net.minecraft.world.phys.Vec3.atBottomCenterOf(start);
        var vehicle = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT);
        vehicle.setUUID(id);
        vehicle.configureTaxi(id, p.getUUID());
        vehicle.serviceKind(label.equals(PhoneServices.MEDICAL) ? 1 : 0);
        vehicle.snapTo(position.x, position.y, position.z, yaw, 0);
        p.teleportTo(city, position.x, position.y, position.z, Set.of(), yaw, 0, true);
        p.setAttached(PhoneServices.TAXI, new PhoneServices.Taxi(id, start, goal, label, 0, Long.MAX_VALUE, false));
        h.assertTrue(city.addFreshEntity(vehicle) && PhoneServices.boardTaxi(p, vehicle), "The passenger boards the real service vehicle");
        h.runBeforeTestEnd(vehicle::discard);
        return vehicle;
    }

    @GameTest(structure="napuli:police_arena", maxTicks=540, padding=24)
    public void anAmbulanceDetoursAroundAStreetClosureDuringTheTrip(GameTestHelper h) {
        verifyServiceDetour(h, true, 10);
    }

    @GameTest(structure="napuli:police_arena", maxTicks=540, padding=24)
    public void ambulanceBacktracksWhenTheRoadClosesPastTheJunction(GameTestHelper h) {
        verifyServiceDetour(h, true, 18);
    }

    @GameTest(structure = "napuli:police_arena", maxTicks = 540, padding=24)
    public void aTaxiDetoursAroundAStreetClosureDuringTheTrip(GameTestHelper h) {
        verifyServiceDetour(h, false, 10);
    }

    @GameTest(structure="napuli:police_arena",maxTicks=260)
    public void ambulanceLeavesRoomForFixedMarketWorkers(GameTestHelper h) {
        var city=h.getLevel();
        for (int x=0;x<=15;x++) for (int z=0;z<=15;z++) {
            h.setBlock(x,0,z,Blocks.POLISHED_DEEPSLATE);
            for (int y=1;y<=4;y++) h.setBlock(x,y,z,Blocks.AIR);
        }
        var staff=new ArrayList<NapoliResident>();
        for (int z:List.of(7,11)) {
            var vendor=NapoliResident.spawn(city,NapoliResident.Role.SHIFT_WORKER,h.absolutePos(new BlockPos(6,1,z)),0);
            vendor.setNoAi(true);
            staff.add(vendor);
        }
        h.runBeforeTestEnd(()->staff.forEach(NapoliResident::discard));
        var start=h.absolutePos(new BlockPos(7,1,1));
        var goal=h.absolutePos(new BlockPos(7,1,15));
        var van=trafficRide(h,player(h,"MarketRescue"),start,goal,0,PhoneServices.MEDICAL);
        h.onEachTick(()->{
            for (var n:staff) h.assertTrue(!van.getBoundingBox().intersects(n.getBoundingBox()),"No overlap with a worker");
        });
        h.succeedWhen(()->h.assertTrue(ServiceReturn.active(van) && goal.distToCenterSqr(ServiceReturn.handover(van))<16,
                  "The ambulance passes the market without waiting for the workers to leave their posts. Van "
                          +van.position()+", goal "+goal+", route "+RoadDriving.remainingRoute(van)));
    }

    private static void verifyServiceDetour(GameTestHelper h, boolean medical, int closureTick) {
        var city = h.getLevel();
        var from = h.absolutePos(new BlockPos(4, 20, 1));
        var to = h.absolutePos(new BlockPos(20, 20, 33));
        var forced = ChunkPos.rangeClosed(ChunkPos.containing(from), ChunkPos.containing(to))
                .filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false)));
        for (int x = 4; x <= 20; x++) for (int z = 1; z <= 33; z++) {
            boolean road = x >= 5 && x <= 9 || x >= 15 && x <= 19 || z <= 6 || z >= 25;
            h.setBlock(x, 20, z, road ? Blocks.POLISHED_DEEPSLATE : Blocks.GRASS_BLOCK);
            for (int y = 21; y <= 24; y++) h.setBlock(x, y, z, Blocks.AIR);
        }
        var start = h.absolutePos(new BlockPos(7, 21, 4));
        var clinic = h.absolutePos(new BlockPos(7, 21, 30));
        var passenger = player(h, medical ? "ClosureMed"+closureTick : "ClosureTaxi");
        if (medical) passenger.setHealth(6);
        var car = trafficRide(h, passenger, start, clinic, 0, medical ? PhoneServices.MEDICAL : "Destinazione");
        if (medical) h.assertTrue(car.getBbHeight() > VehicleCabin.layout(0).height(), "The rescue van checks its own roof clearance");

        h.runAtTickTime(closureTick, () -> {
            if (closureTick==18) h.assertTrue(car.getZ()>start.getZ()+3, "The van has passed the junction");
            for (int x = 5; x <= 9; x++) for (int y = 21; y <= 24; y++)
                h.setBlock(x, y, 15, Blocks.STONE);
        });
        var detour = new boolean[1];
        var previous = new net.minecraft.world.phys.Vec3[]{car.position()};
        h.onEachTick(() -> {
            if (car.isRemoved()) return;
            var at = car.position();
            h.assertTrue(at.distanceToSqr(previous[0]) < 1, "The vehicle reaches every intermediate position");
            h.assertTrue(RoadDriving.paved(city, car.blockPosition()), "The vehicle stays on paved streets");
            previous[0] = at;
            if (car.getX() >= h.absolutePos(new BlockPos(15, 21, 1)).getX()) detour[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(detour[0], "The vehicle takes the parallel street around the closure, at "+car.position());
            int tolerance = medical ? 4 : 10;
            h.assertTrue(ServiceReturn.active(car) && !passenger.hasAttached(PhoneServices.TAXI)
                    && clinic.distToCenterSqr(car.position()) < tolerance * tolerance,
                    "The vehicle completes the trip after its detour, at "+car.position()+" goal "+clinic);
            if (medical) h.assertTrue(passenger.getHealth() >= 14, "The ambulance treats the patient at the clinic");
        });
    }

    @GameTest public void batchesAndExtraMinutesIncreaseWorkAndPay(GameTestHelper h){
        for(var c:NapoliEmployment.Contract.values())h.assertTrue(c.quantity()>=3,"Each job requires a batch, repeated deliveries or sustained cleaning");
        h.assertTrue(NapoliEmployment.Contract.CARPENTER.quantity()==16,"A carpenter supplies four logs' worth of boards");
        h.assertTrue(NapoliEmployment.shiftPay(1500,10,false)==15&&NapoliEmployment.shiftPay(3000,10,false)==30,"Extra minutes and extra hours both increase the wage");
        HousingCapacityGameTest.withPlayers(h,1,ps->{var p=ps.getFirst();var c=NapoliEmployment.Contract.CARPENTER;p.getInventory().clearContent();
            p.getInventory().add(new ItemStack(Items.OAK_PLANKS,4));
            h.assertTrue(WorkResources.target(p,c)!=null,"A single processed log no longer completes the carpenter's task");
            p.getInventory().add(new ItemStack(Items.OAK_PLANKS,12));h.assertTrue(WorkResources.target(p,c)==null,"Guidance advances to delivery only after the entire batch is ready");
        });h.succeed();
    }
    @GameTest(structure="napuli:police_arena") public void endingAPursuitRestoresPatrollingOutsideTheOldHome(GameTestHelper h){
        for(int x=0;x<16;x++)for(int z=0;z<16;z++){h.setBlock(x,0,z,Blocks.STONE);for(int y=1;y<4;y++)h.setBlock(x,y,z,Blocks.AIR);}
        HousingCapacityGameTest.withPlayers(h,1,ps->{var p=ps.getFirst();var at=h.absolutePos(new BlockPos(5,1,5));var npc=NapoliResident.spawn(h.getLevel(),NapoliResident.Role.CARABINIERE,at,0);
            try{npc.setOnGround(true);npc.setHomeTo(at.east(80),10);p.snapTo(at.getX()+5,at.getY(),at.getZ(),0,0);PoliceTactics.pursue(npc,p,h.getLevel().getGameTime());PoliceTactics.stop(npc);
                h.assertTrue(!PoliceTactics.active(npc)&&npc.isWithinHome(npc.position()),"An escaped suspect releases the chase and restores a reachable patrol area");
                h.assertTrue(!npc.getNavigation().isDone(),"The officer immediately starts a patrol path");
            }finally{npc.discard();}
        });h.succeed();
    }
    private static <T> void restore(ServerLevel city,net.fabricmc.fabric.api.attachment.v1.AttachmentType<T> key,T value){if(value==null)city.removeAttached(key);else city.setAttached(key,value);}
    private static ServerPlayer player(GameTestHelper h){
        return player(h, "TaxiTest");
    }
    static ServerPlayer player(GameTestHelper h, String name){
        var city=h.getLevel();var server=city.getServer();var profile=new GameProfile(UUID.randomUUID(),name);var p=new ServerPlayer(server,city,profile,ClientInformation.createDefault());
        var connection=new Connection(PacketFlow.SERVERBOUND);var channel=new EmbeddedChannel(connection);server.getPlayerList().placeNewPlayer(connection,p,CommonListenerCookie.createInitial(profile,false));
        h.runBeforeTestEnd(()->{server.getPlayerList().remove(p);channel.finishAndReleaseAll();});return p;
    }
}
