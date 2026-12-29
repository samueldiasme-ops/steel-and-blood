package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.BedAnim;
import com.steelandblood.entity.BigorninhaEntity;
import com.steelandblood.entity.BossAnim;
import com.steelandblood.entity.FerreiroEntity;
import com.steelandblood.entity.KeeperEntity;
import com.steelandblood.entity.OctoAnim;
import com.steelandblood.entity.OctopusEntity;
import com.steelandblood.entity.WalkingBedEntity;

/** Barra de vida do chefe (com o risco na metade) e a vida dos outros jogadores e das Bigorninhas aliadas. */
final class BossHud {
	private static final String[] HEART = { "0110110", "1111111", "1111111", "0111110", "0011100", "0001000" };

	static void draw(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();

		if (client.level == null || client.player == null) {
			return;
		}

		if (BossCutscene.active()) {
			return;
		}

		LivingEntity boss = null;
		boolean second = false;
		boolean halves = true;

		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity.position().distanceTo(client.player.position()) >= 36) {
				continue;
			}

			if (entity instanceof FerreiroEntity found
					&& (found.isAlive() || found.anim() == BossAnim.DEATH_LOW || found.anim() == BossAnim.DEATH_WALK)) {
				boss = found;
				second = !found.isChained();
				break;
			}

			if (entity instanceof OctopusEntity found && found.isAlive() && found.anim() != OctoAnim.SLEEP) {
				boss = found;
				second = found.isSecondPhase();
				break;
			}

			// mini chefe: uma fase só, sem o risco da metade
			if (entity instanceof KeeperEntity found && found.isAlive() && found.isLit()
					&& found.distanceTo(client.player) < 24) {
				boss = found;
				halves = false;
				break;
			}

			// deitada, ela parece uma cama comum: sem barra que entregue a surpresa
			if (entity instanceof WalkingBedEntity found && found.isAlive() && found.anim() != BedAnim.SLEEP) {
				boss = found;
				second = found.isSecondPhase();
				break;
			}
		}

		if (boss == null) {
			pets(graphics, client, MeiCall.below(40));
			return;
		}

		int width = Math.min(240, graphics.guiWidth() - 120);
		int left = (graphics.guiWidth() - width) / 2;
		int top = 18;
		float ratio = Math.clamp(boss.getHealth() / boss.getMaxHealth(), 0, 1);
		graphics.centeredText(client.font, boss.getDisplayName(), graphics.guiWidth() / 2, top - 12, 0xFFFFD27A);
		graphics.fill(left - 2, top - 2, left + width + 2, top + 8, 0xFF120C0E);
		graphics.fill(left, top, left + width, top + 6, 0xFF3A1A1C);
		graphics.fill(left, top, left + Math.round(width * ratio), top + 6, second ? 0xFFFF7A1A : 0xFFC8322C);
		// o risco da segunda fase
		if (halves) {
			graphics.fill(left + width / 2 - 1, top - 4, left + width / 2 + 1, top + 10, 0xFFFFE9B0);
		}

		pets(graphics, client, party(graphics, client, boss));
	}

	/** Só os outros: a própria vida o jogador já vê. */
	private static int party(GuiGraphicsExtractor graphics, Minecraft client, LivingEntity boss) {
		Vec3 center = boss.position();
		int y = MeiCall.below(40);

		for (AbstractClientPlayer player : client.level.players()) {
			if (player == client.player || player.isSpectator() || player.position().distanceTo(center) > 36) {
				continue;
			}

			Component name = player.getName();
			graphics.text(client.font, name, 8, y, 0xFFFFFFFF, true);
			int health = (int) Math.ceil(player.getHealth());

			for (int i = 0; i < 10; i++) {
				heart(graphics, 8 + i * 8, y + 11, health - i * 2);
			}

			y += 24;
		}

		return y;
	}

	/** As Bigorninhas aliadas do jogador, logo abaixo da vida do amigo. */
	private static void pets(GuiGraphicsExtractor graphics, Minecraft client, int y) {
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof BigorninhaEntity pet) || !pet.isAlive() || !pet.isOwnedBy(client.player)
					|| pet.distanceTo(client.player) > 48) {
				continue;
			}

			graphics.text(client.font, pet.getDisplayName(), 8, y, 0xFF8FE9FF, true);
			int health = (int) Math.ceil(pet.getHealth());

			for (int i = 0; i < 8; i++) {
				heart(graphics, 8 + i * 8, y + 11, health - i * 2);
			}

			y += 24;
		}
	}

	private static void heart(GuiGraphicsExtractor graphics, int x, int y, int amount) {
		for (int row = 0; row < HEART.length; row++) {
			for (int col = 0; col < 7; col++) {
				if (HEART[row].charAt(col) == '1') {
					boolean full = amount >= 2 || (amount == 1 && col < 4);
					graphics.fill(x + col, y + row, x + col + 1, y + row + 1, full ? 0xFFE12C30 : 0xFF3E1E22);
				}
			}
		}
	}

	private BossHud() {
	}
}
