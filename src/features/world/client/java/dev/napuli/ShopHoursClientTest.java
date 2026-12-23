package dev.napuli;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import java.util.Set;

/** Live trip from the shop to the house, followed by reopening the next morning. */
final class ShopHoursClientTest {
    private static NapoliResident worker, customer;
    private static int phase;
    private static long started, entered;
    static volatile String capture;
    private static long lastLog;
    private static int funds;
    private static NapoliResident diner;
    private static ShopHours.Front shop;

    private static boolean meal(ServerPlayer p,net.minecraft.server.level.ServerLevel city,String view){
        boolean pizza=view.equals("pizza");
        var food=pizza?Napuli.PIZZA:NapoliKitchen.item("kebab");
        var server=city.getServer();
        long now=city.getGameTime();
        if(phase==0){
            var item=RealMap.get().shops((pizza?6:19)>>4,(pizza?-924:-888)>>4).stream().filter(i->i.text().equals(pizza?"Mattozzi pizzeria":"Kebab.com")).findFirst().orElseThrow();
            shop=ShopHours.front(item);
            var pos=shop.street();
            Napuli.LOGGER.info("[REALTEST] restaurant {}",shop);
            p.teleportTo(city,pos.getX()+.5,pos.getY(),pos.getZ()+.5,Set.of(),0,0,true);
            started=now;
            phase=1;
        }
        if(now-started>1100) throw new IllegalStateException("Meal phase "+phase+" "+CafeService.status(shop));
        if(phase==1 && now-started>=35){
            if(!SalesRooms.enter(p,shop)) throw new IllegalStateException("Restaurant entrance");
            p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            entered=now;
            phase=2;
        }
        if(now-lastLog>70){
            lastLog=now;
            Napuli.LOGGER.info("[REALTEST] sale {} {} {} {}",phase,p.position(),NapoliStreet.cash(p),CafeService.status(shop));
        }
        if(phase==2 && now-entered>=45){
            var origin=SalesRooms.origin(shop.street());
            p.teleportTo(p.level(),origin.getX()+7.2,64,origin.getZ()+5.65,Set.of(),pizza?16:0,6,true);
            phase=20;
        }
        if(phase==20 && now-entered>=120){
            var staff=p.level().getEntitiesOfClass(NapoliResident.class,p.getBoundingBox().inflate(16),n->n.staff()==(pizza?NapoliResident.Staff.PIZZAIOLO:NapoliResident.Staff.KEBAB));
            if(staff.size()!=1) throw new IllegalStateException("Missing vendor");
            capture=view;
            phase=3;
        }
        if(phase==3 && now-entered>=135){
            if(NapoliStreet.cash(p)<14) NapoliStreet.credit(p,14);
            funds=NapoliStreet.cash(p);
            CafeService.menu(p);
            phase=4;
        }
        if(phase==4 && now-entered>=149){
            capture="menu-"+view;
            server.getCommands().performPrefixedCommand(p.createCommandSourceStack(),"napulicaffe banco");
            phase=5;
        }
        if(phase==5 && NapoliStreet.cash(p)==funds-6){
            if(p.isPassenger() || p.getInventory().countItem(food)!=1) throw new IllegalStateException("Counter delivery");
            entered=now;
            phase=6;
        }
        if(phase==6 && now-entered>12){
            CafeService.menu(p);
            server.getCommands().performPrefixedCommand(p.createCommandSourceStack(),"napulicaffe tavolo");
            phase=7;
        }
        if(phase==7 && NapoliStreet.cash(p)==funds-14){
            if(!CityMovement.isSeat(p.getVehicle()) || p.getInventory().countItem(food)!=1) throw new IllegalStateException("Table delivery");
            Napuli.LOGGER.info("[REALTEST] ALL PASSED: {} takeaway and dine-in with cover",view);
            return true;
        }
        return false;
    }

