package com.steelandblood.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.CastleAnim;
import com.steelandblood.entity.CastleEntity;
import com.steelandblood.entity.HenchmanEntity;

/** O Castelo Esquecido inteiro, em pedaços ou como fortaleza, com a redoma, a onda de areia e o balão dos capangas. */
public class CastleRenderer extends EntityRenderer<CastleEntity, CastleRenderer.State> {
	private static final PartModel[] MODELS = new PartModel[CastleAnim.MODELS.length];
	private static final int DOME = 210;
	private static PartModel towers;

	public static class State extends EntityRenderState {
		CastleAnim anim = CastleAnim.SLEEP;
		CastleAnim before = CastleAnim.SLEEP;
		float time;
		float beforeTime;
		float yaw;
		boolean hurt;
		int groups;
		float dome;
		float flash;
		final float[] fall = new float[3];
		final float[] waves = new float[2];
		Vec3 waveAt = Vec3.ZERO;
		String speech;
		float speaking;
		final List<Vec3> heads = new ArrayList<>();
	}

	public CastleRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(CastleEntity boss, float partial) {
		return super.getBoundingBoxForCulling(boss, partial).inflate(30);
	}

	@Override
	public void extractRenderState(CastleEntity boss, State state, float partial) {
		super.extractRenderState(boss, state, partial);
		state.anim = boss.anim();
		state.time = boss.animTime(partial);
		state.before = CastleAnim.values()[boss.previousAnim()];
		state.beforeTime = boss.previousTime();
		state.yaw = boss.getViewYRot(partial);
		state.hurt = boss.hurtTime > 0 && !state.anim.isFortress();
		state.lightCoords = state.lightCoords & ~0xFF | Math.max(9, state.lightCoords >> 4 & 15) << 4;
		state.groups = 3;

		if (state.anim.model == 3) {
			state.groups = 1;

			for (int i = 0; i < 3; i++) {
				state.groups |= 1 << (boss.hasTower(i) ? 1 + i : 4 + i);
			}
		}

		for (int i = 0; i < 3; i++) {
			state.fall[i] = boss.sinceFall(i, partial);
		}

		float shield = boss.sinceShield(partial);
		state.dome = boss.isShielded() ? Math.min(1, shield / 12) : shield < 12 ? -(1 - shield / 12) : 0;
		state.flash = Math.max(0, 1 - boss.sinceFlash(partial) / 8);
		state.waveAt = boss.waveAt().subtract(boss.getPosition(partial));

		for (int i = 0; i < 2; i++) {
			float since = state.time - CastleAnim.WAVES[i];
			state.waves[i] = state.anim == CastleAnim.WAVE && since > 0 ? CastleAnim.waveRadius(since) : 0;
		}

		state.speech = null;
		state.heads.clear();
		float spoke = boss.sinceSpoke(partial);

		if (boss.isSpeaking() && spoke < 78) {
			for (HenchmanEntity mob : boss.level().getEntitiesOfClass(HenchmanEntity.class, boss.getBoundingBox().inflate(40),
					mob -> mob.isAlive() && !mob.isAway())) {
				state.heads.add(mob.getPosition(partial).subtract(boss.getPosition(partial)).add(0, 2.95, 0));
			}

			if (!state.heads.isEmpty()) {
				state.speech = Component.translatable("speech.sab.capangas").getString();
				state.speaking = spoke;
			}
		}
	}

	static void draw(PartModel model, String name, int slot, float time, int before, float beforeTime, float blend, int groups,
			PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
		float[] parts = model.pose(slot, time);

		if (blend > 0 && before >= 0) {
			float[] old = model.pose(before, beforeTime);

			for (int i = 0; i < parts.length; i++) {
				parts[i] += (old[i] - parts[i]) * blend;
			}
		}

		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(SteelAndBlood.id("textures/entity/" + name + ".png")),
				(entry, consumer) -> model.emit(parts, groups, entry, consumer, light, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(SteelAndBlood.id("textures/entity/" + name + "_glow.png")),
				(entry, consumer) -> model.emit(parts, groups, entry, consumer, 0xF000F0, overlay, true));
	}

