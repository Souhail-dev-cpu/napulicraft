package dev.napuli.client;

import dev.napuli.CityGestures.Gesture;
import dev.napuli.CityVehicle;
import dev.napuli.Motorino;
import dev.napuli.NapoliHouseholds.Activity;
import dev.napuli.NapoliResident;
import dev.napuli.NapoliResident.Role;
import dev.napuli.PhoneModel;
import dev.napuli.Phones;
import dev.napuli.client.NapoliResidentModel.State;
import java.util.WeakHashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Client-only animation. No world reference, model or entity is retained by a track. */
final class ResidentMotion {
    private static final float TAU = 6.2831853f;
    private static float sin(float radians) { return Mth.sin(radians); }
    private static float cos(float radians) { return Mth.cos(radians); }
    static float ease(float x) {
        x = Math.clamp(x, 0, 1);
        return x*x*x*(10+x*(6*x-15));
    }
    private static float beat(float phase, float start, float peak, float end) {
        return ease((phase-start)/(peak-start)) * ease((end-phase)/(end-peak));
    }

    /** Values relative to neutral. Pitch is positive toward the back, elbow flexion is negative. */
    static final class Arm {
        float pitch, yaw, roll, elbow, weight;
        void set(float pitch, float yaw, float roll, float elbow, float weight) {
            this.pitch = pitch;
            this.yaw = yaw;
            this.roll = roll;
            this.elbow = elbow;
            this.weight = weight;
        }
        void blend(Arm a, Arm b, float t) {
            set(Mth.lerp(t,a.pitch,b.pitch), Mth.lerp(t,a.yaw,b.yaw), Mth.lerp(t,a.roll,b.roll),
                    Mth.lerp(t,a.elbow,b.elbow), Mth.lerp(t,a.weight,b.weight));
        }
    }

    static final class Frame {
        final Arm right = new Arm(), left = new Arm();
        float bow, twist, tilt, nod, glance, lean, seated, talk, climb, steering;
        void reset() {
            right.set(0,0,0,0,0);
            left.set(0,0,0,0,0);
            bow = twist = tilt = nod = glance = lean = seated = talk = climb = steering = 0;
        }
        void blend(Frame a, Frame b, float t) {
            right.blend(a.right,b.right,t);
            left.blend(a.left,b.left,t);
            bow = Mth.lerp(t,a.bow,b.bow);
            twist = Mth.lerp(t,a.twist,b.twist);
            tilt = Mth.lerp(t,a.tilt,b.tilt);
            nod = Mth.lerp(t,a.nod,b.nod);
            glance = Mth.lerp(t,a.glance,b.glance);
            lean = Mth.lerp(t,a.lean,b.lean);
            seated = Mth.lerp(t,a.seated,b.seated);
            talk = Mth.lerp(t,a.talk,b.talk);
            climb = Mth.lerp(t,a.climb,b.climb);
            steering = Mth.lerp(t,a.steering,b.steering);
        }
    }

    enum Ride { NONE, SEATED, DRIVER, SCOOTER, STANDING }

    private final WeakHashMap<NapoliResident, Track> tracks = new WeakHashMap<>();
    // Render-only prop. It never replaces an inventory item or becomes a drop.
    private net.minecraft.world.item.ItemStack phone;

    void extract(NapoliResident npc, State s, float delta) {
        if (s.gesture == Gesture.SHOW_PHONE && s.rightHandItemStack.isEmpty()) {
            if (phone == null) phone = Phones.ITEMS.get(PhoneModel.IPHONE_18_PRO_MAX).getDefaultInstance();
            net.minecraft.client.Minecraft.getInstance().getItemModelResolver().updateForLiving(
                    s.rightHandItemState, phone, net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, npc);
        }
        if (s.role == Role.GIORGIA_MELONI || CompanionOptions.current.reducedMotion || s.sleeping) {
            s.motion.reset();
            return;
        }
        var vehicle = npc.getVehicle();
        Ride ride = Ride.NONE;
        float turn = 0;
        if (vehicle != null) {
            ride = Ride.SEATED;
            if (vehicle instanceof Motorino && vehicle.getFirstPassenger() == npc) ride = Ride.SCOOTER;
            if (vehicle instanceof CityVehicle car) {
                if (car.standing(npc)) ride = Ride.STANDING;
                else if (car.isDriverSeat(npc))
                    ride = Ride.DRIVER;
            }
            turn = Math.clamp(Mth.wrapDegrees(vehicle.getYRot()-vehicle.yRotO) / 9f,-1,1);
        }
        var track = tracks.computeIfAbsent(npc, ignored -> new Track());
        track.sample(s, npc.tickCount + delta, ride, npc.onClimbable() && !npc.onGround(), turn);
    }

