package dev.napuli.client;

import dev.napuli.NapoliResident;
import dev.napuli.NapoliResident.Role;
import dev.napuli.Napuli;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumMap;
import java.util.List;
import java.util.Set;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/**
 * One humanoid model for all the city people, with many hats, hairstyles and props that are switched on per role
 * (and per variant for passers-by and carabinieri), so nobody shares the same silhouette.
 * Women get slimmer arms. Texture is 128x128; UVs must match tools/GenResidentTextures.java.
 */
final class NapoliResidentModel extends HumanoidModel<NapoliResidentModel.State> {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(Napuli.id("residente"), "main");

	private final ResidentMotion.Joints joints;
	private final ModelPart curls, ponytail, cap, scarf, fringe, bob, braid, curlsTop, earrings, hood, bag, waves, sidePart;
	private final ModelPart peppePortrait, nose, ears, apron, beltPouch, spectacles;
	private final ModelPart browRight,browLeft,lidRight,lidLeft;
	private final ModelPart toque, coppola, mandolin, headscarf, longHair, bun, hairband, skirt, ccCap, beret, bandana;

	NapoliResidentModel(ModelPart root) {
		super(root);
        joints = new ResidentMotion.Joints(this);
		peppePortrait = head.getChild("peppe_portrait");
        spectacles=head.getChild("spectacles");
        nose=head.getChild("roster_nose");
        ears=head.getChild("roster_ears");
        apron=body.getChild("service_apron");
        beltPouch=body.getChild("belt_pouch");
		browRight=head.getChild("brow_right");browLeft=head.getChild("brow_left");lidRight=head.getChild("lid_right");lidLeft=head.getChild("lid_left");
		curls = head.getChild("curls"); ponytail = head.getChild("ponytail"); cap = head.getChild("cap");
		scarf = body.getChild("scarf"); fringe = head.getChild("fringe"); bob = head.getChild("bob");
		braid = head.getChild("braid"); curlsTop = head.getChild("curls_top"); earrings = head.getChild("earrings");
		hood = body.getChild("hood"); bag = body.getChild("bag"); waves = head.getChild("waves"); sidePart = head.getChild("side_part");
		toque = head.getChild("toque"); coppola = head.getChild("coppola"); mandolin = body.getChild("mandolin");
		headscarf = head.getChild("headscarf"); longHair = head.getChild("long_hair"); bun = head.getChild("bun");
		hairband = head.getChild("hairband"); skirt = body.getChild("skirt"); ccCap = head.getChild("cc_cap");
		beret = head.getChild("beret"); bandana = head.getChild("bandana");
	}

