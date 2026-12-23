package dev.napuli.client;

import static dev.napuli.CityText.t;
import com.mojang.blaze3d.platform.InputConstants;
import dev.napuli.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** In-game handsets with model-specific layouts and input timing. */
final class PhoneScreen extends Screen {
    private PhonePacket state;
    private record PendingMessage(UUID peer,String body){}
    private record Bubble(PhonePacket.Text message,List<FormattedCharSequence> lines,String stamp){
        int height(){return lines.size()*10+25;}
    }
    private record MapRun(int x,int y,int width,int color){}
    private String app="home",query="",draft="",numberDraft="",dial="",noteDraft="",calculator="",answer="";
    private String pendingNumber="";
    private PendingMessage pendingSend;
    private final Map<UUID,String> drafts=new HashMap<>();
    private List<PhonePacket.Place> indexedPlaces=List.of();
    private List<String> placeSearchNames=List.of();
    private List<PhonePacket.Service> activeServices=List.of();
    private UUID messageCachePeer;
    private List<PhonePacket.Text> messageCacheSource=List.of();
    private List<List<Bubble>> messageCache=List.of(List.of());
    private List<MapRun> mapRuns=List.of();
    private int mapX,mapZ,mapTick=-10;
    private boolean mapDark;
    private final PhoneGallery gallery=new PhoneGallery();
    private final PhonePhoto camera=new PhonePhoto(this);
    private final OnionBrowser browser=new OnionBrowser();
    private String browserAddress="";
    private VicoliMarket.Product browserProduct;
    private UUID peer,note;
    private int page,ticks,x,y,toastTicks,sendTicks,noteTicks,photoIndex,lastGallerySize=-1;
    private int readyAt, taps;
    private Runnable pendingTap;
    private float scale;
    private EditBox input;
    private Button sendButton;
    private boolean filterDirty,micWasMuted=true,notePending,aiming;
    private Component toast=Component.empty();
    private List<net.minecraft.util.FormattedCharSequence> toastLines;
    private static final int W=248,H=512;
    private static final int HOME_NUMBER_X=22, HOME_NUMBER_Y=218, HOME_NUMBER_WIDTH=204, HOME_NUMBER_HEIGHT=40;

