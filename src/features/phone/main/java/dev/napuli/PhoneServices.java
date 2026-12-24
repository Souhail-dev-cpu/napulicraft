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
    public static final int PIZZA_PRICE = NapoliStreet.PIZZA_PRICE + 4;
    static final int PIZZA_DELAY = 334; // 20 clock minutes at 1,000 ticks/hour.
    static final String COURIER = "napuli_pizza_delivery", RESPONDER = "napuli_phone_police";
    static final String OWNER = "napuli_service_owner:";
    record Pizza(UUID id, long due, BlockPos pizzeria) {
        Pizza(UUID id, long due) { this(id, due, BlockPos.ZERO); }
        static final Codec<Pizza> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Pizza::id), Codec.LONG.fieldOf("due").forGetter(Pizza::due),
                BlockPos.CODEC.optionalFieldOf("pizzeria", BlockPos.ZERO).forGetter(Pizza::pizzeria)).apply(i, Pizza::new));
    }
    record Taxi(UUID id, BlockPos pickup, BlockPos goal, String label, int fare, long expires, boolean paid, long readyAt) {
        Taxi(UUID id, BlockPos pickup, BlockPos goal, String label, int fare, long expires, boolean paid) {
            this(id, pickup, goal, label, fare, expires, paid, 0);
        }
        static final Codec<Taxi> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Taxi::id), BlockPos.CODEC.fieldOf("pickup").forGetter(Taxi::pickup),
                BlockPos.CODEC.fieldOf("goal").forGetter(Taxi::goal), Codec.STRING.fieldOf("label").forGetter(Taxi::label),
                Codec.INT.fieldOf("fare").forGetter(Taxi::fare), Codec.LONG.fieldOf("expires").forGetter(Taxi::expires),
                Codec.BOOL.fieldOf("paid").forGetter(Taxi::paid),
                Codec.LONG.optionalFieldOf("ready", 0L).forGetter(Taxi::readyAt)).apply(i, Taxi::new));
    }
    static final AttachmentType<Pizza> PIZZA = AttachmentRegistry.<Pizza>builder().persistent(Pizza.CODEC).copyOnDeath().buildAndRegister(Napuli.id("phone_pizza_order"));
    static final AttachmentType<Taxi> TAXI = AttachmentRegistry.<Taxi>builder().persistent(Taxi.CODEC).copyOnDeath().buildAndRegister(Napuli.id("phone_taxi_booking"));
    private static final AttachmentType<Long> POLICE_UNTIL = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).copyOnDeath().buildAndRegister(Napuli.id("phone_police_cooldown"));
    private static final AttachmentType<Long> NEXT_SPAWN = AttachmentRegistry.create(Napuli.id("phone_service_spawn_retry"));
    private static final AttachmentType<Long> OFFICER_UNTIL = AttachmentRegistry.create(Napuli.id("phone_officer_until"));
    private static final AttachmentType<Boolean> AT_PICKUP = AttachmentRegistry.create(Napuli.id("phone_vehicle_at_pickup"));

    static final String MEDICAL = "Ambulanza 118", ESCORT = "Pattuglia di custodia";
    private static final String TAXI_TRACKER = "servizio/taxi";
    private static final int REENTRY_TICKS=1800, BOOKING_TICKS=3600, NEARBY_PICKUP=56;
    record RoadStop(BlockPos position, Direction facing) {}

    static boolean serviceRide(ServerPlayer p, String label, BlockPos destination) {
        boolean rescue=PoliceRescue.active(p);
        if (p.hasAttached(TAXI) || (rescue ? !label.equals(MEDICAL) || PoliceRescue.inHospital(p)
                : Carabinieri.restrained(p)!=label.equals(ESCORT))) return false;
        if (label.equals(ESCORT)) {
            var car = PoliceVehicles.claimEscort(p);
            var pickup = roadStop(p,destination,serviceLayout(label));
            if (car==null && pickup==null) return false;
            var at = pickup==null ? car.blockPosition() : pickup.position();
            p.setAttached(TAXI,new Taxi(car==null ? UUID.randomUUID() : car.getUUID(),at,destination,label,0,Long.MAX_VALUE,false));
            p.removeAttached(NEXT_SPAWN);
            return true;
        }
        var stop = roadStop(p, destination, serviceLayout(label));
        if (stop == null) return false;
        long now = p.level().getGameTime();
        long expires = label.equals(MEDICAL) && !rescue ? now + BOOKING_TICKS : Long.MAX_VALUE;
        long ready = rescue || label.equals(MEDICAL) && PoliceResponse.critical(p) ? now + 40
                : label.equals(MEDICAL) ? now + RoadDriving.AMBULANCE_DISPATCH_TICKS : now;
        p.setAttached(TAXI,new Taxi(UUID.randomUUID(),stop.position(),destination,label,0,expires,false,ready));
        p.removeAttached(NEXT_SPAWN);
        if (!rescue) Phones.feedback(p,Component.literal(label+" · punto di incontro "+stop.position().toShortString()));
        return true;
    }

    static BlockPos clinicEntrance() { return CityProfessions.Category.HEALTH.street(); }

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
        p.setAttached(PIZZA,new Pizza(UUID.randomUUID(),p.level().getOverworldClockTime()+PIZZA_DELAY, PizzaDelivery.nearest(p)));
        Phones.feedback(p,t("phone.service.pizza_ordered",PIZZA_PRICE)); return true;
    }
    static boolean police(ServerPlayer p) {
        if (!eligible(p)) return false;
        long now=p.level().getGameTime();
        if (now<p.getAttachedOrElse(POLICE_UNTIL,0L)) { Phones.feedback(p,t("phone.service.police_pending")); return false; }
        CityPublicOrder.forwardReport(p);
        BlockPos at=spawnNear(p,14,32);
        if(at==null){Phones.feedback(p,t("phone.service.no_access"));return false;}
        var officer=NapoliResident.spawn(p.level(),NapoliResident.Role.CARABINIERE,at,0);
        officer.addTag(RESPONDER);officer.addTag(OWNER+p.getUUID());officer.setAttached(OFFICER_UNTIL,now+1200);
        p.setAttached(POLICE_UNTIL,now+1200);Phones.feedback(p,t("phone.service.police_sent"));return true;
    }
    static int taxiFare(BlockPos from,BlockPos to){return Math.clamp(4+(int)Math.ceil(Math.sqrt(from.distSqr(to))/140),6,60);}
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
        long now = p.level().getGameTime();
        p.setAttached(TAXI, new Taxi(UUID.randomUUID(), pickup, place.position(), place.name().getString(),
                fare, now + BOOKING_TICKS, false, now + RoadDriving.TAXI_DISPATCH_TICKS));
        p.removeAttached(NEXT_SPAWN);
        Phones.feedback(p,t("phone.service.taxi_booked",place.name(),fare,pickup.toShortString()));return true;
    }

    static List<PhonePacket.Service> active(ServerPlayer player){
        var city=player.level();
        long now=city.getGameTime();
        var active=new ArrayList<PhonePacket.Service>(4);
        var order=player.getAttached(PIZZA);
        if(order!=null){
            var courier=city.getEntity(order.id());
            long remaining=order.due()-city.getOverworldClockTime();
            boolean ready=courier instanceof NapoliResident resident&&PizzaDelivery.ready(resident)&&remaining<=0;
            var summary=ready?t("phone.service.status_pizza_ready",PIZZA_PRICE)
                    :remaining>0?t("phone.service.status_pizza_eta",(Math.min(remaining,PIZZA_DELAY)*60+999)/1000,PIZZA_PRICE)
                    :t("phone.service.status_pizza_driving",PIZZA_PRICE);
            active.add(new PhonePacket.Service("pizza",t("phone.service.pizza_title"),summary,null,true));
        }
        var ride=player.getAttached(TAXI);
        if(ride!=null&&!ride.label().equals(ESCORT)&&!PoliceRescue.active(player)&&now<ride.expires()){
            var vehicle=city.getEntity(ride.id());
            boolean boarded=vehicle!=null&&player.getVehicle()==vehicle;
            boolean atPickup=waitingAtPickup(vehicle);
            var title=ride.label().equals(MEDICAL)?t("phone.service.ambulance_button"):t("phone.service.status_taxi",ride.label());
            Component summary;
            if(boarded)summary=t("phone.service.status_travelling");
            else if(vehicle instanceof CityVehicle car && car.ambulance() && PatrolPickup.collecting(car))
                summary=t("phone.service.ambulance_attending");
            else if(atPickup)summary=t("phone.service.status_waiting");
            else if(now<ride.readyAt())summary=t("phone.service.status_dispatch");
            else summary=t("phone.service.status_approaching");
            if(ride.fare()>0&&!ride.paid())summary=t("phone.service.status_fare",summary,ride.fare());
            active.add(new PhonePacket.Service("taxi",title,summary,boarded?null:ride.pickup(),true));
        }
        var tow=RoadsideMechanic.phoneStatus(player);
        if(tow!=null)active.add(tow);
        if(now<player.getAttachedOrElse(POLICE_UNTIL,0L))
            active.add(new PhonePacket.Service("police",t("phone.service.police_button"),
                    t("phone.service.status_police"),null,false));
        return List.copyOf(active);
    }

    static boolean waitingAtPickup(Entity vehicle){return vehicle!=null&&vehicle.getAttachedOrElse(AT_PICKUP,false);}

    static void pinPickup(ServerPlayer player,String service){
        if(!CityCompanion.inCity(player)){
            Phones.feedback(player,t("phone.service.city_only"));
            return;
        }
        for(var request:active(player)){
            if(!request.id().equals(service)||request.pickup()==null)continue;
            CityCompanion.pin(player,new CityCompanion.Goal("servizio/"+request.id(),request.pickup(),request.title()));
            Phones.feedback(player,t("phone.route_started"));
            return;
        }
        Phones.feedback(player,t("phone.service.status_no_pickup"));
    }

    static void cancel(ServerPlayer p,String service){
        if(service.equals("mechanic")){RoadsideMechanic.cancel(p,"cancelled");return;}
        if(service.equals("pizza")){p.removeAttached(PIZZA);Phones.feedback(p,t("phone.service.cancelled"));}
        if(service.equals("taxi")){
            var ride=p.getAttached(TAXI);if(ride==null||ride.label().equals(ESCORT)||PoliceRescue.active(p))return;
            if(p.getVehicle() instanceof CityVehicle v&&ride.id().equals(v.taxiId()))p.stopRiding();
            if (ride.label().equals(MEDICAL) && p.level().getEntity(ride.id()) instanceof CityVehicle car
                    && p.getUUID().equals(car.taxiOwner())) ServiceReturn.start(car);
            p.removeAttached(TAXI);clearPickupRoute(p);Phones.feedback(p,t("phone.service.cancelled"));
        }
    }
    private static UUID owner(NapoliResident npc){
        for(String tag:npc.entityTags())if(tag.startsWith(OWNER))try{return UUID.fromString(tag.substring(OWNER.length()));}catch(IllegalArgumentException ignored){}
        return null;
    }
    static boolean temporary(NapoliResident npc){return npc.entityTags().contains(COURIER)||npc.entityTags().contains(RESPONDER)||CityVehicle.serviceDriver(npc)||AmbulanceCrew.medic(npc)||PrisonEscort.officer(npc)||PrisonSecurity.sentinel(npc);}
    static boolean tickActor(NapoliResident npc,ServerLevel city){
        if(!temporary(npc))return false;
        if (npc.entityTags().contains(COURIER)) {
            PizzaDelivery.tickCourier(npc, city);
            return true;
        }
        if (PrisonSecurity.sentinel(npc) || PrisonEscort.tickOfficer(npc, city)) return true;
        UUID owner=owner(npc);var p=owner==null?null:city.getServer().getPlayerList().getPlayer(owner);
        if(p==null||p.level()!=city||!p.isAlive()){npc.discard();return true;}
        if(npc.entityTags().contains(RESPONDER)){
            if(city.getGameTime()>=npc.getAttachedOrElse(OFFICER_UNTIL,0L)){npc.discard();return true;}
            if(CityPublicOrder.tickEntity(npc,city))return true;
            if(Carabinieri.chasing(city,npc))return false;
            if(npc.distanceToSqr(p)>16)CityDomestic.move(npc,CityRoutines.localGoal(city,npc,p.blockPosition()));
            else {npc.getNavigation().stop();npc.getLookControl().setLookAt(p,30,30);}
            return true;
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
                ||!p.isAlive()||p.isSpectator()||p.distanceToSqr(npc)>16||p.level().getOverworldClockTime()<order.due()
                ||!npc.hasLineOfSight(p)||!PizzaDelivery.ready(npc))return false;
        if(NapoliStreet.cash(p)<PIZZA_PRICE){Phones.feedback(p,t("phone.service.need_money",PIZZA_PRICE));return false;}
        var inventory=new ArrayList<ItemStack>();for(int i=0;i<36;i++)inventory.add(p.getInventory().getItem(i).copy());
        if(!PlayerInventoryPlan.add(inventory,new ItemStack(Napuli.PIZZA))){Phones.feedback(p,t("phone.service.inventory_full"));return false;}
        p.removeAttached(PIZZA);NapoliStreet.credit(p,-PIZZA_PRICE,"shop","pizza_delivery");WorkEconomy.revenue(p.level(),PIZZA_PRICE);
        for(int i=0;i<36;i++)p.getInventory().setItem(i,inventory.get(i));p.getInventory().setChanged();p.inventoryMenu.broadcastChanges();
        PizzaDelivery.delivered(npc);
        Phones.feedback(p,t("phone.service.pizza_delivered",PIZZA_PRICE));return true;
    }
    private static BlockPos spawnNear(ServerPlayer p,int min,int max){
        var city=p.level();
        var target=p.blockPosition();
        double back=Math.atan2(-p.getLookAngle().z,-p.getLookAngle().x);
        var options=new LinkedHashSet<BlockPos>();
        for(int distance=min;distance<=max;distance+=4)for(int turn:new int[]{0,1,-1,2,-2,3,-3,4}){
            double angle=back+turn*Math.PI/4;
            int x=target.getX()+(int)Math.round(Math.cos(angle)*distance);
            int z=target.getZ()+(int)Math.round(Math.sin(angle)*distance);
            int y=CityStreets.walkingHeight(x,z)+1;
            for(int dy:new int[]{0,1,-1,2,-2}){
                var at=new BlockPos(x,y+dy,z);
                if(PlayerNavigator.free(city,at)&&ResidentArrival.unobserved(city,at))options.add(at);
            }
        }
        return PlayerNavigator.reachable(city,target,options,3072);
    }
    static BlockPos streetStop(ServerLevel city, BlockPos center) {
        BlockPos best = null;
        double distance = Double.MAX_VALUE;
        for (var at : BlockPos.betweenClosed(center.offset(-10,-2,-10),center.offset(10,2,10))) {
            double score = at.distSqr(center);
            if (score < 9 || score >= distance || !city.hasChunkAt(at) || !city.canSeeSky(at)
                    || !NapoliResidentHomes.walkable(city, at) || CityProperty.home(city, at) || CityLivingHomes.at(at) != null) continue;
            if (!RealSlope.room(city, null, new AABB(at.getX()-.3, at.getY(), at.getZ()-.3, at.getX()+1.3, at.getY()+1.8, at.getZ()+1.3))) continue;
            best = at.immutable();
            distance = score;
        }
        return best;
    }

    private static RoadStop roadStop(ServerPlayer p, BlockPos goal, VehicleCabin.Layout layout) {
        return roadStop(p.level(), p.blockPosition(), goal, layout);
    }

    static RoadStop roadStop(ServerLevel city, BlockPos center, BlockPos goal, VehicleCabin.Layout layout) {
        var stop = RoadDriving.findStop(city, center, goal, layout, 28, 3,
                (at, direction) -> vacant(city, at, direction, layout));
        return stop == null ? null : new RoadStop(stop.position(), stop.facing());
    }

    private static RoadStop availableStop(ServerLevel city, BlockPos at, BlockPos goal, VehicleCabin.Layout layout) {
        var facing = RoadDriving.departure(city, at, goal, layout,
                (position, direction) -> vacant(city, position, direction, layout));
        if (facing == null) return null;
        return new RoadStop(at.immutable(), facing);
    }

    private static boolean vacant(ServerLevel city, BlockPos at, Direction facing, VehicleCabin.Layout layout) {
        return vacant(city, at, facing, layout, null);
    }

    static boolean vacant(ServerLevel city, BlockPos at, Direction facing, VehicleCabin.Layout layout, CityVehicle self) {
        var volume = CityVehicle.roadBox(Vec3.atBottomCenterOf(at), facing.toYRot(), layout).inflate(.12, 0, .12);
        return city.getEntities(self, volume, RoadTraffic::obstacle).isEmpty();
    }

    static RoadStop dispatchStop(ServerLevel city, BlockPos pickup, VehicleCabin.Layout layout) {
        var candidates = new ArrayList<BlockPos>();
        for (int dx = -52; dx <= 52; dx += 2) for (int dz = -52; dz <= 52; dz += 2) {
            if (dx * dx + dz * dz < 24 * 24 || dx * dx + dz * dz > NEARBY_PICKUP * NEARBY_PICKUP) continue;
            var at = new BlockPos(pickup.getX() + dx, CityStreets.walkingHeight(pickup.getX() + dx, pickup.getZ() + dz) + 1,
                    pickup.getZ() + dz);
            if (city.areEntitiesActuallyLoadedAndTicking(net.minecraft.world.level.ChunkPos.containing(at)) && RoadDriving.paved(city, at) && ResidentArrival.unobserved(city, at)) candidates.add(at);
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
        if(ServiceReturn.active(vehicle)||ride==null||!ride.id().equals(vehicle.taxiId())||p.level()!=vehicle.level()||!p.isAlive()||p.isSpectator()
                ||Carabinieri.isJailed(p)||p.distanceToSqr(vehicle)>36||p.isPassenger())return false;
        boolean escort = ride.label().equals(ESCORT);
        if (escort && (!Carabinieri.restrained(p) || !PatrolPickup.canBoard(p,vehicle))) return false;
        boolean rescue=PoliceRescue.active(p);
        if (rescue && !PoliceRescue.canBoard(p,vehicle)) return false;
        if (vehicle.ambulance() && (PatrolPickup.collecting(vehicle) || !p.hasLineOfSight(vehicle))) return false;
        if(!ride.paid()&&NapoliStreet.cash(p)<ride.fare()){Phones.feedback(p,t("phone.service.need_money",ride.fare()));return false;}
        if (!ensureRideDriver(vehicle, p.level(), ride)) return false;
        if(!((escort || rescue) ? p.startRiding(vehicle,true,false) : p.startRiding(vehicle)))return false;
        if(!ride.paid() && ride.fare()>0){NapoliStreet.credit(p,-ride.fare(),"transport","taxi");WorkEconomy.revenue(p.level(),ride.fare());}
        p.setAttached(TAXI,new Taxi(ride.id(),ride.pickup(),ride.goal(),ride.label(),ride.fare(),Long.MAX_VALUE,true));
        vehicle.removeAttached(AT_PICKUP);
        clearPickupRoute(p);
        if (vehicle.ambulance()) p.sendSystemMessage(Component.translatable("napuli.cc.rescue.boarded"));
        else if (escort) p.sendSystemMessage(Component.translatable("napuli.cc.pickup.boarded"));
        else Phones.feedback(p,t("phone.service.taxi_boarded",ride.label()));
        return true;
    }

    static void endEscort(ServerPlayer p) {
        endService(p,ESCORT);
    }

    static void endService(ServerPlayer p,String label) {
        var ride = p.getAttached(TAXI);
        if (ride == null || !ride.label().equals(label)) return;
        p.removeAttached(TAXI);
        p.removeAttached(NEXT_SPAWN);
        if (p.level().getEntity(ride.id()) instanceof CityVehicle vehicle && p.getUUID().equals(vehicle.taxiOwner()))
            ServiceReturn.start(vehicle);
    }

    static NapoliResident dismountEscort(ServerPlayer p) {
        NapoliResident officer = null;
        var ride = p.getAttached(TAXI);
        if (ride != null && ride.label().equals(ESCORT)
                && p.level().getEntity(ride.id()) instanceof CityVehicle vehicle && p.getUUID().equals(vehicle.taxiOwner())) {
            officer = vehicle.serviceDriver();
            if (officer != null) {
                RoadDriving.stop(vehicle);
                if (!VehicleAccess.leaveTogether(vehicle,officer,p,ride.goal())) officer.stopRiding();
                officer.removeTag(CityVehicle.SERVICE_DRIVER);
                ServiceReturn.afterDuty(vehicle, officer);
            }
        }
        endEscort(p);
        return officer;
    }

    static boolean tickTaxi(CityVehicle vehicle,ServerLevel city){
        if (ServiceReturn.tick(vehicle, city)) return true;
        if(vehicle.taxiId()==null)return false;
        ServiceReturn.depart(vehicle);
        var p=city.getServer().getPlayerList().getPlayer(vehicle.taxiOwner());var ride=p==null?null:p.getAttached(TAXI);
        if(ride==null||!ride.id().equals(vehicle.taxiId())||p.level()!=city||!p.isAlive()){
            ServiceReturn.start(vehicle);return true;
        }
        boolean escort = ride.label().equals(ESCORT);
        if (escort && !Carabinieri.restrained(p)) { endEscort(p); return true; }
        if (escort && p.getVehicle()!=vehicle) {
            PatrolPickup.tick(city,vehicle,p,ride);
            return true;
        }
        if (!ensureRideDriver(vehicle, city, ride)) {
            RoadDriving.stop(vehicle);
            return true;
        }
        if (vehicle.ambulance()) {
            if (vehicle.mechanics().disabled()) {
                RoadDriving.stop(vehicle);
                if (!PoliceRescue.active(p)) {
                    if (p.getVehicle() == vehicle) finishTrip(p, ride, vehicle, false);
                    else {
                        ServiceReturn.start(vehicle);
                        p.setAttached(TAXI,new Taxi(UUID.randomUUID(),ride.pickup(),ride.goal(),ride.label(),
                                ride.fare(),ride.expires(),ride.paid(),ride.readyAt()));
                        p.removeAttached(NEXT_SPAWN);
                        Phones.feedback(p,Component.translatable("napuli.cc.rescue.retry"));
                    }
                }
                return true;
            }
            if (PoliceRescue.active(p)) {
                PoliceRescue.drive(city,p,vehicle,ride);
                return true;
            }
            if (!ride.paid() && p.getVehicle() != vehicle) {
                if (waitingAtPickup(vehicle) || p.isPassenger()) RoadDriving.stop(vehicle);
                else PatrolPickup.tick(city,vehicle,p,ride);
                return true;
            }
        }
        double speed = (escort ? RoadDriving.POLICE_SPEED : RoadDriving.TAXI_SPEED) * vehicle.mechanics().speedFactor();
        if (p.getVehicle() != vehicle) {
            long now = city.getGameTime();
            if(ride.paid()&&ride.expires()==Long.MAX_VALUE){
                var pickup=vehicle.blockPosition();
                RoadDriving.stop(vehicle);
                vehicle.setAttached(AT_PICKUP,true);
                movePickup(p,ride,pickup,now+REENTRY_TICKS);
                Phones.feedback(p,t("phone.service.resume_waiting"));
                return true;
            }
            if(ride.paid()&&vehicle.getAttachedOrElse(AT_PICKUP,false)){
                RoadDriving.stop(vehicle);
                return true;
            }
            if (!vehicle.getAttachedOrElse(AT_PICKUP, false) && now % 80 == 0 && RoadDriving.stoppedFor(vehicle, now, 180)) {
                var layout = serviceLayout(ride.label());
                var next = RoadDriving.findStop(city, p.blockPosition(), vehicle.blockPosition(), layout, 28, 3,
                        (at, direction) -> !at.closerThan(ride.pickup(), 5) && vacant(city, at, direction, layout));
                if (next != null) {
                    movePickup(p,ride,next.position(),ride.expires());
                    Phones.feedback(p,t("phone.service.pickup_moved", next.position().toShortString()));
                    return true;
                }
            }
            if (RoadDriving.serviceTrip(vehicle, city, ride.pickup(), speed, 3.5) == RoadDriving.Result.ARRIVED
                    && !vehicle.getAttachedOrElse(AT_PICKUP, false)){
                vehicle.setAttached(AT_PICKUP, true);
                Phones.feedback(p,t("phone.service.taxi_waiting",ride.fare()));
            }
            return true;
        }
        var goal = destination(ride);
        double tolerance = RoadDriving.paved(city, goal) ? 3.5 : 9.5;
        boolean arrived = vehicle.ambulance() ? AmbulanceCrew.transport(vehicle,city,goal,tolerance)
                : RoadDriving.serviceTrip(vehicle, city, goal, speed, tolerance) == RoadDriving.Result.ARRIVED;
        if(arrived){
            if (escort) { Carabinieri.arriveAtPrison(city, p); return true; }
            finishTrip(p, ride, vehicle, true);
            return true;
        }
        if (!escort && RoadDriving.stoppedFor(vehicle, city.getGameTime(), 1200)) {
            finishTrip(p, ride, vehicle, false);
        }
        return true;
    }

    static boolean ensureRideDriver(CityVehicle vehicle, ServerLevel city, Taxi ride) {
        boolean driver = switch (ride.label()) {
            case ESCORT -> vehicle.ensureDriver(city, NapoliResident.Role.CARABINIERE, Component.literal("Agente di scorta"));
            case MEDICAL -> vehicle.ensureDriver(city, NapoliResident.Role.SHIFT_WORKER, Component.literal("Soccorritore 118"));
            default -> vehicle.ensureDriver(city, NapoliResident.Role.SHIFT_WORKER, Component.literal("Tassista"));
        };
        return driver && (!vehicle.ambulance() || AmbulanceCrew.ensure(vehicle,city));
    }

    private static void finishTrip(ServerPlayer p, Taxi ride, CityVehicle vehicle, boolean arrived) {
        p.removeAttached(TAXI);
        clearPickupRoute(p);
        p.stopRiding();
        if (!arrived || !takeNextRide(vehicle, p.level())) ServiceReturn.start(vehicle);
        if (ride.label().equals(MEDICAL)) {
            p.heal(8);
            p.removeEffect(net.minecraft.world.effect.MobEffects.NAUSEA);
            VicoliMarket.treat(p);
            Phones.feedback(p, t(arrived ? "phone.service.ambulance_arrived" : "phone.service.ambulance_treated_here"));
        } else {
            Phones.feedback(p, arrived ? t("phone.service.taxi_arrived", ride.label()) : t("phone.service.road_blocked"));
        }
    }

    /** Match a crew at drop-off to an unassigned local booking before another vehicle is spawned. */
    private static boolean takeNextRide(CityVehicle vehicle, ServerLevel city) {
        if (vehicle.passengerCount() != 0 || vehicle.serviceDriver() == null || vehicle.mechanics().disabled()
                || vehicle.serviceKind() != 0 && !vehicle.ambulance()) return false;
        long now = city.getGameTime();
        var calls = new ArrayList<ServiceCall<Taxi>>();
        for (var player : city.players()) {
            var ride = player.getAttached(TAXI);
            if (ride == null || ride.paid() || ride.expires() <= now || ride.label().equals(ESCORT)
                    || vehicle.ambulance() != ride.label().equals(MEDICAL) || PoliceRescue.active(player)
                    || ride.pickup().distToCenterSqr(vehicle.position()) > NEARBY_PICKUP * NEARBY_PICKUP
                    || city.getEntity(ride.id()) != null || !CarItem.canUse(player)) continue;
            calls.add(new ServiceCall<>(player, ride, ride.pickup(), ride.expires() - BOOKING_TICKS));
        }
        var priority = ServiceCall.<Taxi>priority(vehicle.position(), now);
        if (vehicle.ambulance()) priority = Comparator.<ServiceCall<Taxi>,Boolean>comparing(
                call -> !PoliceResponse.critical(call.customer())).thenComparing(priority);
        var next = calls.stream().sorted(priority)
                .filter(call -> RoadDriving.canServe(city,vehicle,call.pickup())).findFirst().orElse(null);
        if (next == null) return false;
        var player = next.customer();
        var ride = next.job();
        vehicle.removeAttached(AT_PICKUP);
        vehicle.configureTaxi(vehicle.getUUID(), player.getUUID());
        if (vehicle.ambulance()) AmbulanceCrew.reassign(vehicle, player);
        if (!vehicle.ambulance()) vehicle.setCustomName(t("phone.service.taxi_name", player.getName()));
        player.setAttached(TAXI, new Taxi(vehicle.getUUID(), ride.pickup(), ride.goal(), ride.label(),
                ride.fare(), ride.expires(), false, now));
        player.removeAttached(NEXT_SPAWN);
        Phones.feedback(player, t("phone.service.nearby_driver"));
        return true;
    }

    static void tick(ServerPlayer p){
        if(!CityCompanion.inCity(p)||!p.isAlive()||p.isSpectator()||Carabinieri.isJailed(p))return;
        PizzaDelivery.dispatch(p);
        spawnRide(p);
    }

    static void spawnRide(ServerPlayer p) {
        var city = p.level();
        long now = city.getGameTime();
        var ride=p.getAttached(TAXI);if(ride==null)return;
        if(now>=ride.expires()){cancel(p,"taxi");return;}
        if (now < ride.readyAt()||now<p.getAttachedOrElse(NEXT_SPAWN,0L)) return;
        if(city.getEntity(ride.id())!=null)return;
        p.setAttached(NEXT_SPAWN,now+40);
        BlockPos goal = destination(ride);
        var layout = serviceLayout(ride.label());
        boolean moved = (ride.label().equals(MEDICAL) || ride.label().equals(ESCORT))
                && ride.pickup().distToCenterSqr(p.position()) > 8 * 8;
        var stop = ride.paid() || moved ? null : availableStop(city, ride.pickup(), goal, layout);
        if (stop == null) stop = roadStop(p, goal, layout);
        if (stop == null || stop.position().distToCenterSqr(p.position()) > 96 * 96) return;
        var pickup = stop.position();
        var from = dispatchStop(city, pickup, layout);
        if (from == null) {
            // Even a short street can have a departure behind the caller. The kerbside
            // stop is offset from the caller, so measure visibility and driving distance separately.
            var fallback = RoadDriving.findStop(city,pickup,pickup,layout,24,6,
                    (at, direction) -> ResidentArrival.unobserved(city,at,8) && vacant(city,at,direction,layout));
            if (fallback!=null) from=new RoadStop(fallback.position(),fallback.facing());
        }
        if (from == null) return;
        BlockPos at = from.position();
        var vehicle=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);if(vehicle==null)return;
        boolean special = ride.label().equals(MEDICAL) || ride.label().equals(ESCORT);
        if (special) vehicle.serviceKind(ride.label().equals(MEDICAL)?1:2);
        vehicle.setUUID(ride.id());vehicle.configureTaxi(ride.id(),p.getUUID());vehicle.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5,from.facing().toYRot(),0);
        ServiceReturn.depart(vehicle);
        if(!RealSlope.room(city,vehicle))return;
        vehicle.setCustomName(special ? Component.literal(ride.label()) : t("phone.service.taxi_name",p.getName()));vehicle.setCustomNameVisible(!vehicle.ambulance());if (!city.addFreshEntity(vehicle)) return;
        if (!ensureRideDriver(vehicle, city, ride)) {
            ServiceReturn.start(vehicle);
            return;
        }
        if (!pickup.equals(ride.pickup())) {
            movePickup(p,ride,pickup,ride.expires());
            if (!ride.label().equals(ESCORT) && !PoliceRescue.active(p)) Phones.feedback(p,t("phone.service.pickup_moved", pickup.toShortString()));
        }
    }

    static void ambulanceStop(ServerPlayer player,CityVehicle car,BlockPos at,boolean waiting) {
        var ride=player.getAttached(TAXI);
        if (ride==null || !car.getUUID().equals(ride.id()) || ride.paid() || PoliceRescue.active(player)) return;
        if (!at.equals(ride.pickup())) {
            movePickup(player,ride,at,ride.expires());
            if (!waiting && !at.closerThan(ride.pickup(),5)) Phones.feedback(player,t("phone.service.pickup_moved",at.toShortString()));
        }
        if (waiting) {
            car.setAttached(AT_PICKUP,true);
            Phones.feedback(player,t("phone.service.ambulance_waiting"));
        }
    }

    private static void movePickup(ServerPlayer player,Taxi ride,BlockPos pickup,long expiry){
        player.setAttached(TAXI,new Taxi(ride.id(),pickup,ride.goal(),ride.label(),ride.fare(),expiry,ride.paid(),ride.readyAt()));
        var goal=player.getAttached(CityCompanion.GOAL);
        if(goal!=null&&goal.name().equals(TAXI_TRACKER))
            player.setAttached(CityCompanion.GOAL,new CityCompanion.Goal(goal.name(),pickup,goal.label()));
    }

    private static void clearPickupRoute(ServerPlayer player){
        var goal=player.getAttached(CityCompanion.GOAL);
        if(goal==null||!goal.name().equals(TAXI_TRACKER))return;
        player.removeAttached(CityCompanion.GOAL);
        if(player.getAttachedOrElse(CityCompanion.TRACK,"").equals("meta"))
            player.setAttached(CityCompanion.TRACK,"nessuno");
    }
    static void register(){
        RoadDriving.register();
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
