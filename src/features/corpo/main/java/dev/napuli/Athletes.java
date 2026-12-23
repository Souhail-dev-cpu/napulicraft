package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.server.level.ServerLevel;

/**
 * Who plays in the teams of the halls. Each has a body and a character, comes in at eighteen, grows towards the ceiling of his body, gets old and leaves his place to a boy.
 * Age and natural growth are worked out from the day; only what he learned in matches played with one of us is kept.
 */
final class Athletes {
    static final int YEARS = 10;
    /** skills from 0 to 99, five as in TeamSport.skills; ceiling: the overall he can reach; bench: he comes from the bench */
    record Athlete(String key, String name, int role, boolean bench, Build build, Temper temper, int age, int cm, int kg, int[] skills, int[] ceiling) {
        int overall(TeamSport s) { return Squads.overall(s, role, list(skills)); }
        int top(TeamSport s) { return Squads.overall(s, role, list(ceiling)); }
        /** strength in a contact and height of the jump, from 0 to 1 */
        float power() { return Math.clamp((build.strength - 70) / 30f * .7f + age(age) * .3f, 0, 1); }
        float spring() { return Math.clamp((build.jump - 72) / 26f, 0, 1); }
        private static float age(int a) { return Math.clamp((a - 17) / 8f, 0, 1); }
        String line(TeamSport s) { int now = overall(s), top = top(s); return build.title + " · " + temper.title + " · " + age + " anni · " + cm + " cm, " + kg + " kg" + (top > now ? " · può arrivare a " + top : age >= 30 ? " · ha già dato il meglio" : ""); }
    }
    private static final AttachmentType<Map<String, List<Integer>>> LEARNED = AttachmentRegistry.<Map<String, List<Integer>>>builder().persistent(Codec.unboundedMap(Codec.STRING, Codec.INT.listOf())).buildAndRegister(Napuli.id("squadre_crescita"));
    /** tenths of a point learned in a match */
    static final int MOST = 90;

    private static List<Integer> list(int[] a) { return Arrays.stream(a).boxed().toList(); }
    /** the average of a club, as the matches count it */
    static int points(float value) { return Math.round(32 + value * 62); }

    static Athlete of(ServerLevel city, TeamSport s, TeamSport.Club club, int n) { return of(s, club, n, NapoliBroadcast.day(city), city.getAttachedOrElse(LEARNED, Map.of())); }
    static Athlete of(TeamSport s, TeamSport.Club club, int n, long day, Map<String, List<Integer>> learned) {
        int role = n % s.each; boolean bench = n >= s.each; long season = Math.floorDiv(day, TeamSport.SEASON);
        int shift = Math.floorMod(club.id().hashCode() * 13 + n * 7, YEARS); long turn = Math.floorDiv(season + shift, YEARS); int year = (int) Math.floorMod(season + shift, (long) YEARS);
        String key = club.id() + "/" + n + "/" + turn; var r = new Random(key.hashCode() * 7919L + 31); r.nextInt();
        var build = Build.pick(s, role, r); var temper = Temper.of(r.nextInt(1 << 20)); int cm = build.cm + tall(s, role) + r.nextInt(9) - 4;
        double age = 18 + (year + Math.floorMod(day, (long) TeamSport.SEASON) / (double) TeamSport.SEASON) * 1.5;
        int base = points(club.strength()) - (bench ? 4 : 0) + r.nextInt(7) - 5; var w = s.roles.get(role).weights(); int[] now = new int[5], top = new int[5];
        var more = learned.getOrDefault(key, List.of()); double grown = grown(age, temper.work);
        for (int i = 0; i < 5; i++) {
            int cap = build.cap(s, i); double peak = Math.min(cap, base + (w[i] - 2) * 3.5 + build.gift(s, i) + r.nextInt(7) - 3 + 3);
            top[i] = (int) Math.clamp(Math.round(Math.max(peak, Math.min(cap, peak + MOST / 10.))), 20, 99);
            now[i] = (int) Math.clamp(Math.round(Math.min(cap, peak - 13 * (1 - grown) + (more.size() == 5 ? more.get(i) / 10. : 0))), 15, 99);
        }
        String name = HallTeam.NAMES[Math.floorMod(club.id().hashCode() + n * 7 + (int) turn * 11, HallTeam.NAMES.length)];
        return new Athlete(key, name, role, bench, build, temper, (int) age, cm, (int) Math.round((cm - 100) * (.86 + .16 * build.brawn + .5 * Math.max(0, build.wide))), now, top);
    }
    private static int tall(TeamSport s, int role) { return s == TeamSport.BASKET ? new int[] {4, 7, 13, 17, 21}[role] : new int[] {10, 16, 14, 9, 2, 5}[role]; }
    /** from 0 at eighteen to 1 at his best; who works gets there sooner, who does not never quite; from thirty on it goes down */
    static double grown(double age, float work) { double up = 1 - Math.exp(-(age - 17.4) * .36 * work); return Math.clamp(up, 0, 1) - Math.max(0, age - 29.5) * .12; }

    static List<Athlete> roster(ServerLevel city, TeamSport s, TeamSport.Club club) { var out = new ArrayList<Athlete>(); for (int i = 0; i < s.each * 2; i++) out.add(of(city, s, club, i)); return out; }

    /** after a match: everybody gets better at what he did in it, as much as his character lets him; a line when somebody has gained a whole point */
    static String learn(ServerLevel city, TeamSport s, List<Athlete> who, List<int[]> did) {
        var all = new HashMap<>(city.getAttachedOrElse(LEARNED, Map.of())); String news = "";
        for (int k = 0; k < who.size(); k++) {
            var a = who.get(k); var old = all.getOrDefault(a.key, List.of(0, 0, 0, 0, 0)); var out = new ArrayList<Integer>();
            for (int i = 0; i < 5; i++) {
                int gain = Math.round(Math.min(6, did.get(k)[i]) * a.temper.work * (a.age >= 30 ? .4f : a.age <= 22 ? 1.3f : 1)); if (a.skills[i] >= a.build.cap(s, i)) gain = 0; int value = Math.min(MOST, old.get(i) + gain); out.add(value);
                if (value / 10 > old.get(i) / 10 && news.length() < 90) news += (news.isEmpty() ? "" : ", ") + a.name + " " + s.skills[i].toLowerCase(Locale.ROOT) + " +1";
            }
            all.put(a.key, List.copyOf(out));
        }
        if (all.size() > 600) { long season = Squads.season(NapoliBroadcast.day(city)); all.keySet().removeIf(k -> { var p = k.split("/"); return Long.parseLong(p[2]) < Math.floorDiv(season, YEARS) - 1; }); }
        city.setAttached(LEARNED, Map.copyOf(all)); return news;
    }
    private Athletes() {}
}
