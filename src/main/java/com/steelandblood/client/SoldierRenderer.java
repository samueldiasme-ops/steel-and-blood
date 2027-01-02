package com.steelandblood.client;

import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.SoldierAnim;
import com.steelandblood.entity.SoldierBlade;
import com.steelandblood.entity.SoldierEntity;

/** O Soldado: o gigante, o soldadinho, o corpo vazio que fica para trás, o rastro da lâmina e o chão que salta. */
public class SoldierRenderer extends EntityRenderer<SoldierEntity, SoldierRenderer.State> {
	private static final Identifier BIG = SteelAndBlood.id("textures/entity/soldado.png");
	private static final Identifier BIG_GLOW = SteelAndBlood.id("textures/entity/soldado_glow.png");
	private static final Identifier LITTLE = SteelAndBlood.id("textures/entity/soldadinho.png");
	private static final Identifier LITTLE_GLOW = SteelAndBlood.id("textures/entity/soldadinho_glow.png");
	private static final Identifier[] GROUND = { Identifier.withDefaultNamespace("textures/block/snow.png"),
			Identifier.withDefaultNamespace("textures/block/coarse_dirt.png"), Identifier.withDefaultNamespace("textures/block/packed_mud.png") };
	/** Lugares a mais no fim de cada arquivo: o corpo vazio e o soldadinho saindo do peito. */
	private static final int HUSK = SoldierAnim.GUARD.ordinal();
	private static final int BORN = SoldierAnim.values().length - SoldierAnim.GUARD.ordinal();
	private static SmoothModel big;
	private static SmoothModel little;

	public static class State extends EntityRenderState {
		SoldierAnim anim = SoldierAnim.SLEEP;
		SoldierAnim before = SoldierAnim.SLEEP;
		float time;
		float beforeTime;
		float yaw;
		boolean hurt;
		boolean small;
		Vec3 offset = Vec3.ZERO;
		Vec3 husk = Vec3.ZERO;
		Vec3 quake = Vec3.ZERO;
		float quaked;
		float power;
		Vec3 ring = Vec3.ZERO;
		float ringed;
		Vec3 landing;
	}

	public SoldierRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(SoldierEntity boss, float partial) {
		return super.getBoundingBoxForCulling(boss, partial).inflate(34);
	}

	@Override
	protected float getShadowRadius(State state) {
		return state.small ? 0.5F : 2.6F;
	}

	@Override
	public void extractRenderState(SoldierEntity boss, State state, float partial) {
		super.extractRenderState(boss, state, partial);
		Vec3 at = boss.getPosition(partial);
		state.anim = boss.anim();
		state.time = boss.animTime(partial);
		state.before = SoldierAnim.values()[boss.previousAnim()];
		state.beforeTime = boss.previousTime();
		state.yaw = boss.getViewYRot(partial);
		state.hurt = boss.hurtTime > 0 && !boss.isOver() && (!boss.isSmall() || boss.isOpen());
		state.small = boss.anim().small;
		state.offset = boss.pathAt(state.time).subtract(at);
		state.husk = boss.husk().subtract(at);
		state.quake = boss.quakeAt().subtract(at);
		state.quaked = boss.sinceQuake(partial);
		state.power = boss.quakePower();
		state.ringed = boss.sinceRing(partial);

		if (state.ringed < 1.5F) {
			state.ring = boss.ringAt();
		}
	}

	private static void load() {
		if (big == null) {
			big = new SmoothModel("/sab_boss/soldado.bin.gz", SoldierAnim.giantFiles());
			little = new SmoothModel("/sab_boss/soldadinho.bin.gz", SoldierAnim.smallFiles());
		}
	}

