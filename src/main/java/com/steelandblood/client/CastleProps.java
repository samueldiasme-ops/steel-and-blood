package com.steelandblood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.BeachBallEntity;
import com.steelandblood.entity.CastleEntity;
import com.steelandblood.entity.CastlePropEntity;

/** Bola, ouriço, balde, torres que caem e o castelinho do fim. */
final class CastleProps {
	private CastleProps() {
	}

	private static void draw(PoseStack pose, SubmitNodeCollector collector, int thing, int light) {
		CastleRenderer.draw(CastleRenderer.model(5), "castelo_soltos", thing, 0, -1, 0, 0, ~0, pose, collector, light, OverlayTexture.NO_OVERLAY);
	}

	static class PropState extends EntityRenderState {
		int kind;
		Vec3 offset;
		float time;
		float landed;
		float rattle;
		float yaw;
		float flight;
	}

	static class Ball extends EntityRenderer<BeachBallEntity, PropState> {
		Ball(EntityRendererProvider.Context context) {
			super(context);
			shadowRadius = 1;
		}

		@Override
		public PropState createRenderState() {
			return new PropState();
		}

		@Override
		public void extractRenderState(BeachBallEntity ball, PropState state, float partial) {
			super.extractRenderState(ball, state, partial);
			state.kind = ball.isSpiky() ? CastlePropEntity.URCHIN : CastlePropEntity.BALL;
			state.time = ball.tickCount + partial;
		}

		@Override
		public void submit(PropState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
			pose.pushPose();
			pose.translate(0, BeachBallEntity.RADIUS, 0);
			pose.rotateDegrees(Axis.XP, state.time * 19);
			pose.rotateDegrees(Axis.YP, state.time * 7);
			pose.scale(1.05F, 1.05F, 1.05F);
			draw(pose, collector, state.kind, state.lightCoords & ~0xFF | 0xD0);
			pose.popPose();
			super.submit(state, pose, collector, camera);
		}
	}

	static class Prop extends EntityRenderer<CastlePropEntity, PropState> {
		Prop(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public PropState createRenderState() {
			return new PropState();
		}

		@Override
		protected AABB getBoundingBoxForCulling(CastlePropEntity prop, float partial) {
			return super.getBoundingBoxForCulling(prop, partial).inflate(prop.kind() == CastlePropEntity.MINI ? 3 : 26);
		}

		@Override
		public void extractRenderState(CastlePropEntity prop, PropState state, float partial) {
			super.extractRenderState(prop, state, partial);
			state.kind = prop.kind();
			state.time = prop.tickCount + partial;
			state.flight = prop.flight(partial);
			state.offset = state.flight < 1 ? prop.offset(partial) : Vec3.ZERO;
			state.landed = state.flight < 1 ? -1 : prop.landed(partial);
			state.rattle = prop.rattle(partial);
			state.yaw = prop.getYRot();
		}

		@Override
		public void submit(PropState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
			pose.pushPose();

			switch (state.kind) {
				case CastlePropEntity.TOWER -> {
					if (state.flight < 1) {
						Rings.dots(pose, collector, new Vec3(0, 0.05, 0), (float) CastlePropEntity.TOWER_RADIUS, state.time * 2, 0xFFFF5A3A);
						pose.translate(state.offset);
						pose.rotateDegrees(Axis.YP, state.time * 14);
						pose.rotateDegrees(Axis.ZP, (float) Math.sin(state.time * 0.5) * 12);
					} else {
						// fica enterrada, torta, e afunda no fim
						float sink = Math.max(0, state.landed - 70) / 20;
						pose.translate(0, -0.25 - sink * 2.6, 0);
						pose.rotateDegrees(Axis.YP, getTurn(state));
						pose.rotateDegrees(Axis.ZP, 9);
					}

					pose.scale(1.25F, 1.25F, 1.25F);
				}
				case CastlePropEntity.BUCKET -> {
					if (state.flight < 1) {
						Rings.dots(pose, collector, new Vec3(0, 0.05, 0), 1.7F, state.time * 2, 0xFFFF5A3A);
						pose.translate(state.offset);
						pose.rotateDegrees(Axis.YP, -state.yaw);
						pose.rotateDegrees(Axis.XP, -180 * (1 - state.flight));
					} else {
						pose.rotateDegrees(Axis.YP, -state.yaw);
						pose.rotateDegrees(Axis.ZP, state.rattle);
					}

					pose.scale(1.3F, 1.3F, 1.3F);
				}
				default -> {
					float grown = Math.min(1, state.time / 16);
					pose.translate(0, -2.2 * (1 - grown) * (1 - grown), 0);
					pose.rotateDegrees(Axis.YP, -state.yaw);
					pose.scale(CastleEntity.SCALE, CastleEntity.SCALE, CastleEntity.SCALE);
				}
			}

			draw(pose, collector, state.kind, state.lightCoords);
			pose.popPose();
			super.submit(state, pose, collector, camera);
		}

		private static float getTurn(PropState state) {
			return (float) (state.x * 57 + state.z * 31) % 360;
		}
	}
}
