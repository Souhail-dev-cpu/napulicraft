package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class PlayerSafetyRegressionGameTest {
    @GameTest(structure="napuli:police_arena")
    public void oldFamilyKitchenKeepsItsStockAndHasAWalkableStaircase(GameTestHelper h) {
        var city=h.getLevel();
        var base=h.absolutePos(new BlockPos(1,1,1));
        for (int x=0;x<=10;x++) for (int z=0;z<=11;z++) for (int y=-1;y<7;y++) {
            var block = x==0 || x==10 || z==0 || z==11 ? Blocks.BRICKS
                    : y==-1 || y==3 ? Blocks.SPRUCE_PLANKS : Blocks.AIR;
            city.setBlock(base.offset(x,y,z),block.defaultBlockState(),18);
        }
        for (int y=0;y<=4;y++) city.setBlock(base.offset(1,y,1),Blocks.LADDER.defaultBlockState(),18);
        for (int x=1;x<10;x++) {
            if (x==8) continue;
            var block=x==6 ? Blocks.BARREL : x==7 ? NapoliFurniture.SINK : Blocks.OAK_PLANKS;
            city.setBlock(base.offset(x,0,2),block.defaultBlockState(),18);
        }
        city.setBlock(base.offset(7,1,1),NapoliFurniture.TERMOSIFONE.defaultBlockState(),18);
        city.setBlock(base.offset(8,0,3),Blocks.CRAFTING_TABLE.defaultBlockState(),18);
        var pantry=base.offset(6,0,2);
        var stock=(BarrelBlockEntity)city.getBlockEntity(pantry);
        stock.setItem(0,new ItemStack(Items.BREAD,3));
        FamilyResidence.furnish(city,base);
        FamilyResidence.furnish(city,base);
        h.assertTrue(city.getBlockEntity(pantry)==stock && stock.getItem(0).getCount()==3,"Food stays in the original barrel");
        var kitchen=base.offset(6,0,3);
        var bedroom=base.offset(5,4,5);
        h.assertTrue(PlayerNavigator.walking(city,kitchen,bedroom,1024).reached()
                && PlayerNavigator.walking(city,bedroom,kitchen,1024).reached(),"The staircase works both ways after upgrading");
        h.succeed();
    }

    @GameTest public void parentsEatWhenThePlayerIsCalledHome(GameTestHelper h) {
        for (int time : List.of(Situazioni.LUNCH,Situazioni.DINNER)) for (int parent=0;parent<2;parent++) {
            h.assertTrue(NapoliHouseholds.familyActivity(parent,time)==NapoliHouseholds.Activity.EAT
                    && NapoliHouseholds.familyActivity(parent,time+Situazioni.RETURN_TICKS-1)==NapoliHouseholds.Activity.EAT,
                    "Both parents stay at the table during the invitation");
        }
        h.succeed();
    }

    @GameTest public void familyCupboardsFollowTheReservationAcrossBothFloors(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h,2,players -> {
            var city=h.getLevel();
            var original=city.getAttachedOrElse(StarterHomes.FAMILIES,Map.of());
            var child=players.getFirst();
            var neighbour=players.getLast();
            var family=NapoliMergellina.familyHome();
            var second=NapoliMergellina.allHouses().stream().filter(l -> l.price()==0 && !l.equals(family)).findFirst().orElseThrow();
            try {
                city.setAttached(StarterHomes.FAMILIES,Map.of(family.id(),child.getUUID(),second.id(),neighbour.getUUID()));
                for (var point : List.of(family.inside(),family.inside().above(4))) {
                    h.assertTrue(CityProperty.storageAllowed(child,point),"The family reservation grants access to the cupboards");
                    h.assertTrue(!CityProperty.storageAllowed(neighbour,point),"Another family's key is not valid here");
                }
                h.assertTrue(!CityProperty.storageAllowed(child,second.inside()),"Family access is limited to the assigned address");
                StarterHomes.release(child);
                h.assertTrue(!CityProperty.storageAllowed(child,family.inside()),"Moving out revokes access, including Casa del Sole");
            } finally { city.setAttached(StarterHomes.FAMILIES,original); }
        });
        h.succeed();
    }

    @GameTest public void losingStoragePermissionClosesTheOpenContainerImmediately(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h,2,players->{
            try(var fixture=new HomeFixture(h,players)) {
                var guest=players.get(1);fixture.invite(guest);
                HomePermissions.put(fixture.city,fixture.home.id(),guest.getUUID(),new HomePermissions.Grant(players.getFirst().getUUID(),"roommate",true,true,true));
                fixture.open(guest);
                HomePermissions.put(fixture.city,fixture.home.id(),guest.getUUID(),new HomePermissions.Grant(players.getFirst().getUUID(),"roommate",true,true,false));
                h.assertTrue(!HomePermissions.allows(guest,fixture.home,HomePermissions.Capability.STORAGE),"The new grant denies storage");
                h.assertTrue(guest.containerMenu==guest.inventoryMenu,"The old container id becomes invalid before another click can run");
                h.assertTrue(fixture.barrel.getItem(0).getCount()==3&&guest.inventoryMenu.getCarried().isEmpty(),"Revocation leaves all protected diamonds in their container");
            }
        });h.succeed();
    }

    @GameTest public void revokingALegacyInvitationClosesItsOpenContainer(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h,2,players->{
            try(var fixture=new HomeFixture(h,players)) {
                var guest=players.get(1);fixture.invite(guest);
                fixture.city.setAttached(HomePermissions.GRANTS,Map.of());
                h.assertTrue(HomePermissions.allows(guest,fixture.home,HomePermissions.Capability.STORAGE),"A legacy invitation has its original rights");
                fixture.open(guest);
                h.assertTrue(HouseGuests.revoke(fixture.city,fixture.home.id(),players.getFirst().getUUID(),guest.getUUID()),"The owner revokes the actual invitation");
                h.assertTrue(guest.containerMenu==guest.inventoryMenu&&!HouseGuests.invited(fixture.city,fixture.home.id(),guest.getUUID()),"Legacy grants cannot keep a revoked storage session open");
            }
        });h.succeed();
    }

    @GameTest public void clearingHouseAccessClosesAffectedSessionsAndLeavesOtherPlayersAlone(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h,3,players->{
            try(var fixture=new HomeFixture(h,players)) {
                var owner=players.getFirst();var guest=players.get(1);var stranger=players.get(2);fixture.invite(guest);
                HomePermissions.put(fixture.city,fixture.home.id(),guest.getUUID(),new HomePermissions.Grant(owner.getUUID(),"roommate",true,true,true));
                fixture.open(owner);fixture.open(guest);
                stranger.openMenu(new SimpleMenuProvider((id,inventory,player)->ChestMenu.threeRows(id,inventory,new SimpleContainer(27)),Component.literal("Public storage")));
                var publicMenu=stranger.containerMenu;
                HouseGuests.clear(fixture.city,fixture.home.id());
                h.assertTrue(owner.containerMenu==owner.inventoryMenu&&guest.containerMenu==guest.inventoryMenu,"Ownership changes close the old owner's and guests' sessions before rights are cleared");
                h.assertTrue(stranger.containerMenu==publicMenu&&publicMenu!=stranger.inventoryMenu,"An unrelated player's inventory session stays open");
            }
        });h.succeed();
    }

    @GameTest public void addingPermissionKeepsAnAlreadyAuthorizedContainerOpen(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h,2,players->{
            try(var fixture=new HomeFixture(h,players)) {
                var guest=players.get(1);fixture.invite(guest);
                var owner=players.getFirst().getUUID();
                HomePermissions.put(fixture.city,fixture.home.id(),guest.getUUID(),new HomePermissions.Grant(owner,"roommate",true,false,true));
                fixture.open(guest);var menu=guest.containerMenu;
                HomePermissions.put(fixture.city,fixture.home.id(),guest.getUUID(),new HomePermissions.Grant(owner,"roommate",true,true,true));
                h.assertTrue(guest.containerMenu==menu,"Adding appliance rights does not interrupt an authorized storage session");
            }
        });h.succeed();
    }

    @GameTest public void houseSalesRejectWalletOverflowWithoutChangingOwnershipOrAccounts(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h,1,players->{
            var p=players.getFirst();var city=p.level();var home=NapoliMergellina.PROPERTIES.getFirst();
            var owners=city.getAttachedOrElse(NapoliProperties.OWNERS,Map.of());var accounts=city.getAttachedOrElse(CityHousingFinance.ACCOUNTS,Map.of());
            var grants=city.getAttachedOrElse(HomePermissions.GRANTS,Map.of());var invites=city.getAttachedOrElse(HouseGuests.INVITATIONS,Map.of());
            try {
                int price=home.price()*80/100;var at=home.sign();p.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
                for(int room:new int[]{0,price-1,price}) {
                    city.setAttached(NapoliProperties.OWNERS,Map.of(home.id(),p.getUUID()));CityHousingFinance.ownOutright(city,home.id(),p.getUUID());
                    var account=city.getAttachedOrElse(CityHousingFinance.ACCOUNTS,Map.of()).get(home.id());
                    cash(p,NapoliStreet.MAX_CASH-room);var history=p.getAttachedOrElse(PlayerLedger.HISTORY,List.of());
                    int result=CityHousingFinance.sell(p,home.id());
                    if(room<price) {
                        h.assertTrue(result==0&&p.getUUID().equals(NapoliProperties.owner(city,home)),"An overflowing sale keeps the house owned by the seller");
                        h.assertTrue(account.equals(city.getAttachedOrElse(CityHousingFinance.ACCOUNTS,Map.of()).get(home.id()))&&p.getAttachedOrElse(PlayerLedger.HISTORY,List.of()).equals(history),"Rejected sales preserve the account and wallet history");
                    } else h.assertTrue(result==1&&NapoliStreet.cash(p)==NapoliStreet.MAX_CASH&&NapoliProperties.owner(city,home)==null,"An exact-fit sale transfers ownership and credits every euro");
                }
            } finally {city.setAttached(NapoliProperties.OWNERS,owners);city.setAttached(CityHousingFinance.ACCOUNTS,accounts);city.setAttached(HomePermissions.GRANTS,grants);city.setAttached(HouseGuests.INVITATIONS,invites);}
        });h.succeed();
    }

    @GameTest public void wagesPreserveTheFundUntilTheWholePaymentFits(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h,1,players->{
            var p=players.getFirst();var city=p.level();var saved=city.getAttached(WorkEconomy.FUND);
            try {
                city.setAttached(WorkEconomy.FUND,100);
                for(int room:new int[]{0,12}) {
                    cash(p,NapoliStreet.MAX_CASH-room);var history=p.getAttachedOrElse(PlayerLedger.HISTORY,List.of());
                    h.assertTrue(!WorkEconomy.wage(p,13)&&WorkEconomy.fund(city)==100&&NapoliStreet.cash(p)==NapoliStreet.MAX_CASH-room,"A rejected wage changes neither the fund nor the wallet");
                    h.assertTrue(p.getAttachedOrElse(PlayerLedger.HISTORY,List.of()).equals(history),"Rejected wages do not record fictitious income");
                }
                cash(p,NapoliStreet.MAX_CASH-13);
                h.assertTrue(WorkEconomy.wage(p,13)&&NapoliStreet.cash(p)==NapoliStreet.MAX_CASH&&WorkEconomy.fund(city)==87,"Retrying with enough capacity pays the entire original wage");
                cash(p,100);city.setAttached(WorkEconomy.FUND,12);
                h.assertTrue(!WorkEconomy.wage(p,13)&&NapoliStreet.cash(p)==100&&WorkEconomy.fund(city)==12,"Insufficient municipal funds still reject payment without side effects");
            } finally {if(saved==null)city.removeAttached(WorkEconomy.FUND);else city.setAttached(WorkEconomy.FUND,saved);}
        });h.succeed();
    }

    private static void cash(ServerPlayer player,int value){NapoliStreet.credit(player,value-NapoliStreet.cash(player));}
    private static final class HomeFixture implements AutoCloseable {
        final ServerLevel city;final List<ServerPlayer> players;final NapoliMergellina.House home=NapoliMergellina.PROPERTIES.getFirst();
        final Map<String,UUID> owners;final Map<String,HomePermissions.Grant> grants;final Map<String,List<HouseGuests.Invitation>> invitations;
        final net.minecraft.core.BlockPos position;final BlockState original;final BarrelBlockEntity barrel;
        HomeFixture(GameTestHelper h,List<ServerPlayer> players) {
            this.players=players;city=h.getLevel();owners=city.getAttachedOrElse(NapoliProperties.OWNERS,Map.of());grants=city.getAttachedOrElse(HomePermissions.GRANTS,Map.of());invitations=city.getAttachedOrElse(HouseGuests.INVITATIONS,Map.of());
            position=home.inside().above(12);city.getChunkAt(position);original=city.getBlockState(position);
            h.assertTrue(city.getBlockEntity(position)==null,"The temporary container cannot overwrite an existing inventory");
            city.setBlock(position,Blocks.BARREL.defaultBlockState(),18);barrel=(BarrelBlockEntity)city.getBlockEntity(position);barrel.setItem(0,new ItemStack(Items.DIAMOND,3));
            var all=new HashMap<>(owners);all.put(home.id(),players.getFirst().getUUID());city.setAttached(NapoliProperties.OWNERS,Map.copyOf(all));
        }
        void invite(ServerPlayer guest){if(!HouseGuests.grant(city,home.id(),players.getFirst().getUUID(),guest))throw new AssertionError("The fixture owner must be able to invite a guest");}
        void open(ServerPlayer player){player.snapTo(position.getX()+.5,position.getY(),position.getZ()+1.5,0,0);if(player.openMenu(barrel).isEmpty())throw new AssertionError("The real barrel menu must open");}
        @Override public void close(){for(var p:players)if(p.containerMenu!=p.inventoryMenu)p.closeContainer();city.setBlock(position,original,18);city.setAttached(NapoliProperties.OWNERS,owners);city.setAttached(HomePermissions.GRANTS,grants);city.setAttached(HouseGuests.INVITATIONS,invitations);}
    }
}
