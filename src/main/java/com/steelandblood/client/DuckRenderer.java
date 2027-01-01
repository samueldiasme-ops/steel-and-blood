package com.steelandblood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;

import com.steelandblood.entity.DuckEntity;

/** O patinho gigante: pisca, abre o bico quando faz quá, bate as asas e bica. */
public class DuckRenderer extends EntityRenderer<DuckEntity, DuckRenderer.State> {
	public static class State extends EntityRenderState {
		float yaw;
		float pitch;
		float quack;
		float peck;
		double time;
		boolean flaps;
		boolean hidden;
	}

	public DuckRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(DuckEntity duck, float partial) {
		return duck.getBoundingBox().inflate(6, 3, 6);
	}

	@Override
	public boolean shouldRender(DuckEntity duck, Frustum frustum, double x, double y, double z, float partial) {
		return frustum.isVisible(getBoundingBoxForCulling(duck, partial));
	}

	@Override
	public void extractRenderState(DuckEntity duck, State state, float partial) {
		super.extractRenderState(duck, state, partial);
		state.yaw = duck.getViewYRot(partial);
		state.pitch = duck.getViewXRot(partial);
		state.quack = Math.min(duck.sinceQuack(partial), BathScene.sinceQuack(partial));
		state.peck = duck.sincePeck(partial);
		state.time = duck.level().getGameTime() + (double) partial;
		state.flaps = duck.flaps();
		state.hidden = duck.isHidden();
	}

	private static float bump(float t, float from, float to) {
		return t > from && t < to ? (float) Math.sin((t - from) / (to - from) * Math.PI) : 0;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.hidden) {
			return;
		}

		int light = BathRenderer.bright(state.lightCoords);
		float open = bump(state.quack, 0, 9);
		float squash = 1 + 0.05F * bump(state.quack, 0, 10);
		// bica: levanta a cabeça e desce com força
		float nod = -14 * bump(state.peck, 0, 6) + 34 * bump(state.peck, 5, 14) - 5 * open + (float) Math.sin(state.time * 0.055) * 2;
		boolean blink = state.time % 87 < 4 || state.time % 211 < 4;
		float wing = state.flaps ? 26 + 26 * (float) Math.sin(state.time * 0.9) : 3 + 2 * (float) Math.sin(state.time * 0.06) + 22 * open;
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		pose.rotateDegrees(Axis.XP, state.pitch);
		pose.scale(DuckEntity.SCALE * squash, DuckEntity.SCALE / squash, DuckEntity.SCALE * squash);
		BathRenderer.part(BathRenderer.BODY, pose, collector, light);

		for (int side = -1; side <= 1; side += 2) {
			pose.pushPose();
			pose.translate(side * 3.17, 3.5, 0.9);
			pose.rotateDegrees(Axis.YP, side * 9);
			pose.rotateDegrees(Axis.ZP, side * (4 + wing));
			BathRenderer.part(side < 0 ? BathRenderer.WING_RIGHT : BathRenderer.WING_LEFT, pose, collector, light);
			pose.popPose();
		}

		pose.pushPose();
		pose.translate(0, 5.2, 2.8);
		pose.rotateDegrees(Axis.XP, nod);
		pose.rotateDegrees(Axis.YP, (float) Math.sin(state.time * 0.037) * 3);
		pose.translate(0, -5.2, -2.8);
		BathRenderer.part(BathRenderer.HEAD | (blink ? BathRenderer.LIDS : 0), pose, collector, light);
		pose.translate(0, 6.35, 5.0);
		pose.rotateDegrees(Axis.XP, 28 * open);
		pose.translate(0, -6.35, -5.0);
		BathRenderer.part(BathRenderer.BEAK, pose, collector, light);
		pose.popPose();
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
