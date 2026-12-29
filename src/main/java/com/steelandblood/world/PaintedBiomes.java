package com.steelandblood.world;

import java.util.List;
import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.NoiseBiomeResolver;

/** Cada região do quadro tem o seu bioma, no lugar desenhado. */
public class PaintedBiomes extends BiomeSource {
	public static final MapCodec<PaintedBiomes> CODEC =
			Biome.CODEC.listOf().fieldOf("biomes").xmap(PaintedBiomes::new, source -> source.biomes);

	private final List<Holder<Biome>> biomes;

	public PaintedBiomes(List<Holder<Biome>> biomes) {
		this.biomes = biomes;
	}

	@Override
	protected MapCodec<? extends BiomeSource> codec() {
		return CODEC;
	}

	@Override
	protected Stream<Holder<Biome>> collectPossibleBiomes() {
		return biomes.stream();
	}

	@Override
	public NoiseBiomeResolver createResolver(Climate.Sampler sampler) {
		return (x, y, z) -> biomes.get(PaintedMap.get().biome(x, z));
	}
}
