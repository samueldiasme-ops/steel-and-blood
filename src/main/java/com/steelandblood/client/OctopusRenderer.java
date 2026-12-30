package com.steelandblood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import com.steelandblood.entity.OctoAnim;
import com.steelandblood.entity.OctopusEntity;

public class OctopusRenderer extends EntityRenderer<OctopusEntity, OctopusRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/polvo.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/polvo_glow.png");
	private static final Identifier WHITE = Identifier.withDefaultNamespace("textures/block/snow.png");
	/** Grupos de peças: corpo, grelha na cabeça e grelha caída na água. */
	private static final int BODY = 1;
	private static final int HAT = 1 << 1;
	private static final int FALLEN = 1 << 2;

	private static PartModel model;

	public static class State extends EntityRenderState {
		OctoAnim anim = OctoAnim.SLEEP;
		float time;
		float yaw;
		boolean hurt;
		int groups;
		Vec3 shadow;
		float shadowSize;
		float wave;
	}

	public OctopusRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(OctopusEntity boss, float partial) {
		return super.getBoundingBoxForCulling(boss, partial).inflate(26);
	}

	@Override
	public void extractRenderState(OctopusEntity boss, State state, float partial) {
		super.extractRenderState(boss, state, partial);
		state.anim = boss.anim();
		float t = boss.animTime(partial);
		state.time = t;
		state.yaw = boss.getViewYRot(partial);
		state.hurt = boss.hurtTime > 0 && state.anim != OctoAnim.DEATH;
		state.groups = BODY | (switch (state.anim) {
			case HALF -> HAT | (t >= OctoAnim.HALF_SNAP ? FALLEN : 0);
			case DEATH -> FALLEN;
			default -> boss.isSecondPhase() ? FALLEN : HAT;
		});
		state.lightCoords = state.lightCoords & ~0xFF | Math.max(9, state.lightCoords >> 4 & 15) << 4;
		state.shadow = null;

		if (state.anim.isBoat() && t < OctoAnim.BOAT_HIT) {
			state.shadow = boss.land().subtract(boss.getPosition(partial)).add(0, 0.02, 0);
			state.shadowSize = Math.min(1, t / 9) * 3.4F;
		}

		state.wave = state.anim == OctoAnim.WAVE && t >= OctoAnim.WAVE_HIT ? OctoAnim.waveRadius(t) : 0;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new PartModel("/sab_boss/polvo.bin.gz", OctoAnim.FILES);
		}

		PartModel m = model;
		float[] parts = m.pose(state.anim.ordinal(), state.time);
		int overlay = OverlayTexture.pack(0.0F, state.hurt);
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		pose.scale(OctopusEntity.SCALE, OctopusEntity.SCALE, OctopusEntity.SCALE);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> m.emit(parts, state.groups, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
				(entry, consumer) -> m.emit(parts, state.groups, entry, consumer, 0xF000F0, overlay, true));
		pose.popPose();

		if (state.shadow != null) {
			shade(pose, collector, state.shadow, state.shadowSize);
		}

		if (state.wave > 0 && state.wave < 23.4F) {
			wave(pose, collector, state.wave, state.lightCoords);
		}

		super.submit(state, pose, collector, camera);
	}

	/** Sombra do barco na água: escura no meio e sumindo na borda. */
	private static void shade(PoseStack pose, SubmitNodeCollector collector, Vec3 at, float radius) {
		pose.pushPose();
		pose.translate(at);
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(WHITE), (entry, consumer) -> {
			int sides = 24;

			for (int i = 0; i < sides; i++) {
				double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
				slope(consumer, entry, a, b, 0, 0, radius * 0.7F, 0, 0xD0051820, 0xF000F0);
				vertex(consumer, entry, a, radius * 0.7F, 0, 0xD0051820, 0xF000F0);
				vertex(consumer, entry, a, radius, 0, 0x90051820, 0xF000F0);
				vertex(consumer, entry, b, radius, 0, 0x90051820, 0xF000F0);
				vertex(consumer, entry, b, radius * 0.7F, 0, 0xD0051820, 0xF000F0);
			}
		});
		pose.popPose();
	}

	/** O anel da onda, com a crista branca. */
	private static void wave(PoseStack pose, SubmitNodeCollector collector, float radius, int light) {
		float height = 0.95F * Math.min(1, (24 - radius) / 5);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (entry, consumer) -> {
			int sides = 72;

			for (int i = 0; i < sides; i++) {
				double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
				float h = height * (i % 2 == 0 ? 1 : 0.84F);
				slope(consumer, entry, a, b, radius + 0.9F, -0.1F, radius, h, 0xFF4FA7BC, light);
				slope(consumer, entry, a, b, radius, h, radius - 0.3F, h + 0.06F, 0xFFE8FBFB, light);
				slope(consumer, entry, a, b, radius - 0.3F, h + 0.06F, radius - 1.1F, -0.1F, 0xFF2F7F98, light);
			}
		});
	}

	private static void slope(VertexConsumer consumer, PoseStack.Pose pose, double a, double b, float r0, float y0, float r1,
			float y1, int color, int light) {
		vertex(consumer, pose, a, r0, y0, color, light);
		vertex(consumer, pose, a, r1, y1, color, light);
		vertex(consumer, pose, b, r1, y1, color, light);
		vertex(consumer, pose, b, r0, y0, color, light);
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, double angle, float radius, float y, int color,
			int light) {
		consumer.addVertex(pose, (float) Math.cos(angle) * radius, y, (float) Math.sin(angle) * radius).setColor(color)
				.setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
	}
}
