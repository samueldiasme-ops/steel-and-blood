package com.steelandblood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.CogEntity;

/** Engrenagem de pé no apoio, girando devagar, ou tombada no chão. */
public class CogRenderer extends EntityRenderer<CogEntity, CogRenderer.State> {
	public static class State extends EntityRenderState {
		int kind;
		boolean home;
		Vec3 flight = Vec3.ZERO;
	}

	public CogRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.5F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(CogEntity cog, State state, float partial) {
		super.extractRenderState(cog, state, partial);
		state.kind = cog.kind();
		state.home = cog.isHome();
		state.flight = cog.flight(partial);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float radius = (CogLayer.RADIUS[state.kind] + 1.2F) / 17.8F;
		pose.pushPose();
		pose.translate(state.flight);

		if (state.home) {
			pose.translate(0, radius + 0.04F * (float) Math.sin(state.ageInTicks * 0.06), 0);
			pose.rotateDegrees(Axis.YP, state.ageInTicks * 1.1F);
		} else if (state.flight != Vec3.ZERO) {
			pose.translate(0, radius * 0.7F, 0);
			pose.rotateDegrees(Axis.YP, state.kind * 70);
			pose.rotateDegrees(Axis.XP, state.ageInTicks * 38);
		} else {
			// encostada em si mesma: um lado dos dentes levanta do chão
			float tilt = 68;
			pose.rotateDegrees(Axis.YP, state.kind * 70);
			pose.translate(0, radius * (float) Math.cos(Math.toRadians(tilt)) + 0.04F, 0);
			pose.rotateDegrees(Axis.XP, tilt);
		}

		CogLayer.emit(1 << state.kind, pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
