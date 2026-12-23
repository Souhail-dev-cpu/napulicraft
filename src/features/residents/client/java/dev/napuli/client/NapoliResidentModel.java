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
	private final ModelPart toque, coppola, mandolin, headscarf, longHair, bun, hairband, skirt, ccCap, beret, bandana, gown, veil;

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
		hairband = head.getChild("hairband"); skirt = body.getChild("skirt"); gown = body.getChild("gown"); veil = head.getChild("veil"); ccCap = head.getChild("cc_cap");
		beret = head.getChild("beret"); bandana = head.getChild("bandana");
	}

    private static void addStaff(net.minecraft.client.model.geom.builders.PartDefinition head,
                                 net.minecraft.client.model.geom.builders.PartDefinition torso) {
        head.addOrReplaceChild("cook_hair",CubeListBuilder.create().texOffs(0,34)
            .addBox(-4.18f,-8.32f,-4.23f,8.36f,2.1f,8.48f)
            .addBox(-4.1f,-6.32f,3,8.2f,4.7f,1.3f),PartPose.ZERO);
        head.addOrReplaceChild("kebab_cap",CubeListBuilder.create().texOffs(0,78)
            .addBox(-4.55f,-9.4f,-4.51f,9.1f,2.8f,9.02f)
            .addBox(-4.41f,-6.91f,-6.8f,8.82f,.55f,3.1f)
            .texOffs(0,96).addBox(-1,-9,-4.65f,2,1.9f,.3f)
            .texOffs(0,34).addBox(-3,-.74f,-4.12f,6,1.28f,2),PartPose.ZERO);
        head.addOrReplaceChild("baker_band",CubeListBuilder.create().texOffs(0,96)
            .addBox(-4.42f,-9.25f,-4.39f,8.84f,2.65f,8.78f)
            .texOffs(0,78).addBox(-4.5f,-7.55f,-4.46f,9,.72f,8.92f),PartPose.ZERO);
        head.addOrReplaceChild("chef_hat",CubeListBuilder.create().texOffs(0,96)
            .addBox(-4.42f,-10.65f,-4.38f,8.84f,4,8.76f)
            .addBox(-4.95f,-12.11f,-4.88f,9.9f,2.5f,9.76f),PartPose.ZERO);
        head.addOrReplaceChild("fry_band",CubeListBuilder.create().texOffs(0,78)
            .addBox(-4.42f,-7.8f,-4.44f,8.84f,1.78f,8.88f)
            .addBox(1,-7.3f,4.33f,2,4.6f,1.2f),PartPose.ZERO);
        torso.addOrReplaceChild("bow_tie",CubeListBuilder.create().texOffs(0,78)
            .addBox(-2,1,-2.62f,4,1.5f,.66f)
            .texOffs(0,61).addBox(-.5f,.92f,-2.78f,1,1.66f,.42f),PartPose.ZERO);
        torso.addOrReplaceChild("work_apron",CubeListBuilder.create().texOffs(0,61)
            .addBox(-4.1f,6,-2.36f,8.2f,6,.45f)
            .texOffs(0,78).addBox(-4.2f,6,-2.47f,8.4f,.84f,.34f)
            .addBox(-1.85f,8,-2.55f,3.7f,2.5f,.35f)
            .texOffs(0,96).addBox(2.51f,6.45f,-2.62f,1.37f,5.75f,.36f),PartPose.ZERO);
        head.addOrReplaceChild("lina",CubeListBuilder.create().texOffs(0,34)
            .addBox(-4.34f,-8.65f,-4.32f,8.68f,2.4f,8.64f)
            .addBox(-4.35f,-6.3f,2.8f,8.7f,8,1.56f)
            .addBox(-4.6f,-6.35f,-4.21f,1.45f,8,7.3f)
            .addBox(3.18f,-6.35f,-4.22f,1.42f,8,7.3f)
            .addBox(-4,-6.5f,-4.4f,3.8f,1,.6f)
            .texOffs(42,34).addBox(-4.45f,-2,-4.4f,.64f,1,.6f)
            .addBox(3.8f,-2,-4.4f,.64f,1,.6f),PartPose.ZERO);
        head.addOrReplaceChild("gino",CubeListBuilder.create().texOffs(0,34)
            .addBox(-4.2f,-8.44f,-4.12f,8.4f,1.85f,8.4f)
            .addBox(-3.9f,-8.86f,-4.36f,5.64f,2.64f,3.5f)
            .addBox(-4.19f,-6.6f,2.9f,8.38f,4.7f,1.25f)
            .addBox(-4.22f,-6.6f,-3.5f,.52f,3.62f,6.6f)
            .addBox(3.7f,-6.6f,-3.5f,.52f,3.62f,6.6f)
            .addBox(-1.61f,-2.62f,-4.22f,3.22f,.55f,.42f),PartPose.ZERO);
        torso.addOrReplaceChild("press",CubeListBuilder.create().texOffs(0,78)
            .addBox(.9f,3.7f,-2.43f,2.8f,3,.44f)
            .texOffs(0,61).addBox(1.13f,3.3f,-2.51f,2.34f,.6f,.46f)
            .addBox(1.14f,5.65f,-2.51f,2.3f,.33f,.2f),PartPose.ZERO);
        head.addOrReplaceChild("helmet",CubeListBuilder.create().texOffs(0,34)
            .addBox(-4.67f,-9.22f,-4.53f,9.34f,3.4f,9.24f)
            .addBox(-5,-6.4f,-5.36f,10,.64f,10.6f)
            .addBox(-1.04f,-9.76f,-4,2.08f,.57f,8)
            .texOffs(0,61).addBox(-4.57f,-5.86f,3.61f,9.14f,6.7f,1.1f)
            .addBox(-4.94f,-5.94f,-.5f,1,4,3.77f)
            .addBox(3.94f,-5.94f,-.5f,1,4,3.77f)
            .addBox(-3.88f,-8.31f,-4.78f,7.76f,1.62f,.34f)
            .texOffs(0,78).addBox(-1.47f,-8.13f,-4.95f,2.94f,1.2f,.32f),PartPose.ZERO);
        torso.addOrReplaceChild("air_pack",CubeListBuilder.create().texOffs(0,61)
            .addBox(-3,1,2,6,9,1.1f)
            .addBox(-4.14f,8,-2.31f,8.28f,1.2f,4.62f)
            .texOffs(0,78).addBox(-1.85f,.88f,3,3.7f,9,3.4f)
            .texOffs(0,61).addBox(-1.95f,3,2.93f,3.9f,1,3.6f)
            .addBox(-1.95f,7,2.93f,3.9f,1,3.6f),PartPose.ZERO);
        torso.addOrReplaceChild("nozzle",CubeListBuilder.create().texOffs(0,61)
            .addBox(-2,4.3f,-15,2,2,12)
            .addBox(-1.7f,6,-10,1.4f,2,1.8f)
            .texOffs(0,78).addBox(-2.28f,4,-15.4f,2.56f,2.6f,1.5f)
            .texOffs(42,34).addBox(-2.22f,4.1f,-13,2.44f,2.4f,2),PartPose.ZERO);
    }

	static LayerDefinition layer() {
		var mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
		ResidentMotion.addJoints(mesh.getRoot());
		var head = mesh.getRoot().getChild("head");
		var torso = mesh.getRoot().getChild("body");
        addStaff(head,torso);
		var glasses=CubeListBuilder.create().texOffs(0,20);
        for(float left:new float[]{-3.65f,.45f}){
            glasses.addBox(left,-5.1f,-4.28f,3.2f,.35f,.35f).addBox(left,-3.5f,-4.28f,3.2f,.32f,.35f)
                    .addBox(left,-5,-4.28f,.32f,1.7f,.35f).addBox(left+2.9f,-5,-4.28f,.32f,1.7f,.35f);
        }
        glasses.addBox(-.6f,-4.8f,-4.28f,1.2f,.35f,.35f);
        head.addOrReplaceChild("spectacles",glasses,PartPose.ZERO);
        head.addOrReplaceChild("roster_nose", CubeListBuilder.create().texOffs(90,98) // sheet scaled by 8: a crumb of plain skin, clear of eyes and mouth
                .addBox(-.65f,-.5f,-1,1.3f,1.4f,1.25f,CubeDeformation.NONE,8,8),PartPose.offset(0,-3.3f,-3.95f));
        head.addOrReplaceChild("roster_ears",CubeListBuilder.create().texOffs(26,99)
                .addBox(-4.6f,-4.7f,-.65f,.7f,1.9f,1.3f,CubeDeformation.NONE,8,8).addBox(3.9f,-4.7f,-.65f,.7f,1.9f,1.3f,CubeDeformation.NONE,8,8),PartPose.ZERO);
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
				.texOffs(0, 47).addBox(-4.2f, -6.0f, 3, 8.4f, 3.5f, 1.5f)
				.texOffs(0, 34).addBox(-3.4f, -9.7f, -3.2f, 3, 1.2f, 3).addBox(.6f, -9.5f, -3.6f, 3, 1.2f, 3).addBox(-1.6f, -9.8f, .2f, 3.4f, 1.2f, 3)
				.addBox(-4.7f, -6.3f, -1.4f, 1, 3, 4.6f).addBox(3.7f, -6.3f, -1.4f, 1, 3, 4.6f), PartPose.ZERO);
		head.addOrReplaceChild("ponytail", CubeListBuilder.create().texOffs(0, 55).addBox(-1.5f, -6.5f, 4.4f, 3, 7, 2).addBox(-1, -7.1f, 3.7f, 2, 2, 1.4f), PartPose.ZERO);
		head.addOrReplaceChild("cap", CubeListBuilder.create().texOffs(0, 34).addBox(-4.3f, -8.7f, -4.2f, 8.6f, 3, 8.4f)
				.texOffs(0, 47).addBox(-3.7f, -6.1f, -6.7f, 7.4f, 1, 3)
				.texOffs(0, 34).addBox(-.5f, -9.1f, -.5f, 1, .6f, 1), PartPose.ZERO);
		torso.addOrReplaceChild("scarf", CubeListBuilder.create().texOffs(35, 34).addBox(-4.1f, 0.3f, -2.15f, 8.2f, 2, 4.3f)
				.texOffs(35, 43).addBox(-1, 2, -2.4f, 2, 6, 1), PartPose.ZERO);
		head.addOrReplaceChild("fringe", CubeListBuilder.create().texOffs(64, 0).addBox(-4.1f, -8.3f, -4.6f, 5, 2, 1)
				.texOffs(76, 0).addBox(-4.1f, -7.3f, -4.6f, 2, 2, 1), PartPose.ZERO);
		head.addOrReplaceChild("bob", CubeListBuilder.create().texOffs(64, 5).addBox(-4.6f, -7, -3.9f, 1, 6, 8)
				.texOffs(64, 5).addBox(3.6f, -7, -3.9f, 1, 6, 8).texOffs(84, 5).addBox(-4.4f, -7, 3.8f, 8.8f, 7, 1), PartPose.ZERO);
		head.addOrReplaceChild("braid", CubeListBuilder.create().texOffs(64, 23).addBox(2.7f, -5, 3.4f, 2, 5, 2)
				.texOffs(72, 23).addBox(3, -0.5f, 3.7f, 1.6f, 5, 1.6f), PartPose.ZERO);
		head.addOrReplaceChild("curls_top", CubeListBuilder.create().texOffs(64, 34).addBox(-4.3f, -9.2f, -4.4f, 3, 2, 4)
				.addBox(-1.5f, -9.7f, -4.6f, 3, 2, 4).addBox(1.3f, -9.3f, -4.3f, 3, 2, 4)
				.addBox(-4.2f, -9.4f, -.5f, 3, 2, 4).addBox(-1.4f, -9.6f, -.7f, 3, 2, 4).addBox(1.3f, -9.1f, -.4f, 3, 2, 4)
				.addBox(-4.1f, -7.6f, 1.4f, 3, 2, 3).addBox(-1.4f, -7.8f, 1.5f, 3, 2, 3).addBox(1.2f, -7.5f, 1.4f, 3, 2, 3), PartPose.ZERO); // no box larger than its painted patch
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
				.texOffs(0, 78).addBox(-4, -8.9f, -4, 8, 1, 8, new CubeDeformation(.25f)).addBox(-4, -14.7f, -4, 8, 1, 8, new CubeDeformation(.25f)), PartPose.ZERO);               // pizzaiolo hat
		head.addOrReplaceChild("coppola", CubeListBuilder.create().texOffs(36, 64).addBox(-4.4f, -8.9f, -4.4f, 8.8f, 2, 8.8f)
				.texOffs(36, 76).addBox(-4.0f, -7.3f, -6.8f, 8, 1, 2.4f), PartPose.ZERO);                  // flat cap
		torso.addOrReplaceChild("mandolin", CubeListBuilder.create().texOffs(74, 64).addBox(-2.5f, 1, 2.2f, 5, 7, 1.5f)
				.texOffs(74, 74).addBox(-0.5f, -4.5f, 2.4f, 1, 5.5f, 1), PartPose.rotation(0, 0, 0.35f)); // on the back
		head.addOrReplaceChild("headscarf", CubeListBuilder.create().texOffs(90, 64).addBox(-4.5f, -8.7f, -4.5f, 9, 2.6f, 9)
				.addBox(-4.6f, -6.2f, -1.6f, .9f, 5.6f, 6).addBox(3.7f, -6.2f, -1.6f, .9f, 5.6f, 6).addBox(-4.2f, -6.2f, 3.6f, 8.4f, 5.8f, 1).addBox(-1.4f, -.8f, 3.4f, 2.8f, 2.4f, 1), PartPose.ZERO);
		head.addOrReplaceChild("long_hair", CubeListBuilder.create().texOffs(0, 90).addBox(-4.3f, -8.4f, 3.2f, 8.6f, 10, 1.6f)
				.addBox(-4.6f, -8, -.6f, .9f, 8.6f, 4).addBox(3.7f, -8, -.6f, .9f, 8.6f, 4), PartPose.ZERO);
		head.addOrReplaceChild("bun", CubeListBuilder.create().texOffs(22, 90).addBox(-1.5f, -9.8f, 2, 3, 3, 3), PartPose.ZERO);
		head.addOrReplaceChild("hairband", CubeListBuilder.create().texOffs(36, 90).addBox(-4.4f, -8.3f, -4.4f, 8.8f, 1, 8.8f), PartPose.ZERO);
		torso.addOrReplaceChild("skirt", CubeListBuilder.create().texOffs(74, 90).addBox(-4.2f, 8.7f, -2.3f, 8.4f, 2, 4.6f).addBox(-4.5f, 10.5f, -2.6f, 9, 4, 5.2f), PartPose.ZERO);
		// the bride: two tiers of skirt down to the shoes, a comb of flowers and the veil on her back (they use the room of hats she never wears)
		torso.addOrReplaceChild("gown", CubeListBuilder.create().texOffs(40, 104).addBox(-5, 9.6f, -3, 10, 5, 6).texOffs(0, 104).addBox(-5.5f, 14.4f, -3.5f, 11, 9, 7), PartPose.ZERO);
		head.addOrReplaceChild("veil", CubeListBuilder.create().texOffs(36, 90).addBox(-5, -9.1f, -2.4f, 10, 1, 7).texOffs(80, 104).addBox(-5, -8.9f, 4.7f, 10, 18, .4f), PartPose.ZERO);
		head.addOrReplaceChild("cc_cap", CubeListBuilder.create().texOffs(0, 104).addBox(-4.5f, -10.6f, -4.5f, 9, 3.2f, 9)
				.texOffs(0, 117).addBox(-3.5f, -7.4f, -6.3f, 7, 0.8f, 2)
				.texOffs(84, 24).addBox(-.5f, -9.7f, -4.9f, 1, 1, 1), PartPose.ZERO);                  // carabiniere cap + visor
		head.addOrReplaceChild("beret", CubeListBuilder.create().texOffs(40, 104).addBox(-4.6f, -9.3f, -4.6f, 9.2f, 1.6f, 9.2f).addBox(-.3f, -9.9f, -.3f, .6f, .8f, .6f), PartPose.rotation(0, 0, -0.12f));
		head.addOrReplaceChild("bandana", CubeListBuilder.create().texOffs(80, 104).addBox(-4.4f, -8.7f, -4.4f, 8.8f, 2, 8.8f)
				.addBox(-1, -7.6f, 4.2f, 2, 1.4f, 1).addBox(-1.3f, -6.4f, 4.3f, 1, 3, .5f).addBox(.3f, -6.4f, 4.3f, 1, 2.4f, .5f), PartPose.ZERO);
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
        Set<String> on = state.staff!=NapoliResident.Staff.NONE?Set.of():looks.get(Math.floorMod(outfit, looks.size()));
		curls.visible = on.contains("curls"); ponytail.visible = on.contains("ponytail"); cap.visible = on.contains("cap");
		scarf.visible = on.contains("scarf"); fringe.visible = on.contains("fringe"); bob.visible = on.contains("bob");
		braid.visible = on.contains("braid"); curlsTop.visible = on.contains("curls_top"); earrings.visible = on.contains("earrings");
		hood.visible = on.contains("hood"); bag.visible = on.contains("bag"); waves.visible = on.contains("waves");
		sidePart.visible = on.contains("side_part"); toque.visible = on.contains("toque"); coppola.visible = on.contains("coppola");
		mandolin.visible = on.contains("mandolin"); headscarf.visible = on.contains("headscarf"); longHair.visible = on.contains("long_hair");
		bun.visible = on.contains("bun"); hairband.visible = on.contains("hairband"); skirt.visible = on.contains("skirt");
		ccCap.visible = on.contains("cc_cap"); beret.visible = on.contains("beret"); bandana.visible = on.contains("bandana");
		gown.visible = veil.visible = state.bride; if (state.bride) hairband.visible = skirt.visible = bag.visible = false;
		// girls: slimmer arms (scaled around the shoulder, they stay attached to the body)
		float arm = female(state.role, state.variant) ? 0.75f : 1f;
		rightArm.xScale = arm; leftArm.xScale = arm; rightArm.zScale = arm == 1f ? 1f : 0.9f; leftArm.zScale = rightArm.zScale;
		spectacles.visible=false;
        nose.visible=!peppe;
        nose.xScale=nose.yScale=1; nose.zScale=.8f; ears.xScale=ears.yScale=1;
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
        if (state.sip>0) {
            float t=state.sip;
            rightArm.xRot+=(-.86f-rightArm.xRot)*t;
            rightArm.yRot+=(-.58f-rightArm.yRot)*t;
            joints.rightElbow.xRot+=(-1.10f-joints.rightElbow.xRot)*t;
            head.xRot+=.12f*t;
        }
        boolean lina=state.staff==NapoliResident.Staff.LINA, gino=state.staff==NapoliResident.Staff.GINO;
        boolean fire=state.staff==NapoliResident.Staff.FIRE_CHIEF || state.staff==NapoliResident.Staff.FIREFIGHTER;
        boolean kitchen=switch(state.staff){
            case KEBAB, BARISTA, CUOCO, PIZZAIOLO, FRIGGITORE -> true;
            default -> false;
        };
        head.getChild("cook_hair").visible=kitchen;
        head.getChild("kebab_cap").visible=state.staff==NapoliResident.Staff.KEBAB;
        head.getChild("chef_hat").visible=state.staff==NapoliResident.Staff.CUOCO;
        head.getChild("baker_band").visible=state.staff==NapoliResident.Staff.PIZZAIOLO;
        head.getChild("fry_band").visible=state.staff==NapoliResident.Staff.FRIGGITORE;
        body.getChild("bow_tie").visible=state.staff==NapoliResident.Staff.BARISTA;
        body.getChild("work_apron").visible=kitchen;
        head.getChild("lina").visible=lina;
        head.getChild("gino").visible=gino;
        head.getChild("helmet").visible=fire;
        body.getChild("press").visible=lina||gino;
        body.getChild("air_pack").visible=body.getChild("nozzle").visible=fire;
        if(state.staff!=NapoliResident.Staff.NONE){
            spectacles.visible=gino;
            rightArm.xScale=leftArm.xScale=lina?.83f:1;
        }
        if(fire){
            browRight.visible=browLeft.visible=false; // their patch has the colour of the helmet
            rightArm.xRot=leftArm.xRot=-1.24f;
            rightArm.yRot=-.35f;
            leftArm.yRot=.53f;
            joints.rightElbow.xRot=joints.leftElbow.xRot=-.23f;
        }
        ears.visible=!peppe && !lina && !fire && !curls.visible && !bob.visible && !longHair.visible && !headscarf.visible;
        if (state.bride && !state.isPassenger && !state.sleeping) { rightLeg.xRot *= .3f; leftLeg.xRot *= .3f; joints.rightKnee.xRot = joints.leftKnee.xRot = 0; } // small steps: the gown is long
        PhysiqueClient.shape(this, state.footballActor);
        if (ReclineClient.pose(this, state.footballActor)) joints.rest(state.footballActor % 3 == 0);
        SlopeFeet.settle(this, state);
        state.worn = SportActionClient.wear(this, joints.rightElbow.visible);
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
        boolean diningChair, bride;
        int vest;
        float sip;
        final ResidentMotion.Frame motion = new ResidentMotion.Frame();
        /** the pose just drawn, for the clothes that are a model of their own (shirts, helmets) */
        SportActionClient.Worn worn;
        NapoliResident.Staff staff=NapoliResident.Staff.NONE;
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