	static LayerDefinition layer() {
		var mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
		ResidentMotion.addJoints(mesh.getRoot());
		var head = mesh.getRoot().getChild("head");
		var torso = mesh.getRoot().getChild("body");
		var glasses=CubeListBuilder.create().texOffs(0,20);
        for(float left:new float[]{-3.65f,.45f}){
            glasses.addBox(left,-5.1f,-4.28f,3.2f,.35f,.35f).addBox(left,-3.5f,-4.28f,3.2f,.32f,.35f)
                    .addBox(left,-5,-4.28f,.32f,1.7f,.35f).addBox(left+2.9f,-5,-4.28f,.32f,1.7f,.35f);
        }
        glasses.addBox(-.6f,-4.8f,-4.28f,1.2f,.35f,.35f);
        head.addOrReplaceChild("spectacles",glasses,PartPose.ZERO);
        head.addOrReplaceChild("roster_nose", CubeListBuilder.create().texOffs(7,8)
                .addBox(-.65f,-.5f,-1,1.3f,1.4f,1.25f),PartPose.offset(0,-3.3f,-3.95f));
        head.addOrReplaceChild("roster_ears",CubeListBuilder.create().texOffs(7,8)
                .addBox(-4.6f,-4.7f,-.65f,.7f,1.9f,1.3f).addBox(3.9f,-4.7f,-.65f,.7f,1.9f,1.3f),PartPose.ZERO);
        torso.addOrReplaceChild("service_apron",CubeListBuilder.create().texOffs(18,19)
                .addBox(-3,2,-2.36f,6,6,.45f).addBox(-4,8,-2.45f,8,5,.5f),PartPose.ZERO);
        torso.addOrReplaceChild("belt_pouch",CubeListBuilder.create().texOffs(0,20)
                .addBox(3,8.5f,-2.65f,2.4f,3,2),PartPose.ZERO);
        head.addOrReplaceChild("brow_right",CubeListBuilder.create().texOffs(0,34).addBox(-.9f,0,0,1.8f,.22f,.08f),PartPose.offset(-2,-5.7f,-4.08f));
		head.addOrReplaceChild("brow_left",CubeListBuilder.create().texOffs(0,34).addBox(-.9f,0,0,1.8f,.22f,.08f),PartPose.offset(2,-5.7f,-4.08f));
		head.addOrReplaceChild("lid_right",CubeListBuilder.create().texOffs(8,8).addBox(-.9f,0,0,1.8f,1.1f,.08f),PartPose.offset(-2,-4.8f,-4.1f));
		head.addOrReplaceChild("lid_left",CubeListBuilder.create().texOffs(8,8).addBox(-.9f,0,0,1.8f,1.1f,.08f),PartPose.offset(2,-4.8f,-4.1f));
		// ---- original parts (UVs unchanged)
		head.addOrReplaceChild("curls", CubeListBuilder.create().texOffs(0, 34).addBox(-4.3f, -8.9f, -4.3f, 8.6f, 3, 8.6f)
				.texOffs(0, 47).addBox(-4.2f, -6.0f, 3, 8.4f, 3.5f, 1.5f), PartPose.ZERO);
		head.addOrReplaceChild("ponytail", CubeListBuilder.create().texOffs(0, 55).addBox(-1.5f, -6.5f, 4, 3, 7, 2), PartPose.ZERO);
		head.addOrReplaceChild("cap", CubeListBuilder.create().texOffs(0, 34).addBox(-4.3f, -8.7f, -4.2f, 8.6f, 3, 8.4f)
				.texOffs(0, 47).addBox(-3.7f, -6.1f, -6.7f, 7.4f, 1, 3), PartPose.ZERO);
		torso.addOrReplaceChild("scarf", CubeListBuilder.create().texOffs(35, 34).addBox(-4.1f, 0.3f, -2.15f, 8.2f, 2, 4.3f)
				.texOffs(35, 43).addBox(-1, 2, -2.4f, 2, 6, 1), PartPose.ZERO);
		head.addOrReplaceChild("fringe", CubeListBuilder.create().texOffs(64, 0).addBox(-4.1f, -8.3f, -4.6f, 5, 2, 1)
				.texOffs(76, 0).addBox(-4.1f, -7.3f, -4.6f, 2, 2, 1), PartPose.ZERO);
		head.addOrReplaceChild("bob", CubeListBuilder.create().texOffs(64, 5).addBox(-4.6f, -7, -3.9f, 1, 6, 8)
				.texOffs(64, 5).addBox(3.6f, -7, -3.9f, 1, 6, 8).texOffs(84, 5).addBox(-4.4f, -7, 3.8f, 8.8f, 7, 1), PartPose.ZERO);
		head.addOrReplaceChild("braid", CubeListBuilder.create().texOffs(64, 23).addBox(2.7f, -5, 3.4f, 2, 5, 2)
				.texOffs(72, 23).addBox(3, -0.5f, 3.7f, 1.6f, 5, 1.6f), PartPose.ZERO);
		head.addOrReplaceChild("curls_top", CubeListBuilder.create().texOffs(64, 34).addBox(-4.4f, -9.5f, -2.7f, 3, 2, 4)
				.texOffs(64, 34).addBox(-1.8f, -10.1f, -4.0f, 4, 3, 5).texOffs(64, 34).addBox(1.8f, -9.3f, -1.6f, 3, 2, 5), PartPose.ZERO);
		head.addOrReplaceChild("earrings", CubeListBuilder.create().texOffs(84, 24).addBox(-5, -2.8f, -1.4f, 1, 1, 1)
				.texOffs(84, 24).addBox(4, -2.8f, -1.4f, 1, 1, 1), PartPose.ZERO);
		torso.addOrReplaceChild("hood", CubeListBuilder.create().texOffs(86, 31).addBox(-3.6f, 0.2f, 2, 7, 4, 2), PartPose.ZERO);
		torso.addOrReplaceChild("bag", CubeListBuilder.create().texOffs(86, 40).addBox(1, 6.3f, -3.3f, 4, 4, 2)
				.texOffs(100, 40).addBox(1, 7.2f, -3.5f, 4, 1, 1), PartPose.ZERO);
		head.addOrReplaceChild("waves", CubeListBuilder.create().texOffs(64, 48).addBox(-4.3f, -8.7f, -3.8f, 8.6f, 2.6f, 8.4f)
				.texOffs(64, 23).addBox(-4.4f, -7.5f, -4.1f, 2, 3.2f, 1.2f).texOffs(72, 23).addBox(3.4f, -7.4f, -3.6f, 1.3f, 4.4f, 2.0f), PartPose.ZERO);
		head.addOrReplaceChild("side_part", CubeListBuilder.create().texOffs(92, 48).addBox(-4.4f, -8.4f, -4.15f, 8.6f, 2.1f, 8.3f)
				.texOffs(76, 0).addBox(1.0f, -8.0f, -4.5f, 3.4f, 2.2f, 1.2f), PartPose.ZERO);
		// ---- new parts (all in the lower half of the 128x128 texture)
		head.addOrReplaceChild("toque", CubeListBuilder.create().texOffs(0, 64).addBox(-3.5f, -14.5f, -3.5f, 7, 6, 7)
				.texOffs(0, 78).addBox(-4.2f, -9.2f, -4.2f, 8.4f, 1.2f, 8.4f), PartPose.ZERO);               // pizzaiolo hat
		head.addOrReplaceChild("coppola", CubeListBuilder.create().texOffs(36, 64).addBox(-4.4f, -8.9f, -4.4f, 8.8f, 2, 8.8f)
				.texOffs(36, 76).addBox(-4.0f, -7.3f, -6.8f, 8, 1, 2.4f), PartPose.ZERO);                  // flat cap
		torso.addOrReplaceChild("mandolin", CubeListBuilder.create().texOffs(74, 64).addBox(-2.5f, 1, 2.2f, 5, 7, 1.5f)
				.texOffs(74, 74).addBox(-0.5f, -4.5f, 2.4f, 1, 5.5f, 1), PartPose.rotation(0, 0, 0.35f)); // on the back
		head.addOrReplaceChild("headscarf", CubeListBuilder.create().texOffs(90, 64).addBox(-4.5f, -8.7f, -4.5f, 9, 4.5f, 9), PartPose.ZERO);
		head.addOrReplaceChild("long_hair", CubeListBuilder.create().texOffs(0, 90).addBox(-4.3f, -8.4f, 3.2f, 8.6f, 10, 1.6f), PartPose.ZERO);
		head.addOrReplaceChild("bun", CubeListBuilder.create().texOffs(22, 90).addBox(-1.5f, -10.8f, 1.2f, 3, 3, 3), PartPose.ZERO);
		head.addOrReplaceChild("hairband", CubeListBuilder.create().texOffs(36, 90).addBox(-4.4f, -8.3f, -4.4f, 8.8f, 1, 8.8f), PartPose.ZERO);
		torso.addOrReplaceChild("skirt", CubeListBuilder.create().texOffs(74, 90).addBox(-4.5f, 9, -2.6f, 9, 4, 5.2f), PartPose.ZERO);
		head.addOrReplaceChild("cc_cap", CubeListBuilder.create().texOffs(0, 104).addBox(-4.5f, -10.6f, -4.5f, 9, 3.2f, 9)
				.texOffs(0, 117).addBox(-3.5f, -7.4f, -6.3f, 7, 0.8f, 2), PartPose.ZERO);                  // carabiniere cap + visor
		head.addOrReplaceChild("beret", CubeListBuilder.create().texOffs(40, 104).addBox(-4.6f, -9.3f, -4.6f, 9.2f, 1.6f, 9.2f), PartPose.rotation(0, 0, -0.12f));
		head.addOrReplaceChild("bandana", CubeListBuilder.create().texOffs(80, 104).addBox(-4.4f, -8.7f, -4.4f, 8.8f, 2, 8.8f), PartPose.ZERO);
		// A narrower face with double-resolution texels, receding curls and a small raised nose.
		head.addOrReplaceChild("peppe_portrait", CubeListBuilder.create()
				.texOffs(0, 64).addBox(-7, -20, -7, 14, 20, 14)
				.texOffs(58, 64).addBox(-1.5f, -10, -8.2f, 3, 5, 2)
				.texOffs(74, 64).addBox(-9.2f, -15.5f, -3.1f, 3.5f, 8, 8)
				.texOffs(74, 64).addBox(5.7f, -15, -3.6f, 3.2f, 8, 8)
				.texOffs(74, 64).addBox(-8.8f, -9.1f, 0, 3.5f, 4.5f, 6)
				.texOffs(74, 64).addBox(5.9f, -9.2f, 0.9f, 3, 4, 6)
				.texOffs(74, 64).addBox(-5.4f, -20.9f, -2.4f, 3.5f, 2.6f, 5)
				.texOffs(74, 64).addBox(1.8f, -20.4f, 1.5f, 3.7f, 2.6f, 4)
				.texOffs(74, 64).addBox(-7.3f, -17.7f, 5.5f, 14.3f, 6.0f, 2.8f),
				PartPose.ZERO.withScale(0.5f));
		return LayerDefinition.create(mesh, 128, 128);
	}

