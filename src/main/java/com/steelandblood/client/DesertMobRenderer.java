package com.steelandblood.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.BuriedBearEntity;
import com.steelandblood.entity.LensLizardEntity;

/** Mobs das Areias Vazias. */
final class DesertMobRenderer {
	private DesertMobRenderer() {
	}

	/** Troca a queda comum pela morte desenhada de cada um. */
	private static void own(LakeMobRenderer.State state, int before, float beforeTime, int death) {
		float dying = state.fall;
		state.time += dying;
		state.fall = 0;
		state.before = before;
		state.beforeTime = beforeTime;
		state.blend = 1 - Math.min(1, state.time / 3);

		if (dying > 0) {
			state.before = state.anim;
			state.beforeTime = state.time - dying;
			state.anim = death;
			state.time = dying;
			state.blend = 1 - Math.min(1, dying / 3);
		}
	}

	static class Lizard extends LakeMobRenderer<LensLizardEntity> {
		private static final Identifier WHITE = Identifier.withDefaultNamespace("textures/block/snow.png");

		private record Mark(Vec3 at, float age) {
		}

		static class LizardState extends State {
			Vec3 lens;
			final List<Mark> trail = new ArrayList<>();
		}

		Lizard(EntityRendererProvider.Context context) {
			super(context, "lagarto", LensLizardEntity.FILES, 1, 0.5F);
			shadowRadius = 0.8F;
		}

		@Override
		public State createRenderState() {
			return new LizardState();
		}

		@Override
		protected AABB getBoundingBoxForCulling(LensLizardEntity mob, float partial) {
			return super.getBoundingBoxForCulling(mob, partial).inflate(mob.trail().isEmpty() && !mob.isLit() ? 3 : 20);
		}

		@Override
		public void extractRenderState(LensLizardEntity mob, State base, float partial) {
			super.extractRenderState(mob, base, partial);
			LizardState state = (LizardState) base;
			own(state, mob.previousAnim(), mob.previousTime(), LensLizardEntity.DEATH);

			if (state.anim == LensLizardEntity.DEATH) {
				// vai ficando tostado
				float coal = Math.clamp((state.time - 21) / 20, 0.0F, 1.0F);
				state.tint = ARGB.colorFromFloat(1, 1 - 0.55F * coal, 1 - 0.6F * coal, 1 - 0.62F * coal);
			}

			Vec3 here = mob.getPosition(partial);
			state.trail.clear();

			for (LensLizardEntity.Scorch scorch : mob.trail()) {
				state.trail.add(new Mark(scorch.at().subtract(here), mob.tickCount + partial - scorch.tick()));
			}

			if (mob.isLit()) {
				float yaw = state.yaw * Mth.DEG_TO_RAD;
				state.mark = mob.mark(partial).subtract(here);
				state.lens = new Vec3(-Mth.sin(yaw) * LensLizardEntity.LENS_AHEAD, LensLizardEntity.LENS_HEIGHT, Mth.cos(yaw) * LensLizardEntity.LENS_AHEAD);
			}
		}

		@Override
		public void submit(State base, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
			super.submit(base, pose, collector, camera);
			LizardState state = (LizardState) base;

			if (!state.trail.isEmpty()) {
				List<Mark> marks = List.copyOf(state.trail);
				int light = state.lightCoords;
				collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (entry, consumer) -> {
					for (int i = 0; i < marks.size(); i++) {
						scorch(consumer, entry, marks.get(i), i, light);
					}
				});
			}

			if (state.mark != null) {
				Vec3 from = state.lens;
				Vec3 to = state.mark;
				float flicker = 0.92F + 0.08F * Mth.sin(state.ageInTicks * 2.3F);
				collector.submitCustomGeometry(pose, RenderTypes.lightning(), (entry, consumer) -> beam(consumer, entry, from, to, flicker));
			}
		}

		/** Mancha escura na areia, com a beirada ainda em brasa enquanto é nova. */
		private static void scorch(VertexConsumer consumer, PoseStack.Pose pose, Mark mark, int seed, int light) {
			float fade = 1 - Math.clamp((mark.age() - 34) / 16, 0.0F, 1.0F);

			if (fade <= 0) {
				return;
			}

			float hot = 1 - Math.clamp(mark.age() / 9, 0.0F, 1.0F);
			float y = (float) mark.at().y + 0.02F + (seed % 7) * 0.0012F;
			flat(consumer, pose, mark.at(), y, 0.3F * fade, seed * 37, ARGB.colorFromFloat(1, 0.42F, 0.3F, 0.18F), light);

			if (hot > 0) {
				flat(consumer, pose, mark.at(), y + 0.012F, 0.2F * hot, seed * 37 + 20, ARGB.colorFromFloat(1, 1, 0.45F + 0.4F * hot, 0.12F), 0xF000F0);
			}
		}

