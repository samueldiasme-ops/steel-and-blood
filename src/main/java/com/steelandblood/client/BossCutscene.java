package com.steelandblood.client;

import java.util.Locale;
import java.util.Random;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.BedAnim;
import com.steelandblood.entity.BossAnim;
import com.steelandblood.entity.FilmedBoss;
import com.steelandblood.entity.ShadowHandsEntity;
import com.steelandblood.entity.WalkingBedEntity;

/** Apresentação e morte dos chefes: câmera com roteiro, barras pretas e o nome do chefe. */
public final class BossCutscene {
	/** Câmera num instante. */
	public record Shot(Vec3 position, float yaw, float pitch) {
	}

	/** Roteiro das cenas de um chefe: câmeras, tremidas, quando o nome entra e sai, e as cores do letreiro. */
	private record Film(float[][] intro, float[][] death, float[][] introShakes, float[][] deathShakes, float introEnd,
			float deathEnd, float titleIn, float titleOut, String name, String place, int lineColor, int placeColor) {
	}

	/** Tick, giro em volta do chefe (0 = de frente), inclinação, distância, altura e avanço do alvo. */
	private static final float[][] INTRO = {
			{ 0, 16, 8, 9.4F, 2.3F, 0.3F }, { 20, 24, 8, 8.4F, 2.3F, 0.3F }, { 37, 28, 8, 8.8F, 2.5F, 0.4F },
			{ 43, 29, 8, 8.8F, 2.5F, 0.4F }, { 47, 31, 10, 8.0F, 1.9F, 0.8F }, { 63, 34, 9, 7.6F, 1.9F, 0.8F },
			{ 71, 36, 7, 8.4F, 2.4F, 0.5F }, { 83, 42, 3, 9.6F, 3.0F, 0.4F }, { 88, 43, 3, 9.5F, 3.0F, 0.4F },
			{ 95, 52, 2, 5.6F, 3.0F, 0.7F }, { 109, 57, 2, 5.2F, 3.1F, 0.7F }, { 116, 38, 3, 9.6F, 2.5F, 0.4F },
			{ 149, 30, 3, 8.8F, 2.5F, 0.4F }, { 167, 24, 8, 8.8F, 2.3F, 0.3F }, { 176, 22, 8, 9.0F, 2.3F, 0.3F } };
	private static final float[][] DEATH = {
			{ 0, 42, 9, 8.2F, 2.4F, 1.0F }, { 24, 46, 5, 9.0F, 3.0F, 0.8F }, { 44, 48, 6, 9.0F, 2.8F, 1.2F },
			{ 50, 48, 9, 8.2F, 1.9F, 2.0F }, { 58, 50, 6, 9.0F, 2.6F, 1.6F }, { 67, 54, -6, 19.0F, 13.5F, 1.0F },
			{ 76, 54, -6, 19.0F, 13.0F, 1.0F }, { 85, 58, 4, 13.0F, 4.2F, 1.4F }, { 92, 58, 8, 9.0F, 2.6F, 1.6F }, { 108, 62, 16, 7.8F, 1.3F, 2.4F },
			{ 118, 56, 22, 8.2F, 1.2F, 2.8F }, { 130, 50, 30, 10.0F, 1.0F, 2.6F } };

	private static final float[][] BED_INTRO = {
			{ 0, 27, 6, 10.5F, 2.2F, 0 }, { 34, 22, 5, 6.4F, 1.1F, 0.8F }, { 62, 18, 5, 5.6F, 0.9F, 1.0F },
			{ 80, 26, 9, 7.6F, 1.3F, 0.6F }, { 106, 30, 9, 9.4F, 1.9F, 0.3F }, { 130, 24, 5, 10.2F, 2.5F, 0.4F },
			{ 146, 18, 2, 8.8F, 2.5F, 0.6F }, { 188, 14, 2, 9.4F, 2.2F, 0.5F }, { 217, 18, 8, 11, 2.3F, 0.3F } };
	private static final float[][] BED_DEATH = {
			{ 0, 34, 8, 10.5F, 2.6F, 0.6F }, { 30, 30, 8, 9.4F, 2.0F, 0.8F }, { 60, 24, 12, 7.6F, 1.0F, 1.6F },
			{ 88, 18, 15, 7.0F, 0.8F, 1.4F }, { 112, 14, 18, 6.6F, 0.8F, 0 }, { 150, 8, 18, 6.0F, 0.8F, 0 } };

