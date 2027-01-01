package com.steelandblood.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import com.steelandblood.entity.DuckEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.world.DuckBath;
import com.steelandblood.world.PaintedKingdom;

/** Cenas da Banheira do Patinho: a apresentação, o botão que abre a última comporta e a chegada na ilha do farol. */
public final class BathScene {
	/** Tick, câmera (x, y, z) e para onde ela olha (x, y, z), em lugares do mapa. */
	private static final float[][] TOUR = {
			{ 0, 637, 69, 258, 652, 71, 238 }, { 40, 646, 82, 252, 655, 67, 226 }, { 72, 646.5F, 78, 224, 656, 67, 212 }, { 104, 649, 74, 209, 659.5F, 66, 201 },
			{ 136, 647, 79, 192, 656, 64, 183 }, { 166, 650, 84, 183, 655.5F, 76, 171 }, { 192, 646, 90, 172, 630, 66, 138 }, { 216, 634, 80, 142, 667, 96, 131 } };
	/** Depois de um corte, a cara do patinho. */
	private static final float[][] FACE = {
			{ 216, 651.4F, 70.3F, 217.4F, 655.4F, 70.2F, 227 }, { 262, 653.4F, 70.9F, 219.6F, 655.5F, 70.6F, 227 } };
	private static final float[][] RELEASE = {
			{ 0, 648.4F, 76.5F, 180, 655.5F, 75, 174 }, { 26, 650, 77, 176.4F, 655.5F, 75.4F, 173.4F }, { 44, 650, 78, 168, 655.5F, 74, 173 }, { 72, 647, 80, 157, 655, 71, 171 },
			{ 104, 644, 82, 153, 654, 71, 168 } };
	private static final float[][] LANDING = {
			{ 0, 640, 71, 97, 626, 64.5F, 111 }, { 34, 646, 69, 98, 634, 65.5F, 109 }, { 66, 648.5F, 70, 104, 640, 67.5F, 107.5F }, { 104, 648.5F, 69.6F, 105.4F, 640, 68.5F, 107.6F },
			{ 134, 646, 68, 100, 660, 84, 122 }, { 196, 641, 74, 95, 667, 101, 131 } };

	private static int kind;
	private static int ticks;

	private BathScene() {
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(DuckBath.Scene.TYPE, (scene, context) -> context.client().execute(() -> {
			kind = scene.kind();
			ticks = 0;
		}));
		ClientTickEvents.END_CLIENT_TICK.register(BathScene::tick);
	}

	private static CameraType camera;
	private static boolean riding;

	/** Quem monta no patinho passa a vê-lo por trás; quem desce volta para a câmera de antes. */
	private static void saddle(Minecraft client) {
		boolean now = client.player != null && client.player.getVehicle() instanceof DuckEntity;

		if (now && !riding) {
			camera = client.options.getCameraType();

			if (camera.isFirstPerson()) {
				client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			}
		} else if (!now && riding && camera != null && camera.isFirstPerson() && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
			client.options.setCameraType(camera);
		}

		riding = now;
	}

	private static void tick(Minecraft client) {
		saddle(client);

		if (kind == 0) {
			return;
		}

		if (client.level == null || client.player == null || !client.player.isAlive() || client.level.dimension() != PaintedKingdom.LEVEL
				|| ++ticks >= length()) {
			kind = 0;
			return;
		}

		if (isIntro()) {
			if (ticks == 4) {
				play(client, ModEntities.BATH_FANFARE, 0.8F, 0.9F);
			} else if (ticks == 128) {
				play(client, ModEntities.BATH_DRAIN, 0.5F, 1);
			} else if (ticks == 226 || ticks == 244) {
				play(client, ModEntities.BATH_QUACK, 0.9F, ticks == 226 ? 1 : 1.2F);
			}
		}
	}

	private static void play(Minecraft client, SoundEvent sound, float volume, float pitch) {
		Vec3 ear = client.gameRenderer.mainCamera().position();
		client.level.playLocalSound(ear.x, ear.y, ear.z, sound, SoundSource.BLOCKS, volume, pitch, false);
	}

	static float time(float partial) {
		return kind == 0 ? -1 : ticks + partial;
	}

	static int length() {
		return DuckBath.SCENE[kind];
	}

	static boolean isIntro() {
		return kind == DuckBath.INTRO;
	}

	static boolean isLanding() {
		return kind == DuckBath.LAND;
	}

	/** Ticks desde o último quá da apresentação. */
	static float sinceQuack(float partial) {
		float time = isIntro() ? time(partial) : -1;
		return time >= 244 ? time - 244 : time >= 226 ? time - 226 : 1000;
	}

	static BossCutscene.Shot shot(float partial) {
		float time = time(partial);
		float[][] path = isIntro() ? time < 216 ? TOUR : FACE : isLanding() ? LANDING : RELEASE;
		Vec3 from = new Vec3(ToyScene.along(path, 1, time), ToyScene.along(path, 2, time), ToyScene.along(path, 3, time));
		Vec3 way = new Vec3(ToyScene.along(path, 4, time), ToyScene.along(path, 5, time), ToyScene.along(path, 6, time)).subtract(from);
		return new BossCutscene.Shot(from, (float) Math.toDegrees(Math.atan2(-way.x, way.z)),
				(float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
	}
}
