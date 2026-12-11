package dev.napuli;

import java.util.LinkedHashSet;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** Loaded Napulicraft entities queried by city ticks, scoped to their current level. */
final class CityEntities {
    private static final AttachmentType<Loaded> LOADED=AttachmentRegistry.create(Napuli.id("city_loaded_entities"));

    private static final class Loaded {
        final Set<NapoliResident> residents=new LinkedHashSet<>();
        final Set<Entity> vehicles=new LinkedHashSet<>();
    }

    static Iterable<NapoliResident> residents(ServerLevel level){
        var loaded=level.getAttached(LOADED);
        return loaded==null?Set.of():loaded.residents;
    }

    static Iterable<Entity> vehicles(ServerLevel level){
        var loaded=level.getAttached(LOADED);
        return loaded==null?Set.of():loaded.vehicles;
    }

    static void register(){
        ServerEntityEvents.ENTITY_LOAD.register((entity,level)->{
            if(entity instanceof NapoliResident resident)
                level.getAttachedOrCreate(LOADED,Loaded::new).residents.add(resident);
            else if(RoadTraffic.vehicle(entity))
                level.getAttachedOrCreate(LOADED,Loaded::new).vehicles.add(entity);
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,level)->{
            var loaded=level.getAttached(LOADED);
            if(loaded==null)return;
            if(entity instanceof NapoliResident resident)loaded.residents.remove(resident);
            else if(RoadTraffic.vehicle(entity))loaded.vehicles.remove(entity);
        });
    }

    private CityEntities(){}
}