    PhoneScreen(PhonePacket state){
        super(Component.literal(PhoneModel.values()[state.model()].name));
        this.state=state;
        if (flat()) app="discharged";
        else if (state.call()!=null) app="calls";
    }
    PhonePacket snapshot(){return state;}
    List<PhonePacket.Service> serviceRequests(){return activeServices;}
    void services(List<PhonePacket.Service> incoming){
        if(activeServices.equals(incoming))return;
        activeServices=incoming;
        if(app.equals("services")||app.equals("service_activity")||app.equals("service_city"))refreshWidgets();
    }
    String app(){return app;}
    PhonePhoto camera(){return camera;}
    private PhoneModel model(){return PhoneModel.values()[state.model()];}
    boolean iphone(){return state.model()==PhoneModel.IPHONE_18_PRO_MAX.ordinal();}
    private boolean flat(){return iphone() && state.charge()==0;}
    int cameraFrame(){return iphone() ? ticks/10 : ticks;}
    private boolean colorOS(){return model().colorOS();}
    private int homeInk(){return model()==PhoneModel.VIVO_X500_PRO_MAX?0xff2b241e:0xffffffff;}
    private int ink(){return PhoneClient.dark?0xfff3f5fa:0xff182337;}
    private int muted(){return PhoneClient.dark?0xffabb8cc:0xff637086;}
    private int surface(){return PhoneClient.dark?0xff242b3a:0xfffafbff;}
    private int accent(){return iphone()?0xff0066dc:colorOS()?0xff226d52:0xff3759c5;}
    private int accentInk(){return PhoneClient.dark?(colorOS()?0xff8cdbb8:0xffafc0ff):accent();}
    private int numberSurface(){return PhoneClient.dark?0xff29374e:0xffeaf0fb;}
    private int numberInk(){return PhoneClient.dark?0xfff1f5ff:0xff20355a;}
    private int background(){return PhoneClient.dark?0xff121723:iphone()?0xfff2f2f7:colorOS()?0xfff0f3f2:0xffeef0f8;}
    private int px(float v){return x+Math.round(v*scale);}
    private int py(float v){return y+Math.round(v*scale);}
    private long unread(){return state.messages().stream().filter(m->!m.outgoing()&&!m.read()).count();}
    private String name(UUID id){return state.contacts().stream().filter(c->c.id().equals(id)).map(PhonePacket.Contact::name).findFirst().orElseGet(()->state.messages().stream().filter(m->m.peer().equals(id)).map(PhonePacket.Text::name).findFirst().orElse("?"));}
    private PhonePacket.Contact selected(){return state.contacts().stream().filter(c->c.id().equals(peer)).findFirst().orElseGet(()->state.personal().history().stream().filter(c->c.peer().equals(peer)).map(c->new PhonePacket.Contact(c.peer(),c.name(),c.number(),false,false)).findFirst().orElse(null));}
    void update(PhonePacket next){
        boolean reopened=!state.token().equals(next.token());
        boolean wasFlat=flat(), swapped=state.model()!=next.model();
        boolean changed=reopened||state.model()!=next.model()||state.airplane()!=next.airplane()||!state.goal().equals(next.goal())
            ||!state.number().equals(next.number())||!state.contacts().equals(next.contacts())||!state.messages().equals(next.messages())
            ||!state.personal().equals(next.personal())||!state.places().equals(next.places())||(state.call()==null)!=(next.call()==null)
            ||state.call()!=null&&next.call()!=null&&(!state.call().id().equals(next.call().id())||state.call().active()!=next.call().active());
        boolean incoming=next.call()!=null&&next.call().incoming()&&(state.call()==null||!state.call().id().equals(next.call().id()));
        if(reopened){
            activeServices=List.of();
            pendingSend=null;
            pendingNumber="";
            notePending=false;
        }
        if (reopened || swapped) { pendingTap=null; taps=0; }
        state=next;
        if (flat()!=wasFlat || swapped && (iphone() || app.equals("discharged"))) {
            toastTicks=0;
            go(flat()?"discharged":state.call()!=null?"calls":"home");
            return;
        }
        if(!next.status().getString().isBlank()){
            notice(next.status());
            if(notePending&&next.status().equals(t("phone.note_saved"))){notePending=false;if(app.equals("note_edit")){go("notes");return;}}
            if(notePending&&(next.status().equals(t("phone.notes_full"))||next.status().equals(t("phone.invalid_text"))))notePending=false;
            if(pendingSend!=null&&next.status().equals(t("phone.message_sent"))){
                saveInput();
                if(pendingSend.body().equals(drafts.get(pendingSend.peer()))){
                    drafts.remove(pendingSend.peer());
                    if(app.equals("thread")&&pendingSend.peer().equals(peer)){
                        draft="";
                        if(input!=null)input.setValue("");
                    }
                }
                pendingSend=null;
                changed=true;
            }else if(pendingSend!=null&&(next.status().equals(t("phone.unavailable"))||next.status().equals(t("phone.invalid_text"))||next.status().equals(t("phone.unknown_number")))){
                pendingSend=null;
                changed=true;
            }
        }
        if(flat()) return;
        if(!pendingNumber.isEmpty()){
            var contact=next.contacts().stream().filter(c->c.number().equals(pendingNumber)).findFirst().orElse(null);
            if(contact!=null){pendingNumber="";chat(contact.id());return;}
        }
        if(incoming){go("calls");return;}
        if(app.equals("thread")&&next.messages().stream().anyMatch(m->m.peer().equals(peer)&&!m.outgoing()&&!m.read()))request("read",peer.toString(),"");
        if(changed)refreshWidgets();
    }
    private void notice(Component text){toast=text;toastLines=null;toastTicks=120;}
    void photoSaved(boolean success){
        notice(t(success?"phone.photo_saved":"phone.photos_error"));
        if(!success)return;
        gallery.close(minecraft);
        if(app.equals("photos")||app.equals("photo")){app="photos";gallery.load(minecraft);rebuildWidgets();}
    }
    @Override protected void init(){saveInput();messageCachePeer=null;scale=Math.max(.1f,Math.min((width-16f)/W,(height-12f)/H));x=Math.round((width-W*scale)/2);y=Math.round((height-H*scale)/2);build();}
    private void saveInput(){
        if(input==null)return;
        switch(app){case "thread"->{draft=input.getValue();if(peer!=null)drafts.put(peer,draft);}case "note_edit"->noteDraft=input.getValue();case "calls"->dial=input.getValue();case "add_contact","compose"->numberDraft=input.getValue();case "tor"->browserAddress=input.getValue();default->query=input.getValue();}
    }
    private void refreshWidgets(){boolean focus=input!=null&&input.isFocused();int cursor=input==null?0:input.getCursorPosition();saveInput();rebuildWidgets();if(focus&&input!=null){input.setCursorPosition(Math.min(cursor,input.getValue().length()));setFocused(input);}}
    void go(String next){
        pendingTap=null;
        if(flat()) next="discharged";
        saveInput();
        if(app.equals("camera")&&!next.equals("camera")){aiming=false;camera.close();}
        app=next;query="";page=0;if(next.equals("photos"))gallery.load(minecraft);rebuildWidgets();
    }
    private void chat(UUID id){saveInput();peer=id;draft=drafts.getOrDefault(id,"");app="thread";query="";page=0;request("read",id.toString(),"");rebuildWidgets();}
    private void detail(UUID id){saveInput();peer=id;app="contact";query="";page=0;rebuildWidgets();}
    private void back(){
        if(app.equals("tor") && (browserProduct!=null || browser.canBack())){
            if(browserProduct==null)browser.back();
            refreshBrowser();
            return;
        }
        go(switch(app){case "thread","compose","confirm_delete"->"messages";case "contact","add_contact","mycard"->"contacts";case "offers"->"share";case "recents","services"->"calls";case "taxi","service_activity","service_city"->"services";case "note_edit"->"notes";case "photo"->"photos";case "battery"->"settings";default->"home";});
    }
    private void request(String op,String target,String body){PhoneClient.request(state.token(),op,target,body);}
    private void sendMessage(){
        if(peer==null||input==null||input.getValue().isBlank()||pendingSend!=null)return;
        pendingSend=new PendingMessage(peer,input.getValue());sendTicks=0;
        request("message",peer.toString(),pendingSend.body());refreshWidgets();
    }
    // At most one delayed touch. Never sleep the render thread or replay a tap on another screen.
    private void touch(Runnable action) {
        if (!iphone() || flat()) { action.run(); return; }
        if (pendingTap!=null) return;
        readyAt=ticks+switch(taps++%4){case 0->16;case 1->28;case 2->38;default->22;};
        if (state.charge()<20) readyAt+=12;
        pendingTap=action;
    }
    @Override public void tick(){
        super.tick();if(toastTicks>0)toastTicks--;
        if (pendingTap!=null && ticks>=readyAt) {
            var action=pendingTap;
            pendingTap=null;
            action.run();
            if (minecraft.gui.screen()!=this) return;
        }
        if(filterDirty){filterDirty=false;refreshWidgets();}
        if(pendingSend!=null&&++sendTicks>160){pendingSend=null;notice(t("phone.retry"));refreshWidgets();}
        if(notePending&&++noteTicks>160){notePending=false;notice(t("phone.retry"));}
        if(micWasMuted!=PhoneAudio.muted()){micWasMuted=PhoneAudio.muted();if(app.equals("calls"))refreshWidgets();}
        if(app.equals("photos")&&lastGallerySize!=gallery.photos().size()){lastGallerySize=gallery.photos().size();refreshWidgets();}
        if(++ticks%40==0)request("refresh","","");
    }
    @Override public void removed(){pendingTap=null;saveInput();aiming=false;camera.close();gallery.close(minecraft);super.removed();request("close","","");}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void extractBackground(GuiGraphicsExtractor g){}
    private void build(){
        input=null;sendButton=null;
        if (flat()) {
            tap(24,322,200,37,t("phone.recharge"),()->request("charge","",""),0xff343437,true);
            return;
        }
        tap(89,486,70,16,t("phone.home"),()->go("home"),0,false,g->{});
        if(!app.equals("home"))tap(17,43,26,25,Component.literal("‹"),this::back,0,app.equals("camera"));
        switch(app){
            case "home"->{
                int wx=iphone()?22:colorOS()?22:124;
                int wy=iphone()?153:colorOS()?168:78;
                tap(wx,wy,colorOS()?204:100,iphone()?54:colorOS()?41:57,Component.literal("Edicola e meteo"),()->request("press","",""),0,false,g->{});
                String[] icons={"gps","contacts","photos","notes","calculator","settings","about","share"};
                for(int i=0;i<icons.length;i++){String id=icons[i];icon(27+i%4*51,268+i/4*68,id,()->go(id));}
                icon(28,422,"calls",()->go("calls"));icon(79,422,"messages",()->go("messages"));
                icon(130,422,"camera",()->go("camera"));icon(181,422,"services",()->go("services"));
                tap(24,396,53,18,t("phone.sport"),()->request("sport","",""),surface(),false,
                        iphone() ? g->center(g,"Sport",50,401,ink(),46) : null);
                tap(81,396,98,18,Component.literal("Ultimate Team"),()->request("ultimate","",""),surface(),false);
                tap(183,396,41,18,t("phone.tor"),()->go("tor"),surface(),false,g->{
                    g.blit(Napuli.id("textures/phone/icons/tor.png"),187,399,199,411,0,1,0,1);
                    text(g,"Tor",202,401,ink(),20);
                });
                tap(208,35,21,22,t("phone.notifications"),()->go("notifications"),0,false);
                tap(HOME_NUMBER_X,HOME_NUMBER_Y,HOME_NUMBER_WIDTH,HOME_NUMBER_HEIGHT,t("phone.mycard"),()->go("mycard"),0,false,g->{}).setTooltip(null);
                if(state.call()!=null)tap(67,37,126,19,t("phone.active_call",state.call().name()),()->go("calls"),0,false);
            }
            case "tor" -> buildBrowser();
            case "contacts"->{
                tap(24,82,200,43,t("phone.mycard"),()->go("mycard"),numberSurface(),false,g->{
                    text(g,t("phone.mycard").getString(),34,90,muted(),161);
                    drawNumber(g,state.number(),113,106,158,1.08f);
                    center(g,"›",207,102,numberInk(),18);
                }).setTooltip(null);
                tap(201,43,25,25,Component.literal("+"),()->go("add_contact"),0,false);
                edit(24,137,200,27,query,64,t("phone.search"),v->{query=v;page=0;filterDirty=true;});
                var contacts=filteredContacts(true);int start=pageStart(contacts.size(),4);
                for(int i=start;i<Math.min(start+4,contacts.size());i++){var c=contacts.get(i);contact(24,176+(i-start)*57,c,()->detail(c.id()),"");}
                paging(contacts.size(),4,438);
                tap(69,438,110,24,t("phone.exchange"),()->go("share"),surface(),false);
            }
            case "messages"->{
                tap(201,43,25,25,Component.literal("+"),()->go("compose"),0,false);
                edit(24,84,200,27,query,64,t("phone.search"),v->{query=v;page=0;filterDirty=true;});
                var peers=conversations();int start=pageStart(peers.size(),4);
                for(int i=start;i<Math.min(start+4,peers.size());i++){UUID id=peers.get(i);var last=state.messages().stream().filter(m->m.peer().equals(id)).reduce((a,b)->b).orElseThrow();
                    var c=state.contacts().stream().filter(e->e.id().equals(id)).findFirst().orElse(new PhonePacket.Contact(id,last.name(),"",false,false));
                    contact(24,124+(i-start)*72,c,()->chat(id),last.body());
                }
                paging(peers.size(),4,438);
            }
            case "compose","add_contact"->{
                edit(24,133,200,35,numberDraft,32,t("phone.number_hint"),v->numberDraft=v);
                tap(24,187,200,36,t(app.equals("compose")?"phone.save_write":"phone.save_contact"),()->{
                    String value=PhoneNumbers.normalize(input.getValue());if(value.isEmpty()){notice(t("phone.invalid_number"));return;}
                    if(app.equals("compose"))pendingNumber=value;request("add_contact",value,"");
                },accent(),true);
                tap(24,241,200,32,t("phone.exchange"),()->go("share"),surface(),false);
            }
            case "mycard"->{
                tap(24,258,200,38,t("phone.copy_number"),()->copyNumber(state.number()),accent(),true);
                tap(24,311,200,37,t("phone.exchange"),()->go("share"),surface(),false);
            }
            case "share","offers"->{
                tabs(new String[]{"share","offers"},new String[]{"phone.nearby","phone.requests"});
                if(app.equals("share")){
                    var nearby=state.personal().nearby();int start=pageStart(nearby.size(),4);
                    for(int i=start;i<Math.min(start+4,nearby.size());i++){var c=nearby.get(i);contact(24,139+(i-start)*66,c,()->request("share",c.id().toString(),""),t("phone.exchange").getString());}
                    paging(nearby.size(),4,438);
                }else{
                    var offers=state.personal().offers();int start=pageStart(offers.size(),3);
                    for(int i=start;i<Math.min(start+3,offers.size());i++){var o=offers.get(i);int by=125+(i-start)*99;
                        tap(24,by,200,43,Component.literal(o.name()),()->{},surface(),false,g->{text(g,o.name()+" · "+o.seconds()+"s",33,by+8,ink(),183);text(g,PhoneNumbers.format(o.number()),33,by+26,muted(),183);});
                        tap(24,by+47,97,28,t("phone.accept"),()->request("accept_contact",o.token().toString(),""),accent(),true);
                        tap(127,by+47,97,28,t("phone.decline"),()->request("decline_contact",o.token().toString(),""),surface(),false);
                    }paging(offers.size(),3,438);
                }
            }
            case "contact"->{
                var c=selected();if(c!=null){
                    tap(24,239,97,37,t("phone.call"),()->{request("call",c.id().toString(),"");go("calls");},accent(),true);
                    tap(127,239,97,37,t("phone.messages"),()->chat(c.id()),surface(),false);
                    tap(24,295,200,35,t(c.saved()?"phone.remove_contact":"phone.save_contact"),()->request(c.saved()?"remove_contact":"add_contact",c.saved()?c.id().toString():c.number(),""),surface(),false);
                    tap(24,346,200,35,t("phone.copy_number"),()->copyNumber(c.number()),surface(),false);
                }
            }
            case "calls","recents"->{
                if(state.call()!=null){var c=state.call();
                    if(c.incoming()&&!c.active())tap(48,294,152,41,t("phone.answer"),()->request("answer",c.id().toString(),""),0xff28a86c,true);
                    if(c.active()){
                        tap(25,285,96,48,t(PhoneAudio.muted()?"phone.mic_enable":"phone.mic_disable"),()->{PhoneAudio.toggle();rebuildWidgets();},surface(),false);
                        tap(127,285,96,48,t(PhoneAudio.speakerMuted()?"phone.audio_off":"phone.audio_on"),()->{PhoneAudio.toggleSpeaker();rebuildWidgets();},surface(),false);
                    }
                    tap(49,365,150,41,t("phone.end"),()->request("end",c.id().toString(),""),0xffd84b60,true);
                    tap(39,421,170,27,t("phone.call_chat"),()->chat(c.peer()),0,false);
                }else{
                    tabs(new String[]{"calls","recents","contacts"},new String[]{"phone.dialpad","phone.recents","phone.contacts"});
                    if(app.equals("calls")){
                        edit(24,126,200,35,dial,32,t("phone.number_hint"),v->dial=v);
                        String[] keys={"1","2","3","4","5","6","7","8","9","+","0","⌫"};
                        for(int i=0;i<keys.length;i++){String key=keys[i];int bx=37+i%3*61,by=190+i/3*47;
                            tap(bx,by,51,40,Component.literal(key),()->{if(key.equals("⌫"))dial=dial.isEmpty()?"":dial.substring(0,dial.length()-1);else if(dial.length()<32)dial+=key;input.setValue(dial);},surface(),false,g->large(g,key,bx+25,by+11,ink(),1.7f));
                        }
                        tap(70,399,108,39,t("phone.call"),()->{if(!dial.isBlank()){request("call",dial,"");if(PhoneNumbers.normalize(dial).equals(PhoneNumbers.normalize(PhoneServices.TAXI_NUMBER)))go("taxi");}},0xff226d52,true);
                        tap(24,443,200,24,t("phone.services"),()->go("services"),surface(),false);
                    }else{
                        var history=new ArrayList<>(state.personal().history());Collections.reverse(history);int start=pageStart(history.size(),5);
                        for(int i=start;i<Math.min(start+5,history.size());i++){var h=history.get(i);contact(24,125+(i-start)*59,new PhonePacket.Contact(h.peer(),h.name(),h.number(),false,false),()->detail(h.peer()),(h.incoming()?"↙ ":"↗ ")+t("phone.call_"+h.outcome()).getString()+" · "+time(h.time()));}
                        paging(history.size(),5,438);
                    }
                }
            }
            case "services"->{
                serviceTabs();
                tap(24,126,200,46,t("phone.service.pizza_button",PhoneServices.PIZZA_PRICE),()->request("call",PhoneServices.PIZZA_NUMBER,""),surface(),false);
                tap(24,181,200,46,t("phone.service.taxi_button"),()->go("taxi"),surface(),false);
                tap(24,236,200,46,t("phone.mechanic.button",PhoneServices.MECHANIC_PRICE),()->request("call",PhoneServices.MECHANIC_NUMBER,""),surface(),false);
                tap(24,322,200,46,t("phone.service.police_button"),()->request("call","112",""),accent(),true);
                tap(24,377,200,46,t("phone.service.ambulance_button"),()->request("call","118",""),0xff9f3548,true);
            }
            case "service_city"->{
                serviceTabs();
                String[] rows=dev.napuli.Phones.CITY;int start=pageStart(rows.length,5);paging(rows.length,5,438);
                for(int i=start;i<Math.min(start+5,rows.length);i++){var row=rows[i];int y=122+(i-start)*58;tap(24,y,200,50,t("phone.city."+row),()->request("city",row,""),surface(),false,g->{text(g,t("phone.city."+row).getString(),36,y+11,ink(),178);text(g,t("phone.city."+row+".note").getString(),36,y+28,muted(),178);});}
            }
            case "service_activity"->{
                serviceTabs();
                for(int i=0;i<activeServices.size();i++){
                    var service=activeServices.get(i);
                    int row=120+i*84;
                    if(service.pickup()!=null)tap(30,row+53,104,22,t("phone.service.pickup_gps"),()->{
                        request("service_pickup",service.id(),"");
                        go("gps");
                    },accent(),true);
                    if(service.cancellable())tap(140,row+53,78,22,t("phone.service.cancel_request"),
                            ()->request("cancel_service",service.id(),""),numberSurface(),false);
                }
            }
            case "taxi"->{
                edit(24,84,200,27,query,64,t("phone.search"),v->{query=v;page=0;filterDirty=true;});
                var places=filteredPlaces().stream().filter(p->p.position().getY()>=60).toList();int start=pageStart(places.size(),5);
                for(int i=start;i<Math.min(start+5,places.size());i++){var place=places.get(i);
                    tap(24,129+(i-start)*54,200,43,place.name(),()->request("taxi",place.id(),""),surface(),false);}
                paging(places.size(),5,438);
            }
            case "thread"->{
                tap(47,43,151,28,Component.literal(name(peer)),()->detail(peer),0,false);
                tap(202,43,25,25,Component.literal("⋮"),()->go("confirm_delete"),0,false);
                edit(24,385,200,31,draft,256,t("phone.write"),v->{draft=v;drafts.put(peer,v);});
                sendButton=tap(170,426,54,32,t(pendingSend==null?"phone.send":"phone.sending"),this::sendMessage,accent(),true);sendButton.active=pendingSend==null;
                tap(24,426,69,32,t("phone.position"),()->request("share_position",peer.toString(),""),surface(),false);
                tap(99,426,65,32,t("phone.call"),()->{request("call",peer.toString(),"");go("calls");},surface(),false);
                paging(messagePages().size(),1,351);
            }
            case "confirm_delete"->{
                tap(24,202,200,37,t("phone.delete_thread"),()->{request("delete_thread",peer.toString(),"");go("messages");},0xffcf5160,true);
                tap(24,257,200,35,t("phone.cancel"),()->chat(peer),surface(),false);
            }
            case "gps"->{
                edit(24,79,200,27,query,64,t("phone.search"),v->{query=v;page=0;filterDirty=true;});var places=filteredPlaces();int start=pageStart(places.size(),3);
                for(int i=start;i<Math.min(start+3,places.size());i++){var p=places.get(i);tap(24,285+(i-start)*40,200,34,p.name(),()->request("navigate",p.id(),""),surface(),false);}
                paging(places.size(),3,411);
                tap(24,443,200,22,t(state.goal().isEmpty()?"phone.to_napoli":"phone.stop_gps"),()->{if(state.goal().isEmpty()){onClose();minecraft.getConnection().sendCommand("napoli");}else request("stop_gps","","");},0,false);
            }
            case "settings"->{
                String[] labels={"phone.mycard",state.airplane()?"phone.airplane_on":"phone.airplane_off",PhoneClient.dark?"phone.dark_on":"phone.dark_off",CompanionOptions.current.phoneSilent?"phone.silent_on":"phone.silent_off","phone.battery","phone.about"};
                for(int i=0;i<labels.length;i++){int option=i;tap(24,94+i*57,200,46,t(labels[i]),()->{switch(option){case 0->go("mycard");case 1->request("airplane","","");case 2->toggleDark();case 3->toggleSilent();case 4->go("battery");case 5->go("about");}},surface(),false);}
            }
            case "battery"->tap(24,313,200,40,t("phone.recharge"),()->request("charge","",""),accent(),true);
            case "about"->paging(12,6,434);
            case "camera"->{
                tap(99,414,50,50,t("phone.capture"),camera::request,0,false,g->{
                    int ring=0xfff5f7fb;
                    rounded(g,99,414,50,50,25,ring);
                    rounded(g,102,417,44,44,22,0xff121824);
                    rounded(g,104,419,40,40,20,ring);
                });
                tap(25,423,65,32,t("phone.photos"),()->go("photos"),0xff2a3447,true);
            }
            case "photos"->{
                gallery.load(minecraft);var photos=gallery.photos();int start=pageStart(photos.size(),6);
                for(int i=start;i<Math.min(start+6,photos.size());i++){int index=i,bx=24+(i-start)%2*104,by=106+(i-start)/2*91;var p=photos.get(i);
                    tap(bx,by,96,81,Component.literal(p.name()),()->{photoIndex=index;go("photo");},surface(),false,g->drawPhoto(g,p,bx+3,by+3,90,75));
                }
                paging(photos.size(),6,392);
                tap(24,435,200,27,t("phone.photos_folder"),()->PhonePhoto.openFolder(minecraft),surface(),false);
            }
            case "photo"->tap(24,430,200,30,t("phone.photos_folder"),()->PhonePhoto.openFolder(minecraft),surface(),false);
            case "notes"->{
                tap(201,43,25,25,Component.literal("+"),()->{note=null;noteDraft="";go("note_edit");},0,false);
                var notes=new ArrayList<>(state.personal().notes());Collections.reverse(notes);int start=pageStart(notes.size(),5);
                for(int i=start;i<Math.min(start+5,notes.size());i++){var n=notes.get(i);int by=104+(i-start)*62;
                    tap(24,by,200,54,Component.literal(n.body()),()->{note=n.id();noteDraft=n.body();go("note_edit");},surface(),false,g->{paragraph(g,Component.literal(n.body()),34,by+10,179,3,ink());});
                }paging(notes.size(),5,438);
            }
            case "note_edit"->{
                edit(24,103,200,32,noteDraft,256,t("phone.note_hint"),v->noteDraft=v);
                tap(24,353,200,35,t("phone.save_note"),()->{if(!notePending){notePending=true;noteTicks=0;request("save_note",note==null?"":note.toString(),noteDraft);}},accent(),true);
                if(note!=null)tap(24,406,200,32,t("phone.delete_note"),()->{request("delete_note",note.toString(),"");go("notes");},surface(),false);
            }
            case "calculator"->{
                String[] keys={"C","⌫","%","÷","7","8","9","×","4","5","6","−","1","2","3","+","±","0",".","="};
                for(int i=0;i<keys.length;i++){String key=keys[i];int bx=24+i%4*51,by=211+i/4*47;
                    tap(bx,by,46,41,Component.literal(key),()->calculate(key),key.equals("=")?accent():surface(),key.equals("="),g->large(g,key,bx+23,by+13,key.equals("=")?0xffffffff:ink(),1.5f));
                }
            }
            case "notifications"->{
                tap(24,83,63,43,t("phone.airplane_short"),()->request("airplane","",""),state.airplane()?accent():surface(),state.airplane());
                tap(92,83,63,43,t("phone.theme"),this::toggleDark,surface(),false);
                tap(160,83,64,43,t("phone.ringtone"),this::toggleSilent,CompanionOptions.current.phoneSilent?surface():accent(),!CompanionOptions.current.phoneSilent);
                if(!state.personal().offers().isEmpty())tap(24,147,200,49,t("phone.pending_contacts",state.personal().offers().size()),()->go("offers"),surface(),false);
                var peers=conversations().stream().filter(id->state.messages().stream().anyMatch(m->m.peer().equals(id)&&!m.outgoing()&&!m.read())).limit(3).toList();
                for(int i=0;i<peers.size();i++){UUID id=peers.get(i);tap(24,218+i*67,200,54,Component.literal(name(id)),()->chat(id),surface(),false,g->{text(g,name(id),35,230+peers.indexOf(id)*67,ink(),174);text(g,t("phone.unread_messages").getString(),35,247+peers.indexOf(id)*67,muted(),174);});}
            }
            default->{}
        }
    }
    private void edit(int bx,int by,int bw,int bh,String value,int max,Component hint,java.util.function.Consumer<String> listener){
        int left=px(bx+9), right=px(bx+bw-9);
        input=new EditBox(font,left,py(by),Math.max(1,right-left),Math.max(12,py(by+bh)-py(by)),hint){
            @Override public void extractWidgetRenderState(GuiGraphicsExtractor g){
                g.pose().pushMatrix();g.pose().translate(PhoneScreen.this.x,PhoneScreen.this.y);g.pose().scale(scale);
                rounded(g,bx,by,bw,bh,10,isFocused()?accentInk():numberSurface());
                rounded(g,bx+1,by+1,bw-2,bh-2,9,surface());
                g.pose().popMatrix();
                g.pose().pushMatrix();g.pose().translate(0,(getHeight()-PhoneScreen.this.font.lineHeight)/2);
                super.extractWidgetRenderState(g);
                g.pose().popMatrix();
            }
        };
        input.setBordered(false);input.setTextShadow(false);input.setTextColor(ink());input.setTextColorUneditable(muted());
        input.setMaxLength(max);input.setValue(value);
        input.setHint(Component.literal(NapoliScreen.fit(font,hint.getString(),Math.max(1,right-left))).withColor(muted()&0xffffff));
        input.setResponder(listener);addRenderableWidget(input);
    }

