package com.steelandblood.client;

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
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.BallerinaAnim;
import com.steelandblood.entity.BallerinaEntity;

/** A Bailarina de Gelo, o reflexo dela debaixo do gelo, as lascas do pião, a onda do salto e o facho do holofote. */
public class BallerinaRenderer extends EntityRenderer<BallerinaEntity, BallerinaRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/bailarina.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/bailarina_glow.png");
	private static final int REFLECTION = 0xFF7CC8FF;
	private static final int SHARDS = 30;
	private static SmoothModel model;

	public static class State extends EntityRenderState {
		BallerinaAnim anim = BallerinaAnim.SLEEP;
		BallerinaAnim before = BallerinaAnim.SLEEP;
		float time;
		float beforeTime;
		float yaw;
		boolean hurt;
		boolean twin;
		boolean dark;
		/** Do ponto da entidade até onde ela está de verdade no caminho. */
		Vec3 offset = Vec3.ZERO;
		Vec3 landing = Vec3.ZERO;
		Vec3 wave = Vec3.ZERO;
		Vec3 light = Vec3.ZERO;
		float waved;
		float gap;
		final float[] gaps = new float[BallerinaAnim.PULSES];
	}

	public BallerinaRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(BallerinaEntity boss, float partial) {
		return super.getBoundingBoxForCulling(boss, partial).inflate(26);
	}

	@Override
	public void extractRenderState(BallerinaEntity boss, State state, float partial) {
		super.extractRenderState(boss, state, partial);
		Vec3 at = boss.getPosition(partial);
		state.anim = boss.anim();
		state.time = boss.animTime(partial);
		state.before = BallerinaAnim.values()[boss.previousAnim()];
		state.beforeTime = boss.previousTime();
		state.yaw = boss.getViewYRot(partial);
		state.hurt = boss.hurtTime > 0 && !boss.isDeadOrDying();
		state.twin = boss.isTwin();
		state.dark = boss.isDark();
		state.offset = boss.pathAt(state.time).subtract(at);
		state.landing = boss.landing().subtract(at);
		state.wave = boss.waveAt().subtract(at);
		state.waved = boss.sinceWave(partial);
		state.light = boss.light().subtract(at);
		state.gap = boss.gapNow(state.time);

		for (int i = 0; i < state.gaps.length; i++) {
			state.gaps[i] = boss.gapAt(i);
		}

		// no escuro, debaixo do holofote ela fica branca; fora dele, só se vê o que brilha
		int lamp = state.dark ? state.light.subtract(state.offset).horizontalDistance() < BallerinaEntity.LIGHT_RADIUS + 0.8 ? 15 : 2
				: Math.max(7, state.lightCoords >> 4 & 15);
		state.lightCoords = state.lightCoords & ~0xFF | lamp << 4;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new SmoothModel("/sab_boss/bailarina.bin.gz", BallerinaAnim.files());
		}

		float time = state.time;
		double rise = 0;

		if (state.twin && state.anim == BallerinaAnim.MERGE) {
			float u = Math.clamp(time / (BallerinaAnim.TWIN_UP - BallerinaAnim.TWIN_OUT), 0, 1);
			rise = -9 * (1 - u) * (1 - u) * (1 - u);
			time += BallerinaAnim.TWIN_OUT;
		}

		boolean under = state.anim == BallerinaAnim.SLEEP || state.anim == BallerinaAnim.INTRO && time < BallerinaAnim.BURST;
		float[] parts = model.pose(state.anim.ordinal(), time);
		float blend = Math.max(0, 1 - state.time / 3.5F);

		// emenda uma animação na outra, menos nas cenas
		if (blend > 0 && state.before != state.anim && state.before != BallerinaAnim.SLEEP && state.anim != BallerinaAnim.INTRO
				&& state.anim != BallerinaAnim.SLEEP && state.before != BallerinaAnim.LEAP) {
			SmoothModel.blend(parts, model.pose(state.before.ordinal(), state.beforeTime), blend);
		}

		int overlay = OverlayTexture.pack(0.0F, state.hurt);
		pose.pushPose();
		pose.translate(state.offset.x, state.offset.y + rise, state.offset.z);
		pose.rotateDegrees(Axis.YP, -state.yaw);

		if (!under) {
			body(parts, pose, collector, state.lightCoords, overlay, state.twin ? copy(state, time) : -1, false);
		}

		// só a falsa (e ela mesma, antes de sair) aparece no espelho
		if (under || state.twin && rise == 0) {
			pose.scale(1, -1, 1);
			body(parts, pose, collector, state.lightCoords & ~0xFF | 0xB0, OverlayTexture.NO_OVERLAY, REFLECTION, true);
		}

		pose.popPose();

		if (!state.twin) {
			if (state.anim == BallerinaAnim.SPIN) {
				pose.pushPose();
				pose.translate(state.offset);
				shards(state, pose, collector);
				pose.popPose();
			}

			if (state.anim == BallerinaAnim.LEAP && state.time < BallerinaAnim.LEAP_DOWN) {
				Rings.dots(pose, collector, state.landing.add(0, 0.05, 0), 2.3F, state.ageInTicks * 3, 0xFFFF5A3A);
				pose.pushPose();
				pose.translate(state.landing);
				float grown = Math.clamp(state.time / BallerinaAnim.LEAP_DOWN, 0, 1);
				collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(Flat.WHITE), (entry, consumer) -> {
					Ice.slice(consumer, entry, 0, Math.PI * 2, 0, 2.3 * grown, 0.03, 0x80FF5A3A, 0x80FF5A3A, Flat.BRIGHT);
					Ice.slice(consumer, entry, 0, Math.PI * 2, 2.2, 2.35, 0.04, 0xD0FF5A3A, 0xD0FF5A3A, Flat.BRIGHT);
				});
				pose.popPose();
			}

			if (state.waved >= 0 && state.waved < 21) {
				pose.pushPose();
				pose.translate(state.wave);
				wave(state, pose, collector);
				pose.popPose();
			}

			if (state.dark) {
				pose.pushPose();
				pose.translate(state.light);
				spotlight(pose, collector);
				pose.popPose();
			}
		}

		super.submit(state, pose, collector, camera);
	}

	/** Sai do gelo azul, como reflexo, e vai ficando igualzinha: depois disso só o gelo entrega qual é a falsa. */
	private static int copy(State state, float time) {
		float u = state.anim == BallerinaAnim.MERGE ? Math.clamp((time - BallerinaAnim.TWIN_OUT) / 22, 0, 1) : 1;
		return net.minecraft.util.ARGB.colorFromFloat(1, 0.49F + 0.51F * u, 0.78F + 0.22F * u, 1);
	}

	private static void body(float[] parts, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int color, boolean mirrored) {
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> model.emit(parts, entry, consumer, light, overlay, false, color, mirrored));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
				(entry, consumer) -> model.emit(parts, entry, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY, true, -1, mirrored));
	}

	/** As rodadas de lascas do pião, todas com a mesma falha andando, e a falha marcada no gelo. */
	private static void shards(State state, PoseStack pose, SubmitNodeCollector collector) {
		int light = state.lightCoords & ~0xFF | 0xD0;
		Ice.solid(pose, collector, (entry, consumer) -> {
			for (int pulse = 0; pulse < BallerinaAnim.PULSES; pulse++) {
				float age = state.time - BallerinaAnim.PULSE_FIRST - BallerinaAnim.PULSE_EVERY * pulse;

				if (age < 0 || age > 30) {
					continue;
				}

				float radius = BallerinaAnim.pulseRadius(age);
				float size = Math.min(1, age / 3) * Math.min(1, (30 - age) / 5);

				for (int k = 0; k < SHARDS; k++) {
					float angle = k * 360F / SHARDS + pulse * 5;

					if (Math.abs(Mth.wrapDegrees(angle - state.gaps[pulse])) <= BallerinaAnim.GAP) {
						continue;
					}

					Vec3 way = new Vec3(Mth.sin(angle * Mth.DEG_TO_RAD), 0, Mth.cos(angle * Mth.DEG_TO_RAD));
					Ice.shard(consumer, entry, k, way.scale(radius - 0.9).add(0, 0.95, 0), way.add(0, -0.03, 0), 1.5F * size, 1.15F * size, light);
				}
			}
		});

		if (state.time > 4 && state.time < 84) {
			double middle = state.gap * Mth.DEG_TO_RAD, half = BallerinaAnim.GAP * Mth.DEG_TO_RAD;
			float pulse = 0.75F + 0.25F * Mth.sin(state.time * 0.5F);
			int near = (int) (110 * pulse) << 24 | 0x9DF4FF;
			collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(Flat.WHITE), (entry, consumer) -> {
				Ice.slice(consumer, entry, middle - half, middle + half, 1.6, 22.5, 0.03, near, 0x209DF4FF, Flat.BRIGHT);
				Ice.slice(consumer, entry, middle - half, middle - half + 0.02, 1.6, 22.5, 0.05, 0xE0D8FCFF, 0x90D8FCFF, Flat.BRIGHT);
				Ice.slice(consumer, entry, middle + half - 0.02, middle + half, 1.6, 22.5, 0.05, 0xE0D8FCFF, 0x90D8FCFF, Flat.BRIGHT);
			});
		}
	}

	/** Muro baixo de lascas que se abre em anel: dá para pular. */
	private static void wave(State state, PoseStack pose, SubmitNodeCollector collector) {
		float radius = BallerinaEntity.waveRadius(state.waved);
		float size = Math.min(1, state.waved / 2) * Math.min(1, (21 - state.waved) / 5);
		int light = state.lightCoords & ~0xFF | 0xD0;
		Ice.solid(pose, collector, (entry, consumer) -> {
			int count = 20 + (int) (radius * 5);

			for (int k = 0; k < count; k++) {
				double angle = k * Math.PI * 2 / count;
				double r = radius + Math.sin(k * 7.3) * 0.25;
				Vec3 way = new Vec3(Math.sin(angle), 0, Math.cos(angle));
				Ice.shard(consumer, entry, k, way.scale(r).add(0, -0.15, 0), way.scale(0.55).add(Math.sin(k * 3.1) * 0.25, 1, 0),
						(0.85F + 0.35F * (float) Math.sin(k * 5.7)) * size, 1.3F, light);
			}
		});
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(Flat.WHITE), (entry, consumer) ->
				Ice.slice(consumer, entry, 0, Math.PI * 2, Math.max(0, radius - 1.3), radius, 0.04, 0x009DF4FF, (int) (150 * size) << 24 | 0x9DF4FF,
						Flat.BRIGHT));
	}

	/** O facho de luz e a roda clara no gelo: dentro dela o frio não pega. */
	private static void spotlight(PoseStack pose, SubmitNodeCollector collector) {
		float radius = (float) BallerinaEntity.LIGHT_RADIUS;
		collector.submitCustomGeometry(pose, RenderTypes.lightning(), (entry, consumer) -> {
			// a roda vem antes: o facho tapa tudo o que for desenhado depois dele
			pool(consumer, entry, 0, radius * 0.75F, 0.40F, 0.34F);
			pool(consumer, entry, radius * 0.75F, radius - 0.12F, 0.34F, 0.24F);
			pool(consumer, entry, radius - 0.12F, radius, 0.95F, 0.95F);

			for (int layer = 0; layer < 3; layer++) {
				cone(consumer, entry, radius * (1 - layer * 0.22F), 30, 0.05F);
			}
		});
	}

	/** Roda de luz somada ao gelo. */
	private static void pool(VertexConsumer consumer, PoseStack.Pose pose, float in, float out, float inner, float outer) {
		int sides = 40;

		for (int i = 0; i < sides; i++) {
			double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
			double[][] p = { { a, in, inner }, { a, out, outer }, { b, out, outer }, { b, in, inner } };

			for (int side = 0; side < 2; side++) {
				for (int k = 0; k < 4; k++) {
					double[] v = p[side == 0 ? k : 3 - k];
					consumer.addVertex(pose, (float) (Math.cos(v[0]) * v[1]), 0.04F, (float) (Math.sin(v[0]) * v[1]))
							.setColor(1, 0.96F, 0.86F, (float) v[2]);
				}
			}
		}
	}

	private static void cone(VertexConsumer consumer, PoseStack.Pose pose, float radius, float tall, float strength) {
		int sides = 24;
		Vec3 lean = new Vec3(-3.4, tall, -6.7);

		for (int i = 0; i < sides; i++) {
			double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
			double top = radius * 0.28;
			double[][] p = { { Math.cos(a) * radius, 0.03, Math.sin(a) * radius }, { Math.cos(b) * radius, 0.03, Math.sin(b) * radius },
					{ lean.x + Math.cos(b) * top, tall, lean.z + Math.sin(b) * top }, { lean.x + Math.cos(a) * top, tall, lean.z + Math.sin(a) * top } };

			for (int side = 0; side < 2; side++) {
				for (int k = 0; k < 4; k++) {
					double[] v = p[side == 0 ? k : 3 - k];
					consumer.addVertex(pose, (float) v[0], (float) v[1], (float) v[2]).setColor(0.9F, 0.95F, 1, v[1] > 1 ? 0 : strength);
				}
			}
		}
	}
}
