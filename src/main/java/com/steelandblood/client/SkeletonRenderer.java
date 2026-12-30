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
	private static final List<String> NAMES = List.of("idle", "walk", "guard", "attack");

	public static class State extends EntityRenderState {
		int anim;
		float time;
		float yaw;
		boolean hurt;
		float fall;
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
		state.fall = Fall.time(entity, partial);
		state.time -= state.fall; // a pose congela no golpe final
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
		int overlay = OverlayTexture.pack(0.0F, state.hurt);

		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		Fall.apply(pose, state.fall, 0.7F);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> m.emit(points, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
				(entry, consumer) -> m.emit(points, entry, consumer, 0xF000F0, overlay, true));
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
