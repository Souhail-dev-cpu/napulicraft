package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.CityGestures.Gesture;
import dev.napuli.NapoliHouseholds.Activity;
import dev.napuli.Napuli;
import net.minecraft.world.entity.HumanoidArm;

/** Exercised by runNpcLifeTest, using the same mesh and render state as the actual renderer. */
final class ResidentMotionTest {
    static void run() {
        var model = new NapoliResidentModel(NapoliResidentModel.layer().bakeRoot());
        var s = new NapoliResidentModel.State();
        s.speedValue = 1;
        s.walkAnimationSpeed = .64f;
        s.distanceToCameraSq = 16;
        var track = new ResidentMotion.Track();
        var elbow = model.rightArm.getChild("lower");
        var knee = model.rightLeg.getChild("lower");
        var hands = new PoseStack();
        int frames = 0;
        float previous = 0;
        for (var gesture : Gesture.values()) {
            s.gesture = gesture;
            for (int i=0;i<80;i++) {
                s.ageInTicks = frames++*.5f;
                s.walkAnimationPos = s.ageInTicks*.52f;
                track.sample(s,s.ageInTicks,ResidentMotion.Ride.NONE,false,0);
                if (i==0 && gesture!=Gesture.NONE) require(Math.abs(previous-s.motion.right.pitch)<.0001f,"gesture cut");
                previous = s.motion.right.pitch;
                model.setupAnim(s);
                require(knee.visible && elbow.visible && knee.xRot>=0 && elbow.xRot<=0,"joint range");
                require(Float.isFinite(model.body.y) && Float.isFinite(model.head.xRot),"body transform");
                hands.pushPose();
                model.translateToHand(s,HumanoidArm.RIGHT,hands);
                require(hands.last().pose().isFinite(),"hand matrix");
                hands.popPose();
            }
        }
        s.gesture = Gesture.NONE;
        for (var activity : Activity.values()) {
            s.activity = activity;
            for (var mode : ResidentMotion.Ride.values()) {
                for (int i=0;i<20;i++) {
                    s.ageInTicks = frames++*.5f;
                    track.sample(s,s.ageInTicks,mode,i<3,1);
                    model.setupAnim(s);
                    require(Float.isFinite(model.leftArm.xRot) && Float.isFinite(knee.xRot),"activity pose");
                }
            }
        }
        s.distanceToCameraSq = 10000;
        model.setupAnim(s);
        require(!knee.visible && !elbow.visible && !model.rightLeg.skipDraw,"single mesh at distance");
        s.distanceToCameraSq = 9;
        model.setupAnim(s);
        require(knee.visible && elbow.visible && model.rightLeg.skipDraw,"return to detail");
        s.sleeping=true;
        model.setupAnim(s);
        require(!elbow.visible && !model.rightArm.skipDraw,"sleep clears previous pose");
        vehicleDynamics();
        Napuli.LOGGER.info("[MOTION] PASS: {} frames, {} gestures, {} activities, {} ride states",
                frames,Gesture.values().length,Activity.values().length,ResidentMotion.Ride.values().length);
    }

    private static void vehicleDynamics() {
        var d = new VehicleMotion.Dynamics();
        d.advance(0,0,0,0,.4f);
        d.advance(1,0,.4,0,.4f);
        require(Math.abs(d.rotation-1)<.001f,"wheel travel");
        d.advance(1,0,.4,0,.4f);
        require(Math.abs(d.rotation-1)<.001f,"rendering twice must not advance wheels");
        d.advance(2,0,0,0,.4f);
        require(Math.abs(d.rotation)<.001f,"reversing must undo wheel travel");
        d.advance(3,10,10,179,.4f);
        require(d.pitch==0 && d.steering==0 && d.roll==0,"reset suspension after a position correction");
        d.advance(4,10,9.8,-179,.4f);
        require(d.steering>0 && d.steering<.1f,"steer through the yaw boundary by the short arc");
    }

    private static void require(boolean valid,String message) {
        if (!valid) throw new IllegalStateException("Resident motion: "+message);
    }

    private ResidentMotionTest() {}
}
