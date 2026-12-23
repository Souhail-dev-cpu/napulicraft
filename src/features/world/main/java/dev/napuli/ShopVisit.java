package dev.napuli;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.server.level.ServerLevel;

/** Local, transient shoppers. The street and the expanded room can be observed independently. */
final class ShopVisit {
    private record Key(BlockPos street, boolean room) {}
    private static final Map<Key,NapoliResident> active = new HashMap<>();
    private final ShopHours.Front shop;
    private final boolean room;
    private final BlockPos entry, destination, exit;
    private int started;
    private int arrived = -1;
    private boolean leaving;
    boolean servedHere;
    void done(NapoliResident n) {
        CityMovement.stand(n);
        n.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,net.minecraft.world.item.ItemStack.EMPTY);
        servedHere=false;
        leaving=true;
    }

    private ShopVisit(ShopHours.Front shop, boolean room, BlockPos start) {
        this.shop = shop;
        this.room = room;
        entry = room ? start : shop.street();
        destination = room ? SalesRooms.origin(shop.street()).offset(7,0,9) : shop.inside();
        exit = start;
    }

    static void clear() { active.clear(); }

    static boolean inside(ShopHours.Front shop) {
        var n = active.get(new Key(shop.street(),false));
        return n != null && n.isAlive() && !shop.outside(n.blockPosition());
    }

    static void invite(ServerLevel level, ShopHours.Front shop, boolean room) {
        var key = new Key(shop.street(),room);
        if (!room && Math.floorMod(level.getServer().getTickCount()/8 + shop.street().hashCode(), 12)!=0) return;
        active.values().removeIf(n -> !n.isAlive() || n.visit==null);
        if (active.containsKey(key) || active.size() >= 24) return;
        BlockPos start;
        if (room) {
            start = SalesRooms.origin(shop.street()).offset(7,0,2);
        } else {
            if (level.players().stream().noneMatch(p->p.blockPosition().distSqr(shop.street())<32*32)
                    || !NapoliResidentHomes.walkable(level,shop.inside())) return;
            // Prefer a nearby pedestrian already walking on this side of the street.
            for (var n : level.getEntitiesOfClass(NapoliResident.class,new AABB(shop.street()).inflate(8,2,8),
                    n -> n.visit==null && n.role()==NapoliResident.Role.PASSERBY && VirtualPopulation.managed(n)
                            && n.isAlive() && !n.isPassenger() && !n.isNoAi() && n.onGround())) {
                var at=n.blockPosition();
                if (!shop.outside(at) || at.distSqr(shop.street())<9 || RealMap.get().buildingId(at.getX(),at.getZ())!=0) continue;
                n.getNavigation().stop();
                n.visit=new ShopVisit(shop,false,at);
                n.visit.started=n.tickCount;
                active.put(key,n);
                return;
            }
            start = null;
            var side = level.getRandom().nextBoolean() ? shop.out().getClockWise() : shop.out().getCounterClockWise();
            for (int offset : new int[]{5,-5,3,-3,0}) {
                var at = shop.street().relative(shop.out(),offset==0 ? 4 : 1).relative(side,offset);
                var map = RealMap.get();
                if (map.buildingId(at.getX(),at.getZ())!=0) continue;
                at = new BlockPos(at.getX(),RealSlope.top(map,at.getX(),at.getZ())+1,at.getZ());
                if (NapoliResidentHomes.walkable(level,at)) { start=at; break; }
            }
            if (start==null) return;
        }
        var guest=NapoliResident.create(level,NapoliResident.Role.PASSERBY,start,room ? 0 : shop.out().getOpposite().toYRot());
        guest.visit=new ShopVisit(shop,room,start);
        if (level.noCollision(guest) && level.addFreshEntity(guest)) active.put(key,guest);
    }

    private void finish(NapoliResident n) {
        active.remove(new Key(shop.street(),room),n);
        n.getNavigation().stop();
        n.visit=null;
        if (!VirtualPopulation.managed(n)) n.discard();
    }

    void tick(NapoliResident n, ServerLevel level) {
        if (n.tickCount%8!=0 && (room || n.blockPosition().distSqr(entry)>9)) return;
        var city=level.getServer().getLevel(NapoliMap.LEVEL);
        if (city==null || n.tickCount-started>640 || level.players().stream().noneMatch(p->p.distanceToSqr(n)<48*48)) {
            finish(n);
            return;
        }
        if (!shop.trading(city) || arrived>=0 && n.tickCount-arrived>=140 || arrived<0 && n.tickCount-started>240) leaving=true;
        var at=n.blockPosition();
        BlockPos target;
        if (leaving) {
            target=room || shop.outside(at) ? exit : entry.relative(shop.out());
            if (target.equals(exit) && at.distSqr(exit)<=1) { finish(n); return; }
        } else if (!room && shop.outside(at) && at.distSqr(entry)>2) {
            target=entry;
        } else {
            target=destination;
            if (at.distSqr(destination)<=1 && (room || !shop.outside(at) && !at.equals(shop.door()))) {
                if (arrived<0) {
                    arrived=n.tickCount;
                    if (room && CafeService.order(n,shop)) {
                        servedHere=true;
                        return;
                    }
                }
                n.getNavigation().stop();
                var counter=destination.relative(room ? net.minecraft.core.Direction.SOUTH : shop.out().getOpposite());
                n.getLookControl().setLookAt(counter.getX()+.5,counter.getY()+1,counter.getZ()+.5);
                return;
            }
        }
        boolean aligned=shop.out().getStepX()==0 ? at.getX()==entry.getX() : at.getZ()==entry.getZ();
        if (!room && aligned
                && at.distSqr(target)<=10 && !target.equals(exit)) {
            n.getNavigation().stop();
            n.getMoveControl().setWantedPosition(target.getX()+.5,target.getY(),target.getZ()+.5,1.05);
        } else n.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,1.05);
    }
}
