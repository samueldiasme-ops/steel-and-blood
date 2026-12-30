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
import com.steelandblood.entity.BigorninhaEntity;

/** Desenha a Bigorninha; a aliada usa olhos azuis e lenço vermelho. */
public class BigorninhaRenderer extends EntityRenderer<BigorninhaEntity, BigorninhaRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/bigorninha.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/bigorninha_glow.png");
	/** Grupos de peças: 1 ferro, 6 brasa, 7 labaredas, 8 apagado; 2 e 5 só na selvagem, 3 e 4 só na aliada. */
	private static final int BOTH = 1 << 1 | 1 << 6 | 1 << 7 | 1 << 8;
	private static final int WILD = BOTH | 1 << 2 | 1 << 5;
	private static final int ALLY = BOTH | 1 << 3 | 1 << 4;

	private static PartModel model;

	public static class State extends EntityRenderState {
		int anim;
		float time;
		float yaw;
		boolean hurt;
		boolean ally;
		/** Pose anterior e quanto ela ainda pesa, para emendar as animações. */
		int before;
		float beforeTime;
		float blend;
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
	protected AABB getBoundingBoxForCulling(BigorninhaEntity entity, float partial) {
		return super.getBoundingBoxForCulling(entity, partial).inflate(entity.anim() == BigorninhaEntity.BREATH ? 4 : 2);
	}

	@Override
	public void extractRenderState(BigorninhaEntity entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		state.anim = entity.anim();
		state.time = entity.animTime(partial);
		state.before = entity.previousAnim();
		state.beforeTime = entity.previousTime();
		state.blend = 1 - Math.min(1, state.time / 4);
		float death = Fall.time(entity, partial);

		if (death > 0) {
			state.before = state.anim;
			state.beforeTime = state.time - death;
			state.anim = BigorninhaEntity.DEATH;
			state.time = death;
			state.blend = 1 - Math.min(1, death / 3);
		}

		state.yaw = entity.getViewYRot(partial);
		state.hurt = entity.hurtTime > 0 || entity.deathTime > 0 && entity.deathTime < 8;
		state.ally = entity.isTame();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new PartModel("/sab_boss/bigorninha.bin.gz", BigorninhaEntity.FILES);
		}

		PartModel m = model;
		float[] parts = m.pose(state.anim, state.time);

		if (state.blend > 0) {
			float[] before = m.pose(state.before, state.beforeTime);

			for (int i = 0; i < parts.length; i++) {
				parts[i] += (before[i] - parts[i]) * state.blend;
			}
		}

		int groups = state.ally ? ALLY : WILD;
		int overlay = OverlayTexture.pack(0.0F, state.hurt);
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> m.emit(parts, groups, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
				(entry, consumer) -> m.emit(parts, groups, entry, consumer, 0xF000F0, overlay, true));
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
