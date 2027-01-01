package com.steelandblood.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import com.steelandblood.world.CaveMap;

/** O mapa que o Garimpeiro vende: clicar abre a folha inteira; só de segurar, aparece um pedaço no canto da tela. */
public class CaveMapItem extends Item {
	public CaveMapItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer server) {
			CaveMap.send(server, true);
		}

		return InteractionResult.SUCCESS;
	}
}