	/** Tremidas: começo, duração, força e se vai sumindo (1) ou fica igual (0). */
	private static final Film FORGE = new Film(INTRO, DEATH,
			new float[][] { { 47, 11, 0.2F, 1 }, { 86, 62, 0.045F, 0 } },
			new float[][] { { BossAnim.DEATH_SLAM, 9, 0.35F, 1 }, { BossAnim.DEATH_HIT, 9, 0.35F, 1 },
					{ BossAnim.DEATH_DOWN, 8, 0.25F, 1 },
					{ BossAnim.DEATH_SHAKE, BossAnim.DEATH_FALL - BossAnim.DEATH_SHAKE, 0.06F, 0 } },
			BossAnim.INTRO.length, BossAnim.DEATH_CAMERA, 115, 152, "entity.sab.ferreiro_caido", "boss.sab.ferreiro.place",
			0xD6341E, 0xFF9650);
	private static final Film BEDROOM = new Film(BED_INTRO, BED_DEATH,
			new float[][] { { 66, 5, 0.06F, 1 }, { 79, 5, 0.06F, 1 }, { 90, 14, 0.07F, 1 }, { 125, 8, 0.12F, 1 }, { 137, 44, 0.05F, 0 } },
			new float[][] { { 28, 8, 0.12F, 1 }, { 50, 10, 0.25F, 1 } },
			BedAnim.INTRO.length, BedAnim.DEATH_CAMERA, BedAnim.TITLE_IN, BedAnim.TITLE_OUT, "entity.sab.cama_andante",
			"boss.sab.cama.place", 0x8254F0, 0xBEA0FF);

	private static final Identifier[] HIDDEN = { VanillaHudElements.CROSSHAIR, VanillaHudElements.ARMOR_BAR,
			VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR,
			VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL,
			VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.HOTBAR, VanillaHudElements.HELD_ITEM_TOOLTIP,
			VanillaHudElements.MOB_EFFECTS, VanillaHudElements.OVERLAY_MESSAGE, VanillaHudElements.SCOREBOARD,
			VanillaHudElements.CHAT };

	private static Entity showing;

	private BossCutscene() {
	}

	static void initialize() {
		ClientTickEvents.END_CLIENT_TICK.register(BossCutscene::tick);

		for (Identifier id : HIDDEN) {
			HudElementRegistry.replaceElement(id, element -> new HudElement() {
				@Override
				public void update(DeltaTracker delta) {
					element.update(delta);
				}

				@Override
				public void extractRenderState(GuiGraphicsExtractor graphics) {
					if (!active() && !(held() && (id == VanillaHudElements.MOUNT_HEALTH || id == VanillaHudElements.OVERLAY_MESSAGE))) {
						element.extractRenderState(graphics);
					}
				}
			});
		}

		HudElementRegistry.addLast(SteelAndBlood.id("boss_cutscene"), BossCutscene::draw);
	}

	public static boolean active() {
		return showing != null;
	}

	/** Preso nas mãos ou na boca da Cama Andante: não é montaria, então nada de vida nem de aviso para descer. */
	private static boolean held() {
		Entity player = Minecraft.getInstance().player;
		return player != null && (player.getVehicle() instanceof WalkingBedEntity || player.getVehicle() instanceof ShadowHandsEntity);
	}