		private static void flat(VertexConsumer consumer, PoseStack.Pose pose, Vec3 at, float y, float half, float degrees, int color, int light) {
			for (int turn = 0; turn < 4; turn++) {
				float a = (degrees + turn * 22.5F) * Mth.DEG_TO_RAD;
				float c = Mth.cos(a) * half, s = Mth.sin(a) * half, up = y + turn * 0.0006F;
				float x = (float) at.x, z = (float) at.z;
				ground(consumer, pose, x - c + s, up, z - s - c, color, light);
				ground(consumer, pose, x - c - s, up, z - s + c, color, light);
				ground(consumer, pose, x + c - s, up, z + s + c, color, light);
				ground(consumer, pose, x + c + s, up, z + s - c, color, light);
			}
		}

		private static void ground(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, int color, int light) {
			consumer.addVertex(pose, x, y, z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(light).setNormal(pose, 0, 1, 0);
		}

		/** Cone de luz: largo na lente, fino no chão; duas camadas, a de dentro mais clara. */
		private static void beam(VertexConsumer consumer, PoseStack.Pose pose, Vec3 from, Vec3 to, float flicker) {
			Vec3 way = to.subtract(from);

			if (way.lengthSqr() < 0.01) {
				return;
			}

			Vec3 side = way.cross(new Vec3(0, 1, 0));
			side = side.lengthSqr() < 0.001 ? new Vec3(1, 0, 0) : side.normalize();
			Vec3 up = side.cross(way).normalize();
			cone(consumer, pose, from, to, side, up, 0.5F * flicker, 0.17F, 255, 190, 60, 95);
			cone(consumer, pose, from, to, side, up, 0.27F * flicker, 0.07F, 255, 244, 190, 170);
			Vec3 above = to.add(0, 0.05, 0);
			cone(consumer, pose, above, above.add(0, 0.9 * flicker, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), 0.34F, 0.02F, 255, 170, 50, 120);
		}

		private static void cone(VertexConsumer consumer, PoseStack.Pose pose, Vec3 from, Vec3 to, Vec3 side, Vec3 up, float wide, float thin,
				int red, int green, int blue, int alpha) {
			int faces = 8;

			for (int i = 0; i < faces; i++) {
				Vec3 a = around(side, up, i, faces);
				Vec3 b = around(side, up, i + 1, faces);
				light(consumer, pose, from.add(a.scale(wide)), red, green, blue, alpha);
				light(consumer, pose, from.add(b.scale(wide)), red, green, blue, alpha);
				light(consumer, pose, to.add(b.scale(thin)), red, green, blue, alpha);
				light(consumer, pose, to.add(a.scale(thin)), red, green, blue, alpha);
			}
		}

		private static Vec3 around(Vec3 side, Vec3 up, int step, int faces) {
			double angle = step * Math.PI * 2 / faces;
			return side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
		}

		private static void light(VertexConsumer consumer, PoseStack.Pose pose, Vec3 at, int red, int green, int blue, int alpha) {
			consumer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(red, green, blue, alpha);
		}
	}

	static class Bear extends LakeMobRenderer<BuriedBearEntity> {
		Bear(EntityRendererProvider.Context context) {
			super(context, "urso", BuriedBearEntity.FILES, 1, 0.6F);
			shadowRadius = 0.7F;
		}

		@Override
		protected AABB getBoundingBoxForCulling(BuriedBearEntity mob, float partial) {
			return super.getBoundingBoxForCulling(mob, partial).inflate(3);
		}

		@Override
		public void extractRenderState(BuriedBearEntity mob, State state, float partial) {
			super.extractRenderState(mob, state, partial);
			own(state, mob.previousAnim(), mob.previousTime(), BuriedBearEntity.DEATH);
			state.grow = mob.shownSize(partial);
			Minecraft client = Minecraft.getInstance();

			if (client.player != null && mob.isHugging(client.player) && client.options.getCameraType().isFirstPerson()) {
				state.back = 0.62F;
			}

			if (mob.animId() == BuriedBearEntity.BURIED && state.anim != BuriedBearEntity.DEATH) {
				state.shadowRadius = 0;
			}
		}
	}
}
