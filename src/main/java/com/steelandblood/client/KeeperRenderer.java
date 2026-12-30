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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.KeeperEntity;

public class KeeperRenderer extends EntityRenderer<KeeperEntity, KeeperRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/faroleiro.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/faroleiro_glow.png");
	/** Grupos de peças: corpo, luz acesa, lâmpada apagada e âncora. */
	private static final int BODY = 1;
	private static final int LIGHT_ON = 1 << 1;
	private static final int LIGHT_OFF = 1 << 2;
	private static final int ANCHOR = 1 << 3;
	private static final int RAYS = 12;

	private static PartModel model;

	public static class State extends EntityRenderState {
		int anim;
		float time;
		float yaw;
		boolean hurt;
		int groups;
		/** Lanterna e pontas do facho, relativas ao Faroleiro. */
		Vec3 lamp;
		final Vec3[] beam = new Vec3[RAYS + 1];
		float glow;
		/** Âncora no ar. */
		Vec3 hand;
		Vec3 anchor;
	}

	public KeeperRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 1.4F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(KeeperEntity keeper, float partial) {
		return super.getBoundingBoxForCulling(keeper, partial).inflate(18);
	}

	@Override
	public void extractRenderState(KeeperEntity keeper, State state, float partial) {
		super.extractRenderState(keeper, state, partial);
		state.anim = keeper.animId();
		float t = keeper.animTime(partial);
		state.time = t;
		state.yaw = keeper.getViewYRot(partial);
		state.hurt = keeper.hurtTime > 0 && state.anim != KeeperEntity.DEATH;
		boolean on = keeper.isLit();

		if (state.anim == KeeperEntity.WAKE) {
			on = t > 9 || (int) t % 3 == 0;
		} else if (state.anim == KeeperEntity.DEATH) {
			on = t < 22 && (int) (t * 0.7F) % 3 != 1;
		}

		state.groups = BODY | ANCHOR | (on ? LIGHT_ON : LIGHT_OFF);
		int light = Math.max(on ? 10 : 6, state.lightCoords >> 4 & 15);
		state.lightCoords = state.lightCoords & ~0xFF | light << 4;
		beam(keeper, state, t, partial);
		state.anchor = null;

		if (state.anim == KeeperEntity.HOLD) {
			float yaw = state.yaw * Mth.DEG_TO_RAD;
			state.hand = new Vec3(-1.24, 3.3, 2.5).scale(KeeperEntity.SCALE).yRot(-yaw);
			float reach = t < KeeperEntity.THROW_OUT ? t / KeeperEntity.THROW_OUT
					: 1 - 0.9F * Math.clamp((t - KeeperEntity.THROW_BACK) / (KeeperEntity.THROW_END - KeeperEntity.THROW_BACK), 0.0F, 1.0F);
			state.anchor = state.hand.lerp(keeper.land().subtract(keeper.getPosition(partial)), reach);
		}
	}

	/** Cada raio do facho para na primeira pedra. */
	private static void beam(KeeperEntity keeper, State state, float t, float partial) {
		state.glow = state.anim != KeeperEntity.BEAM ? 0
				: Math.clamp(Math.min((t - 4) / 8, (KeeperEntity.BEAM_TICKS - 4 - t) / 8), 0.0F, 1.0F);

		if (state.glow <= 0) {
			return;
		}

		Vec3 at = keeper.getPosition(partial);
		state.lamp = new Vec3(0, 4.75, 0.6).scale(KeeperEntity.SCALE).yRot(-state.yaw * Mth.DEG_TO_RAD);
		Vec3 from = at.add(state.lamp);

		for (int i = 0; i <= RAYS; i++) {
			float angle = (state.yaw - KeeperEntity.BEAM_WIDTH + 2 * KeeperEntity.BEAM_WIDTH * i / RAYS) * Mth.DEG_TO_RAD;
			Vec3 to = at.add(-Mth.sin(angle) * KeeperEntity.BEAM_REACH, 0.06, Mth.cos(angle) * KeeperEntity.BEAM_REACH);
			BlockHitResult hit = keeper.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, keeper));
			state.beam[i] = (hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().add(0, 0.05, 0) : to).subtract(at);
		}
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new PartModel("/sab_boss/faroleiro.bin.gz", KeeperEntity.FILES);
		}

		PartModel m = model;
		float[] parts = m.pose(state.anim, state.time);
		int overlay = OverlayTexture.pack(0.0F, state.hurt);
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		pose.scale(KeeperEntity.SCALE, KeeperEntity.SCALE, KeeperEntity.SCALE);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> m.emit(parts, state.groups, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
				(entry, consumer) -> m.emit(parts, state.groups, entry, consumer, 0xF000F0, overlay, true));
		pose.popPose();

		if (state.glow > 0) {
			light(state, pose, collector);
		}

		if (state.anchor != null) {
			anchor(state, pose, collector);
		}

		super.submit(state, pose, collector, camera);
	}

	/** O facho: um leque de luz da lanterna até o chão, mais forte no meio. */
	private static void light(State state, PoseStack pose, SubmitNodeCollector collector) {
		collector.submitCustomGeometry(pose, RenderTypes.lightning(), (entry, consumer) -> {
			for (int i = 0; i < RAYS; i++) {
				float middle = 1 - Math.abs(i + 0.5F - RAYS / 2.0F) / (RAYS / 2.0F);
				int near = (int) (state.glow * (70 + 80 * middle));
				int far = (int) (state.glow * (26 + 44 * middle));

				// dos dois lados, para aparecer de qualquer ângulo
				for (int side = 0; side < 2; side++) {
					Vec3 a = state.beam[side == 0 ? i : i + 1];
					Vec3 b = state.beam[side == 0 ? i + 1 : i];
					ray(consumer, entry, state.lamp, near);
					ray(consumer, entry, a, far);
					ray(consumer, entry, b, far);
					ray(consumer, entry, state.lamp, near);
				}
			}
		});
	}

	private static void ray(VertexConsumer consumer, PoseStack.Pose pose, Vec3 at, int alpha) {
		consumer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(255, 226, 130, alpha);
	}

	private static void anchor(State state, PoseStack pose, SubmitNodeCollector collector) {
		Vec3 way = state.anchor.subtract(state.hand);
		double flat = way.horizontalDistance();
		float yaw = (float) (Mth.atan2(way.x, way.z) * Mth.RAD_TO_DEG);
		float pitch = (float) (Mth.atan2(way.y, flat) * Mth.RAD_TO_DEG);
		pose.pushPose();
		pose.translate(state.anchor);
		pose.rotateDegrees(Axis.YP, yaw);
		pose.rotateDegrees(Axis.XP, -90 - pitch);
		pose.scale(1.1F, 1.1F, 1.1F);
		LakeProps.draw(pose, collector, LakeProps.ANCHOR, state.lightCoords);
		pose.popPose();
		Vec3 ring = state.anchor.subtract(way.normalize().scale(2.8));

		if (way.length() > 3.2) {
			LakeProps.chain(pose, collector, state.hand, ring, state.lightCoords);
		}
	}

}
