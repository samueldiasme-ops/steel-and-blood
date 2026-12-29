package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.BlanketEntity;
import com.steelandblood.entity.WalkingBedEntity;
import com.steelandblood.item.PatchworkBlanketItem;

/** O que o jogador vê debaixo do cobertor (só o olho do chefe) e dentro da boca dele. */
final class BedVeil {
	private static final int[] PATCHES = { 0xFF3D4FA8, 0xFF2F9AA0, 0xFFD8A93A, 0xFF6A4BB0, 0xFFB8485A, 0xFFE4DFD2 };
	/** Quanto do cobertor já cobriu a tela, de 0 a 1. */
	private static float dark;

	private BedVeil() {
	}

	/** Este jogador é quem está olhando de dentro do cobertor? */
	static boolean isUnder(Entity entity) {
		Minecraft client = Minecraft.getInstance();
		return entity == client.player && client.options.getCameraType().isFirstPerson();
	}

	static void draw(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();

		if (client.level == null || client.player == null || BossCutscene.active()) {
			dark = 0;
			return;
		}

		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		BlanketEntity own = BlanketEntity.over(client.player);

		if (own != null && isUnder(client.player)) {
			peek(graphics, own, partial);
		}

		if (client.player.getVehicle() instanceof WalkingBedEntity boss) {
			mouth(graphics, boss, partial);
			return;
		}

		WalkingBedEntity owner = null;

		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof WalkingBedEntity boss && boss.coveredId() == client.player.getId()) {
				owner = boss;
			}
		}

		dark = Math.clamp(dark + (owner != null ? 0.09F : -0.12F), 0.0F, 1.0F);

		if (dark <= 0) {
			return;
		}

		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		graphics.fill(0, 0, width, height, (int) (dark * 244) << 24 | 0x05030C);

		if (owner != null) {
			eye(graphics, client, owner, partial);
		}

		patches(graphics, width, height);
	}

	/** O próprio Cobertor de Retalhos: uma borda fina, que vai encolhendo com o tempo que falta. */
	private static void peek(GuiGraphicsExtractor graphics, BlanketEntity blanket, float partial) {
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		float time = blanket.tickCount + partial;
		float shown = Math.min(1, time / BlanketEntity.FALL) * (1 - blanket.liftProgress(partial));
		int size = Math.round(Math.max(12, height / 14) * shown);

		if (size < 2) {
			return;
		}

		for (int x = 0; x * size < width; x++) {
			patch(graphics, x * size, 0, size, x * 2);
			patch(graphics, x * size, height - size, size, x * 5 + 1);
		}

		for (int y = 1; y * size < height - size; y++) {
			patch(graphics, 0, y * size, size, y * 3);
			patch(graphics, width - size, y * size, size, y * 2 + 1);
		}

		// quanto falta: a barrinha pisca nos 2 últimos segundos
		float left = Math.clamp(1 - time / PatchworkBlanketItem.HIDE_TICKS, 0.0F, 1.0F);

		if (left > 0.25F || (int) time / 4 % 2 == 0) {
			int half = Math.round(45 * left);
			int y = height - 62;
			graphics.fill(width / 2 - 47, y - 2, width / 2 + 47, y + 4, 0xC0120C1E);
			graphics.fill(width / 2 - half, y, width / 2 + half, y + 2, left > 0.25F ? 0xFFD8A93A : 0xFFE2505E);
		}
	}

	/** Barra de retalhos em volta da tela. */
	private static void patches(GuiGraphicsExtractor graphics, int width, int height) {
		int size = Math.max(12, height / 14);
		int rows = Math.round(dark * 2);

		for (int x = 0; x * size < width; x++) {
			for (int row = 0; row < rows; row++) {
				patch(graphics, x * size, row * size, size, x * 2 + row * 3);
				patch(graphics, x * size, height - (row + 1) * size, size, x * 5 + row * 2 + 1);
			}
		}

		for (int y = rows; y * size < height - rows * size; y++) {
			for (int row = 0; row < rows; row++) {
				patch(graphics, row * size, y * size, size, y * 3 + row * 2);
				patch(graphics, width - (row + 1) * size, y * size, size, y * 2 + row * 5 + 1);
			}
		}
	}

	private static void patch(GuiGraphicsExtractor graphics, int x, int y, int size, int index) {
		int color = PATCHES[Math.floorMod(index, PATCHES.length)];
		graphics.fill(x, y, x + size, y + size, shade(color, 0.32F));
		graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, shade(color, 0.5F));
	}

	private static int shade(int color, float amount) {
		int r = (int) ((color >> 16 & 255) * amount), g = (int) ((color >> 8 & 255) * amount), b = (int) ((color & 255) * amount);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	private static void eye(GuiGraphicsExtractor graphics, Minecraft client, WalkingBedEntity boss, float partial) {
		float yaw = boss.getViewYRot(partial) * (float) Math.PI / 180;
		Vec3 front = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
		Vec3 face = boss.getPosition(partial).add(front.scale(2.9)).add(0, 2.7, 0);
		var camera = client.gameRenderer.mainCamera();
		double distance = Math.max(1.5, face.distanceTo(camera.position()));
		int size = (int) Math.clamp(graphics.guiHeight() * 0.42 / distance, 4, 60);
		dot(graphics, client, face.subtract(side.scale(0.62)), size, true);
		dot(graphics, client, face.add(side.scale(0.62)), size, false);
	}

	private static void dot(GuiGraphicsExtractor graphics, Minecraft client, Vec3 at, int size, boolean glowing) {
		var camera = client.gameRenderer.mainCamera();
		Vec3 to = at.subtract(camera.position());

		if (to.dot(new Vec3(camera.forwardVector())) < 0.3) {
			return; // está atrás do jogador
		}

		Vec3 screen = client.gameRenderer.projectPointToScreen(at);
		int x = (int) ((screen.x + 1) / 2 * graphics.guiWidth());
		int y = (int) ((1 - screen.y) / 2 * graphics.guiHeight());
		int color = glowing ? 0xFFFFA038 : 0xFF7A2A3A;
		graphics.fill(x - size, y - size / 2, x + size, y + size / 2, color);
		graphics.fill(x - size / 2, y - size, x + size / 2, y + size, color);

		if (glowing) {
			graphics.fill(x - Math.max(1, size / 6), y - size * 3 / 4, x + Math.max(1, size / 6), y + size * 3 / 4, 0xFF120A18);
		} else {
			graphics.fill(x - size / 2, y - 1, x + size / 2, y + 1, 0xFFECE3CC);
			graphics.fill(x - 1, y - size / 2, x + 1, y + size / 2, 0xFFECE3CC);
		}
	}

	/** Dentro da boca: tudo vermelho-escuro e os dentes fechando. */
	private static void mouth(GuiGraphicsExtractor graphics, WalkingBedEntity boss, float partial) {
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		float bite = (float) Math.abs(Math.sin(boss.animTime(partial) * Math.PI / 12));
		int gap = (int) (height * (0.06F + 0.22F * bite));
		int middle = height / 2;
		graphics.fill(0, 0, width, height, 0x70300812);
		graphics.fill(0, 0, width, middle - gap, 0xF21A040A);
		graphics.fill(0, middle + gap, width, height, 0xF21A040A);
		int tooth = Math.max(14, width / 16);

		for (int x = -tooth / 2; x < width; x += tooth) {
			for (int step = 0; step < 4; step++) {
				int inset = step * tooth / 9;
				int y = step * height / 40;
				graphics.fill(x + inset, middle - gap + y, x + tooth - 2 - inset, middle - gap + y + height / 40, 0xFFE9DFC6);
				graphics.fill(x + tooth / 2 + inset, middle + gap - y - height / 40, x + tooth * 3 / 2 - 2 - inset, middle + gap - y,
						0xFFE9DFC6);
			}
		}
	}
}
