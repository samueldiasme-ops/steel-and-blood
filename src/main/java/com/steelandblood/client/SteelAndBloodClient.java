package com.steelandblood.client;

import net.minecraft.client.renderer.entity.EntityRenderers;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.ModEntities;

public class SteelAndBloodClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRenderers.register(ModEntities.FERREIRO, FerreiroRenderer::new);
		HudElementRegistry.addLast(SteelAndBlood.id("boss_hud"), BossHud::draw);
	}
}
