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
import com.steelandblood.entity.BossAnim;
import com.steelandblood.entity.FerreiroEntity;

/** Apresentação e morte do Ferreiro: câmera com roteiro, barras pretas e o nome do chefe. */
public final class BossCutscene {
	/** Câmera num instante. */
	public record Shot(Vec3 position, float yaw, float pitch) {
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

	private static final Identifier[] HIDDEN = { VanillaHudElements.CROSSHAIR, VanillaHudElements.ARMOR_BAR,
			VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR,
			VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL,
			VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.HOTBAR, VanillaHudElements.HELD_ITEM_TOOLTIP,
			VanillaHudElements.MOB_EFFECTS, VanillaHudElements.OVERLAY_MESSAGE, VanillaHudElements.SCOREBOARD,
			VanillaHudElements.CHAT };

	private static FerreiroEntity showing;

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
					if (!active()) {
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

	private static void tick(Minecraft client) {
		showing = null;

		if (client.level == null || client.player == null || !client.player.isAlive()) {
			return;
		}

		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof FerreiroEntity boss && boss.isShowing(client.player, 0)) {
				showing = boss;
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

	/** Onde a câmera está agora; nulo quando não há cena. */
	public static Shot shot(float partial) {
		FerreiroEntity boss = showing;

		if (boss == null || boss.isRemoved()) {
			return null;
		}

		boolean intro = boss.anim() == BossAnim.INTRO;
		float time = boss.animTime(partial);
		float[] s = at(intro ? INTRO : DEATH, time);
		float yaw = boss.getViewYRot(partial) * Mth.DEG_TO_RAD;
		Vec3 front = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
		Vec3 right = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
		double turn = Math.toRadians(s[1]);
		double tilt = Math.toRadians(s[2]);
		Vec3 target = boss.getPosition(partial).add(front.scale(s[5])).add(0, s[4], 0);
		Vec3 away = front.scale(Math.cos(turn)).subtract(right.scale(Math.sin(turn))).scale(Math.cos(tilt))
				.add(0, Math.sin(tilt), 0);
		Vec3 position = target.add(away.scale(s[3])).add(shake(intro, time));
		float cameraYaw = (float) (Mth.atan2(-away.z, -away.x) * Mth.RAD_TO_DEG) - 90;
		return new Shot(position, cameraYaw, s[2]);
	}

	private static Vec3 shake(boolean intro, float time) {
		double power = 0;

		if (intro) {
			power = Math.max(fade(time, 47, 11, 0.2), time > 86 && time < 148 ? 0.045 : 0);
		} else {
			power = Math.max(Math.max(fade(time, BossAnim.DEATH_SLAM, 9, 0.35), fade(time, BossAnim.DEATH_HIT, 9, 0.35)),
					Math.max(fade(time, BossAnim.DEATH_DOWN, 8, 0.25),
							time > BossAnim.DEATH_SHAKE && time < BossAnim.DEATH_FALL ? 0.06 : 0));
		}

		return new Vec3(Math.sin(time * 5.3), Math.sin(time * 6.7 + 1), Math.sin(time * 4.9 + 2)).scale(power);
	}

	private static double fade(float time, int from, int length, double power) {
		return time >= from && time < from + length ? power * (1 - (time - from) / length) : 0;
	}

	private static void draw(GuiGraphicsExtractor graphics) {
		FerreiroEntity boss = showing;

		if (boss == null) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		float time = boss.animTime(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		boolean intro = boss.anim() == BossAnim.INTRO;
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		float end = intro ? BossAnim.INTRO.length : BossAnim.DEATH_CAMERA;
		int bar = Math.round(height * 0.09F * Math.clamp(Math.min(time / 8, (end - time) / 6), 0.0F, 1.0F));
		graphics.fill(0, 0, width, bar, 0xFF000000);
		graphics.fill(0, height - bar, width, height, 0xFF000000);

		if (intro) {
			title(graphics, client, boss, time);
		}
	}

	/** O nome entra grande, bate e volta; depois recua e some. */
	private static void title(GuiGraphicsExtractor graphics, Minecraft client, FerreiroEntity boss, float time) {
		float in = Math.clamp((time - 115) / 5, 0.0F, 1.0F);
		float out = Math.clamp((time - 152) / 11, 0.0F, 1.0F);

		if (in <= 0 || out >= 1) {
			return;
		}

		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		float zoom = (1 + 2.6F * (1 - in) * (1 - in) * (1 - in)) * (1 - 0.55F * out * out);
		float alpha = Math.min(1, in * 1.8F) * (1 - out);
		String name = Component.translatable("entity.sab.ferreiro_caido").getString().toUpperCase(Locale.ROOT);
		float base = Math.min(5, width * 0.62F / client.font.width(name));
		Random random = new Random((int) time);
		boolean hit = time > 119.5F && time < 125;
		float jx = hit ? random.nextInt(5) - 2 : 0;
		float jy = hit ? random.nextInt(5) - 2 : 0;
		float y = height * 0.76F;
		graphics.fillGradient(0, (int) (y - height * 0.12F), width, (int) y, 0, (int) (alpha * 110) << 24);
		graphics.fillGradient(0, (int) y, width, (int) (y + height * 0.14F), (int) (alpha * 110) << 24, 0);
		text(graphics, client, name, width / 2.0F + jx, y + jy, base * zoom, 0xFFFFFF, alpha);
		float line = width * 0.31F * Math.clamp((time - 120) / 6, 0.0F, 1.0F) * (1 - out);
		int lineY = (int) (y + base * 5 + 3);
		graphics.fill((int) (width / 2.0F - line), lineY, (int) (width / 2.0F + line), lineY + 2,
				(int) (alpha * 255) << 24 | 0xD6341E);
		text(graphics, client, Component.translatable("boss.sab.ferreiro.place").getString(), width / 2.0F,
				lineY + base * 2.6F + 3, base * 0.45F * (1 - 0.55F * out * out), 0xFF9650,
				Math.clamp((time - 124) / 6, 0.0F, 1.0F) * (1 - out));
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
