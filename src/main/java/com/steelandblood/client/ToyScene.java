package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import com.steelandblood.entity.ModEntities;
import com.steelandblood.world.PaintedKingdom;
import com.steelandblood.world.ToyTower;

/** Cenas da torre de brinquedos: a volta em torno dela, que termina na manivela, e a caixinha acordando. */
public final class ToyScene {
	/** Tick, câmera (x, y, z) e para onde ela olha (x, y, z), contados do canto da coluna do meio. */
	private static final float[][] INTRO = {
			{ 0, -17, 2.6F, 7.2F, -6, 2.4F, 12.5F }, { 30, -7, 7, 17.5F, 3, 5, 8 }, { 62, 17, 13, 13, 4, 10, 1 }, { 92, 16.5F, 20, -15, -3, 16, -5 },
			{ 124, -19, 26, -12, -6, 21, 2 }, { 156, -12, 38, 17, 0, 32, 2 }, { 184, 2.4F, 37.2F, 9.4F, 1.6F, 35, -1 }, { 200, 4.7F, 35.6F, 4.6F, 3.5F, 34.6F, -1.3F },
			{ 214, 5.6F, 34.9F, 2.0F, 3.9F, 34.4F, -1.4F },
			{ 232, 5.5F, 34.7F, 1.3F, 3.9F, 34.4F, -1.5F } };
	private static final float[][] WAKE = {
			{ 0, 6.5F, 35.1F, 1.5F, 3.9F, 34.3F, -1.5F }, { 40, 5.7F, 34.7F, 1.1F, 3.9F, 34.2F, -1.5F }, { 64, 2.4F, 36.6F, 4.6F, 0.3F, 36.6F, -1 },
			{ 92, 0.2F, 37.0F, 3.1F, 0, 37.2F, -1 }, { 124, -1.5F, 37.3F, 3.7F, 0, 37.2F, -1 }, { 155, 2.6F, 38, 9.4F, 0.4F, 36, -0.5F } };

	private static int kind;
	private static int ticks;

	private ToyScene() {
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(ToyTower.Scene.TYPE, (scene, context) -> context.client().execute(() -> {
			kind = scene.kind();
			ticks = 0;
		}));
		ClientTickEvents.END_CLIENT_TICK.register(ToyScene::tick);
	}

	private static void tick(Minecraft client) {
		if (kind == 0) {
			return;
		}

		if (client.level == null || client.player == null || !client.player.isAlive() || client.level.dimension() != PaintedKingdom.LEVEL
				|| ++ticks >= length()) {
			kind = 0;
			return;
		}

		if (!isIntro()) {
			return;
		}

		// a canção bem devagar, como se viesse de longe
		float note = ToyTower.noteAt(ticks - 6, 7);

		if (note > 0) {
			play(client, ModEntities.TOY_NOTE, 0.55F, note);
		}

		if (ticks == 208 || ticks == 219) {
			play(client, ModEntities.TOY_STUCK, 0.6F, 1.2F);
			Vec3 at = Vec3.atLowerCornerOf(ToyTower.origin()).add(4.2, 34.9, -1.3);

			for (int i = 0; i < 5; i++) {
				client.level.addParticle(ParticleTypes.WAX_OFF, at.x + client.level.getRandom().nextGaussian() * 0.25, at.y + client.level.getRandom().nextGaussian() * 0.25,
						at.z + client.level.getRandom().nextGaussian() * 0.2, 0, 0.6, 0);
			}
		}
	}

	private static void play(Minecraft client, SoundEvent sound, float volume, float pitch) {
		Vec3 ear = client.gameRenderer.mainCamera().position();
		client.level.playLocalSound(ear.x, ear.y, ear.z, sound, SoundSource.BLOCKS, volume, pitch, false);
	}

	/** Ticks desde o começo da cena, ou -1 quando não há nenhuma. */
	static float time(float partial) {
		return kind == 0 ? -1 : ticks + partial;
	}

	static int length() {
		return ToyTower.SCENE[kind];
	}

	static boolean isIntro() {
		return kind == ToyTower.INTRO;
	}

	/** Na apresentação a manivela treme um pouco, chamando. */
	static float twitch() {
		if (!isIntro() || ticks < 208) {
			return 0;
		}

		float t = (ticks - 208) % 11 + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		return ticks < 230 && t < 7 ? (float) Math.sin(t / 7 * Math.PI) * 13 : 0;
	}

	/** Curva que passa por todos os pontos sem parar em nenhum. */
	private static double along(float[][] path, int column, float time) {
		int i = 0;

		while (i < path.length - 2 && path[i + 1][0] <= time) {
			i++;
		}

		float[] a = path[i], b = path[i + 1];
		double span = b[0] - a[0];
		double r = Math.clamp((time - a[0]) / span, 0.0, 1.0);
		double out = slope(path, i, column) * span, in = slope(path, i + 1, column) * span;
		double r2 = r * r, r3 = r2 * r;
		return (2 * r3 - 3 * r2 + 1) * a[column] + (r3 - 2 * r2 + r) * out + (3 * r2 - 2 * r3) * b[column] + (r3 - r2) * in;
	}

	private static double slope(float[][] path, int i, int column) {
		return i == 0 || i == path.length - 1 ? 0 : (path[i + 1][column] - path[i - 1][column]) / (double) (path[i + 1][0] - path[i - 1][0]);
	}

	static BossCutscene.Shot shot(float partial) {
		float[][] path = isIntro() ? INTRO : WAKE;
		float time = time(partial);
		Vec3 from = new Vec3(along(path, 1, time), along(path, 2, time), along(path, 3, time));
		Vec3 way = new Vec3(along(path, 4, time), along(path, 5, time), along(path, 6, time)).subtract(from);
		return new BossCutscene.Shot(Vec3.atLowerCornerOf(ToyTower.origin()).add(from), (float) Math.toDegrees(Math.atan2(-way.x, way.z)),
				(float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
	}
}
