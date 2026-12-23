package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** One barista and one order queue per occupied sales room. */
final class CafeService {
    private static final Map<BlockPos,CafeService> rooms=new HashMap<>();
    private final int price;
    private final net.minecraft.world.item.Item product;
    private final String label;
    private final ShopHours.Front shop;
    private final BlockPos o;
    private final NapoliResident staff;
    private final List<Order> line=new ArrayList<>();
    private final Map<UUID,Long> menus=new HashMap<>();
    private NeighbourGroup grill;
    private boolean closing;
    private boolean nextTable=true;
    private int closingTicks;

    private CafeService(ServerLevel level,ShopHours.Front shop) {
        this.shop=shop;
        boolean kebab=shop.uniform()==NapoliResident.Staff.KEBAB;
        product=kebab?NapoliKitchen.item("kebab"):switch(shop.kind()) {
            case "ristorante" -> NapoliKitchen.item("spaghetti_vongole");
            case "pizzeria" -> Napuli.PIZZA;
            case "friggitoria" -> NapoliKitchen.item("fritto_misto");
            default -> Napuli.CAFE;
        };
        label=kebab?"Panino kebab":shop.kind().equals("ristorante")?"Spaghetti alle vongole":product==Napuli.CAFE ? "Caff\u00e8 espresso" : product==Napuli.PIZZA ? "Pizza" : "Fritto misto";
        price=!kebab && shop.kind().equals("ristorante")?12:product==Napuli.CAFE ? NapoliStreet.COFFEE_PRICE : NapoliStreet.PIZZA_PRICE;
        o=SalesRooms.origin(shop.street());
        staff=NapoliResident.create(level,NapoliResident.Role.PASSERBY,o.offset(6,0,2),0);
        staff.service=this;
        staff.staff(shop.uniform());
        if(kebab){
            grill=new NeighbourGroup(level,o);
            var spit=grill.prop("spiedo_kebab",9,1.46,10);
            spit.setYRot(180);
            spit.setPermanentlyInvulnerable(true);
        }
        // The entire room is level. Prevent the vanilla jump controller from vaulting
        // over display cases when turning in the one-block service passage.
        staff.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH).setBaseValue(0);
        staff.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT).setBaseValue(.25);
        staff.setCustomName(Component.literal(shop.name()));
        level.addFreshEntity(staff);
        seats=DiningTables.layout(o,level,false);
    }

    private final List<DiningTables.Seat> seats;

    static int cover(ShopHours.Front shop) {
        return switch (shop.uniform()) {
            case KEBAB, PIZZAIOLO -> 2;
            default -> 0;
        };
    }

    private int total(boolean table) {
        return price + (table ? cover(shop) : 0);
    }

    static boolean dining(ShopHours.Front shop) {
        return shop.uniform()!=NapoliResident.Staff.NONE;
    }

    static void open(ServerLevel level,ShopHours.Front shop) {
        if (!dining(shop)) return;
        rooms.computeIfAbsent(shop.street(),k->new CafeService(level,shop));
    }

    static String status(ShopHours.Front shop) {
        var b=rooms.get(shop.street());
        if (b==null) return "absent";
        return b.staff.blockPosition()+" "+b.line.stream().map(a->a.phase+" "+a.guest.position()+" "+a.age).toList();
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(CafeView.TYPE,CafeView.CODEC);
        ServerLifecycleEvents.SERVER_STOPPED.register(server->rooms.clear());
        ServerTickEvents.END_SERVER_TICK.register(server->{
            var level=server.getLevel(SalesRooms.LEVEL);
            var city=server.getLevel(NapoliMap.LEVEL);
            if (level==null || city==null) return;
            var occupied=new HashSet<BlockPos>();
            for (var p:level.players()) {
                var address=SalesRooms.address(p);
                if (address==null || !occupied.add(address)) continue;
                if (!rooms.containsKey(address) && server.getTickCount()%40==0) {
                    var shop=SalesRooms.find(address,null);
                    if (shop!=null && shop.trading(city)) open(level,shop);
                }
            }
            rooms.values().removeIf(service->{
                if (occupied.contains(service.shop.street()) && service.staff.isAlive() && service.tick(city)) return false;
                for (var order:service.line) order.release();
                if(service.grill!=null) service.grill.close();
                service.staff.discard();
                return true;
            });
        });
    }

    static void commands(com.mojang.brigadier.CommandDispatcher<CommandSourceStack> d) {
        for (String mode:List.of("banco","tavolo","uscita")) {
            d.register(Commands.literal("napulicaffe").then(Commands.literal(mode).executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();
                var bar=rooms.get(SalesRooms.address(p));
                if (bar==null || p.level()!=bar.staff.level()) return 0;
                var expiry=bar.menus.remove(p.getUUID());
                if (expiry==null || p.level().getGameTime()>expiry) return 0;
                if (mode.equals("uscita")) return SalesRooms.exit(p,true)?1:0;
                return bar.add(p,mode.equals("tavolo"))?1:0;
            })));
        }
    }

    static boolean menu(ServerPlayer p) {
        var bar=rooms.get(SalesRooms.address(p));
        if (bar==null || p.level()!=bar.staff.level()) return false;
        bar.menus.put(p.getUUID(),p.level().getGameTime()+600);
        ServerPlayNetworking.send(p,new CafeView(bar.shop.name(),bar.label,bar.price,NapoliStreet.cash(p),
                bar.available(p,false).size(),bar.available(p,true).size(),bar.line.size(),cover(bar.shop),
                !bar.closing && !p.isPassenger() && bar.line.stream().noneMatch(a->a.guest==p)));
        return true;
    }

    static boolean order(NapoliResident n,ShopHours.Front shop) {
        var bar=rooms.get(shop.street());
        if (bar==null) return false;
        boolean table=bar.nextTable;
        bar.nextTable=!table;
        return bar.add(n,table) || bar.add(n,!table);
    }

    private static boolean reject(LivingEntity customer,String reason) {
        if (customer instanceof ServerPlayer p) p.sendOverlayMessage(Component.literal(reason));
        return false;
    }

    private boolean add(LivingEntity customer,boolean table) {
        var city=staff.level().getServer().getLevel(NapoliMap.LEVEL);
        if (closing || city==null || !shop.trading(city)) return reject(customer,"Locale chiuso");
        if (customer.isPassenger() || line.stream().anyMatch(a->a.guest==customer))
            return reject(customer,"Alzati o termina prima il tuo ordine");
        if (customer instanceof ServerPlayer p && NapoliStreet.cash(p)<total(table)) return reject(p,"Saldo insufficiente");
        var at=customer.blockPosition().subtract(o);
        if (at.getX()<1 || at.getX()>13 || at.getZ()<1 || at.getZ()>13) return false;
        for (var place:available(customer,table)) {
            var seat=table ? seats.stream().filter(s->s.chair().equals(place)).findFirst().orElseThrow() : null;
            line.add(new Order(customer,seat,place,table ? place.south() : place));
            if (customer instanceof ServerPlayer p) p.sendOverlayMessage(Component.literal("Ordine preso. "+(table?"Ti accompagno al tavolo.":cover(shop)>0?"Ritira il tuo ordine al banco.":"Ti aspetto al banco.")));
            return true;
        }
        return reject(customer,"Posti occupati, riprova fra poco");
    }

    private List<BlockPos> available(LivingEntity customer,boolean table) {
        var free=new ArrayList<BlockPos>();
        if (table) {
            for (var seat:seats) {
                if (!staff.level().getBlockState(seat.chair()).is(seat.chairState().getBlock())) continue;
                if (!staff.level().getBlockState(seat.cover()).is(seat.setting().getBlock())) continue;
                free.add(seat.chair());
            }
        } else for (int x:new int[]{8,9}) free.add(o.offset(x,0,9));
        free.removeIf(place -> line.stream().anyMatch(a->a.place.equals(place))
                || !staff.level().getEntitiesOfClass(LivingEntity.class,new AABB(place).inflate(.05),e->e!=customer && e.isAlive()).isEmpty());
        return free;
    }

    private static boolean walk(NapoliResident n,BlockPos pos) {
        if (pos.distToCenterSqr(n.position())<.61) {
            n.getNavigation().stop();
            return true;
        }
        if (pos.distToCenterSqr(n.position())<2.6) {
            n.getNavigation().stop();
            n.getMoveControl().setWantedPosition(pos.getX()+.5,pos.getY(),pos.getZ()+.5,1.05);
            return false;
        }
        if (n.getNavigation().isDone() || n.tickCount%12==0)
            n.getNavigation().moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,1.05);
        return false;
    }

    // Cross the counter line through its two openings, never over the equipment.
    private boolean route(BlockPos dest) {
        int z=staff.blockPosition().getZ()-o.getZ();
        boolean inward=dest.getZ()>o.getZ()+10;
        double depth=staff.getZ()-o.getZ();
        if (inward ? depth<11.38 : depth>9.62) {
            int lane=(inward ? staff.getX() : dest.getX())<o.getX()+8 ? 5 : 11;
            if (z==10) lane=staff.getX()<o.getX()+8 ? 5 : 11;
            var near=o.offset(lane,0,inward?9:11);
            var far=o.offset(lane,0,inward?11:9);
            boolean crossing=inward ? depth>9.55 : depth<11.45;
            if (!crossing && near.distToCenterSqr(staff.position())>.29) {
                if (near.distToCenterSqr(staff.position())>2) walk(staff,near);
                else direct(near);
            } else direct(far);
            return false;
        }
        return walk(staff,dest);
    }

    private void direct(BlockPos target) {
        staff.getNavigation().stop();
        staff.getMoveControl().setWantedPosition(target.getX()+.5,target.getY(),target.getZ()+.5,1.0);
    }

    private void face(BlockPos pos) {
        staff.getLookControl().setLookAt(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
    }

    private void swing() {
        staff.swing(InteractionHand.MAIN_HAND,net.minecraft.world.item.component.SwingAnimation.DEFAULT,true);
    }

    private boolean tick(ServerLevel city) {
        closing=!shop.trading(city);
        if (closing && line.isEmpty()) return !route(o.offset(6,0,2)) && ++closingTicks<240;
        if (line.isEmpty()) {
            if (route(o.offset(7,0,11))) face(o.offset(7,0,9));
            return true;
        }
        var a=line.getFirst();
        if (!a.valid() || ++a.age>520 || a.step(city)) {
            a.release();
            line.removeFirst();
            staff.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        }
        return true;
    }

    private final class Order {
        final LivingEntity guest;
        final boolean table;
        final BlockPos place,stand;
        int age,phase,wait;
        boolean seated,delivered;
        BlockPos setting;
        final DiningTables.Seat seat;
        Order(LivingEntity guest,DiningTables.Seat seat,BlockPos place,BlockPos stand) {
            this.seat=seat;
            this.guest=guest;
            this.table=seat!=null;
            this.place=place;
            this.stand=stand;
        }

        boolean valid() {
            if (!guest.isAlive() || guest.level()!=staff.level()) return false;
            if (guest instanceof ServerPlayer p && !shop.street().equals(SalesRooms.address(p))) return false;
            return !seated || CityMovement.isSeat(guest.getVehicle());
        }

        void release() {
            if (setting!=null && staff.level() instanceof ServerLevel level && level.hasChunkAt(setting)) DiningTables.clear(level,seat);
            if (guest instanceof NapoliResident n && n.visit!=null && n.isAlive()) n.visit.done(n);
            if (!delivered && guest instanceof ServerPlayer p && p.level()==staff.level())
                p.sendOverlayMessage(Component.literal("Ordine annullato, nessun addebito"));
        }

        boolean approach(BlockPos dest) {
            if (guest instanceof NapoliResident n) return walk(n,dest);
            var p=(ServerPlayer)guest;
            double dx=dest.getX()+.5-p.getX(), dz=dest.getZ()+.5-p.getZ(), distance=Math.hypot(dx,dz);
            if (distance<.28) return true;
            double scale=Math.min(1,.17/distance);
            if (p.level().noCollision(p,p.getBoundingBox().move(dx*scale,0,dz*scale)))
                p.teleportTo(p.level(),p.getX()+dx*scale,p.getY(),p.getZ()+dz*scale,Set.of(),(float)Math.toDegrees(Math.atan2(-dx,dz)),0,true);
            return false;
        }

        boolean step(ServerLevel city) {
            var machine=o.offset(shop.uniform()==NapoliResident.Staff.KEBAB?9:8,0,10);
            switch (phase) {
                case 0 -> {
                    boolean ready=route(o.offset(7,0,11));
                    if ((guest instanceof NapoliResident || approach(o.offset(7,0,9))) && ready) {
                        face(guest.blockPosition());
                        swing();
                        phase++;
                    }
                }
                case 1 -> {
                    if (approach(table ? o.offset(7,0,stand.getZ()-o.getZ()) : stand)) phase++;
                }
                case 2 -> {
                    if (!approach(stand)) break;
                    if (table) {
                        if (guest instanceof ServerPlayer p) {
                            float yaw=seat.facing().toYRot();
                            p.teleportTo(p.level(),p.getX(),p.getY(),p.getZ(),Set.of(),yaw,8,true);
                        }
                        if (!CityMovement.sitAt(guest,place)) return true;
                        seated=true;
                    } else if (guest instanceof ServerPlayer p)
                        p.teleportTo(p.level(),p.getX(),p.getY(),p.getZ(),Set.of(),0,12,true);
                    phase++;
                }
                case 3 -> {
                    if (!route(machine.south())) break;
                    face(machine);
                    if (wait++==0) {
                        swing();
                        staff.level().playSound(null,machine,product==Napuli.CAFE?SoundEvents.BREWING_STAND_BREW:SoundEvents.FIRE_AMBIENT,SoundSource.BLOCKS,.7f,1.3f);
                    }
                    if (wait>=36) {
                        staff.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(product));
                        wait=0;
                        phase++;
                    }
                }
                case 4 -> {
                    if (table && !route(seat.cover().below().south())) break;
                    face(place);
                    if (guest.blockPosition().distSqr(place)>2) return true;
                    if (wait++<15) break;
                    if (table && product==Napuli.CAFE && setting==null) {
                        var pos=seat.cover();
                        if (!staff.level().getBlockState(pos).is(RealInteriors.own("kit_tavola",Direction.NORTH).getBlock())) return true;
                        setting=pos;
                        staff.level().setBlock(setting,RealDecor.get("espresso_servito"),2);
                        staff.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                        swing();
                        wait=0;
                        phase=6;
                        break;
                    }
                    if (setting!=null) staff.level().setBlock(setting,RealDecor.get("piattino_bar"),2);
                    swing();
                    var cup=new ItemStack(product);
                    if (guest instanceof ServerPlayer p) {
                        if (NapoliStreet.cash(p)<total(table)) return true;
                        int paid=total(table);
                        NapoliStreet.credit(p,-paid,"purchase");
                        WorkEconomy.revenue(city,Math.max(1,paid/4));
                        if (table && cover(shop)>0) cup.finishUsingItem(p.level(),p);
                        else if (!p.addItem(cup)) p.spawnAtLocation(p.level(),cup);
                        p.sendOverlayMessage(Component.literal("Servito!  -"+paid+" \u20ac"));
                    } else guest.setItemInHand(InteractionHand.MAIN_HAND,cup);
                    staff.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                    staff.level().playSound(null,place,SoundEvents.ITEM_PICKUP,SoundSource.BLOCKS,.6f,1.1f);
                    delivered=true;
                    wait=0;
                    phase++;
                }
                case 6 -> {
                    // Let the cup rest before the customer reaches for it.
                    face(setting);
                    if (++wait>=35) phase=4;
                }
                case 5 -> {
                    if (guest instanceof ServerPlayer) return setting==null || ++wait>20;
                    if (++wait==10) guest.startUsingItem(InteractionHand.MAIN_HAND);
                    // End the sip before vanilla replaces the espresso with a glass bottle.
                    if (product==Napuli.CAFE && wait==22) guest.stopUsingItem();
                    if (product==Napuli.CAFE && wait==30) {
                        guest.stopUsingItem();
                        guest.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                        if (setting!=null) staff.level().setBlock(setting,RealDecor.get("espresso_servito"),2);
                    }
                    return wait>(setting==null ? 60 : 82);
                }
            }
            return false;
        }
    }
}
