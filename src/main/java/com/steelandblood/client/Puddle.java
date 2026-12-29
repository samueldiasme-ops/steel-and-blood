package com.steelandblood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Mancha de sombra no chão, com ou sem faíscas roxas girando na borda. */
final class Puddle {
	private static final Identifier WHITE = Identifier.withDefaultNamespace("textures/block/snow.png");

	private Puddle() {
	}

	static void submit(PoseStack pose, SubmitNodeCollector collector, Vec3 at, float radius, float time, boolean sparks) {
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (entry, consumer) -> {
			int sides = 16;

			// um quadrilátero por fatia dupla: centro, borda, borda, borda
			for (int i = 0; i < sides; i += 2) {
				float[] p = new float[8];

				for (int k = 0; k < 3; k++) {
					double a = (i + k) * Math.PI * 2 / sides + time * 0.03;
					p[2 + k * 2] = (float) (at.x + Math.cos(a) * radius);
					p[3 + k * 2] = (float) (at.z + Math.sin(a) * radius);
				}

				p[0] = (float) at.x;
				p[1] = (float) at.z;

				for (int k = 3; k >= 0; k--) {
					vertex(consumer, entry, p[k * 2], (float) at.y + 0.04F, p[k * 2 + 1], 0xFF0B0716, 0);
				}
			}

			for (int i = 0; sparks && i < 12; i++) {
				double a = i * Math.PI * 2 / 12 + time * 0.1;
				float x = (float) (at.x + Math.cos(a) * radius), z = (float) (at.z + Math.sin(a) * radius);
				float s = 0.07F, y = (float) at.y + 0.09F;
				vertex(consumer, entry, x - s, y, z - s, 0xFF9A5CFF, 0xF000F0);
				vertex(consumer, entry, x - s, y, z + s, 0xFF9A5CFF, 0xF000F0);
				vertex(consumer, entry, x + s, y, z + s, 0xFF9A5CFF, 0xF000F0);
				vertex(consumer, entry, x + s, y, z - s, 0xFF9A5CFF, 0xF000F0);
			}
		});
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, int color, int light) {
		consumer.addVertex(pose, x, y, z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light).setNormal(pose, 0, 1, 0);
	}
}
