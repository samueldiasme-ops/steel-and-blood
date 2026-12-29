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
		HudElementRegistry.addLast(SteelAndBlood.id("boss_hud"), BossHud::draw);
		BossCutscene.initialize();
		MeiCall.initialize();
		ClientTickEvents.END_CLIENT_TICK.register(BossMusic::tick);
	}
}
