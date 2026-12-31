package com.steelandblood.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import com.steelandblood.world.Cogs;

/** Uma das quatro engrenagens do portão do Ferreiro. No jogo ela vai nas costas; este item é o ícone e serve no criativo. */
public class CogItem extends Item {
	private final int kind;

	public CogItem(Properties properties, int kind) {
		super(properties);
		this.kind = kind;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer server) {
			Cogs.summon(server, kind);
		}

		return InteractionResult.SUCCESS;
	}
}