	static PartModel model(int index) {
		if (MODELS[index] == null) {
			MODELS[index] = new PartModel("/sab_boss/" + CastleAnim.MODELS[index] + ".bin.gz", CastleAnim.files(index));
		}

		return MODELS[index];
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		int model = state.anim.model;
		boolean same = state.before.model == model && state.before != state.anim && (model == 0 || model == 3);
		float blend = same ? Math.max(0, 1 - state.time / 4) : 0;
		int overlay = OverlayTexture.pack(0.0F, state.hurt);
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		pose.scale(CastleEntity.SCALE, CastleEntity.SCALE, CastleEntity.SCALE);
		draw(model(model), CastleAnim.MODELS[model], state.anim.slot(), state.time, same ? state.before.slot() : -1, state.beforeTime, blend,
				model == 5 ? ~0 : state.groups, pose, collector, state.lightCoords, overlay);

		if (state.anim.isFortress()) {
			for (int i = 0; i < 3; i++) {
				if (state.fall[i] < 48) {
					if (towers == null) {
						towers = new PartModel("/sab_boss/fortaleza_torres.bin.gz", List.of("cai1", "cai2", "cai3"));
					}

					draw(towers, "fortaleza_torres", i, state.fall[i], -1, 0, 0, ~0, pose, collector, state.lightCoords,
							OverlayTexture.NO_OVERLAY);
				}
			}
		}

		pose.popPose();

		if (state.dome != 0) {
			dome(state, pose, collector, camera);
		}

		for (float radius : state.waves) {
			if (radius > 0 && radius < 22) {
				pose.pushPose();
				pose.translate(state.waveAt);
				wave(pose, collector, radius, state.lightCoords);
				pose.popPose();
			}
		}

		if (state.speech != null) {
			bubble(state, pose, collector, camera);
		}

		super.submit(state, pose, collector, camera);
	}

	/** Grãos de areia acesos em volta dele enquanto houver capanga. */
	private static void dome(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float grown = Math.abs(state.dome);
		boolean falling = state.dome < 0;
		Vector3f right = camera.orientation.transform(new Vector3f(1, 0, 0));
		Vector3f up = camera.orientation.transform(new Vector3f(0, 1, 0));
		float turn = state.ageInTicks * 0.02F;
		Flat.solid(pose, collector, (entry, consumer) -> {
			for (int i = 0; i < DOME; i++) {
				double y = 1 - (i + 0.5) / DOME;

				if (!falling && 1 - y > grown) {
					continue;
				}

				double angle = i * 2.39996 + turn;
				double wide = Math.sqrt(1 - y * y) * (falling ? 1.6 - grown * 0.6 : 1);
				double x = Math.cos(angle) * wide * 6.2;
				double z = Math.sin(angle) * wide * 6.2;
				double high = y * 10.6 * (falling ? grown * grown : 1);
				float s = (0.11F + 0.1F * state.flash) * (falling ? grown : 1);
				int color = state.flash > 0.35F ? 0xFFFFFFFF : i % 3 == 0 ? 0xFFFFE9A8 : 0xFFFFD062;

				for (int c = 0; c < 4; c++) {
					float a = c == 0 || c == 3 ? -s : s;
					float b = c < 2 ? -s : s;
					Flat.vertex(consumer, entry, x + right.x * a + up.x * b, high + right.y * a + up.y * b, z + right.z * a + up.z * b, color,
							Flat.BRIGHT);
				}
			}
		});
	}

