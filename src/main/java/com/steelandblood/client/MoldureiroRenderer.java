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

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.MoldureiroEntity;

public class MoldureiroRenderer extends EntityRenderer<MoldureiroEntity, MoldureiroRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/moldureiro.png");
	/** Grupos do modelo: corpo, boca (fechada, meio aberta, aberta), piscando, pincel e quadro. */
	private static final int BODY = 1 << 1;
	private static final int MOUTH = 2;
	private static final int BLINK = 1 << 5;
	private static final int BRUSH = 1 << 6;
	private static final int PAINTING = 1 << 7;
	private static final int[] SPEECH = { 2, 1, 0, 1, 2, 2, 0, 1, 0, 1, 2, 0 };

	private static PartModel model;

	public static class State extends EntityRenderState {
		int anim;
		float time;
		float yaw;
		int groups;
	}

	public MoldureiroRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.5F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(MoldureiroEntity entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		state.anim = entity.anim();
		state.time = entity.animTime(partial);
		state.yaw = entity.getViewYRot(partial);
		int mouth = state.anim == MoldureiroEntity.TALK && entity.tickCount % 90 < 74 ? SPEECH[entity.tickCount / 2 % SPEECH.length]
				: state.anim == MoldureiroEntity.GIVE && state.time > 44 && state.time < 60 ? 2 : 0;
		state.groups = BODY | (entity.tickCount % 71 < 3 ? BLINK : 1 << MOUTH + mouth)
				| (state.anim == MoldureiroEntity.GIVE && state.time > 40 ? PAINTING : BRUSH);

		// depois que o quadro sai da mão dele, a mão fica vazia
		if (state.anim == MoldureiroEntity.GIVE && state.time > 72) {
			state.groups &= ~PAINTING;
		}
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new PartModel("/sab_boss/moldureiro.bin.gz", MoldureiroEntity.FILES);
		}

		PartModel m = model;
		float[] parts = m.pose(state.anim, state.time);
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (entry, consumer) -> m.emit(parts,
				state.groups, entry, consumer, state.lightCoords, OverlayTexture.NO_OVERLAY, false));
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