    static boolean step(ServerPlayer player) {
        var server=player.level().getServer();
        var city=server.getLevel(RealNaples.LEVEL);
        var view=System.getProperty("napuli.realtest.only","");
        if(view.equals("kebab") || view.equals("pizza")) return meal(player,city,view);
        if (phase==0) {
            var item=RealMap.get().shops(-287>>4,-586>>4).stream().filter(s->s.text().equals("Bar Seccia")).findFirst().orElseThrow();
            shop=ShopHours.front(item);
            var p=shop.street().north(3);
            player.teleportTo(city,p.getX()+.5,p.getY()+1,p.getZ()+.5,Set.of(),0,15,true);
            phase++;
            started=city.getGameTime();
            return false;
        }
        if (phase==1 && "caffe".equals(System.getProperty("napuli.realtest.only"))) {
            if (city.getGameTime()-started<40) return false;
            if (!SalesRooms.enter(player,shop)) throw new IllegalStateException("Shop entrance refused");
            entered=city.getGameTime();
            phase=5;
        }
        if (player.level().dimension()==SalesRooms.LEVEL) {
            var origin=SalesRooms.origin(shop.street());
            for (var n:player.level().getEntitiesOfClass(NapoliResident.class,new AABB(origin).inflate(16),n->n.service!=null))
                if (n.getY()>origin.getY()+.8) throw new IllegalStateException("Staff climbed the counter "+n.position());
        }
        if (phase>=5 && server.getTickCount()-lastLog>60) {
            lastLog=server.getTickCount();
            Napuli.LOGGER.info("[REALTEST] phase {} {} {}",phase,player.blockPosition(),CafeService.status(shop));
        }
        var state=city.getBlockState(shop.door());
        var staff=city.getEntitiesOfClass(NapoliResident.class,new AABB(shop.street()).inflate(50),n->shop.equals(n.shopFront));
        if (staff.size()>1) throw new IllegalStateException("Duplicate staff");
        if (city.getGameTime()-started>2400) throw new IllegalStateException("Shop phase "+phase+" player "+player.level().dimension()+" "+player.blockPosition()+" bar "+CafeService.status(shop)+" door "+state+" staff "+staff.size()+" worker "+(worker==null?"missing":worker.blockPosition())+" home "+ShopHours.home(shop));
        if (phase==1 && !staff.isEmpty()) {
            if (city.getGameTime()-started < 55) return false;
            if (worker == null) {
                worker=staff.getFirst();
                capture="vetrina";
                entered=city.getGameTime();
                return false;
            }
            if (city.getGameTime()-entered < 25) return false;
            if (!ShopVisit.inside(shop)) return false;
            customer=city.getEntitiesOfClass(NapoliResident.class,new AABB(shop.inside()).inflate(1.2),n->n.visit!=null && !shop.outside(n.blockPosition()) && !n.blockPosition().equals(shop.door())).stream().findFirst().orElse(null);
            if (customer==null) return false;
            Napuli.LOGGER.info("[REALTEST] customer entered {}",customer.blockPosition());
            capture="cliente";
            Napuli.LOGGER.info("[REALTEST] shop {} worker {} home {}",shop,worker.blockPosition(),ShopHours.home(shop));
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set 17500");
            phase++;
        } else if (phase==2 && state.is(RealDecor.get("saracinesca_base").getBlock())) {
            if (!shop.outside(customer.blockPosition())) throw new IllegalStateException("Shopper locked inside");
            Napuli.LOGGER.info("[REALTEST] customer exited {}",customer.blockPosition());
            if (!shop.outside(worker.blockPosition())) throw new IllegalStateException("Worker locked inside");
            Napuli.LOGGER.info("[REALTEST] closed, clerk outside at {}",worker.blockPosition());

            phase++;
        } else if (phase==3 && worker.blockPosition().distSqr(ShopHours.home(shop))<=1) {
            capture="serranda";
            entered=city.getGameTime();
            phase=30;
            return false;
        } else if (phase==30 && city.getGameTime()-entered>=25) {
            Napuli.LOGGER.info("[REALTEST] arrived home {}",worker.blockPosition());
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set 5000");
            phase=4;
        } else if (phase==4 && state.equals(RealFacadeBlock.WAY) && !staff.isEmpty()
                && city.getBlockState(shop.door().above(2)).is(RealDecor.get("saracinesca_aperta").getBlock())) {
            if (!shop.equals(SalesRooms.find(shop.door().above(2),null))) throw new IllegalStateException("Shop front link");
            if (!SalesRooms.enter(player,shop)) throw new IllegalStateException("Shop entrance refused");
            entered=city.getGameTime();
            phase++;
        } else if (phase==5 && player.level().dimension()==SalesRooms.LEVEL) {
            if (city.getGameTime()-entered<65) return false;
            var counter=SalesRooms.origin(shop.street()).offset(7,0,9);
            if (player.level().getEntitiesOfClass(NapoliResident.class,new AABB(counter).inflate(1),n->n.visit!=null).isEmpty()) return false;
            diner=player.level().getEntitiesOfClass(NapoliResident.class,new AABB(counter).inflate(1),n->n.visit!=null).getFirst();
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.teleportTo(player.level(),counter.getX()-4.0,64,counter.getZ()-4.1,Set.of(),-22,14,true);
            entered=city.getGameTime();
            phase=50;
        } else if (phase==50 && city.getGameTime()-entered>=10) {
            var o=SalesRooms.origin(shop.street());
            for (int z:new int[]{4,7}) for (int x:new int[]{3,4,10,11}) {
                var toward=x==3 || x==10 ? net.minecraft.core.Direction.WEST : net.minecraft.core.Direction.EAST;
                var top=o.offset(x,0,z);
                if (!player.level().getBlockState(top).is(RealDecor.get("tavolo").getBlock())
                        || player.level().getBlockState(top.above())!=RealInteriors.own("kit_tavola",toward)
                        || player.level().getBlockState(top.relative(toward))!=RealInteriors.own("sedia_imbottita",toward.getOpposite()))
                    throw new IllegalStateException("Misaligned place setting at "+top);
            }
            capture="coperto";
            phase=51;
        } else if (phase==51 && !diner.isAlive()) {
            phase=5;
        } else if (phase==51 && CityMovement.isSeat(diner.getVehicle())) {
            var setting=SalesRooms.origin(shop.street()).offset(4,1,7);
            if (!player.level().getBlockState(setting).is(RealDecor.get("espresso_servito").getBlock())) return false;
            if (!diner.getMainHandItem().isEmpty()) throw new IllegalStateException("Coffee duplicated");
            capture="tazzina";
            phase=56;
        } else if (phase==56 && diner.getMainHandItem().is(Napuli.CAFE)) {
            var setting=SalesRooms.origin(shop.street()).offset(4,1,7);
            if (!player.level().getBlockState(setting).is(RealDecor.get("piattino_bar").getBlock())) throw new IllegalStateException("Missing saucer");
            Napuli.LOGGER.info("[REALTEST] NPC served {}",diner.blockPosition());
            capture="servizio";
            entered=city.getGameTime();
            phase=55;
        } else if (phase==55 && city.getGameTime()-entered>=15) {
            if (!diner.isUsingItem() || !diner.getMainHandItem().is(Napuli.CAFE)) throw new IllegalStateException("Missing coffee during sip");
            capture="sorso";
            phase=58;
        } else if (phase==58 && city.getGameTime()-entered>=49) {
            if (!player.level().getBlockState(SalesRooms.origin(shop.street()).offset(4,1,7)).is(RealDecor.get("espresso_servito").getBlock())) throw new IllegalStateException("Cup not returned");
            Napuli.LOGGER.info("[REALTEST] cup returned to saucer");
            funds=NapoliStreet.cash(player);
            if (funds<4) { NapoliStreet.credit(player,4); funds+=4; }
            var o=SalesRooms.origin(shop.street());
            player.teleportTo(player.level(),o.getX()+7.5,64,o.getZ()+8.5,Set.of(),0,0,true);
            CafeService.menu(player);

            entered=city.getGameTime();
            phase=57;
        } else if (phase==57 && city.getGameTime()-entered>=8) {
            capture="menu-caffe";
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),"napulicaffe banco");
            phase=52;
        } else if (phase==52 && NapoliStreet.cash(player)==funds-2) {
            if (player.blockPosition().distSqr(SalesRooms.origin(shop.street()).offset(8,0,9))>1 || player.isPassenger()) throw new IllegalStateException("Counter service");
            Napuli.LOGGER.info("[REALTEST] player served at machine {}",player.blockPosition());
            entered=city.getGameTime();
            phase=53;
        } else if (phase==53 && city.getGameTime()-entered>8) {
            CafeService.menu(player);
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),"napulicaffe tavolo");
            phase=54;
        } else if (phase==54 && NapoliStreet.cash(player)==funds-4) {
            if (!CityMovement.isSeat(player.getVehicle())) throw new IllegalStateException("Table service");
            Napuli.LOGGER.info("[REALTEST] player served seated {}",player.blockPosition());
            player.stopRiding();
            entered=city.getGameTime();
            phase=6;
        } else if (phase==6 && city.getGameTime()-entered>=20) {
            var o=SalesRooms.origin(shop.street());
            if (!player.level().getBlockState(o.offset(7,0,10)).is(RealDecor.get("bancone").getBlock()))
                throw new IllegalStateException("Counter missing");
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set 17500");
            player.teleportTo(player.level(),o.getX()+7.5,64,o.getZ()+2.5,Set.of(),180,0,true);
            phase++;
        } else if (phase==7 && player.level()==city && player.blockPosition().distSqr(shop.street())<=25) {
            if (SalesRooms.enter(player,shop)) throw new IllegalStateException("Entered after hours");
            Napuli.LOGGER.info("[REALTEST] ALL PASSED: customer entry and exit, room counter, closing, commute, reopening, sales room, exit after hours");
            return true;
        }
        return false;
    }
}
