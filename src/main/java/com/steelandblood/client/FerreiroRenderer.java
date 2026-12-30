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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.BossAnim;
import com.steelandblood.entity.FerreiroEntity;

public class FerreiroRenderer extends EntityRenderer<FerreiroEntity, FerreiroRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/ferreiro.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/ferreiro_glow.png");
	private static final Identifier METAL = Identifier.withDefaultNamespace("textures/block/iron_block.png");
	private static final Identifier STAR = SteelAndBlood.id("textures/entity/estrela.png");
	private static final Identifier WHITE = Identifier.withDefaultNamespace("textures/block/snow.png");
	private static final Identifier STONE = Identifier.withDefaultNamespace("textures/block/dripstone_block.png");
	/** Mão que solta as brasas, no referencial do chefe. */
	private static final Vec3 EMBER_HAND = new Vec3(-1.32, 2.87, 2.97).scale(FerreiroEntity.SCALE);
	private static final int FULL_BRIGHT = 0xF000F0;

	public static class State extends EntityRenderState {
		BossAnim anim = BossAnim.IDLE;
		float animTime;
		float yaw;
		boolean hurt;
		/** Pontas das correntes, relativas ao chefe; nulas quando não há. */
		Vec3 anchorChain;
		Vec3 pullChain;
		/** Brasas no ar e no chão, relativas ao chefe. */
		Vec3 emberFlying;
		Vec3 emberFloor;
		float emberTime;
		/** Altura da ponta da estalactite, ou -1. */
		float stalactite;
	}

	public FerreiroRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 1.5F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(FerreiroEntity boss, float partial) {
		return super.getBoundingBoxForCulling(boss, partial).inflate(16);
	}

	@Override
	public void extractRenderState(FerreiroEntity boss, State state, float partial) {
		super.extractRenderState(boss, state, partial);
		state.anim = boss.anim();
		state.animTime = boss.animTime(partial);
		state.yaw = boss.getViewYRot(partial);
		state.hurt = boss.hurtTime > 0;
		// a forja dele ilumina o corpo; nas cenas, um pouco mais
		int glow = boss.anim().isCutscene(state.animTime) ? 13 : 8;
		int block = state.lightCoords >> 4 & 15;
		state.lightCoords = state.lightCoords & ~0xFF | Math.max(glow, block) << 4;
		Vec3 position = boss.getPosition(partial);
		state.anchorChain = boss.isChained() && !boss.anchor().equals(net.minecraft.core.BlockPos.ZERO)
				? Vec3.atBottomCenterOf(boss.anchor()).add(0, 2.6, 0).subtract(position)
				: null;
		Entity pulled = boss.pulledId() == 0 ? null : boss.level().getEntity(boss.pulledId());
		float t = state.animTime;
		state.pullChain = null;

		if (pulled != null && boss.anim() == BossAnim.PULL && t >= 18 && t < 52) {
			Vec3 hand = new Vec3(-1.6, 2.0, 1.0).scale(FerreiroEntity.SCALE).yRot(-state.yaw * (float) Math.PI / 180);
			Vec3 end = pulled.getPosition(partial).add(0, 1, 0).subtract(position);
			state.pullChain = hand.lerp(end, Math.min(1, (t - 18) / 8.0F));
		}

		state.emberFlying = null;

		if (state.anim == BossAnim.EMBER && t >= BossAnim.EMBER_THROW && t < BossAnim.EMBER_LAND) {
			float r = (t - BossAnim.EMBER_THROW) / (BossAnim.EMBER_LAND - BossAnim.EMBER_THROW);
			Vec3 hand = EMBER_HAND.yRot(-state.yaw * (float) Math.PI / 180);
			state.emberFlying = hand.lerp(boss.emberAt().subtract(position), r).add(0, 4.9 * 4 * r * (1 - r), 0);
		}

		state.emberTime = boss.emberFloorTime(partial);
		state.emberFloor = state.emberTime < 0 ? null : boss.emberAt().subtract(position);
		state.stalactite = -1;

		if (state.anim == BossAnim.DEATH_END && t < BossAnim.DEATH_HIT) {
			float top = ceiling(boss) - 6.4F;
			float fall = Math.max(0, (t - BossAnim.DEATH_FALL) / (BossAnim.DEATH_HIT - BossAnim.DEATH_FALL));
			state.stalactite = top + (1.3F * FerreiroEntity.SCALE - top) * fall * fall;
		}
	}

	private static float ceiling(FerreiroEntity boss) {
		net.minecraft.core.BlockPos.MutableBlockPos pos = boss.blockPosition().mutable();

		for (int y = 6; y < 30; y++) {
			if (boss.level().getBlockState(pos.setWithOffset(boss.blockPosition(), 0, y, 0)).isSolidRender()) {
				return y;
			}
		}

		return 18;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		FerreiroModel model = FerreiroModel.get();
		float[] points = new float[model.quads * 9];
		float turn = model.pose(state.anim, state.animTime, points);
		int overlay = OverlayTexture.pack(0.0F, state.hurt);

		pose.pushPose();
		pose.rotateDegrees(Axis.YP, turn - state.yaw);
		pose.scale(FerreiroEntity.SCALE, FerreiroEntity.SCALE, FerreiroEntity.SCALE);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> emit(model, points, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
				(entry, consumer) -> emit(model, points, entry, consumer, FULL_BRIGHT, overlay, true));
		pose.popPose();

		if (state.anchorChain != null) {
			Vec3 back = new Vec3(0, 1.9, -0.7).scale(FerreiroEntity.SCALE).yRot(-state.yaw * (float) Math.PI / 180);
			chain(collector, pose, state.anchorChain, back, 0.9, state.lightCoords);
		}

		if (state.pullChain != null) {
			Vec3 hand = new Vec3(-1.6, 2.0, 1.0).scale(FerreiroEntity.SCALE).yRot(-state.yaw * (float) Math.PI / 180);
			chain(collector, pose, hand, state.pullChain, 0.25, state.lightCoords);
		}

		effects(state, pose, collector, camera);
		super.submit(state, pose, collector, camera);
	}

	private static void effects(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = state.animTime;

		if (state.emberFlying != null) {
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (entry, consumer) -> {
				Vec3 at = state.emberFlying;
				cube(consumer, entry, at.add(0, -0.42, 0), 0.84, 0.84, t * 15, 0xFFFF5A0A, FULL_BRIGHT);
				cube(consumer, entry, at.add(0, -0.36, 0), 0.72, 0.9, t * 15 + 30, 0xFFFF9B1E, FULL_BRIGHT);
				cube(consumer, entry, at.add(0, -0.48, 0), 0.5, 0.96, t * 15 + 60, 0xFFFFD34A, FULL_BRIGHT);
			});
		}

		if (state.emberFloor != null) {
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (entry, consumer) ->
					embers(consumer, entry, state.emberFloor, state.emberTime));
		}

		if (state.stalactite >= 0) {
			Vec3 neck = new Vec3(0, 0, FerreiroEntity.SCALE).yRot(-state.yaw * (float) Math.PI / 180);
			double shake = t > BossAnim.DEATH_SHAKE && t < BossAnim.DEATH_FALL ? Math.sin(t * 2.75) * 0.09 : 0;
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(STONE), (entry, consumer) -> {
				for (int i = 0; i < 11; i++) {
					double width = 2 * (1.8 + i * 2.3) / 17.8;
					int shade = i % 3 == 0 ? 0xFFB4AAA6 : i % 3 == 1 ? 0xFF9C9390 : 0xFFC8BEBA;
					cube(consumer, entry, neck.add(shake, state.stalactite + i * 0.6, 0), width, 0.64, i * 17, shade,
							0xE0);
				}
			});
		}

		if (state.anim == BossAnim.DIZZY && t > 8 && t < 126) {
			Vec3 middle = new Vec3(0, 4.6, 0.8).scale(FerreiroEntity.SCALE).yRot(-state.yaw * (float) Math.PI / 180);
			org.joml.Vector3f right = new org.joml.Vector3f(0.36F, 0, 0).rotate(camera.orientation);
			org.joml.Vector3f up = new org.joml.Vector3f(0, 0.36F, 0).rotate(camera.orientation);
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(STAR), (entry, consumer) -> {
				for (int k = 0; k < 5; k++) {
					double a = t * 0.3 + k * Math.PI * 2 / 5;
					float x = (float) (middle.x + Math.cos(a) * 1.7), y = (float) (middle.y + Math.sin(a * 2) * 0.12);
					float z = (float) (middle.z + Math.sin(a) * 1.7);

					for (int c = 0; c < 4; c++) {
						int sx = c == 0 || c == 3 ? -1 : 1, sy = c < 2 ? -1 : 1;
						vertex(consumer, entry, x + right.x * sx + up.x * sy, y + right.y * sx + up.y * sy,
								z + right.z * sx + up.z * sy, sx < 0 ? 0 : 1, sy < 0 ? 1 : 0, 0, 1, 0, -1, FULL_BRIGHT,
								OverlayTexture.NO_OVERLAY);
					}
				}
			});
		}
	}

	/** Monte de brasas com chamas em três camadas, tremendo. */
	private static void embers(VertexConsumer consumer, PoseStack.Pose pose, Vec3 at, float time) {
		java.util.Random random = new java.util.Random(87);
		// nasce em 4 ticks e some nos últimos 20
		float size = Math.min(1, time / 4) * Math.clamp((120 - time) / 20, 0.0F, 1.0F);

		for (int k = 0; k < 4; k++) {
			cube(consumer, pose, at.add(0, 0.01 + k * 0.006, 0), (4.9 - 0.7 * k) * size, 0.004, k * 23, 0xFF2A1512, 0xF000F0);
		}

		for (int i = 0; i < 46; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double distance = 2.6 * Math.sqrt(random.nextDouble()) * size;
			double flicker = 0.65 + 0.35 * Math.sin(time * 0.75 + i * 1.7);
			double w = (0.26 + random.nextDouble() * 0.28) * size;
			double h = (0.35 + random.nextDouble() * 0.6) * flicker * size;
			double sway = Math.sin(time * 0.45 + i) * 0.09;
			Vec3 p = at.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
			cube(consumer, pose, p, w, h * 0.55, i * 37, 0xFFE8480A, FULL_BRIGHT);
			cube(consumer, pose, p.add(sway * 0.5, h * 0.35, 0), w * 0.72, h * 0.45, i * 53, 0xFFFF8A1E, FULL_BRIGHT);
			cube(consumer, pose, p.add(sway, h * 0.7, 0), w * 0.4, h * 0.4, i * 29, 0xFFFFD34A, FULL_BRIGHT);
		}
	}

	/** Caixa girada em torno do eixo vertical; o ponto é o meio da base. */
	private static void cube(VertexConsumer consumer, PoseStack.Pose pose, Vec3 base, double width, double height,
			double degrees, int color, int light) {
		double a = Math.toRadians(degrees);
		float[] xs = new float[4];
		float[] zs = new float[4];

		for (int i = 0; i < 4; i++) {
			double c = a + Math.PI / 4 + i * Math.PI / 2;
			xs[i] = (float) (base.x + Math.cos(c) * width * 0.7071);
			zs[i] = (float) (base.z + Math.sin(c) * width * 0.7071);
		}

		float low = (float) base.y, high = (float) (base.y + height);

		for (int i = 0; i < 4; i++) {
			int j = (i + 1) % 4;
			boolean fire = light == FULL_BRIGHT; // fogo não tem lado escuro
			float nx = fire ? 0 : (float) Math.cos(a + (i + 1) * Math.PI / 2);
			float nz = fire ? 0 : (float) Math.sin(a + (i + 1) * Math.PI / 2);
			float ny = fire ? 1 : 0;
			vertex(consumer, pose, xs[i], low, zs[i], 0, 1, nx, ny, nz, color, light, OverlayTexture.NO_OVERLAY);
			vertex(consumer, pose, xs[i], high, zs[i], 0, 0, nx, ny, nz, color, light, OverlayTexture.NO_OVERLAY);
			vertex(consumer, pose, xs[j], high, zs[j], 1, 0, nx, ny, nz, color, light, OverlayTexture.NO_OVERLAY);
			vertex(consumer, pose, xs[j], low, zs[j], 1, 1, nx, ny, nz, color, light, OverlayTexture.NO_OVERLAY);
		}

		for (int side = 0; side < 2; side++) {
			for (int i = 0; i < 4; i++) {
				vertex(consumer, pose, xs[i], side == 0 ? low : high, zs[i], i == 0 || i == 3 ? 0 : 1, i < 2 ? 0 : 1, 0,
						side == 0 && light != FULL_BRIGHT ? -1 : 1, 0, color, light, OverlayTexture.NO_OVERLAY);
			}
		}
	}

	private static void emit(FerreiroModel model, float[] p, PoseStack.Pose pose, VertexConsumer consumer,
			int light, int overlay, boolean glowPass) {
		for (int q = 0; q < model.quads; q++) {
			if (glowPass && model.glow[q] == 0) {
				continue;
			}

			int i = q * 9;
			float ux = p[i + 3], uy = p[i + 4], uz = p[i + 5];
			float vx = p[i + 6], vy = p[i + 7], vz = p[i + 8];
			// normal para fora: v × u
			float nx = vy * uz - vz * uy, ny = vz * ux - vx * uz, nz = vx * uy - vy * ux;
			float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

			if (length < 1.0E-7F) {
				continue;
			}

			nx /= length;
			ny /= length;
			nz /= length;
			// o brilho vai um fio à frente da face, para não piscar
			float out = glowPass ? 0.002F : 0;
			float x = p[i] + nx * out, y = p[i + 1] + ny * out, z = p[i + 2] + nz * out;
			float u0 = model.uv[q * 4], v0 = model.uv[q * 4 + 1], u1 = model.uv[q * 4 + 2], v1 = model.uv[q * 4 + 3];
			vertex(consumer, pose, x, y, z, u0, v0, nx, ny, nz, -1, light, overlay);
			vertex(consumer, pose, x + vx, y + vy, z + vz, u0, v1, nx, ny, nz, -1, light, overlay);
			vertex(consumer, pose, x + ux + vx, y + uy + vy, z + uz + vz, u1, v1, nx, ny, nz, -1, light, overlay);
			vertex(consumer, pose, x + ux, y + uy, z + uz, u1, v0, nx, ny, nz, -1, light, overlay);
		}
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u,
			float v, float nx, float ny, float nz, int color, int light, int overlay) {
		consumer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(overlay).setLight(light)
				.setNormal(pose, nx, ny, nz);
	}

	/** Corrente: elos em cruz, alternados, numa curva com barriga. */
	private static void chain(SubmitNodeCollector collector, PoseStack stack, Vec3 from, Vec3 to, double sag,
			int light) {
		int links = Math.max(2, (int) (from.distanceTo(to) / 0.34));

		collector.submitCustomGeometry(stack, RenderTypes.entityCutout(METAL), (pose, consumer) -> {
			Vec3 last = from;

			for (int i = 1; i <= links; i++) {
				double r = i / (double) links;
				Vec3 next = from.lerp(to, r).add(0, -sag * 4 * r * (1 - r), 0);
				Vec3 along = next.subtract(last);
				Vec3 side = along.cross(new Vec3(0, 1, 0));
				side = side.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : side.normalize();
				Vec3 wide = (i % 2 == 0 ? side : along.cross(side).normalize()).scale(0.11);
				Vec3 a = last.subtract(along.scale(0.15));
				Vec3 b = next.add(along.scale(0.15));
				int color = i % 2 == 0 ? 0xFF8A8E98 : 0xFF5B5E68;
				Vec3[] corners = { a.add(wide), a.subtract(wide), b.subtract(wide), b.add(wide) };

				for (int c = 0; c < 4; c++) {
					vertex(consumer, pose, (float) corners[c].x, (float) corners[c].y, (float) corners[c].z,
							c < 2 ? 0 : 1, c == 0 || c == 3 ? 0 : 1, 0, 1, 0, color, light, OverlayTexture.NO_OVERLAY);
				}

				last = next;
			}
		});
	}
}
