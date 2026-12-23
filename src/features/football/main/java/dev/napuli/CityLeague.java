package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.commands.arguments.StringArgument;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;

/** Division calendars, resumable matches and player-owned prize receipts. */
final class CityLeague {
    static final List<String> TEAMS=List.of("partenope", "mergellina", "centro", "fuorigrotta");
    static String name(String team){var club=FootballDivisions.club(team);var foreign=WorldLeagues.club(team);return club!=null?club.name():foreign!=null?foreign.name():team;}
    static int color(String team){var club=FootballDivisions.club(team);return club==null?0xf4eeee:club.color();}
    record Member(String team,int season){static final Codec<Member> CODEC=RecordCodecBuilder.create(i->i.group(Codec.STRING.fieldOf("team").forGetter(Member::team),Codec.INT.fieldOf("season").forGetter(Member::season)).apply(i,Member::new));}
    record Participant(int side, int ticks, int goals, int passes, int recoveries, FootballCards.Profile profile) {
        Participant(int side, int ticks, int goals) { this(side, ticks, goals, 0, 0); }
        Participant(int side, int ticks, int goals, int passes, int recoveries) {
            this(side, ticks, goals, passes, recoveries, FootballCards.Profile.LEGACY);
        }
        static final Codec<Participant> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("side").forGetter(Participant::side),
                Codec.INT.fieldOf("ticks").forGetter(Participant::ticks),
                Codec.INT.fieldOf("goals").forGetter(Participant::goals),
                Codec.INT.optionalFieldOf("passes", 0).forGetter(Participant::passes),
                Codec.INT.optionalFieldOf("recoveries", 0).forGetter(Participant::recoveries),
                FootballCards.Profile.CODEC.optionalFieldOf("card_profile", FootballCards.Profile.LEGACY)
                        .forGetter(Participant::profile)).apply(i, Participant::new));

        Participant merge(Participant updated) {
            var card = updated.profile.known() ? updated.profile : profile;
            return new Participant(side, Math.max(ticks, updated.ticks), Math.max(goals, updated.goals),
                    Math.max(passes, updated.passes), Math.max(recoveries, updated.recoveries),
                    new FootballCards.Profile(card.name(), card.role(), card.overall(),
                            Math.max(profile.assists(), updated.profile.assists()), card.identity()));
        }
    }
    record Fixture(String id,String home,String away,long day,int homeGoals,int awayGoals,int elapsed,String state,
                   Map<String,Participant> players,long completedDay) {
        Fixture(String id,String home,String away,long day,int homeGoals,int awayGoals,int elapsed,String state,
                Map<String,Participant> players) {
            this(id, home, away, day, homeGoals, awayGoals, elapsed, state, players, -1);
        }
        static final Codec<Fixture> CODEC=RecordCodecBuilder.create(i->i.group(Codec.STRING.fieldOf("id").forGetter(Fixture::id),Codec.STRING.fieldOf("home").forGetter(Fixture::home),Codec.STRING.fieldOf("away").forGetter(Fixture::away),Codec.LONG.fieldOf("day").forGetter(Fixture::day),
                Codec.INT.fieldOf("home_goals").forGetter(Fixture::homeGoals),Codec.INT.fieldOf("away_goals").forGetter(Fixture::awayGoals),Codec.INT.fieldOf("elapsed").forGetter(Fixture::elapsed),Codec.STRING.fieldOf("state").forGetter(Fixture::state),Codec.unboundedMap(Codec.STRING,Participant.CODEC).fieldOf("players").forGetter(Fixture::players),
                Codec.LONG.optionalFieldOf("completed_day", -1L).forGetter(Fixture::completedDay)).apply(i,Fixture::new));
    }
    record Season(int number,long opened,List<Fixture> fixtures,boolean weeklyCalendar){
        Season(int number,long opened,List<Fixture> fixtures){this(number,opened,fixtures,true);}
        static final Codec<Season> CODEC=RecordCodecBuilder.create(i->i.group(Codec.INT.fieldOf("number").forGetter(Season::number),Codec.LONG.fieldOf("opened").forGetter(Season::opened),Fixture.CODEC.listOf().fieldOf("fixtures").forGetter(Season::fixtures),Codec.BOOL.optionalFieldOf("weekly_calendar",false).forGetter(Season::weeklyCalendar)).apply(i,Season::new));}
    record Standing(String team,int points,int goals,int conceded,int played){}
    static final AttachmentType<Season> SEASON=AttachmentRegistry.<Season>builder().persistent(Season.CODEC).buildAndRegister(Napuli.id("neighborhood_league"));
    static final AttachmentType<Map<String,Fixture>> ARCHIVE=AttachmentRegistry.<Map<String,Fixture>>builder().persistent(Codec.unboundedMap(Codec.STRING,Fixture.CODEC)).buildAndRegister(Napuli.id("league_archive"));
    static final AttachmentType<Member> MEMBER=AttachmentRegistry.<Member>builder().persistent(Member.CODEC).copyOnDeath().buildAndRegister(Napuli.id("league_membership"));
    static final AttachmentType<Set<String>> RECEIPTS=AttachmentRegistry.<Set<String>>builder().persistent(Codec.STRING.listOf().xmap(Set::copyOf,List::copyOf)).copyOnDeath().buildAndRegister(Napuli.id("league_prizes"));
    static Season schedule(int number,long day){
        int[][] pairs={{0,1},{2,3},{0,2},{1,3},{0,3},{1,2}};var fixtures=new ArrayList<Fixture>();
        for(int i=0;i<pairs.length;i++)fixtures.add(new Fixture(number+"/"+i,TEAMS.get(pairs[i][0]),TEAMS.get(pairs[i][1]),day+i/2*7+i%2,0,0,0,"scheduled",Map.of()));
        return withDivisions(new Season(number,day,fixtures), day);
    }
    private static Season withDivisions(Season season, long firstDay) {
        var fixtures = new ArrayList<>(season.fixtures());
        for (var division : FootballDivisions.Division.values()) {
            for (String group : FootballDivisions.groups(division)) {
                if (group.equals("DL")) continue;
                var rotation = new ArrayList<>(FootballDivisions.group(group));
                int count = rotation.size();
                for (int round = 0; round < count - 1; round++) {
                    for (int i = 0; i < count / 2; i++) {
                        var first = rotation.get(i);
                        var second = rotation.get(count - 1 - i);
                        var home = (round + i) % 2 == 0 ? first : second;
                        var away = home == first ? second : first;
                        int slot = i * 10 / (count / 2);
                        int matchDay = slot == 0 ? 0 : slot <= 3 ? 1 : slot <= 8 ? 2 : 3;
                        String id = season.number() + "/it_" + group + "_" + round + "_" + i;
                        fixtures.add(new Fixture(id + "_a", home.id(), away.id(), firstDay + 7L * round + matchDay,
                                0, 0, 0, "scheduled", Map.of()));
                        fixtures.add(new Fixture(id + "_r", away.id(), home.id(), firstDay + 7L * (count - 1 + round) + matchDay,
                                0, 0, 0, "scheduled", Map.of()));
                    }
                    rotation.add(1, rotation.removeLast());
                }
            }
        }
        return new Season(season.number(), season.opened(), List.copyOf(fixtures));
    }
    static Season season(ServerLevel city){
        var s=city.getAttached(SEASON);
        if(s==null){s=schedule(1,NapoliBroadcast.day(city));city.setAttached(SEASON,s);}
        else if ((s.fixtures().size() == 6 || s.fixtures().size() == 33)
                && s.fixtures().stream().anyMatch(f -> f.id().endsWith("/0") && TEAMS.contains(f.home()))) {
            s = withDivisions(s, Math.max(s.opened(), NapoliBroadcast.day(city)));
            city.setAttached(SEASON, s);
        }
        if (!s.weeklyCalendar()) {
            var days = new java.util.HashMap<String,Long>();
            for (var f : schedule(s.number(), s.opened()).fixtures()) days.put(f.id(), f.day());
            long today = NapoliBroadcast.day(city);
            var revised = s.fixtures().stream().map(f -> {
                if (!f.state().equals("scheduled") || f.day() <= today) return f;
                return new Fixture(f.id(), f.home(), f.away(), days.getOrDefault(f.id(), f.day()),
                        f.homeGoals(), f.awayGoals(), f.elapsed(), f.state(), f.players(), f.completedDay());
            }).toList();
            s = new Season(s.number(), s.opened(), revised);
            city.setAttached(SEASON, s);
        }
        return s;
    }
    static Fixture fixture(ServerLevel city,String id){if(ContinentalFootball.isFixture(id))return ContinentalFootball.fixture(city,id);return season(city).fixtures().stream().filter(f->f.id().equals(id)).findFirst().orElse(null);}
    static void put(ServerLevel city,Fixture fixture){if(ContinentalFootball.isFixture(fixture.id())){ContinentalFootball.put(city,fixture);return;}var s=season(city);city.setAttached(SEASON,new Season(s.number(),s.opened(),s.fixtures().stream().map(f->f.id().equals(fixture.id())?fixture:f).toList()));}
    static int choose(ServerPlayer p,String team){
        var target=FootballDivisions.division(team);
        if(target==null||p.level().dimension()!=NapoliMap.LEVEL||p.isSpectator()||!p.isAlive()||Carabinieri.isJailed(p)||FootballPractice.isPlaying(p))return 0;
        var s=season(p.level());var old=p.getAttached(MEMBER);
        if(!canSign(p,old,target)||old!=null&&old.season()==s.number()&&!old.team().equals(team)
                &&FootballDivisions.division(old.team())==target){
            p.sendOverlayMessage(Component.literal("Offerta non disponibile per la tua carriera."));return 0;
        }
        p.setAttached(MEMBER,new Member(team,s.number()));
        NapoliEmployment.footballSigned(p);
        UltimateTeam.syncCareer(p);
        CityOnboarding.event(p,CityOnboarding.JOB);
        NapoliNotice.show(p,FootballEmployment.summary(p));return 1;
    }
    /** the clubs that would look at him: the same doors as signing */
    static boolean mayTry(ServerPlayer p, String team) {
        var target = FootballDivisions.division(team); var old = p.getAttached(MEMBER); if (target == null || !canSign(p, old, target)) return false;
        return old == null || !old.team().equals(team) && !(old.season() == season(p.level()).number() && FootballDivisions.division(old.team()) == target);
    }
    private static boolean canSign(ServerPlayer p,Member current,FootballDivisions.Division target) {
        if (current == null) return target == FootballDivisions.Division.D;
        var division = FootballDivisions.division(current.team());
        if (division == target) return true;
        return division != null && target.ordinal() == division.ordinal() + 1
                && target.qualifies(FootballPractice.position(p),FootballPractice.overall(p),FootballPractice.careerMatches(p),
                FootballPractice.careerGoals(p),FootballPractice.leaguePasses(p),FootballPractice.leagueRecoveries(p));
    }
    static int side(ServerPlayer p,Fixture f){var m=p.getAttached(MEMBER);if(m==null)return -1;return m.team().equals(f.home())?0:m.team().equals(f.away())?FootballLineup.SIZE:-1;}
    static int start(ServerPlayer p,String id){
        if(p.level().dimension()!=NapoliMap.LEVEL||p.isSpectator()||!p.isAlive()||Carabinieri.isJailed(p))return 0;
        if(ContinentalFootball.isFixture(id))return 0;
        var f=fixture(p.level(),id);if(f==null||f.state().equals("played")||NapoliBroadcast.day(p.level())<f.day()||side(p,f)<0)return 0;
        var membership=p.getAttached(MEMBER);p.setAttached(MEMBER,new Member(membership.team(),season(p.level()).number()));
        return FootballPractice.startLeague(p,f);
    }
    static Fixture begin(ServerLevel city,Fixture f){if(f.state().equals("scheduled")){f=new Fixture(f.id(),f.home(),f.away(),f.day(),0,0,0,"playing",f.players());put(city,f);}return f;}
    static void progress(ServerLevel city,String id,int home,int away,int elapsed,Map<String,Participant> present){
        var f=fixture(city,id);if(f==null||!f.state().equals("playing"))return;var roster=new HashMap<>(f.players());
        present.forEach((player, stats) -> {
            var old = roster.get(player);
            if (old == null) roster.put(player, stats);
            else if (old.side() == stats.side()) roster.put(player, old.merge(stats));
        });
        put(city,new Fixture(id,f.home(),f.away(),f.day(),Math.clamp(home,0,99),Math.clamp(away,0,99),Math.max(f.elapsed(),elapsed),"playing",Map.copyOf(roster)));
    }
    static void complete(ServerLevel city,String id){
        var f=fixture(city,id);if(f==null||!f.state().equals("playing")||f.elapsed()<3000)return;
        var played = new Fixture(id, f.home(), f.away(), f.day(), f.homeGoals(), f.awayGoals(),
                f.elapsed(), "played", f.players(), NapoliBroadcast.day(city));
        put(city, played);
        UltimateSpecials.record(city, List.of(played));
        if (!ContinentalFootball.isFixture(id)) UltimateSpecials.seasonComplete(city, season(city), UltimateSpecials.today(city));
        for(var p:city.players())NapoliNotice.show(p,Component.literal(name(f.home())+" "+f.homeGoals()+" – "+f.awayGoals()+" "+name(f.away())));
    }
    static List<Standing> standings(Collection<Fixture> fixtures){
        return standings(fixtures,FootballDivisions.group("DL"));
    }
    static List<Standing> standings(Collection<Fixture> fixtures, List<FootballDivisions.Club> clubs){
        var rows=new ArrayList<Standing>();for(var club:clubs){String team=club.id();int points=0,goals=0,conceded=0,played=0;
            for(var f:fixtures)if(f.state().equals("played")&&(f.home().equals(team)||f.away().equals(team))){int a=f.home().equals(team)?f.homeGoals():f.awayGoals(),b=f.home().equals(team)?f.awayGoals():f.homeGoals();goals+=a;conceded+=b;points+=a>b?3:a==b?1:0;played++;}rows.add(new Standing(team,points,goals,conceded,played));
        }rows.sort(Comparator.comparingInt(Standing::points).reversed().thenComparing(Comparator.comparingInt((Standing r)->r.goals()-r.conceded()).reversed()).thenComparing(Comparator.comparingInt(Standing::goals).reversed()).thenComparing(Standing::team));return rows;
    }
    static int claim(ServerPlayer p){
        if(p.level().dimension()!=NapoliMap.LEVEL||p.isSpectator()||!p.isAlive())return 0;var city=p.level();var receipts=new HashSet<>(p.getAttachedOrElse(RECEIPTS,Set.of()));var fixtures=new HashMap<>(city.getAttachedOrElse(ARCHIVE,Map.of()));for(var f:season(city).fixtures())fixtures.put(f.id(),f);
        for(var f:ContinentalFootball.results(city)) fixtures.put(f.id(),f);
        int money=0,wages=0;for(var f:fixtures.values()){
            var participant=f.players().get(p.getUUID().toString());if(!f.state().equals("played")||participant==null||participant.ticks()<600||!receipts.add(f.id()))continue;
            boolean home=participant.side()==0;int a=home?f.homeGoals():f.awayGoals(),b=home?f.awayGoals():f.homeGoals();
            var terms=FootballEmployment.terms(home?f.home():f.away());
            int wage=terms==null?0:terms.appearancePay;
            int reward=wage+(a>b?30:a==b?15:8);
            p.setAttached(RECEIPTS,Set.copyOf(receipts));NapoliStreet.credit(p,reward,"league",f.id());FootballPractice.awardLeague(p,participant.goals(),participant.passes(),participant.recoveries());money+=reward;wages+=wage;
        }
        // The receipt and wallet live in the same player save, so replaying a result cannot pay twice.
        if(money>0)NapoliNotice.show(p,Component.translatable("napuli.football.job.paid",wages,money-wages));return money;
    }
    static int next(ServerPlayer p){
        if(p.level().dimension()!=NapoliMap.LEVEL||p.isSpectator())return 0;var city=p.level();var s=season(city);if(s.fixtures().stream().anyMatch(f->!f.state().equals("played")))return 0;
        UltimateSpecials.seasonComplete(city, s, UltimateSpecials.today(city));
        var archive = new HashMap<>(city.getAttachedOrElse(ARCHIVE, Map.of()));
        for (var f : s.fixtures()) archive.put(f.id(), f);
        int cutoff = s.number() - 1;
        archive.values().removeIf(f -> f.id().contains("/") && !f.id().startsWith(s.number() + "/")
                && !f.id().startsWith(cutoff + "/") && f.players().keySet().stream().noneMatch(id -> !id.startsWith("npc/")));
        city.setAttached(ARCHIVE, Map.copyOf(archive));
        city.setAttached(SEASON, schedule(s.number() + 1, NapoliBroadcast.day(city)));
        return 1;
    }
    static String champion(ServerLevel city){var s=season(city);if(s.fixtures().stream().allMatch(f->f.state().equals("played")))return name(standings(s.fixtures()).getFirst().team());var past=city.getAttachedOrElse(ARCHIVE,Map.of()).values().stream().filter(f->f.id().startsWith((s.number()-1)+"/")&&TEAMS.contains(f.home())).toList();return past.size()==6?name(standings(past).getFirst().team()):"";}
    static String fanLine(ServerPlayer p){var m=p.getAttached(MEMBER);String champion=champion(p.level());return m!=null&&!champion.isEmpty()?(name(m.team()).equals(champion)?"Complimenti al tuo quartiere: "+champion+" ha vinto il campionato!":"Vediamo se il tuo quartiere riuscirà a battere "+champion+" nella prossima stagione."):"";}
    static int menu(ServerPlayer p){
        var member=p.getAttached(MEMBER);
        return menu(p,member==null?FootballDivisions.Division.D:FootballDivisions.division(member.team()),LeaguePage.CALENDARIO);
    }
    private enum LeaguePage {
        CALENDARIO("Calendario"), CLASSIFICA("Classifica"), CONTRATTI("Contratti");
        final String label;
        LeaguePage(String label) { this.label = label; }
        String command() { return name().toLowerCase(Locale.ROOT); }
    }

    private static int menu(ServerPlayer p, FootballDivisions.Division division, LeaguePage page) {
        return menu(p, division, page, "");
    }

    private static int menu(ServerPlayer p, FootballDivisions.Division division, LeaguePage page, String requested) {
        if (p.level().dimension() != NapoliMap.LEVEL || division == null) return 0;
        var city = p.level();
        var season = season(city);
        long today = NapoliBroadcast.day(city);
        String command = "calcio campionato " + division.name();
        var entries = new ArrayList<CompanionBoard.Entry>();
        var member = p.getAttached(MEMBER);
        var current = member == null ? null : FootballDivisions.division(member.team());
        var groups = FootballDivisions.groups(division);
        boolean chooseGroup = requested.equals("*");
        if (!requested.isEmpty() && !chooseGroup && !groups.contains(requested)) return 0;
        String group = chooseGroup ? "" : requested;
        if (group.isEmpty() && groups.size() > 1) {
            if (!chooseGroup && page == LeaguePage.CALENDARIO && member != null && current == division)
                group = FootballDivisions.club(member.team()).group();
            else {
                for (String entry : groups)
                    entries.add(new CompanionBoard.Entry(FootballDivisions.groupName(entry),
                            FootballDivisions.group(entry).size() + " club · " + page.label,
                            command + " " + page.command() + " " + entry));
                for (var tier : FootballDivisions.Division.values())
                    if (tier != division) entries.add(new CompanionBoard.Entry(tier.label(), page.label,
                            "calcio campionato " + tier.name() + " " + page.command()));
                return CityCompanion.show(p, "campionato/" + division.name() + "/" + page.command(), division.label(), entries);
            }
        }
        if (group.isEmpty()) group = groups.getFirst();
        var clubs = FootballDivisions.group(group);
        var ids = clubs.stream().map(FootballDivisions.Club::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
        var fixtures = season.fixtures().stream().filter(f -> ids.contains(f.home()) && ids.contains(f.away())).toList();

        if (page == LeaguePage.CALENDARIO && net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
                .canSend(p, FootballBoards.Calendar.TYPE)) {
            var calendar = calendar(season.number(), today, member == null ? "" : member.team(), division, fixtures,
                    season.fixtures().stream().allMatch(f -> f.state().equals("played")));
            calendar = calendar.withGroup(group);
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, calendar);
            return 1;
        }

        for (var section : LeaguePage.values())
            if (section != page) entries.add(new CompanionBoard.Entry(section.label, FootballDivisions.groupName(group), command + " " + section.command() + " " + group));

        switch (page) {
            case CALENDARIO -> {
                var next = fixtures.stream().filter(f -> side(p, f) >= 0 && !f.state().equals("played")).findFirst();
                next.ifPresent(f -> entries.add(new CompanionBoard.Entry("Prossima partita · " + matchup(f),
                        matchStatus(f, today), f.day() <= today ? "calcio partita " + f.id() : "")));
                if (member == null) entries.add(new CompanionBoard.Entry("Scegli il tuo club", "La carriera parte dalla Serie D.",
                        "calcio campionato D contratti"));
                for (var f : fixtures) {
                    boolean personal = side(p, f) >= 0;
                    boolean available = personal && f.day() <= today && !f.state().equals("played");
                    if (next.filter(f::equals).isPresent()) continue;
                    entries.add(new CompanionBoard.Entry(matchup(f), matchStatus(f, today),
                            available ? "calcio partita " + f.id() : ""));
                }
                entries.add(new CompanionBoard.Entry(Component.translatable("napuli.football.totw_option"),
                        Component.translatable("napuli.football.cards.catalog"), "calcio totw"));
                if (season.fixtures().stream().allMatch(f -> f.state().equals("played")))
                    entries.add(new CompanionBoard.Entry("Nuova stagione", "Tutte le partite sono concluse.", "calcio nuova_stagione"));
            }
            case CLASSIFICA -> {
                int place = 0;
                for (var row : standings(fixtures,clubs)) {
                    int difference = row.goals() - row.conceded();
                    entries.add(new CompanionBoard.Entry(++place + ". " + name(row.team()) + " · " + row.points() + " pt",
                            "Partite " + row.played() + " · Gol " + row.goals() + "–" + row.conceded()
                                    + " · Diff. " + (difference > 0 ? "+" : "") + difference, ""));
                }
            }
            case CONTRATTI -> {
                if (FootballEmployment.hasContract(p)) {
                    entries.add(new CompanionBoard.Entry(FootballEmployment.summary(p), FootballPractice.roleLabel(p), ""));
                    if (division == current) for (boolean away : new boolean[]{false, true}) {
                        entries.add(new CompanionBoard.Entry(FootballKits.shirt(member.team(), away, false).getHoverName(),
                                Component.literal(name(member.team())), "calcio maglia " + (away ? "trasferta" : "casa")));
                    }
                }
                entries.add(new CompanionBoard.Entry("Profilo", "OVR " + FootballPractice.overall(p) + " · Partite "
                        + FootballPractice.careerMatches(p) + " · Gol " + FootballPractice.careerGoals(p)
                        + " · Passaggi " + FootballPractice.leaguePasses(p) + " · Recuperi " + FootballPractice.leagueRecoveries(p), ""));
                if (current != null && division.ordinal() == current.ordinal() + 1) {
                    var role = FootballPractice.position(p);
                    String performance = switch (role) {
                        case ATTACCANTE -> FootballPractice.careerGoals(p) + "/" + division.roleTarget(role) + " gol";
                        case CENTROCAMPISTA -> FootballPractice.leaguePasses(p) + "/" + division.roleTarget(role) + " passaggi";
                        case DIFENSORE -> FootballPractice.leagueRecoveries(p) + "/" + division.roleTarget(role) + " recuperi";
                    };
                    entries.add(new CompanionBoard.Entry("Requisiti offerta", "OVR " + FootballPractice.overall(p) + "/" + division.overall
                            + " · Partite " + FootballPractice.careerMatches(p) + "/" + division.matches + " · " + performance, ""));
                }
                if (canSign(p,member,division) && (member == null || current != division || member.season() != season.number()))
                    for (var club : clubs) if (member == null || !club.id().equals(member.team()))
                        entries.add(new CompanionBoard.Entry(Component.literal("Provino con " + club.name()),
                                Component.literal(FootballEmployment.terms(club.id()).appearancePay + " € a presenza ufficiale · ")
                                        .append(FootballTrainingProgram.forClub(club.id()).description()), "squadra provino calcio " + club.id()));
                entries.add(new CompanionBoard.Entry("Ritira paga e premi", "Compensi delle partite concluse.", "calcio premi"));
            }
        }
        if (groups.size() > 1)
            entries.add(new CompanionBoard.Entry("Scegli un altro girone", page.label, command + " gironi"));
        for (var tier : FootballDivisions.Division.values()) if (tier != division)
            entries.add(new CompanionBoard.Entry(tier.label(), page.label, "calcio campionato " + tier.name() + " " + page.command()));
        if (page == LeaguePage.CALENDARIO) {
            entries.add(new CompanionBoard.Entry("Carte calciatori", "Bronzo, Argento e Oro", "calcio carte"));
            entries.add(new CompanionBoard.Entry("Squadra della Settimana", "20 selezioni dalle quattro serie", "calcio totw"));
            entries.add(new CompanionBoard.Entry("Squadre di basket", "Serie A e Serie C: provino, allenamenti, campionato", "squadra sport basket"));
            entries.add(new CompanionBoard.Entry("Squadre di pallavolo", "SuperLega e Serie C: provino, allenamenti, campionato", "squadra sport pallavolo"));
            entries.add(new CompanionBoard.Entry("Basket", "Uno contro uno al campetto più vicino", "basket"));
            entries.add(new CompanionBoard.Entry("Pallavolo", "Tre contro tre al campo più vicino", "pallavolo"));
            entries.add(new CompanionBoard.Entry("Tennis", "Due giochi sulla terra rossa", "tennis"));
            entries.add(new CompanionBoard.Entry("Boxe", "Il ring del centro sportivo", "boxe"));
            entries.add(new CompanionBoard.Entry("Kickboxing", "Pugni e calci sul ring", "kickboxing"));
            entries.add(new CompanionBoard.Entry("Judo", "Il tatami del centro sportivo", "judo"));
            entries.add(new CompanionBoard.Entry("Karate", "Kumite sul tatami del centro sportivo", "karate"));
            entries.add(new CompanionBoard.Entry("Kata", "La forma, davanti a cinque giudici", "kata"));
            entries.add(new CompanionBoard.Entry("Atletica", "Sprint cronometrato", "atletica"));
        }
        return CityCompanion.show(p,"campionato/" + division.name() + "/" + page.command(),FootballDivisions.groupName(group) + " · Giorno " + today + " · Stagione " + season.number(),entries);
    }

    static FootballBoards.Calendar calendar(int season, long today, String club, FootballDivisions.Division division,
                                             List<Fixture> fixtures, boolean canRenew) {
        var byDay = new TreeMap<Long, List<FootballBoards.Match>>();
        for (var fixture : fixtures) {
            boolean personal = fixture.home().equals(club) || fixture.away().equals(club);
            var status = switch (fixture.state()) {
                case "played" -> FootballBoards.Status.FINAL;
                case "playing" -> FootballBoards.Status.PLAYING;
                default -> fixture.day() < today ? FootballBoards.Status.DUE
                        : fixture.day() == today ? FootballBoards.Status.TODAY : FootballBoards.Status.SCHEDULED;
            };
            byDay.computeIfAbsent(fixture.day(), day -> new ArrayList<>()).add(new FootballBoards.Match(
                    fixture.id(), name(fixture.home()), name(fixture.away()), color(fixture.home()), color(fixture.away()),
                    fixture.homeGoals(), fixture.awayGoals(), status, personal,
                    personal && fixture.day() <= today && status != FootballBoards.Status.FINAL));
        }
        var rounds = byDay.entrySet().stream().map(entry -> new FootballBoards.Round(entry.getKey(), List.copyOf(entry.getValue()))).toList();
        int preferred = 0;
        for (int i = 0; i < rounds.size(); i++) {
            var round = rounds.get(i);
            if (round.day() <= today) preferred = i;
            if (round.day() >= today || round.matches().stream().anyMatch(FootballBoards.Match::playable)) {
                preferred = i;
                break;
            }
        }
        return new FootballBoards.Calendar(division.name(), season, today, club.isEmpty() ? "" : name(club),
                canRenew, preferred, rounds);
    }

    private static String matchup(Fixture fixture) {
        return name(fixture.home()) + " – " + name(fixture.away());
    }

    private static String matchStatus(Fixture f, long today) {
        String status = switch (f.state()) {
            case "played" -> "Finale " + f.homeGoals() + "–" + f.awayGoals();
            case "playing" -> "Riprendi · " + f.homeGoals() + "–" + f.awayGoals();
            default -> f.day() == today ? "Oggi" : f.day() < today ? "Da giocare" : "Tra " + (f.day() - today) + " g";
        };
        return "Giorno " + f.day() + " · " + status;
    }

    static void tick(ServerLevel city){
        ContinentalFootball.tick(city);
        var s=season(city);long day=NapoliBroadcast.day(city);
        var fixtures = new ArrayList<Fixture>(s.fixtures().size());
        var completed = new ArrayList<Fixture>();
        int batch = 260;
        for (var fixture : s.fixtures()) {
            if (batch == 0 || !fixture.state().equals("scheduled") || day <= fixture.day() + 1) {
                fixtures.add(fixture);
                continue;
            }
            var random = new Random(31L * s.number() + fixture.id().hashCode());
            var score = UltimateMatch.simulate(UltimatePromotions.squad(fixture.home()), UltimatePromotions.squad(fixture.away()), random);
            int home = score.home(), away = score.away();
            var played = new Fixture(fixture.id(), fixture.home(), fixture.away(), fixture.day(), home, away, 3000,
                    "played", Map.of(), fixture.day() + 2);
            fixtures.add(played);
            completed.add(played);
            batch--;
        }
        if (!completed.isEmpty()) {
            var updated = new Season(s.number(), s.opened(), List.copyOf(fixtures));
            city.setAttached(SEASON, updated);
            UltimateSpecials.record(city, completed);
            UltimateSpecials.seasonComplete(city, updated, UltimateSpecials.today(city));
        }
    }
    static void register(){
        ContinentalFootball.register();
        FootballBoards.register();
        ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%200==0){var city=s.getLevel(NapoliMap.LEVEL);if(city!=null&&NapoliCivicLife.census(city)!=null)tick(city);}});
        var league=Commands.literal("campionato").executes(c->menu(c.getSource().getPlayerOrException()));
        for (var division : FootballDivisions.Division.values()) {
            var tab = Commands.literal(division.name()).executes(c->menu(c.getSource().getPlayerOrException(),division,LeaguePage.CALENDARIO));
            tab.then(Commands.literal("gironi").executes(c -> menu(c.getSource().getPlayerOrException(),
                    division, LeaguePage.CALENDARIO, "*")));
            for (var page : LeaguePage.values())
                tab.then(Commands.literal(page.command()).executes(c->menu(c.getSource().getPlayerOrException(),division,page))
                        .then(Commands.argument("girone", StringArgument.word()).executes(c->menu(c.getSource().getPlayerOrException(),
                                division, page, StringArgument.getString(c, "girone")))));
            league.then(tab);
        }
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(FootballCards.TYPE, FootballCards.CODEC);
        var weekly = Commands.literal("totw").executes(c -> FootballCardBook.show(c.getSource().getPlayerOrException(), true, null))
                .then(Commands.argument("settimana", net.minecraft.commands.arguments.IntegerArgument.integer(1))
                        .executes(c -> FootballCardBook.show(c.getSource().getPlayerOrException(), true,
                                net.minecraft.commands.arguments.IntegerArgument.getInteger(c, "settimana") - 1)));
        var shirt = Commands.literal("maglia").executes(c -> FootballKits.collect(c.getSource().getPlayerOrException(), false))
                .then(Commands.literal("casa").executes(c -> FootballKits.collect(c.getSource().getPlayerOrException(), false)))
                .then(Commands.literal("trasferta").executes(c -> FootballKits.collect(c.getSource().getPlayerOrException(), true)));
        var nationality = Commands.literal("nazionalita").then(Commands.argument("paese", StringArgument.word())
                .executes(c -> FootballCardBook.setNationality(c.getSource().getPlayerOrException(),
                        StringArgument.getString(c, "paese"))));
        CommandRegistrationCallback.EVENT.register((d,a,e)->d.register(Commands.literal("calcio").then(league).then(weekly)
                .then(shirt).then(nationality)
                .then(Commands.literal("sport").executes(c -> CityCompanion.show(c.getSource().getPlayerOrException(),
                        "sport", Component.translatable("napuli.football.calendar.sports"), List.of(
                                new CompanionBoard.Entry("Squadre di basket", "Serie A e Serie C: provino, allenamenti, campionato", "squadra sport basket"),
                                new CompanionBoard.Entry("Squadre di pallavolo", "SuperLega e Serie C: provino, allenamenti, campionato", "squadra sport pallavolo"),
                                new CompanionBoard.Entry("Basket", "Uno contro uno al campetto più vicino", "basket"),
                                new CompanionBoard.Entry("Pallavolo", "Tre contro tre al campo più vicino", "pallavolo"),
                                new CompanionBoard.Entry("Tennis", "Due giochi sulla terra rossa", "tennis"),
                                new CompanionBoard.Entry("Boxe", "Il ring del centro sportivo", "boxe"),
                                new CompanionBoard.Entry("Judo", "Il tatami del centro sportivo", "judo"),
                                new CompanionBoard.Entry("Karate", "Kumite sul tatami del centro sportivo", "karate"),
                                new CompanionBoard.Entry("Kata", "La forma, davanti a cinque giudici", "kata"),
                                new CompanionBoard.Entry("Atletica", "Sprint cronometrato", "atletica")))))
                .then(Commands.literal("carte").executes(c -> FootballCardBook.show(c.getSource().getPlayerOrException(), false, null)))
                .then(Commands.literal("quartiere").then(Commands.argument("nome",StringArgument.word()).suggests(SuggestionProviders.serverOnly((server,c,b)->{for(var division:FootballDivisions.Division.values())for(var team:division.clubs)b.suggest(team.id());return b.buildFuture();})).executes(c->Squads.footballTryout(c.getSource().getPlayerOrException(),StringArgument.getString(c,"nome"),-1))))
                .then(Commands.literal("partita").then(Commands.argument("id",StringArgument.greedyString()).executes(c->start(c.getSource().getPlayerOrException(),StringArgument.getString(c,"id")))))
                .then(Commands.literal("premi").executes(c->claim(c.getSource().getPlayerOrException()))).then(Commands.literal("nuova_stagione").executes(c->next(c.getSource().getPlayerOrException())))));
    }
    private CityLeague(){}
}
