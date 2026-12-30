package com.steelandblood.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.SkeletonGuardEntity;

/** Desenha o Esqueleto Guarda a partir das animações gravadas quadro a quadro. */
public class SkeletonRenderer extends EntityRenderer<SkeletonGuardEntity, SkeletonRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/esqueleto.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/esqueleto_glow.png");
	private static final List<String> NAMES = List.of("idle", "walk", "guard", "attack", "bash", "alert", "death");

	public static class State extends EntityRenderState {
		int anim;
		float time;
		float yaw;
		boolean hurt;
		/** Pose anterior e quanto ela ainda pesa, para emendar as animações. */
		int before;
		float beforeTime;
		float blend;
	}

	private static SabmModel model;

	public SkeletonRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.8F;
	}

	@Override
	protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(SkeletonGuardEntity entity, float partial) {
		return super.getBoundingBoxForCulling(entity, partial).inflate(entity.deathTime > 0 ? 5 : 0.5);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SkeletonGuardEntity entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		state.anim = entity.anim();
		state.time = entity.animTime(partial);
		state.before = entity.previousAnim();
		state.beforeTime = entity.previousTime();
		state.blend = 1 - Math.min(1, state.time / 4);
		float death = Fall.time(entity, partial);

		if (death > 0) {
			// os ossos começam a cair da pose em que ele estava
			state.before = state.anim;
			state.beforeTime = state.time - death;
			state.anim = SkeletonGuardEntity.DEATH;
			state.time = death;
			state.blend = 1 - Math.min(1, death / 3);
		}

		state.yaw = entity.getViewYRot(partial);
		state.hurt = entity.hurtTime > 0 || entity.deathTime > 0 && entity.deathTime < 8;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new SabmModel("/sab_boss/esqueleto_model.bin.gz", NAMES);
		}
		SabmModel m = model;
		float[] points = new float[m.quads * 9];
		m.pose(state.anim, state.time, points);

		if (state.blend > 0) {
			float[] before = new float[points.length];
			m.pose(state.before, state.beforeTime, before);

			for (int i = 0; i < points.length; i++) {
				points[i] += (before[i] - points[i]) * state.blend;
			}
		}

		int overlay = OverlayTexture.pack(0.0F, state.hurt);

		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> m.emit(points, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
				(entry, consumer) -> m.emit(points, entry, consumer, 0xF000F0, overlay, true));
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
