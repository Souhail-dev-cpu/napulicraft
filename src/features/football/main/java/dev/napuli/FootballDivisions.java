package dev.napuli;

import java.util.List;

final class FootballDivisions {
    record Club(String id, String name, int color, String group) {}

    private static final java.util.Map<String, Club> CLUBS = loadClubs();

    enum Division {
        D(0, 0, 0, 0, 0),
        C(59, 4, 2, 16, 6),
        B(66, 9, 5, 36, 15),
        A(74, 16, 9, 64, 28);

        final int overall, matches, goals, passes, recoveries;
        final List<Club> clubs;

        Division(int overall, int matches, int goals, int passes, int recoveries) {
            this.overall = overall;
            this.matches = matches;
            this.goals = goals;
            this.passes = passes;
            this.recoveries = recoveries;
            this.clubs = CLUBS.values().stream().filter(club -> club.group().startsWith(name())).toList();
        }

        String label() { return "Serie " + name(); }

        int roleTarget(FootballPractice.Position role) {
            return switch (role) {
                case ATTACCANTE -> goals;
                case CENTROCAMPISTA -> passes;
                case DIFENSORE -> recoveries;
            };
        }

        boolean qualifies(FootballPractice.Position role, int overall, int matches, int goals, int passes, int recoveries) {
            int performance = switch (role) {
                case ATTACCANTE -> goals;
                case CENTROCAMPISTA -> passes;
                case DIFENSORE -> recoveries;
            };
            return overall >= this.overall && matches >= this.matches && performance >= roleTarget(role);
        }
    }

    static Division division(String club) {
        var entry = club(club);
        return entry == null ? null : Division.valueOf(entry.group().substring(0, 1));
    }

    static Club club(String id) { return CLUBS.get(id); }

    static List<Club> group(String id) {
        return CLUBS.values().stream().filter(club -> club.group().equals(id)).toList();
    }

    static List<String> groups(Division division) {
        return division.clubs.stream().map(Club::group).distinct().toList();
    }

    static String groupName(String group) {
        return group.equals("DL") ? "Quartieri di Napoli" : group.length() == 1 ? "Serie " + group
                : "Serie " + group.charAt(0) + " · Girone " + group.charAt(1);
    }

    private static java.util.Map<String, Club> loadClubs() {
        var colors = java.util.Map.ofEntries(java.util.Map.entry("napoli", 0x319bdb), java.util.Map.entry("juventus", 0xe4e4e4),
                java.util.Map.entry("inter", 0x294ab9), java.util.Map.entry("milan", 0xba2529), java.util.Map.entry("roma", 0x9d223b),
                java.util.Map.entry("lazio", 0x87b9df), java.util.Map.entry("palermo", 0xe68bab), java.util.Map.entry("venezia", 0xd87c32),
                java.util.Map.entry("partenope", 0x319bdb), java.util.Map.entry("mergellina", 0x31865b),
                java.util.Map.entry("centro", 0xb84b45), java.util.Map.entry("fuorigrotta", 0x8258a5));
        int[] palette = {0x3578af, 0xc64449, 0x4d8c6b, 0xe3b94e, 0x855db3, 0xa35a3e, 0x81b4d4, 0xd8dce4};
        var result = new java.util.LinkedHashMap<String, Club>();
        var data = FootballDivisions.class.getResourceAsStream("/data/napuli/football/italia-2026-27.tsv");
        if (data == null) throw new IllegalStateException("Missing Italian football club data");
        try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(data, java.nio.charset.StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] row = line.split("\t", 3);
                int color = colors.getOrDefault(row[1], palette[Math.floorMod(row[1].hashCode(), palette.length)]);
                if (result.putIfAbsent(row[1], new Club(row[1], row[2], color, row[0])) != null)
                    throw new IllegalStateException("Duplicate Italian club " + row[1]);
            }
        } catch (java.io.IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
        return java.util.Collections.unmodifiableMap(result);
    }

    private FootballDivisions() {}
}