    // Snapshot the actually displayed pose on interruption, including the middle of a previous blend.
    static final class Track {
        private final Frame start = new Frame(), current = new Frame(), target = new Frame();
        private Gesture gesture;
        private Activity activity;
        private Ride ride;
        private boolean talking, climbing;
        private float since, duration, last, steer;
        void sample(State s, float time, Ride mode, boolean ladder, float turn) {
            boolean speak = s.speech != null && s.gesture == Gesture.NONE;
            boolean first = gesture == null || time < last || time - last > 16;
            if (first || gesture != s.gesture || activity != s.activity || mode != ride
                    || talking != speak || climbing != ladder) {
                start.blend(current,current,0);
                duration = ride != mode ? 8 : ladder || climbing ? 4 : 5;
                since = time;
                gesture = s.gesture;
                activity = s.activity;
                talking = speak;
                climbing = ladder;
                ride = mode;
            }
            float elapsed = time - since;
            float dt = Math.max(0,time-last);
            steer = first ? turn : Mth.lerp(dt / (2 + dt),steer,turn);
            last = time;
            target.reset();
            float t = elapsed * (.95f + .012f * (s.animationOffset % 9));
            pose(target,gesture,activity,t,mode,speak,ladder,steer);
            current.blend(start,target,first ? 1 : ease(elapsed/duration));
            // An entity disappearing off screen must not restart its entry on the next frame.
            if (first) start.blend(current,current,0);
            s.motion.blend(current,current,0);
        }
    }

