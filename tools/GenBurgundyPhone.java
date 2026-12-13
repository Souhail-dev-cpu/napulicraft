import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Generate the burgundy handset's materials from geometry. Run with java tools/GenBurgundyPhone.java. */
public final class GenBurgundyPhone {
    static final Path ROOT=Path.of("src/features/phone/main/resources/assets/napuli/textures");
    static final String ID="iphone_18_pro_max_";
    static Graphics2D g;
    static BufferedImage image(int w,int h) {
        var bitmap=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        g=bitmap.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        return bitmap;
    }
    static void save(BufferedImage img,String name) throws Exception {
        var dir=ROOT.resolve(name.equals("front") || name.equals("viewfinder") ? "phone" : "item/phones");
        Files.createDirectories(dir);
        ImageIO.write(img,"PNG",dir.resolve(ID+name+".png").toFile());
    }
    static void metal(int width) {
        g.setPaint(new LinearGradientPaint(0,0,width,0,
                new float[]{0,.035f,.09f,.48f,.78f,.94f,.99f,1},new Color[]{
                new Color(0x371015),new Color(0xf0afab),new Color(0x80353c),new Color(0x482027),
                new Color(0x9b5555),new Color(0x511f24),new Color(0xe4a59e),new Color(0x391317)}));
    }
    static void fill(int rgb,int x,int y,int w,int h,int radius){
        g.setColor(new Color(rgb));g.fillRoundRect(x,y,w,h,radius,radius);
    }
    static int light(double x) {return Math.clamp((int)Math.round(x),0,255);}
    static double glow(double d,double width) {return Math.exp(-Math.abs(d)/width);}
    static void display(boolean finder) throws Exception {
        var screen=image(496,1024);
        metal(496);
        g.fillRoundRect(0,0,496,1024,152,152);
        fill(0x0b0608,6,6,484,1012,144);
        var glass=new RoundRectangle2D.Double(15,15,466,994,130,130);
        for(int y=15;y<1009;y++) for(int x=15;x<481;x++) {
            if(!glass.contains(x+.5,y+.5))continue;
            double u=(x-15)/466.,v=(y-15)/994.;
            double a=Math.hypot((u+.22)/.96,(v-.5)/.43)-1;
            double b=Math.hypot((u-1.19)/1.04,(v-.5)/.48)-1;
            double rim=glow(a,.004)+.86*glow(b,.003);
            double falloff=(a<0?.95:.33)*glow(a,.19)+(b<0?.62:.24)*glow(b,.24);
            double dark=glow(a,.55)*glow(b,.65);
            double red=9+136*falloff+48*dark+117*rim+44*glow(b,.058);
            double green=2+57*falloff+7*dark+130*rim+12*glow(b,.04);
            double blue=5+57*falloff+8*dark+118*rim+14*glow(b,.04);
            screen.setRGB(x,y,finder?0xff121824:0xff000000|light(red)<<16|light(green)<<8|light(blue));
        }
        fill(0x020204,197,27,102,36,36);
        fill(0x090d14,264,34,22,22,22);
        fill(0x1b2535,270,39,7,6,6);
        g.dispose();
        save(screen,finder?"viewfinder":"front");
        if(!finder){
            var face=image(256,512);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(screen,0,0,256,512,null);
            g.dispose();save(face,"face");
        }
    }
    static void back() throws Exception {
        var rear=image(256,512);
        metal(256);
        g.fillRoundRect(0,0,256,512,66,66);
        g.setPaint(new GradientPaint(0,0,new Color(0x8c4649),170,440,new Color(0x391519)));
        g.fillRoundRect(4,4,248,504,60,60);
        fill(0x58272c,9,159,238,342,36);
        g.setPaint(new GradientPaint(16,190,new Color(0x512326),220,492,new Color(0x381719)));
        g.fillRoundRect(10,160,236,340,36,36);
        var mark=new Area(new Ellipse2D.Double(102,307,34,43));
        mark.add(new Area(new Ellipse2D.Double(120,307,33,43)));
        mark.subtract(new Area(new Ellipse2D.Double(141,311,23,24)));
        g.setColor(new Color(0x2d0b10));g.fill(mark);
        g.rotate(.72,133,298);g.fillOval(129,288,9,20);
        g.dispose();save(rear,"back");
        var edge=image(32,128);metal(32);g.fillRect(0,0,32,128);g.dispose();save(edge,"edge");
        var island=image(512,308);
        g.setPaint(new GradientPaint(0,0,new Color(0xb76766),146,251,new Color(0x4c1b20)));
        g.fillRoundRect(0,0,512,308,62,62);
        g.setPaint(new GradientPaint(0,0,new Color(0x823d40),132,300,new Color(0x42161c)));
        g.fillRoundRect(4,4,504,300,58,58);
        fill(0x28171b,420,206,51,51,51);
        fill(0xffe6d3,419,43,53,53,53);
        fill(0xfff8ef,424,48,43,43,43);
        fill(0x190a11,440,148,11,11,11);
        g.dispose();save(island,"camera");
        var lens=image(128,128);
        g.setPaint(new RadialGradientPaint(64,64,64,new float[]{0,.22f,.33f,.54f,.72f,.81f,.86f,.91f,.96f,1},
                new Color[]{new Color(0x07121b),new Color(0x171c2c),new Color(0x070b12),
                        new Color(0x21242a),new Color(0x14141a),new Color(0x08080a),
                        new Color(0x59535c),new Color(0x2b1119),new Color(0xcc8381),new Color(0x210910)}));
        g.fillOval(0,0,128,128);
        g.setColor(new Color(112,147,189,90));g.fillOval(48,41,20,11);
        g.setColor(new Color(255,244,249,210));g.fillOval(54,44,6,5);
        g.setColor(new Color(155,132,203,87));g.fillOval(72,73,9,12);
        g.dispose();save(lens,"lens");
    }
    public static void main(String[] args) throws Exception {display(false);display(true);back();}
}
