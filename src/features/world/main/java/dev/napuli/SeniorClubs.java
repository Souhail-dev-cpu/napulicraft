package dev.napuli;

import java.util.*;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.core.component.DataComponents;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import static dev.napuli.NapoliResident.Role.*;
import static dev.napuli.CityGestures.Gesture.*;

final class SeniorClubs extends NeighbourGroup {
    enum Game { BOCCE, TIFO, SCOPA, DAMA, SCACCHI }
    record Site(String id,String title,BlockPos at,Game game) {}
    static final List<Site> SITES=List.of(
        new Site("bocciodromo","Bocce in Villa",new BlockPos(-1448,66,408),Game.BOCCE),
        new Site("club_azzurro","Cuore Azzurro",new BlockPos(-4600,99,760),Game.TIFO),
        new Site("club_mergellina","Club Mergellina",new BlockPos(-2392,65,728),Game.SCACCHI),
        new Site("circolo_scopa","Scopa al Mercato",new BlockPos(1480,67,-1272),Game.SCOPA),
        new Site("circolo_dama","Dama alla Sanita'",new BlockPos(-648,141,-2808),Game.DAMA));

    private static final AttachmentType<List<BlockPos>> BUILT=AttachmentRegistry.<List<BlockPos>>builder()
            .persistent(BlockPos.CODEC.listOf()).buildAndRegister(Napuli.id("circoli_quartiere"));
    private static final Map<Site,SeniorClubs> active=new HashMap<>();
    static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> active.clear());
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            var city=s.getLevel(RealNaples.LEVEL);
            if (city==null) return;
            if (s.getTickCount()%20==0) for (var site:SITES) {
                var o=site.at;
                boolean near=city.hasChunkAt(o) && city.players().stream().anyMatch(p -> p.blockPosition().closerThan(o,52));
                long time=NapoliBroadcast.time(city);
                if (near && build(city,site) && time>=1000 && time<16000 && intact(city,site)) {
                    active.computeIfAbsent(site,k -> new SeniorClubs(city,k));
                } else {
                    var club=active.remove(site);
                    if (club!=null) club.close();
                }
            }
            for (var club:active.values()) club.tick();
        });
    }

    private static net.minecraft.world.level.block.Block material(String name) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name));
    }

    private static boolean intact(ServerLevel city,Site site) {
        if (site.game==Game.BOCCE) return city.getBlockState(site.at.below()).is(material("yellow_terracotta"));
        return city.getBlockState(site.at).is(RealDecor.get("tavolo").getBlock())
                && city.getBlockState(site.at.east()).is(RealInteriors.own("sedia_imbottita",Direction.WEST).getBlock())
                && city.getBlockState(site.at.west()).is(RealInteriors.own("sedia_imbottita",Direction.EAST).getBlock());
    }

    // All five footprints fit inside one chunk. Check the entire plot before changing anything.
    static boolean build(ServerLevel city,Site site) {
        var o=site.at;
        var done=city.getAttachedOrElse(BUILT,List.of());
        if (done.contains(o)) return true;
        for (var p:BlockPos.betweenClosed(o.offset(-4,-1,-5),o.offset(4,4,5))) {
            var state=city.getBlockState(p);
            if (p.getY()<o.getY()) {
                if (!(state.getBlock() instanceof RealGround.Sloped) && !state.is(Blocks.GRASS_BLOCK)) return false;
            } else if (!state.isAir() && !state.is(Blocks.SHORT_GRASS) && !state.is(Blocks.FERN)
                    && !state.is(Blocks.DANDELION) && !state.is(Blocks.POPPY)) return false;
        }
        boolean lane=site.game==Game.BOCCE, fan=site.game==Game.TIFO || site.game==Game.SCACCHI;
        var trim=(fan?material("light_blue_concrete"):lane?material("green_concrete"):material("red_terracotta")).defaultBlockState();
        for (int x=-4;x<=4;x++) for (int z=-5;z<=5;z++) {
            var p=o.offset(x,0,z);
            int a=Math.abs(x);
            if (!city.getBlockState(p).isAir()) city.removeBlock(p,false);
            city.setBlockAndUpdate(p.below(),(lane && a<=1 ? material("yellow_terracotta") :
                    a==4 || Math.abs(z)==5 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_SANDSTONE).defaultBlockState());
            if (a==4 && (Math.abs(z)==4 || z==0) || z==-4)
                for(int y=0;y<4;y++) city.setBlockAndUpdate(p.above(y),a==4?Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState():
                        y==0?trim:material("white_terracotta").defaultBlockState());
            if (!lane || z<-1 || z>=3) {
                city.setBlockAndUpdate(p.above(4),a==4 || Math.abs(z)==5 ? trim:Blocks.SPRUCE_SLAB.defaultBlockState());
                if (a==2 && Math.abs(z)==3) city.setBlockAndUpdate(p.above(3),Blocks.SHROOMLIGHT.defaultBlockState());
            }
            if (lane && (a==2 && Math.abs(z)<4 || a<=2 && z==-3))
                city.setBlockAndUpdate(p,Blocks.OAK_SLAB.defaultBlockState());
        }
        for (int side:new int[]{-1,1}) {
            city.setBlockAndUpdate(o.offset(side*3,0,4),RealDecor.get("palma_in_vaso"));
            for (int z=-2;z<=1;z++) city.setBlockAndUpdate(o.offset(side*3,0,z),
                    RealInteriors.own("sedia_imbottita",side<0?Direction.EAST:Direction.WEST));
            for (int y=1;y<=3;y++) city.setBlockAndUpdate(o.offset(side*3,y,-4),y==2?material("white_concrete").defaultBlockState():trim);
            if (!lane) city.setBlockAndUpdate(o.offset(side,0,0),RealInteriors.own("sedia_imbottita",side<0?Direction.EAST:Direction.WEST));
        }
        if (!lane) city.setBlockAndUpdate(o,RealDecor.get("tavolo"));
        if (fan) for (int x=-2;x<=2;x++) for (int y=1;y<=3;y++)
            city.setBlockAndUpdate(o.offset(x,y,-4), (y==2 || x==0 ? material("light_blue_concrete"):material("blue_concrete")).defaultBlockState());
        var sign=o.offset(0,3,5);
        var plate=StreetFurniture.state("insegna_negozio",2);
        city.setBlockAndUpdate(sign,plate);
        if (city.getBlockEntity(sign) instanceof StreetFurniture.Name label) {
            label.with(site.title).setChanged();
            city.sendBlockUpdated(sign,plate,plate,2);
        }
        var copy=new ArrayList<>(done);
        copy.add(o);
        city.setAttached(BUILT,List.copyOf(copy));
        return true;
    }

    final Game game;
    final String title;
    final ArrayList<Integer> deck=new ArrayList<>(), table=new ArrayList<>();
    final int[] score=new int[2];
    double targetX,targetZ,best;
    int leader;
    SeniorClubs(ServerLevel city,Site site) {
        super(city,site.at);
        game=site.game;
        title=site.title;
        boolean lane=game==Game.BOCCE;
        for (int i=0;i<2;i++) {
            var pos=at.offset(i*2-1,0,lane?3:0);
            var npc=actor(pos,lane?180:i==0?-90:90,i==0?PASSERBY:NONNA,i==0?6:0,
                    i==0?"Don Antonio":"Donna Rosa",site.title+" - Facciamo una partita?");
            if (!lane) CityMovement.sitAt(npc,pos,-.23,.5);
        }
        var chair=at.offset(-3,0,1);
        CityMovement.sitAt(actor(chair,-90,PASSERBY,14,"Don Gino","Io tengo il punteggio!"),chair,-.23,.5);
        if (game==Game.SCOPA || game==Game.TIFO) {
            hand(0,3);
            hand(1,3);
        }
        panel("Antonio  0 - 0  Rosa");
        if (game==Game.TIFO || game==Game.SCACCHI) {
            var other=at.offset(3,0,-1);
            CityMovement.sitAt(actor(other,90,PASSERBY,0,"Don Enzo","Forza Napoli sempre!"),other,-.23,.5);
        }
    }

    private void hand(int player,int count) {
        var stack=new ItemStack(Items.PAPER);
        if (count>0) stack.set(DataComponents.ITEM_MODEL,Napuli.id("mano_scopa_"+count));
        var npc=people.get(player);
        npc.setDropChance(EquipmentSlot.OFFHAND,0);
        npc.setItemSlot(EquipmentSlot.OFFHAND,count==0?ItemStack.EMPTY:stack);
    }

    private void panel(String line) {
        displayLine(at.offset(0,2,-3),line,age==0);
        displayLine(at.offset(0,3,5),line.equals("Intervallo")?title:title+" | "+line,false);
    }

    private void displayLine(BlockPos pos,String line,boolean create) {
        var plate=StreetFurniture.state("insegna_negozio",2);
        if (create && level.getBlockState(pos).isAir()) level.setBlockAndUpdate(pos,plate);
        if (level.getBlockState(pos).equals(plate) && level.getBlockEntity(pos) instanceof StreetFurniture.Name label) {
            label.with(line).setChanged();
            level.sendBlockUpdated(pos,plate,plate,2);
        }
    }

    @Override void tick() {
        super.tick();
        int turn=(age-1)/120, phase=(age-1)%120, player=turn%2;
        if (game!=Game.BOCCE && phase==54) people.get(player).animate(NONE,0);
        if (game==Game.BOCCE) {
            if (phase==0) {
                if (turn%4==0) {
                    clearProps();
                    prop("boccia_2",0,.055,-2);
                    best=Double.MAX_VALUE;
                }
                panel("Bocce "+score[0]+"-"+score[1]+" | "+name(player));
                targetX=level.getRandom().nextDouble()*1.8-.9;
                targetZ=level.getRandom().nextDouble()*1.4-2.25;
                prop("boccia_"+player,0,.105,2.4);
                if (turn==0 || turn%4==1 || turn%4==2) say(player,player==0?"Occhio al pallino!":"Mo' te la sposto!",WAVE);
            }
            if (phase<=40 && phase%2==0) {
                double t=1-Math.pow(1-phase/40.,2);
                props.getLast().setPos(at.getX()+.5+targetX*t,at.getY()+.105,at.getZ()+.5+2.4+(targetZ-2.4)*t);
                if (phase==40) {
                    double distance=Math.hypot(targetX,targetZ+2);
                    if (distance<best) { best=distance; leader=player; }
                    if (turn%4==3) {
                        score[leader]++;
                        panel(name(leader)+" a punto | "+score[0]+"-"+score[1]);
                        say(2,(leader==0?"Rosse":"Blu")+" a punto! "+score[0]+" a "+score[1],HAPPY);
                    }
                }
            }
        } else if (game==Game.SCACCHI) {
            chess(phase);
        } else if (game==Game.DAMA) {
            slide(turn,phase);
        } else {
            scopa(player,phase);
            if (game==Game.TIFO && turn%3==2 && phase==0)
                say(turn%2+2,new String[]{"Forza Napoli!","Ma quello era rigore!","Al Maradona ci andiamo insieme?","Serve un cambio a centrocampo!"}[turn/3%4],SHOUT);
        }
    }

    static int capture(List<Integer> cards,int rank) {
        for(int i=0;i<cards.size();i++) if(cards.get(i)%10+1==rank) return 1<<i;
        return sums(cards,rank,0);
    }

    private static int sums(List<Integer> cards,int rank,int from) {
        for(int i=from;i<cards.size();i++) {
            int left=rank-cards.get(i)%10-1;
            if (left<0) continue;
            int rest=left==0?0:sums(cards,left,i+1);
            if (left==0 || rest!=0) return rest | (1<<i);
        }
        return 0;
    }

    // Two short, legal demonstrations. A file runs along Z, ranks along X.
    private static final String[][] GAMES={
        {"e2e4","e7e5","f1c4","b8c6","d1h5","g8f6","h5f7"},
        {"e2e4","e7e5","g1f3","d7d6","f1c4","c8g4","b1c3","g7g6","f3e5","g4d1","c4f7","e8e7","c3d5"}
    };
    private final Display.ItemDisplay[] chessmen=new Display.ItemDisplay[64];
    private int gameIndex,ply;

    private static int squareIndex(String move,int i) {
        return 8*(move.charAt(i)-'a')+move.charAt(i+1)-'1';
    }

    private void chess(int phase) {
        if (phase==95) people.getFirst().animate(NONE,0);
        if (phase==0 && ply==0) {
            clearProps();
            Arrays.fill(chessmen,null);
            prop("scacchiera_circolo",0,.796,0);
            for (int i=0;i<64;i++) {
                int rank=i%8;
                if (rank>1 && rank<6) continue;
                char type=rank==0 || rank==7 ? "rnbqkbnr".charAt(i/8) : 'p';
                chessmen[i]=prop("scacchi_"+type+(rank<2?0:1),file(i),.804,row(i));
            }
        }
        var moves=GAMES[gameIndex];
        var notation=moves[ply];
        int from=squareIndex(notation,0),to=squareIndex(notation,2);
        String who=ply%2==0?"Bianco":"Nero";
        if (phase==0) panel("Scacchi | "+who+" "+(1+ply/2));
        if (phase==15) {
            String action=notation.substring(0,2)+(chessmen[to]==null?" > ":" x ")+notation.substring(2);
            panel(who+" | "+action);
            say(ply%2,action,TABLE_MOVE);
        }
        if (phase>=15 && phase<=55) {
            double t=(phase-15)/40.;
            moveProp(chessmen[from],file(from)+(file(to)-file(from))*t,.804+.22*Math.sin(t*Math.PI),
                    row(from)+(row(to)-row(from))*t);
            if (phase==55) {
                if (chessmen[to]!=null) {
                    props.remove(chessmen[to]);
                    chessmen[to].discard();
                }
                chessmen[to]=chessmen[from];
                chessmen[from]=null;
                if (ply==moves.length-1) {
                    panel("Scacco matto! | Vince il bianco");
                    CityPress.report(level,"Quartieri",at,title+" - Antonio vince per scacco matto.");
                    people.getFirst().animate(HAPPY,35);
                }
            }
        }
        if (phase==119 && ++ply==moves.length) {
            ply=0;
            gameIndex=(gameIndex+1)%GAMES.length;
        }
    }

    private int card, mask, lastTake;
    private Display.ItemDisplay played;
    private final int[] won=new int[2];
    private final int[] gold=new int[2];
    private final int[][] bestSuit=new int[2][4];
    private static final int[] VALUE={16,12,13,14,15,18,21,10,10,10};
    private static final String[] SUITS={"denari","coppe","bastoni","spade"};

    private void collect(int player,int id) {
        won[player]++;
        if (id<10) gold[player]++;
        if (id==6) score[player]++;
        bestSuit[player][id/10]=Math.max(bestSuit[player][id/10],VALUE[id%10]);
    }

    private void majority(int a,int b) {
        if (a!=b) score[a>b?0:1]++;
    }

    private static int primiera(int[] suits) {
        int sum=0;
        for (int n:suits) {
            if (n==0) return 0;
            sum+=n;
        }
        return sum;
    }

    private static double cardX(int i) { return (i%5-2)*.178; }
    private static double cardZ(int i) { return (.5-i/5)*.28; }

    private void deal() {
        clearProps();
        table.clear();
        Arrays.fill(score,0);
        Arrays.fill(won,0);
        Arrays.fill(gold,0);
        for (var suits:bestSuit) Arrays.fill(suits,0);
        for(int i=0;i<40;i++) deck.add(i);
        Collections.shuffle(deck);
        for(int i=0;i<4;i++) {
            int id=deck.removeLast();
            table.add(id);
            prop("carta_"+id,cardX(i),.796,cardZ(i));
        }
    }

    private void moveProp(Display.ItemDisplay item,double x,double y,double z) {
        item.setPos(at.getX()+.5+x,at.getY()+y,at.getZ()+.5+z);
    }

    private void scopa(int player,int phase) {
        int side=player*2-1;
        if (phase==0) {
            if (deck.isEmpty()) deal();
            if (deck.size()%6==0) {
                hand(0,3);
                hand(1,3);
            }
            panel("Scopa "+score[0]+" - "+score[1]+" | "+name(player)+" gioca");
        }
        if (phase==15) {
            people.get(player).animate(TABLE_MOVE,38);
            card=deck.removeLast();
            mask=capture(table,card%10+1);
            hand(player,deck.size()%6/2);
            played=prop("carta_"+card,side*.62,1.02,-side*.28);
        }
        if (phase>=15 && phase<=45) {
            double t=(phase-15)/30.;
            int slot=mask==0?table.size():Integer.numberOfTrailingZeros(mask);
            moveProp(played,side*.62*(1-t)+cardX(slot)*t,.796+.224*(1-t)+.11*Math.sin(Math.PI*t)+(mask==0?0:.018),
                    -side*.28*(1-t)+cardZ(slot)*t);
        }
        if (phase==45) {
            boolean sweep=mask!=0 && Integer.bitCount(mask)==table.size() && !deck.isEmpty();
            if (sweep) score[player]++;
            String move=(card%10+1)+" di "+SUITS[card/10];
            say(player,sweep?"Scopa!":mask==0?"Lascio il "+move+".":"Prendo col "+move+"!",sweep?HAPPY:TABLE_MOVE);
            panel(name(player)+" | "+move+(sweep?" - Scopa!":mask==0?"":" +"+Integer.bitCount(mask)));
        }
        if (phase>=55 && phase<=79 && mask!=0) {
            double t=(phase-55)/24.;
            for (int i=0;i<=table.size();i++) {
                if (i<table.size() && (mask & 1<<i)==0) continue;
                int slot=i==table.size()?Integer.numberOfTrailingZeros(mask):i;
                moveProp(props.get(i),cardX(slot)*(1-t)+side*.65*t,.8+.22*t+i*.004,cardZ(slot)*(1-t));
            }
        }
        if (phase==80) {
            if (mask==0) table.add(card);
            else {
                lastTake=player;
                collect(player,card);
                props.removeLast().discard();
                for(int i=table.size()-1;i>=0;i--) if ((mask & 1<<i)!=0) {
                    collect(player,table.remove(i));
                    props.remove(i).discard();
                }
                for(int i=0;i<table.size();i++) moveProp(props.get(i),cardX(i),.796,cardZ(i));
            }
            if (deck.isEmpty()) {
                for (int id:table) collect(lastTake,id);
                majority(won[0],won[1]);
                majority(gold[0],gold[1]);
                majority(primiera(bestSuit[0]),primiera(bestSuit[1]));
                CityPress.report(level,"Quartieri",at,title+" - Scopa, Antonio "+score[0]+" a "+score[1]+" con Rosa.");
                panel("Fine | Antonio "+score[0]+" - "+score[1]+" Rosa");
            } else panel("Prese "+won[0]+" - "+won[1]+" | Punti "+score[0]+" - "+score[1]);
        }
    }

    private static String name(int player) { return player==0?"Antonio":"Rosa"; }

    private final int[] board=new int[64];
    private record Move(int from,int to,int captured) {}

    private void dama(int turn) {
        int side=turn%2==0?1:-1;
        var jumps=new ArrayList<Move>();
        var moves=new ArrayList<Move>();
        for (int i=0;i<64;i++) {
            if (board[i]*side<=0) continue;
            for (int dx:new int[]{-1,1}) for (int dz:new int[]{-1,1}) {
                if (Math.abs(board[i])==1 && dx!=side) continue;
                int x=i%8+dx,z=i/8+dz;
                if (x<0 || x>7 || z<0 || z>7) continue;
                int next=x+z*8;
                if (board[next]==0) moves.add(new Move(i,next,-1));
                else if (board[next]*side<0 && x+dx>=0 && x+dx<8 && z+dz>=0 && z+dz<8) {
                    int landing=next+dx+dz*8;
                    if (board[landing]==0) jumps.add(new Move(i,landing,next));
                }
            }
        }
        var options=jumps.isEmpty()?moves:jumps;
        if (options.isEmpty()) {
            say(2,"Partita finita! Facciamo la rivincita?",HAPPY);
            resetBoard();
            panel("Vince "+name(1-turn%2)+"!");
        } else {
            var move=options.get(level.getRandom().nextInt(options.size()));
            moving=move;
            panel(name(turn%2)+" | "+square(move.from)+(move.captured>=0?" x ":" > ")+square(move.to));
            boolean crown=move.to%8==(side==1?7:0) && Math.abs(board[move.from])==1;
            board[move.to]=crown?side*2:board[move.from];
            board[move.from]=0;
            if (move.captured>=0) board[move.captured]=0;
            say(turn%2,crown?"Dama!":move.captured>=0?"Questa me la prendo!":"Tocca a te.",TABLE_MOVE);
        }
    }

    private final Display.ItemDisplay[][] pieces=new Display.ItemDisplay[64][2];
    private Move moving;
    private static double file(int square) { return (square%8-3.5)*.112; }
    private static double row(int square) { return (square/8-3.5)*.112; }
    private static String square(int i) { return ""+(char)('A'+i/8)+(i%8+1); }

    private void slide(int turn,int phase) {
        if (phase==0) {
            if (turn==0) resetBoard();
            panel("Dama "+score[0]+"-"+score[1]+" | "+name(turn%2));
        }
        if (phase==14) dama(turn);
        if (moving==null || phase<14 || phase>54) return;
        int from=moving.from,to=moving.to;
        double t=(phase-14)/40.;
        double smooth=t*t*(3-2*t);
        double height=(moving.captured>=0?.22:.09)*Math.sin(t*Math.PI);
        for (int i=0;i<2;i++) if (pieces[from][i]!=null)
            moveProp(pieces[from][i],file(from)+(file(to)-file(from))*smooth,
                    .819+height+i*.025,row(from)+(row(to)-row(from))*smooth);
        if (phase!=54) return;
        if (moving.captured>=0) {
            int taken=moving.captured;
            for (var piece:pieces[taken]) if (piece!=null) {
                piece.discard();
                props.remove(piece);
            }
            Arrays.fill(pieces[taken],null);
            score[turn%2]++;
        }
        pieces[to]=pieces[from];
        pieces[from]=new Display.ItemDisplay[2];
        if (Math.abs(board[to])==2 && pieces[to][1]==null)
            pieces[to][1]=prop("pedina_"+turn%2,file(to),.844,row(to));
        panel("Prese "+score[0]+"-"+score[1]+" | "+square(from)+(moving.captured>=0?" x ":" > ")+square(to));
        moving=null;
    }

    private void resetBoard() {
        clearProps();
        Arrays.fill(score,0);
        prop("scacchiera_circolo",0,.796,0);
        for (int i=0;i<64;i++) {
            board[i]=(i%8+i/8)%2==0?0:i%8<3?1:i%8>4?-1:0;
            Arrays.fill(pieces[i],null);
            if(board[i]!=0) pieces[i][0]=prop(board[i]>0?"pedina_0":"pedina_1",file(i),.819,row(i));
        }
    }

    @Override void close() {
        if (level.hasChunkAt(at)) panel("Intervallo");
        super.close();
    }
}
