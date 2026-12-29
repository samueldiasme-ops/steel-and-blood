package com.steelandblood.world;

import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeLayer;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.phys.Vec3;

/** Na Noite sem Fim é sempre noite de lua cheia, mesmo com sol no resto do reino. */
public final class EndlessNight {
	/** A lua fica a oeste, na frente de quem chega pela trilha. */
	private static final float MOON = 52;
	private static final int REACH = 24;
	private static final int STEPS = 2;

	private EndlessNight() {
	}

	public static void addTo(EnvironmentAttributeSystem.Builder builder, Level level) {
		if (level.dimension() != PaintedKingdom.LEVEL) {
			return;
		}

		angle(builder, EnvironmentAttributes.MOON_ANGLE, MOON);
		angle(builder, EnvironmentAttributes.SUN_ANGLE, MOON + 180);
		angle(builder, EnvironmentAttributes.STAR_ANGLE, MOON + 180);
		number(builder, EnvironmentAttributes.STAR_BRIGHTNESS, 0.5F);
		number(builder, EnvironmentAttributes.SKY_LIGHT_FACTOR, 0.3F);
		color(builder, EnvironmentAttributes.SKY_COLOR, 0x05071A);
		color(builder, EnvironmentAttributes.FOG_COLOR, 0x0B0E26);
		color(builder, EnvironmentAttributes.SKY_LIGHT_COLOR, 0x8088FF);
		alphaColor(builder, EnvironmentAttributes.SUNRISE_SUNSET_COLOR, new Vector4f(0.1F, 0.1F, 0.25F, 0));
		alphaColor(builder, EnvironmentAttributes.CLOUD_COLOR, new Vector4f(0.09F, 0.1F, 0.2F, 0.6F));
		layer(builder, EnvironmentAttributes.MOON_PHASE, (value, night) -> night > 0 ? MoonPhase.FULL_MOON : value);
		layer(builder, EnvironmentAttributes.MONSTERS_BURN, (value, night) -> night > 0.5F ? Boolean.FALSE : value);
	}

	/** 0 fora do bioma, 1 dentro dele; no meio do caminho, a noite vai chegando. */
	public static float night(Vec3 position) {
		PaintedMap map = PaintedMap.get();
		int inside = 0;
		int total = 0;

		for (int i = -STEPS; i <= STEPS; i++) {
			for (int j = -STEPS; j <= STEPS; j++) {
				int x = Mth.floor(position.x + i * REACH / (double) STEPS);
				int z = Mth.floor(position.z + j * REACH / (double) STEPS);
				inside += map.isEndlessNight(x, z) ? 1 : 0;
				total++;
			}
		}

		float share = inside / (float) total;
		return Math.clamp((share - 0.15F) / 0.45F, 0F, 1F);
	}

	private interface Blend<T> {
		T apply(T value, float night);
	}

	private static <T> void layer(EnvironmentAttributeSystem.Builder builder, EnvironmentAttribute<T> attribute, Blend<T> blend) {
		EnvironmentAttributeLayer.Positional<T> layer = (value, position, biomes) -> {
			float night = night(position);
			return night <= 0 ? value : blend.apply(value, night);
		};
		builder.addPositionalLayer(attribute, layer);
	}

	private static void number(EnvironmentAttributeSystem.Builder builder, EnvironmentAttribute<Float> attribute, float target) {
		layer(builder, attribute, (value, night) -> Mth.lerp(night, value, target));
	}

	private static void angle(EnvironmentAttributeSystem.Builder builder, EnvironmentAttribute<Float> attribute, float target) {
		layer(builder, attribute, (value, night) -> value + Mth.wrapDegrees(target - value) * night);
	}

	private static void color(EnvironmentAttributeSystem.Builder builder, EnvironmentAttribute<Vector3fc> attribute, int rgb) {
		Vector3f target = new Vector3f((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
		layer(builder, attribute, (value, night) -> value.lerp(target, night, new Vector3f()));
	}

	private static void alphaColor(EnvironmentAttributeSystem.Builder builder, EnvironmentAttribute<Vector4fc> attribute, Vector4f target) {
		layer(builder, attribute, (value, night) -> value.lerp(target, night, new Vector4f()));
	}
}
