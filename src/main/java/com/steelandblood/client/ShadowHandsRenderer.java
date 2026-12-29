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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.ShadowHandsEntity;

public class ShadowHandsRenderer extends EntityRenderer<ShadowHandsEntity, ShadowHandsRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/maos.png");

	private static PartModel model;

	public static class State extends EntityRenderState {
		float time;
		float yaw;
		boolean grab;
	}

	public ShadowHandsRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(ShadowHandsEntity entity, float partial) {
		return super.getBoundingBoxForCulling(entity, partial).inflate(3);
	}

	@Override
	public void extractRenderState(ShadowHandsEntity entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		state.time = entity.tickCount + partial;
		state.yaw = entity.getYRot();
		state.grab = entity.isGrabbing();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new PartModel("/sab_boss/maos.bin.gz", List.of("miss", "grab"));
		}

		float out = state.time - ShadowHandsEntity.WARNING;
		float end = state.grab ? 32 : 13;
		float radius = 1.45F * Math.min(1, state.time / 7) * Math.clamp((end - out) / 4, 0.0F, 1.0F);

		if (radius > 0.05F) {
			Puddle.submit(pose, collector, Vec3.ZERO, radius, state.time, true);
		}

		if (out >= 0) {
			PartModel m = model;
			float[] parts = m.pose(state.grab ? 1 : 0, out);
			int light = state.lightCoords & ~0xFF | Math.max(9, state.lightCoords >> 4 & 15) << 4;
			pose.pushPose();
			pose.rotateDegrees(Axis.YP, -state.yaw);
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
					(entry, consumer) -> m.emit(parts, ~0, entry, consumer, light, OverlayTexture.NO_OVERLAY, false));
			pose.popPose();
		}

		super.submit(state, pose, collector, camera);
	}
}