    private void refreshBrowser(){
        browserAddress=browser.current().address();
        browserProduct=null;
        page=0;
        rebuildWidgets();
    }

    private void browse(){
        browser.navigate(browserAddress);
        refreshBrowser();
    }

    private void buildBrowser(){
        var current=browser.current();
        int violet=PhoneClient.dark?0xff8e64c7:0xff64418b;
        edit(24,82,167,28,browserAddress,384,t("phone.tor_address"),v->browserAddress=v);
        input.setCursorPosition(0);
        tap(196,82,28,28,t("phone.tor_go"),this::browse,violet,true,g->large(g,"›",210,89,0xffffffff,1.3f));
        if(browser.canForward() && browserProduct==null)
            tap(203,44,21,24,t("phone.tor_forward"),()->{browser.forward();refreshBrowser();},surface(),false,
                    g->center(g,"›",213,51,ink(),15));
        if(current.site()==null){
            if(current.external()!=null){
                tap(24,257,200,34,t("phone.tor_external"),()->openInTor(current),violet,true);
            }else{
                var results=current.results();
                for(int i=0;i<results.size();i++){
                    var site=results.get(i);int top=202+i*43;
                    tap(24,top,200,39,Component.literal(site.name()),()->{browser.open(site);refreshBrowser();},surface(),false,g->{
                        rounded(g,32,top+8,22,22,6,site.color());
                        center(g,site.name().substring(0,1),43,top+15,0xffffffff,18);
                        text(g,site.name(),62,top+7,ink(),148);
                        text(g,site.host(),62,top+22,muted(),148);
                    });
                }
                tap(24,385,200,31,t(current.home()?"phone.tor_external":"phone.tor_web_search"),()->openInTor(current),violet,true);
            }
        }else if(browserProduct!=null){
            var product=browserProduct;
            tap(24,297,200,33,t("phone.tor_buy",current.site().price(product)),
                    ()->request("tor","compra",product.name()),violet,true);
        }else{
            tap(194,126,24,23,t("phone.copy_address"),()->{
                minecraft.keyboardHandler.setClipboard(current.site().host());
                notice(t("phone.copied"));
            },0,false,g->{
                rounded(g,200,132,9,10,2,0xffccb9ed);
                rounded(g,203,134,9,10,2,0xfff5efff);
            });
            var products=current.site().products();
            int start=pageStart(products.size(),8);
            for(int i=start;i<Math.min(start+8,products.size());i++){
                var product=products.get(i);int col=(i-start)%2,row=(i-start)/2;
                int left=24+col*102,top=185+row*55;
                tap(left,top,98,50,Component.literal(product.name()),()->{browserProduct=product;rebuildWidgets();},surface(),false,g->{
                    rounded(g,left+7,top+7,23,23,6,numberSurface());
                    g.item(VicoliMarket.stack(product),left+10,top+10);
                    text(g,current.site().price(product),left+35,top+16,accentInk(),58);
                    text(g,product.name(),left+8,top+36,ink(),82);
                });
            }
            paging(products.size(),8,409);
        }
        tap(24,437,62,24,t("phone.tor_wallet"),()->request("tor","saldo",""),surface(),false);
        tap(92,437,60,24,t("phone.tor_exchange"),()->request("tor","cambio",""),surface(),false);
        tap(158,437,66,24,t("phone.tor_delivery"),()->request("tor","ritiro",""),surface(),false);
    }

