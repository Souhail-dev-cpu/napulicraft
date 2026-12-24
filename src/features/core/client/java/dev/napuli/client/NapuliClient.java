package dev.napuli.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.Munaciello;
import dev.napuli.MunacielloGigante;
import dev.napuli.Napuli;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import dev.napuli.Motorino;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

public class NapuliClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		registerRenderer(Napuli.MUNACIELLO, MunacielloRenderer::new);
		registerRenderer(Napuli.GIGANTE, GiganteRenderer::new);
		MeshItem.register();
		ServerPulse.register();
		registerRenderer(Napuli.MOTORINO, MotorinoRenderer::new);
		registerRenderer(Napuli.GAME_TABLE, GameTableRenderer::new);
		GameScreen.register();
		ModelLayerRegistry.registerModelLayer(CityVehicleRenderer.LAYER,CityVehicleRenderer::layer);
		registerRenderer(Napuli.CITY_VEHICLE, CityVehicleRenderer::new);
		registerRenderer(Napuli.CIABATTA, ThrownItemRenderer::new);
		ModelLayerRegistry.registerModelLayer(NapoliResidentModel.LAYER, NapoliResidentModel::layer);
		registerRenderer(Napuli.RESIDENT, ResidentRenderer::new);
		RadioClient.register();
        VehicleDrivingClient.register();
        EscortWalking.register();
        WeaponClient.register();
		HudClient.register();
		CompanionScreen.register();
		PickpocketScreen.register();
        CafeScreen.register();
        dev.napuli.SurfaceModel.register();
		VicoliInventoryScreen.register();
		VicoliPerceptionClient.register();
		PickpocketClientTest.register();
		PhoneClient.register();
		PhoneClientTest.register();
		CompanionClientTest.register();
		NapoliRadar.register();
		NapoliNoticeToast.register();
		NpcSpeechBubbles.register();
		SpeechBubbleTest.register();
        dev.napuli.RealMultiplayerClient.register();
        dev.napuli.WorkCareerClientTest.register();
		FootballScreen.register();
		FootballMenuScreen.register();
		FootballStatsScreen.register();
		FootballCardsScreen.register();
		FootballCalendarScreen.register();
		FootballTrainingScreen.register();
		FootballControlsClient.register();
		SportActionClient.register();
		BasketControlsClient.register();
		DuelClient.register();
		NetClient.register();
		HoopsClient.register();
		PhysiqueClient.register();
		FesteClient.register();
		AspettoClient.register();
		PatenteClient.register();
		BradisismoClient.register();
		MatrimonioClient.register();
		registerRenderer(Napuli.BICI, MezzoRenderer::new);
		registerRenderer(Napuli.CANE, CaneRenderer::new);
		net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry.registerModelLayer(CaneRenderer.LAYER, CaneRenderer.Shape::layer);
		registerRenderer(Napuli.GATTO, ctx -> (net.minecraft.client.renderer.entity.EntityRenderer) new net.minecraft.client.renderer.entity.CatRenderer(ctx));
		registerRenderer(Napuli.PEDALO, MezzoRenderer::new);
		registerRenderer(Napuli.GOZZO, MezzoRenderer::new);
		EmploymentScreen.register();
		TelevisionScreen.register();
		dev.napuli.LivingCityTest.register();
        dev.napuli.HomeFurnitureClientTest.register();
        if (Boolean.getBoolean("napuli.npclifetest")) ResidentMotionTest.run();
        dev.napuli.NpcLifeClientTest.register();
        dev.napuli.NightlifeClientTest.register();
        dev.napuli.MobilityClientTest.register();
        dev.napuli.ResidentSafetyClientTest.register();
        dev.napuli.RosterLooksClientTest.register();
        dev.napuli.StreetCrowdClientTest.register();
        dev.napuli.PoliceVehicleClientTest.register();
        dev.napuli.VehicleTheftClientTest.register();
        dev.napuli.VehicleInteriorClientTest.register();
        dev.napuli.VehicleDrivingClientTest.register();
        dev.napuli.CityExpansionClientTest.register();
		dev.napuli.StreetNameRenderer.register();
		dev.napuli.RealModels.register();
		dev.napuli.RealNaplesClientTest.register();
		AutoTest.register();
		CityTest.register();
		PoliceTest.register();
		dev.napuli.PrisonWalkClientTest.register();
		MapTest.register();
		ViaggiClient.register();
		RadioTest.register();
		CentroTest.register();
		SpawnTest.register();
		dev.napuli.TaxVisitTest.register();
		dev.napuli.PeppeTest.register();
		dev.napuli.MotorinoTest.register();
		KitchenScreens.register();
		dev.napuli.KitchenTest.register();
		dev.napuli.PoliceAITest.register();
	}

	private static <T extends Entity> void registerRenderer(EntityType<T> type, EntityRendererProvider<T> renderer) {
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(type), renderer);
	}

	/** Small hooded monk, holds what he stole in his hand (so you see your diamond pick running away). */
	static class MunacielloRenderer extends HumanoidMobRenderer<Munaciello, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
		static final Identifier TEX = Napuli.id("textures/entity/munaciello.png");

		MunacielloRenderer(EntityRendererProvider.Context ctx) {
			super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE)), 0.35f);
		}

		@Override public Identifier getTextureLocation(HumanoidRenderState s) { return TEX; }
		@Override public HumanoidRenderState createRenderState() { return new HumanoidRenderState(); }
		@Override protected void scale(HumanoidRenderState s, PoseStack pose) { pose.scale(0.72f, 0.72f, 0.72f); }
	}

	/** The giant (size comes from its SCALE attribute) with glowing red eyes and grin. */
	static class GiganteRenderer extends HumanoidMobRenderer<MunacielloGigante, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
		static final Identifier TEX = Napuli.id("textures/entity/munaciello_gigante.png");
		static final RenderType EYES = RenderTypes.eyes(Napuli.id("textures/entity/munaciello_gigante_eyes.png"));

		GiganteRenderer(EntityRendererProvider.Context ctx) {
			super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE)), 0.5f);
			this.addLayer(new EyesLayer<>(this) {
				@Override public RenderType renderType() { return EYES; }
			});
		}

		@Override public Identifier getTextureLocation(HumanoidRenderState s) { return TEX; }
		@Override public HumanoidRenderState createRenderState() { return new HumanoidRenderState(); }
	}

	static class ResidentRenderer extends HumanoidMobRenderer<dev.napuli.NapoliResident, NapoliResidentModel.State, NapoliResidentModel> {
		private final ResidentMotion motion = new ResidentMotion();
		private static final Identifier[][] ROLE_TEXTURES = new Identifier[dev.napuli.NapoliResident.Role.values().length][];
		private static final Identifier[] ROSTER_TEXTURES = new Identifier[3000];
		private static final Identifier[] CIVIC_WOMEN_ALTERNATE = new Identifier[10];
		private static final Identifier[] CIVIC_MEN_ALTERNATE = new Identifier[10];
		ResidentRenderer(EntityRendererProvider.Context ctx) {
			super(ctx, new NapoliResidentModel(ctx.bakeLayer(NapoliResidentModel.LAYER)), 0.45f);
			this.addLayer(new net.minecraft.client.renderer.entity.layers.ItemInHandLayer<>(this));
			// so the casco (and any helmet) shows on the boys of the scooter
			this.addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this, net.minecraft.client.renderer.entity.ArmorModelSet.bake(ModelLayers.ZOMBIE_ARMOR, ctx.getModelSet(),
					(net.minecraft.client.model.geom.ModelPart p) -> new HumanoidModel<NapoliResidentModel.State>(p)), ctx.getEquipmentRenderer()));
		}

		/** passers-by and carabinieri have several looks: texture "passerby_3", "carabiniere_1"... */
		static Identifier texture(dev.napuli.NapoliResident.Role role, int variant) {
			int index = role == dev.napuli.NapoliResident.Role.CIVIC_WOMAN || role == dev.napuli.NapoliResident.Role.CIVIC_MAN
					? (variant == 10 ? 10 : Math.floorMod(variant, 10)) : Math.floorMod(variant, role.variants());
			var textures = ROLE_TEXTURES[role.ordinal()];
			if (textures == null) ROLE_TEXTURES[role.ordinal()] = textures = new Identifier[role.variants()];
			var id = textures[index];
			if (id != null) return id;
			String name = switch (role) {
				case FAMILY_MOTHER -> "carmela";
				case CIVIC_WOMAN -> index == 10 ? "influencer" : "civic_woman_" + index;
				case CIVIC_MAN -> index == 10 ? "influencer" : "civic_man_" + index;
				case FAMILY_FATHER -> "tifoso";
				case FAMILY_CHILD -> "scugnizzo";
				case FAMILY_CHILD_TWO -> "passerby_3";
				default -> role.variants() > 1 ? role.id() + "_" + index : role.id();
			};
			return textures[index] = Napuli.id("textures/entity/" + name + ".png");
		}

		private static final Identifier[] STAFF_TEXTURES={null,Napuli.id("textures/entity/lina.png"),
            Napuli.id("textures/entity/gino.png"),Napuli.id("textures/entity/vvf_capo.png"),Napuli.id("textures/entity/vvf_squadra.png"),
            Napuli.id("textures/entity/kebabbaro.png"),Napuli.id("textures/entity/barista.png"),
            Napuli.id("textures/entity/pizzaiolo_locale.png"),Napuli.id("textures/entity/cuoco.png"),Napuli.id("textures/entity/friggitore.png")};
        @Override public Identifier getTextureLocation(NapoliResidentModel.State state) {
            if(state.vest>0) return Napuli.id("textures/entity/rifiuti/netturbino_"+(state.vest-1)+".png");
            if(state.bride) return Napuli.id("textures/entity/nozze/sposa_"+state.role.id()+".png");
            if(state.staff!=dev.napuli.NapoliResident.Staff.NONE) return STAFF_TEXTURES[state.staff.ordinal()];
			if (state.rosterLook>=0) {
				int index = dev.napuli.RosterAppearance.texture(state.rosterLook);
				var id = ROSTER_TEXTURES[index];
				if (id == null) ROSTER_TEXTURES[index] = id = Napuli.id("textures/entity/roster/" + index + ".png");
				return id;
			}
			if (state.alternateCivic && state.variant != 10) {
				int index = Math.floorMod(state.variant, 10);
				boolean woman = state.role == dev.napuli.NapoliResident.Role.CIVIC_WOMAN;
				var textures = woman ? CIVIC_WOMEN_ALTERNATE : CIVIC_MEN_ALTERNATE;
				var id = textures[index];
				if (id == null) textures[index] = id = Napuli.id("textures/entity/"
						+ (woman ? "civic_woman_alt_" : "civic_man_alt_") + index + ".png");
				return id;
			}
			return texture(state.role, state.variant);
		}
		@Override public NapoliResidentModel.State createRenderState() { return new NapoliResidentModel.State(); }
		@Override public void submit(NapoliResidentModel.State state, PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector,
				net.minecraft.client.renderer.state.level.CameraRenderState camera) {
			pose.pushPose();
            if (state.diningChair) pose.translate(0,-.58,0);
            super.submit(state,pose,collector,camera);
            pose.popPose();
            NpcSpeechBubbles.submit(state.speech,getFont(),state,pose,collector,camera);
		}
		@Override protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(dev.napuli.NapoliResident npc,float partialTick) {
			var bounds=super.getBoundingBoxForCulling(npc,partialTick);
			return NpcSpeechBubbles.hasBubble(npc.getUUID())?bounds.inflate(2,2,2):bounds;
		}
		@Override
		protected void scale(NapoliResidentModel.State s, PoseStack pose) {
			if(s.rosterLook>=0){
                int shape=NapoliResidentModel.shape(s.rosterLook);
                float height=.90f+.025f*(shape%9);
                float width=.89f+.035f*((shape/9)%7);
                pose.scale(width,height,width);
            }
            if (s.role == dev.napuli.NapoliResident.Role.SCUGNIZZO || s.role == dev.napuli.NapoliResident.Role.FAMILY_CHILD
					|| s.role == dev.napuli.NapoliResident.Role.FAMILY_CHILD_TWO) pose.scale(0.74f, 0.74f, 0.74f); // 'o scugnizzo is a kid
		}
		@Override
		protected int getBlockLightLevel(dev.napuli.NapoliResident npc, net.minecraft.core.BlockPos pos) {
			return npc.role().spirit() ? 13 : super.getBlockLightLevel(npc, pos);
		}

		@Override
		public void extractRenderState(dev.napuli.NapoliResident npc, NapoliResidentModel.State state, float partialTick) {
			super.extractRenderState(npc, state, partialTick);
			state.diningChair=npc.getVehicle() instanceof net.minecraft.world.entity.decoration.ArmorStand seat
                    && seat.isMarker() && npc.level().dimension().identifier().equals(Napuli.id("negozi"));
            state.sip=npc.isUsingItem() && npc.getUseItem().is(Napuli.CAFE)
                    ? Math.min(1f,Math.min(npc.getTicksUsingItem()+partialTick,npc.getUseItemRemainingTicks()-partialTick)/6f) : 0;
            if (state.diningChair) {
                var chair=npc.level().getBlockState(npc.getVehicle().blockPosition());
                var facing=net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
                if (chair.hasProperty(facing)) {
                    state.bodyRot=chair.getValue(facing).toYRot();
                    state.yRot=0;
                }
            }
            state.speech=NpcSpeechBubbles.extract(npc,partialTick);
			state.role = npc.role();
			state.vest = npc.getAttachedOrElse(dev.napuli.Raccolta.VEST, 0);
			state.bride = state.role.social() && npc.getAttachedOrElse(dev.napuli.Amore.WHITE, false);
            state.policeProp=state.role==dev.napuli.NapoliResident.Role.CARABINIERE && dev.napuli.PoliceResponse.prop(npc.getMainHandItem());
            state.policeShield=state.role==dev.napuli.NapoliResident.Role.CARABINIERE && npc.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD);
			state.staff=npc.staff();
            state.rosterLook=npc.rosterLook();
            state.variant = state.rosterLook<0 ? npc.variant() : dev.napuli.RosterAppearance.texture(state.rosterLook) % state.role.variants();
			state.alternateCivic = (state.role == dev.napuli.NapoliResident.Role.CIVIC_WOMAN || state.role == dev.napuli.NapoliResident.Role.CIVIC_MAN) && (npc.getUUID().hashCode() & 1) == 0;
			state.footballActor = npc.getId(); state.gesture=npc.gesture();state.mood=npc.mood();state.vitality=npc.vitality();state.animationOffset=Math.floorMod(npc.getUUID().hashCode(),97);
			state.sleeping=npc.isSleeping();
			state.activity = npc.activity();
			motion.extract(npc, state, partialTick);
			if (npc.getVehicle() instanceof net.minecraft.world.entity.decoration.ArmorStand seat
                    && seat.isMarker() && npc.level().dimension()==dev.napuli.RealNaples.LEVEL
                    && npc.level().getBlockState(seat.blockPosition().above()).is(
                            net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(Napuli.id("sedia_imbottita")))) {
                state.bodyRot=npc.getYRot(partialTick);
                state.yRot=0;
            }
            if (npc.getVehicle() instanceof Motorino bike) {
				state.bodyRot = bike.getYRot(partialTick);
				state.yRot = 0;
				state.xRot = 0;
			}
		}
	}

	static class MotorinoRenderer extends MobRenderer<Motorino, MotorinoModel.State, MotorinoModel> {
		private static final Identifier[] PAINT = java.util.stream.Stream.of("scooter", "scooter_bianco", "scooter_rosso", "scooter_nero")
				.map(name -> Napuli.id("textures/entity/vehicles/" + name + ".png")).toArray(Identifier[]::new);
		private static final Identifier POLICE = Napuli.id("textures/entity/vehicles/scooter_cc.png");

        private final VehicleMotion motion = new VehicleMotion();

		MotorinoRenderer(EntityRendererProvider.Context ctx) {
			super(ctx, new MotorinoModel(new MeshModel("motorino", true)), 0.5f);
			addLayer(new net.minecraft.client.renderer.entity.layers.RenderLayer<MotorinoModel.State, MotorinoModel>(this) {
				@Override public void submit(PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector out, int light, MotorinoModel.State state, float yRot, float xRot) {
					if (!state.isInvisible) getParentModel().mesh.submit(pose, out, getTextureLocation(state), light, getOverlayCoords(state, 0));
				}
			});
		}

		@Override public Identifier getTextureLocation(MotorinoModel.State s) { return s.police ? POLICE : PAINT[s.color]; }
        @Override public void extractRenderState(Motorino bike,MotorinoModel.State state,float delta){
            super.extractRenderState(bike,state,delta);
            state.police=bike.policeVehicle();
            state.color=Math.floorMod(bike.getUUID().hashCode(),PAINT.length);
            state.headlights=bike.mechanics().headlights();
            state.delivery=bike.deliveryScooter();
            state.lidProgress=state.delivery ? VehicleMotion.ease(bike.deliveryLid(delta)) : 0;
            var dynamics = motion.sample(bike,state,delta,.34f);
            state.rotation = dynamics.rotation;
            state.steering = dynamics.steering;
            state.roll = CompanionOptions.current.reducedMotion ? 0 : dynamics.roll;
            state.pitch = CompanionOptions.current.reducedMotion ? 0 : dynamics.pitch;
            state.lean = bike.lean(new net.minecraft.world.phys.Vec3(state.x, state.y, state.z), state.bodyRot);
        }
        @Override protected void setupRotations(MotorinoModel.State state, PoseStack pose, float bodyRot, float scale) {
            super.setupRotations(state, pose, bodyRot, scale);
            SlopeFeet.lean(pose, state.lean);
        }
		@Override public MotorinoModel.State createRenderState() { return new MotorinoModel.State(); }
	}
}
