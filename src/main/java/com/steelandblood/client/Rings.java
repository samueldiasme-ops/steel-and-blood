package com.steelandblood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Círculo de aviso no chão: pontinhos acesos girando na borda. */
final class Rings {
	private static final Identifier WHITE = Identifier.withDefaultNamespace("textures/block/snow.png");

	private Rings() {
	}

	static void dots(PoseStack pose, SubmitNodeCollector collector, Vec3 at, float radius, float time, int color) {
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (entry, consumer) -> {
			for (int i = 0; i < 18; i++) {
				double a = i * Math.PI * 2 / 18 + time * 0.08;
				float x = (float) (at.x + Math.cos(a) * radius), z = (float) (at.z + Math.sin(a) * radius);
				float s = 0.09F, y = (float) at.y + 0.06F;
				vertex(consumer, entry, x - s, y, z - s, color);
				vertex(consumer, entry, x - s, y, z + s, color);
				vertex(consumer, entry, x + s, y, z + s, color);
				vertex(consumer, entry, x + s, y, z - s, color);
			}
		});
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, int color) {
		consumer.addVertex(pose, x, y, z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(0xF000F0).setNormal(pose, 0, 1, 0);
	}
}
