package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;

/** Only shops near a player update. The three physical rows also store animation progress across saves. */
final class ShopHours {
    private ShopHours() {}
    private static final String[] ROWS = {"saracinesca_base","saracinesca_telo","saracinesca_testa"};
    private static final Map<BlockPos, NapoliResident> clerks = new HashMap<>();
    private static final Map<BlockPos, List<BlockPos>> homes = new LinkedHashMap<>(128,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<BlockPos,List<BlockPos>> eldest) {
            return size()>2048;
        }
    };

    record Front(BlockPos street, Direction out, String kind, String name, int drop) {
        Front(BlockPos street, Direction out, String kind, String name) { this(street, out, kind, name, 0); }
        NapoliResident.Staff uniform(){
            var title=name.toLowerCase(java.util.Locale.ROOT);
            if(title.contains("kebab") || title.contains("kebap")) return NapoliResident.Staff.KEBAB;
            return switch(kind){
                case "bar" -> NapoliResident.Staff.BARISTA;
                case "ristorante" -> NapoliResident.Staff.CUOCO;
                case "pizzeria" -> NapoliResident.Staff.PIZZAIOLO;
                case "friggitoria" -> NapoliResident.Staff.FRIGGITORE;
                default -> NapoliResident.Staff.NONE;
            };
        }
        BlockPos door() { return street.relative(out.getOpposite()).below(drop); }
        BlockPos inside() { return door().relative(out.getOpposite()); }
        boolean open(long time) { return isOpen(kind,time); }
        boolean trading(ServerLevel city) {
            if (open(NapoliBroadcast.time(city))) return true;
            var shop=Registry.BY_STREET.get(RealPlaces.key(street.getX(),street.getZ()));
            if (shop==null || !shop.id().startsWith("atlas_shop_")) return false;
            for (var district:DistrictLife.districts())
                if (district.business().equals(shop)) return DistrictShops.staff(city,district)!=null;
            return false;
        }
        boolean outside(BlockPos pos) {
            return (pos.getX()-street.getX())*out.getStepX() + (pos.getZ()-street.getZ())*out.getStepZ() >= 0;
        }
    }

    static boolean isOpen(String kind, long time) {
        int hour = (int)((Math.floorMod(time,24000L) / 1000 + 6) % 24);
        return switch (kind) {
            case "pizzeria","ristorante","friggitoria" -> hour >= 11;
            case "bar" -> hour >= 7 && hour < 23;
            case "ufficio" -> hour >= 8 && hour < 18;
            default -> hour >= 8 && hour < 20;
        };
    }

    static Front front(RealMap.Item item) {
        var map = RealMap.get();
        var out = RealNaplesGenerator.dir(item.facing());
        var b = map.building(item.x() - out.getStepX(), item.z() - out.getStepZ());
        int y = RealNaplesGenerator.SEA + map.ground(item.x(), item.z());
        int drop = b == null ? 0 : y - RealShops.floor(y, RealShops.ceiling(b));
        return new Front(new BlockPos(item.x(), y + 1, item.z()), out, item.kind(), name(item), drop);
    }
    /** some offices have a trade the map did not know */
    static String name(RealMap.Item item) {
        var office = item.kind().equals("ufficio") ? Uffici.at(item.x(), item.z()) : null;
        return office == null ? item.text() : office.name();
    }

    static Front business(RealPlaces.Shop shop) {
        var p = shop.street();
        for (var item : RealMap.get().shops(p.getX()>>4,p.getZ()>>4))
            if (item.x()==p.getX() && item.z()==p.getZ()) return front(item);
        return null;
    }

    private static final class Registry {
        static final Map<BlockPos,RealPlaces.Shop> BY_COUNTER = new HashMap<>();
        static final Map<Long,RealPlaces.Shop> BY_STREET = new HashMap<>();
        static {
            for (var shop : RealPlaces.businesses()) {
                BY_COUNTER.put(shop.counter(),shop);
                BY_STREET.put(RealPlaces.key(shop.street().getX(),shop.street().getZ()),shop);
            }
        }
    }

    static Front post(BlockPos at) {
        var shop=Registry.BY_COUNTER.get(at);
        return shop==null ? null : business(shop);
    }

    static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { clerks.clear(); homes.clear(); ShopVisit.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount()%8 != 0) return;
            var city = server.getLevel(NapoliMap.LEVEL);
            if (city != null && !city.players().isEmpty()) update(city);
        });
    }

    private static void update(ServerLevel city) {
        clerks.values().removeIf(n -> !n.isAlive() || n.level()!=city);
        var visited = new HashSet<Long>();
        for (var player : city.players()) {
            var p = player.blockPosition();
            for (int x=(p.getX()-48)>>4; x<=(p.getX()+48)>>4; x++)
                for (int z=(p.getZ()-48)>>4; z<=(p.getZ()+48)>>4; z++) {
                    if (!visited.add(RealPlaces.key(x,z)) || !city.hasChunkAt(new BlockPos(x<<4,p.getY(),z<<4))) continue;
                    for (var item : RealMap.get().shops(x,z)) {
                        var f = front(item);
                        if (!city.hasChunkAt(f.door()) || !city.hasChunkAt(f.inside())) continue;
                        var bottom = city.getBlockState(f.door());
                        if (!bottom.equals(RealFacadeBlock.WAY) && !bottom.is(RealDecor.get(ROWS[0]).getBlock())) continue;
                        NapoliResident clerk = clerks.get(f.street);
                        var shop = Registry.BY_STREET.get(RealPlaces.key(item.x(),item.z()));
                        if (shop != null) {
                            for (var n : city.getEntitiesOfClass(NapoliResident.class,new AABB(f.street).inflate(12),
                                    n -> n.returnPost().equals(shop.counter()) || n.blockPosition().distSqr(shop.counter())<=4 && n.role().civic())) {
                                clerk = n;
                                break;
                            }
                        }
                        boolean open = f.trading(city);
                        if (open && shop == null && clerk == null && clerks.size()<Math.min(48,16*city.players().size())
                                && city.players().stream().anyMatch(pl -> pl.blockPosition().distSqr(f.street)<36*36)
                                && NapoliResidentHomes.walkable(city,f.inside()) && bottom.equals(RealFacadeBlock.WAY)) {
                            clerk = NapoliResident.create(city,NapoliResident.Role.PASSERBY,f.inside(),f.out.toYRot());
                            clerk.shopFront = f;
                            clerk.staff(f.uniform());
                            clerk.setUUID(UUID.nameUUIDFromBytes(("napuli:shop:"+item.x()+":"+item.z()).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                            int seed = Objects.hash(item.x(),item.z(),item.text());
                            clerk.setEmploymentAppearance(clerk.role(),Math.floorMod(seed,clerk.role().variants()));
                            clerk.setCustomName(Component.literal(f.name));
                            if (city.addFreshEntity(clerk)) clerks.put(f.street,clerk);
                        }
                        if (open && bottom.equals(RealFacadeBlock.WAY)
                                && city.getBlockState(f.door().above(2)).is(RealDecor.get("saracinesca_aperta").getBlock()))
                            ShopVisit.invite(city,f,false);
                        if (!open && clerk != null && !f.outside(clerk.blockPosition()) && clerk.blockPosition().distSqr(f.street)<100) {
                            if (!clerk.role().civic()) CityDomestic.move(clerk,f.street.relative(f.out));
                            continue;
                        }

                        if (!open && occupied(city,f)) {
                            step(city,f,true);
                            continue;
                        }
                        if (step(city,f,open) && clerk!=null && clerk.blockPosition().distSqr(f.street)<16) {
                            clerk.getLookControl().setLookAt(f.door().getX()+.5,f.door().getY()+1.5,f.door().getZ()+.5);
                            clerk.swing(InteractionHand.MAIN_HAND,net.minecraft.world.item.component.SwingAnimation.DEFAULT,true);
                        }
                    }
                }
        }
    }

    static boolean occupied(ServerLevel city, Front f) {
        if (ShopVisit.inside(f)) return true;
        var door = f.door();
        if (!city.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(door).expandTowards(0,2,0),
                n -> n.isAlive() && !n.isSpectator()).isEmpty()) return true;
        for (var p : city.players()) {
            if (p.isSpectator() || f.outside(p.blockPosition())) continue;
            var delta = p.blockPosition().subtract(door);
            int side = delta.getX()*f.out.getStepZ()-delta.getZ()*f.out.getStepX();
            int depth = -delta.getX()*f.out.getStepX()-delta.getZ()*f.out.getStepZ();
            if (Math.abs(side)<=3 && depth<=12 && Math.abs(delta.getY())<=2) return true;
        }
        return false;
    }

    static boolean step(ServerLevel city, Front f, boolean open) {
        var door = f.door();
        var cap = RealDecor.get("saracinesca_aperta",f.out);
        for (int i=0;i<3;i++) {
            var s=city.getBlockState(door.above(i));
            if (!s.equals(RealFacadeBlock.WAY) && !(i==2 && s.equals(cap))
                    && !s.equals(RealDecor.get(ROWS[i],f.out))) return false;
        }
        for (int j=0;j<3;j++) {
            int i=open?j:2-j;
            var at=door.above(i);
            var wanted=open?(i==2?cap:RealFacadeBlock.WAY):RealDecor.get(ROWS[i],f.out);
            if (city.getBlockState(at).equals(wanted)) continue;
            boolean firstCap = open && i==2 && city.getBlockState(at).equals(RealFacadeBlock.WAY);
            city.setBlock(at,wanted,2);
            if (!firstCap) city.playSound(null,at.getX()+.5,at.getY(),at.getZ()+.5,
                    open?SoundEvents.IRON_TRAPDOOR_OPEN:SoundEvents.IRON_TRAPDOOR_CLOSE,SoundSource.BLOCKS,.55f,.65f+j*.14f);
            return true;
        }
        return false;
    }

    // Pick a stable residential entrance in the same neighbourhood, without loading distant chunks.
    static BlockPos home(Front f) { return nearbyHome(f.street,0); }

    static BlockPos nearbyHome(BlockPos post, int variant) {
        var addresses = homes.computeIfAbsent(post.immutable(), street -> {
            var map=RealMap.get();
            var options=new ArrayList<BlockPos>();
            for (int r=4;r<=72 && options.size()<8;r++)
                for (int dx=-r;dx<=r;dx++) for (int dz=-r;dz<=r;dz+=Math.abs(dx)==r?1:2*r) {
                    int x=street.getX()+dx,z=street.getZ()+dz;
                    if (map.wall(x,z)!=RealMap.DOOR) continue;
                    var b=map.building(x,z);
                    if (b.kind()!=0 || b.use()!=RealMap.HOME || !RealLandmarks.plainFront(b)) continue;
                    var out=RealNaplesGenerator.dir(map.facing(x,z));
                    var door=new BlockPos(x,RealNaplesGenerator.SEA+b.base()+1,z);
                    var outside=door.relative(out);
                    if (map.buildingId(outside.getX(),outside.getZ())!=0 ||
                            map.ground(outside.getX(),outside.getZ())!=b.base()) continue;
                    var in=door.relative(out.getOpposite());
                    if (map.buildingId(in.getX(),in.getZ())==map.buildingId(x,z) && map.wall(in.getX(),in.getZ())==0)
                        options.add(in);
                }
            if (options.isEmpty()) options.add(CityLivingHomes.PUBLIC_HOMES.stream()
                    .min(Comparator.comparingDouble(h -> h.inside().distSqr(street))).orElseThrow().inside());
            return List.copyOf(options);
        });
        int seed=Objects.hash(post.getX(),post.getZ(),variant);
        return addresses.get(Math.floorMod(seed,addresses.size()));
    }

    static boolean commute(NapoliResident npc, ServerLevel city) {
        var f=npc.shopFront;
        if (f==null) return false;
        if ((npc.tickCount+npc.getId())%16!=0) return true;
        if (city.players().stream().noneMatch(p->p.distanceToSqr(npc)<88*88) && ResidentArrival.unobserved(city,npc.blockPosition())) {
            npc.discard();
            return true;
        }
        boolean open=f.open(NapoliBroadcast.time(city));
        BlockPos target;
        if (open) {
            var back=f.inside().relative(f.out.getOpposite());
            target=NapoliResidentHomes.walkable(city,back) ? back : f.inside();
            if (target.distToCenterSqr(npc.position()) > 1.6) {
                npc.setActivity(NapoliHouseholds.Activity.COMMUTE);
                CityDomestic.move(npc,RealWay.step(npc.blockPosition(),target));
            } else npc.setActivity(NapoliHouseholds.Activity.WORK);
            return true;
        }
        else if (!f.outside(npc.blockPosition()) && npc.blockPosition().distSqr(f.street)<9)
            target=f.street.relative(f.out);
        else if (city.hasChunkAt(f.door()) && !city.getBlockState(f.door()).is(RealDecor.get(ROWS[0]).getBlock())
                && npc.blockPosition().distSqr(f.street)<9) target=f.street.relative(f.out);
        else target=home(f);
        if (!target.equals(f.street.relative(f.out)) && npc.blockPosition().distSqr(target)<=1) {
            npc.getNavigation().stop();
            npc.setActivity(NapoliHouseholds.Activity.REST);
            return true;
        }
        npc.setActivity(NapoliHouseholds.Activity.COMMUTE);
        if (target.equals(f.street.relative(f.out))) {
            // Clear the entire doorway before waiting for the shutter to descend.
            npc.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,1.05);
        } else CityDomestic.move(npc,RealWay.step(npc.blockPosition(),target));
        return true;
    }
}
