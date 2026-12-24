package dev.napuli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Worlds saved before the 1:1 city: the people of the old one, their families, homes, jobs, money and football move to the
 * new one the first time the world is opened. Whatever is tied to a spot of the old map (journeys, litter, parcels) starts afresh.
 * The files of the old city are only read, never changed.
 */
final class OldCityMove {
    private OldCityMove() {}
    private static final String OLD = "napuli:napoli", NEW = "napuli:napoli_reale", ATTACHMENTS = "fabric:attachments";
    /** places and chunks of the old map written as plain numbers */
    private static final Set<String> TIED = Set.of("napuli:player_placed_city_blocks", "napuli:street_staff", "napuli:work_trees_cut", "napuli:district_fitted_chunks",
            "napuli:district_extra_homes_v1", "napuli:napoli_built", "napuli:napoli_version", "napuli:roof_repairs_74", "napuli:public_transport_delays", "napuli:public_transport_epoch",
            "napuli:public_transport_passengers", "napuli:neighborhood_repairs", "napuli:citizen_transport_tickets",
            "napuli:demographic_arrivals", "napuli:citizen_journeys", "napuli:citizen_drives",
            "napuli:partenope_pizzeria_lot_checked");

    static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            try { move(server.getWorldPath(LevelResource.ROOT)); }
            catch (IOException | RuntimeException e) { Napuli.LOGGER.error("The people of the old Napoli could not be moved to the new one", e); }
        });
    }

    /** @return the names of the kept records, or null when there was nothing to move */
    static List<String> move(Path world) throws IOException {
        var dimensions = world.resolve("dimensions").resolve("napuli");
        var from = dimensions.resolve("napoli").resolve("data/fabric/attachments.dat");
        var to = dimensions.resolve("napoli_reale").resolve("data/fabric/attachments.dat");
        var marker = to.resolveSibling("napuli-atlas-migrated");
        if (!Files.exists(from) || Files.exists(marker)) return null;
        boolean existing = Files.exists(to);
        var root = NbtIo.readCompressed(from, NbtAccounter.unlimitedHeap());
        var all = root.getCompoundOrEmpty("data").getCompoundOrEmpty(ATTACHMENTS);
        var kept = new ArrayList<String>();
        for (var name : List.copyOf(all.keySet())) if (TIED.contains(name) || hasPosition(all.get(name))) all.remove(name); else kept.add(name);
        // The entity chunks stay in the old dimension. A copied 'spawned' flag would
        // permanently exclude that UUID from both journeys and nearby arrivals.
        for (var person : all.getCompoundOrEmpty("napuli:civic_census").getListOrEmpty("people")) {
            if (person instanceof CompoundTag citizen) citizen.remove("spawned");
        }
        if (existing) {
            // A previous sightseeing visit may already have created Fabric attachments.
            // Never replace a live economy or combine two different populations.
            var target = NbtIo.readCompressed(to, NbtAccounter.unlimitedHeap());
            var data = target.getCompoundOrEmpty("data");
            var current = data.getCompoundOrEmpty(ATTACHMENTS);
            boolean live = current.contains("napuli:property_owners") || kept.stream()
                    .anyMatch(key -> key.startsWith("napuli:") && current.contains(key));
            kept.removeIf(key -> live || !key.startsWith("napuli:") || current.contains(key));
            for (var key : kept) current.put(key, all.get(key).copy());
            data.put(ATTACHMENTS,current);
            target.put("data",data);
            root = target;
        }
        var homes = homes(root.getCompoundOrEmpty("data").getCompoundOrEmpty(ATTACHMENTS)
                .getCompoundOrEmpty("napuli:property_owners"));
        // the players first: if this stops halfway the next start finds no new file and does it again
        var players = world.resolve("players").resolve("data");
        if (Files.isDirectory(players)) try (var files = Files.list(players)) {
            for (var file : files.filter(f -> f.toString().endsWith(".dat")).toList()) player(file, homes, existing);
        }
        Files.createDirectories(to.getParent());
        if (!existing || !kept.isEmpty()) {
            var backup = to.resolveSibling("attachments.dat_pre_atlas");
            if (existing && !Files.exists(backup)) Files.copy(to,backup);
            writeSafely(root,to);
        }
        Files.writeString(marker,"1");
        Napuli.LOGGER.info("Moved {} records of the old Napoli to the new one", kept.size());
        return kept;
    }

    /** block positions are saved as three whole numbers in a row; identities as four */
    static boolean hasPosition(Tag tag) {
        return switch (tag) {
            case IntArrayTag a -> a.getAsIntArray().length == 3;
            case CompoundTag c -> c.keySet().stream().anyMatch(k -> hasPosition(c.get(k)));
            case ListTag l -> l.stream().anyMatch(OldCityMove::hasPosition);
            default -> false;
        };
    }
    private static Map<UUID, BlockPos> homes(CompoundTag owners) {
        var homes = new HashMap<UUID, BlockPos>();
        for (var house : NapoliMergellina.PROPERTIES) owners.getIntArray(house.id()).filter(a -> a.length == 4).ifPresent(a -> homes.putIfAbsent(UUIDUtil.uuidFromIntArray(a), house.inside()));
        return homes;
    }

    private static void writeSafely(CompoundTag tag,Path file) throws IOException {
        var temp = Files.createTempFile(file.getParent(),"napuli-move-", ".tmp");
        try {
            NbtIo.writeCompressed(tag,temp);
            Files.move(temp,file,java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void player(Path file, Map<UUID, BlockPos> homes, boolean existing) throws IOException {
        var tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        boolean changed = false;
        if (tag.getCompoundOrEmpty("respawn").getStringOr("dimension", "").equals(OLD)) { tag.remove("respawn"); changed = true; }
        var attachments = tag.getCompoundOrEmpty(ATTACHMENTS);
        for (var name : List.copyOf(attachments.keySet())) {
            if (!(attachments.get(name) instanceof CompoundTag c) || !c.getStringOr("dimension", "").equals(OLD)) continue;
            attachments.remove(name); changed = true;
        }
        if (!existing || tag.getStringOr("Dimension","").equals(OLD)) {
            for (var name : List.of("napuli:custody_cell", "napuli:roadside_tow_bay", "napuli:public_transport_ticket",
                    "napuli:transport_stop_waypoint")) if (attachments.contains(name)) { attachments.remove(name); changed = true; }
        }
        if (tag.getStringOr("Dimension", "").equals(OLD)) {
            var id = tag.getIntArray("UUID").filter(a -> a.length == 4).map(UUIDUtil::uuidFromIntArray).orElse(null);
            var at = homes.getOrDefault(id, NapoliMap.ENTRANCE);
            var pos = new ListTag();
            for (double v : new double[] {at.getX() + .5, at.getY(), at.getZ() + .5}) pos.add(DoubleTag.valueOf(v));
            tag.putString("Dimension", NEW); tag.put("Pos", pos);
            tag.remove("RootVehicle");
            changed = true;
        }
        if (!changed) return;
        var backup = file.resolveSibling(file.getFileName() + "_vecchia_napoli");
        if (!Files.exists(backup)) Files.copy(file, backup);
        writeSafely(tag,file);
    }
}
