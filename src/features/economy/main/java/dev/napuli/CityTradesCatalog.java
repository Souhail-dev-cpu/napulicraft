package dev.napuli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Stable specialties layered over the permanent profession IDs used by the census. */
final class CityTradesCatalog {
    static final int TRADE_COUNT = 915;
    private static final String RESOURCE = "/data/napuli/city/trades.tsv";
    private static final Map<String, NapoliCivicLife.Job> LEGACY = legacyJobs();
    private static final Map<String, Trade> TRADES = load();
    private static final List<String> IDS = allIds();
    private static final Map<NapoliCivicLife.Job, List<Trade>> BY_PROFESSION = TRADES.values().stream()
            .collect(Collectors.groupingBy(Trade::base, Collectors.toUnmodifiableList()));

    enum Method {
        ASSEMBLAGGIO("Fabbricazione", Items.CRAFTING_TABLE, 6),
        TAGLIO("Taglio", Items.STONECUTTER, 5),
        COTTURA("Cottura", Items.FURNACE, 7),
        TINTURA("Tintura", Items.CAULDRON, 6),
        FORNITURA("Fornitura", Items.BARREL, 10);

        final String label;
        final Item equipment;
        final int premium;

        Method(String label, Item equipment, int premium) {
            this.label = label;
            this.equipment = equipment;
            this.premium = premium;
        }
    }

    record Lot(Item item, int count) {
        String id() { return BuiltInRegistries.ITEM.getKey(item).toString(); }
        Component label() { return Component.literal(count + " × ").append(new ItemStack(item).getHoverName()); }
    }

    record Trade(String id, Method method, NapoliCivicLife.Job base, Lot output, List<Lot> inputs,
                 List<Lot> returns, String title) {
        boolean supplier() { return method == Method.FORNITURA; }
        List<Lot> requirements() { return supplier() ? List.of(output) : inputs; }
        Item equipment() { return method == Method.TAGLIO && base == NapoliCivicLife.Job.CARPENTER ? Items.IRON_AXE : method.equipment; }
        int wage() { return base.wage + method.premium; }
        int residentBonus() { return Math.max(2, method.premium / 2); }

        boolean enabled(ServerLevel city) {
            var flags = city.enabledFeatures();
            return output.item().isEnabled(flags) && equipment().isEnabled(flags)
                    && inputs.stream().allMatch(lot -> lot.item().isEnabled(flags))
                    && returns.stream().allMatch(lot -> lot.item().isEnabled(flags));
        }

        Component name() {
            return Component.literal(title + " · ").append(new ItemStack(output.item()).getHoverName());
        }

        Component brief() {
            return Component.literal(id + " · " + method.label + " · " + wage() + " € al lotto · ")
                    .append(output.label());
        }
    }

    static List<String> ids() { return IDS; }
    static NapoliCivicLife.Job legacy(String id) { return LEGACY.get(id); }
    static Trade trade(String id) { return TRADES.get(id); }
    static List<Trade> trades() { return List.copyOf(TRADES.values()); }
    static List<Trade> tradesFor(NapoliCivicLife.Job job) {
        return job == null ? List.of() : BY_PROFESSION.getOrDefault(job, List.of());
    }

    static Item item(String id) {
        var key = Identifier.tryParse(id);
        return key == null ? null : BuiltInRegistries.ITEM.getOptional(key).orElse(null);
    }

    private static Map<String, NapoliCivicLife.Job> legacyJobs() {
        var jobs = new LinkedHashMap<String, NapoliCivicLife.Job>();
        for (var job : NapoliCivicLife.Job.values()) jobs.put(job.name().toLowerCase(Locale.ROOT), job);
        return Collections.unmodifiableMap(jobs);
    }

    private static List<String> allIds() {
        var ids = new ArrayList<>(LEGACY.keySet());
        ids.addAll(TRADES.keySet());
        return List.copyOf(ids);
    }

    private static Map<String, Trade> load() {
        var resource = CityTradesCatalog.class.getResourceAsStream(RESOURCE);
        if (resource == null) throw new IllegalStateException("Missing " + RESOURCE);
        var trades = new LinkedHashMap<String, Trade>();
        try (var reader = new BufferedReader(new InputStreamReader(resource, StandardCharsets.UTF_8))) {
            String line;
            int number = 0;
            while ((line = reader.readLine()) != null) {
                number++;
                if (line.isBlank() || line.startsWith("#")) continue;
                try {
                    var trade = parse(line);
                    if (LEGACY.containsKey(trade.id()) || trades.putIfAbsent(trade.id(), trade) != null)
                        throw new IllegalArgumentException("Duplicate ID " + trade.id());
                } catch (IllegalArgumentException ex) {
                    throw new IllegalStateException("Invalid trade in " + RESOURCE + " line " + number, ex);
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read " + RESOURCE, ex);
        }
        if (trades.size() != TRADE_COUNT || trades.size() + LEGACY.size() != 1000)
            throw new IllegalStateException("Expected 915 specialties and 1000 trades");
        return Collections.unmodifiableMap(trades);
    }

    private static Trade parse(String line) {
        var fields = line.split("\t", -1);
        if (fields.length != 6 || !fields[0].matches("[a-z0-9_]+") || fields[5].isBlank())
            throw new IllegalArgumentException(line);
        var mode = Method.valueOf(fields[1]);
        var base = NapoliCivicLife.Job.valueOf(fields[2]);
        var output = lot(fields[3]);
        var inputs = new ArrayList<Lot>();
        var returns = new ArrayList<Lot>();
        if (!fields[4].isBlank()) {
            for (String token : fields[4].split(" ")) {
                var input = lot(token);
                if (input.item() == output.item() || inputs.stream().anyMatch(existing -> existing.item() == input.item()))
                    throw new IllegalArgumentException("Repeated or circular ingredient " + token);
                inputs.add(input);
                var remainder = input.item().getCraftingRemainder();
                if (remainder != null) returns.add(new Lot(remainder.item().value(), input.count() * remainder.count()));
            }
        }
        if ((mode == Method.FORNITURA) != inputs.isEmpty()) throw new IllegalArgumentException("Incomplete lot");
        return new Trade(fields[0], mode, base, output, List.copyOf(inputs), List.copyOf(returns), fields[5]);
    }

    private static Lot lot(String token) {
        var parts = token.split(":", -1);
        if (parts.length > 2 || !parts[0].matches("[a-z0-9_]+")) throw new IllegalArgumentException(token);
        var item = item("minecraft:" + parts[0]);
        int count = parts.length == 1 ? 1 : Integer.parseInt(parts[1]);
        if (item == null || item == Items.AIR || count < 1 || count > 64) throw new IllegalArgumentException(token);
        return new Lot(item, count);
    }

    private CityTradesCatalog() {}
}