    private void openInTor(OnionBrowser.Page current){
        if(state.airplane()){notice(t("phone.airplane"));return;}
        var address=current.externalAddress();
        if(!OnionBrowser.launch(address)){
            minecraft.keyboardHandler.setClipboard(address.toString());
            notice(t("phone.tor_install"));
        }
    }

    private void browserArt(GuiGraphicsExtractor g){
        var current=browser.current();
        if(current.site()!=null){
            var site=current.site();
            rounded(g,24,122,200,53,12,site.color());
            text(g,site.name(),35,132,0xffffffff,173);
            scaledText(g,site.host(),124,154,174,.87f,0xffeee6fa);
            if(browserProduct!=null){
                rounded(g,24,185,200,103,10,surface());
                g.pose().pushMatrix();g.pose().translate(42,205);g.pose().scale(2);
                g.item(VicoliMarket.stack(browserProduct),0,0);g.pose().popMatrix();
                text(g,browserProduct.name(),90,213,ink(),126);
                text(g,browserProduct.category(),90,230,muted(),126);
                text(g,site.price(browserProduct),90,248,accentInk(),126);
            }else if(site.id().equals("solofans")){
                rounded(g,24,185,200,93,12,surface());
                g.item(new net.minecraft.world.item.ItemStack(Napuli.PIZZA),36,208);
                paragraph(g,t("phone.tor_pizza"),61,213,150,3,ink());
            }
        }else if(current.external()!=null){
            paragraph(g,t("phone.tor_external_help"),33,159,181,4,muted());
        }else{
            g.blit(Napuli.id("textures/phone/icons/tor.png"),106,121,142,157,0,1,0,1);
            large(g,"Startpage",124,165,ink(),1.45f);
            center(g,t(current.home()?"phone.tor_bookmarks":"phone.tor_results").getString(),124,190,muted(),190);
            if(current.results().isEmpty())empty(g,"phone.tor_no_results",235);
        }
    }
    private void tabs(String[] targets,String[] labels){int w=200/targets.length;for(int i=0;i<targets.length;i++){String target=targets[i];tap(24+i*w,82,w-3,25,t(labels[i]),()->go(target),app.equals(target)?accent():surface(),app.equals(target));}}
    private void serviceTabs(){
        tap(24,82,58,26,t("phone.service.directory"),()->go("services"),app.equals("services")?accent():surface(),app.equals("services"));
        tap(85,82,46,26,t("phone.service.city"),()->go("service_city"),app.equals("service_city")?accent():surface(),app.equals("service_city"));
        tap(134,82,90,26,t("phone.service.activity_count",activeServices.size()),()->go("service_activity"),
                app.equals("service_activity")?accent():surface(),app.equals("service_activity"));
    }
    private void toggleDark(){PhoneClient.dark=!PhoneClient.dark;CompanionOptions.current.phoneDark=PhoneClient.dark;CompanionOptions.current.save();refreshWidgets();}
    private void toggleSilent(){CompanionOptions.current.phoneSilent=!CompanionOptions.current.phoneSilent;CompanionOptions.current.save();notice(t(CompanionOptions.current.phoneSilent?"phone.silent_on":"phone.silent_off"));refreshWidgets();}
    private void copyNumber(String number){minecraft.keyboardHandler.setClipboard(PhoneNumbers.format(number));notice(t("phone.copied"));}
    private void icon(int bx,int by,String id,Runnable action){
        tap(bx-3,by-3,45,59,t("phone."+id),action,0,false,g->{
            rounded(g,bx+1,by+3,37,37,12,0x35000000);
            if(id.equals("services")){
                rounded(g,bx,by,38,38,10,0xff27644f);
                rounded(g,bx+14,by+9,10,11,3,0xfff1f8f2);
                rounded(g,bx+16,by+11,6,7,2,0xff27644f);
                rounded(g,bx+8,by+15,22,14,4,0xfff1f8f2);
                g.fill(bx+8,by+21,bx+30,by+22,0xff27644f);
            }else g.blit(Napuli.id("textures/phone/icons/"+id+".png"),bx,by,bx+38,by+38,0,1,0,1);
            scaledText(g,t(id.equals("services")?"phone.service.short":"phone."+id).getString(),bx+19,by+44,iphone()?44:49,1,0xffffffff);
            long badge=id.equals("messages")?unread():id.equals("contacts")||id.equals("share")
                    ?state.personal().offers().size():id.equals("services")?activeServices.size():0;
            if(badge>0){rounded(g,bx+29,by-4,16,15,7,0xffed525c);center(g,Long.toString(Math.min(99,badge)),bx+37,by,0xffffffff,15);}
        });
    }
    private void contact(int bx,int by,PhonePacket.Contact c,Runnable action,String preview){
        tap(bx,by,200,preview.isEmpty()?51:60,Component.literal(c.name()),action,surface(),false,g->{
            avatar(g,c.name(),bx+9,by+10,30);text(g,c.name(),bx+48,by+11,ink(),130);
            String detail=preview.isEmpty()?PhoneNumbers.format(c.number()):preview;text(g,detail,bx+48,by+30,preview.isEmpty()?numberInk():muted(),143);
            if(c.online())rounded(g,bx+31,by+32,7,7,3,0xff41bd80);
            if(state.messages().stream().anyMatch(m->m.peer().equals(c.id())&&!m.outgoing()&&!m.read()))rounded(g,bx+183,by+11,7,7,3,accent());
        });
    }
    private Button tap(int bx,int by,int bw,int bh,Component label,Runnable action,int color,boolean white){return tap(bx,by,bw,bh,label,action,color,white,null);}
    private Button tap(int bx,int by,int bw,int bh,Component label,Runnable action,int color,boolean white,java.util.function.Consumer<GuiGraphicsExtractor> contents){
        var button=new Button(px(bx),py(by),Math.max(1,Math.round(bw*scale)),Math.max(1,Math.round(bh*scale)),label,b->touch(action),s->s.get()){
            @Override protected void extractContents(GuiGraphicsExtractor g){
                g.pose().pushMatrix();g.pose().translate(PhoneScreen.this.x,PhoneScreen.this.y);g.pose().scale(scale);
                if(color!=0){rounded(g,bx,by+1,bw,bh,Math.min(colorOS()?12:15,bh/2),0x16000000);rounded(g,bx,by,bw,bh,Math.min(colorOS()?12:15,bh/2),color);}
                if((isHovered() || isFocused()))rounded(g,bx,by,bw,bh,Math.min(12,bh/2),white?0x24ffffff:0x254b88c9);
                if(contents!=null)contents.accept(g);else center(g,label.getString(),bx+bw/2,by+(bh-8)/2,white?0xffffffff:ink(),bw-12);
                g.pose().popMatrix();
            }
        };button.setTooltip(Tooltip.create(label));return addRenderableWidget(button);
    }
    private List<PhonePacket.Contact> filteredContacts(boolean saved){String q=CompanionBoard.normalize(query);String digits=query.replaceAll("[^0-9]","");return state.contacts().stream().filter(c->!saved||c.saved()).filter(c->CompanionBoard.normalize(c.name()+" "+PhoneNumbers.format(c.number())).contains(q)||!digits.isEmpty()&&c.number().contains(digits)).toList();}
    private List<UUID> conversations(){
        var ids=new LinkedHashSet<UUID>();
        String filter=CompanionBoard.normalize(query);
        for(var m:state.messages().reversed())
            if(filter.isEmpty()||CompanionBoard.normalize(m.name()+" "+m.body()).contains(filter))ids.add(m.peer());
        return List.copyOf(ids);
    }
    private List<PhonePacket.Place> filteredPlaces(){
        String filter=CompanionBoard.normalize(query);
        if(filter.isEmpty())return state.places();
        if(!indexedPlaces.equals(state.places())){
            indexedPlaces=state.places();
            placeSearchNames=indexedPlaces.stream().map(p->CompanionBoard.normalize(p.name().getString())).toList();
        }
        var matches=new ArrayList<PhonePacket.Place>();
        for(int i=0;i<placeSearchNames.size();i++)if(placeSearchNames.get(i).contains(filter))matches.add(indexedPlaces.get(i));
        return matches;
    }
    private List<List<Bubble>> messagePages(){
        if(Objects.equals(messageCachePeer,peer)&&messageCacheSource.equals(state.messages()))return messageCache;
        var pages=new ArrayList<List<Bubble>>();
        var entries=new ArrayList<Bubble>();
        int used=0;
        for(var message:state.messages().reversed()){
            if(!message.peer().equals(peer))continue;
            var bubble=new Bubble(message,font.split(Component.literal(message.body()),158),
                    time(message.time())+(message.outgoing()?(message.read()?"  ✓✓":"  ✓"):""));
            if(used+bubble.height()>238&&!entries.isEmpty()){
                pages.add(List.copyOf(entries.reversed()));
                entries.clear();
                used=0;
            }
            entries.add(bubble);
            used+=bubble.height();
        }
        if(!entries.isEmpty()||pages.isEmpty())pages.add(List.copyOf(entries.reversed()));
        messageCachePeer=peer;
        messageCacheSource=state.messages();
        messageCache=List.copyOf(pages);
        return messageCache;
    }
    private int pageStart(int count,int size){page=Math.clamp(page,0,Math.max(0,(count-1)/size));return page*size;}
    private void paging(int count,int size,int by){int pages=Math.max(1,(count+size-1)/size);page=Math.clamp(page,0,pages-1);if(page>0)tap(24,by,39,24,Component.literal("‹"),()->{saveInput();page--;rebuildWidgets();},surface(),false);if(page+1<pages)tap(185,by,39,24,Component.literal("›"),()->{saveInput();page++;rebuildWidgets();},surface(),false);}
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){
        if(flat() || pendingTap!=null)return true;
        if(mx<px(13)||mx>px(235)||my<py(72)||my>py(470)||vertical==0||Set.of("home","settings","camera","calls","calculator","note_edit","contact","mycard","battery","photo").contains(app))return super.mouseScrolled(mx,my,horizontal,vertical);
        touch(()->{saveInput();page=Math.max(0,page+(vertical<0?1:-1));rebuildWidgets();});return true;
    }
    @Override public boolean keyPressed(KeyEvent event){
        if(event.key()==InputConstants.KEY_ESCAPE && iphone()){onClose();return true;}
        if(pendingTap!=null)return true;
        if(event.key()==InputConstants.KEY_RETURN&&app.equals("thread")){touch(this::sendMessage);return true;}
        if(event.key()==InputConstants.KEY_RETURN&&app.equals("tor")&&input!=null&&input.isFocused()){touch(this::browse);return true;}
        if(event.key()==InputConstants.KEY_ESCAPE&&!app.equals("home")){back();return true;}
        if(app.equals("calculator")){if(event.key()==InputConstants.KEY_RETURN){touch(()->calculate("="));return true;}if(event.key()==InputConstants.KEY_BACKSPACE){touch(()->calculate("⌫"));return true;}}
        return super.keyPressed(event);
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick){
        if (pendingTap!=null)return true;
        if(app.equals("camera")&&event.button()==InputConstants.MOUSE_BUTTON_LEFT
                &&event.x()>=px(PhonePhoto.FRAME_X)&&event.x()<px(PhonePhoto.FRAME_X+PhonePhoto.FRAME_WIDTH)
                &&event.y()>=py(PhonePhoto.FRAME_Y)&&event.y()<py(PhonePhoto.FRAME_Y+PhonePhoto.FRAME_HEIGHT)){
            aiming=true;return true;
        }
        return super.mouseClicked(event,doubleClick);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy){
        if(aiming&&event.button()==InputConstants.MOUSE_BUTTON_LEFT&&minecraft.player!=null){
            minecraft.player.turn(dx/scale,dy/scale);return true;
        }
        return super.mouseDragged(event,dx,dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event){
        if(aiming&&event.button()==InputConstants.MOUSE_BUTTON_LEFT){aiming=false;return true;}
        return super.mouseReleased(event);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g){
        g.fill(0,0,width,height,app.equals("camera")?0xcb080d18:0xa0080d18);
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(scale);
        boolean viewfinder=app.equals("camera"),home=app.equals("home");
        g.blit(Napuli.id("textures/phone/"+model().id+(viewfinder?"_viewfinder":"_front")+".png"),0,0,W,H,0,1,0,1);
        if (flat()) {
            rounded(g,7,7,234,498,32,0xff050505);
            rounded(g,92,218,61,31,7,0xff78787e);
            rounded(g,94,220,57,27,5,0xff050505);
            rounded(g,155,227,4,13,2,0xff78787e);
            rounded(g,97,223,6,21,3,0xffff453a);
            center(g,"0%",124,264,0xffff6961,160);
            center(g,t("phone.flat").getString(),124,286,0xfff5f5f7,206);
            g.pose().popMatrix();
            super.extractRenderState(g);
            if(toastTicks>0)drawNotice(g);
            return;
        }
        if(!home){
            int panel=app.equals("tor")?(PhoneClient.dark?0xff181424:0xfff2edf7):background();
            rounded(g,13,32,222,454,23,viewfinder?0xff121824:panel);
            rounded(g,18,38,212,37,14,viewfinder?0xff202a3a:surface());
        }
        int statusColor=home?homeInk():viewfinder?0xfff3f5fa:ink();
        if(!home){
            int statusSurface=viewfinder?0xff202a3a:background();
            rounded(g,22,12,58,21,10,statusSurface);rounded(g,159,12,67,21,10,statusSurface);
        }
        text(g,clock(),31,18,statusColor,48);text(g,state.airplane()?"✈":"5G",169,18,statusColor,24);
        rounded(g,196,17,21,9,3,statusColor);rounded(g,197,18,Math.max(1,state.charge()*19/100),7,2,state.charge()<20?0xffe65e68:0xff53cd93);
        if(app.equals("home"))home(g);else{
            if(!app.equals("thread"))text(g,t("phone."+titleKey()).getString(),50,52,viewfinder?0xfff3f5fa:ink(),145);
            switch(app){
                case "tor"->browserArt(g);
                case "contacts"->{if(filteredContacts(true).isEmpty())paragraph(g,t("phone.no_contacts"),28,190,190,8,muted());}
                case "messages"->{if(conversations().isEmpty())paragraph(g,t("phone.no_messages"),28,145,190,8,muted());}
                case "calls","recents"->{if(state.call()!=null)call(g);else if(app.equals("recents")&&state.personal().history().isEmpty())empty(g,"phone.no_calls",140);}
                case "thread"->messages(g);
                case "compose","add_contact"->paragraph(g,t("phone.add_help"),28,91,190,3,muted());
                case "contact"->{var c=selected();if(c!=null){avatar(g,c.name(),87,99,74);center(g,c.name(),124,186,ink(),192);numberPanel(g,c.number(),203,31,1.22f);}}
                case "mycard"->{
                    String playerName=minecraft.player==null?"?":minecraft.player.getGameProfile().name();
                    avatar(g,playerName,88,96,72);center(g,playerName,124,182,ink(),190);
                    numberPanel(g,state.number(),199,42,1.45f);
                    paragraph(g,t("phone.mycard_help"),30,372,188,5,muted());
                }
                case "share"->{text(g,t("phone.nearby_help").getString(),26,118,muted(),196);if(state.personal().nearby().isEmpty())empty(g,"phone.share_near",175);}
                case "offers"->{if(state.personal().offers().isEmpty())empty(g,"phone.no_requests",143);}
                case "confirm_delete"->paragraph(g,t("phone.delete_thread_help"),28,112,190,6,ink());
                case "services"->text(g,t("phone.service.emergency").getString(),29,302,muted(),190);
                case "service_activity"->drawServices(g);
                case "gps"->map(g);
                case "battery"->{center(g,state.charge()+"%",124,126,accentInk(),180);rounded(g,54,162,140,45,11,muted());rounded(g,58,166,Math.max(1,state.charge()*132/100),37,8,0xff49bb83);center(g,model().battery+" mAh",124,226,ink(),190);paragraph(g,t("phone.battery_help"),28,253,190,5,muted());}
                case "about"->about(g);
                case "camera"->viewfinder(g);
                case "photos"->{if(gallery.photos().isEmpty())empty(g,gallery.loading()?"phone.loading":gallery.failed()?"phone.photos_error":"phone.no_photos",145);}
                case "photo"->{var photos=gallery.photos();if(!photos.isEmpty()){photoIndex=Math.clamp(photoIndex,0,photos.size()-1);drawPhoto(g,photos.get(photoIndex),24,104,200,304);}}
                case "notes"->{if(state.personal().notes().isEmpty())empty(g,"phone.no_notes",126);}
                case "note_edit"->{rounded(g,24,153,200,178,16,surface());paragraph(g,Component.literal(noteDraft),35,166,178,15,ink());text(g,noteDraft.length()+" / 256",32,335,muted(),190);}
                case "calculator"->{rounded(g,24,94,200,94,18,surface());text(g,calculator.isEmpty()?"0":calculator,35,112,muted(),178);String result=answer.isEmpty()?"0":answer;large(g,result,124,151,ink(),Math.min(1.5f,180f/Math.max(1,font.width(result))));}
                case "notifications"->{if(unread()==0&&state.personal().offers().isEmpty())empty(g,"phone.no_notifications",220);}
                default->{}
            }
        }
        rounded(g,96,490,56,3,2,home||viewfinder?0xeeffffff:ink());
        if (iphone() && pendingTap!=null) {
            // Stuttering progress in the pill, without changing Minecraft's frame rate.
            rounded(g,84,12,80,20,10,0xff08080b);
            center(g,"iOS 27",112,18,0xfff3f3f5,46);
            for(int i=0;i<3;i++)rounded(g,137+i*7,20,4,4,2,
                    (ticks/6)%3==i ? 0xffffb2ab : 0xff694546);
        }
        g.pose().popMatrix();super.extractRenderState(g);
        if(toastTicks>0)drawNotice(g);
    }

    private void drawNotice(GuiGraphicsExtractor graphics) {
        if(toastLines==null)toastLines=font.split(toast,186);
        int rows=Math.min(5,toastLines.size());
        int height=rows*10+12,top=482-height;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x,y);
        graphics.pose().scale(scale);
        rounded(graphics,22,top,204,height,9,PhoneClient.dark?0xff354258:0xffdce5f1);
        for(int row=0;row<rows;row++)graphics.text(font,toastLines.get(row),31,top+6+row*10,ink(),false);
        graphics.pose().popMatrix();
    }
    private String titleKey(){return switch(app){case "tor"->"tor_title";case "contact"->"contact_details";case "note_edit"->"notes";case "photo"->"photos";case "offers"->"share";case "confirm_delete"->"delete_thread";case "service_activity","service_city"->"services";default->app;};}
    private void drawServices(GuiGraphicsExtractor graphics){
        if(activeServices.isEmpty())empty(graphics,"phone.service.no_activity",144);
        for(int i=0;i<activeServices.size();i++){
            var service=activeServices.get(i);
            int row=120+i*84;
            rounded(graphics,24,row,200,78,13,surface());
            text(graphics,service.title().getString(),34,row+7,ink(),180);
            paragraph(graphics,service.summary(),34,row+21,180,2,muted());
            if(service.pickup()!=null)text(graphics,service.pickup().toShortString(),34,row+42,muted(),180);
        }
    }
    private void home(GuiGraphicsExtractor g){
        if(iphone()){
            clockGlyphs(g,clock(),34,65,36,55);
            center(g,t("phone.game_day",day()).getString(),124,130,0xfffbe6e3,194);
            glass(g,22,153,100,54);
            glass(g,126,153,100,54);
            text(g,"Edicola >",34,165,0xffffffff,78);
            text(g,weather(),34,184,0xffffe8e4,78);
            text(g,t("phone.battery").getString(),138,165,0xfffbe6e3,76);
            text(g,state.charge()+"%",138,184,0xffffffff,32);
            rounded(g,170,184,43,8,4,0x60343236);
            rounded(g,170,184,Math.max(1,state.charge()*43/100),8,4,state.charge()<=20?0xffff6259:0xff59dc88);
            glass(g,HOME_NUMBER_X,HOME_NUMBER_Y,HOME_NUMBER_WIDTH,HOME_NUMBER_HEIGHT);
            text(g,t("phone.mycard").getString(),34,225,0xffffd6d3,163);
            scaledText(g,PhoneNumbers.format(state.number()),114,240,158,1.22f,0xffffffff);
            center(g,"›",207,234,0xffffffff,18);
            glass(g,19,417,210,66);
        }else if(colorOS()){
            clockGlyphs(g,clock(),30,76,38,62);center(g,t("phone.game_day",day()).getString(),124,147,homeInk(),195);
            rounded(g,22,168,204,41,15,0x780f1c2b);text(g,"News / Meteo >",34,176,0xffdbe5f0,178);text(g,weather(),34,191,0xfff5f8fc,179);
        }else{
            rounded(g,22,78,95,126,23,0x3bffffff);clockGlyphs(g,clock().substring(0,2),29,88,39,46);clockGlyphs(g,clock().substring(3),29,141,39,46);
            rounded(g,124,78,102,57,17,0x8c141e2e);text(g,"News / Meteo >",134,89,0xffdbe5f0,82);text(g,weather(),134,111,0xfff5f8fc,82);
            rounded(g,124,143,102,61,17,0x8c141e2e);text(g,t("phone.battery").getString(),134,153,0xffdbe5f0,82);text(g,state.charge()+"% · "+(state.airplane()?"OFF":"5G"),134,177,0xfff5f8fc,83);
        }
        if(!iphone()){
            rounded(g,HOME_NUMBER_X,HOME_NUMBER_Y,HOME_NUMBER_WIDTH,HOME_NUMBER_HEIGHT,14,numberSurface());
            text(g,t("phone.mycard").getString(),34,225,muted(),163);
            drawNumber(g,state.number(),114,240,158,1.22f);
            center(g,"›",207,234,numberInk(),18);
            rounded(g,18,265,212,133,19,0x67131c2d);
            rounded(g,colorOS()?24:20,417,colorOS()?200:208,66,colorOS()?24:21,0xc41c283e);
        }
        rounded(g,215,42,10,9,4,0xeeffffff);if(unread()+state.personal().offers().size()>0)rounded(g,221,38,6,6,3,0xffed525c);
        if(state.call()!=null){rounded(g,67,37,126,19,10,0xdd1e392f);center(g,state.call().active()?t("phone.active_call",state.call().name()).getString():t("phone.ringing_in").getString(),130,43,0xffffffff,114);}
        else if(!iphone()){rounded(g,92,42,64,3,2,0x60ffffff);}
    }
    private static void glass(GuiGraphicsExtractor g,int x,int y,int w,int h) {
        rounded(g,x,y,w,h,18,0x70ffe4df);
        rounded(g,x+1,y+1,w-2,h-2,17,0xb32e101b);
        rounded(g,x+14,y+1,w-28,1,0,0x70ffffff);
    }
    private void clockGlyphs(GuiGraphicsExtractor g,String value,int bx,int by,int width,int height){
        String texture=model()==PhoneModel.VIVO_X500_PRO_MAX?"clock_dark":"clock";for(int i=0;i<value.length();i++){int glyph=value.charAt(i)==':'?10:value.charAt(i)-'0';g.blit(Napuli.id("textures/phone/"+texture+".png"),bx+i*width,by,bx+(i+1)*width,by+height,glyph/11f,(glyph+1)/11f,0,1);}
    }
    private String weather(){
        var hud=HudClient.state();
        if(hud!=null&&hud.inCity())return "Napoli · "+dev.napuli.CityWeather.line(dev.napuli.CityWeather.Sky.values()[Math.clamp(hud.sky(),0,4)],hud.degrees());
        return classicWeather();
    }
    private String classicWeather(){return (minecraft.level!=null&&minecraft.level.dimension()==NapoliMap.LEVEL?"Napoli":t("phone.current_world").getString())+" · "+t(minecraft.level!=null&&minecraft.level.isRaining()?"phone.rain":"phone.clear").getString();}
    private long day(){return minecraft.level==null?1:Math.floorDiv(minecraft.level.getOverworldClockTime(),24000)+1;}
    private String clock(){return minecraft.level==null?"08:30":time(minecraft.level.getOverworldClockTime());}
    private static String time(long tick){
        int value=(int)Math.floorMod(tick+6000,24000);
        int hours=value/1000,minutes=value%1000*60/1000;
        return (hours<10?"0":"")+hours+":"+(minutes<10?"0":"")+minutes;
    }
    private void call(GuiGraphicsExtractor g){
        var call=state.call();
        avatar(g,call.name(),84,103,80);
        center(g,call.name(),124,196,ink(),196);
        var contact=selectedCallContact(call.peer());
        if(contact!=null)numberPanel(g,contact.number(),211,32,1.22f);
        String status=call.active()?String.format(Locale.ROOT,"%02d:%02d",call.seconds()/60,call.seconds()%60)
                :t(call.incoming()?"phone.ringing_in":"phone.ringing_out").getString();
        center(g,status,124,255,accentInk(),196);
        if(!PhoneAudio.error.isEmpty())paragraph(g,t(PhoneAudio.error),27,337,194,2,muted());
    }
    private PhonePacket.Contact selectedCallContact(UUID id){return state.contacts().stream().filter(c->c.id().equals(id)).findFirst().orElse(null);}
    private void messages(GuiGraphicsExtractor g){
        var pages=messagePages();page=Math.clamp(page,0,pages.size()-1);var entries=pages.get(page);int by=345-entries.stream().mapToInt(Bubble::height).sum();
        for(var bubble:entries){
            var message=bubble.message();
            int height=bubble.height()-5,bx=message.outgoing()?43:24;
            int color=message.outgoing()?(PhoneClient.dark?(colorOS()?0xff214d39:0xff283e70):(colorOS()?0xffd3eedf:0xffdce5ff)):surface();
            rounded(g,bx,by,181,height,13,color);
            for(int i=0;i<bubble.lines().size();i++)g.text(font,bubble.lines().get(i),bx+10,by+8+i*10,ink(),false);
            text(g,bubble.stamp(),bx+10,by+height-11,muted(),160);
            by+=bubble.height();
        }
        if(entries.isEmpty())empty(g,"phone.no_messages",141);text(g,(page+1)+" / "+pages.size(),101,360,muted(),65);
    }
    private void map(GuiGraphicsExtractor g){
        rounded(g,24,115,200,143,15,PhoneClient.dark?0xff263e48:0xffdfece5);
        if(NapoliRadar.inNapoli(minecraft)){
            updateMap(minecraft.player.getBlockX(),minecraft.player.getBlockZ());
            for(var run:mapRuns)g.fill(28+run.x(),122+run.y(),28+run.x()+run.width(),126+run.y(),run.color());
        }
        text(g,"NAPOLI",37,124,0xff65857a,180);text(g,"N ↑",193,124,0xff52666b,27);
        if(minecraft.player!=null&&minecraft.level.dimension()==NapoliMap.LEVEL){var pos=minecraft.player.blockPosition();for(var p:state.places()){int dx=124+Math.round((p.position().getX()-pos.getX())/1.4f),dz=186+Math.round((p.position().getZ()-pos.getZ())/1.4f);if(dx>30&&dx<217&&dz>144&&dz<232)rounded(g,dx,dz,4,4,2,0xffaf7c6c);}if(state.waypoint()!=null){int dx=Math.clamp(124+Math.round((state.waypoint().getX()-pos.getX())/1.4f),31,215),dz=Math.clamp(186+Math.round((state.waypoint().getZ()-pos.getZ())/1.4f),145,232);line(g,124,186,dx,dz,0xff427ef1);rounded(g,dx-3,dz-3,7,7,3,0xffed9b3a);}rounded(g,119,181,11,11,5,0xffffffff);rounded(g,121,183,7,7,3,0xff347eee);}
        text(g,minecraft.player==null?"":minecraft.player.blockPosition().toShortString(),28,246,0xff43616d,192);text(g,state.goal().isEmpty()?t("phone.pick_destination").getString():state.instruction().getString(),25,267,muted(),198);
    }
    private void updateMap(int centerX,int centerZ){
        if(centerX==mapX&&centerZ==mapZ&&mapDark==PhoneClient.dark&&ticks-mapTick<10)return;
        mapX=centerX;mapZ=centerZ;mapDark=PhoneClient.dark;mapTick=ticks;
        var runs=new ArrayList<MapRun>();
        for(int row=0;row<128;row+=4){
            int z=centerZ+Math.round((row-64)*1.4f),runStart=0,previous=0;
            for(int col=0;col<192;col+=4){
                int rgb=NapoliRadar.terrainColor(centerX+Math.round((col-96)*1.4f),z);
                if(!mapDark){
                    int r=((rgb>>16&255)+240)/2,green=((rgb>>8&255)+248)/2,b=((rgb&255)+240)/2;
                    rgb=0xff000000|r<<16|green<<8|b;
                }
                if(rgb==previous)continue;
                if(col>0)runs.add(new MapRun(runStart,row,col-runStart,previous));
                runStart=col;
                previous=rgb;
            }
            runs.add(new MapRun(runStart,row,192-runStart,previous));
        }
        mapRuns=List.copyOf(runs);
    }
    private void about(GuiGraphicsExtractor g){
        var m=model();String[] rows={m.name,m.os,"CPU · "+m.cpu,"GPU · "+m.gpu,"RAM · "+m.ram,m.storage,m.display,m.battery+" mAh",t("phone.charging").getString()+" · "+m.charging,m.cameras,"5G · Wi-Fi 7 · Bluetooth 6.0","GPS · NFC · USB-C"};
        for(int i=page*6;i<Math.min(page*6+6,rows.length);i++){int by=94+(i-page*6)*54;rounded(g,24,by,200,47,13,surface());paragraph(g,Component.literal(rows[i]),34,by+12,180,3,ink());}center(g,(page+1)+" / 2",124,444,muted(),80);
    }
    private void calculate(String key){
        switch(key){case "C"->{calculator="";answer="";}case "⌫"->{if(!calculator.isEmpty())calculator=calculator.substring(0,calculator.length()-1);}case "±"->{int start=calculator.length();while(start>0&&(Character.isDigit(calculator.charAt(start-1))||calculator.charAt(start-1)=='.'||calculator.charAt(start-1)=='%'))start--;boolean negative=start>0&&calculator.charAt(start-1)=='-'&&(start==1||"+−×÷-*/".indexOf(calculator.charAt(start-2))>=0);calculator=negative?calculator.substring(0,start-1)+calculator.substring(start):calculator.substring(0,start)+"-"+calculator.substring(start);}case "="->{try{answer=PhoneCalculator.calculate(calculator);calculator=answer;}catch(RuntimeException invalid){answer=t("phone.calculation_error").getString();}}default->{if(calculator.length()<64)calculator+=key;}}
    }
    private void viewfinder(GuiGraphicsExtractor g){
        int left=PhonePhoto.FRAME_X,top=PhonePhoto.FRAME_Y;
        int right=left+PhonePhoto.FRAME_WIDTH,bottom=top+PhonePhoto.FRAME_HEIGHT;
        g.fill(left-1,top-1,right+1,bottom+1,0xff556279);
        g.fill(left,top,right,bottom,0xff0a0f18);
        if(PhonePhoto.active(minecraft)==camera)camera.extractPreview(minecraft,g);
        for(int i=1;i<3;i++){
            int col=left+i*PhonePhoto.FRAME_WIDTH/3,row=top+i*PhonePhoto.FRAME_HEIGHT/3;
            g.fill(col,top,col+1,bottom,0x55ffffff);
            g.fill(left,row,right,row+1,0x55ffffff);
        }
        center(g,t("phone.camera_aim").getString(),124,382,0xffb7c5d9,192);
        center(g,"3:4",124,400,0xffb7c5d9,100);
    }
    private void drawPhoto(GuiGraphicsExtractor g,PhoneGallery.Photo photo,int bx,int by,int width,int height){float factor=Math.min(width/(float)photo.width(),height/(float)photo.height());int w=Math.round(photo.width()*factor),h=Math.round(photo.height()*factor),left=bx+(width-w)/2,top=by+(height-h)/2;g.blit(photo.texture(),left,top,left+w,top+h,0,1,0,1);}
    private void avatar(GuiGraphicsExtractor g,String name,int bx,int by,int size){rounded(g,bx,by,size,size,size/2,PhoneClient.dark?0xff3d526e:0xffdce9f9);large(g,name.isEmpty()?"?":name.substring(0,1).toUpperCase(Locale.ROOT),bx+size/2,by+size/2-5,0xff356292,size>50?2.2f:1.2f);}
    private void numberPanel(GuiGraphicsExtractor g,String number,int top,int height,float size){
        rounded(g,24,top,200,height,12,numberSurface());
        drawNumber(g,number,124,top+(height-Math.round(font.lineHeight*size))/2,178,size);
    }
    private void drawNumber(GuiGraphicsExtractor g,String number,int centerX,int top,int width,float size){
        scaledText(g,PhoneNumbers.format(number),centerX,top,width,size,numberInk());
    }
    private void scaledText(GuiGraphicsExtractor g,String value,int centerX,int top,int width,float size,int color){
        int textWidth=font.width(value);
        if(textWidth==0)return;
        float factor=Math.min(size,width/(float)textWidth);
        g.pose().pushMatrix();g.pose().translate(centerX,top);g.pose().scale(factor);
        g.text(font,value,-textWidth/2,0,color,false);
        g.pose().popMatrix();
    }
    private void empty(GuiGraphicsExtractor g,String key,int by){paragraph(g,t(key),29,by,188,10,muted());}
    private void text(GuiGraphicsExtractor g,String value,int tx,int ty,int color,int max){g.text(font,NapoliScreen.fit(font,value,max),tx,ty,color,false);}
    private void center(GuiGraphicsExtractor g,String value,int cx,int cy,int color,int max){String fit=NapoliScreen.fit(font,value,max);g.text(font,fit,cx-font.width(fit)/2,cy,color,false);}
    private void large(GuiGraphicsExtractor g,String value,int cx,int cy,int color,float factor){String fit=NapoliScreen.fit(font,value,(int)(194/factor));g.pose().pushMatrix();g.pose().translate(cx,cy);g.pose().scale(factor);g.text(font,fit,-font.width(fit)/2,0,color,false);g.pose().popMatrix();}
    private void paragraph(GuiGraphicsExtractor g,Component value,int tx,int ty,int max,int rows,int color){var lines=font.split(value,max);for(int i=0;i<Math.min(rows,lines.size());i++)g.text(font,lines.get(i),tx,ty+i*10,color,false);}
    static void rounded(GuiGraphicsExtractor g,int x,int y,int w,int h,int r,int color){
        int radius=Math.clamp(r,0,Math.min(w,h)/2);
        if(h>2*radius)g.fill(x,y+radius,x+w,y+h-radius,color);
        for(int row=0;row<radius;row++){
            double distance=radius-row-.5;
            int edge=(int)Math.ceil(radius-Math.sqrt(radius*radius-distance*distance));
            g.fill(x+edge,y+row,x+w-edge,y+row+1,color);
            g.fill(x+edge,y+h-row-1,x+w-edge,y+h-row,color);
        }
    }
    private static void line(GuiGraphicsExtractor g,int x,int y,int dx,int dy,int color){int n=Math.max(Math.abs(dx-x),Math.abs(dy-y));for(int i=0;i<=n;i++){int px=x+(dx-x)*i/Math.max(1,n),py=y+(dy-y)*i/Math.max(1,n);g.fill(px,py,px+3,py+3,color);}}
}