    static void pose(Frame f, Gesture gesture, Activity activity, float t, Ride ride,
                     boolean talking, boolean ladder, float turn) {
        Arm r = f.right, l = f.left;
        float phase = t % 32 / 32f;
        float wave = sin(phase*TAU), back = cos(phase*TAU);
        if (ladder && ride == Ride.NONE) {
            f.climb = 1;
            f.nod = -.29f;
            f.bow = .08f;
            return;
        }
        if (ride != Ride.NONE) {
            f.seated = ride == Ride.STANDING ? 0 : 1;
            f.steering = turn;
            f.lean = turn * (ride == Ride.SCOOTER ? .20f : -.055f);
            if (ride == Ride.DRIVER || ride == Ride.SCOOTER) {
                boolean bike = ride == Ride.SCOOTER;
                float reach = bike ? -1.02f : -.83f;
                f.bow = bike ? .19f : .07f;
                f.nod = -f.bow*.6f;
                r.set(reach + turn*.14f,-.15f,.03f,-.55f-turn*.16f,1);
                l.set(reach - turn*.14f,.15f,-.03f,-.55f+turn*.16f,1);
                return;
            }
            if (ride == Ride.STANDING) {
                l.set(-2.44f,.13f,-.22f,-.46f,1);
            } else {
                r.set(-.42f,-.18f,.04f,-.76f,1);
                l.set(-.42f,.18f,-.04f,-.76f,1);
            }
        }

        switch (gesture) {
            case NONE -> {
                if (talking) {
                    float accent = beat(phase,.05f,.28f,.72f);
                    f.talk = 1;
                    f.nod = .06f*wave + .075f*accent;
                    f.twist = .09f*wave;
                    f.tilt = .038f*back;
                    r.set(-.19f-.19f*accent,-.16f,.21f+.13f*back,-.75f-.37f*accent,.92f);
                    if (ride == Ride.NONE) l.set(-.27f+.19f*wave,.22f,-.13f,-.64f+.31f*wave,.85f);
                } else if (ride == Ride.NONE) routine(f,activity,t,wave,back);
            }
            case CHOP -> {
                float stroke = t % 13 / 13f;
                float raise = beat(stroke,0,.49f,.73f);
                float strike = beat(stroke,.5f,.74f,1);
                r.set(-.73f-.38f*raise+.07f*strike,-.23f,.10f,-.42f-.68f*raise,1);
                l.set(-.82f,.24f,-.05f,-.36f,1);
                f.nod = .32f + .045f*strike;
                f.bow = .13f+.05f*strike;
                f.twist = -.08f+.095f*raise;
            }
            case STIR -> {
                r.set(-.62f+.15f*wave,-.39f+.24f*back,.14f,-.64f+.21f*back,1);
                l.set(-.72f,.24f,-.07f,-.4f,1);
                f.nod = .32f;
                f.twist = .09f*back;
                f.bow = .13f+.03f*wave;
            }
            case CARRY -> {
                r.set(-.40f,-.21f,.08f,-.98f,1);
                l.set(-.40f,.21f,-.08f,-.98f,1);
                f.bow = -.04f;
                f.nod = .09f;
            }
            case PACK -> {
                float fold = beat(phase,.02f,.35f,.85f);
                r.set(-.81f,-.12f-.44f*fold,.2f-.13f*fold,-.57f+.26f*wave,1);
                l.set(-.88f,.28f+.24f*fold,-.12f,-.39f-.18f*wave,1);
                f.nod = .3f;
                f.bow = .08f+.07f*fold;
            }
            case EAT -> {
                float bite = beat(phase,.04f,.39f,.94f);
                float chew = sin(t*.96f)*bite;
                r.set(-.48f-.47f*bite,-.27f-.23f*bite,.07f,-.69f-1.42f*bite+.055f*chew,1);
                l.set(-.36f,.25f,-.06f,-1.03f,1);
                f.nod = .17f+.11f*bite+.035f*chew;
                f.tilt = -.05f*bite;
            }
            case WASH -> {
                float scrub = sin(t*.51f);
                r.set(-.71f+.15f*scrub,-.41f+.11f*wave,.09f,-.48f-.18f*wave,1);
                l.set(-.71f-.15f*scrub,.41f+.11f*wave,-.09f,-.48f+.18f*wave,1);
                f.bow = .17f;
                f.nod = .3f;
                f.twist = .06f*scrub;
            }
            case YAWN -> {
                float stretch = beat(t%52/52f,0,.44f,1);
                r.set(-.21f-.78f*stretch,-.54f,.07f,-.36f-1.64f*stretch,1);
                f.nod = -.21f*stretch;
                f.bow = -.09f*stretch;
                f.tilt = .11f*stretch;
            }
            case WAVE -> {
                float flick = sin(t*.47f);
                r.set(-1.48f,.51f,-.23f+.29f*flick,-1.27f+.13f*cos(t*.47f),1);
                f.tilt = .085f;
                f.twist = -.1f;
                f.nod = .065f*wave;
            }
            case SAD -> {
                f.bow = .12f; f.nod = .32f+.034f*wave; f.tilt = -.075f; f.lean = .04f*back;
            }
            case HAPPY -> {
                r.set(-1.97f-.28f*wave,-.03f,.57f,-.81f+.25f*wave,1);
                l.set(-1.97f+.28f*wave,.03f,-.57f,-.81f-.25f*wave,1);
                f.tilt = .105f*wave; f.nod = -.14f; f.twist = .13f*back;
            }
            case SWEEP -> {
                r.set(-.68f+.27f*wave,-.45f,.13f,-.55f+.27f*back,1);
                l.set(-.49f+.25f*wave,.34f,-.08f,-.87f-.22f*back,1);
                f.twist = .32f*wave; f.bow = .18f+.04f*back; f.nod = .3f;
            }
            case EXAMINE -> {
                f.nod = .35f+.052f*wave; f.tilt = .095f*back; f.bow = .16f;
                r.set(-.62f,-.27f,.06f,-.91f+.19f*wave,1);
            }
            case TABLE_MOVE -> {
                // Reach from the seated hip, extend across the board and withdraw.
                float reach=beat(t,0,22,44);
                f.nod=.24f+.16f*reach;
                f.bow=.08f+.32f*reach;
                f.twist=-.18f*reach;
                r.set(-.56f-.56f*reach,-.2f-.18f*reach,.035f,-.76f+.59f*reach,1);
                l.set(-.47f,.23f,-.07f,-.86f,1);
            }
            case WRITE -> {
                float line = t%44/44f;
                float reset = beat(line,.79f,.91f,1);
                float pen = sin(t*1.12f);
                r.set(-.8f+.038f*pen,-.45f+.33f*(ease(line/.78f)-ease((line-.8f)/.2f)),.08f,-.47f-.23f*reset,1);
                l.set(-.72f,.19f,-.09f,-.44f,1);
                f.nod = .36f-.07f*reset; f.glance = .05f*wave; f.bow = .16f;
            }
            case TEACH -> {
                float point = beat(phase,.04f,.48f,.99f);
                r.set(-.55f-1.04f*point,-.28f+.38f*wave,.2f,-1.13f+.96f*point,1);
                l.set(-.39f,.15f,-.14f,-.72f,1);
                f.twist = .13f*wave; f.glance = .17f*wave; f.nod = .06f*back;
            }
            case PHONE_CALL -> {
                r.set(-.93f,-.035f,.055f,-2.14f+.026f*back,1);
                f.tilt = .115f; f.nod = .09f+.048f*wave;
            }
            case SHOW_PHONE -> {
                float show = beat(phase,.06f,.45f,.97f);
                r.set(-.58f-.55f*show,-.14f+.23f*show,.13f,-1.23f+.71f*show,1);
                l.set(-.43f,.27f,-.12f,-.86f+.12f*wave,.9f);
                f.nod = .31f-.26f*show; f.twist = .16f*show; f.talk = 1;
            }
            case DASH -> {
                f.bow = .22f;
                f.nod = -.12f;
                r.set(-.14f,-.03f,.12f,-1.32f,.38f);
                l.set(-.14f,.03f,-.12f,-1.32f,.38f);
            }
            case SHOUT -> {
                r.set(-1.04f,-.34f,.34f,-1.71f,1);
                l.set(-1.04f,.34f,-.34f,-1.71f,1);
                f.bow = .13f+.05f*wave; f.nod = -.26f+.08f*back; f.talk = 1;
            }
        }
    }

