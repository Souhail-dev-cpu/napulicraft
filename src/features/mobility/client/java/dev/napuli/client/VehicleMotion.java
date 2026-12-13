package dev.napuli.client;

import java.util.WeakHashMap;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Wheel angle integrates signed travel in blocks. Suspensions respond to acceleration and yaw rate. */
final class VehicleMotion {
    private final WeakHashMap<Entity, Dynamics> vehicles = new WeakHashMap<>();

    Dynamics sample(Entity vehicle, LivingEntityRenderState s, float delta, float radius) {
        var d = vehicles.computeIfAbsent(vehicle, ignored -> new Dynamics());
        d.advance(vehicle.tickCount+delta, s.x, s.z, vehicle.getYRot(delta), radius);
        return d;
    }

    static final class Dynamics {
        private float time = -1, yaw, speed;
        private double x, z;
        float rotation, steering, roll, pitch;

        void advance(float now, double px, double pz, float heading, float radius) {
            float dt = now-time;
            double dx = px-x, dz = pz-z;
            if (time < 0 || dt > 6 || dt < 0 || dx*dx+dz*dz > 9) {
                speed = steering = roll = pitch = 0;
            } else if (dt > .0001f) {
                float change = Mth.wrapDegrees(heading-yaw);
                float mid = (yaw+change*.5f)*Mth.DEG_TO_RAD;
                float distance = (float)(dz*Mth.cos(mid)-dx*Mth.sin(mid));
                rotation = (rotation + distance/radius) % (2*Mth.PI);
                float a = dt/(1.8f+dt);
                float next = Mth.lerp(a,speed,Math.clamp(distance/dt,-1,1));
                float turn = Math.clamp(change/dt*.06f,-.46f,.46f);
                steering = Mth.lerp(a,steering,turn);
                roll = Mth.lerp(a,roll,Math.clamp(steering*next,-.18f,.18f));
                pitch = Mth.lerp(a,pitch,Math.clamp((next-speed)/dt,-.07f,.07f));
                speed = next;
            } else return;
            x = px; z = pz; yaw = heading; time = now;
        }
    }

    static float ease(float x) { return x*x*(3-2*x); }
}
