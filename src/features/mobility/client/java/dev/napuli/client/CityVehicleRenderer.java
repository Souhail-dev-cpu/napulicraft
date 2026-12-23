package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.CityVehicle;
import dev.napuli.Napuli;
import dev.napuli.VehicleCabin;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class CityVehicleRenderer extends MobRenderer<CityVehicle,CityVehicleRenderer.State,CityVehicleRenderer.Model> {
    static final ModelLayerLocation LAYER=new ModelLayerLocation(Napuli.id("city_vehicle"),"main");
    private static final Identifier[] CAR_TEXTURES={texture("car_blue"),texture("car_red"),texture("car_cream"),texture("car_green")};
    private static final Identifier[] TRANSIT_TEXTURES={texture("bus"),texture("tram"),texture("metro")};
    private static final Identifier POLICE_TEXTURE=texture("police"),TAXI_TEXTURE=texture("taxi");
    private static final Identifier AMBULANCE_TEXTURE=texture("ambulance"),TOW_TEXTURE=texture("tow_truck");
    static final class State extends LivingEntityRenderState {
        boolean siren,school;
        int kind,color;boolean police,taxi,ambulance,towTruck,headlights;float doors,steering,winch,rotation,roll,pitch;
        NpcSpeechBubbles.Bubble speech;
        dev.napuli.RealSlope.Lean lean = dev.napuli.RealSlope.Lean.LEVEL;
    }
    private static final MeshModel school=new MeshModel("insegna_scuolaguida",true);
    private final VehicleMotion motion = new VehicleMotion();
    CityVehicleRenderer(EntityRendererProvider.Context context){
        super(context,new Model(context.bakeLayer(LAYER)),1.25f);
        addLayer(new net.minecraft.client.renderer.entity.layers.RenderLayer<State,Model>(this) {
            @Override public void submit(PoseStack pose,SubmitNodeCollector out,int light,State state,float yRot,float xRot) {
                if(state.kind==0 && !state.ambulance && !state.towTruck && !state.isInvisible)
                    getParentModel().car.submit(pose,out,getTextureLocation(state),light,getOverlayCoords(state,0));
                if(state.school && !state.isInvisible){pose.pushPose();pose.translate(0,-1.9,.1);school.submit(pose,out,Napuli.id("textures/entity/mezzi/insegna_scuolaguida.png"),light,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);pose.popPose();}
            }
        });
    }
    @Override public State createRenderState(){return new State();}
    @Override public void extractRenderState(CityVehicle vehicle,State state,float delta){
        super.extractRenderState(vehicle,state,delta);state.kind=vehicle.kind();state.police=vehicle.policeVehicle()||vehicle.serviceKind()==2;state.taxi=vehicle.taxi()&&vehicle.serviceKind()==0;state.ambulance=vehicle.ambulance();
        state.headlights=vehicle.mechanics().headlights();state.towTruck=vehicle.towTruck();state.winch=vehicle.winchProgress();
        state.siren=vehicle.mechanics().siren();state.school=vehicle.hasAttached(dev.napuli.Patente.SCHOOL)&&vehicle.serviceKind()==0&&!vehicle.isPassenger();
        state.color=Math.floorMod(vehicle.getUUID().hashCode(),CAR_TEXTURES.length);state.doors=VehicleMotion.ease(vehicle.doorOpening(delta));
        float radius = state.towTruck ? .41f : state.ambulance ? 5.7f/16 : state.kind==0 ? .35f : .43f;
        var dynamics = motion.sample(vehicle,state,delta,radius);
        state.rotation = dynamics.rotation;
        state.steering = state.kind == 3 ? 0 : dynamics.steering;
        boolean tilt = !CompanionOptions.current.reducedMotion && state.kind == 0;
        state.roll = tilt ? -dynamics.roll*.27f : 0;
        state.pitch = tilt ? dynamics.pitch*.38f : 0;
        state.speech=NpcSpeechBubbles.extract(vehicle,delta);
        state.lean=vehicle.lean(new Vec3(state.x,state.y,state.z),state.bodyRot);
    }
    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, pose, collector, camera);
        NpcSpeechBubbles.submit(state.speech, getFont(), state, pose, collector, camera);
    }
    @Override protected AABB getBoundingBoxForCulling(CityVehicle vehicle, float partialTick) {
        var bounds = super.getBoundingBoxForCulling(vehicle, partialTick);
        return NpcSpeechBubbles.hasBubble(vehicle.getUUID()) ? bounds.inflate(2) : bounds;
    }
    @Override protected void setupRotations(State state, PoseStack pose, float bodyRot, float scale) {
        super.setupRotations(state, pose, bodyRot, scale);
        SlopeFeet.lean(pose, state.lean);
    }
    @Override protected boolean shouldShowName(CityVehicle vehicle,double distance){return !vehicle.ambulance()&&super.shouldShowName(vehicle,distance);}
    @Override public Identifier getTextureLocation(State state) {
        if(state.towTruck)return TOW_TEXTURE;
        if(state.ambulance)return AMBULANCE_TEXTURE;
        if(state.kind>0)return TRANSIT_TEXTURES[state.kind-1];
        if(state.police)return POLICE_TEXTURE;
        return state.taxi?TAXI_TEXTURE:CAR_TEXTURES[state.color];
    }
    private static Identifier texture(String name){return Napuli.id("textures/entity/vehicles/"+name+".png");}
    static LayerDefinition layer(){
        var mesh=new MeshDefinition();part=0;for(int kind=1;kind<4;kind++)body(mesh.getRoot().addOrReplaceChild("kind"+kind,CubeListBuilder.create(),PartPose.ZERO),kind);
        AmbulanceModel.build(mesh.getRoot().addOrReplaceChild("ambulance",CubeListBuilder.create(),PartPose.ZERO));
        TowTruckModel.build(mesh.getRoot().addOrReplaceChild("tow_truck",CubeListBuilder.create(),PartPose.ZERO));
        return LayerDefinition.create(mesh,512,512);
    }
    static final int PAINT=0,GLASS=1,RUBBER=2,FABRIC=3,METAL=4,FLOOR=5,LAMP=6,BLUE=7,RED=8,AMBER=9,CHROME=10;
    private static int part;
    static CubeListBuilder material(int id) {
        if(id==CHROME)return CubeListBuilder.create().texOffs(128,256);
        return CubeListBuilder.create().texOffs(id>=8?(id-8)*128:id%2*256,id>=8?96:id/2*128);
    }
    static void box(PartDefinition root,int material,double x,double y,double z,double w,double h,double d){
        root.addOrReplaceChild("p"+part++,material(material).addBox((float)(-(x+w)*16),(float)(24-(y+h)*16),(float)(-(z+d)*16),(float)(w*16),(float)(h*16),(float)(d*16)),PartPose.ZERO);
    }
    private static void body(PartDefinition root,int kind){
        var l=VehicleCabin.layout(kind);double w=l.width(),half=w/2,front=l.length()/2,back=-front,roof=l.height(),floor=l.floor();
        // Panels are segmented to keep every face inside one material tile.
        for(double z=back;z<front-.01;z+=1.5){double d=Math.min(1.5,front-z);
            box(root,FLOOR,-half,floor-.13,z,w,.13,d);box(root,METAL,-half,.18,z,w,.12,d);
            {box(root,PAINT,-half,roof-.15,z,w,.15,d);box(root,FABRIC,-half+.12,roof-.19,z,w-.24,.035,d);
                for(int side:new int[]{-1,1}){
                    double x=side<0?-half:half-.08;
                    var cuts=new java.util.TreeSet<Double>();cuts.add(z);cuts.add(z+d);
                    if(side>0)for(double cut:new double[]{front-1.22,front-.29,back+.65,back+1.58})if(cut>z&&cut<z+d)cuts.add(cut);
                    Double previous=null;for(double end:cuts){if(previous!=null){double middle=(previous+end)/2;boolean doorway=side>0&&(middle>front-1.22&&middle<front-.29||middle>back+.65&&middle<back+1.58);
                        if(!doorway){box(root,PAINT,x,floor,previous,.08,.5,end-previous);box(root,GLASS,x,1.05,previous,.045,1.3,end-previous);box(root,METAL,x,2.38,previous,.08,.09,end-previous);}
                    }previous=end;}
                }
                box(root,LAMP,-.05,roof-.205,z,.1,.02,d*.75);
            }
        }
        {
            for(double z=back+.2;z<front;z+=1.5)for(int s:new int[]{-1,1}){if(s>0&&(z>front-1.22&&z<front-.29||z>back+.65&&z<back+1.58))continue;box(root,PAINT,s<0?-half:half-.09,.93,z,.09,roof-.93,.075);}
            for(double z:new double[]{back,front-.08}){
                box(root,PAINT,-half,floor,z,w,.6,.08);box(root,GLASS,-half+.12,1.13,z,w-.24,1.42,.04);box(root,PAINT,-half,kind==1?2.54:2.58,z,w,kind==1?roof-2.69:roof-2.58,.08);
                for(double x:new double[]{-half,half-.12})box(root,PAINT,x,1.06,z,.12,1.52,.1);
            }
            for(int i=0;i<2;i++){
                double z=i==0?front-1.22:back+.65;var door=root.addOrReplaceChild("door"+i,CubeListBuilder.create(),PartPose.ZERO);
                box(door,METAL,half-.1,.48,z,.1,.06,.93);box(door,GLASS,half-.11,1.05,z,.05,1.36,.93);box(door,PAINT,half-.13,.54,z,.11,.48,.93);
                for(double end:new double[]{z,z+.9})box(door,METAL,half-.14,.54,end,.12,2.05,.035);box(root,LAMP,half-.17,.48,z,.1,.035,.9);
            }
            box(root,METAL,-half+.2,.7,front-.65,w-.4,.48,.42);steering(root,-.7,1.18,front-.8);
            seat(root,VehicleCabin.driverSeat(l,kind),true);box(root,GLASS,-half+.12,1.1,front-1.63,half-.35,1.45,.04);
            for(double z=back+.8;z<front-1.5;z+=1.1)for(int side:new int[]{-1,1}){box(root,METAL,side*.36-.025,floor,z,.05,2.17,.05);box(root,BLUE,side*.36-.03,2.2,z-.08,.06,.16,.16);}
            for(int side:new int[]{-1,1})for(double z=back+.5;z<front-1;z+=1.5){double d=Math.min(1.5,front-1-z);box(root,METAL,side*.36-.025,2.65,z,.05,.05,d);}
            if(kind==2){box(root,METAL,-.6,roof,-.5,1.2,.14,1);box(root,METAL,-.48,roof+.14,-.4,.06,.38,.08);box(root,METAL,.42,roof+.14,-.4,.06,.38,.08);box(root,METAL,-.65,roof+.52,-.44,1.3,.06,.15);}
            if(kind==3)for(double z=back+1;z<front-1;z+=2)box(root,METAL,-.65,roof,z,1.3,.18,.7);
            if(kind!=1){box(root,RUBBER,-.67,2.64,front+.005,1.34,.26,.03);box(root,LAMP,-.52,2.72,front+.04,1.04,.055,.012);}
        }
        for(var at:l.seats())seat(root,at,true);
        double axle=front-1.6,radius=.43;
        for(int i=0;i<4;i++){
            double x=(i%2==0?-1:1)*(half-.07),z=i<2?axle:-axle;
            var wheel=root.addOrReplaceChild("wheel"+i,CubeListBuilder.create(),PartPose.offset((float)(-x*16),(float)(24-radius*16),(float)(-z*16)));
            // The wheel pivot is already at its axle rather than the vehicle origin.
            float r=(float)(radius*16);
            if(kind==1) RoadBody.wheel(wheel,r,2.4f,i%2==0?1:-1);
            else {
            wheel.addOrReplaceChild("tire",CubeListBuilder.create().texOffs(0,128).addBox(-2.4f,-r*.7f,-r,4.8f,r*1.4f,r*2).addBox(-2.4f,-r,-r*.7f,4.8f,r*2,r*1.4f),PartPose.ZERO);
            wheel.addOrReplaceChild("hub",CubeListBuilder.create().texOffs(0,256).addBox(i%2==0?2.4f:-2.7f,(float)(-radius*10),(float)(-radius*10),.3f,(float)(radius*20),(float)(radius*20)),PartPose.ZERO);
            }
        }
        box(root,RUBBER,-half,.32,front-.03,w,.16,.13);box(root,RUBBER,-half,.32,back-.08,w,.16,.13);
        if(kind==1)RoadBody.bus(root,half,front,roof);
        var lamps=root.addOrReplaceChild("headlights",CubeListBuilder.create(),PartPose.ZERO);
        for(int side:new int[]{-1,1}){double x=side<0?-half+.12:half-.47;box(root,kind==1?CHROME:RUBBER,x,.67,front+.01,.35,.18,.035);box(lamps,LAMP,x,.67,front+.05,.35,.18,.02);box(root,RED,x,.72,back-.035,.35,.17,.035);box(root,AMBER,x,.57,front+.015,.35,.07,.035);}
        box(root,LAMP,-.24,.48,front+.09,.48,.1,.015);box(root,LAMP,-.24,.48,back-.10,.48,.1,.015);
    }
    private static void seat(PartDefinition root,Vec3 at,boolean coach){
        double x=at.x,y=at.y+.72,z=at.z;
        box(root,METAL,x-.22,y-.35,z-.2,.44,.35,.4);box(root,FABRIC,x-.28,y,z-.32,.56,.12,.6);
        box(root,FABRIC,x-.28,y+.12,z-.37,.56,coach?.72:.59,.13);box(root,FABRIC,x-.19,y+.72,z-.36,.38,.2,.12);
    }
    private static void steering(PartDefinition root,double x,double y,double z){
        var wheel=root.addOrReplaceChild("steering",CubeListBuilder.create(),
                PartPose.offset((float)(-x*16),(float)(24-(y+.16)*16),(float)(-z*16)));
        x = z = 0;
        y = 1.5-.16;
        box(wheel,RUBBER,x-.21,y,z,.42,.045,.04);box(wheel,RUBBER,x-.21,y+.28,z,.42,.045,.04);
        for(double side:new double[]{-.21,.17})box(wheel,RUBBER,x+side,y,z,.04,.3,.04);box(wheel,METAL,x-.02,y+.1,z,.04,.08,.19);
    }
    static final class Model extends EntityModel<State>{
        private record Body(ModelPart root,ModelPart headlights,ModelPart firstDoor,ModelPart secondDoor,ModelPart[] wheels) {
            Body(ModelPart root,boolean car) {
                this(root,root.getChild("headlights"),root.getChild(car?"door-1":"door0"),
                        root.getChild("door1"),new ModelPart[]{root.getChild("wheel0"),root.getChild("wheel1"),
                        root.getChild("wheel2"),root.getChild("wheel3")});
            }
        }

        /** the passenger car is a free-form model, drawn by its own layer */
        final MeshModel car=new MeshModel("utilitaria",true);
        private final Body[] bodies=new Body[4];
        private final ModelPart ambulance,towTruck,beacon,taxi;
        private ModelPart visibleBody;

        Model(ModelPart root) {
            super(root,RenderTypes::entityTranslucent);
            ambulance=root.getChild("ambulance");
            towTruck=root.getChild("tow_truck");
            ambulance.visible=false;
            towTruck.visible=false;
            car.root.visible=false;
            bodies[0]=new Body(car.root,true);
            for(int kind=1;kind<bodies.length;kind++) {
                var part=root.getChild("kind"+kind);
                part.visible=false;
                bodies[kind]=new Body(part,false);
            }
            beacon=bodies[0].root().getChild("beacon");
            taxi=bodies[0].root().getChild("taxi");
        }

        @Override public void setupAnim(State s){
            var body=bodies[s.kind];
            var active=s.towTruck?towTruck:s.ambulance?ambulance:body.root();
            if(active!=visibleBody) {
                if(visibleBody!=null)visibleBody.visible=false;
                active.visible=true;
                visibleBody=active;
            }
            // These animations assign absolute transforms. Static cubes retain their baked poses.
            active.xRot = s.pitch;
            active.zRot = s.roll;
            active.x = 24 * net.minecraft.util.Mth.sin(s.roll);
            active.z = -24 * net.minecraft.util.Mth.sin(s.pitch);
            if(s.towTruck){TowTruckModel.pose(towTruck,s);return;}
            if(s.ambulance){AmbulanceModel.pose(ambulance,s);return;}
            body.root().getChild("steering").zRot = s.steering*1.65f;
            body.headlights().visible=s.kind>0||s.headlights;
            if(s.kind==0){
                beacon.visible=s.police;
                for(int side:new int[]{-1,1}) {
                    var lamp=beacon.getChild("lamp"+side);
                    lamp.visible=!s.siren || ((int)s.ageInTicks/6%2==0)==(side<0);
                }
                taxi.visible=s.taxi;
                body.firstDoor().yRot=-s.doors*1.05f;
                body.secondDoor().yRot=s.doors*1.05f;
            } else {
                body.firstDoor().z=s.doors*11;
                body.secondDoor().z=-s.doors*11;
            }
            for(int i=0;i<body.wheels().length;i++){
                var wheel=body.wheels()[i];
                wheel.xRot=s.rotation;
                var rest = wheel.getInitialPose();
                wheel.y = rest.y() + s.pitch*rest.z() - s.roll*rest.x();
                wheel.yRot=i<2?s.steering:0;
            }
        }
    }
}
