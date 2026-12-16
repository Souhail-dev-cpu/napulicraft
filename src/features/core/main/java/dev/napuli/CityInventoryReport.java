package dev.napuli;

import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.core.registries.BuiltInRegistries;

/** Operator-requested snapshot of the installed registries. No world scan or chunk loads. */
final class CityInventoryReport {
    static Path write() throws IOException {
        var lines=new ArrayList<String>();
        for(var id:BuiltInRegistries.BLOCK.keySet())if(id.getNamespace().equals("napuli"))lines.add("blocco\t"+id);
        for(var id:BuiltInRegistries.ITEM.keySet())if(id.getNamespace().equals("napuli"))lines.add("oggetto\t"+id);
        for(var role:NapoliResident.Role.values())lines.add("npc\t"+role.id()+"\t"+role.variants()+" aspetti");
        for(var p:NapoliAtlas.PLACES)lines.add("luogo\t"+p.id()+"\t"+p.name()+"\t"+p.district()+"\t"+p.x()+"\t"+p.z());
        for(var d:DistrictLife.districts())lines.add("bottega\t"+d.id()+"\t"+d.business().entrance().getX()+"\t"+d.business().entrance().getZ());
        for(var p:CityResourceMarket.catalog().values())lines.add("merce\t"+p.id()+"\t"+p.department().label+"\t"+p.base());
        for(int i=0;i<CityJobCatalogue.size();i++){
            var job=CityJobCatalogue.at(i);
            lines.add("lavoro\t"+job.id()+"\t"+job.base().name()+"\t"+job.label());
        }
        lines.sort(Comparator.naturalOrder());
        Path dir=Path.of("napulicraft","reports");Files.createDirectories(dir);
        Path dest=dir.resolve("catalogo.tsv"),temp=Files.createTempFile(dir,"catalogo-",".tmp");
        try {
            Files.write(temp,lines);
            try{Files.move(temp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
        return dest;
    }
    private CityInventoryReport(){}
}
