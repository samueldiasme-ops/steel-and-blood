package com.steelandblood.world;

import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** Gerador que copia o mapa desenhado: o reino é igual em todos os mundos. */
public class PaintedGenerator extends ChunkGenerator {
	public static final MapCodec<PaintedGenerator> CODEC =
			BiomeSource.CODEC.fieldOf("biome_source").xmap(PaintedGenerator::new, ChunkGenerator::getBiomeSource);

	public PaintedGenerator(BiomeSource biomes) {
		super(biomes);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random,
			StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> biomes) {
		Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		Heightmap floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int x0 = chunk.getPos().getMinBlockX();
		int z0 = chunk.getPos().getMinBlockZ();

		PaintedMap.get().paint(chunk.getPos().x(), chunk.getPos().z(), region.getSeed(), (x, y, z, state) -> {
			chunk.setBlockState(pos.set(x0 + x, y, z0 + z), state);
			surface.update(x, y, z, state);
			floor.update(x, y, z, state);
		});
		return CompletableFuture.completedFuture(chunk);
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
		BlockState[] column = new BlockState[PaintedMap.HEIGHT];
		Arrays.fill(column, Blocks.AIR.defaultBlockState());
		return new NoiseColumn(0, column);
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
	}

	@Override
	public int getGenDepth() {
		return PaintedMap.HEIGHT;
	}

	@Override
	public int getSeaLevel() {
		return 62;
	}

	@Override
	public int getMinY() {
		return 0;
	}

	@Override
	public void addDebugScreenInfo(BiConsumer<String, String> out, RandomState random, BlockPos pos, SamplerContext context) {
	}
}
