package com.steelandblood.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** O carvalho dos Picos: a mesma forma para as árvores de verdade e para a Última Maçã. */
public final class OakShape {
	/** Um bloco da árvore, contado a partir do pé do tronco. */
	public record Cell(int x, int y, int z, boolean trunk) {
	}

	public static final List<Cell> CELLS = read();

	private OakShape() {
	}

	private static List<Cell> read() {
		List<Cell> cells = new ArrayList<>();

		try (BufferedReader in = new BufferedReader(new InputStreamReader(OakShape.class.getResourceAsStream("/sab_mapa/carvalho.txt"), StandardCharsets.UTF_8))) {
			for (String line = in.readLine(); line != null; line = in.readLine()) {
				String[] part = line.split(" ");
				cells.add(new Cell(Integer.parseInt(part[0]), Integer.parseInt(part[1]), Integer.parseInt(part[2]), part[3].equals("t")));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		return List.copyOf(cells);
	}

	/** O lugar do bloco no mundo, com a árvore girada de quarto em quarto de volta. */
	public static BlockPos at(BlockPos root, Cell cell, int quarter) {
		return switch (quarter & 3) {
			case 1 -> root.offset(-cell.z(), cell.y(), cell.x());
			case 2 -> root.offset(-cell.x(), cell.y(), -cell.z());
			case 3 -> root.offset(cell.z(), cell.y(), -cell.x());
			default -> root.offset(cell.x(), cell.y(), cell.z());
		};
	}

	/** Cabe uma árvore inteira aqui, com chão firme, sem encostar em nada e fora das arenas? */
	public static boolean fits(ServerLevel level, BlockPos root, int quarter) {
		if (!level.getBlockState(root.below()).isFaceSturdy(level, root.below(), net.minecraft.core.Direction.UP)) {
			return false;
		}

		for (Cell cell : CELLS) {
			BlockPos pos = at(root, cell, quarter);
			BlockState state = level.getBlockState(pos);

			if (!(state.isAir() || cell.y() == 0 && state.canBeReplaced() && state.getFluidState().isEmpty()) || BossAreas.contains(level, pos)) {
				return false;
			}
		}

		return true;
	}

	/** Planta a árvore de verdade: dá para cortar, e as folhas secam depois. */
	public static void plant(ServerLevel level, BlockPos root, int quarter) {
		for (Cell cell : CELLS) {
			if (cell.trunk()) {
				level.setBlock(at(root, cell, quarter), Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}

		for (Cell cell : CELLS) {
			if (!cell.trunk()) {
				int far = Math.abs(cell.x()) + Math.abs(cell.z()) + Math.max(0, cell.y() - 5);
				level.setBlock(at(root, cell, quarter), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, Math.clamp(far, 1, 7)),
						Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				BlockPos above = at(root, cell, quarter).above();

				if (covered(cell)) {
					level.setBlock(above, Blocks.SNOW.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
		}
	}

	/** Esta folha está no topo e segura neve? */
	public static boolean covered(Cell cell) {
		return !cell.trunk() && CELLS.stream().noneMatch(other -> other.x() == cell.x() && other.z() == cell.z() && other.y() > cell.y());
	}
}