    // Role variants are immutable. Avoid allocating several small sets for every visible citizen every frame.
    private static final EnumMap<Role, List<Set<String>>> LOOKS = new EnumMap<>(Role.class);
    static {
        for (var role : Role.values()) {
            LOOKS.put(role, java.util.stream.IntStream.range(0, role.variants())
                    .mapToObj(index -> parts(role, index)).toList());
        }
    }

    /** which extra parts each look shows */
	static Set<String> parts(Role role, int variant) {
		return switch (role) {
			case GENNARO -> Set.of("cap");
			case CIRO -> Set.of("curls", "hood");
			case ENZO -> Set.of("fringe", "curls_top");
			case TERESA -> Set.of("waves", "braid", "earrings");
			case LUCIA -> Set.of("side_part", "bob", "earrings", "bag");
			case MBRIANA -> Set.of("long_hair", "scarf", "hairband");
			case PARTENOPE -> Set.of("long_hair", "ponytail");
			case ANIMA -> Set.of("hood");
			case VENDOR -> Set.of("toque");
			case TAILOR, ARMORER -> Set.of("coppola");
			case MOTOR_DEALER -> Set.of("hood");
			case BUSKER -> Set.of("curls", "mandolin");
			case PORTER -> Set.of("headscarf", "earrings", "skirt");
			case ADA -> Set.of("long_hair", "hairband", "earrings");
			case MICHELE -> Set.of("coppola");
			case NICO -> Set.of("hood", "scarf");
			case SALVATORE -> Set.of("beret");
			case ROSA -> Set.of("bun", "earrings", "skirt");
			case ANTONIO -> Set.of("bandana", "scarf");
			case CARABINIERE -> Set.of("cc_cap");
			case CARMELA -> Set.of("long_hair", "hairband", "earrings");
			case GIUSY -> Set.of("waves", "long_hair", "earrings", "skirt");
			case SOFIA -> Set.of("side_part", "long_hair", "bag");
			case GIORGIA_MELONI -> Set.of("side_part", "bob", "long_hair");
			case PEPPE_FETISH -> Set.of();
			case FAMILY_MOTHER, CIVIC_WOMAN -> Set.of("bun", "earrings");
			case CIVIC_MAN -> Set.of("coppola");
			case FAMILY_FATHER -> Set.of("scarf");
			case FAMILY_CHILD -> Set.of("cap");
			case FAMILY_CHILD_TWO -> Set.of("ponytail");
			case NONNA -> Set.of("headscarf", "skirt", "bag");
			case PARCHEGGIATORE -> Set.of("cap");
			case TIFOSO -> Set.of("curls", "scarf");
			case SCUGNIZZO -> Set.of("cap", "fringe");
			case PRESEPAIO -> Set.of("coppola");
			case PIZZAIOLO -> Set.of("toque");
			case BUCATO -> Set.of("headscarf", "skirt");
			case TURISTA -> Set.of("cap", "bag");
			case PESCATORE -> Set.of("beret", "scarf");
			case CUSTODE_TUNNEL -> Set.of("hood", "scarf");
			case CARTOMANTE -> Set.of("long_hair", "hairband", "earrings", "skirt");
			case MERCATANTE -> Set.of("coppola");
			case MUSICISTA -> Set.of("side_part", "mandolin");
			case GUARDIANO_PRESEPE -> Set.of("coppola", "scarf");
			case CERTOSA_GUIDE -> Set.of("bun", "bag");
			case CERTOSA_RESTORER -> Set.of("coppola", "scarf");
			case SIGNORA_TELEFONATA -> Set.of("bun", "earrings");
			case MODELLO_190 -> Set.of();
			case EMPLOYMENT_CLERK -> Set.of("bun");
			case SHIFT_LEAD, FOOTBALL_COACH -> Set.of("cap");
			case SHIFT_WORKER, FOOTBALL_CLERK -> Set.of("side_part");
			case FOOTBALL_PLAYER -> switch (Math.floorMod(variant / 5 + 2 * (variant % 5), 5)) {
                case 1 -> Set.of("side_part");
                case 2 -> Set.of("fringe");
                case 3 -> Set.of("curls_top");
                case 4 -> Set.of("curls");
                default -> Set.of();
            };
			case PASSERBY -> switch (variant) {
				case 0 -> Set.of("coppola");                    // 'o nonno
				case 1 -> Set.of("bun", "skirt", "earrings");    // 'a signora
				case 2 -> Set.of("cap");                         // 'o guaglione
				case 3 -> Set.of("long_hair", "hairband", "skirt"); // 'a guagliona
				case 4 -> Set.of("curls");                       // 'o tifoso
				case 5, 11 -> Set.of("headscarf", "skirt");
				case 6, 14 -> Set.of("coppola");
				case 7, 17 -> Set.of("bun", "earrings");
				case 8, 12 -> Set.of("side_part");
				case 9 -> Set.of("bun");
				case 10 -> Set.of("fringe");
				case 13, 15 -> Set.of("long_hair");
				case 16, 22 -> Set.of("cap");
                case 18 -> Set.of("side_part");
                case 19 -> Set.of("long_hair", "earrings");
                case 20 -> Set.of("curls");
                case 21 -> Set.of("bun", "skirt");
                case 23 -> Set.of("long_hair", "hairband");
				default -> Set.of();
			};
		};
	}

