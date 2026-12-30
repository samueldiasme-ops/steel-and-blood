package com.steelandblood.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPInputStream;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.MoldureiroEntity;

/**
 * A casa do Moldureiro: uma em cada vila do mundo normal, inclusive nas vilas que já existiam antes do mod.
 * Assim que a vila carrega, o jogo procura um terreno livre e firme ao lado dela, constrói e puxa um caminho até a rua.
 */
public final class PainterVillage {
	/** Área da casa no desenho dela: a frente é +z, a porta fica em x = 8 e o gramado em y = -1. */
	private static final int X0 = -1;
	private static final int X1 = 17;
	private static final int Z0 = -12;
	private static final int Z1 = 7;
	/** Até aqui é construção; daqui para a frente é jardim. */
	private static final int YARD = 3;
	private static final int DOOR_X = 8;
	private static final int TOP = 26;
	/** Quanto o terreno em volta é suavizado. */
	private static final int SLOPE = 5;
	/** Distância em volta da vila em que se procura terreno. */
	private static final int AROUND = 30;
	private static final int NONE = Integer.MIN_VALUE;
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	private static final Set<Block> GROUND = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL,
			Blocks.ROOTED_DIRT, Blocks.MYCELIUM, Blocks.MOSS_BLOCK, Blocks.MUD, Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL,
			Blocks.CLAY, Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.TUFF, Blocks.DEEPSLATE,
			Blocks.SNOW_BLOCK, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.TERRACOTTA);
	private static final Set<Block> STREET = Set.of(Blocks.DIRT_PATH, Blocks.SMOOTH_SANDSTONE);

	/** Uma vila e a porta da casa que ficou nela. */
	public record House(long village, BlockPos door, Direction facing) {
		private static final Codec<House> CODEC = RecordCodecBuilder.create(house -> house.group(
				Codec.LONG.fieldOf("village").forGetter(House::village),
				BlockPos.CODEC.fieldOf("door").forGetter(House::door),
				Direction.CODEC.fieldOf("facing").forGetter(House::facing)).apply(house, House::new));
	}

	private static final class Houses extends SavedData {
		private static final Codec<Houses> CODEC = House.CODEC.listOf().xmap(Houses::new, houses -> houses.list);
		private static final SavedDataType<Houses> TYPE =
				new SavedDataType<>(SteelAndBlood.id("casas_do_moldureiro"), Houses::new, CODEC, null);
		private final List<House> list;

		private Houses() {
			list = new ArrayList<>();
		}

		private Houses(List<House> list) {
			this.list = new ArrayList<>(list);
		}

		private boolean has(long village) {
			return list.stream().anyMatch(house -> house.village == village);
		}
	}

	private static final class Waiting {
		private final StructureStart start;
		private int tries;
		/** Voltas esperando o resto da vila carregar. */
		private int patience;

		private Waiting(StructureStart start) {
			this.start = start;
		}
	}

	/** Um terreno escolhido: onde fica o ponto (0, 0, 0) do desenho, virado para que lado. */
	private record Site(BlockPos origin, Rotation rotation, int[] street, double score) {
		private BlockPos at(int x, int y, int z) {
			return origin.offset(new BlockPos(x, y, z).rotate(rotation));
		}
	}

	private static final Map<Long, Waiting> WAITING = new HashMap<>();
	/** Quem usou o comando e quer ir para a casa assim que ela ficar pronta. */
	private static final Map<UUID, Integer> VISITORS = new HashMap<>();
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("sab");
	private static Map<BlockPos, BlockState> plan;

	private PainterVillage() {
	}

	public static void initialize() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, fresh) -> {
			if (level.dimension() != Level.OVERWORLD || chunk.getAllStarts().isEmpty()) {
				return;
			}

			for (StructureStart start : chunk.getAllStarts().values()) {
				if (!start.getPieces().isEmpty() && isVillage(level, start)) {
					WAITING.putIfAbsent(start.getChunkPos().pack(), new Waiting(start));
				}
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			WAITING.clear();
			VISITORS.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 7) {
				tick(server.overworld());
			}
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("moldureiro").executes(context -> {
							visit(context.getSource().getPlayerOrException());
							return 1;
						}))));
	}

	private static boolean isVillage(ServerLevel level, StructureStart start) {
		return level.registryAccess().lookupOrThrow(Registries.STRUCTURE).wrapAsHolder(start.getStructure())
				.is(StructureTags.VILLAGE);
	}

	private static Houses houses(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(Houses.TYPE);
	}

	/** Casas que já existem neste mundo. */
	public static List<House> all(ServerLevel level) {
		return List.copyOf(houses(level).list);
	}

	// ---- o comando /sab moldureiro

	private static void visit(ServerPlayer player) {
		ServerLevel level = player.level().getServer().overworld();
		BlockPos from = player.level() == level ? player.blockPosition() : BlockPos.ZERO;
		House known = houses(level).list.stream().filter(house -> house.door.distSqr(from) < 1500.0 * 1500)
				.min(java.util.Comparator.comparingDouble(house -> house.door.distSqr(from))).orElse(null);

		if (known != null) {
			goTo(player, level, known);
			return;
		}

		BlockPos village = level.findNearestMapStructure(StructureTags.VILLAGE, from, 100, false);

		if (village == null) {
			player.sendSystemMessage(Component.translatable("message.sab.framer.no_village"));
			return;
		}

		level.getChunk(village.getX() >> 4, village.getZ() >> 4);
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, village.getX(), village.getZ());
		player.teleportTo(level, village.getX() + 0.5, y + 1, village.getZ() + 0.5, Set.of(), 0, 0, true);
		player.sendSystemMessage(Component.translatable("message.sab.framer.looking"));
		VISITORS.put(player.getUUID(), 90);
	}

	private static void goTo(ServerPlayer player, ServerLevel level, House house) {
		BlockPos at = house.door.relative(house.facing, 9);
		level.getChunk(at.getX() >> 4, at.getZ() >> 4);
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
		player.teleportTo(level, at.getX() + 0.5, y, at.getZ() + 0.5, Set.of(), house.facing.getOpposite().toYRot(), 0, true);
	}

	// ---- quando a vila carrega

	private static void tick(ServerLevel level) {
		if (!WAITING.isEmpty()) {
			Houses houses = houses(level);

			List<Waiting> all = new ArrayList<>(WAITING.values());
			// quem tentou menos vai primeiro: uma vila difícil não segura as outras
			all.sort(java.util.Comparator.comparingInt(waiting -> waiting.tries));

			for (Waiting waiting : all) {
				long village = waiting.start.getChunkPos().pack();

				if (houses.has(village)) {
					WAITING.remove(village);
					continue;
				}

				if (!isAround(level, waiting)) {
					continue;
				}

				// começa exigente e vai aceitando terreno mais torto, porque toda vila precisa ter o Moldureiro
				Site site = search(level, waiting.start, 3 + waiting.tries / 2);
				waiting.tries++;

				if (site != null) {
					House house = build(level, site, village);
					houses.list.add(house);
					houses.setDirty();
					WAITING.remove(village);
				}

				break; // uma vila por vez
			}
		}

		if (!VISITORS.isEmpty()) {
			VISITORS.entrySet().removeIf(visitor -> {
				ServerPlayer player = level.getServer().getPlayerList().getPlayer(visitor.getKey());

				if (player == null) {
					return true;
				}

				for (House house : houses(level).list) {
					if (house.door.distSqr(player.blockPosition()) < 300 * 300) {
						goTo(player, level, house);
						return true;
					}
				}

				visitor.setValue(visitor.getValue() - 1);
				return visitor.getValue() <= 0;
			});
		}
	}

	/** Espera a vila inteira carregar; se o mundo carrega pouco de cada vez, contenta-se com o meio dela. */
	private static boolean isAround(ServerLevel level, Waiting waiting) {
		BoundingBox box = waiting.start.getBoundingBox();
		int total = 0;
		int loaded = 0;

		for (int x = box.minX() - AROUND >> 4; x <= box.maxX() + AROUND >> 4; x++) {
			for (int z = box.minZ() - AROUND >> 4; z <= box.maxZ() + AROUND >> 4; z++) {
				total++;
				loaded += level.hasChunk(x, z) ? 1 : 0;
			}
		}

		if (loaded < total * 0.45) {
			return false;
		}

		return loaded == total || ++waiting.patience > 12;
	}

	/** Altura do chão de verdade, por baixo de árvores e plantas; NONE em água, construção ou pedaço não carregado. */
	private static int ground(ServerLevel level, int x, int z) {
		if (!level.hasChunk(x >> 4, z >> 4)) {
			return NONE;
		}

		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x,
				level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);

		for (int i = 0; i < 40; i++, pos.move(Direction.DOWN)) {
			BlockState state = level.getBlockState(pos);

			if (GROUND.contains(state.getBlock())) {
				return pos.getY();
			}

			if (!state.getFluidState().isEmpty() || !isWild(level, pos, state)) {
				return NONE;
			}
		}

		return NONE;
	}

	private static boolean isTree(BlockState state) {
		return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES);
	}

	/** Coisa da natureza que pode sair do caminho: ar, planta, neve, árvore. */
	private static boolean isWild(ServerLevel level, BlockPos pos, BlockState state) {
		return state.isAir() || isTree(state) || state.canBeReplaced() || state.is(Blocks.SNOW) || state.is(Blocks.BEE_NEST)
				|| state.is(Blocks.CACTUS) || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.RED_MUSHROOM_BLOCK)
				|| state.is(Blocks.MUSHROOM_STEM) || !state.hasBlockEntity() && state.getDestroySpeed(level, pos) == 0
						&& state.getCollisionShape(level, pos).isEmpty() && !state.is(BlockTags.CROPS);
	}

	private static Site search(ServerLevel level, StructureStart start, int tolerance) {
		BoundingBox box = start.getBoundingBox();
		int left = box.minX() - AROUND;
		int back = box.minZ() - AROUND;
		int width = box.getXSpan() + 2 * AROUND;
		int depth = box.getZSpan() + 2 * AROUND;
		int[] height = new int[width * depth];
		boolean[] taken = new boolean[width * depth];
		List<int[]> street = new ArrayList<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int z = 0; z < depth; z++) {
			for (int x = 0; x < width; x++) {
				height[z * width + x] = ground(level, left + x, back + z);
			}
		}

		for (StructurePiece piece : start.getPieces()) {
			BoundingBox part = piece.getBoundingBox();
			boolean road = piece.toString().contains("streets");
			int grow = road ? 0 : 1;

			for (int z = part.minZ() - grow; z <= part.maxZ() + grow; z++) {
				for (int x = part.minX() - grow; x <= part.maxX() + grow; x++) {
					taken[(z - back) * width + x - left] = true;

					if (road && level.hasChunk(x >> 4, z >> 4)) {
						int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;

						if (STREET.contains(level.getBlockState(pos.set(x, y, z)).getBlock())) {
							street.add(new int[] { x, y, z });
						}
					}
				}
			}
		}

		if (street.isEmpty()) {
			BlockPos center = box.getCenter();
			street.add(new int[] { center.getX(), center.getY(), center.getZ() });
		}

		Site best = null;
		int count = ((X1 - X0 + 2) / 2 + 1) * ((Z1 - Z0 + 2) / 2 + 1);
		int[] heights = new int[count];
		int[][] cells = new int[4][count];
		BlockPos[] middles = new BlockPos[4];

		for (Rotation rotation : Rotation.values()) {
			BlockPos middle = new BlockPos((X0 + X1) / 2, 0, (Z0 + Z1) / 2).rotate(rotation);
			middles[rotation.ordinal()] = middle;
			int i = 0;

			for (int z = Z0 - 1; z <= Z1 + 1; z += 2) {
				for (int x = X0 - 1; x <= X1 + 1; x += 2) {
					BlockPos cell = new BlockPos(x, 0, z).rotate(rotation);
					cells[rotation.ordinal()][i++] = (cell.getZ() - middle.getZ()) * width + cell.getX() - middle.getX();
				}
			}

			count = i;
		}

		int margin = Z1 - Z0;

		for (int cz = margin; cz < depth - margin; cz += 3) {
			for (int cx = margin; cx < width - margin; cx += 3) {
				if (height[cz * width + cx] == NONE || taken[cz * width + cx]) {
					continue;
				}

				for (Rotation rotation : Rotation.values()) {
					// (cx, cz) é o meio do terreno
					BlockPos middle = middles[rotation.ordinal()];
					int ox = left + cx - middle.getX();
					int oz = back + cz - middle.getZ();
					boolean good = true;
					int center = cz * width + cx;

					for (int i = 0; i < count; i++) {
						int cell = center + cells[rotation.ordinal()][i];

						if (taken[cell] || height[cell] == NONE) {
							good = false;
							break;
						}

						heights[i] = height[cell];
					}

					if (!good) {
						continue;
					}

					Arrays.sort(heights, 0, count);
					int floor = heights[count / 2];

					if (heights[count - 1] - heights[0] > tolerance) {
						continue;
					}

					double score = 0;

					for (int i = 0; i < count; i++) {
						score += Math.abs(heights[i] - floor) * 4.0 / count;
					}

					score += heights[count - 1] - heights[0];
					BlockPos gate = new BlockPos(DOOR_X, 0, Z1 + 1).rotate(rotation).offset(ox, floor, oz);
					Direction facing = rotation.rotate(Direction.SOUTH);
					int[] near = null;
					double nearest = Double.MAX_VALUE;

					for (int i = 0; i < street.size(); i += street.size() > 400 ? 3 : 1) {
						int[] cell = street.get(i);
						double dx = cell[0] - gate.getX();
						double dz = cell[2] - gate.getZ();
						// caminho que sai da porta para a frente vale mais que o que dá a volta na casa
						double ahead = dx * facing.getStepX() + dz * facing.getStepZ();
						double distance = Math.sqrt(dx * dx + dz * dz) + (ahead < 0 ? 12 - ahead : 0)
								+ Math.abs(cell[1] - floor) * 2;

						if (distance < nearest) {
							nearest = distance;
							near = cell;
						}
					}

					score += nearest * 0.6;
					// o caminho não pode passar por dentro da casa de ninguém
					int steps = (int) nearest;

					for (int i = 1; i < steps - 2; i++) {
						int gx = gate.getX() + (near[0] - gate.getX()) * i / steps - left;
						int gz = gate.getZ() + (near[2] - gate.getZ()) * i / steps - back;

						if (gx >= 0 && gz >= 0 && gx < width && gz < depth && height[gz * width + gx] == NONE) {
							score += 3;
						}
					}

					if (best == null || score < best.score) {
						best = new Site(new BlockPos(ox, floor + 1, oz), rotation, near, score);
					}
				}
			}
		}

		return best;
	}

	// ---- a obra

	private static synchronized Map<BlockPos, BlockState> plan() {
		if (plan == null) {
			try (BufferedReader in = new BufferedReader(new InputStreamReader(
					new GZIPInputStream(PainterVillage.class.getResourceAsStream("/sab_vila/casa.txt.gz")),
					StandardCharsets.UTF_8))) {
				BlockState[] palette = new BlockState[Integer.parseInt(in.readLine())];

				for (int i = 0; i < palette.length; i++) {
					palette[i] = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, in.readLine(), false).blockState();
				}

				Map<BlockPos, BlockState> read = new java.util.LinkedHashMap<>();
				String line;

				while ((line = in.readLine()) != null) {
					String[] p = line.split(" ");
					read.put(new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])),
							palette[Integer.parseInt(p[3])]);
				}

				plan = Collections.unmodifiableMap(read);
			} catch (IOException | CommandSyntaxException e) {
				throw new IllegalStateException("Casa do Moldureiro com problema: " + e.getMessage(), e);
			}
		}

		return plan;
	}

	private static House build(ServerLevel level, Site site, long village) {
		int floor = site.origin.getY() - 1;
		BlockState top = surface(level, site);
		boolean sandy = top.is(Blocks.SAND) || top.is(Blocks.RED_SAND);
		BlockState under = top.is(Blocks.SAND) ? Blocks.SANDSTONE.defaultBlockState()
				: top.is(Blocks.RED_SAND) ? Blocks.RED_SANDSTONE.defaultBlockState() : Blocks.DIRT.defaultBlockState();
		prepare(level, site, floor, top, under);

		boolean snowy = cold(level, site.at(DOOR_X, 1, Z1));

		for (Map.Entry<BlockPos, BlockState> piece : plan().entrySet()) {
			BlockPos local = piece.getKey();
			BlockState state = piece.getValue().rotate(site.rotation);
			BlockPos at = site.at(local.getX(), local.getY(), local.getZ());

			if (local.getY() < 0 && local.getZ() >= 2 && sandy) {
				state = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
			}

			// flor não nasce na areia
			if (local.getY() == 0 && local.getZ() > YARD && !state.canSurvive(level, at)) {
				continue;
			}

			level.setBlock(at, state, QUIET);
		}

		// agora que tudo está no lugar, vidraças, cercas e escadas se encaixam
		for (Map.Entry<BlockPos, BlockState> piece : plan().entrySet()) {
			BlockPos local = piece.getKey();

			if (!piece.getValue().isAir()) {
				BlockPos at = site.at(local.getX(), local.getY(), local.getZ());
				BlockState now = level.getBlockState(at);
				BlockState fitted = Block.updateFromNeighbourShapes(now, level, at);

				if (fitted != now) {
					level.setBlock(at, fitted, QUIET);
				}
			}
		}

		Direction facing = site.rotation.rotate(Direction.SOUTH);
		path(level, site.at(DOOR_X, -1, Z1 + 1), site.street, facing, sandy);

		tidy(level, site, floor);

		if (snowy) {
			snow(level, site);
		}

		BlockPos sign = site.at(11, 0, 5);
		ForgeCave.writeSign(level, sign, "Ateliê do", "Moldureiro", "", "Cuidado: tinta");
		fill(level, site.at(11, 1, -2));
		MoldureiroEntity framer = ModEntities.FRAMER.create(level, EntitySpawnReason.STRUCTURE);

		if (framer != null) {
			BlockPos home = site.at(5, 1, -7);
			framer.setHome(Vec3.atBottomCenterOf(home).add(Vec3.atLowerCornerOf(facing.getCounterClockWise().getUnitVec3i())
					.scale(0.4)), facing.toYRot());
			framer.setCustomName(Component.translatable("entity.sab.moldureiro"));
			framer.setCustomNameVisible(true);
			level.addFreshEntity(framer);
		}

		LOG.info("Casa do Moldureiro em {} (nota {})", site.at(DOOR_X, 1, 0), site.score);
		return new House(village, site.at(DOOR_X, 1, 0), facing);
	}

	/** O que sobrou solto no ar depois da obra (areia, terra, folha) sai: nada flutua em volta da casa. */
	private static void tidy(ServerLevel level, Site site, int floor) {
		int around = SLOPE + 5;
		BoundingBox box = BoundingBox.fromCorners(site.at(X0 - around, 0, Z0 - around), site.at(X1 + around, 0, Z1 + around));
		int low = floor - 14;
		int high = floor + TOP + 8;
		Set<BlockPos> loose = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();

		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), low, box.minZ(), box.maxX(), high, box.maxZ())) {
			if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4) || level.getBlockState(pos).isAir()) {
				continue;
			}

			BlockPos at = pos.immutable();

			if (at.getY() == low || at.getX() == box.minX() || at.getX() == box.maxX() || at.getZ() == box.minZ()
					|| at.getZ() == box.maxZ()) {
				queue.add(at);
			} else {
				loose.add(at);
			}
		}

		while (!queue.isEmpty()) {
			BlockPos at = queue.poll();

			for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
				if (loose.remove(near)) {
					queue.add(near.immutable());
				}
			}
		}

		for (BlockPos at : loose) {
			BlockState state = level.getBlockState(at);

			if (GROUND.contains(state.getBlock()) || isWild(level, at, state)) {
				level.setBlock(at, AIR, QUIET);
			}
		}
	}

	/** Neva neste lugar: o terreno mexido precisa ganhar neve de novo. */
	private static boolean cold(ServerLevel level, BlockPos at) {
		return level.getBiome(at).value().coldEnoughToSnow(at, level.getSeaLevel());
	}

	private static void snow(ServerLevel level, Site site) {
		BlockState flake = Blocks.SNOW.defaultBlockState();

		for (int z = Z0 - SLOPE; z <= Z1 + SLOPE; z++) {
			for (int x = X0 - SLOPE; x <= X1 + SLOPE; x++) {
				BlockPos cell = site.at(x, 0, z);

				if (!level.hasChunk(cell.getX() >> 4, cell.getZ() >> 4)) {
					continue;
				}

				BlockPos at = cell.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING, cell.getX(), cell.getZ()));
				BlockState below = level.getBlockState(at.below());

				if (level.getBlockState(at).isAir() && !STREET.contains(below.getBlock()) && !below.is(Blocks.CAMPFIRE)
						&& flake.canSurvive(level, at)) {
					level.setBlock(at, flake, QUIET);

					if (below.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY)) {
						level.setBlock(at.below(), below.setValue(
								net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY, true), QUIET);
					}
				}
			}
		}
	}

	/** O chão mais comum do terreno, para o que for mexido ficar igual ao resto. */
	private static BlockState surface(ServerLevel level, Site site) {
		Map<Block, Integer> seen = new HashMap<>();

		for (int z = Z0 - 1; z <= Z1 + 1; z += 2) {
			for (int x = X0 - 1; x <= X1 + 1; x += 2) {
				BlockPos cell = site.at(x, 0, z);
				int y = ground(level, cell.getX(), cell.getZ());

				if (y != NONE) {
					seen.merge(level.getBlockState(cell.atY(y)).getBlock(), 1, Integer::sum);
				}
			}
		}

		Block most = seen.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(Blocks.GRASS_BLOCK);
		return (most == Blocks.STONE || most == Blocks.DIRT ? Blocks.GRASS_BLOCK : most).defaultBlockState();
	}

	/** Tira árvores e morro, enche buraco e deixa a beirada do terreno descer aos poucos. */
	private static void prepare(ServerLevel level, Site site, int floor, BlockState top, BlockState under) {
		Set<BlockPos> logs = new HashSet<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int z = Z0 - SLOPE; z <= Z1 + SLOPE; z++) {
			for (int x = X0 - SLOPE; x <= X1 + SLOPE; x++) {
				int out = Math.max(Math.max(X0 - x, x - X1), Math.max(Z0 - z, z - Z1));
				BlockPos cell = site.at(x, 0, z);
				int now = ground(level, cell.getX(), cell.getZ());

				if (now == NONE) {
					continue;
				}

				int wanted = out <= 0 ? floor : clamp(now, floor - out, floor + out);
				int roof = out <= 0 ? floor + TOP : out == 1 ? floor + TOP : wanted + 1;

				if (out > 1 && wanted == now) {
					continue;
				}

				for (int y = Math.max(roof, now); y > wanted; y--) {
					BlockState state = level.getBlockState(pos.set(cell.getX(), y, cell.getZ()));

					if (state.is(BlockTags.LOGS)) {
						logs.add(pos.immutable());
					} else if (!state.isAir() && (y <= now && !state.is(Blocks.BEDROCK) || y > now && isWild(level, pos, state))) {
						level.setBlock(pos, AIR, QUIET);
					}
				}

				for (int y = Math.min(now, wanted); y < wanted; y++) {
					level.setBlock(pos.set(cell.getX(), y, cell.getZ()), under, QUIET);
				}

				if (now != wanted) {
					level.setBlock(pos.set(cell.getX(), wanted, cell.getZ()), top, QUIET);
				}
			}
		}

		fell(level, logs);
	}

	private static int clamp(int value, int low, int high) {
		return Math.max(low, Math.min(high, value));
	}

	/** Derruba a árvore inteira, com as folhas: nada de copa flutuando. */
	private static void fell(ServerLevel level, Set<BlockPos> logs) {
		ArrayDeque<BlockPos> queue = new ArrayDeque<>(logs);

		while (!queue.isEmpty() && logs.size() < 1500) {
			BlockPos log = queue.poll();

			for (BlockPos near : BlockPos.betweenClosed(log.offset(-1, -1, -1), log.offset(1, 1, 1))) {
				if (!logs.contains(near) && level.hasChunk(near.getX() >> 4, near.getZ() >> 4)
						&& level.getBlockState(near).is(BlockTags.LOGS)) {
					BlockPos found = near.immutable();
					logs.add(found);
					queue.add(found);
				}
			}
		}

		Set<BlockPos> leaves = new HashSet<>();

		for (BlockPos log : logs) {
			level.setBlock(log, AIR, QUIET);

			for (BlockPos near : BlockPos.betweenClosed(log.offset(-4, -3, -4), log.offset(4, 4, 4))) {
				if (level.hasChunk(near.getX() >> 4, near.getZ() >> 4)) {
					BlockState state = level.getBlockState(near);

					if (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)) {
						leaves.add(near.immutable());
					}
				}
			}
		}

		for (BlockPos leaf : leaves) {
			boolean other = false;

			for (BlockPos near : BlockPos.betweenClosed(leaf.offset(-2, -2, -2), leaf.offset(2, 2, 2))) {
				if (level.getBlockState(near).is(BlockTags.LOGS)) {
					other = true;
					break;
				}
			}

			if (!other) {
				level.setBlock(leaf, AIR, QUIET);
				BlockPos above = leaf.above();

				if (level.getBlockState(above).is(Blocks.SNOW)) {
					level.setBlock(above, AIR, QUIET);
				}
			}
		}
	}

	/** Caminho de terra da porta até a rua da vila, acompanhando o terreno. */
	private static void path(ServerLevel level, BlockPos from, int[] street, Direction facing, boolean sandy) {
		java.util.Random random = new java.util.Random(from.asLong());
		double x = from.getX() + 0.5 - facing.getStepX() * 2;
		double z = from.getZ() + 0.5 - facing.getStepZ() * 2;
		// sai reto da porta e vira aos poucos para a rua
		double dirX = facing.getStepX();
		double dirZ = facing.getStepZ();

		for (int step = 0; step < 90; step++) {
			double dx = street[0] + 0.5 - x;
			double dz = street[2] + 0.5 - z;
			double far = Math.sqrt(dx * dx + dz * dz);

			if (far < 1.2) {
				break;
			}

			double turn = step < 5 ? 0 : 0.3;
			dirX += (dx / far - dirX) * turn;
			dirZ += (dz / far - dirZ) * turn;
			double size = Math.max(0.2, Math.sqrt(dirX * dirX + dirZ * dirZ));
			x += dirX / size * 0.8;
			z += dirZ / size * 0.8;

			for (int side = -1; side <= 1; side++) {
				int cx = (int) Math.floor(x + side * -dirZ / size);
				int cz = (int) Math.floor(z + side * dirX / size);
				int y = ground(level, cx, cz);

				if (y == NONE || side != 0 && random.nextInt(4) == 0) {
					continue;
				}

				BlockPos at = new BlockPos(cx, y, cz);
				BlockState above = level.getBlockState(at.above());

				if (!above.isAir() && !isTree(above) && isWild(level, at.above(), above)) {
					level.setBlock(at.above(), AIR, QUIET);

					if (!level.getBlockState(at.above(2)).isAir() && isWild(level, at.above(2), level.getBlockState(at.above(2)))
							&& !isTree(level.getBlockState(at.above(2)))) {
						level.setBlock(at.above(2), AIR, QUIET);
					}
				}

				if (level.getBlockState(at.above()).isAir()) {
					level.setBlock(at, sandy ? Blocks.SMOOTH_SANDSTONE.defaultBlockState()
							: random.nextInt(6) == 0 ? Blocks.GRAVEL.defaultBlockState() : Blocks.DIRT_PATH.defaultBlockState(), QUIET);
				}
			}
		}
	}

	/** Material de pintura no baú. */
	private static void fill(ServerLevel level, BlockPos at) {
		if (level.getBlockEntity(at) instanceof Container chest) {
			Item[] things = { Items.PAPER, Items.BRUSH, Items.STICK, Items.GOLD_NUGGET, Items.BREAD, Items.PAINTING, Items.STRING };
			int[] amounts = { 6, 1, 5, 7, 3, 1, 4 };
			java.util.Random random = new java.util.Random(at.asLong());
			List<Integer> slots = new ArrayList<>();

			for (int i = 0; i < chest.getContainerSize(); i++) {
				slots.add(i);
			}

			Collections.shuffle(slots, random);

			for (int i = 0; i < things.length; i++) {
				chest.setItem(slots.get(i), new ItemStack(things[i], amounts[i]));
			}
		}
	}
}