    private static void routine(Frame f, Activity activity, float t, float wave, float back) {
        float focus = sin(t*.073f);
        switch (activity) {
            case REST -> { f.nod = .047f*focus; f.glance = .1f*focus; }
            case MATCH -> { f.glance = .24f*focus; f.nod = -.09f+.07f*wave; f.bow = .08f; }
            case PLAY -> { f.twist = .17f*wave; f.lean = .04f*back; f.nod = -.07f; }
            case SLEEP -> { f.nod = .27f; f.bow = .09f; }
            case WORK -> {
                f.right.set(-.42f+.18f*wave,-.26f,.1f,-.87f-.28f*wave,.77f);
                f.nod = .15f+.09f*back;
            }
            case SCHOOL -> { f.nod = .09f*wave; f.glance = .19f*focus; }
            case SHOP -> {
                f.glance = .26f*focus; f.bow = .08f; f.nod = .21f;
                f.right.set(-.64f-.38f*wave,-.28f,.09f,-.66f+.18f*wave,.72f);
            }
            case SOCIAL -> { f.nod = .075f*wave; f.tilt = .057f*focus; }
            case CARE -> {
                f.bow = .19f; f.nod = .28f;
                f.right.set(-.54f,-.43f,.16f,-.83f+.13f*back,1);
                f.left.set(-.54f,.43f,-.16f,-.83f+.13f*back,1);
            }
            case WAIT, WAIT_TRANSIT -> {
                f.glance = .32f*focus; f.lean = .042f*focus;
                f.nod = .07f*back;
            }
            case COMMUTE -> { f.bow = .05f; f.glance = .082f*focus; }
            // Activity can arrive before its gesture packet. Keep the two poses consistent.
            case COOK -> pose(f,Gesture.STIR,activity,t,Ride.NONE,false,false,0);
            case PREPARE -> pose(f,Gesture.CHOP,activity,t,Ride.NONE,false,false,0);
            case FRIDGE, FETCH, SET_TABLE -> pose(f,Gesture.CARRY,activity,t,Ride.NONE,false,false,0);
            case WASH, CLEAN, DISHES -> pose(f,Gesture.WASH,activity,t,Ride.NONE,false,false,0);
            case EAT -> pose(f,Gesture.EAT,activity,t,Ride.NONE,false,false,0);
            case CELEBRATE -> pose(f,Gesture.HAPPY,activity,t,Ride.NONE,false,false,0);
            case STUDY -> pose(f,Gesture.WRITE,activity,t,Ride.NONE,false,false,0);
        }
    }

