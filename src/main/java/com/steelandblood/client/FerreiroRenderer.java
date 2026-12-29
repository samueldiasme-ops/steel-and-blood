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
	private static final int FULL_BRIGHT = 0xF000F0;

	public static class State extends EntityRenderState {
		BossAnim anim = BossAnim.IDLE;
		float animTime;
		float yaw;
		boolean hurt;
		/** Pontas das correntes, relativas ao chefe; nulas quando não há. */
		Vec3 anchorChain;
		Vec3 pullChain;
	}

	public FerreiroRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 1.3F;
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
		Vec3 position = boss.getPosition(partial);
		state.anchorChain = boss.isChained() && !boss.anchor().equals(net.minecraft.core.BlockPos.ZERO)
				? Vec3.atBottomCenterOf(boss.anchor()).add(0, 2.6, 0).subtract(position)
				: null;
		Entity pulled = boss.pulledId() == 0 ? null : boss.level().getEntity(boss.pulledId());
		float t = state.animTime;
		state.pullChain = null;

		if (pulled != null && boss.anim() == BossAnim.PULL && t >= 18 && t < 52) {
			Vec3 hand = new Vec3(-1.6, 2.0, 1.0).yRot(-state.yaw * (float) Math.PI / 180);
			Vec3 end = pulled.getPosition(partial).add(0, 1, 0).subtract(position);
			state.pullChain = hand.lerp(end, Math.min(1, (t - 18) / 8.0F));
		}
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		FerreiroModel model = FerreiroModel.get();
		float[] points = new float[model.quads * 9];
		float turn = model.pose(state.anim, state.animTime, points);
		int overlay = OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(state.hurt));

		pose.pushPose();
		pose.rotateDegrees(Axis.YP, turn - state.yaw);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> emit(model, points, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
				(entry, consumer) -> emit(model, points, entry, consumer, FULL_BRIGHT, overlay, true));
		pose.popPose();

		if (state.anchorChain != null) {
			Vec3 back = new Vec3(0, 1.9, -0.7).yRot(-state.yaw * (float) Math.PI / 180);
			chain(collector, pose, state.anchorChain, back, 0.9, state.lightCoords);
		}

		if (state.pullChain != null) {
			Vec3 hand = new Vec3(-1.6, 2.0, 1.0).yRot(-state.yaw * (float) Math.PI / 180);
			chain(collector, pose, hand, state.pullChain, 0.25, state.lightCoords);
		}

		super.submit(state, pose, collector, camera);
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
