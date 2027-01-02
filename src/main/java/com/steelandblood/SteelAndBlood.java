package com.steelandblood;

import net.fabricmc.api.ModInitializer;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import com.steelandblood.world.DesertSun;
import com.steelandblood.world.BossAreas;
import com.steelandblood.world.ForgeArena;
import com.steelandblood.world.ForgeCave;
import com.steelandblood.world.LightTemple;
import com.steelandblood.world.MeiCalls;
import com.steelandblood.world.Morning;
import com.steelandblood.world.Storm;
import com.steelandblood.world.PaintedKingdom;
import com.steelandblood.block.ModBlocks;
import com.steelandblood.entity.CastleEntity;
import com.steelandblood.entity.FerreiroEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.OctopusEntity;
import com.steelandblood.entity.WalkingBedEntity;
import com.steelandblood.item.ModItems;

public class SteelAndBlood implements ModInitializer {
	public static final String MOD_ID = "sab";

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModItems.initialize();
		ModBlocks.initialize();
		ModEntities.initialize();
		SetBonus.initialize();
		ForgeArena.initialize();
		ForgeCave.initialize();
		BossAreas.initialize();
		MeiCalls.initialize();
		PaintedKingdom.initialize();
		LightTemple.initialize();
		com.steelandblood.world.DreamPaintings.initialize();
		com.steelandblood.world.PainterVillage.initialize();
		Morning.initialize();
		Storm.initialize();
		DesertSun.initialize();
		com.steelandblood.world.MirrorLake.initialize();
		com.steelandblood.world.SoldierYard.initialize();
		((com.steelandblood.mixin.RangedAttributeAccessor) net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH.value()).sab$setMaxValue(4096);
		com.steelandblood.world.Atelier.initialize();
		com.steelandblood.world.Cogs.initialize();
		com.steelandblood.world.CaveMap.initialize();
		com.steelandblood.world.KingdomMap.initialize();
		com.steelandblood.world.ToyTower.initialize();
		com.steelandblood.world.DuckBath.initialize();
		// ninguém se machuca enquanto assiste a uma cena do chefe
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(entity instanceof ServerPlayer player
						&& (FerreiroEntity.isWatching(player) || WalkingBedEntity.isWatching(player)
								|| OctopusEntity.isWatching(player) || CastleEntity.isWatching(player)
								|| com.steelandblood.entity.BallerinaEntity.isWatching(player)
								|| com.steelandblood.entity.SoldierEntity.isWatching(player))));
	}
}
