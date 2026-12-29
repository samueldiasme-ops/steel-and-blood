package com.steelandblood.client;

import java.util.List;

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
import com.steelandblood.entity.LakeShotEntity;
import com.steelandblood.entity.PlankEntity;

/** Coisas soltas do Lago Fundo: âncora no ar, bola de tinta, rolha e tábua. */
final class LakeProps {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/lago_soltos.png");
	private static final Identifier WHITE = Identifier.withDefaultNamespace("textures/block/snow.png");
	static final int ANCHOR = 0;
	static final int INK = 1;
	static final int CORK = 2;
	static final int PLANK = 3;

	private static PartModel model;

	private LakeProps() {
	}

	static void draw(PoseStack pose, SubmitNodeCollector collector, int thing, int light) {
		if (model == null) {
			model = new PartModel("/sab_boss/lago_soltos.bin.gz", List.of("anchor", "ink", "cork", "plank"));
		}

		PartModel m = model;
		float[] parts = m.pose(thing, 0);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> m.emit(parts, ~0, entry, consumer, light, OverlayTexture.NO_OVERLAY, false));
	}

	/** Corrente esticada: elos em cruz, um deitado e outro de pé. */
	static void chain(PoseStack pose, SubmitNodeCollector collector, Vec3 from, Vec3 to, int light) {
		Vec3 way = to.subtract(from);
		int links = Math.max(2, (int) (way.length() / 0.32));
		Vec3 step = way.scale(1.0 / links);
		Vec3 along = way.normalize();
		Vec3 side = Math.abs(along.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(-along.z, 0, along.x).normalize();
		Vec3 up = side.cross(along).normalize();
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (entry, consumer) -> {
			for (int i = 0; i < links; i++) {
				Vec3 a = from.add(step.scale(i - 0.12));
				Vec3 b = from.add(step.scale(i + 1.12));
				Vec3 wide = (i % 2 == 0 ? side : up).scale(0.1);
				int color = i % 2 == 0 ? 0xFF8A9098 : 0xFF6D747D;
				strip(consumer, entry, a, b, wide, color, light);
				strip(consumer, entry, b, a, wide, color, light);
			}
		});
	}

	private static void strip(VertexConsumer consumer, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 wide, int color, int light) {
		vertex(consumer, pose, a.subtract(wide), color, light);
		vertex(consumer, pose, a.add(wide), color, light);
		vertex(consumer, pose, b.add(wide), color, light);
		vertex(consumer, pose, b.subtract(wide), color, light);
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Vec3 at, int color, int light) {
		consumer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color).setUv(0.5F, 0.5F)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
	}

	static class PropState extends EntityRenderState {
		int kind;
		Vec3 offset;
		float pool;
		float time;
		float turn;
		float warning;
	}

	static class Shot extends EntityRenderer<LakeShotEntity, PropState> {
		Shot(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public PropState createRenderState() {
			return new PropState();
		}

		@Override
		protected AABB getBoundingBoxForCulling(LakeShotEntity shot, float partial) {
			return super.getBoundingBoxForCulling(shot, partial).inflate(14);
		}

		@Override
		public void extractRenderState(LakeShotEntity shot, PropState state, float partial) {
			super.extractRenderState(shot, state, partial);
			state.kind = shot.kind();
			state.time = shot.tickCount + partial;
			state.offset = shot.flight(partial) < 1 ? shot.offset(partial) : null;
			state.pool = state.kind == LakeShotEntity.INK ? shot.pool(partial) : 0;
			state.warning = state.kind == LakeShotEntity.INK && state.offset != null ? LakeShotEntity.POOL : 0;
		}

		@Override
		public void submit(PropState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
			if (state.offset != null) {
				pose.pushPose();
				pose.translate(state.offset);
				pose.rotateDegrees(Axis.YP, state.time * 24);
				pose.rotateDegrees(Axis.XP, state.time * 31);
				draw(pose, collector, state.kind == LakeShotEntity.INK ? INK : CORK, state.lightCoords);
				pose.popPose();
			}

			if (state.warning > 0) {
				Rings.dots(pose, collector, Vec3.ZERO, state.warning, state.time, 0xFFA06CFF);
			}

			if (state.pool > 0.05F) {
				Puddle.submit(pose, collector, Vec3.ZERO, state.pool, state.time * 0.2F, false);
			}

			super.submit(state, pose, collector, camera);
		}
	}

	static class Plank extends EntityRenderer<PlankEntity, PropState> {
		Plank(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public PropState createRenderState() {
			return new PropState();
		}

		@Override
		protected AABB getBoundingBoxForCulling(PlankEntity plank, float partial) {
			return super.getBoundingBoxForCulling(plank, partial).inflate(1);
		}

		@Override
		public void extractRenderState(PlankEntity plank, PropState state, float partial) {
			super.extractRenderState(plank, state, partial);
			state.turn = plank.turn(partial);
		}

		@Override
		public void submit(PropState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
			pose.pushPose();
			pose.translate(0, 0.2, 0);
			pose.rotateDegrees(Axis.YP, state.turn);
			draw(pose, collector, PLANK, state.lightCoords);
			pose.popPose();
			super.submit(state, pose, collector, camera);
		}
	}

}
