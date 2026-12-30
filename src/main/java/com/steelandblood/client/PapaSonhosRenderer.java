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
import com.steelandblood.entity.PapaSonhosEntity;

public class PapaSonhosRenderer extends EntityRenderer<PapaSonhosEntity, PapaSonhosRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/papa_sonhos.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/papa_sonhos_glow.png");
	private static final Identifier GOLD = SteelAndBlood.id("textures/entity/papa_sonhos_dourado.png");
	private static final Identifier GOLD_GLOW = SteelAndBlood.id("textures/entity/papa_sonhos_dourado_glow.png");
	/** Grupos de peças do modelo: corpo, olhos, lua acesa e lua apagada. */
	private static final int BODY = 1 << 1;
	private static final int EYES = 1 << 2;
	private static final int MOON_ON = 1 << 3;
	private static final int MOON_OFF = 1 << 4;

	private static PartModel model;

	public static class State extends EntityRenderState {
		int anim;
		float time;
		float yaw;
		boolean hurt;
		/** Pose anterior e quanto ela ainda pesa, para emendar as animações. */
		int before;
		float beforeTime;
		float blend;
		boolean golden;
		int groups;
	}

	public PapaSonhosRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.7F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(PapaSonhosEntity entity, float partial) {
		return super.getBoundingBoxForCulling(entity, partial).inflate(3);
	}

	@Override
	public void extractRenderState(PapaSonhosEntity entity, State state, float partial) {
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
			state.anim = PapaSonhosEntity.DEATH;
			state.time = death;
			state.blend = 1 - Math.min(1, death / 3);
		}

		state.yaw = entity.getViewYRot(partial);
		state.hurt = entity.hurtTime > 0 || entity.deathTime > 0 && entity.deathTime < 8;
		state.golden = entity.isGolden();
		boolean blink = state.time % 22 < 2;
		boolean moon = switch (state.anim) {
			case PapaSonhosEntity.FLOAT, PapaSonhosEntity.GLIDE, PapaSonhosEntity.COVER -> true;
			// solta no chão, a lua ainda pisca antes de apagar de vez
			case PapaSonhosEntity.DEATH -> state.time < 2 || state.time > 70 && state.time < 93 && (int) (state.time * 0.8F) % 3 != 0;
			default -> false;
		};
		state.groups = death <= 0 && entity.isVanished(partial) ? blink ? 0 : EYES : BODY | EYES | (moon ? MOON_ON : MOON_OFF);
		int glow = state.golden ? 15 : 9;
		state.lightCoords = state.lightCoords & ~0xFF | Math.max(glow, state.lightCoords >> 4 & 15) << 4;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new PartModel("/sab_boss/papa_sonhos.bin.gz", PapaSonhosEntity.FILES);
		}

		PartModel m = model;
		float[] parts = m.pose(state.anim, state.time);

		if (state.blend > 0) {
			float[] before = m.pose(state.before, state.beforeTime);

			for (int i = 0; i < parts.length; i++) {
				parts[i] += (before[i] - parts[i]) * state.blend;
			}
		}

		int overlay = OverlayTexture.pack(0.0F, state.hurt);

		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(state.golden ? GOLD : TEXTURE),
				(entry, consumer) -> m.emit(parts, state.groups, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(state.golden ? GOLD_GLOW : GLOW),
				(entry, consumer) -> m.emit(parts, state.groups, entry, consumer, 0xF000F0, overlay, true));
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