	static boolean female(Role role, int variant) {
		return role.female() || (role == Role.PASSERBY && (variant & 1) == 1);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		boolean peppe = state.role == Role.PEPPE_FETISH;
		head.skipDraw = peppe;
		hat.visible = !peppe;
		peppePortrait.visible = peppe;
		browRight.visible=!peppe;browLeft.visible=!peppe;
		float expression=(50-state.mood)/180f;browRight.zRot=expression;browLeft.zRot=-expression;
		boolean blink=(state.ageInTicks+state.animationOffset)%120<4||state.sleeping;
		lidRight.visible=!peppe&&(blink||state.vitality<25);lidLeft.visible=lidRight.visible;
		lidRight.yScale=blink?1:.45f;lidLeft.yScale=lidRight.yScale;
        boolean streetLook = state.rosterLook >= 0 && dev.napuli.RosterAppearance.group(state.rosterLook) == 0;
        var looks = LOOKS.get(streetLook ? Role.PASSERBY : state.role);
        int outfit = streetLook ? dev.napuli.RosterAppearance.texture(state.rosterLook) : state.variant;
        Set<String> on = looks.get(Math.floorMod(outfit, looks.size()));
		curls.visible = on.contains("curls"); ponytail.visible = on.contains("ponytail"); cap.visible = on.contains("cap");
		scarf.visible = on.contains("scarf"); fringe.visible = on.contains("fringe"); bob.visible = on.contains("bob");
		braid.visible = on.contains("braid"); curlsTop.visible = on.contains("curls_top"); earrings.visible = on.contains("earrings");
		hood.visible = on.contains("hood"); bag.visible = on.contains("bag"); waves.visible = on.contains("waves");
		sidePart.visible = on.contains("side_part"); toque.visible = on.contains("toque"); coppola.visible = on.contains("coppola");
		mandolin.visible = on.contains("mandolin"); headscarf.visible = on.contains("headscarf"); longHair.visible = on.contains("long_hair");
		bun.visible = on.contains("bun"); hairband.visible = on.contains("hairband"); skirt.visible = on.contains("skirt");
		ccCap.visible = on.contains("cc_cap"); beret.visible = on.contains("beret"); bandana.visible = on.contains("bandana");
		// girls: slimmer arms (scaled around the shoulder, they stay attached to the body)
		float arm = female(state.role, state.variant) ? 0.75f : 1f;
		rightArm.xScale = arm; leftArm.xScale = arm; rightArm.zScale = arm == 1f ? 1f : 0.9f; leftArm.zScale = rightArm.zScale;
		spectacles.visible=false;
        nose.visible=ears.visible=state.rosterLook>=0;
        apron.visible=state.rosterLook>=1000 && state.rosterLook<2000;
        beltPouch.visible=state.rosterLook>=0 && dev.napuli.RosterAppearance.group(state.rosterLook)==2;
        if(state.rosterLook>=0){
            int shape=shape(state.rosterLook);
            int face=dev.napuli.RosterAppearance.faceShape(state.rosterLook);
            if(face>0){
                spectacles.visible=(face%4)==1;
                if(dev.napuli.RosterAppearance.group(state.rosterLook)!=2){
                    scarf.visible |= face%7==3;
                    bag.visible |= face%5==2;
                    hood.visible |= face%7==4;
                }
                nose.xScale=.68f+.16f*(face%5);
                nose.yScale=.76f+.15f*((face/5)%5);
                ears.xScale=.96f+.042f*(face/25);
            }
            nose.zScale=.65f+.2f*(shape%6);
            ears.yScale=.9f+.08f*((shape/6)%3);
            head.xScale=.86f+.055f*((shape/63)%6);
            head.yScale=.9f+.03f*(shape/378);
            body.zScale=.83f+.065f*((shape/9)%7);
        }
        if (state.gesture == dev.napuli.CityGestures.Gesture.DASH || state.gesture == dev.napuli.CityGestures.Gesture.SHOUT)
            spectacles.visible = true;
        joints.animate(this, state, browRight, browLeft, lidRight, lidLeft, ponytail, braid, bag);
        if (!state.sleeping && state.policeProp) rightArm.xRot=-1.05f+.06f*(float)Math.sin(state.ageInTicks*.18);
        if (!state.sleeping && state.policeShield) {
            leftArm.xRot=-.9f;
            leftArm.yRot=.32f;
        }
        SlopeFeet.settle(this, state);
	}

