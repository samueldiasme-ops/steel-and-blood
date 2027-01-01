package com.steelandblood.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import com.steelandblood.block.ModBlocks;
import com.steelandblood.block.SwordStandBlockEntity;
import com.steelandblood.entity.BigorninhaEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.SkeletonGuardEntity;

/**
 * Comando /sab caverna: constrói a caverna inteira (com a arena do Ferreiro no canto),
 * sorteia os minérios, coloca os guardas e o garimpeiro.
 */
public class ForgeCave {
	public static final String TRADER_NAME = "Garimpeiro";
	static final String TRADER_TAG = "sab_garimpeiro";

	public static void initialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("caverna").executes(context -> build(context.getSource())))
						.then(Commands.literal("bigorninha").executes(context -> summonAnvil(context.getSource())))));
		CaveData.initialize();
		CaveMountain.initialize();
	}

	/** Uma Bigorninha selvagem a alguns passos, para testar fora da caverna. */
	private static int summonAnvil(CommandSourceStack source) {
		ServerLevel level = source.getLevel();
		Vec3 look = Vec3.directionFromRotation(0, source.getRotation().y);
		Vec3 spot = source.getPosition().add(look.x * 6, 0, look.z * 6);
		BigorninhaEntity anvil = ModEntities.BIGORNINHA.create(level, EntitySpawnReason.COMMAND);
		anvil.snapTo(spot.x, spot.y, spot.z, source.getRotation().y + 180, 0);
		level.addFreshEntity(anvil);
		return 1;
	}

	private static BlockPos point(String[] p, int ax, int ay, int az, BlockPos start, Rotation rotation) {
		return start.offset(new BlockPos((int) Math.floor(Double.parseDouble(p[0])) - ax,
				(int) Math.floor(Double.parseDouble(p[1])) - ay,
				(int) Math.floor(Double.parseDouble(p[2])) - az).rotate(rotation));
	}

	private static int build(CommandSourceStack source) {
		try (InputStream raw = ForgeCave.class.getResourceAsStream("/sab_structures/caverna.gz");
				BufferedReader in = new BufferedReader(
						new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8))) {
			String[] header = in.readLine().split(" ");
			int sx = Integer.parseInt(header[0]);
			int sy = Integer.parseInt(header[1]);
			int sz = Integer.parseInt(header[2]);
			int ax = Integer.parseInt(header[3]);
			int ay = Integer.parseInt(header[4]);
			int az = Integer.parseInt(header[5]);
			String[] c = in.readLine().split(" ");
			int cx = Integer.parseInt(c[0]);
			int cy = Integer.parseInt(c[1]);
			int cz = Integer.parseInt(c[2]);

			ServerLevel level = source.getLevel();
			Direction facing = Direction.fromYRot(source.getRotation().y);
			Rotation rotation = switch (facing) {
				case WEST -> Rotation.CLOCKWISE_90;
				case NORTH -> Rotation.CLOCKWISE_180;
				case EAST -> Rotation.COUNTERCLOCKWISE_90;
				default -> Rotation.NONE;
			};
			BlockPos feet = BlockPos.containing(source.getPosition());
			int bottom = Math.max(feet.getY() - ay, level.getMinY() + 1);
			BlockPos start = new BlockPos(feet.getX(), bottom + ay, feet.getZ()).relative(facing, 2);

			List<String[]> guards = new ArrayList<>();
			for (int i = Integer.parseInt(in.readLine()); i > 0; i--) {
				guards.add(in.readLine().split(" "));
			}
			List<String[]> traders = new ArrayList<>();
			for (int i = Integer.parseInt(in.readLine()); i > 0; i--) {
				traders.add(in.readLine().split(" "));
			}
			List<String[]> marks = new ArrayList<>();
			for (int i = Integer.parseInt(in.readLine()); i > 0; i--) {
				marks.add(in.readLine().split(" "));
			}

			List<String> signs = new ArrayList<>();
			for (int i = Integer.parseInt(in.readLine()); i > 0; i--) {
				signs.add(in.readLine());
			}

			BlockState[] palette = new BlockState[Integer.parseInt(in.readLine())];
			for (int i = 0; i < palette.length; i++) {
				palette[i] = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, in.readLine(), false)
						.blockState().rotate(rotation);
			}

			short[] cells = new short[sx * sy * sz];
			int cell = 0;
			String line;
			while ((line = in.readLine()) != null) {
				int space = line.indexOf(' ');
				int count = Integer.parseInt(line.substring(0, space));
				short index = Short.parseShort(line.substring(space + 1));
				for (int n = 0; n < count; n++) {
					cells[cell++] = index;
				}
			}

			// mede o chão antes de colocar a caverna; a montanha sobe depois, aos poucos
			CaveMountain mountain = CaveMountain.prepare(level, start, rotation, (x, y, z) -> {
				int i = x + ax;
				int j = y + ay;
				int k = z + az;
				return i >= 0 && i < sx && j >= 0 && j < sy && k >= 0 && k < sz && cells[i + sx * (k + sz * j)] >= 0;
			}, source.getEntity() instanceof ServerPlayer owner ? owner : null);

			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
			int placed = 0;
			List<BlockPos> stands = new ArrayList<>();
			for (int i = 0; i < cells.length; i++) {
				if (cells[i] < 0) {
					continue;
				}
				BlockPos offset = new BlockPos(i % sx - ax, i / sx / sz - ay, i / sx % sz - az).rotate(rotation);
				BlockState state = palette[cells[i]];
				level.setBlock(pos.setWithOffset(start, offset), state, flags);
				if (state.is(ModBlocks.SWORD_STAND)) {
					stands.add(pos.immutable());
				}
				if (!state.isAir()) {
					placed++;
				}
			}

			// placas com os recados do caminho
			for (String entry : signs) {
				String[] part = entry.split("\\|", -1);
				writeSign(level, point(part[0].split(" "), ax, ay, az, start, rotation), part[1], part[2], part[3], part[4]);
			}
			// baús e barris com mantimentos
			for (int i = 0; i < cells.length; i++) {
				if (cells[i] >= 0 && (palette[cells[i]].is(Blocks.CHEST) || palette[cells[i]].is(Blocks.BARREL))) {
					BlockPos offset = new BlockPos(i % sx - ax, i / sx / sz - ay, i / sx % sz - az).rotate(rotation);
					loot(level, start.offset(offset), new java.util.Random(i));
				}
			}

			int ores = scatterOres(level, cells, palette, sx, sy, sz, ax, ay, az, cx, cz, start, rotation);

			// suportes: os da arena só liberam quando o Ferreiro morrer
			for (int i = 0; i < stands.size(); i++) {
				if (level.getBlockEntity(stands.get(i)) instanceof SwordStandBlockEntity stand) {
					stand.setSword(new ItemStack(i % 4 == 3 ? Items.DIAMOND_SWORD : i % 2 == 0 ? Items.IRON_SWORD
							: Items.GOLDEN_SWORD));
				}
			}

			BlockPos low = start.offset(new BlockPos(-ax, -ay, -az).rotate(rotation));
			BlockPos high = start.offset(new BlockPos(sx - 1 - ax, sy - 1 - ay, sz - 1 - az).rotate(rotation));
			BoundingBox cave = BoundingBox.fromCorners(low, high);
			BlockPos center = start.offset(new BlockPos(cx - ax, cy - ay, cz - az).rotate(rotation));
			BoundingBox arena = BoundingBox.fromCorners(
					start.offset(new BlockPos(cx - 31 - ax, cy - 1 - ay, cz - 52 - az).rotate(rotation)),
					start.offset(new BlockPos(cx + 31 - ax, cy + 26 - ay, cz + 31 - az).rotate(rotation)));
			BossAreas.add(level, arena);
			// o chefe fica em pé no chão, um bloco acima do piso
			BlockPos door = center.above().offset(new BlockPos(0, 0, -26).rotate(rotation));
			ForgeData.set(level, center.above(), door);
			ForgeArena.placeBoss(level, center.above(), Vec3.atBottomCenterOf(door));

			// guardas novos no lugar dos antigos
			for (SkeletonGuardEntity old : level.getEntitiesOfClass(SkeletonGuardEntity.class, box(cave))) {
				old.discard();
			}
			for (BigorninhaEntity old : level.getEntitiesOfClass(BigorninhaEntity.class, box(cave))) {
				if (!old.isTame()) {
					old.discard();
				}
			}
			for (String[] g : guards) {
				BlockPos at = point(g, ax, ay, az, start, rotation);
				if (g.length > 3) {
					BigorninhaEntity pet = ModEntities.BIGORNINHA.create(level, EntitySpawnReason.COMMAND);
					pet.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
					level.addFreshEntity(pet);
					continue;
				}
				SkeletonGuardEntity guard = ModEntities.SKELETON_GUARD.create(level, EntitySpawnReason.COMMAND);
				guard.setHome(at);
				guard.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
				level.addFreshEntity(guard);
			}

			List<CaveData.Mark> list = new ArrayList<>();
			for (String[] m : marks) {
				list.add(new CaveData.Mark(point(m, ax, ay, az, start, rotation), Integer.parseInt(m[3]),
						Integer.parseInt(m[4])));
			}
			CaveData.set(level, cave, arena, list);

			BlockPos trader = point(traders.get(level.getRandom().nextInt(traders.size())), ax, ay, az, start, rotation);
			spawnTrader(level, trader);

			if (source.getEntity() instanceof ServerPlayer player) {
				player.teleportTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
			}

			mountain.begin();
			MeiCalls.forget(level.getServer());

			int total = placed;
			source.sendSuccess(() -> Component.literal(
					"Caverna criada: " + total + " blocos, " + ores + " minérios"), true);
			return total;
		} catch (IOException | CommandSyntaxException e) {
			source.sendFailure(Component.literal("Não deu para criar a caverna: " + e.getMessage()));
			return 0;
		}
	}

	static void writeSign(ServerLevel level, BlockPos at, String... lines) {
		var server = level.getServer();
		var source = server.createCommandSourceStack().withLevel(level).withSuppressedOutput();
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < 4; i++) {
			text.append(i > 0 ? "," : "").append('"').append(i < lines.length ? lines[i] : "").append('"');
		}
		server.getCommands().performPrefixedCommand(source, "data merge block " + at.getX() + " " + at.getY() + " "
				+ at.getZ() + " {front_text:{messages:[" + text + "]},is_waxed:1b}");
	}

	/** Mantimentos de mineração: tochas, comida, carvão, ferro e, com sorte, ouro ou diamante. */
	static void loot(ServerLevel level, BlockPos at, java.util.Random random) {
		if (!(level.getBlockEntity(at) instanceof Container container)) {
			return;
		}
		ItemStack[] options = { new ItemStack(Items.TORCH, 6 + random.nextInt(12)),
				new ItemStack(Items.BREAD, 2 + random.nextInt(4)), new ItemStack(Items.COAL, 4 + random.nextInt(8)),
				new ItemStack(Items.IRON_INGOT, 2 + random.nextInt(5)), new ItemStack(Items.ARROW, 6 + random.nextInt(10)),
				new ItemStack(Items.GOLD_INGOT, 1 + random.nextInt(3)), new ItemStack(Items.COOKED_BEEF, 2 + random.nextInt(3)),
				new ItemStack(Items.DIAMOND, 1 + random.nextInt(2)) };
		for (int i = 0; i < 4 + random.nextInt(3); i++) {
			int pick = random.nextInt(options.length - (random.nextInt(3) == 0 ? 0 : 1));
			container.setItem(random.nextInt(container.getContainerSize()), options[pick].copy());
		}
	}

	private static AABB box(BoundingBox b) {
		return new AABB(b.minX(), b.minY(), b.minZ(), b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1);
	}

	/** Veios sorteados a cada geração, na rocha que aparece. Ferro, ouro e diamante saem mais que os do mod. */
	private static int scatterOres(ServerLevel level, short[] cells, BlockState[] palette, int sx, int sy, int sz,
			int ax, int ay, int az, int cx, int cz, BlockPos start, Rotation rotation) {
		boolean[] rock = new boolean[palette.length];
		boolean[] open = new boolean[palette.length];
		for (int i = 0; i < palette.length; i++) {
			BlockState s = palette[i];
			rock[i] = s.is(Blocks.DEEPSLATE) || s.is(Blocks.TUFF) || s.is(Blocks.BLACKSTONE) || s.is(Blocks.SMOOTH_BASALT);
			open[i] = s.isAir();
		}

		int[] steps = { 1, -1, sx, -sx, sx * sz, -sx * sz };
		List<Integer> spots = new ArrayList<>();
		for (int i = 0; i < cells.length; i++) {
			if (cells[i] < 0 || !rock[cells[i]]) {
				continue;
			}
			int x = i % sx;
			int z = i / sx % sz;
			if (Math.abs(x - cx) <= 31 && z >= cz - 52) {
				continue; // a arena fica como foi aprovada
			}
			for (int step : steps) {
				int n = i + step;
				if (n >= 0 && n < cells.length && cells[n] >= 0 && open[cells[n]]) {
					spots.add(i);
					break;
				}
			}
		}

		BlockState[] kinds = { Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState(),
				Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState(), ModBlocks.ONIRITA_ORE.defaultBlockState(),
				ModBlocks.UMBRITA_ORE.defaultBlockState() };
		int[] weight = { 34, 23, 19, 14, 10 };
		RandomSource random = level.getRandom();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int total = 0;

		for (int vein = spots.size() / 90; vein > 0; vein--) {
			int roll = random.nextInt(100);
			int kind = 0;
			while (roll >= weight[kind]) {
				roll -= weight[kind++];
			}
			int at = spots.get(random.nextInt(spots.size()));
			for (int size = 2 + random.nextInt(4); size > 0; size--) {
				if (at >= 0 && at < cells.length && cells[at] >= 0 && rock[cells[at]]) {
					BlockPos offset = new BlockPos(at % sx - ax, at / sx / sz - ay, at / sx % sz - az).rotate(rotation);
					level.setBlock(pos.setWithOffset(start, offset), kinds[kind],
							Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					total++;
				}
				at += steps[random.nextInt(steps.length)];
			}
		}

		return total;
	}

	/** O garimpeiro: um só, parado, não leva dano de mob e troca muito a favor do jogador. */
	static void spawnTrader(ServerLevel level, BlockPos at) {
		var server = level.getServer();
		var source = server.createCommandSourceStack().withLevel(level).withSuppressedOutput();
		server.getCommands().performPrefixedCommand(source, "kill @e[type=minecraft:villager,tag=sab_garimpeiro]");

		String offers = offer("minecraft:raw_iron", 4, "minecraft:gold_ingot", 1)
				+ "," + offer("minecraft:raw_gold", 3, "minecraft:diamond", 1)
				+ "," + offer("minecraft:diamond", 3, "sab:onirita_ingot", 1)
				+ "," + offer("sab:onirita_ingot", 4, "sab:umbrita_ingot", 1)
				+ "," + offer("minecraft:raw_iron", 6, "minecraft:diamond_pickaxe", 1)
				+ "," + offer("minecraft:gold_ingot", 1, "minecraft:cooked_beef", 8)
				+ "," + offer("minecraft:raw_iron", 2, "minecraft:torch", 16);
		server.getCommands().performPrefixedCommand(source, "summon minecraft:villager " + (at.getX() + 0.5) + " "
				+ at.getY() + " " + (at.getZ() + 0.5) + " {NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,"
				+ "Tags:[\"sab_garimpeiro\"],CustomName:\"" + TRADER_NAME + "\",CustomNameVisible:1b,"
				+ "VillagerData:{profession:\"minecraft:toolsmith\",level:5,type:\"minecraft:swamp\"},Xp:250,"
				+ "Offers:{Recipes:[" + offers + "]}}");
	}

	static String offer(String buy, int buyCount, String sell, int sellCount) {
		return "{buy:{id:\"" + buy + "\",count:" + buyCount + "},sell:{id:\"" + sell + "\",count:" + sellCount
				+ "},maxUses:99999,rewardExp:0b,priceMultiplier:0.0f}";
	}

	/** Nenhum mob persegue o garimpeiro. */
	static void protectTrader(ServerLevel level, BoundingBox cave) {
		for (Mob mob : level.getEntitiesOfClass(Mob.class, box(cave))) {
			if (mob.getTarget() != null && mob.getTarget().getCustomName() != null
					&& TRADER_NAME.equals(mob.getTarget().getCustomName().getString())) {
				mob.setTarget(null);
			}
		}
	}
}
