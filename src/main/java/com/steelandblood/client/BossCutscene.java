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
import com.steelandblood.entity.BallerinaAnim;
import com.steelandblood.entity.BallerinaEntity;
import com.steelandblood.entity.BedAnim;
import com.steelandblood.entity.BossAnim;
import com.steelandblood.entity.CastleAnim;
import com.steelandblood.entity.CastleEntity;
import com.steelandblood.entity.FerreiroEntity;
import com.steelandblood.entity.FilmedBoss;
import com.steelandblood.entity.OctoAnim;
import com.steelandblood.entity.OctopusEntity;
import com.steelandblood.entity.ShadowHandsEntity;
import com.steelandblood.entity.SoldierAnim;
import com.steelandblood.entity.SoldierEntity;
import com.steelandblood.entity.WalkingBedEntity;

/** Apresentação e morte dos chefes: câmera com roteiro, barras pretas e o nome do chefe. */
public final class BossCutscene {
	/** Câmera num instante. */
	public record Shot(Vec3 position, float yaw, float pitch, float lens) {
		public Shot(Vec3 position, float yaw, float pitch) {
			this(position, yaw, pitch, 60);
		}
	}

	/** Roteiro das cenas de um chefe: câmeras, tremidas, quando o nome entra e sai, e as cores do letreiro. */
	private record Film(float scale, float[][] intro, float[][] death, float[][] introShakes, float[][] deathShakes, float introEnd,
			float deathEnd, float titleIn, float titleOut, String name, String place, String end, float endIn, float endOut, int lineColor, int placeColor) {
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
			{ 0, 34, 6, 8.4F, 2.25F, 0.45F }, { 32, 28, 8, 8.1F, 1.91F, 0.45F }, { 48, 22, 10, 9.6F, 1.8F, 0.0F },
			{ 63, 20, 11, 9.8F, 1.9F, -0.2F }, { 70, 16, 5, 9.4F, 2.6F, 0.2F }, { 96, 2, 3, 8.2F, 2.7F, 0.45F },
			{ 108, -10, 9, 7.2F, 1.6F, 1.35F }, { 128, -16, 10, 5.9F, 1.35F, 1.9F }, { 144, -10, 12, 5.5F, 0.9F, 1.9F },
			{ 160, -4, 12, 4.3F, 0.75F, 2.0F }, { 172, 0, 18, 4.7F, 0.62F, 2.0F }, { 190, 6, 18, 8.2F, 1.35F, 0.56F },
			{ 204, 4, 20, 7.0F, 1.0F, 1.2F }, { 216, 2, 22, 5.2F, 0.45F, 2.5F } };
	private static final float[][] OCTO_INTRO = {
			{ 0, 26, 11, 9.1F, 1.12F, 0.00F }, { 46, 20, 12, 5.2F, 0.79F, 0.00F }, { 60, 20, 11, 7.3F, 2.25F, 0.00F },
			{ 74, 22, 15, 8.1F, 0.90F, 0.00F }, { 102, 26, 20, 7.3F, 0.45F, 0.00F }, { 124, 22, 28, 4.7F, 0.22F, 0.00F },
			{ 144, 22, 8, 7.3F, 2.47F, 0.00F }, { 164, 16, 6, 6.1F, 1.91F, 0.00F }, { 208, 12, 6, 6.4F, 1.80F, 0.00F },
			{ 234, 14, 9, 8.4F, 2.02F, 0.00F } };
	private static final float[][] OCTO_DEATH = {
			{ 0, 22, 9, 7.5F, 2.25F, 0.00F }, { 28, 26, 13, 8.7F, 1.91F, 0.00F }, { 56, 34, 24, 8.7F, 0.90F, 0.00F },
			{ 72, 26, 18, 5.0F, 0.56F, 0.56F }, { 104, 20, 17, 4.4F, 0.45F, 0.56F }, { 124, 20, 20, 5.0F, 0.22F, 0.34F },
			{ 138, 18, 17, 5.9F, 1.12F, 1.12F }, { 168, 16, 15, 6.2F, 1.46F, 0.79F }, { 188, 14, 13, 5.5F, 1.01F, 0.56F },
			{ 208, 14, 13, 6.1F, 1.46F, 1.12F }, { 232, 10, 13, 6.1F, 1.24F, 1.91F }, { 248, 8, 12, 5.2F, 1.01F, 2.70F } };

