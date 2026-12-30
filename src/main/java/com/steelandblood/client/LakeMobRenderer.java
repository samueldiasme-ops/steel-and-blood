package com.steelandblood.client;

import java.util.List;
import java.util.Random;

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
import com.steelandblood.entity.AnimatedMob;
import com.steelandblood.entity.SailorEntity;
import com.steelandblood.entity.UmbrellaEntity;

/** Mobs do Lago Fundo: modelo por peças com uma animação por vez. */
abstract class LakeMobRenderer<T extends AnimatedMob> extends EntityRenderer<T, LakeMobRenderer.State> {
	private final Identifier texture;
	private final Identifier glow;
	private final String file;
	private final List<String> anims;
	private final float size;
	private final float thickness;
	private PartModel model;

	static class State extends EntityRenderState {
		int anim;
		float time;
		float yaw;
		boolean hurt;
		float fall;
		/** Lugar do raio, relativo ao mob; nulo quando não há. */
		Vec3 mark;
	}

	LakeMobRenderer(EntityRendererProvider.Context context, String name, List<String> anims, float size, float thickness) {
		super(context);
		texture = SteelAndBlood.id("textures/entity/" + name + ".png");
		glow = SteelAndBlood.id("textures/entity/" + name + "_glow.png");
		file = "/sab_boss/" + name + ".bin.gz";
		this.anims = anims;
		this.size = size;
		this.thickness = thickness;
		shadowRadius = 0.6F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(T mob, State state, float partial) {
		super.extractRenderState(mob, state, partial);
		state.anim = mob.animId();
		state.time = mob.animTime(partial);
		state.yaw = mob.getViewYRot(partial);
		state.hurt = mob.hurtTime > 0 || mob.deathTime > 0 && mob.deathTime < 8;
		state.fall = Fall.time(mob, partial);
		state.time -= state.fall;
		state.mark = null;
	}

	/** Giro extra do corpo nesta animação. */
	float lean(State state) {
		return 0;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new PartModel(file, anims);
		}

		PartModel m = model;
		float[] parts = m.pose(state.anim, state.time);
		int overlay = OverlayTexture.pack(0.0F, state.hurt);
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw + lean(state));
		Fall.apply(pose, state.fall, thickness);
		pose.scale(size, size, size);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture),
				(entry, consumer) -> m.emit(parts, ~0, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(glow),
				(entry, consumer) -> m.emit(parts, ~0, entry, consumer, 0xF000F0, overlay, true));
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	static class Umbrella extends LakeMobRenderer<UmbrellaEntity> {
		Umbrella(EntityRendererProvider.Context context) {
			super(context, "guarda_chuva", UmbrellaEntity.FILES, 0.8F, 0.9F);
		}

		@Override
		protected AABB getBoundingBoxForCulling(UmbrellaEntity mob, float partial) {
			return super.getBoundingBoxForCulling(mob, partial).inflate(16);
		}

		@Override
		public void extractRenderState(UmbrellaEntity mob, State state, float partial) {
			super.extractRenderState(mob, state, partial);

			if (state.anim == UmbrellaEntity.ZAP && mob.isAlive() && state.time < UmbrellaEntity.WARNING + 4) {
				state.mark = mob.mark().subtract(mob.getPosition(partial));
			}
		}

		@Override
		public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
			super.submit(state, pose, collector, camera);

			if (state.mark == null) {
				return;
			}

			if (state.time < UmbrellaEntity.WARNING) {
				Rings.dots(pose, collector, state.mark, (float) UmbrellaEntity.BOLT_RADIUS, state.time * 2, 0xFFFFE45A);
			} else {
				bolt(pose, collector, state.mark, (int) state.time);
			}
		}

		/** O raio desce do céu em ziguezague até o círculo. */
		private static void bolt(PoseStack pose, SubmitNodeCollector collector, Vec3 end, int seed) {
			collector.submitCustomGeometry(pose, RenderTypes.lightning(), (entry, consumer) -> {
				for (float wide : new float[] { 0.34F, 0.14F }) {
					Random random = new Random(seed);
					Vec3 at = end;

					for (int i = 1; i <= 9; i++) {
						Vec3 next = end.add((random.nextDouble() - 0.5) * 2.4, i * 2.1, (random.nextDouble() - 0.5) * 2.4);
						int alpha = wide > 0.2F ? 90 : 235;
						beam(consumer, entry, at, next, wide, 0, alpha);
						beam(consumer, entry, at, next, 0, wide, alpha);
						at = next;
					}
				}
			});
		}

		private static void beam(VertexConsumer consumer, PoseStack.Pose pose, Vec3 a, Vec3 b, float x, float z, int alpha) {
			for (int side = -1; side <= 1; side += 2) {
				point(consumer, pose, a, -x * side, -z * side, alpha);
				point(consumer, pose, a, x * side, z * side, alpha);
				point(consumer, pose, b, x * side, z * side, alpha);
				point(consumer, pose, b, -x * side, -z * side, alpha);
			}
		}

		private static void point(VertexConsumer consumer, PoseStack.Pose pose, Vec3 at, float x, float z, int alpha) {
			consumer.addVertex(pose, (float) at.x + x, (float) at.y, (float) at.z + z).setColor(214, 236, 255, alpha);
		}
	}

	static class Sailor extends LakeMobRenderer<SailorEntity> {
		Sailor(EntityRendererProvider.Context context) {
			super(context, "marujo", SailorEntity.FILES, 0.82F, 0.55F);
		}

		/** Caranguejo anda de lado. */
		@Override
		float lean(State state) {
			return state.anim == SailorEntity.WALK ? 90 : 0;
		}
	}
}