    /** Retain the single-cube vanilla limbs for distant characters and for the reduced motion option. */
    static void addJoints(PartDefinition root) {
        for (boolean left : new boolean[]{true,false}) {
            String side = left ? "left_" : "right_";
            split(root.getChild(side+"arm"),40,left ? -1 : -3,-2,left);
            split(root.getChild(side+"leg"),0,-2,0,left);
            root.getChild(side+"leg").getChild("lower").addOrReplaceChild("toe",CubeListBuilder.create().texOffs(3,30).mirror(left)
                    .addBox(-2,4.75f,-3,4,1.2f,1), PartPose.ZERO);
        }
    }
    private static void split(PartDefinition limb, int u, int x, int y, boolean mirror) {
        // Original skins have 12 rows, six on either side of the joint.
        limb.addOrReplaceChild("upper",CubeListBuilder.create().texOffs(u,16).mirror(mirror)
                .addBox(x,y,-2,4,6,4)
                .texOffs(u,22).addBox(x+.12f,y+4.9f,-1.88f,3.76f,2.1f,3.76f), PartPose.ZERO);
        limb.addOrReplaceChild("lower",CubeListBuilder.create().texOffs(u,22).mirror(mirror)
                .addBox(x,0,-2,4,6,4), PartPose.offset(0,y+6,0));
    }

    static final class Joints {
        private final ModelPart rightSleeve, leftSleeve, rightThigh, leftThigh;
        final ModelPart rightElbow, leftElbow, rightKnee, leftKnee;
        Joints(NapoliResidentModel m) {
            rightSleeve=m.rightArm.getChild("upper"); leftSleeve=m.leftArm.getChild("upper");
            rightThigh=m.rightLeg.getChild("upper"); leftThigh=m.leftLeg.getChild("upper");
            rightElbow=m.rightArm.getChild("lower"); leftElbow=m.leftArm.getChild("lower");
            rightKnee=m.rightLeg.getChild("lower"); leftKnee=m.leftLeg.getChild("lower");
        }
        /** straight knees, and elbows bent only when the hands are behind the head */
        void rest(boolean behind) {
            rightKnee.xRot = leftKnee.xRot = 0; rightElbow.xRot = leftElbow.xRot = behind ? -1.5f : -.15f; rightThigh.yRot = leftThigh.yRot = rightThigh.zRot = leftThigh.zRot = 0;
        }
        private static void enable(ModelPart limb, ModelPart upper, ModelPart lower, boolean enabled) {
            limb.skipDraw = enabled;
            upper.visible = lower.visible = enabled;
        }

        void animate(NapoliResidentModel m, State s, ModelPart browR, ModelPart browL, ModelPart lidR,
                     ModelPart lidL, ModelPart ponytail, ModelPart braid, ModelPart bag) {
            boolean low = CompanionOptions.current.lightPreset;
            boolean reduced = CompanionOptions.current.reducedMotion;
            boolean eligible = s.role != Role.GIORGIA_MELONI && !s.sleeping && s.deathTime == 0
                    && !s.isVisuallySwimming && !s.isFallFlying;
            float detail = ease((float)((low ? 20*20 : 42*42)-s.distanceToCameraSq)/(low ? 280 : 1088));
            boolean articulated = eligible && !reduced && detail > 0;
            enable(m.rightArm,rightSleeve,rightElbow,articulated);
            enable(m.leftArm,leftSleeve,leftElbow,articulated);
            enable(m.rightLeg,rightThigh,rightKnee,articulated);
            enable(m.leftLeg,leftThigh,leftKnee,articulated);
            if (!eligible) return;
            if (reduced) {
                if (s.gesture == Gesture.PHONE_CALL) m.rightArm.setRotation(-2.62f,-.16f,-.27f);
                return;
            }
            Frame f = s.motion;
            float age = s.ageInTicks + 3.13f*s.animationOffset;
            float breath = sin(age*.107f);
            float stand = (1-f.seated)*(1-f.climb);
            float speed = Math.clamp(s.walkAnimationSpeed*1.35f,0,1)*stand;
            float step = s.walkAnimationPos*.6662f;
            float stride = sin(step), swing = cos(step);
            float side = .37f*stride*speed;
            float drop = (.36f+.65f*swing*swing)*speed + .09f*(1-breath)*stand;
            float tired = Math.clamp((40-s.vitality)/40f,0,1);
            float bow = f.bow + detail*(.015f*breath + .12f*tired + .095f*speed);
            float twist = f.twist + detail*(.135f*swing*speed + .019f*sin(age*.066f));
            float bank = f.lean + detail*(.024f*stride*speed + .013f*breath);
            if (articulated) {
                // Both feet use the same leg length and pelvis height, half a stride apart.
                leg(m.rightLeg,rightKnee,swing,stride,speed,drop,f,age,1,detail);
                leg(m.leftLeg,leftKnee,-swing,-stride,speed,drop,f,age,-1,detail);
                m.rightLeg.x += side*detail;
                m.leftLeg.x += side*detail;
            }
            // Rotate the chest about the hips. Translate head and shoulder pivots with the collar.
            float dy = detail*(drop + 12*(1-cos(bow)*cos(bank)));
            float dx = detail*(side + 12*sin(bank));
            float dz = -12*sin(bow)*detail;
            m.body.xRot += bow; m.body.yRot += twist; m.body.zRot += bank;
            m.body.x += dx; m.body.y += dy; m.body.z += dz;
            m.head.x += dx; m.head.y += dy; m.head.z += dz;
            m.head.xRot += f.nod + detail*(.13f*tired - .023f*breath + .024f*speed*cos(2*step));
            m.head.zRot += f.tilt + bank*.53f;
            m.head.yRot += f.glance;
            arm(m.rightArm,rightElbow,f.right,1,dx,dy,dz,twist,bank,swing*speed,speed,breath,f.climb,age,detail);
            arm(m.leftArm,leftElbow,f.left,-1,dx,dy,dz,twist,bank,-swing*speed,speed,breath,f.climb,age,detail);
            if (articulated) {
                float eyelids = Math.max(beat(age%113,0,1.35f,4.7f), .46f*tired);
                lidR.visible = lidL.visible = s.role != Role.PEPPE_FETISH && eyelids>.025f;
                lidR.yScale = lidL.yScale = eyelids;
                float emphasis = f.talk*(.09f+.09f*sin(age*.53f));
                browR.y -= emphasis; browL.y -= .68f*emphasis;
                float sway = .12f*speed*sin(step-.9f)+.024f*sin(age*.14f);
                braid.zRot += sway; ponytail.zRot += sway;
                ponytail.xRot -= .12f*speed*(1+sin(step*2-.55f));
                bag.zRot -= sway*.45f;
            }
            SportActionClient.pose(m,s.footballActor,s.ageInTicks);
        }

