package com.steelandblood.client;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.zip.GZIPInputStream;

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

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.SkeletonGuardEntity;

/** Desenha o Esqueleto Guarda a partir das animações gravadas quadro a quadro. */
public class SkeletonRenderer extends EntityRenderer<SkeletonGuardEntity, SkeletonRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/esqueleto.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/esqueleto_glow.png");
	private static final List<String> NAMES = List.of("idle", "walk", "guard", "attack");

	public static class State extends EntityRenderState {
		int anim;
		float time;
		float yaw;
		boolean hurt;
	}

	/** Cada face: canto, largura e altura (9 números, em blocos). */
	private static final class Model {
		int quads;
		float[] uv;
		byte[] glow;
		final float[][][] frames = new float[NAMES.size()][][];
		final float[] fps = new float[NAMES.size()];
		final boolean[] loop = new boolean[NAMES.size()];
		float lift;

		Model() {
			try (InputStream raw = SkeletonRenderer.class.getResourceAsStream("/sab_boss/esqueleto_model.bin.gz");
					DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
				in.readInt();
				quads = in.readInt();
				float scale = 1 / in.readFloat();
				uv = new float[quads * 4];
				glow = new byte[quads];
				for (int i = 0; i < quads; i++) {
					for (int j = 0; j < 4; j++) {
						uv[i * 4 + j] = in.readFloat();
					}
					glow[i] = in.readByte();
				}
				byte[] bytes = new byte[quads * 18];
				for (int a = in.readInt(); a > 0; a--) {
					int anim = NAMES.indexOf(in.readUTF());
					int length = in.readInt();
					fps[anim] = in.readFloat();
					loop[anim] = in.readByte() != 0;
					frames[anim] = new float[length][quads * 9];
					short[] current = new short[quads * 9];
					for (int f = 0; f < length; f++) {
						in.readFloat();
						in.readFully(bytes);
						for (int i = 0; i < current.length; i++) {
							current[i] += (short) ((bytes[i * 2] << 8) | (bytes[i * 2 + 1] & 0xFF));
							frames[anim][f][i] = current[i] * scale;
						}
					}
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		void pose(int anim, float ticks, float[] out) {
			float[][] list = frames[anim];
			float position = Math.max(0, ticks) / 20 * fps[anim];
			int first = (int) position;
			float blend = position - first;
			int second = first + 1;
			if (loop[anim]) {
				first %= list.length;
				second %= list.length;
			} else {
				first = Math.min(first, list.length - 1);
				second = Math.min(second, list.length - 1);
			}
			for (int i = 0; i < out.length; i++) {
				out[i] = list[first][i] + (list[second][i] - list[first][i]) * blend;
			}
		}
	}

	private static Model model;

	public SkeletonRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.8F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SkeletonGuardEntity entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		state.anim = entity.anim();
		state.time = entity.animTime(partial);
		state.yaw = entity.getViewYRot(partial);
		state.hurt = entity.hurtTime > 0 || entity.deathTime > 0;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new Model();
		}
		Model m = model;
		float[] points = new float[m.quads * 9];
		m.pose(state.anim, state.time, points);
		int overlay = OverlayTexture.pack(0.0F, state.hurt);

		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> emit(m, points, entry, consumer, state.lightCoords, overlay, false));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
				(entry, consumer) -> emit(m, points, entry, consumer, 0xF000F0, overlay, true));
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	private static void emit(Model m, float[] p, PoseStack.Pose pose, VertexConsumer consumer, int light,
			int overlay, boolean glowPass) {
		for (int q = 0; q < m.quads; q++) {
			if (glowPass && m.glow[q] == 0) {
				continue;
			}
			int i = q * 9;
			float ux = p[i + 3], uy = p[i + 4], uz = p[i + 5];
			float vx = p[i + 6], vy = p[i + 7], vz = p[i + 8];
			float nx = vy * uz - vz * uy, ny = vz * ux - vx * uz, nz = vx * uy - vy * ux;
			float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
			if (length < 1.0E-7F) {
				continue;
			}
			nx /= length;
			ny /= length;
			nz /= length;
			float out = glowPass ? 0.002F : 0;
			float x = p[i] + nx * out, y = p[i + 1] + ny * out, z = p[i + 2] + nz * out;
			float u0 = m.uv[q * 4], v0 = m.uv[q * 4 + 1], u1 = m.uv[q * 4 + 2], v1 = m.uv[q * 4 + 3];
			vertex(consumer, pose, x, y, z, u0, v0, nx, ny, nz, light, overlay);
			vertex(consumer, pose, x + vx, y + vy, z + vz, u0, v1, nx, ny, nz, light, overlay);
			vertex(consumer, pose, x + ux + vx, y + uy + vy, z + uz + vz, u1, v1, nx, ny, nz, light, overlay);
			vertex(consumer, pose, x + ux, y + uy, z + uz, u1, v0, nx, ny, nz, light, overlay);
		}
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u,
			float v, float nx, float ny, float nz, int light, int overlay) {
		consumer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light)
				.setNormal(pose, nx, ny, nz);
	}
}
