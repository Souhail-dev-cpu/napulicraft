package dev.napuli;

import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A single shared sales room per address, generated on first visit. One chunk per shop. */
final class SalesRooms {
    private SalesRooms() {}
    static final ResourceKey<Level> LEVEL=ResourceKey.create(Registries.DIMENSION,Napuli.id("negozi"));
    private static final AttachmentType<BlockPos> STREET=AttachmentRegistry.<BlockPos>builder()
            .persistent(BlockPos.CODEC).buildAndRegister(Napuli.id("shop_return"));

    static BlockPos address(ServerPlayer player) { return player.getAttached(STREET); }

    static void register() {
        CafeService.register();
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register((level,player,pos,state,entity) ->
                level.dimension()!=LEVEL || player.isCreative());
        UseBlockCallback.EVENT.register((player,world,hand,hit) -> {
            if (world.dimension()==LEVEL && !player.isCreative()
                    && player.getItemInHand(hand).getItem() instanceof net.minecraft.world.item.BlockItem) return InteractionResult.FAIL;
            if (hand!=InteractionHand.MAIN_HAND || player.isShiftKeyDown() || player.getItemInHand(hand).getItem() instanceof ScratchCard) return InteractionResult.PASS;
            var at=hit.getBlockPos();
            var state=world.getBlockState(at);
            if (world.dimension()==LEVEL && (state.is(RealInteriors.own("banca_caffe",Direction.NORTH).getBlock())
                    || state.is(RealInteriors.own("tavolo_pizzaiolo",Direction.NORTH).getBlock())
                    || state.is(RealInteriors.own("banca_frittura",Direction.NORTH).getBlock())
                    || state.is(RealDecor.get("fornelli").getBlock())
                    || state.is(RealDecor.get("bancone").getBlock())
                    || state.is(RealDecor.get("bancone_vetrina").getBlock()))) {
                if (player instanceof ServerPlayer p) { if (Lotto.counter(p)) Lotto.open(p); else if (!CafeService.menu(p)) exit(p,true); }
                return InteractionResult.SUCCESS;
            }
            if (world.dimension()!=NapoliMap.LEVEL || !state.is(StreetFurniture.BLOCKS.get("insegna_negozio"))
                    && !state.is(RealDecor.get("saracinesca_aperta").getBlock())) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) {
                var sign=world.getBlockEntity(at) instanceof StreetFurniture.Name label ? label.text() : null;
                var shop=find(at,sign);
                if (shop!=null) enter(p,shop);
            }
            return InteractionResult.SUCCESS;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var rooms=server.getLevel(LEVEL);
            if (rooms==null) return;
            for (var p:List.copyOf(rooms.players())) {
                var street=p.getAttached(STREET);
                if (street==null) continue;
                if (server.getTickCount()%40==0) {
                    var shop=find(street,null);
                    var city=server.getLevel(NapoliMap.LEVEL);
                    if (shop!=null && city!=null && shop.trading(city)) ShopVisit.invite(rooms,shop,true);
                }
                var local=p.blockPosition().subtract(origin(street));
                if (local.getZ()<=2 || local.getX()<1 || local.getX()>13 || local.getZ()>13
                        || local.getY()<0 && !CityMovement.isSeat(p.getVehicle()) || local.getY()>3) exit(p,false);
            }
        });
    }

    static ShopHours.Front find(BlockPos at, String sign) {
        ShopHours.Front best=null;
        double distance=Double.MAX_VALUE;
        for (int x=(at.getX()-5)>>4;x<=(at.getX()+5)>>4;x++)
            for (int z=(at.getZ()-5)>>4;z<=(at.getZ()+5)>>4;z++)
                for (var item:RealMap.get().shops(x,z)) {
                    var f=ShopHours.front(item);
                    if (sign==null && (f.door().above(2).equals(at) || f.street().equals(at))) return f;
                    double d=f.street().distSqr(at);
                    if (f.name().equals(sign) && d<distance && d<=50) { best=f; distance=d; }
                }
        return best;
    }

    static BlockPos origin(BlockPos street) {
        return new BlockPos(street.getX()*32,64,street.getZ()*32);
    }

    static boolean enter(ServerPlayer p,ShopHours.Front shop) {
        var city=p.level();
        if (city.dimension()!=NapoliMap.LEVEL || !PrisonCampus.visitor(p) || p.blockPosition().distSqr(shop.street())>81) return false;
        if (!shop.trading(city)) {
            p.sendOverlayMessage(Component.translatable("napuli.shops.closed"));
            return false;
        }
        var rooms=city.getServer().getLevel(LEVEL);
        if (rooms==null) return false;
        var origin=origin(shop.street());
        build(rooms,origin,shop);
        var at=NapoliMap.safeNearby(rooms,origin.offset(7,0,4));
        if (at==null || !p.teleportTo(rooms,at.getX()+.5,at.getY(),at.getZ()+.5,Set.of(),0,0,true)) return false;
        p.setAttached(STREET,shop.street());
        CafeService.open(rooms,shop);
        ShopKeepers.open(rooms,shop);
        p.sendSystemMessage(Component.literal(shop.name()+" - ").append(Component.translatable(CafeService.dining(shop) ? "napuli.shops.cafe" : shop.kind().equals("tabacchi") ? "napuli.shops.lotto" : "napuli.shops.room")));
        return true;
    }

    static boolean exit(ServerPlayer p,boolean counter) {
        var street=p.getAttached(STREET);
        if (street==null || p.level().dimension()!=LEVEL || !PrisonCampus.visitor(p)) return false;
        var city=p.level().getServer().getLevel(NapoliMap.LEVEL);
        if (city==null) return false;
        BlockPos target=street;
        if (counter) for (var shop:RealPlaces.businesses()) {
            if (!shop.street().equals(street)) continue;
            var front=ShopHours.business(shop);
            if (front!=null && front.trading(city)) target=shop.inside();
        }
        var at=NapoliMap.safeNearby(city,target);
        if (at==null) at=NapoliMap.safeNearby(city,NapoliMap.ENTRANCE);
        if (at==null || !p.teleportTo(city,at.getX()+.5,at.getY(),at.getZ()+.5,Set.of(),180,0,true)) return false;
        p.removeAttached(STREET);
        return true;
    }

    private static void build(ServerLevel level,BlockPos o,ShopHours.Front shop) {
        var marker=o.offset(7,-2,7);
        boolean kebab=shop.uniform()==NapoliResident.Staff.KEBAB;
        if (level.getBlockState(marker).is(Blocks.BEDROCK)) {
            ShopInteriors.fit(level,o,shop);
            var old=level.getBlockState(o.offset(8,0,10));
            if(kebab && (old==RealInteriors.own("banca_frittura",Direction.NORTH) || old==RealInteriors.own("banca_caffe",Direction.NORTH)))
                put(level,o,8,0,10,RealDecor.get("bancone",Direction.NORTH));
            return;
        }
        String kind=shop.kind();
        boolean dining=CafeService.dining(shop);
        boolean workshop=kind.equals("officina");
        BlockState floor=dining?RealGround.SCACCHI:workshop?RealGround.CEMENTO:RealGround.PARQUET;
        var trim=switch (kind) {
            case "bar","pizzeria" -> RealNaplesGenerator.s("red_terracotta");
            case "farmacia","fiori" -> RealNaplesGenerator.s("green_terracotta");
            case "abbigliamento","ufficio" -> Blocks.DARK_OAK_PLANKS.defaultBlockState();
            default -> RealNaplesGenerator.s("cyan_terracotta");
        };
        for (int x=0;x<=14;x++) for (int z=0;z<=14;z++) {
            boolean edge=x==0 || x==14 || z==0 || z==14;
            put(level,o,x,-1,z,z==2 && Math.abs(x-7)<2?RealGround.MARMO:floor);
            put(level,o,x,4,z,Blocks.SMOOTH_SANDSTONE.defaultBlockState());
            if (edge) for (int y=0;y<4;y++) {
                boolean exit=z==0 && Math.abs(x-7)<2 && y<3;
                put(level,o,x,y,z,exit?Blocks.DARK_OAK_PLANKS.defaultBlockState():
                        y==0||y==3?trim:RealGround.PARETE);
            }
            if ((x==3||x==7||x==11) && (z==3||z==7||z==11))
                put(level,o,x,3,z,RealDecor.get(dining && x!=7 ? "lampadario" : "plafoniera",Direction.NORTH));
        }
        put(level,o,7,3,0,Blocks.SEA_LANTERN.defaultBlockState());
        for (int x=2;x<=12;x++) {
            var goods=RealShops.goods(kind,x);
            put(level,o,x,0,13,RealDecor.get(goods,Direction.NORTH));
            if (goods.startsWith("scaffale_") && !goods.equals("scaffale_frutta") && !goods.equals("scaffale_fiori")
                    || goods.equals("libreria")) {
                put(level,o,x,1,13,RealDecor.get(goods,Direction.NORTH));
                if (Math.abs(x-7)>1) put(level,o,x,2,13,RealDecor.get(goods,Direction.NORTH));
            }
            if (x!=5 && x!=11) put(level,o,x,0,10,RealDecor.get(dining?"bancone":"bancone_vetrina",Direction.NORTH));
        }
        for (int x:new int[]{1,5,9,13}) for (int y=0;y<4;y++)
            put(level,o,x,y,13,Blocks.DARK_OAK_PLANKS.defaultBlockState());
        for (int x=2;x<=12;x++) put(level,o,x,3,13,Blocks.DARK_OAK_PLANKS.defaultBlockState());
        var plate=StreetFurniture.state("insegna_negozio",0);
        put(level,o,7,2,13,plate);
        if (level.getBlockEntity(o.offset(7,2,13)) instanceof StreetFurniture.Name label) {
            label.with(shop.name()).setChanged();
            level.sendBlockUpdated(o.offset(7,2,13),plate,plate,2);
        }
        for (int x:new int[]{1,13}) {
            put(level,o,x,0,3,RealDecor.get("palma_in_vaso"));
            put(level,o,x,0,10,RealDecor.get("pianta_in_vaso"));
        }
        for (int x=6;x<=8;x++) put(level,o,x,0,3,RealDecor.get("tappeto_rosso"));
        if (dining) {
            String equipment=switch(kind) {
                case "pizzeria" -> "tavolo_pizzaiolo";
                case "friggitoria" -> "banca_frittura";
                default -> "banca_caffe";
            };
            put(level,o,8,0,10,kebab?RealDecor.get("bancone",Direction.NORTH):RealInteriors.own(equipment,Direction.NORTH));
            put(level,o,6,0,10,RealDecor.get("bancone_vetrina",Direction.NORTH));
            put(level,o,10,1,10,RealInteriors.own("kit_tavola",Direction.NORTH));
            put(level,o,2,1,10,RealDecor.get("fiori_in_vaso"));
            if (kind.equals("pizzeria")) put(level,o,12,0,12,RealInteriors.own("forno_legna_portatile",Direction.NORTH));
        }
        put(level,o,3,1,10,RealInteriors.own("kit_scrivania",Direction.SOUTH));
        for (int x:new int[]{3,11}) for (int z:new int[]{4,7}) {
            if (dining) continue;
            if (workshop) {
                put(level,o,x,0,z,RealDecor.get(z==4?"ponte_officina":"banco_lavoro",Direction.NORTH));
            } else if (kind.equals("barbiere") || kind.equals("ufficio")) {
                put(level,o,x,0,z,RealDecor.get(kind.equals("ufficio")?"scrivania":"poltrona_barbiere",Direction.NORTH));
                if (kind.equals("ufficio")) put(level,o,x,1,z,RealInteriors.own("kit_scrivania",Direction.NORTH));
            } else {
                for (int dx=-1;dx<=1;dx++) put(level,o,x+dx,0,z,RealDecor.get(RealShops.goods(kind,x+dx+z),Direction.NORTH));
            }
        }
        for (int z=4;z<=9;z++) {
            if (dining && z%2==0) continue;
            put(level,o,1,0,z,RealDecor.get(RealShops.goods(kind,z),Direction.EAST));
            if (!dining) put(level,o,13,0,z,RealDecor.get(RealShops.goods(kind,z+1),Direction.WEST));
        }
        if (dining) DiningTables.layout(o,level,true);
        ShopInteriors.fit(level,o,shop);
        level.setBlock(marker,Blocks.BEDROCK.defaultBlockState(),2);
    }

    private static void put(ServerLevel level, BlockPos origin,int x,int y,int z,BlockState state) {
        level.setBlock(origin.offset(x,y,z),state,2);
    }
}