        private static void leg(ModelPart thigh, ModelPart knee, float stride, float flight, float speed,
                                float drop, Frame frame, float age, float sign, float detail) {
            float lift = Math.max(0,flight);
            float z = 4.65f*stride*speed;
            float y = 12-drop-2.67f*lift*lift*speed;
            // Solve the two equal six-pixel links to the ankle. Clamp at full extension.
            float bend = (float)Math.acos(Math.min(1,Math.sqrt(y*y+z*z)/12));
            float pitch = (float)Math.atan2(z,y)-bend;
            float climb = sin(age*.37f)*sign;
            pitch = Mth.lerp(frame.climb,pitch,-.62f+.55f*climb);
            bend = Mth.lerp(frame.climb,bend,.39f-.33f*climb);
            pitch = Mth.lerp(frame.seated,pitch,-1.47f);
            knee.xRot = Mth.lerp(frame.seated,2*bend,1.31f)*detail;
            thigh.xRot = Mth.lerp(detail,thigh.xRot,pitch);
            thigh.yRot = Mth.lerp(detail,thigh.yRot,sign*.15f*frame.seated);
            thigh.zRot = Mth.lerp(detail,thigh.zRot,sign*.09f*frame.seated);
            thigh.y += drop * detail;
        }

        private static void arm(ModelPart shoulder, ModelPart elbow, Arm f, int sign, float x, float y, float z,
                                float twist, float bank, float swing, float speed, float breath,
                                float ladder, float age, float detail) {
            shoulder.x += x;
            shoulder.y += y - 5*sign*sin(bank)*detail;
            shoulder.z += z + 5*sign*sin(twist)*detail;
            float pitch = Mth.lerp(detail,shoulder.xRot,-.035f - swing*.59f);
            float flex = -.14f-.36f*speed-.12f*swing;
            // At distance approximate the whole arm direction with a single rigid limb.
            pitch = Mth.lerp(f.weight,pitch,f.pitch + (1-detail)*f.elbow*.5f);
            shoulder.xRot = Mth.lerp(ladder,pitch,-1.84f-.71f*sign*sin(age*.37f));
            shoulder.yRot = Mth.lerp(f.weight,shoulder.yRot,f.yaw) + .35f*twist;
            shoulder.zRot = Mth.lerp(f.weight,sign*(.095f+.02f*breath),f.roll) + bank;
            elbow.xRot = detail*Mth.lerp(ladder,Mth.lerp(f.weight,flex,f.elbow),-.45f);
        }
    }
}
