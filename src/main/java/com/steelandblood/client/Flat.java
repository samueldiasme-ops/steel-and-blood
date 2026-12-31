package com.steelandblood.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Formas simples de uma cor só: caixas, retângulos e fitas. */
final class Flat {
	static final Identifier WHITE = Identifier.withDefaultNamespace("textures/block/snow.png");
	static final int BRIGHT = 0xF000F0;

	private Flat() {
	}

	interface Shape {
		void draw(PoseStack.Pose pose, VertexConsumer consumer);
	}

	static void solid(PoseStack pose, SubmitNodeCollector collector, Shape shape) {
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), shape::draw);
	}

	static void vertex(VertexConsumer consumer, PoseStack.Pose pose, double x, double y, double z, int color, int light) {
		consumer.addVertex(pose, (float) x, (float) y, (float) z).setColor(color).setUv(0.5F, 0.5F)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
	}

	/** Retângulo de frente para quem olha (dois lados). */
	static void rect(VertexConsumer consumer, PoseStack.Pose pose, double x0, double y0, double x1, double y1, double z, int color) {
		vertex(consumer, pose, x0, y0, z, color, BRIGHT);
		vertex(consumer, pose, x1, y0, z, color, BRIGHT);
		vertex(consumer, pose, x1, y1, z, color, BRIGHT);
		vertex(consumer, pose, x0, y1, z, color, BRIGHT);
	}

	static void triangle(VertexConsumer consumer, PoseStack.Pose pose, Vector3f a, Vector3f b, Vector3f c, int color) {
		vertex(consumer, pose, a.x, a.y, a.z, color, BRIGHT);
		vertex(consumer, pose, b.x, b.y, b.z, color, BRIGHT);
		vertex(consumer, pose, c.x, c.y, c.z, color, BRIGHT);
		vertex(consumer, pose, c.x, c.y, c.z, color, BRIGHT);
	}

	/** Caixa entre dois cantos. */
	static void box(VertexConsumer consumer, PoseStack.Pose pose, double x0, double y0, double z0, double x1, double y1, double z1,
			int color, int light) {
		int side = shade(color, 0.86F);
		int dark = shade(color, 0.72F);
		vertex(consumer, pose, x0, y1, z0, color, light);
		vertex(consumer, pose, x0, y1, z1, color, light);
		vertex(consumer, pose, x1, y1, z1, color, light);
		vertex(consumer, pose, x1, y1, z0, color, light);
		vertex(consumer, pose, x0, y0, z1, dark, light);
		vertex(consumer, pose, x0, y0, z0, dark, light);
		vertex(consumer, pose, x1, y0, z0, dark, light);
		vertex(consumer, pose, x1, y0, z1, dark, light);
		vertex(consumer, pose, x0, y1, z1, side, light);
		vertex(consumer, pose, x0, y0, z1, side, light);
		vertex(consumer, pose, x1, y0, z1, side, light);
		vertex(consumer, pose, x1, y1, z1, side, light);
		vertex(consumer, pose, x1, y1, z0, side, light);
		vertex(consumer, pose, x1, y0, z0, side, light);
		vertex(consumer, pose, x0, y0, z0, side, light);
		vertex(consumer, pose, x0, y1, z0, side, light);
		vertex(consumer, pose, x1, y1, z1, dark, light);
		vertex(consumer, pose, x1, y0, z1, dark, light);
		vertex(consumer, pose, x1, y0, z0, dark, light);
		vertex(consumer, pose, x1, y1, z0, dark, light);
		vertex(consumer, pose, x0, y1, z0, dark, light);
		vertex(consumer, pose, x0, y0, z0, dark, light);
		vertex(consumer, pose, x0, y0, z1, dark, light);
		vertex(consumer, pose, x0, y1, z1, dark, light);
	}

	static int shade(int color, float by) {
		return color & 0xFF000000 | Math.round((color >> 16 & 255) * by) << 16 | Math.round((color >> 8 & 255) * by) << 8
				| Math.round((color & 255) * by);
	}

	/** Linha fina entre dois pontos, visível de qualquer lado. */
	static void rope(VertexConsumer consumer, PoseStack.Pose pose, Vec3 a, Vec3 b, double wide, int color, int light) {
		Vec3 along = b.subtract(a).normalize();
		Vec3 side = Math.abs(along.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(-along.z, 0, along.x).normalize();
		Vec3 up = side.cross(along).normalize();

		for (Vec3 w : new Vec3[] { side.scale(wide), up.scale(wide) }) {
			vertex(consumer, pose, a.x - w.x, a.y - w.y, a.z - w.z, color, light);
			vertex(consumer, pose, a.x + w.x, a.y + w.y, a.z + w.z, color, light);
			vertex(consumer, pose, b.x + w.x, b.y + w.y, b.z + w.z, color, light);
			vertex(consumer, pose, b.x - w.x, b.y - w.y, b.z - w.z, color, light);
		}
	}

	/** Um ponto visto da câmera: direita, cima e para trás. */
	static Vector3f seen(Vec3 way, Quaternionf camera) {
		return new Quaternionf(camera).conjugate().transform(new Vector3f((float) way.x, (float) way.y, (float) way.z));
	}
}
