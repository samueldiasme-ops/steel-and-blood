package com.steelandblood.client;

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

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.TailorEntity;

/** Os três moradores do ateliê. O Cabideiro também é desenhado na tela de troca, girando os galhos. */
public class TailorRenderer extends EntityRenderer<TailorEntity, TailorRenderer.State> {
	private static final PartModel[] MODELS = new PartModel[3];
	private static final Identifier[] TEXTURES = new Identifier[3];
	/** Grupo dos galhos no modelo do Cabideiro; os chapéus são os grupos 1 a 5. */
	private static final int ARMS = 0b1111110;

	public static class State extends EntityRenderState {
		int kind;
		int anim;
		int before = -1;
		float time;
		float yaw;
		/** Só na tela de troca: quanto os galhos giraram. */
		float spin = Float.NaN;
	}

	public TailorRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.5F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(TailorEntity tailor, float partial) {
		return super.getBoundingBoxForCulling(tailor, partial).inflate(1.6);
	}

	@Override
	public void extractRenderState(TailorEntity tailor, State state, float partial) {
		super.extractRenderState(tailor, state, partial);
		state.kind = tailor.kind();
		state.anim = tailor.anim();
		state.time = tailor.animTime(partial);
		state.yaw = tailor.getViewYRot(partial);
		state.spin = Float.NaN;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		int kind = state.kind;

		if (MODELS[kind] == null) {
			MODELS[kind] = new PartModel("/sab_boss/" + TailorEntity.MODELS[kind] + ".bin.gz", TailorEntity.files(kind));
			TEXTURES[kind] = SteelAndBlood.id("textures/entity/" + TailorEntity.MODELS[kind] + ".png");
		}

		boolean spinning = !Float.isNaN(state.spin);
		float[] parts = MODELS[kind].pose(Math.min(state.anim, TailorEntity.files(kind).size() - 1), state.time);
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);

		if (spinning) {
			float[] still = MODELS[kind].pose(TailorEntity.WORK, 0);
			draw(kind, parts, 1, pose, collector, state.lightCoords);
			pose.rotateDegrees(Axis.YP, state.spin);
			draw(kind, still, ARMS, pose, collector, state.lightCoords);
		} else {
			draw(kind, parts, ~0, pose, collector, state.lightCoords);
		}

		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	private static void draw(int kind, float[] parts, int groups, PoseStack pose, SubmitNodeCollector collector, int light) {
		PartModel model = MODELS[kind];
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURES[kind]),
				(entry, consumer) -> model.emit(parts, groups, entry, consumer, light, OverlayTexture.NO_OVERLAY, false));
	}
}