	/** Tremidas: começo, duração, força e se vai sumindo (1) ou fica igual (0). */
	private static final Film FORGE = new Film(FerreiroEntity.SCALE, INTRO, DEATH,
			new float[][] { { 47, 11, 0.2F, 1 }, { 86, 62, 0.045F, 0 } },
			new float[][] { { BossAnim.DEATH_SLAM, 9, 0.35F, 1 }, { BossAnim.DEATH_HIT, 9, 0.35F, 1 },
					{ BossAnim.DEATH_DOWN, 8, 0.25F, 1 },
					{ BossAnim.DEATH_SHAKE, BossAnim.DEATH_FALL - BossAnim.DEATH_SHAKE, 0.06F, 0 } },
			BossAnim.INTRO.length, BossAnim.DEATH_CAMERA, 115, 152, "entity.sab.ferreiro_caido", "boss.sab.ferreiro.place", null, 0, 0,
			0xD6341E, 0xFF9650);
	private static final Film BEDROOM = new Film(1, BED_INTRO, BED_DEATH,
			new float[][] { { 66, 5, 0.06F, 1 }, { 79, 5, 0.06F, 1 }, { 90, 14, 0.07F, 1 }, { 125, 8, 0.12F, 1 }, { 137, 44, 0.05F, 0 } },
			new float[][] { { 27, 8, 0.12F, 1 }, { 46, 10, 0.25F, 1 }, { 64, 9, 0.22F, 1 }, { 67, 36, 0.08F, 0 }, { 106, 9, 0.2F, 1 },
					{ 146, 7, 0.12F, 1 }, { 161, 6, 0.08F, 1 }, { 196, 9, 0.2F, 1 } },
			BedAnim.INTRO.length, BedAnim.DEATH_CAMERA, BedAnim.TITLE_IN, BedAnim.TITLE_OUT, "entity.sab.cama_andante",
			"boss.sab.cama.place",
			"boss.sab.cama.end", 180, 208, 0x8254F0, 0xBEA0FF);

	private static final Film DRAIN = new Film(OctopusEntity.SCALE, OCTO_INTRO, OCTO_DEATH,
			new float[][] { { 52, 9, 0.18F, 1 }, { 74, 5, 0.06F, 1 }, { 85, 16, 0.07F, 1 }, { 126, 10, 0.12F, 1 }, { 154, 52, 0.05F, 0 } },
			new float[][] { { 2, 24, 0.05F, 0 }, { 38, 8, 0.1F, 1 }, { 121, 8, 0.08F, 1 }, { 175, 10, 0.25F, 1 }, { 208, 9, 0.16F, 1 } },
			OctoAnim.INTRO.length, OctoAnim.DEATH.length, OctoAnim.TITLE_IN, OctoAnim.TITLE_OUT, "entity.sab.polvo_do_ralo",
			"boss.sab.polvo.place", "boss.sab.polvo.end", 214, 238, 0x30BEBE, 0x96F0E8);

	private static final float[][] CASTLE_INTRO = {
			{ 0, 26, 7, 9, 1.2F, 0 }, { 12, 24, 6, 13, 3.0F, 0 }, { 32, 18, 3, 19, 5.4F, 0 }, { 44, 14, -4, 17, 5.6F, 0 },
			{ 84, 8, -3, 16, 5.8F, 0 }, { 100, 12, 8, 20, 5.0F, 0 } };
	private static final float[][] FORT_INTRO = {
			{ 0, 24, 9, 36, 5, 4 }, { 40, 18, 5, 40, 10, 4 }, { 54, 13, 2, 37, 11.5F, 4 }, { 70, 9, 2, 35, 11.5F, 4 }, { 80, 12, 8, 41, 9, 4 } };
	private static final float[][] CASTLE_DEATH = {
			{ 0, 14, 6, 37, 10, 4 }, { 16, 14, 7, 40, 9, 4 }, { 52, 12, 11, 34, 5, 6 }, { 74, 12, 15, 14, 1.4F, 12.9F }, { 100, 6, 13, 7.5F, 0.9F, 12.9F },
			{ 150, -4, 12, 6.2F, 0.8F, 12.9F } };
	private static final Film SAND = new Film(1, CASTLE_INTRO, CASTLE_DEATH,
			new float[][] { { 0, 32, 0.08F, 0 }, { 34, 40, 0.07F, 0 } },
			new float[][] { { 0, 14, 0.5F, 1 }, { 14, 40, 0.16F, 1 } },
			CastleAnim.INTRO.length, CastleAnim.DEATH.length, CastleAnim.TITLE_IN, CastleAnim.TITLE_OUT, "entity.sab.castelo_esquecido",
			"boss.sab.castelo.place", "boss.sab.castelo.end", 98, 138, 0xE0A030, 0xFFE0A0);
	private static final Film FORTRESS = new Film(1, FORT_INTRO, CASTLE_DEATH,
			new float[][] { { 0, 54, 0.14F, 0 }, { 54, 20, 0.2F, 1 } }, new float[][] {},
			CastleAnim.FORT_RISE.length, CastleAnim.DEATH.length, 50, 74, "boss.sab.castelo.fortress", "boss.sab.castelo.place", null, 0, 0, 0xD8404A,
			0xFFE0A0);

