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
import com.steelandblood.entity.BigorninhaEntity;

/** Desenha a Bigorninha; a aliada usa olhos azuis e lenço vermelho. */
public class BigorninhaRenderer extends EntityRenderer<BigorninhaEntity, BigorninhaRenderer.State> {
	private static final List<String> NAMES = List.of("idle", "walk", "attack", "sit");
	private static final String[] LOOKS = { "bigorninha", "bigorninha_aliado" };
	private static final SabmModel[] MODELS = new SabmModel[2];

	public static class State extends EntityRenderState {
		int anim;
		float time;
		float yaw;
		boolean hurt;
		float fall;
		int look;
	}


	public BigorninhaRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.6F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(BigorninhaEntity entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		state.anim = entity.anim();
		state.time = entity.animTime(partial);
		state.fall = Fall.time(entity, partial);
		state.time -= state.fall;
		state.yaw = entity.getViewYRot(partial);
		state.hurt = entity.hurtTime > 0 || entity.deathTime > 0 && entity.deathTime < 8;
		state.look = entity.isTame() ? 1 : 0;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		String look = LOOKS[state.look];
		if (MODELS[state.look] == null) {
			MODELS[state.look] = new SabmModel("/sab_boss/" + look + "_model.bin.gz", NAMES);
		}
		SabmModel m = MODELS[state.look];
		Identifier texture = SteelAndBlood.id("textures/entity/" + look + ".png");
		Identifier shine = SteelAndBlood.id("textures/entity/" + look + "_glow.png");
		float[] points = new float[m.quads * 9];
		m.pose(state.anim, state.time, points);
		int overlay = OverlayTexture.pack(0.0F, state.hurt);

		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		Fall.apply(pose, state.fall, 0.5F);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture),
				(entry, consumer) -> m.emit(points, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(shine),
				(entry, consumer) -> m.emit(points, entry, consumer, 0xF000F0, overlay, true));
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