	/** O quanto os olhos e a brasa do peito estão acesos. */
	private static float ember(State state) {
		float t = state.time;
		return switch (state.anim) {
			case SLEEP -> 0;
			case INTRO -> Math.clamp((t - 27) / 20, 0, 1);
			case BREAK -> t < 40 ? 1 : t < 78 ? 1 : Math.clamp(1 - (t - 78) / 24, 0.35F, 1);
			case REST -> 0.35F * Math.clamp(1 - (t - 60) / 70, 0, 1);
			case RESTING -> 0;
			default -> state.small ? 0.35F : 1;
		};
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		load();
		int overlay = OverlayTexture.pack(0.0F, state.hurt);
		float ember = ember(state);

		if (state.small) {
			pose.pushPose();
			pose.translate(state.husk);
			body(big, big.pose(HUSK, 0), BIG, BIG_GLOW, pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, ember);
			pose.popPose();
		}

		float[] parts = (state.small ? little : big).pose(state.anim.index(), state.time);
		float blend = Math.max(0, 1 - state.time / (state.small ? 2.5F : 4.5F));

		// emenda uma animação na outra, menos nas cenas
		if (blend > 0 && state.before != state.anim && state.before.small == state.small && !state.anim.isScene() && !state.before.isScene()) {
			SmoothModel.blend(parts, (state.small ? little : big).pose(state.before.index(), state.beforeTime), blend);
		}

		pose.pushPose();
		pose.translate(state.offset);
		pose.rotateDegrees(Axis.YP, -state.yaw);

		if (state.small) {
			float lamp = state.anim == SoldierAnim.REST ? Math.clamp(1 - (state.time - 90) / 45, 0.12F, 1) : state.anim == SoldierAnim.RESTING ? 0.12F : 1;
			body(little, parts, LITTLE, LITTLE_GLOW, pose, collector, state.lightCoords, overlay, lamp);
		} else {
			body(big, parts, BIG, BIG_GLOW, pose, collector, state.lightCoords, overlay, ember);
		}

		if (state.anim == SoldierAnim.BREAK && state.time > 64) {
			body(little, little.pose(BORN, state.time), LITTLE, LITTLE_GLOW, pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 1);
		}

		trail(state, pose, collector);
		pose.popPose();

		if (state.anim == SoldierAnim.LISTEN) {
			pose.pushPose();
			pose.translate(state.offset);
			listening(state.time, pose, collector);
			pose.popPose();
		}

		if (state.quaked >= 0 && state.quaked < 120) {
			pose.pushPose();
			pose.translate(state.quake);
			ground(state, pose, collector);
			pose.popPose();
		}

		if (state.ringed >= 0 && state.ringed < 25) {
			pose.pushPose();
			pose.translate(state.ring.subtract(new Vec3(state.x, state.y, state.z)));
			ring(state, pose, collector);
			pose.popPose();
		}

		super.submit(state, pose, collector, camera);
	}

	private static void body(SmoothModel model, float[] parts, Identifier skin, Identifier glow, PoseStack pose, SubmitNodeCollector collector, int light,
			int overlay, float ember) {
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(skin), (entry, consumer) -> model.emit(parts, entry, consumer, light, overlay, false, -1, false));

