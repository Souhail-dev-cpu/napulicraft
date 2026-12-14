package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.*;

final class StarterHomes {
    static final AttachmentType<Map<String, UUID>> FAMILIES = AttachmentRegistry.<Map<String,UUID>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, UUIDUtil.CODEC)).buildAndRegister(Napuli.id("starter_families"));
    private static final AttachmentType<Boolean> WAITING = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).copyOnDeath().buildAndRegister(Napuli.id("waiting_for_family_home"));
    private record Hold(String house, long until) {}
    private static final Map<ServerLevel,Map<UUID,Hold>> PENDING = new WeakHashMap<>();
    private static final List<NapoliMergellina.House> CANDIDATES = NapoliMergellina.allHouses().stream()
            .filter(h -> h.style() < 0).toList();
    static void register() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 40 != 0 || CityLifeConfig.settings.preserveExistingMap) return;
            var city = server.getLevel(NapoliMap.LEVEL);
            if (city == null || city.players().isEmpty()) return;
            for (var player : city.players()) {
                if (!Situazioni.livesWithFamily(player) || player.getAttachedOrElse(WAITING, false)) continue;
                var home = assigned(city, player.getUUID());
                if (home == null) {
                    // Saves predating individual reservations used Casa del Sole.
                    var old = NapoliMergellina.familyHome();
                    if (!reservedByOther(city, old.id(), player.getUUID()) && NapoliProperties.owner(city, old) == null
                            && NapoliCivicLife.household(city, old.id()).isEmpty()) {
                        holds(city).put(player.getUUID(), new Hold(old.id(), city.getGameTime() + 40));
                    } else choose(city, player.getUUID());
                    arrived(player);
                    home = assigned(city, player.getUUID());
                }
                if (home != null && home.inside().distToCenterSqr(player.position()) < 48 * 48)
                    FamilyResidence.prepare(city, home);
            }
        });
    }

    static NapoliMergellina.House assigned(ServerLevel city, UUID person) {
        var homes = city.getAttachedOrElse(FAMILIES, Map.of());
        for (var h : CANDIDATES) if (person.equals(homes.get(h.id()))) return h;
        return null;
    }

    static boolean assignedAt(ServerLevel city, UUID person, net.minecraft.core.BlockPos pos) {
        var h = assigned(city, person);
        return h != null && h.contains(pos);
    }
    static boolean occupied(ServerLevel city, net.minecraft.core.BlockPos origin) {
        var homes = city.getAttachedOrElse(FAMILIES, Map.of());
        return CANDIDATES.stream().anyMatch(h -> h.contains(origin) && homes.containsKey(h.id()));
    }

    private static Map<UUID,Hold> holds(ServerLevel city) {
        var holds = PENDING.computeIfAbsent(city, ignored -> new HashMap<>());
        holds.values().removeIf(h -> h.until < city.getGameTime());
        return holds;
    }
    static boolean reservedByOther(ServerLevel city, String house, UUID person) {
        var assigned = city.getAttachedOrElse(FAMILIES, Map.of()).get(house);
        return (assigned != null && !assigned.equals(person)) || holds(city).entrySet().stream()
                .anyMatch(e -> e.getValue().house.equals(house) && !e.getKey().equals(person));
    }
    static NapoliMergellina.House choose(ServerLevel city, UUID person) {
        var all = CANDIDATES;
        var holds = holds(city);
        var previous = holds.get(person);
        var residents = city.getAttachedOrElse(FAMILIES,Map.of());
        var free = new ArrayList<NapoliMergellina.House>();
        for (var house : all) {
            // Generated viva_* properties are in a different residential district.
            if (NapoliProperties.owner(city, house) != null
                    || !NapoliCivicLife.household(city, house.id()).isEmpty()
                    || reservedByOther(city, house.id(), person)) continue;
            if (person.equals(residents.get(house.id())) || previous != null && previous.house.equals(house.id())) return house;
            if (city.players().stream().noneMatch(p -> house.contains(p.blockPosition()))) free.add(house);
        }
        var pick = free.isEmpty() ? null : free.get(city.getRandom().nextInt(free.size()));
        holds.put(person, new Hold(pick == null ? "" : pick.id(), city.getGameTime()+6000));
        return pick;
    }
    static void arrived(ServerPlayer player) {
        var city = player.level();
        var hold = holds(city).remove(player.getUUID());
        if (hold == null) return;
        if (hold.house.isEmpty()) { player.setAttached(WAITING,true); return; }
        var homes = new HashMap<>(city.getAttachedOrElse(FAMILIES,Map.of()));
        homes.put(hold.house,player.getUUID());
        city.setAttached(FAMILIES,Map.copyOf(homes));
        player.removeAttached(WAITING);
        var home = assigned(city, player.getUUID());
        if (home != null && !CityLifeConfig.settings.preserveExistingMap) FamilyResidence.prepare(city, home);
    }
    static NapoliMergellina.House home(ServerPlayer p) {
        var city = p.level().getServer().getLevel(NapoliMap.LEVEL);
        return city == null ? null : assigned(city, p.getUUID());
    }
    static boolean inside(ServerPlayer p,net.minecraft.core.BlockPos pos) {
        var home = home(p);
        return home != null && home.contains(pos);
    }
    static void release(ServerPlayer p) {
        var city = p.level();
        var homes = new HashMap<>(city.getAttachedOrElse(FAMILIES,Map.of()));
        if (homes.values().removeIf(p.getUUID()::equals)) {
            city.setAttached(FAMILIES,Map.copyOf(homes));
            if (p.containerMenu != p.inventoryMenu) p.closeContainer();
        }
        p.removeAttached(WAITING);
    }
}
