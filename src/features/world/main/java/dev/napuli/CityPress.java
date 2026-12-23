package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Server-owned, bounded wire service shared by the two desks: the facts of the city, the bulletin, the tables. {@link PressWriter}
 * turns the facts into articles, in two voices. open: 0 Il Golfo, 1 Il Vicolo, 2 the weather page, 3 the city pages, -1 only an
 * update for who is already reading; +10 = a printed copy, which stays as it was on the day it was bought.
 */
public record CityPress(int open,long day,String clock,long seed,int degrees,String weather,String forecast,String sport,
                        List<String> stories,List<CityWeather.Day> days,List<String> board) implements CustomPacketPayload {
    static final int MAX_LINES=128;
    public static final Type<CityPress> TYPE=new Type<>(Napuli.id("city_press"));
    public static final StreamCodec<RegistryFriendlyByteBuf,CityPress> CODEC=StreamCodec.of((b,p)->{
        b.writeInt(p.open);
        b.writeVarLong(p.day);
        b.writeUtf(p.clock);
        b.writeLong(p.seed);
        b.writeInt(p.degrees);
        for (String line:List.of(p.weather,p.forecast,p.sport)) b.writeUtf(line);
        lines(b,p.stories);
        b.writeVarInt(p.days.size());
        for (var d:p.days) CityWeather.Day.write(b,d);
        lines(b,p.board);
    },b->new CityPress(b.readInt(),b.readVarLong(),b.readUtf(),b.readLong(),b.readInt(),b.readUtf(),b.readUtf(),b.readUtf(),lines(b),days(b),lines(b)));
    static final Codec<CityPress> SAVED=RecordCodecBuilder.create(i->i.group(Codec.INT.fieldOf("open").forGetter(CityPress::open),Codec.LONG.fieldOf("day").forGetter(CityPress::day),
            Codec.STRING.fieldOf("clock").forGetter(CityPress::clock),Codec.LONG.fieldOf("seed").forGetter(CityPress::seed),Codec.INT.fieldOf("degrees").forGetter(CityPress::degrees),
            Codec.STRING.fieldOf("weather").forGetter(CityPress::weather),Codec.STRING.fieldOf("forecast").forGetter(CityPress::forecast),Codec.STRING.fieldOf("sport").forGetter(CityPress::sport),
            Codec.STRING.listOf(0,MAX_LINES).fieldOf("stories").forGetter(CityPress::stories),CityWeather.Day.CODEC.listOf(1,8).fieldOf("days").forGetter(CityPress::days),
            Codec.STRING.listOf(0,MAX_LINES).fieldOf("board").forGetter(CityPress::board)).apply(i,CityPress::new));
    private static void lines(RegistryFriendlyByteBuf b,List<String> all) {
        b.writeVarInt(all.size());
        for (String line:all) b.writeUtf(line);
    }
    private static List<String> lines(RegistryFriendlyByteBuf b) {
        int n=b.readVarInt();
        if(n<0 || n>MAX_LINES) throw new IllegalArgumentException("Invalid newspaper");
        var lines=new ArrayList<String>();
        for(int i=0;i<n;i++) lines.add(b.readUtf());
        return List.copyOf(lines);
    }
    private static List<CityWeather.Day> days(RegistryFriendlyByteBuf b) {
        int n=b.readVarInt();
        if(n<1 || n>8) throw new IllegalArgumentException("Invalid bulletin");
        var days=new ArrayList<CityWeather.Day>();
        for(int i=0;i<n;i++) days.add(CityWeather.Day.read(b));
        return List.copyOf(days);
    }
    @Override public Type<CityPress> type(){return TYPE;}
    public String date(){return Hud.date(day);}
    public boolean printed(){return open>=10;}

    public record Close() implements CustomPacketPayload {
        public static final Type<Close> TYPE=new Type<>(Napuli.id("press_close"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Close> CODEC=StreamCodec.unit(new Close());
        @Override public Type<Close> type(){return TYPE;}
    }
    /** a copy to take away, for one euro */
    public record Buy(int paper) implements CustomPacketPayload {
        public static final Type<Buy> TYPE=new Type<>(Napuli.id("press_buy"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Buy> CODEC=StreamCodec.of((b,p)->b.writeVarInt(p.paper),b->new Buy(b.readVarInt()));
        @Override public Type<Buy> type(){return TYPE;}
    }

    private static final AttachmentType<List<String>> HISTORY=AttachmentRegistry.<List<String>>builder()
            .persistent(Codec.STRING.listOf()).buildAndRegister(Napuli.id("cronaca_napoli"));
    private static final AttachmentType<Boolean> READING=AttachmentRegistry.create(Napuli.id("reading_news"));

    static void report(ServerLevel city,String desk,BlockPos pos,String headline) {
        var items=new ArrayList<>(city.getAttachedOrElse(HISTORY,List.of()));
        String line=desk+"|"+Hud.date(NapoliBroadcast.day(city)).substring(0,5)+" "+Hud.clock((int)NapoliBroadcast.time(city))
                +"|"+headline.replace('|','/')+"|X "+pos.getX()+"  Z "+pos.getZ();
        // The same card game ends many times a day: the page keeps the last result, not all of them.
        String subject=headline.split(" - ",2)[0];
        if (headline.contains(" - ")) items.removeIf(old->{var p=old.split("[|]",4);return p.length==4 && p[2].startsWith(subject+" - ");});
        items.addFirst(line);
        while (items.size()>24) items.removeLast();
        city.setAttached(HISTORY,List.copyOf(items));
    }

    static CityPress edition(ServerLevel city,int open) {
        int now=(int)NapoliBroadcast.time(city);
        long day=NapoliBroadcast.day(city), seed=city.getSeed();
        var days=CityWeather.bulletin(seed,day);
        String forecast=CityWeather.running(city)?CityWeather.speech(days,now):"Meteo stabile: il cielo resta com'è finché qualcuno non lo cambia.";
        var f=NapoliBroadcast.fixture(day);
        String sport="Nessuna diretta del Napoli in programma oggi.";
        if (f!=null) {
            var match=NapoliBroadcast.match(day);
            sport="Napoli - "+f.opponent+"  "+(now<f.kickoff?"alle "+Hud.clock(f.kickoff):
                    now<f.fullTime?"in corso":"finale "+match.napoli()+" - "+match.juventus());
        }
        var rows=new ArrayList<>(city.getAttachedOrElse(HISTORY,List.of()));
        String status=CityEvents.active(city)?"In corso":now<8500?"Oggi":"Concluso";
        rows.add("Comune|"+status+" 14:30|"+CityEvents.label(CityEvents.event(day))+"|Napoli");
        for(var venue:NapoliEventCatalogue.VENUES) {
            if (!venue.open(now)) continue;
            var place=NapoliAtlas.find(venue.place());
            rows.add("Quartieri|"+Hud.clock(venue.opens())+"|"+venue.scene(seed,day).title()+"|"+place.name());
        }
        return new CityPress(open,day,Hud.clock(now),seed,CityWeather.degrees(seed,day,now),CityWeather.now(city).label,forecast,sport,
                List.copyOf(rows.subList(0,Math.min(MAX_LINES,rows.size()))),days,board(city,day));
    }

    /** C = a line of the table, F = a match, R = a record of the games hall */
    private static List<String> board(ServerLevel city,long day) {
        var out=new ArrayList<String>();
        try {
            var season=CityLeague.season(city);
            var clubs=FootballDivisions.group("A");
            var ids=new HashSet<String>();
            for (var club:clubs) ids.add(club.id());
            int place=0;
            for (var s:CityLeague.standings(season.fixtures(),clubs)) {
                if (++place>8 && !CityLeague.name(s.team()).equals("Napoli")) continue;
                out.add("C|"+place+"|"+CityLeague.name(s.team())+"|"+s.points()+"|"+s.played());
            }
            season.fixtures().stream().filter(m->ids.contains(m.home()) && m.state().equals("played")).sorted(Comparator.comparingLong(CityLeague.Fixture::day).reversed()).limit(4)
                    .forEach(m->out.add("F|"+CityLeague.name(m.home())+"|"+CityLeague.name(m.away())+"|"+m.homeGoals()+" - "+m.awayGoals()));
            season.fixtures().stream().filter(m->ids.contains(m.home()) && m.state().equals("scheduled") && m.day()>=day).sorted(Comparator.comparingLong(CityLeague.Fixture::day)).limit(4)
                    .forEach(m->out.add("F|"+CityLeague.name(m.home())+"|"+CityLeague.name(m.away())+"|"+Hud.date(m.day()).substring(0,5)));
        } catch (RuntimeException e) { Napuli.LOGGER.warn("The sports desk has no table today", e); }
        out.addAll(GameRecords.lines(city));
        return List.copyOf(out);
    }

    static int open(ServerPlayer player,int desk) {
        var city=player.level().getServer().getLevel(RealNaples.LEVEL);
        if (city==null || !ServerPlayNetworking.canSend(player,TYPE)) return 0;
        player.setAttached(READING,true);
        ServerPlayNetworking.send(player,edition(city,desk));
        return 1;
    }

    /** the copy in the hand keeps the edition of the day it was bought */
    static ItemStack copy(CityPress news,int paper) {
        var stack=new ItemStack(Napuli.QUOTIDIANO);
        var printed=new CityPress(10+paper,news.day,news.clock,news.seed,news.degrees,news.weather,news.forecast,news.sport,
                news.stories.subList(0,Math.min(32,news.stories.size())),news.days,news.board);
        var tag=SAVED.encodeStart(NbtOps.INSTANCE,printed).getOrThrow();
        CustomData.update(DataComponents.CUSTOM_DATA,stack,root->root.put("giornale",tag));
        stack.set(DataComponents.CUSTOM_NAME,Component.literal((paper==0?"Il Golfo":"Il Vicolo")+" del "+Hud.date(news.day)).withStyle(s->s.withItalic(false)));
        stack.set(DataComponents.ITEM_MODEL,Napuli.id(paper==0?"giornale_golfo":"giornale_vicolo"));
        return stack;
    }
    static Optional<CityPress> read(ItemStack stack) {
        var data=stack.get(DataComponents.CUSTOM_DATA);
        if (data==null) return Optional.empty();
        var tag=data.copyTag().get("giornale");
        return tag==null?Optional.empty():SAVED.parse(NbtOps.INSTANCE,tag).result();
    }
    static boolean buy(ServerPlayer p,int paper) {
        var city=p.level().getServer().getLevel(RealNaples.LEVEL);
        if (city==null || paper<0 || paper>1 || !p.isAlive() || p.isSpectator() || !p.getAttachedOrElse(READING,false)) return false;
        if (NapoliStreet.cash(p)<1) { NapoliNotice.show(p,Component.literal("Ti serve un euro per il giornale.")); return false; }
        NapoliStreet.credit(p,-1,"purchase");
        var stack=copy(edition(city,paper),paper);
        p.getInventory().placeItemBackInInventory(stack,net.minecraft.util.Prediction.SERVER_ONLY);
        p.level().playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN,net.minecraft.sounds.SoundSource.PLAYERS,.8f,.9f);
        NapoliNotice.show(p,Component.literal("Hai comprato una copia de "+(paper==0?"Il Golfo":"Il Vicolo")+". Clicca con il giornale in mano per rileggerla."));
        return true;
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE,CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Close.TYPE,Close.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Buy.TYPE,Buy.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Close.TYPE,(msg,ctx)->ctx.player().removeAttached(READING));
        ServerPlayNetworking.registerGlobalReceiver(Buy.TYPE,(msg,ctx)->buy(ctx.player(),msg.paper()));
        CityWeather.register();
        ServerTickEvents.END_SERVER_TICK.register(server->{
            var city=server.getLevel(RealNaples.LEVEL);
            if(city==null) return;
            HarbourRescue.tick(city);
            if(server.getTickCount()%40!=0) return;
            CityPress snapshot=null;
            for(var p:server.getPlayerList().getPlayers()) if(p.getAttachedOrElse(READING,false)) {
                if(snapshot==null) snapshot=edition(city,-1);
                ServerPlayNetworking.send(p,snapshot);
            }
        });
    }
}