	/** A câmera da Bailarina vem gravada do filme dela; aqui ficam só o letreiro e a frase final. */
	private static final Film LAKE = new Film(1, null, null, null, null, BallerinaAnim.INTRO.length, BallerinaAnim.DEATH.length,
			BallerinaAnim.TITLE_IN, BallerinaAnim.TITLE_OUT, "entity.sab.bailarina_de_gelo", "boss.sab.bailarina.place", "boss.sab.bailarina.end",
			132, 178, 0x6FC8F0, 0xD6F4FF);

	/** As câmeras do Soldado também vêm gravadas: a apresentação, o soldadinho saindo do peito e as duas partes do fim. */
	private static final Film PARADE = new Film(1, null, null, null, null, SoldierAnim.INTRO.length, SoldierAnim.DEATH.length, SoldierAnim.TITLE_IN,
			SoldierAnim.TITLE_OUT, "entity.sab.soldado_que_esperou", "boss.sab.soldado.place", null, 0, 0, 0xB04A24, 0xFFD08A);
	private static final Film INNER = new Film(1, null, null, null, null, SoldierAnim.BREAK.length, 0, 92, 112, "boss.sab.soldado.inner",
			"boss.sab.soldado.inner_place", null, 0, 0, 0xC8322C, 0xFFE2A8);
	private static final Film AT_EASE = new Film(1, null, null, null, null, 0, SoldierAnim.REST.length, 0, 0, "entity.sab.soldado_que_esperou",
			"boss.sab.soldado.place", "boss.sab.soldado.end", 2, 46, 0xC8322C, 0xFFF0D0);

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
		return showing != null || ToyScene.time(0) >= 0 || BathScene.time(0) >= 0;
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
		if (boss instanceof CastleEntity castle) {
			return castle.anim() == CastleAnim.FORT_RISE ? FORTRESS : SAND;
		}

		if (boss instanceof BallerinaEntity) {
			return LAKE;
		}

		if (boss instanceof SoldierEntity soldier) {
			return soldier.anim() == SoldierAnim.BREAK ? INNER : soldier.anim() == SoldierAnim.REST ? AT_EASE : PARADE;
		}