	/** Muro de areia que se abre em anel. */
	private static void wave(PoseStack pose, SubmitNodeCollector collector, float radius, int light) {
		float height = 1.15F * Math.min(1, (22 - radius) / 5);
		Flat.solid(pose, collector, (entry, consumer) -> {
			int sides = 64;

			for (int i = 0; i < sides; i++) {
				double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
				float h = height * (i % 2 == 0 ? 1 : 0.8F);
				int face = i % 2 == 0 ? 0xFFD9B983 : 0xFFCDA96F;
				slope(consumer, entry, a, b, radius + 0.45F, -0.05F, radius + 0.35F, h, face, light);
				slope(consumer, entry, a, b, radius + 0.35F, h, radius - 0.35F, h, 0xFFF3DFB0, light);
				slope(consumer, entry, a, b, radius - 0.35F, h, radius - 0.55F, -0.05F, 0xFFB6935C, light);
			}
		});
	}

	private static void slope(VertexConsumer consumer, PoseStack.Pose pose, double a, double b, float r0, float y0, float r1, float y1,
			int color, int light) {
		Flat.vertex(consumer, pose, Math.cos(a) * r0, y0, Math.sin(a) * r0, color, light);
		Flat.vertex(consumer, pose, Math.cos(a) * r1, y1, Math.sin(a) * r1, color, light);
		Flat.vertex(consumer, pose, Math.cos(b) * r1, y1, Math.sin(b) * r1, color, light);
		Flat.vertex(consumer, pose, Math.cos(b) * r0, y0, Math.sin(b) * r0, color, light);
	}

	/** Uma caixa só, com um rabicho para cada capanga. */
	private void bubble(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		Vec3 middle = Vec3.ZERO;

		for (Vec3 head : state.heads) {
			middle = middle.add(head.scale(1.0 / state.heads.size()));
		}

		Vec3 center = middle.add(0, 1.7, 0);
		float grown = Math.min(1, Math.min(state.speaking / 4, (78 - state.speaking) / 4));

		if (grown <= 0) {
			return;
		}

		Font font = getFont();
		float unit = 0.034F;
		float half = (font.width(state.speech) / 2F + 9) * unit * grown;
		float tall = 9.5F * unit * grown;
		List<Vector3f> tips = new ArrayList<>();

		for (Vec3 head : state.heads) {
			tips.add(Flat.seen(head.subtract(center), camera.orientation));
		}

		pose.pushPose();
		pose.translate(center);
		pose.mulPose(new org.joml.Matrix4f().rotation(camera.orientation));
		Flat.solid(pose, collector, (entry, consumer) -> {
			float edge = 0.07F;
			Flat.rect(consumer, entry, -half - edge, -tall - edge, half + edge, tall + edge, 0, 0xFF2A1A0E);
			Flat.rect(consumer, entry, -half, -tall, half, tall, 0.01, 0xFFFCF4DE);

			for (Vector3f tip : tips) {
				float root = Math.clamp(tip.x * 0.6F, -Math.max(0, half - 0.3F), Math.max(0, half - 0.3F));
				Vector3f end = new Vector3f(tip.x, tip.y + 0.12F, tip.z);
				Flat.triangle(consumer, entry, new Vector3f(root + 0.26F, -tall, 0), new Vector3f(root - 0.26F, -tall, 0), end, 0xFF2A1A0E);
				Vector3f inner = new Vector3f(root + (end.x - root) * 0.82F, -tall + (end.y + tall) * 0.82F, end.z * 0.82F + 0.02F);
				Flat.triangle(consumer, entry, new Vector3f(root + 0.17F, -tall + 0.02F, 0.02F), new Vector3f(root - 0.17F, -tall + 0.02F, 0.02F),
						inner, 0xFFFCF4DE);
			}
		});

		if (grown >= 1) {
			String shown = state.speech.substring(0, Math.clamp((int) ((state.speaking - 4) * 1.1F), 0, state.speech.length()));
			pose.translate(0, 0, 0.03F);
			pose.scale(unit, -unit, unit);
			collector.order(1).submitText(pose, -font.width(state.speech) / 2F, -4, Component.literal(shown).getVisualOrderText(), false,
					Font.DisplayMode.POLYGON_OFFSET, Flat.BRIGHT, 0xFF3A2212, 0, 0);
		}

		pose.popPose();
	}
}
