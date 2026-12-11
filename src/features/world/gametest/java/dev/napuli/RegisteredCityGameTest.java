package dev.napuli;

import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public final class RegisteredCityGameTest {
    @GameTest public void buildingRegistrationIsReadOnlyAndPersistent(GameTestHelper h){
        var city=h.getLevel();var entry=h.absolutePos(new BlockPos(2,2,2));
        city.setBlockAndUpdate(entry.below(),Blocks.STONE_BRICKS.defaultBlockState());
        var original=city.getBlockState(entry.below());
        String id="auditoria_test";
        try{
            h.assertTrue(CityPlaces.insert(city,id,CityPlaces.Type.DISCOTECA,"Sala di prova",entry,entry,entry.offset(3,3,3)),"A walkable existing room can be registered");
            h.assertTrue(!CityPlaces.insert(city,id,CityPlaces.Type.CASA,"Casa",entry,entry,entry.offset(2,2,2)),"A duplicate ID cannot change the room");
            h.assertTrue(!CityPlaces.insert(city,"fuori",CityPlaces.Type.STRADA,"Strada",entry,entry.east(),entry.east(3)),"The entrance must lie inside the room");
            var place=CityPlaces.find(city,id);
            var roundtrip=CityPlaces.Place.CODEC.parse(JsonOps.INSTANCE,CityPlaces.Place.CODEC.encodeStart(JsonOps.INSTANCE,place).getOrThrow()).getOrThrow();
            h.assertTrue(place.equals(roundtrip)&&city.getBlockState(entry.below()).equals(original),"Storage preserves the site without rewriting blocks");
        }finally{CityPlaces.remove(city,id);}
        h.assertTrue(CityPlaces.find(city,id)==null&&city.getBlockState(entry.below()).equals(original),"Removing a marker leaves the room intact");
        h.succeed();
    }

    @GameTest public void reserveProvidesStableProfilesWithoutTouchingTheCensus(GameTestHelper h){
        var city=h.getLevel();var before=NapoliCivicLife.census(city);
        int limit = CityPopulationReserve.limit();
        var candidate = CityPopulationReserve.candidate(city, limit);
        h.assertTrue(candidate != null && candidate.equals(CityPopulationReserve.candidate(city, limit)),
                "The last configured virtual resident is addressable and deterministic");
        h.assertTrue(!candidate.id().equals(CityPopulationReserve.candidate(city, limit - 1).id()),
                "Adjacent profiles have separate identities");
        h.assertTrue(CityPopulationReserve.candidate(city, limit + 1) == null && NapoliCivicLife.census(city) == before,
                "Looking up a profile neither changes the census nor loads residents");
        h.succeed();
    }

    @GameTest public void marketOrdersChargeOnlyOnceOnCollection(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,2,players->{
            var player=players.getFirst();var visitor=players.getLast();
            var city=player.level();var time=city.getOverworldClockTime();
            var entry=h.absolutePos(new BlockPos(2,2,2));var floor=city.getBlockState(entry.below());
            String id="pietra_prova_test";
            try{
                city.setBlockAndUpdate(entry.below(),Blocks.STONE.defaultBlockState());
                player.snapTo(entry.getX()+.5,entry.getY(),entry.getZ()+.5,0,0);
                visitor.snapTo(entry.getX()+1.5,entry.getY(),entry.getZ()+.5,0,0);
                player.setGameMode(GameType.SURVIVAL);
                city.getServer().getCommands().performPrefixedCommand(city.getServer().createCommandSourceStack().withLevel(city),"time set 1000");
                h.assertTrue(CityPlaces.insert(city,id,CityPlaces.Type.NEGOZIO,"Materiali di prova",entry,entry,entry.offset(2,3,2)),"A materials counter is registered in the city");
                var place=CityPlaces.find(city,id);
                h.assertTrue(player.isAlive()&&place.contains(player.blockPosition()),"The player is alive at the registered counter: "+player.blockPosition());
                h.assertTrue(CityLifeConfig.settings.marketEnabled&&NapoliBroadcast.time(city)<17000,"The market is open in this fixture: "+NapoliBroadcast.time(city));
                h.assertTrue(CityMarket.products().stream().anyMatch(product->product.id().equals("minecraft:stone")&&product.sector()==CityMarket.Sector.EDILIZIA),"Stone belongs to the building materials sector");
                player.getInventory().clearContent();
                int balance=NapoliStreet.cash(player);
                h.assertTrue(CityMarket.tradeAt(player,place,"minecraft:stone",2,"ordina")==1&&NapoliStreet.cash(player)==balance,"A reservation holds stock without charging the wallet");
                h.assertTrue(CityMarket.tradeAt(player,place,"minecraft:stone",1,"ordina")==0,"There can only be one outstanding order");
                h.assertTrue(CityMarket.orderAt(visitor,place,false)==0&&NapoliStreet.cash(player)==balance,"Another connected player cannot collect the reservation");
                CityMarket.orderAt(player,place,false);
                int paid=NapoliStreet.cash(player);
                CityMarket.orderAt(player,place,false);
                h.assertTrue(paid<balance&&NapoliStreet.cash(player)==paid&&WorkResources.count(player,Items.STONE)==2,"Only one collection charges and grants the reserved stack");
                CityMarket.tradeAt(player,place,"minecraft:stone",1,"vendi");
                h.assertTrue(NapoliStreet.cash(player)==paid+1&&WorkResources.count(player,Items.STONE)==1,"Namespaced resale removes the genuine item and pays its value");
            }finally{
                CityPlaces.remove(city,id);city.setBlockAndUpdate(entry.below(),floor);
                city.getServer().getCommands().performPrefixedCommand(city.getServer().createCommandSourceStack().withLevel(city),"time set "+time);
            }
        });
        h.succeed();
    }
}