		if (ember > 0.02F) {
			int color = ARGB.colorFromFloat(1, 0.25F + 0.75F * ember, 0.12F + 0.88F * ember, 0.08F + 0.92F * ember);
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(glow),
					(entry, consumer) -> model.emit(parts, entry, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY, true, color, false));
		}
	}

	/** Fita de luz por onde a lâmina acabou de passar; quanto mais rápida, mais clara. */
	private static void trail(State state, PoseStack pose, SubmitNodeCollector collector) {
		float[][] track = SoldierBlade.track(state.anim);

		if (track == null || state.anim == SoldierAnim.BREAK && state.time < 90) {
			return;
		}

		int tail = state.small || state.anim == SoldierAnim.BREAK ? 9 : 11;
		float slow = state.small || state.anim == SoldierAnim.BREAK ? 0.10F : 0.55F;
		float now = state.time * SoldierBlade.PER_TICK;
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(Flat.WHITE), (entry, consumer) -> {
			for (int i = 0; i < tail; i++) {
				float[] a = row(track, now - i), b = row(track, now - i - 1);

				if (now - i - 1 < 0) {
					return;
				}

				double speed = Math.sqrt(Mth.square(a[3] - b[3]) + Mth.square(a[4] - b[4]) + Mth.square(a[5] - b[5]));
				float bright = (float) Math.clamp((speed - slow) / (slow * 2), 0, 1);

				if (bright <= 0) {
					continue;
				}

				int near = (int) (150 * bright * (1 - i / (float) tail)) << 24 | 0xFFE2B4, far = (int) (150 * bright * (1 - (i + 1) / (float) tail)) << 24 | 0xFFC98A;
				Flat.vertex(consumer, entry, mid(a, 0), mid(a, 1), mid(a, 2), near & 0x00FFFFFF, Flat.BRIGHT);
				Flat.vertex(consumer, entry, a[3], a[4], a[5], near, Flat.BRIGHT);
				Flat.vertex(consumer, entry, b[3], b[4], b[5], far, Flat.BRIGHT);
				Flat.vertex(consumer, entry, mid(b, 0), mid(b, 1), mid(b, 2), far & 0x00FFFFFF, Flat.BRIGHT);
			}
		});
	}

	private static float mid(float[] row, int k) {
		return row[k] * 0.55F + row[k + 3] * 0.45F;
	}

	private static float[] row(float[][] track, float at) {
		float t = Math.clamp(at, 0, track.length - 1);
		int i = (int) t;
		float[] a = track[i], b = track[Math.min(i + 1, track.length - 1)], out = new float[6];

		for (int k = 0; k < 6; k++) {
			out[k] = a[k] + (b[k] - a[k]) * (t - i);
		}

		return out;
	}

	/** Cinco luzes em volta dele: cada uma que apaga é um segundo a menos. */
	private static void listening(float time, PoseStack pose, SubmitNodeCollector collector) {
		Flat.solid(pose, collector, (entry, consumer) -> {
			for (int i = 0; i < 5; i++) {
				double a = i * Math.PI * 2 / 5;
				boolean lit = time < 20 * (i + 1);
				double s = lit ? 0.11 : 0.06, x = Math.sin(a) * 0.95, z = Math.cos(a) * 0.95;
				Flat.box(consumer, entry, x - s, 0.02, z - s, x + s, 0.02 + s * 2, z + s, lit ? 0xFFFFD877 : 0xFF4A4038, lit ? Flat.BRIGHT : 0x700070);
			}
		});
		float u = time / 16;

		if (u < 1) {
			collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(Flat.WHITE), (entry, consumer) ->
					Ice.slice(consumer, entry, 0, Math.PI * 2, 5.4 * u, 5.4 * u + 0.5 * (1 - u), 0.05, 0x00FFD877, (int) (200 * (1 - u)) << 24 | 0xFFD877, Flat.BRIGHT));
		}
	}

	/** Os blocos do chão saltam e voltam, e a neve fica rachada por alguns segundos. */
	private static void ground(State state, PoseStack pose, SubmitNodeCollector collector) {
		float time = state.quaked / 20, power = state.power;
		double wide = 8.2 * power;

		if (time < 1.5F) {
			for (int kind = 0; kind < GROUND.length; kind++) {
				int pick = kind;
				collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GROUND[kind]), (entry, consumer) -> {
					int n = (int) wide + 1;

					for (int i = -n; i <= n; i++) {
						for (int j = -n; j <= n; j++) {
							Random random = new Random(i * 341873128712L + j * 132897987541L);
							double far = Math.hypot(i, j), first = random.nextDouble();
							int kindHere = first < 0.5 ? 0 : first < 0.82 ? 1 : 2;

							if (far > wide || kindHere != pick || random.nextDouble() < 0.25) {
								continue;
							}

							double k = 1 - far / wide;
							double late = time - far / 62, lasts = 0.5 + 0.35 * k;

							if (late <= 0 || late >= lasts) {
								continue;
							}

							double rise = Math.sin(Math.PI * late / lasts);
							double high = 2.7 * power * Math.pow(k, 1.3) * rise * (0.7 + 0.6 * random.nextDouble());

							if (high > 0.04) {
								cube(consumer, entry, i, high - 0.5, j, 0.48, 0.55 * k * rise * i / (far + 0.5), 0.55 * k * rise * j / (far + 0.5), state.lightCoords);
							}
						}
					}
				});
			}
		}

		float fade = Math.min(1, (120 - state.quaked) / 30);
		int alpha = (int) (210 * fade * Math.min(1, state.quaked / 2)) << 24;
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(Flat.WHITE), (entry, consumer) -> {
			Random random = new Random((long) (state.quake.x * 0) + 7);

			for (int i = 0; i < 11; i++) {
				double angle = (i + random.nextDouble() * 0.7) * Math.PI * 2 / 11, reach = wide * (0.5 + 0.5 * random.nextDouble()) * Math.min(1, state.quaked / 2.5);
				double x = 0, z = 0;

				for (int s = 0; s < 5; s++) {
					double turn = angle + (random.nextDouble() - 0.5) * 0.9, half = 0.17 * (1 - s / 5.0) * Math.sqrt(power) + 0.02, half2 = 0.17 * (1 - (s + 1) / 5.0) * Math.sqrt(power) + 0.01;
					double nx = x + Math.sin(turn) * reach / 5, nz = z + Math.cos(turn) * reach / 5, px = Math.cos(turn), pz = -Math.sin(turn);
					Flat.vertex(consumer, entry, x - px * half, 0.025, z - pz * half, alpha | 0x2A1E16, state.lightCoords);
					Flat.vertex(consumer, entry, x + px * half, 0.025, z + pz * half, alpha | 0x2A1E16, state.lightCoords);
					Flat.vertex(consumer, entry, nx + px * half2, 0.025, nz + pz * half2, alpha | 0x2A1E16, state.lightCoords);
					Flat.vertex(consumer, entry, nx - px * half2, 0.025, nz - pz * half2, alpha | 0x2A1E16, state.lightCoords);
					x = nx;
					z = nz;
				}
			}
		});
	}

	/** O anel da Corda Solta: uma fileira de blocos que se levanta e corre o pátio. Dá para pular. */
	private static void ring(State state, PoseStack pose, SubmitNodeCollector collector) {
		double radius = SoldierEntity.ringRadius(state.ringed), grown = Math.min(1, state.ringed / 3) * Math.min(1, (25 - state.ringed) / 4);

		for (int kind = 0; kind < 2; kind++) {
			int pick = kind;
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GROUND[kind]), (entry, consumer) -> {
				int count = (int) (radius * 5.6);

				for (int i = pick; i < count; i += 2) {
					double a = i * Math.PI * 2 / count, high = (0.75 + 0.3 * Math.sin(i * 5.1)) * grown;
					cube(consumer, entry, Math.sin(a) * radius, high - 0.5, Math.cos(a) * radius, 0.5, Math.sin(a) * 0.4, Math.cos(a) * 0.4, state.lightCoords);
				}
			});
		}

		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(Flat.WHITE), (entry, consumer) ->
				Ice.slice(consumer, entry, 0, Math.PI * 2, Math.max(0, radius - 1.6), radius, 0.04, 0x00FFB45A, (int) (120 * grown) << 24 | 0xFFB45A, Flat.BRIGHT));
	}

	/** Um bloco inteiro com textura, tombado para fora. */
	private static void cube(VertexConsumer consumer, PoseStack.Pose pose, double x, double y, double z, double half, double leanX, double leanZ, int light) {
		// eixos do bloco: o de cima aponta um pouco para onde ele tomba
		Vec3 up = new Vec3(leanX, 1, leanZ).normalize();
		Vec3 side = new Vec3(0, 0, 1).cross(up).scale(-1).normalize();
		side = new Vec3(Math.abs(side.x) < 1.0E-4 ? 1 : side.x, side.y, side.z);
		Vec3 front = side.cross(up).normalize();
		Vec3[] axes = { side, up, front };
		int[][] faces = { { 0, 1, 2 }, { 1, 2, 0 }, { 2, 0, 1 } };

		for (int[] f : faces) {
			for (int sign = -1; sign <= 1; sign += 2) {
				Vec3 n = axes[f[0]].scale(sign), u = axes[f[1]], v = axes[f[2]].scale(sign);

				for (int c = 0; c < 4; c++) {
					double a = c == 0 || c == 3 ? -1 : 1, b = c < 2 ? -1 : 1;
					consumer.addVertex(pose, (float) (x + (n.x + u.x * a + v.x * b) * half), (float) (y + (n.y + u.y * a + v.y * b) * half),
							(float) (z + (n.z + u.z * a + v.z * b) * half)).setColor(-1).setUv(a < 0 ? 0 : 1, b < 0 ? 0 : 1)
							.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
				}
			}
		}
	}
}