    @Override
    public void translateToHand(HumanoidRenderState state, HumanoidArm arm, PoseStack stack) {
        super.translateToHand(state, arm, stack);
        // Vanilla holds items in shoulder space. Rotate the grip around the same elbow as the sleeve.
        var elbow = arm == HumanoidArm.RIGHT ? joints.rightElbow : joints.leftElbow;
        if (elbow.visible) {
            elbow.translateAndRotate(stack);
            stack.translate(0, -elbow.y / 16f, 0);
        }
    }

	// Coprime stride distributes neighbouring census entries across different silhouettes.
    static int shape(int look){return (dev.napuli.RosterAppearance.texture(look)*719+dev.napuli.RosterAppearance.faceShape(look)*457)%3000;}
    static final class State extends HumanoidRenderState {
        final ResidentMotion.Frame motion = new ResidentMotion.Frame();
        int rosterLook=-1;
		NpcSpeechBubbles.Bubble speech;
		Role role = Role.GENNARO;
		int variant, footballActor;
		dev.napuli.CityGestures.Gesture gesture=dev.napuli.CityGestures.Gesture.NONE;
		int mood=70,vitality=80,animationOffset;
		boolean sleeping;
        boolean policeProp,policeShield;
		boolean alternateCivic;
		dev.napuli.NapoliHouseholds.Activity activity = dev.napuli.NapoliHouseholds.Activity.REST;
	}

	@SuppressWarnings("unused") private static NapoliResident unused;
}