		return boss instanceof WalkingBedEntity ? BEDROOM : boss instanceof OctopusEntity ? DRAIN : FORGE;
	}

	/** O campo de visão da cena. */
	public static float lens(float partial) {
		if (showing instanceof SoldierEntity soldier && !soldier.isRemoved()) {
			Shot shot = SoldierFilm.shot(soldier, partial);
			return shot == null ? 60 : shot.lens();
		}

		return showing instanceof BallerinaEntity dancer && !dancer.isRemoved() ? BallerinaFilm.shot(dancer, partial).lens() : 60;
	}

	/** Onde a câmera está agora; nulo quando não há cena. */
	public static Shot shot(float partial) {
		Entity boss = showing;

		if (boss == null && ToyScene.time(partial) >= 0) {
			return ToyScene.shot(partial);
		}

		if (boss == null && BathScene.time(partial) >= 0) {
			return BathScene.shot(partial);
		}

		if (boss == null || boss.isRemoved()) {
			return null;
		}

		if (boss instanceof BallerinaEntity dancer) {
			return BallerinaFilm.shot(dancer, partial);
		}

		if (boss instanceof SoldierEntity soldier) {
			return SoldierFilm.shot(soldier, partial);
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
		Vec3 target = boss.getPosition(partial).add(front.scale(s[5] * film.scale)).add(0, s[4] * film.scale, 0);
		Vec3 away = front.scale(Math.cos(turn)).subtract(right.scale(Math.sin(turn))).scale(Math.cos(tilt))
				.add(0, Math.sin(tilt), 0);
		Vec3 position = target.add(away.scale(Math.min(s[3] * film.scale, Math.max(s[3], 19)))).add(shake(intro ? film.introShakes : film.deathShakes, time));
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

	private static final Film TOYS = new Film(1, null, null, null, null, 0, 0, 92, 142, "scene.sab.torre", "scene.sab.torre.place", null, 0, 0, 0x5FA8DC, 0xFFE27A);

	private static final Film DUCK = new Film(1, null, null, null, null, 0, 0, 96, 158, "scene.sab.banheira", "scene.sab.banheira.place", "scene.sab.banheira.fim", 132, 186, 0xF2C24A, 0xBFE8FF);

	/** As cenas da banheira: na apresentação, o nome dela; na chegada, uma frase. */
	private static void duck(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		float time = BathScene.time(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));

		if (time < 0) {
			return;
		}

		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int bar = Math.round(height * 0.09F * Math.clamp(Math.min(time / 8, (BathScene.length() - time) / 6), 0.0F, 1.0F));
		graphics.fill(0, 0, width, bar, 0xFF000000);
		graphics.fill(0, height - bar, width, height, 0xFF000000);

		if (BathScene.isIntro()) {
			title(graphics, client, DUCK, time);
		} else if (BathScene.isLanding()) {
			ending(graphics, client, DUCK, time);
		}
	}

	/** As cenas da torre de brinquedos: as mesmas barras e, na apresentação, o nome dela. */
	private static void toys(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		float time = ToyScene.time(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));

		if (time < 0) {
			return;
		}

		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int bar = Math.round(height * 0.09F * Math.clamp(Math.min(time / 8, (ToyScene.length() - time) / 6), 0.0F, 1.0F));
		graphics.fill(0, 0, width, bar, 0xFF000000);
		graphics.fill(0, height - bar, width, height, 0xFF000000);

		if (ToyScene.isIntro()) {
			title(graphics, client, TOYS, time);
		}
	}

	private static void draw(GuiGraphicsExtractor graphics) {
		if (showing == null) {
			toys(graphics);
			duck(graphics);
		}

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

		if (film == BEDROOM && !intro) {
			// a luz da porta bate de uma vez
			float flash = 1 - Math.abs(time - BedAnim.DEATH_FIRE) / 3;

			if (flash > 0) {
				graphics.fill(0, 0, width, height, (int) (flash * 190) << 24 | 0xFFECBE);
			}
		}

		int bar = Math.round(height * 0.09F * Math.clamp(Math.min(time / 8, (end - time) / 6), 0.0F, 1.0F));
		graphics.fill(0, 0, width, bar, 0xFF000000);
		graphics.fill(0, height - bar, width, height, 0xFF000000);

		if (intro) {
			title(graphics, client, film, time);
		} else if (film.end != null) {
			ending(graphics, client, film, time);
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

	/** Uma frase curta fecha a história do chefe. */
	private static void ending(GuiGraphicsExtractor graphics, Minecraft client, Film film, float time) {
		float alpha = Math.min(Math.clamp((time - film.endIn) / 12, 0.0F, 1.0F), Math.clamp((film.endOut + 8 - time) / 8, 0.0F, 1.0F));

		if (alpha <= 0) {
			return;
		}

		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		String line = Component.translatable(film.end).getString().toUpperCase(Locale.ROOT);
		float y = height * 0.8F;
		graphics.fillGradient(0, (int) (y - height * 0.1F), width, (int) y, 0, (int) (alpha * 110) << 24);
		graphics.fillGradient(0, (int) y, width, (int) (y + height * 0.1F), (int) (alpha * 110) << 24, 0);
		text(graphics, client, line, width / 2.0F, y, Math.min(3, width * 0.5F / client.font.width(line)), film.placeColor, alpha);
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
