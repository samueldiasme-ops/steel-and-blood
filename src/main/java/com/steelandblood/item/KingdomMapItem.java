package com.steelandblood.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import com.steelandblood.world.KingdomMap;

/** O mapa do reino, vendido pela Padeira: clicar abre a folha inteira; só de segurar, aparece um pedaço no canto da tela. */
public class KingdomMapItem extends Item {
	public KingdomMapItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer server) {
			KingdomMap.send(server, true);
		}

		return InteractionResult.SUCCESS;
	}
}
