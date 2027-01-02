package com.steelandblood.client;

import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Registry;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.FerreiroEntity;
import com.steelandblood.entity.ModEntities;

public class SteelAndBloodClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRendererProvider<FerreiroEntity> ferreiro = FerreiroRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("ferreiro_caido"), ferreiro);
		EntityRendererProvider<com.steelandblood.entity.SkeletonGuardEntity> skeleton = SkeletonRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("esqueleto_guarda"), skeleton);
		EntityRendererProvider<com.steelandblood.entity.BigorninhaEntity> anvil = BigorninhaRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("bigorninha"), anvil);
		EntityRendererProvider<com.steelandblood.entity.WalkingBedEntity> bed = WalkingBedRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("cama_andante"), bed);
		EntityRendererProvider<com.steelandblood.entity.ShadowHandsEntity> hands = ShadowHandsRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("maos_da_sombra"), hands);
		EntityRendererProvider<com.steelandblood.entity.BlanketEntity> blanket = BlanketRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("cobertor_em_uso"), blanket);
		EntityRendererProvider<com.steelandblood.entity.PapaSonhosEntity> papa = PapaSonhosRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("papa_sonhos"), papa);
		EntityRendererProvider<com.steelandblood.entity.MoldureiroEntity> framer = MoldureiroRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("moldureiro"), framer);
		EntityRendererProvider<com.steelandblood.entity.OctopusEntity> octopus = OctopusRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("polvo_do_ralo"), octopus);
		EntityRendererProvider<com.steelandblood.entity.KeeperEntity> keeper = KeeperRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("faroleiro_afogado"), keeper);
		EntityRendererProvider<com.steelandblood.entity.UmbrellaEntity> umbrella = LakeMobRenderer.Umbrella::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("guarda_chuva_viva"), umbrella);
		EntityRendererProvider<com.steelandblood.entity.SailorEntity> sailor = LakeMobRenderer.Sailor::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("marujo_da_garrafa"), sailor);
		EntityRendererProvider<com.steelandblood.entity.LensLizardEntity> lizard = DesertMobRenderer.Lizard::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("lagarto_da_lupa"), lizard);
		EntityRendererProvider<com.steelandblood.entity.BuriedBearEntity> bear = DesertMobRenderer.Bear::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("urso_enterrado"), bear);
		EntityRendererProvider<com.steelandblood.entity.LastAppleEntity> apple = LastAppleRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("ultima_maca"), apple);
		EntityRendererProvider<com.steelandblood.entity.LakeShotEntity> shot = LakeProps.Shot::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("tiro_do_lago"), shot);
		EntityRendererProvider<com.steelandblood.entity.PlankEntity> plank = LakeProps.Plank::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("tabua"), plank);
		EntityRendererProvider<com.steelandblood.entity.CastleEntity> castle = CastleRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("castelo_esquecido"), castle);
		EntityRendererProvider<com.steelandblood.entity.BallerinaEntity> ballerina = BallerinaRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("bailarina_de_gelo"), ballerina);
		EntityRendererProvider<com.steelandblood.entity.SoldierEntity> soldier = SoldierRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("soldado_que_esperou"), soldier);
		EntityRendererProvider<com.steelandblood.entity.IceLineEntity> line = IceLineRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("risco_no_gelo"), line);
		EntityRendererProvider<com.steelandblood.entity.TailorEntity> tailor = TailorRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("atelie"), tailor);
		EntityRendererProvider<com.steelandblood.entity.HenchmanEntity> henchman = HenchmanRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("capanga"), henchman);
		EntityRendererProvider<com.steelandblood.entity.BeachBallEntity> ball = CastleProps.Ball::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("bola_de_praia"), ball);
		EntityRendererProvider<com.steelandblood.entity.CastlePropEntity> prop = CastleProps.Prop::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("coisa_do_castelo"), prop);
		EntityRendererProvider<com.steelandblood.entity.LightTempleEntity> temple = LightTempleRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("templo_da_luz"), temple);
		EntityRendererProvider<com.steelandblood.entity.BathEntity> bath = BathRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("peca_da_banheira"), bath);
		EntityRendererProvider<com.steelandblood.entity.DuckEntity> duck = DuckRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("patinho_gigante"), duck);
		EntityRendererProvider<com.steelandblood.entity.SparkEntity> spark = SparkRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("raio"), spark);
		EntityRendererProvider<com.steelandblood.entity.CogEntity> cog = CogRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("engrenagem"), cog);
		EntityRendererProvider<com.steelandblood.entity.CogMachineEntity> machine = CogMachineRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("maquina_do_portao"), machine);
		EntityRendererProvider<com.steelandblood.entity.ToyEntity> toy = ToyRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, SteelAndBlood.id("peca_do_mobile"), toy);
		HudElementRegistry.addLast(SteelAndBlood.id("engrenagem"), CogLayer::hud);
		HudElementRegistry.addFirst(SteelAndBlood.id("bed_veil"), BedVeil::draw);
		HudElementRegistry.addLast(SteelAndBlood.id("boss_hud"), BossHud::draw);
		BossCutscene.initialize();
		MeiCall.initialize();
		Sunrise.initialize();
		StormSky.initialize();
		NoonSky.initialize();
		DarkStage.initialize();
		Quake.initialize();
		AccessorySlot.initialize();
		AtelierScreen.initialize();
		CaveMapScreen.initialize();
		KingdomMapScreen.initialize();
		net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatar) {
				helper.register(new HatLayer<>(avatar));
				helper.register(new CogLayer<>(avatar));
			}

			// quem tem corpo de gente e veste armadura: jogador, suporte, zumbi, esqueleto...
			if (renderer.getModel() instanceof net.minecraft.client.model.HumanoidModel) {
				registerPlates(renderer, helper);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(BossMusic::tick);
		ClientTickEvents.START_CLIENT_TICK.register(LakeWater::tick);
		ClientTickEvents.START_CLIENT_TICK.register(ToyRide::tick);
		ToyScene.initialize();
		BathScene.initialize();
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static void registerPlates(net.minecraft.client.renderer.entity.LivingEntityRenderer renderer,
			net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.RegistrationHelper helper) {
		helper.register(new PlateLayer(renderer));
	}
}
