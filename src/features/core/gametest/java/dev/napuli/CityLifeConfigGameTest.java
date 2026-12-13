package dev.napuli;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class CityLifeConfigGameTest {
    @GameTest public void migrationsKeepCustomValuesAndRunOnlyOnce(GameTestHelper h) throws IOException {
        var directory = Files.createTempDirectory("napuli-city-settings-");
        var file = directory.resolve("city.json");
        try {
            var defaults = CityLifeConfig.read(file);
            h.assertTrue(defaults.placesVersion == 1 && defaults.populationVersion == 1
                    && defaults.mobilityVersion == 2, "The first file is already migrated");
            Files.writeString(file, """
                    {"population":120, "districtPopulation":76, "maximumPopulation":384,
                     "startingCash":250, "nightVersion":4, "custom":{"name":"Napoli"},
                     "fixtures":[null, {"opponent":" "}, {"opponent":"Roma","napoliGoals":50}]}
                    """);
            var upgraded = CityLifeConfig.read(file);
            h.assertTrue(upgraded.maximumPopulation == 1024 && upgraded.districtPopulation == 456
                    && upgraded.startingCash == 250, "Only the legacy population preset changes");
            h.assertTrue(upgraded.fixtures.size() == 1 && upgraded.fixtures.getFirst().napoliGoals == 20,
                    "Invalid fixtures are removed and configured results stay in range");
            var contents = Files.readString(file);
            var json = JsonParser.parseString(contents).getAsJsonObject();
            h.assertTrue(json.getAsJsonObject("custom").get("name").getAsString().equals("Napoli")
                    && json.get("nightVersion").getAsInt() == 4, "Preserve extra fields and newer versions");
            Files.writeString(file, contents + "\n");
            CityLifeConfig.read(file);
            h.assertTrue(Files.readString(file).equals(contents + "\n"), "Current settings are not rewritten on reload");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(directory);
        }
        h.succeed();
    }

    @GameTest public void invalidSettingsNeverOverwriteTheOriginal(GameTestHelper h) throws IOException {
        var file = Files.createTempFile("napuli-invalid-settings-", ".json");
        try {
            for (var input : new String[] {"", "null", "{", "{\"population\":\"abc\"}",
                    "{\"population\":1.5}", "{\"population\":4294967296}"}) {
                Files.writeString(file, input);
                boolean rejected = false;
                try {
                    CityLifeConfig.read(file);
                } catch (IOException | JsonParseException invalid) {
                    rejected = true;
                }
                h.assertTrue(rejected && Files.readString(file).equals(input),
                        "A failed read must leave the administrator's original file intact");
            }
        } finally {
            Files.deleteIfExists(file);
        }
        h.succeed();
    }
}
