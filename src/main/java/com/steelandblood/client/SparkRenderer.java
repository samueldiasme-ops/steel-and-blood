package com.steelandblood.client;

import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.SparkEntity;

/** O raio em ziguezague, que treme e vai afinando. */
public class SparkRenderer extends EntityRenderer<SparkEntity, SparkRenderer.State> {
	public static class State extends EntityRenderState {
		Vec3 end = Vec3.ZERO;
		float width;
		float life;
		int seed;
	}

	public SparkRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(SparkEntity entity, float partial) {
		return super.getBoundingBoxForCulling(entity, partial).expandTowards(entity.end()).inflate(1);
	}

	@Override
	public void extractRenderState(SparkEntity entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		state.end = entity.end();
		state.width = entity.width();
		state.life = Math.min(1, (entity.tickCount + partial) / (SparkEntity.LIFE + 1));
		state.seed = entity.getId() * 31 + entity.tickCount / 2;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, pose, collector, camera);
		double length = state.end.length();

		if (length < 0.1 || state.life >= 1) {
			return;
		}

		float fade = 1 - state.life * state.life;
		int steps = Math.max(3, (int) (length / 1.1));
		double wobble = Math.min(1.1, length * 0.09);

		collector.submitCustomGeometry(pose, RenderTypes.lightning(), (entry, consumer) -> {
			for (float wide : new float[] { state.width * 2.4F, state.width }) {
				Random random = new Random(state.seed);
				Vec3 at = Vec3.ZERO;

				for (int i = 1; i <= steps; i++) {
					double off = i == steps ? 0 : wobble;
					Vec3 next = state.end.scale(i / (double) steps).add((random.nextDouble() - 0.5) * 2 * off,
							(random.nextDouble() - 0.5) * off, (random.nextDouble() - 0.5) * 2 * off);
					int alpha = (int) ((wide > state.width ? 90 : 240) * fade);
					beam(consumer, entry, at, next, wide * fade, alpha);
					at = next;
				}
			}
		});
	}

	/** Duas fitas cruzadas, vistas dos dois lados, atravessadas ao caminho do raio. */
	private static void beam(VertexConsumer consumer, PoseStack.Pose pose, Vec3 a, Vec3 b, float wide, int alpha) {
		Vec3 way = b.subtract(a).normalize();
		Vec3 side = way.cross(Math.abs(way.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(wide);
		Vec3 other = way.cross(side.normalize()).normalize().scale(wide);

		for (Vec3 offset : new Vec3[] { side, side.scale(-1), other, other.scale(-1) }) {
			point(consumer, pose, a.subtract(offset), alpha);
			point(consumer, pose, a.add(offset), alpha);
			point(consumer, pose, b.add(offset), alpha);
			point(consumer, pose, b.subtract(offset), alpha);
		}
	}

	private static void point(VertexConsumer consumer, PoseStack.Pose pose, Vec3 at, int alpha) {
		consumer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(190, 240, 255, alpha);
	}
}
