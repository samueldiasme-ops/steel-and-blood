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

/** Na Noite sem Fim é sempre noite de lua cheia; depois que a Cama Andante morre, é sempre manhã. */
public final class EndlessNight {
	/** A lua fica a oeste, na frente de quem chega pela trilha. */
	private static final float MOON = 60;
	/** Quanto o céu gira ao amanhecer: o sol sobe e fica a 40 graus do horizonte. */
	private static final float SUNRISE = 70;
	private static final int REACH = 24;
	private static final int STEPS = 2;

	private EndlessNight() {
	}

	public static void addTo(EnvironmentAttributeSystem.Builder builder, Level level) {
		if (level.dimension() != PaintedKingdom.LEVEL) {
			return;
		}

		Sky sky = new Sky(builder, () -> level.isClientSide() ? dawn : Morning.isHere() ? 1 : 0);
		sky.angle(EnvironmentAttributes.MOON_ANGLE, MOON);
		sky.angle(EnvironmentAttributes.SUN_ANGLE, MOON + 180);
		sky.angle(EnvironmentAttributes.STAR_ANGLE, MOON + 180);
		sky.number(EnvironmentAttributes.STAR_BRIGHTNESS, 0.5F, 0);
		sky.number(EnvironmentAttributes.SKY_LIGHT_FACTOR, 0.3F, 1);
		sky.color(EnvironmentAttributes.SKY_COLOR, 0x05071A, 0x86C2FF);
		sky.color(EnvironmentAttributes.FOG_COLOR, 0x0B0E26, 0xFFE3C2);
		sky.color(EnvironmentAttributes.SKY_LIGHT_COLOR, 0x8088FF, 0xFFFFFF);
		sky.alphaColor(EnvironmentAttributes.SUNRISE_SUNSET_COLOR, new Vector4f(0.1F, 0.1F, 0.25F, 0),
				new Vector4f(1, 0.62F, 0.32F, 0.55F));
		sky.alphaColor(EnvironmentAttributes.CLOUD_COLOR, new Vector4f(0.09F, 0.1F, 0.2F, 0.6F), new Vector4f(1, 0.97F, 0.92F, 0.8F));
		sky.layer(EnvironmentAttributes.MOON_PHASE, (value, share, day) -> share > 0 ? MoonPhase.FULL_MOON : value);
		// de manhã os guardas da região também não queimam: a casa deles é ali
		sky.layer(EnvironmentAttributes.MONSTERS_BURN, (value, share, day) -> share > 0.5F ? Boolean.FALSE : value);
		sky.layer(EnvironmentAttributes.SKY_LIGHT_LEVEL, (value, share, day) -> share > 0.5F && day > 0.5F ? Float.valueOf(15) : value);
	}

	/** Quanto já amanheceu na tela deste jogador: 0 é noite, 1 é manhã. */
	private static volatile float dawn;

	public static void setDawn(float value) {
		dawn = value;
	}

	public static float dawn() {
		return dawn;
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
		T apply(T value, float share, float day);
	}

	private interface Day {
		float now();
	}

	/** O céu do bioma: cada valor tem um jeito de noite e um de manhã. */
	private record Sky(EnvironmentAttributeSystem.Builder builder, Day day) {
		<T> void layer(EnvironmentAttribute<T> attribute, Blend<T> blend) {
			EnvironmentAttributeLayer.Positional<T> layer = (value, position, biomes) -> {
				float share = night(position);
				return share <= 0 ? value : blend.apply(value, share, day.now());
			};
			builder.addPositionalLayer(attribute, layer);
		}

		void number(EnvironmentAttribute<Float> attribute, float night, float morning) {
			layer(attribute, (value, share, day) -> Mth.lerp(share, value, Mth.lerp(day, night, morning)));
		}

		void angle(EnvironmentAttribute<Float> attribute, float night) {
			layer(attribute, (value, share, day) -> value + Mth.wrapDegrees(night + SUNRISE * day - value) * share);
		}

		void color(EnvironmentAttribute<Vector3fc> attribute, int night, int morning) {
			Vector3f dark = rgb(night);
			Vector3f light = rgb(morning);
			layer(attribute, (value, share, day) -> value.lerp(dark.lerp(light, day, new Vector3f()), share, new Vector3f()));
		}

		void alphaColor(EnvironmentAttribute<Vector4fc> attribute, Vector4f night, Vector4f morning) {
			layer(attribute, (value, share, day) -> value.lerp(night.lerp(morning, day, new Vector4f()), share, new Vector4f()));
		}

		private static Vector3f rgb(int rgb) {
			return new Vector3f((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
		}
	}
}