	private static void tick(Minecraft client) {
		showing = null;

		if (client.level == null || client.player == null || !client.player.isAlive()) {
			return;
		}

		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof FilmedBoss boss && boss.isShowing(client.player, 0)) {
				showing = entity;
				return;
			}
		}
	}

	private static float[] at(float[][] script, float time) {
		int i = 0;

		while (i < script.length - 1 && script[i + 1][0] <= time) {
			i++;
		}

		float[] a = script[i];
		float[] b = script[Math.min(i + 1, script.length - 1)];
		float r = a == b ? 0 : Math.clamp((time - a[0]) / (b[0] - a[0]), 0.0F, 1.0F);
		r = r * r * (3 - 2 * r);
		float[] out = new float[a.length];

		for (int k = 0; k < a.length; k++) {
			out[k] = a[k] + (b[k] - a[k]) * r;
		}

		return out;
	}

	private static Film film(Entity boss) {
		return boss instanceof WalkingBedEntity ? BEDROOM : FORGE;
	}

	/** Onde a câmera está agora; nulo quando não há cena. */
	public static Shot shot(float partial) {
		Entity boss = showing;

		if (boss == null || boss.isRemoved()) {
			return null;
		}

		Film film = film(boss);
		boolean intro = ((FilmedBoss) boss).inIntro();
		float time = ((FilmedBoss) boss).animTime(partial);
		float[] s = at(intro ? film.intro : film.death, time);
		float yaw = boss.getViewYRot(partial) * Mth.DEG_TO_RAD;
		Vec3 front = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
		Vec3 right = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
		double turn = Math.toRadians(s[1]);
		double tilt = Math.toRadians(s[2]);
		Vec3 target = boss.getPosition(partial).add(front.scale(s[5])).add(0, s[4], 0);
		Vec3 away = front.scale(Math.cos(turn)).subtract(right.scale(Math.sin(turn))).scale(Math.cos(tilt))
				.add(0, Math.sin(tilt), 0);
		Vec3 position = target.add(away.scale(s[3])).add(shake(intro ? film.introShakes : film.deathShakes, time));
		float cameraYaw = (float) (Mth.atan2(-away.z, -away.x) * Mth.RAD_TO_DEG) - 90;
		return new Shot(position, cameraYaw, s[2]);
	}

	private static Vec3 shake(float[][] shakes, float time) {
		double power = 0;

		for (float[] s : shakes) {
			if (time >= s[0] && time < s[0] + s[1]) {
				power = Math.max(power, s[2] * (1 - s[3] * (time - s[0]) / s[1]));
			}
		}

		return new Vec3(Math.sin(time * 5.3), Math.sin(time * 6.7 + 1), Math.sin(time * 4.9 + 2)).scale(power);
	}

	private static void draw(GuiGraphicsExtractor graphics) {
		if (!(showing instanceof FilmedBoss boss)) {
			return;
		}

		Film film = film(showing);
		Minecraft client = Minecraft.getInstance();
		float time = boss.animTime(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		boolean intro = boss.inIntro();
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		float end = intro ? film.introEnd : film.deathEnd;
		int bar = Math.round(height * 0.09F * Math.clamp(Math.min(time / 8, (end - time) / 6), 0.0F, 1.0F));
		graphics.fill(0, 0, width, bar, 0xFF000000);
		graphics.fill(0, height - bar, width, height, 0xFF000000);

		if (intro) {
			title(graphics, client, film, time);
		}
	}

	/** O nome entra grande, bate e volta; depois recua e some. */
	private static void title(GuiGraphicsExtractor graphics, Minecraft client, Film film, float time) {
		float in = Math.clamp((time - film.titleIn) / 5, 0.0F, 1.0F);
		float out = Math.clamp((time - film.titleOut) / 11, 0.0F, 1.0F);

		if (in <= 0 || out >= 1) {
			return;
		}

		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		float zoom = (1 + 2.6F * (1 - in) * (1 - in) * (1 - in)) * (1 - 0.55F * out * out);
		float alpha = Math.min(1, in * 1.8F) * (1 - out);
		String name = Component.translatable(film.name).getString().toUpperCase(Locale.ROOT);
		float base = Math.min(5, width * 0.62F / client.font.width(name));
		Random random = new Random((int) time);
		boolean hit = time > film.titleIn + 4.5F && time < film.titleIn + 10;
		float jx = hit ? random.nextInt(5) - 2 : 0;
		float jy = hit ? random.nextInt(5) - 2 : 0;
		float y = height * 0.76F;
		graphics.fillGradient(0, (int) (y - height * 0.12F), width, (int) y, 0, (int) (alpha * 110) << 24);
		graphics.fillGradient(0, (int) y, width, (int) (y + height * 0.14F), (int) (alpha * 110) << 24, 0);
		text(graphics, client, name, width / 2.0F + jx, y + jy, base * zoom, 0xFFFFFF, alpha);
		float line = width * 0.31F * Math.clamp((time - film.titleIn - 5) / 6, 0.0F, 1.0F) * (1 - out);
		int lineY = (int) (y + base * 5 + 3);
		graphics.fill((int) (width / 2.0F - line), lineY, (int) (width / 2.0F + line), lineY + 2,
				(int) (alpha * 255) << 24 | film.lineColor);
		text(graphics, client, Component.translatable(film.place).getString(), width / 2.0F,
				lineY + base * 2.6F + 3, base * 0.45F * (1 - 0.55F * out * out), film.placeColor,
				Math.clamp((time - film.titleIn - 9) / 6, 0.0F, 1.0F) * (1 - out));
	}

	private static void text(GuiGraphicsExtractor graphics, Minecraft client, String text, float x, float y,
			float scale, int color, float alpha) {
		if (alpha < 0.05F) {
			return;
		}

		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		graphics.text(client.font, text, -client.font.width(text) / 2, -4, (int) (alpha * 255) << 24 | color, true);
		graphics.pose().popMatrix();
	}
}
