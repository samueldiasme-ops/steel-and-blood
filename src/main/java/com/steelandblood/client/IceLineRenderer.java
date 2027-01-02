package com.steelandblood.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.IceLineEntity;

/** O risco aceso no gelo e as lascas que saem dele. */
public class IceLineRenderer extends EntityRenderer<IceLineEntity, IceLineRenderer.State> {
	public static class State extends EntityRenderState {
		Vec3 way = Vec3.ZERO;
		float time;
		int arm;
		boolean bursts;
		int seed;
	}

	public IceLineRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(IceLineEntity line, float partial) {
		return new AABB(line.position(), line.position().add(line.way())).inflate(3);
	}

	/** O risco é comprido e a entidade é um pontinho: aqui vale o risco inteiro. */
	@Override
	public boolean shouldRender(IceLineEntity line, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z, float partial) {
		return frustum.isVisible(getBoundingBoxForCulling(line, partial));
	}

	@Override
	public void extractRenderState(IceLineEntity line, State state, float partial) {
		super.extractRenderState(line, state, partial);
		state.way = line.way();
		state.time = line.tickCount + partial;
		state.arm = line.arm();
		state.bursts = line.bursts();
		state.seed = line.getId();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		double length = state.way.length();

		if (length > 0.3) {
			Vec3 along = state.way.scale(1 / length);
			Vec3 side = new Vec3(-along.z, 0, along.x);
			float age = state.time - state.arm;

			if (age < 2) {
				// perto de estourar, o risco pisca cada vez mais largo
				float near = state.bursts ? Math.clamp(1 + age / 14, 0.0F, 1.0F) : 0;
				float wide = 0.07F + near * (0.1F + 0.12F * Math.abs(Mth.sin(state.time * 0.9F)));
				double reach = length * Math.min(1, state.time / 7);
				int halo = state.bursts ? 0x609DF4FF : 0x40BFE6FF;
				collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(Flat.WHITE), (entry, consumer) -> {
					strip(consumer, entry, along, side, reach, state.bursts ? IceLineEntity.WIDE : 0.5, 0.03, halo);
					strip(consumer, entry, along, side, reach, wide, 0.05, 0xFFE8FDFF);
				});
			}

			if (state.bursts && age > 0) {
				int light = state.lightCoords & ~0xFF | 0xC0;
				Ice.solid(pose, collector, (entry, consumer) -> {
					int count = (int) (length * 1.7);

					for (int k = 0; k < count; k++) {
						double u = (k + 0.5) / count;
						float t = age - (float) u * 3;
						float grown = Math.clamp(t / 2.6F, 0, 1) * Math.clamp((IceLineEntity.SPIKES - age) / 6, 0, 1);
						double a = Math.sin(k * 12.9 + state.seed) * 43758.5, b = Math.sin(k * 78.2 + state.seed) * 24634.6;
						a -= Math.floor(a);
						b -= Math.floor(b);
						Vec3 at = along.scale(u * length).add(side.scale((a - 0.5) * 0.9)).add(0, -0.2, 0);
						Vec3 way = new Vec3(0, 1, 0).add(side.scale((a - 0.5) * 1.1)).add(along.scale((b - 0.5) * 0.9));
						Ice.shard(consumer, entry, k, at, way, (1.2F + 1.3F * (float) b) * grown, 1.5F, light);
					}
				});
			}
		}

		super.submit(state, pose, collector, camera);
	}

	private static void strip(com.mojang.blaze3d.vertex.VertexConsumer consumer, PoseStack.Pose pose, Vec3 along, Vec3 side, double length, double wide,
			double y, int color) {
		Vec3 end = along.scale(length), half = side.scale(wide);
		Flat.vertex(consumer, pose, -half.x, y, -half.z, color, Flat.BRIGHT);
		Flat.vertex(consumer, pose, half.x, y, half.z, color, Flat.BRIGHT);
		Flat.vertex(consumer, pose, end.x + half.x, y, end.z + half.z, color, Flat.BRIGHT);
		Flat.vertex(consumer, pose, end.x - half.x, y, end.z - half.z, color, Flat.BRIGHT);
	}
}
