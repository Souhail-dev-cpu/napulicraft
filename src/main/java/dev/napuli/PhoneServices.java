package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static dev.napuli.CityText.t;

/** Local phone services: requests survive a restart; their temporary actors never duplicate in saves. */
public final class PhoneServices {
    public static final String PIZZA_NUMBER = "0815550101", TAXI_NUMBER = "0815550202", MECHANIC_NUMBER = "0815550303";
    public static final int MECHANIC_PRICE = RoadsideMechanic.PRICE;
    static final int PIZZA_PRICE = NapoliStreet.PIZZA_PRICE + 4, PIZZA_DELAY = 334; // 20 clock minutes at 1,000 ticks/hour.
    static final String COURIER = "napuli_pizza_delivery", RESPONDER = "napuli_phone_police";
    static final String SERVICE_DRIVER = "napuli_service_driver";
    private static final String OWNER = "napuli_service_owner:";
    record Pizza(UUID id, long due) {
        static final Codec<Pizza> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Pizza::id), Codec.LONG.fieldOf("due").forGetter(Pizza::due)).apply(i, Pizza::new));
    }
    record Taxi(UUID id, BlockPos pickup, BlockPos goal, String label, int fare, long expires, boolean paid) {
        static final Codec<Taxi> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Taxi::id), BlockPos.CODEC.fieldOf("pickup").forGetter(Taxi::pickup),
                BlockPos.CODEC.fieldOf("goal").forGetter(Taxi::goal), Codec.STRING.fieldOf("label").forGetter(Taxi::label),
                Codec.INT.fieldOf("fare").forGetter(Taxi::fare), Codec.LONG.fieldOf("expires").forGetter(Taxi::expires),
                Codec.BOOL.fieldOf("paid").forGetter(Taxi::paid)).apply(i, Taxi::new));
    }
    static final AttachmentType<Pizza> PIZZA = AttachmentRegistry.<Pizza>builder().persistent(Pizza.CODEC).copyOnDeath().buildAndRegister(Napuli.id("phone_pizza_order"));
    static final AttachmentType<Taxi> TAXI = AttachmentRegistry.<Taxi>builder().persistent(Taxi.CODEC).copyOnDeath().buildAndRegister(Napuli.id("phone_taxi_booking"));
    private static final AttachmentType<Long> POLICE_UNTIL = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).copyOnDeath().buildAndRegister(Napuli.id("phone_police_cooldown"));
    private static final AttachmentType<Boolean> ASKED = AttachmentRegistry.create(Napuli.id("pizza_payment_requested"));
    private static final AttachmentType<Long> NEXT_SPAWN = AttachmentRegistry.create(Napuli.id("phone_service_spawn_retry"));
    private static final AttachmentType<Long> OFFICER_UNTIL = AttachmentRegistry.create(Napuli.id("phone_officer_until"));
    private static final AttachmentType<Boolean> AT_PICKUP = AttachmentRegistry.create(Napuli.id("phone_vehicle_at_pickup"));

    static final String MEDICAL = "Ambulanza 118", ESCORT = "Pattuglia di custodia";
    private record RoadStop(BlockPos position, Direction facing) {}

    static boolean serviceRide(ServerPlayer p, String label, BlockPos destination) {
        if (p.hasAttached(TAXI) || (Carabinieri.restrained(p) && !label.equals(ESCORT))) return false;
        var stop = roadStop(p, destination, serviceLayout(label));
        if (stop == null) return false;
        long expires = label.equals(MEDICAL) ? p.level().getGameTime() + 2400 : Long.MAX_VALUE;
        p.setAttached(TAXI,new Taxi(UUID.randomUUID(),stop.position(),destination,label,0,expires,false));
        Phones.feedback(p,Component.literal(label+" · punto di incontro "+stop.position().toShortString()));
        return true;
    }

    static BlockPos clinicEntrance() { return CityProfessions.Category.HEALTH.site().offset(8, 0, 15); }

    private static VehicleCabin.Layout serviceLayout(String label) {
        return label.equals(MEDICAL) ? VehicleCabin.AMBULANCE : VehicleCabin.layout(0);
    }

    private static BlockPos destination(Taxi ride) {
        return ride.label().equals(MEDICAL) && ride.goal().equals(CityServices.place("doctor")) ? clinicEntrance() : ride.goal();
    }

    static boolean dial(ServerPlayer p, String input) {
        String raw = input.replaceAll("[\\s().-]", "");
        String number = PhoneNumbers.normalize(input);
        if (raw.equals("118") || raw.equals("+39118")) {
            if (eligible(p) && !serviceRide(p, MEDICAL, clinicEntrance()))
                Phones.feedback(p,Component.literal("Mezzo non disponibile. Raggiungi una strada libera e verifica le prenotazioni."));
            return true;
        }
        if (raw.equals("112") || raw.equals("+39112") || raw.equals("0039112")) { police(p); return true; }
        if (number.equals(PhoneNumbers.normalize(PIZZA_NUMBER))) { orderPizza(p); return true; }
        if (number.equals(PhoneNumbers.normalize(MECHANIC_NUMBER))) {
            if (eligible(p)) RoadsideMechanic.request(p);
            return true;
        }
        if (number.equals(PhoneNumbers.normalize(TAXI_NUMBER))) { Phones.feedback(p,t("phone.service.taxi_choose")); return true; }
        return false;
    }
    private static boolean eligible(ServerPlayer p) {
        if (!Phones.available(p)) { Phones.feedback(p,t("phone.unavailable")); return false; }
        if (!CityCompanion.inCity(p) || Carabinieri.isJailed(p) || Carabinieri.restrained(p)) { Phones.feedback(p,t("phone.service.city_only")); return false; }
        return true;
    }
    static boolean orderPizza(ServerPlayer p) {
        if (!eligible(p)) return false;
        var old = p.getAttached(PIZZA);
        if (old != null) { Phones.feedback(p,t("phone.service.pizza_pending",Math.max(0,(old.due()-p.level().getOverworldClockTime())*60/1000))); return false; }
        p.setAttached(PIZZA,new Pizza(UUID.randomUUID(),p.level().getOverworldClockTime()+PIZZA_DELAY));
        Phones.feedback(p,t("phone.service.pizza_ordered",PIZZA_PRICE)); return true;
    }
    static boolean police(ServerPlayer p) {
        if (!eligible(p)) return false;
        long now=p.level().getGameTime();
        if (now<p.getAttachedOrElse(POLICE_UNTIL,0L)) { Phones.feedback(p,t("phone.service.police_pending")); return false; }
        BlockPos at=spawnNear(p,14,32);
        if(at==null){Phones.feedback(p,t("phone.service.no_access"));return false;}
        var officer=NapoliResident.spawn(p.level(),NapoliResident.Role.CARABINIERE,at,0);
        officer.addTag(RESPONDER);officer.addTag(OWNER+p.getUUID());officer.setAttached(OFFICER_UNTIL,now+1200);
        CityPublicOrder.forwardReport(p);
        p.setAttached(POLICE_UNTIL,now+1200);Phones.feedback(p,t("phone.service.police_sent"));return true;
    }
    static int taxiFare(BlockPos from,BlockPos to){return Math.clamp(5+(int)Math.ceil(Math.sqrt(from.distSqr(to))/80),6,100);}
    static boolean bookTaxi(ServerPlayer p,String destination){
        if(!eligible(p))return false;
        if(p.hasAttached(TAXI)){Phones.feedback(p,t("phone.service.taxi_pending"));return false;}
        var place=CityCompanion.destinations(p).stream().filter(d->d.id().equals(destination)&&!d.id().startsWith("banchina/")&&d.position().getY()>=60).findFirst().orElse(null);
        if(place==null){Phones.feedback(p,t("phone.service.taxi_choose"));return false;}
        if(place.position().distToCenterSqr(p.position())<12*12){Phones.feedback(p,t("phone.service.taxi_near"));return false;}
        var stop=roadStop(p,place.position(),VehicleCabin.layout(0));
        if(stop==null){Phones.feedback(p,t("phone.service.no_access"));return false;}
        BlockPos pickup=stop.position();
        int fare=taxiFare(pickup,place.position());
        if(NapoliStreet.cash(p)<fare){Phones.feedback(p,t("phone.service.need_money",fare));return false;}
        p.setAttached(TAXI,new Taxi(UUID.randomUUID(),pickup,place.position(),place.name().getString(),fare,p.level().getGameTime()+2400,false));
        Phones.feedback(p,t("phone.service.taxi_booked",place.name(),fare,pickup.toShortString()));return true;
    }
    static void cancel(ServerPlayer p,String service){
        if(service.equals("mechanic")){RoadsideMechanic.cancel(p,"cancelled");return;}
        if(service.equals("pizza")){p.removeAttached(PIZZA);Phones.feedback(p,t("phone.service.cancelled"));}
        if(service.equals("taxi")){
            var ride=p.getAttached(TAXI);if(ride==null||ride.label().equals(ESCORT))return;
            if(p.getVehicle() instanceof CityVehicle v&&ride.id().equals(v.taxiId()))p.stopRiding();
            p.removeAttached(TAXI);Phones.feedback(p,t("phone.service.cancelled"));
        }
    }
    private static UUID owner(NapoliResident npc){
        for(String tag:npc.entityTags())if(tag.startsWith(OWNER))try{return UUID.fromString(tag.substring(OWNER.length()));}catch(IllegalArgumentException ignored){}
        return null;
    }
    static boolean temporary(NapoliResident npc){return npc.entityTags().contains(COURIER)||npc.entityTags().contains(RESPONDER)||npc.entityTags().contains(SERVICE_DRIVER)||PrisonEscort.officer(npc)||PrisonSecurity.sentinel(npc);}
    static boolean tickActor(NapoliResident npc,ServerLevel city){
        if(!temporary(npc))return false;
        if (PrisonSecurity.sentinel(npc) || PrisonEscort.tickOfficer(npc, city)) return true;
        if (npc.entityTags().contains(SERVICE_DRIVER)) {
            if (!(npc.getVehicle() instanceof CityVehicle vehicle) || vehicle.serviceKind() == 0) npc.discard();
            return true;
        }
        UUID owner=owner(npc);var p=owner==null?null:city.getServer().getPlayerList().getPlayer(owner);
        if(p==null||p.level()!=city||!p.isAlive()){npc.discard();return true;}
        if(npc.entityTags().contains(RESPONDER)){
            if(city.getGameTime()>=npc.getAttachedOrElse(OFFICER_UNTIL,0L)){npc.discard();return true;}
            if(Carabinieri.chasing(city,npc))return false;
            if(CityPublicOrder.tickEntity(npc,city))return true;
            if(npc.distanceToSqr(p)>16)CityDomestic.move(npc,CityRoutines.localGoal(city,npc,p.blockPosition()));
            else {npc.getNavigation().stop();npc.getLookControl().setLookAt(p,30,30);}
            return true;
        }
        var order=p.getAttached(PIZZA);
        if(order==null||!order.id().equals(npc.getUUID())){npc.discard();return true;}
        if(npc.distanceToSqr(p)>9)CityDomestic.move(npc,CityRoutines.localGoal(city,npc,p.blockPosition()));
        else{
            npc.getNavigation().stop();npc.getLookControl().setLookAt(p,30,30);
            if(city.getOverworldClockTime()>=order.due()&&!npc.getAttachedOrElse(ASKED,false)){
                npc.setAttached(ASKED,true);NpcSpeech.say(p,npc,t("phone.service.pizza_pay",PIZZA_PRICE));Phones.feedback(p,t("phone.service.pizza_arrived",PIZZA_PRICE));
            }
        }
        return true;
    }
    static boolean interact(NapoliResident npc,Player player){
        if(!npc.entityTags().contains(COURIER))return false;
        if(player instanceof ServerPlayer p)payPizza(p,npc);
        return true;
    }
    static boolean payPizza(ServerPlayer p,NapoliResident npc){
        var order=p.getAttached(PIZZA);
        if(order==null||!p.getUUID().equals(owner(npc))||!order.id().equals(npc.getUUID())||p.level()!=npc.level()
                ||!p.isAlive()||p.isSpectator()||p.distanceToSqr(npc)>16||p.level().getOverworldClockTime()<order.due()||!npc.hasLineOfSight(p))return false;
        if(NapoliStreet.cash(p)<PIZZA_PRICE){Phones.feedback(p,t("phone.service.need_money",PIZZA_PRICE));return false;}
        var inventory=new ArrayList<ItemStack>();for(int i=0;i<36;i++)inventory.add(p.getInventory().getItem(i).copy());
        if(!PlayerInventoryPlan.add(inventory,new ItemStack(Napuli.PIZZA))){Phones.feedback(p,t("phone.service.inventory_full"));return false;}
        p.removeAttached(PIZZA);NapoliStreet.credit(p,-PIZZA_PRICE,"shop","pizza_delivery");WorkEconomy.revenue(p.level(),PIZZA_PRICE);
        for(int i=0;i<36;i++)p.getInventory().setItem(i,inventory.get(i));p.getInventory().setChanged();p.inventoryMenu.broadcastChanges();
        npc.discard();Phones.feedback(p,t("phone.service.pizza_delivered",PIZZA_PRICE));return true;
    }
    private static BlockPos spawnNear(ServerPlayer p,int min,int max){
        var city=p.level();
        var target=p.blockPosition();
        double back=Math.atan2(-p.getLookAngle().z,-p.getLookAngle().x);
        for(int distance=min;distance<=max;distance+=4)for(int turn:new int[]{0,1,-1,2,-2,3,-3,4}){
            double angle=back+turn*Math.PI/4;
            int x=target.getX()+(int)Math.round(Math.cos(angle)*distance);
            int z=target.getZ()+(int)Math.round(Math.sin(angle)*distance);
            int y=CityStreets.walkingHeight(x,z)+1;
            for(int dy:new int[]{0,1,-1,2,-2}){
                var at=new BlockPos(x,y+dy,z);
                if(!PlayerNavigator.free(city,at)||!ResidentArrival.unobserved(city,at))continue;
                if(PlayerNavigator.search(city,at,target,1800).reached())return at;
            }
        }
        return null;
    }
    static BlockPos streetStop(ServerLevel city, BlockPos center) {
        BlockPos best = null;
        double distance = Double.MAX_VALUE;
        for (var at : BlockPos.betweenClosed(center.offset(-10,-2,-10),center.offset(10,2,10))) {
            double score = at.distSqr(center);
            if (score < 9 || score >= distance || !city.hasChunkAt(at) || !city.canSeeSky(at)
                    || !NapoliResidentHomes.walkable(city, at) || CityProperty.home(city, at) || CityLivingHomes.at(at) != null) continue;
            if (!city.noCollision(new AABB(at.getX()-.3, at.getY(), at.getZ()-.3, at.getX()+1.3, at.getY()+1.8, at.getZ()+1.3))) continue;
            best = at.immutable();
            distance = score;
        }
        return best;
    }

    private static RoadStop roadStop(ServerPlayer p, BlockPos goal, VehicleCabin.Layout layout) {
        var city = p.level();
        var center = p.blockPosition();
        RoadStop best = null;
        double distance = Double.MAX_VALUE;
        for (var at : BlockPos.betweenClosed(center.offset(-10,-2,-10),center.offset(10,2,10))) {
            double score = at.distSqr(center);
            if (score < 9 || score >= distance) continue;
            var stop = availableStop(city, at, goal, layout);
            if (stop == null) continue;
            best = stop;
            distance = score;
        }
        return best;
    }

    private static RoadStop availableStop(ServerLevel city, BlockPos at, BlockPos goal, VehicleCabin.Layout layout) {
        var facing = RoadDriving.departure(city, at, goal, layout);
        if (facing == null) return null;
        var volume = CityVehicle.roadBox(Vec3.atBottomCenterOf(at), facing.toYRot(), layout).inflate(.12, 0, .12);
        if (!city.getEntitiesOfClass(Entity.class, volume, RoadTraffic::obstacle).isEmpty()) return null;
        return new RoadStop(at.immutable(), facing);
    }

    private static RoadStop dispatchStop(ServerLevel city, BlockPos pickup, VehicleCabin.Layout layout) {
        var candidates = new ArrayList<BlockPos>();
        for (int dx = -40; dx <= 40; dx += 2) for (int dz = -40; dz <= 40; dz += 2) {
            if (dx * dx + dz * dz < 18 * 18 || dx * dx + dz * dz > 48 * 48) continue;
            var at = new BlockPos(pickup.getX() + dx, CityStreets.walkingHeight(pickup.getX() + dx, pickup.getZ() + dz) + 1,
                    pickup.getZ() + dz);
            if (city.hasChunkAt(at) && RoadDriving.paved(city, at) && ResidentArrival.unobserved(city, at)) candidates.add(at);
        }
        candidates.sort(java.util.Comparator.comparingDouble(pickup::distSqr));
        for (var at : candidates) {
            var stop = availableStop(city, at, pickup, layout);
            if (stop != null) return stop;
        }
        return null;
    }
    static boolean boardTaxi(ServerPlayer p,CityVehicle vehicle){
        var ride=p.getAttached(TAXI);
        if(ride==null||!ride.id().equals(vehicle.taxiId())||p.level()!=vehicle.level()||!p.isAlive()||p.isSpectator()
                ||Carabinieri.isJailed(p)||p.distanceToSqr(vehicle)>36||p.isPassenger())return false;
        if(!ride.paid()&&NapoliStreet.cash(p)<ride.fare()){Phones.feedback(p,t("phone.service.need_money",ride.fare()));return false;}
        if(!p.startRiding(vehicle))return false;
        if(!ride.paid() && ride.fare()>0){NapoliStreet.credit(p,-ride.fare(),"transport","taxi");WorkEconomy.revenue(p.level(),ride.fare());}
        p.setAttached(TAXI,new Taxi(ride.id(),ride.pickup(),ride.goal(),ride.label(),ride.fare(),Long.MAX_VALUE,true));
        Phones.feedback(p,t("phone.service.taxi_boarded",ride.label()));return true;
    }
    private static void removeVehicle(CityVehicle vehicle) {
        for (var passenger : List.copyOf(vehicle.getPassengers()))
            if (passenger.entityTags().contains(SERVICE_DRIVER)) passenger.discard();
        vehicle.ejectPassengers();
        vehicle.discard();
    }

    static void endEscort(ServerPlayer p) {
        var ride = p.getAttached(TAXI);
        if (ride == null || !ride.label().equals(ESCORT)) return;
        p.removeAttached(TAXI);
        if (p.level().getEntity(ride.id()) instanceof CityVehicle vehicle && p.getUUID().equals(vehicle.taxiOwner()))
            removeVehicle(vehicle);
    }

    static NapoliResident dismountEscort(ServerPlayer p) {
        NapoliResident officer = null;
        var ride = p.getAttached(TAXI);
        if (ride != null && ride.label().equals(ESCORT)
                && p.level().getEntity(ride.id()) instanceof CityVehicle vehicle && p.getUUID().equals(vehicle.taxiOwner())) {
            for (var passenger : vehicle.getPassengers()) {
                if (passenger instanceof NapoliResident npc && npc.isAlive() && npc.entityTags().contains(SERVICE_DRIVER)) {
                    officer = npc;
                    npc.stopRiding();
                    npc.removeTag(SERVICE_DRIVER);
                    break;
                }
            }
        }
        endEscort(p);
        return officer;
    }

    static boolean tickTaxi(CityVehicle vehicle,ServerLevel city){
        if(vehicle.taxiId()==null)return false;
        var p=city.getServer().getPlayerList().getPlayer(vehicle.taxiOwner());var ride=p==null?null:p.getAttached(TAXI);
        if(ride==null||!ride.id().equals(vehicle.taxiId())||p.level()!=city||!p.isAlive()){
            removeVehicle(vehicle);return true;
        }
        boolean escort = ride.label().equals(ESCORT);
        if (escort && !Carabinieri.restrained(p)) { endEscort(p); return true; }
        if(p.getVehicle()!=vehicle){
            double speed = (vehicle.serviceKind() == 0 ? .35 : .42) * vehicle.mechanics().speedFactor();
            if(RoadDriving.advance(vehicle, city, ride.pickup(), speed, 3.5) == RoadDriving.Result.ARRIVED
                    && !vehicle.getAttachedOrElse(AT_PICKUP, false)){
                vehicle.setAttached(AT_PICKUP, true);
                if (ride.label().equals(MEDICAL)) Phones.feedback(p,t("phone.service.ambulance_waiting"));
                else if (escort) Phones.feedback(p,Component.literal(ride.label()+" arrivata"));
                else Phones.feedback(p,t("phone.service.taxi_waiting",ride.fare()));
            }
            return true;
        }
        double speed = (vehicle.serviceKind() == 0 ? .35 : .42) * vehicle.mechanics().speedFactor();
        var goal = destination(ride);
        double tolerance = vehicle.ambulance() && RoadDriving.paved(city, goal) ? 3.5 : 9.5;
        if(RoadDriving.advance(vehicle, city, goal, speed, tolerance) == RoadDriving.Result.ARRIVED){
            if (escort) { Carabinieri.arriveAtPrison(city, p); return true; }
            finishTrip(p, ride, vehicle, true);
            return true;
        }
        if (!escort && RoadDriving.stoppedFor(vehicle, city.getGameTime(), vehicle.ambulance() ? 480 : 320)) {
            finishTrip(p, ride, vehicle, false);
        }
        return true;
    }

    private static void finishTrip(ServerPlayer p, Taxi ride, CityVehicle vehicle, boolean arrived) {
        p.removeAttached(TAXI);
        removeVehicle(vehicle);
        if (ride.label().equals(MEDICAL)) {
            p.heal(8);
            p.removeEffect(net.minecraft.world.effect.MobEffects.NAUSEA);
            VicoliMarket.treat(p);
            Phones.feedback(p, t(arrived ? "phone.service.ambulance_arrived" : "phone.service.ambulance_treated_here"));
        } else {
            Phones.feedback(p, arrived ? t("phone.service.taxi_arrived", ride.label()) : t("phone.service.road_blocked"));
        }
    }
    static void tick(ServerPlayer p){
        if(!CityCompanion.inCity(p)||!p.isAlive()||p.isSpectator()||Carabinieri.isJailed(p))return;
        RoadsideMechanic.dispatch(p);
        var city=p.level();long now=city.getGameTime();if(now<p.getAttachedOrElse(NEXT_SPAWN,0L))return;
        var order=p.getAttached(PIZZA);
        if(order!=null&&city.getOverworldClockTime()>=order.due()-100&&city.getEntity(order.id())==null){
            var at=spawnNear(p,14,32);p.setAttached(NEXT_SPAWN,now+40);
            if(at!=null){var npc=NapoliResident.create(city,NapoliResident.Role.SHIFT_WORKER,at,0);npc.setUUID(order.id());
                npc.addTag(COURIER);npc.addTag(OWNER+p.getUUID());npc.setCustomName(t("phone.service.courier"));npc.setCustomNameVisible(true);
                npc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,new ItemStack(Napuli.PIZZA));npc.setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND,0);city.addFreshEntity(npc);}
        }
        spawnRide(p);
    }

    static void spawnRide(ServerPlayer p) {
        var city = p.level();
        long now = city.getGameTime();
        var ride=p.getAttached(TAXI);if(ride==null)return;
        if(now>=ride.expires()){cancel(p,"taxi");return;}
        if(city.getEntity(ride.id())!=null)return;
        BlockPos goal = destination(ride);
        var layout = serviceLayout(ride.label());
        var stop = ride.paid() ? null : availableStop(city, ride.pickup(), goal, layout);
        if (stop == null) stop = roadStop(p, goal, layout);
        if (stop == null || stop.position().distToCenterSqr(p.position()) > 96 * 96) return;
        var pickup = stop.position();
        var from = dispatchStop(city, pickup, layout);
        p.setAttached(NEXT_SPAWN, now+40);
        if (from == null) return;
        BlockPos at = from.position();
        var vehicle=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);if(vehicle==null)return;
        boolean special = ride.label().equals(MEDICAL) || ride.label().equals(ESCORT);
        if (special) vehicle.serviceKind(ride.label().equals(MEDICAL)?1:2);
        vehicle.setUUID(ride.id());vehicle.configureTaxi(ride.id(),p.getUUID());vehicle.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5,from.facing().toYRot(),0);
        if(!city.noCollision(vehicle))return;
        vehicle.setCustomName(special ? Component.literal(ride.label()) : t("phone.service.taxi_name",p.getName()));vehicle.setCustomNameVisible(!vehicle.ambulance());if (!city.addFreshEntity(vehicle)) return;
        if (special) {
            var role=ride.label().equals(ESCORT)?NapoliResident.Role.CARABINIERE:NapoliResident.Role.SHIFT_WORKER;
            var driver=NapoliResident.create(city,role,at,0);
            driver.addTag(SERVICE_DRIVER);
            driver.setNoAi(true);
            driver.setCustomName(Component.literal(ride.label().equals(ESCORT)?"Agente di scorta":"Soccorritore 118"));
            if (city.addFreshEntity(driver) && !driver.startRiding(vehicle)) driver.discard();
        }
        if (!pickup.equals(ride.pickup())) {
            p.setAttached(TAXI, new Taxi(ride.id(), pickup, goal, ride.label(), ride.fare(), ride.expires(), ride.paid()));
            Phones.feedback(p,t("phone.service.pickup_moved", pickup.toShortString()));
        }
    }
    static void register(){
        RoadsideMechanic.register();
        ServerTickEvents.END_SERVER_TICK.register(server->{if(server.getTickCount()%10==0)for(var p:server.getPlayerList().getPlayers())tick(p);});
        ServerEntityEvents.ENTITY_LOAD.register((entity,city)->{
            if(entity instanceof NapoliResident npc){
                var speed=npc.getAttribute(Attributes.MOVEMENT_SPEED);
                if(speed!=null&&(Math.abs(speed.getBaseValue()-.23)<.0001||Math.abs(speed.getBaseValue()-.27)<.0001))
                    speed.setBaseValue(npc.role()==NapoliResident.Role.CARABINIERE?.32:.29);
            }
        });
    }
    private PhoneServices(){}
}
