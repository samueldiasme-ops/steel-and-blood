package com.steelandblood.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.block.SwordStandBlockEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.SkeletonGuardEntity;

/** O Reino do Quadro: entrar, voltar e dar vida ao que o mapa só desenha (baús, placas, moradores, chefe). */
public final class PaintedKingdom {
	public static final ResourceKey<Level> LEVEL =
			ResourceKey.create(Registries.DIMENSION, SteelAndBlood.id("quadro"));

	/** De onde cada jogador entrou no quadro. */
	private static final class Doors extends SavedData {
		private static final Codec<Doors> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, GlobalPos.CODEC)
				.xmap(Doors::new, doors -> doors.from);
		private static final SavedDataType<Doors> TYPE =
				new SavedDataType<>(SteelAndBlood.id("quadro_portas"), Doors::new, CODEC, null);
		private final Map<UUID, GlobalPos> from;

		private Doors() {
			from = new HashMap<>();
		}

		private Doors(Map<UUID, GlobalPos> from) {
			this.from = new HashMap<>(from);
		}
	}

	/** Chunks recém-pintados que ainda precisam ganhar vida. */
	private static final Queue<ChunkPos> FRESH = new ArrayDeque<>();

	public static void initialize() {
		Registry.register(BuiltInRegistries.BIOME_SOURCE, SteelAndBlood.id("quadro"), PaintedBiomes.CODEC);
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, SteelAndBlood.id("quadro"), PaintedGenerator.CODEC);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("quadro").executes(context -> {
							ServerPlayer player = context.getSource().getPlayerOrException();

							if (player.level().dimension() == LEVEL) {
								leave(player);
							} else {
								enter(player);
							}

							return 1;
						}))));
		ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
			if (level.dimension() == LEVEL) {
				FRESH.add(chunk.getPos());
			}
		});
		MapPatch.initialize();
		ServerTickEvents.END_SERVER_TICK.register(PaintedKingdom::tick);
		// quem morre no reino volta na vila, e não fora do quadro
		ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> {
			if (!alive && old.level().dimension() == LEVEL && player.level().dimension() != LEVEL) {
				arrive(player, player.level().getServer().getLevel(LEVEL));
			}
		});
	}

	/** Entra no quadro, na vila; na primeira vez, prepara a caverna do Ferreiro. */
	public static void enter(ServerPlayer player) {
		enter(player, GlobalPos.of(player.level().dimension(), player.blockPosition()));
	}

	/** O mesmo, dizendo onde o jogador sai na volta (na frente do quadro que ele atravessou). */
	public static void enter(ServerPlayer player, GlobalPos back) {
		MinecraftServer server = player.level().getServer();
		ServerLevel kingdom = server.getLevel(LEVEL);

		if (kingdom == null) {
			player.sendSystemMessage(Component.literal("O Reino do Quadro não abriu neste mundo."));
			return;
		}

		Doors doors = server.overworld().getDataStorage().computeIfAbsent(Doors.TYPE);
		doors.from.put(player.getUUID(), back);
		doors.setDirty();
		prepare(kingdom);
		arrive(player, kingdom);
	}

	private static void arrive(ServerPlayer player, ServerLevel kingdom) {
		BlockPos arrival = PaintedMap.get().point("chegada");
		player.teleportTo(kingdom, arrival.getX() + 0.5, arrival.getY(), arrival.getZ() + 0.5, Set.of(), 180, 0, true);
		kingdom.playSound(null, arrival, SoundEvents.PAINTING_PLACE, SoundSource.PLAYERS, 1.5F, 0.6F);
	}

	public static void leave(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		GlobalPos back = server.overworld().getDataStorage().computeIfAbsent(Doors.TYPE).from.get(player.getUUID());
		ServerLevel level = back == null ? server.overworld() : server.getLevel(back.dimension());
		BlockPos at = back == null ? new BlockPos(0, 100, 0) : back.pos();
		player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(),
				DreamPaintings.yawAt(level, at, player.getYRot()), 0, true);
		level.playSound(null, at, SoundEvents.PAINTING_PLACE, SoundSource.PLAYERS, 1.5F, 0.8F);
	}

	private static BoundingBox box(PaintedMap.Note note) {
		String[] end = note.rest().split(" ");
		return BoundingBox.fromCorners(note.pos(), new BlockPos(Integer.parseInt(end[0]), Integer.parseInt(end[1]),
				Integer.parseInt(end[2])));
	}

	/** Diz ao mundo onde ficam a caverna, a arena e o caminho do som do martelo. */
	private static void prepare(ServerLevel level) {
		PaintedMap map = PaintedMap.get();

		if (ForgeData.center(level).isPresent()) {
			return;
		}

		BoundingBox arena = box(map.notes("arena").get(0));
		ForgeData.set(level, map.point("centro"), map.point("porta"));
		BossAreas.add(level, arena);
		List<CaveData.Mark> marks = new ArrayList<>();

		for (PaintedMap.Note note : map.notes("marco")) {
			String[] rest = note.rest().split(" ");
			marks.add(new CaveData.Mark(note.pos(), Integer.parseInt(rest[0]), Integer.parseInt(rest[1])));
		}

		CaveData.set(level, box(map.notes("caverna").get(0)), arena, marks);
	}

	private static void tick(MinecraftServer server) {
		ServerLevel level = server.getLevel(LEVEL);

		if (level == null) {
			FRESH.clear();
			return;
		}

		for (int i = 0; i < 12 && !FRESH.isEmpty(); i++) {
			ChunkPos chunk = FRESH.poll();

			if (level.hasChunk(chunk.x(), chunk.z())) {
				awaken(level, chunk);
			}
		}

		// o mundo pode ter fechado antes de o templo ficar pronto
		if (temple == null && level.getGameTime() % 40 == 0 && level.isPositionEntityTicking(PaintedMap.get().point("templo"))
				&& MapPatch.isTempleReady(level)
				&& level.getEntities(com.steelandblood.entity.ModEntities.LIGHT_TEMPLE, entity -> true).isEmpty()) {
			temple = level;
		}

		if (temple == level) {
			raiseTemple(level);
		}

		MapPatch.tick(level);
		PapaSpawner.tick(level);
		CaveKeepers.tick(level);
		LakeSpawner.tick(level);
		DesertSpawner.tick(level);
		PeakSpawner.tick(level);
		Morning.tick(level);
		Storm.tick(level);
		DesertSun.tick(level);
		Atelier.tick(level);
		Cogs.tick(level);
		CaveMap.tick(level);
		KingdomMap.tick(level);
		ToyTower.tick(level);
		DuckBath.tick(level);
		SoldierYard.tick(level);
		BossDrawings.tick(level);

		if (server.getTickCount() % 4 != 0) {
			return;
		}

		BlockPos frame = PaintedMap.get().point("volta");

		for (ServerPlayer player : List.copyOf(level.players())) {
			Vec3 at = player.position();

			if (Math.abs(at.x - frame.getX() - 0.5) < 3.5 && Math.abs(at.z - frame.getZ() - 0.5) < 0.6
					&& at.y > frame.getY() && at.y < frame.getY() + 7 && !player.isSpectator()) {
				leave(player);
			} else if (at.distanceTo(Vec3.atCenterOf(frame)) < 40) {
				level.sendParticles(ParticleTypes.END_ROD, frame.getX() + 0.5, frame.getY() + 4.5, frame.getZ() + 0.5, 2, 1.6,
						2.0, 0.1, 0.01);
			}
		}
	}

	/** Espera o templo inteiro estar carregado para montar o tabuleiro. */
	private static ServerLevel temple;

	private static void raiseTemple(ServerLevel level) {
		BlockPos origin = PaintedMap.get().point("templo");

		for (int x = 0; x <= 48; x += 16) {
			for (int z = 0; z <= 48; z += 16) {
				if (level.getChunkSource().getChunkNow(origin.getX() + x >> 4, origin.getZ() + z >> 4) == null) {
					return;
				}
			}
		}

		if (level.isPositionEntityTicking(origin)) {
			temple = null;
			LightTemple.place(level, origin, templeVariant(level));
		}
	}

	/** Cada mundo tem o seu tabuleiro. */
	static int templeVariant(ServerLevel level) {
		return new Random(level.getSeed() ^ 0x1A2B).nextInt(LightPuzzle.count());
	}

	private static boolean inside(ChunkPos chunk, BlockPos pos) {
		return pos.getX() >> 4 == chunk.x() && pos.getZ() >> 4 == chunk.z();
	}

	/** Baús com itens, placas escritas, espadas, moradores e bichos deste pedaço do mapa. */
	private static void awaken(ServerLevel level, ChunkPos chunk) {
		PaintedMap map = PaintedMap.get();
		Random random = new Random(level.getSeed() ^ chunk.x() * 341873128712L ^ chunk.z() * 132897987541L);
		var loaded = level.getChunk(chunk.x(), chunk.z());
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int s = 0; s < loaded.getSections().length; s++) {
			var section = loaded.getSections()[s];

			if (!section.maybeHas(BlockState::hasBlockEntity)) {
				continue;
			}

			for (int i = 0; i < 4096; i++) {
				BlockState state = section.getBlockState(i & 15, i >> 8, i >> 4 & 15);

				if (!state.hasBlockEntity()) {
					continue;
				}

				pos.set(chunk.getMinBlockX() + (i & 15), s * 16 + (i >> 8), chunk.getMinBlockZ() + (i >> 4 & 15));
				var entity = level.getBlockEntity(pos);

				if (entity instanceof SwordStandBlockEntity stand) {
					int k = random.nextInt(12);
					stand.setSword(new ItemStack(k == 0 ? Items.NETHERITE_SWORD : k < 4 ? Items.DIAMOND_SWORD
							: k < 8 ? Items.IRON_SWORD : Items.GOLDEN_SWORD));
				} else if (state.is(Blocks.CHEST) || state.is(Blocks.BARREL)) {
					Treasure.fill(level, pos.immutable(), random);
				}

				level.sendBlockUpdated(pos, state, state, 2);
			}
		}

		for (PaintedMap.Note note : map.notes("placa")) {
			if (inside(chunk, note.pos())) {
				ForgeCave.writeSign(level, note.pos(), note.rest().split("\\|", -1));
			}
		}

		for (PaintedMap.Note note : map.notes("ente")) {
			if (inside(chunk, note.pos())) {
				spawn(level, note);
			}
		}

		List<PaintedMap.Note> traders = map.notes("garimpeiro");
		BlockPos trader = traders.get(Math.floorMod(level.getSeed(), traders.size())).pos();

		if (inside(chunk, trader)) {
			ForgeCave.spawnTrader(level, trader);
		}

		if (inside(chunk, map.point("cama"))) {
			BedArena.place(level, map.point("cama"));
		}

		if (inside(chunk, map.point("polvo"))) {
			DrainArena.place(level, map.point("polvo"));
		}

		if (inside(chunk, map.point("faroleiro"))) {
			KeeperArena.place(level, map.point("faroleiro"));
		}

		if (inside(chunk, map.point("castelo"))) {
			CastleArena.place(level, map.point("castelo"));
		}

		if (inside(chunk, map.point("bailarina"))) {
			MirrorLake.place(level, map.point("bailarina"));
		}

		if (inside(chunk, map.point("soldado"))) {
			SoldierYard.place(level, map.point("soldado"));
		}

		if (inside(chunk, map.point("templo"))) {
			temple = level;
		}

		if (inside(chunk, map.point("centro"))) {
			ForgeArena.placeBoss(level, map.point("centro"), Vec3.atBottomCenterOf(map.point("porta")));
		}
	}

	static void spawn(ServerLevel level, PaintedMap.Note note) {
		String[] p = note.rest().split(" ");
		Vec3 at = new Vec3(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]));
		float yaw = Float.parseFloat(p[4]);

		if (p[0].equals("aliado")) {
			ally(level, at, p[5]);
			return;
		}

		var type = switch (p[0]) {
			case "esqueleto" -> ModEntities.SKELETON_GUARD;
			case "bigorninha" -> ModEntities.BIGORNINHA;
			default -> BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.parse(p[0]));
		};

		if (type.create(level, EntitySpawnReason.CHUNK_GENERATION) instanceof Mob mob) {
			mob.snapTo(at.x, at.y, at.z, yaw, 0);
			mob.setYHeadRot(yaw);

			if (mob instanceof SkeletonGuardEntity guard) {
				guard.setHome(note.pos());
			} else {
				mob.finalizeSpawn(level, level.getCurrentDifficultyAt(note.pos()), EntitySpawnReason.CHUNK_GENERATION, null);
			}

			mob.setPersistenceRequired();
			level.addFreshEntity(mob);
		}
	}

	/** Os três primeiros aliados da vila. As trocas são provisórias. */
	private static void ally(ServerLevel level, Vec3 at, String who) {
		String offers = switch (who) {
			case "ferreiro" -> ForgeCave.offer("minecraft:iron_ingot", 12, "minecraft:iron_pickaxe", 1) + ","
					+ ForgeCave.offer("sab:onirita_ingot", 3, "minecraft:diamond", 4) + ","
					+ ForgeCave.offer("minecraft:gold_ingot", 6, "sab:onirita_ingot", 1) + ","
					+ ForgeCave.offer("minecraft:diamond", 6, "sab:umbrita_ingot", 1);
			case "arqueira" -> ForgeCave.offer("minecraft:iron_ingot", 4, "minecraft:arrow", 24) + ","
					+ ForgeCave.offer("minecraft:gold_ingot", 3, "minecraft:bow", 1) + ","
					+ ForgeCave.offer("minecraft:gold_ingot", 2, "minecraft:shield", 1);
			default -> ForgeCave.offer("minecraft:wheat", 6, "minecraft:bread", 6) + ","
					+ ForgeCave.offer("minecraft:iron_ingot", 2, "minecraft:cooked_beef", 6) + ","
					+ ForgeCave.offer("minecraft:gold_ingot", 4, "minecraft:golden_apple", 1);
		};
		String job = switch (who) {
			case "ferreiro" -> "weaponsmith";
			case "arqueira" -> "fletcher";
			default -> "farmer";
		};
		var server = level.getServer();
		server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withLevel(level).withSuppressedOutput(),
				"summon minecraft:villager " + at.x + " " + at.y + " " + at.z + " {NoAI:1b,Invulnerable:1b,"
						+ "PersistenceRequired:1b,Tags:[\"sab_aliado\"],CustomName:{translate:\"ally.sab." + who
						+ "\"},CustomNameVisible:1b,VillagerData:{profession:\"minecraft:" + job
						+ "\",level:5,type:\"minecraft:plains\"},Xp:250,Offers:{Recipes:[" + offers + "]}}");
	}

	private PaintedKingdom() {
	}
}
