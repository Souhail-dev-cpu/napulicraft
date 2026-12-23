package dev.napuli.client;

import dev.napuli.CafeView;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public final class CafeScreen extends NapoliScreen {
    private static final int CREAM=0xffffefd3, HONEY=0xffefb56f, MINT=0xff97decb;
    private final CafeView view;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CafeView.TYPE,(v,ctx)->ctx.client().gui.setScreen(new CafeScreen(v)));
    }
    private CafeScreen(CafeView v) {
        super(Component.literal(v.name()));
        view=v;
    }
    private void choose(String mode) {
        if (minecraft.getConnection()!=null) minecraft.getConnection().sendCommand("napulicaffe "+mode);
        onClose();
    }
    @Override protected void init() {
        layout(356,205);
        int half=(panelWidth-30)/2;
        option(left+12,half,false,view.counter());
        option(left+18+half,half,true,view.tables());
        button(left+12,bottom-30,half,Component.literal("Torna al negozio"),()->choose("uscita"));
        button(left+18+half,bottom-30,half,Component.literal("Chiudi"),this::onClose);
    }
    private void option(int x,int w,boolean table,int free) {
        int total=view.price()+(table?view.cover():0);
        String name=table?"Al tavolo":view.cover()>0?"Asporto":"Al banco";
        String title=view.cover()>0?name+"  "+total+" \u20ac":name;
        String status=view.balance()<total?"Saldo insufficiente":free==0?"Completo":free==1?"1 posto libero":free+" posti liberi";
        int h=Math.min(45,panelHeight-146);
        var b=new Button(x,bottom-40-h,w,h,Component.literal(title+" - "+status),
                ignored->choose(table?"tavolo":"banco"),s->s.get()) {
            @Override protected void extractContents(GuiGraphicsExtractor g) {
                int l=getX(), t=getY(), r=l+getWidth(), b=t+getHeight();
                boolean hot=active && (isHovered() || isFocused());
                int accent=active?(table?HONEY:MINT):MUTED;
                g.fill(l,t,r,b,hot?accent:table?0xff493426:0xff1a4040);
                g.fill(l,t,l+2,b,accent);
                int ink=hot?0xff182120:CREAM;
                g.text(font,title,l+10,t+7,ink,false);
                g.text(font,">",r-15,t+7,ink,false);
                if (getHeight()>=30) g.text(font,status,l+10,b-15,hot?ink:accent,false);
            }
        };
        b.active=free>0 && view.ready() && view.balance()>=total;
        addRenderableWidget(b);
    }
    @Override protected void extractFrame(GuiGraphicsExtractor g,int mx,int my,float delta) {
        int l=left+12,r=left+panelWidth-12;
        g.fill(0,0,width,height,0x990c0907);
        g.fill(left+3,top+4,r+15,bottom+4,0x70000000);
        g.fill(left,top,r+12,bottom,0xff211b1a);
        g.fill(left,top,r+12,top+2,HONEY);
        String cash="Saldo  "+view.balance()+" \u20ac";
        g.text(font,fit(font,view.name(),r-l-font.width(cash)-12),l,top+12,CREAM,false);
        g.text(font,cash,r-font.width(cash),top+12,MINT,false);
        g.fill(l,top+29,r,top+78,0xff372a24);
        int x=l+12,y=top+39;
        if (view.dish().startsWith("Caff")) {
            for (int i=0;i<3;i++) {
                int a=x+6+i*6;
                g.fill(a,y,a+2,y+4,HONEY);
                g.fill(a-2,y+4,a,y+7,HONEY);
            }
            g.fill(x+20,y+11,x+28,y+19,CREAM);
            g.fill(x+21,y+13,x+26,y+17,0xff372a24);
            g.fill(x+1,y+9,x+22,y+21,CREAM);
            g.fill(x+4,y+21,x+19,y+24,CREAM);
            g.fill(x+3,y+10,x+20,y+12,0xff75402c);
            g.fill(x+1,y+16,x+22,y+18,0xff459aab);
            g.fill(x-2,y+25,x+26,y+27,CREAM);
            g.fill(x+2,y+27,x+22,y+29,HONEY);
        } else if(view.dish().equals("Panino kebab")){
            g.fill(x+6,y+5,x+22,y+26,0xffe6ae62);
            g.fill(x+5,y+12,x+23,y+27,CREAM);
            g.fill(x+5,y+16,x+23,y+19,0xffac3930);
            g.fill(x+5,y+4,x+23,y+7,0xff83af47);
            g.fill(x+7,y+1,x+13,y+5,0xffde4828);
            g.fill(x+13,y,x+21,y+5,0xffc97a39);
        } else {
            g.fill(x,y+21,x+28,y+24,CREAM);
            g.fill(x+3,y+16,x+25,y+21,HONEY);
            g.fill(x+8,y+12,x+20,y+16,0xffdd7850);
        }
        String price=view.price()+" \u20ac";
        g.text(font,view.dish(),l+52,top+40,CREAM,false);
        g.text(font,price,r-11-font.width(price),top+40,HONEY,false);
        String note=!view.ready()?"Servizio non disponibile":view.balance()<view.price()?"Saldo insufficiente":
                view.queue()==0?"Pagamento alla consegna":"In coda: "+view.queue()+"  /  Paghi alla consegna";
        g.text(font,fit(font,note,r-l-58),l+52,top+59,view.ready() && view.balance()>=view.price()?0xffd5bda3:ERROR,false);
        g.text(font,view.cover()>0?"Coperto al tavolo +"+view.cover()+" \u20ac":"Dove preferisci?",l,top+88,HONEY,false);
        g.fill(l,bottom-35,r,bottom-34,0xff604638);
    }
}
