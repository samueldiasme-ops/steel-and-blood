package com.steelandblood.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;

/** Lascas de gelo soltas e luzes no chão, usadas nos golpes da Bailarina. */
final class Ice {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/bailarina_gelo.png");
	private static SmoothModel model;

	private Ice() {
	}

	interface Shape {
		void draw(PoseStack.Pose pose, VertexConsumer consumer);
	}

	static void solid(PoseStack pose, SubmitNodeCollector collector, Shape shape) {
		if (model == null) {
			model = new SmoothModel("/sab_boss/bailarina_gelo.bin.gz", List.of("a", "b", "c"));
		}

		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), shape::draw);
	}

	/** Uma lasca que sai de "at" e cresce na direção "way". */
	static void shard(VertexConsumer consumer, PoseStack.Pose pose, int kind, Vec3 at, Vec3 way, float length, float thick, int light) {
		if (length <= 0.02F) {
			return;
		}

		Vec3 up = way.normalize();
		Vec3 side = up.cross(Math.abs(up.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 front = side.cross(up);
		// colunas: lado, comprimento, frente (com a mão certa: lado x comprimento = frente)
		float[] m = { (float) side.x * thick, (float) side.y * thick, (float) side.z * thick, (float) up.x * length, (float) up.y * length,
				(float) up.z * length, (float) front.x * thick, (float) front.y * thick, (float) front.z * thick, (float) at.x, (float) at.y,
				(float) at.z };
		model.piece(Math.floorMod(kind, 3), m, 0, pose, consumer, light, OverlayTexture.NO_OVERLAY, false, -1, false);
	}

	/** Fatia de anel deitada no chão, entre dois ângulos (0 = sul, em radianos). */
	static void slice(VertexConsumer consumer, PoseStack.Pose pose, double from, double to, double in, double out, double y, int inner, int outer,
			int light) {
		int steps = Math.max(1, (int) Math.ceil((to - from) / 0.16));

		for (int i = 0; i < steps; i++) {
			double a = from + (to - from) * i / steps, b = from + (to - from) * (i + 1) / steps;
			Flat.vertex(consumer, pose, Math.sin(a) * in, y, Math.cos(a) * in, inner, light);
			Flat.vertex(consumer, pose, Math.sin(a) * out, y, Math.cos(a) * out, outer, light);
			Flat.vertex(consumer, pose, Math.sin(b) * out, y, Math.cos(b) * out, outer, light);
			Flat.vertex(consumer, pose, Math.sin(b) * in, y, Math.cos(b) * in, inner, light);
		}
	}
}
