package dev.napuli.client;

import dev.napuli.CityVehicle;
import dev.napuli.Motorino;
import dev.napuli.Phones;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

/** Blend the player's hands onto the controls and back, including local and remote third-person views. */
public final class PassengerMotion {
    private static final WeakHashMap<Player, PassengerMotion> TRACKS = new WeakHashMap<>();
    private float last = -1, grip, rail, turn, phone, scooter, run, air, impact, fall;

    public static void apply(PlayerModel model, AvatarRenderState state) {
        var world = Minecraft.getInstance().level;
        if (world == null || state.distanceToCameraSq > 48*48 || CompanionOptions.current.reducedMotion
                || FootballActionClient.active(state.id) || state.isVisuallySwimming || state.isFallFlying
                || !(world.getEntity(state.id) instanceof Player player) || !player.isAlive() || player.isSleeping()) return;
        var vehicle = player.getVehicle();
        boolean bike = vehicle instanceof Motorino;
        boolean driving = bike && vehicle.getFirstPassenger()==player
                || vehicle instanceof CityVehicle car && car.isDriverSeat(player);
        boolean standing = vehicle instanceof CityVehicle car && car.standing(player);
        boolean reading = vehicle==null && !player.getMainHandItem().isEmpty() && Phones.model(player.getMainHandItem())!=null;
        boolean onFoot = vehicle==null && world.dimension()==dev.napuli.NapoliMap.LEVEL
                && state.distanceToCameraSq < (CompanionOptions.current.lightPreset ? 12*12 : 32*32);
        var motion = TRACKS.get(player);
        if (motion==null) {
            if (!driving && !standing && !reading && !onFoot) return;
            motion = new PassengerMotion();
            TRACKS.put(player,motion);
        }
        float time = state.ageInTicks;
        float dt = time - motion.last;
        if (motion.last<0 || dt<0 || dt>12) dt = 1;
        motion.last = time;
        float a = 1-(float)Math.exp(-dt*.38f);
        motion.grip = Mth.lerp(a,motion.grip,driving?1:0);
        motion.rail = Mth.lerp(a,motion.rail,standing?1:0);
        motion.scooter = Mth.lerp(a,motion.scooter,bike?1:0);
        motion.phone = Mth.lerp(a,motion.phone,reading?1:0);
        float rate = vehicle==null ? 0 : Math.clamp(Mth.wrapDegrees(vehicle.getYRot()-vehicle.yRotO)/9f,-1,1);
        motion.turn = Mth.lerp(a,motion.turn,rate);
        if (!onFoot && motion.grip+motion.rail+motion.phone<.005f) {
            TRACKS.remove(player);
            return;
        }
        if (state.swingAnimation>0) return;
        if (onFoot) motion.walk(model,player,state,dt,a);
        if (state.isUsingItem) {
            copy(model.jacket,model.body);
            return;
        }
        float tilt = motion.turn*(.13f*motion.scooter-.065f*motion.rail);
        model.body.xRot += motion.grip*(.055f+.09f*motion.scooter);
        model.body.zRot += tilt;
        model.head.zRot += tilt*.46f;
        boolean right = player.getMainArm()==HumanoidArm.RIGHT;
        motion.arm(model.rightArm,1,time,right);
        motion.arm(model.leftArm,-1,time,!right);
        copy(model.leftSleeve,model.leftArm);
        copy(model.rightSleeve,model.rightArm);
        copy(model.leftPants,model.leftLeg);
        copy(model.rightPants,model.rightLeg);
        copy(model.jacket,model.body);
    }

    private void walk(PlayerModel m, Player p, AvatarRenderState state, float dt, float a) {
        if (state.isCrouching || p.isInWater() || p.getAbilities().flying || p.onClimbable()) {
            air = impact = fall = run = 0;
            return;
        }
        float speed = Math.clamp(state.walkAnimationSpeed,0,1);
        float phase = state.walkAnimationPos*.6662f;
        float breath = Mth.sin((state.ageInTicks+state.id)*.115f);
        run = Mth.lerp(a,run,p.isSprinting()?speed:0);
        air = Mth.lerp(a,air,p.onGround()?0:1);
        impact *= 1-a;
        if (!p.onGround()) fall = Math.max(fall,Math.clamp((float)-p.getDeltaMovement().y,0,.8f));
        else if (fall>0 && dt>0) {
            impact = fall;
            fall = 0;
        }
        float weight = speed*(1-air);
        float lean = .015f*breath + .12f*run + .14f*impact;
        float twist = .09f*Mth.cos(phase)*weight;
        m.body.xRot += lean;
        m.body.yRot += twist;
        m.head.xRot -= lean*.45f;
        m.head.zRot += .028f*Mth.sin(phase)*weight;
        if (state.isUsingItem) return; // preserve the native hand-to-mouth and item poses
        m.rightArm.zRot += .21f*air + .08f*impact;
        m.leftArm.zRot -= .21f*air + .08f*impact;
        m.rightLeg.xRot += .25f*air;
        m.leftLeg.xRot -= .25f*air;
        m.rightArm.yRot += twist;
        m.leftArm.yRot += twist;
    }

    private void arm(ModelPart arm, int side, float time, boolean main) {
        float steering = side*turn;
        arm.xRot = Mth.lerp(grip,arm.xRot,-1.23f-.15f*scooter+.19f*steering);
        arm.yRot = Mth.lerp(grip,arm.yRot,-side*(.21f-.19f*scooter));
        arm.zRot = Mth.lerp(grip,arm.zRot,.12f*turn+.065f*side*scooter);
        if (side<0) {
            arm.xRot = Mth.lerp(rail,arm.xRot,-2.62f+.04f*Mth.sin(time*.15f));
            arm.zRot = Mth.lerp(rail,arm.zRot,-.25f);
        }
        if (main) {
            arm.xRot = Mth.lerp(phone,arm.xRot,-1.31f+.03f*Mth.sin(time*.14f));
            arm.yRot = Mth.lerp(phone,arm.yRot,-side*.27f);
        }
    }

    private static void copy(ModelPart to, ModelPart from) {
        to.setRotation(from.xRot,from.yRot,from.zRot);
    }
    private PassengerMotion() {}
}
