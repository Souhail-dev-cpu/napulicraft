package dev.napuli.client;

import static dev.napuli.client.CityVehicleRenderer.*;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Local axles use model pixels. Body panels use the cabin's metre coordinates. */
final class RoadBody {
    private RoadBody() {}

    static void wheel(PartDefinition axle,float r,float halfWidth,int outside) {
        var tyre=material(RUBBER);
        // Chords share their edges, so the end faces never overlap while spinning.
        for(int i=-4;i<=4;i++) {
            float y=i/4.5f, depth=r*(float)Math.sqrt(1-y*y);
            tyre.addBox(-halfWidth,(i-.5f)*r/4.5f,-depth,2*halfWidth,r/4.5f,2*depth);
        }
        axle.addOrReplaceChild("tyre",tyre,PartPose.ZERO);
        for(int side:new int[]{-1,1}) {
            if(outside!=0 && side!=outside)continue;
            float x=side*halfWidth;
            var rim=material(METAL);
            for(int j=-2;j<=2;j++) {
                float d=r*(j==0?.62f:Math.abs(j)==1?.56f:.41f);
                rim.addBox(side<0?x-.22f:x,(j-.5f)*r*.24f,-d,.22f,r*.24f,2*d);
            }
            axle.addOrReplaceChild("rim"+side,rim,PartPose.ZERO);
            for(int i=0;i<3;i++) {
                axle.addOrReplaceChild("spoke"+side+"_"+i,material(CHROME)
                    .addBox(side<0?x-.38f:x+.22f,-r*.55f,-r*.073f,.16f,r*1.1f,r*.146f),
                    PartPose.offsetAndRotation(0,0,0,i*(float)Math.PI/3,0,0));
            }
            axle.addOrReplaceChild("hub"+side,material(RUBBER)
                .addBox(side<0?x-.54f:x+.38f,-r*.15f,-r*.15f,.16f,r*.3f,r*.3f),PartPose.ZERO);
        }
    }

    static void bus(PartDefinition root,double h,double f,double roof) {
        // Header, roof ventilation, low skirt and separate rear engine grille.
        box(root,RUBBER,-h+.055,2.55,f,2*h-.11,.45,.055);
        destination(root,f+.056);
        box(root,METAL,-.86,roof,-1.52,1.72,.17,2.74);
        box(root,PAINT,-.74,roof+.17,-1.38,1.48,.055,2.46);
        for(int j=0;j<9;j++)box(root,RUBBER,-.61,roof+.225,-1.23+j*.155,1.22,.012,.059);
        box(root,RUBBER,-.83,.63,-f-.04,1.66,.405,.055);
        for(int i=0;i<5;i++)box(root,METAL,-.79,.66+i*.076,-f-.06,1.58,.029,.023);
        box(root,RUBBER,-h,1.02,f,h*2,.115,.045);
        box(root,METAL,-.029,1.13,f,.058,1.42,.022);
        box(root,CHROME,-.69,.795,f,1.38,.043,.034);
        for(int s:new int[]{-1,1}) {
            double x=s<0?-h-.018:h;
            // Short strips keep the cube UVs inside one material tile.
            for(double z=-f;z<f;z+=1.5) {
                double d=Math.min(1.5,f-z);
                box(root,RUBBER,x,2.345,z,.027,.29,d);
                box(root,PAINT,s<0?-h:h-.082,2.635,z,.082,roof-2.78,d);
                box(root,CHROME,x,2.635,z,.027,.043,d);
                box(root,AMBER,x,2.68,z,.027,.107,d);
            }
            box(root,RUBBER,s<0?-h-.26:h-.1,2.42,f-.115,.36,.065,.09);
            box(root,RUBBER,s<0?-h-.26:h+.15,1.94,f-.11,.11,.5,.18);
            box(root,CHROME,s<0?-h-.25:h+.16,2,f-.122,.09,.37,.012);
            box(root,RED,s*1.14-.068,.55,-f-.05,.136,.48,.05);
            box(root,AMBER,s*1.14-.068,.83,-f-.06,.136,.082,.01);
            for(double z:new double[]{-f+.24,0,f-.18})
                box(root,AMBER,x, .54,z,.022,.052,.105);
            // Keep the entry and exit clear when the doors slide.
            double start=s<0?-f:-f+1.58, end=s<0?f:f-1.22;
            for(double z=start;z<end;z+=1.8) {
                double d=Math.min(1.8,end-z);
                box(root,RUBBER,x,.92,z,.023,.163,d);
                box(root,AMBER,x,.805,z,.023,.076,d);
                box(root,PAINT,s<0?-h:h-.09,.30,z,.09,.16,d);
            }
            for(double z=-f+.2;z<f;z+=1.5) {
                if(s>0 && (z>f-1.22 && z<f-.29 || z>-f+.65 && z<-f+1.58)) continue;
                box(root,RUBBER,x,1.08,z,.024,1.27,.086);
            }
        }
    }

    private static void destination(PartDefinition root,double z) {
        // Small dot-matrix display, batched into one part.
        int[][] letters={{17,25,21,19,17},{14,17,31,17,17},{30,17,30,16,16},{14,17,17,17,14},{16,16,16,16,31},{31,4,4,4,31}};
        var dots=material(AMBER);
        for(int n=0;n<letters.length;n++)for(int row=0;row<5;row++)for(int col=0;col<5;col++) {
            if((letters[n][row] & (16>>col))==0) continue;
            dots.addBox((n*6+col-17)*.90f-.38f,-22.95f+row*1.05f,(float)(-16*z)-.23f,.76f,.87f,.22f);
        }
        root.addOrReplaceChild("destination",dots,PartPose.ZERO);
    }
}
