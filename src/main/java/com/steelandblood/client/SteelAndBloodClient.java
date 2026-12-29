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
		HudElementRegistry.addFirst(SteelAndBlood.id("bed_veil"), BedVeil::draw);
		HudElementRegistry.addLast(SteelAndBlood.id("boss_hud"), BossHud::draw);
		BossCutscene.initialize();
		MeiCall.initialize();
		ClientTickEvents.END_CLIENT_TICK.register(BossMusic::tick);
	}
}
