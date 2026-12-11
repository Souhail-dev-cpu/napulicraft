package dev.napuli;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** Registry and map snapshots for operators. File I/O is outside the tick thread. */
final class CityCatalog {
    static int export(CommandSourceStack source){
        var server=source.getServer();
        var city=server.getLevel(NapoliMap.LEVEL);
        var rows=new ArrayList<String>();
        rows.add("categoria\tid\tdescrizione");
        for(var id:BuiltInRegistries.BLOCK.keySet())registryRow(rows,"blocco",id);
        for(var id:BuiltInRegistries.ITEM.keySet())registryRow(rows,"oggetto",id);
        for(var type:NapoliResident.Role.values())row(rows,"npc",type.id(),type.displayName().getString());
        for(String id:CityTradesCatalog.ids()){
            var trade=CityTradesCatalog.trade(id);
            String detail=CityTradeCommands.brief(id).getString();
            if(trade!=null)detail+=" · base "+trade.base().name().toLowerCase(java.util.Locale.ROOT)+" · sede "+trade.base().site.toShortString()
                    +" · materiali "+String.join(" + ",trade.requirements().stream().map(lot->lot.count()+" × "+lot.id()).toList());
            row(rows,"mestiere",id,CityTradeCommands.name(id).getString()+" · "+detail);
        }
        for(var product:CityMarket.products())row(rows,"articolo",product.id(),product.sector()+" · "+product.stack(1).getHoverName().getString());
        for(var place:NapoliAtlas.PLACES)row(rows,"atlante",place.id(),place.name()+" · "+place.arrival().toShortString());
        for(var house:CityLivingHomes.all())row(rows,"abitazione",house.id(),house.address()+" · "+house.entrance().toShortString());
        for(var district:DistrictLife.districts())row(rows,"bottega",district.id(),district.name()+" · "+district.business().entrance().toShortString());
        if(city!=null)for(var place:CityPlaces.list(city))row(rows,"luogo_registrato",place.id(),place.type().id()+" · "+place.name()+" · "+place.entrance().toShortString());
        var path=FabricLoader.getInstance().getGameDir().resolve("napulicraft/reports/catalogo-citta.tsv");
        Util.ioPool().execute(()->{
            try{
                Files.createDirectories(path.getParent());
                Files.write(path,rows);
                server.execute(()->source.sendSuccess(()->Component.literal("Catalogo in napulicraft/reports/catalogo-citta.tsv · "+(rows.size()-1)+" voci."),false));
            }catch(IOException error){
                Napuli.LOGGER.warn("Cannot write the city catalog",error);
                server.execute(()->source.sendFailure(Component.literal("Impossibile scrivere il catalogo. Controlla il log del server.")));
            }
        });
        return 1;
    }

    private static void registryRow(List<String> rows,String category,Identifier id){
        if(id.getNamespace().equals("napuli"))row(rows,category,id.toString(),"");
    }
    private static void row(List<String> rows,String category,String id,String detail){
        rows.add(category+"\t"+id+"\t"+detail.replace('\t',' ').replace('\r',' ').replace('\n',' '));
    }
    private CityCatalog(){}
}
