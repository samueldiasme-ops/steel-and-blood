package com.steelandblood.world;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.ShadowHandsEntity;
import com.steelandblood.entity.ToyEntity;

/**
 * O Móbile do Berço: a torre de brinquedos ao lado do tapete da Cama Andante. Quem chega ao topo e toca a canção
 * inteira na manivela abre a cerca do berço, para sempre naquele mundo.
 */
public final class ToyTower extends SavedData {
	/** A canção, em ticks de manivela. */
	public static final int SONG = 262;
	/** Degraus do escorregador de lençol. */
	public static final int SLIDE = 32;
	private static final int EIGHTH = 5;
	/** Canção de ninar de Brahms (1868): semitons a partir do sol, e quantas colcheias dura cada nota. */
	private static final int[][] TUNE = {
			{ -3, 1 }, { -3, 1 }, { 0, 3 }, { -3, 1 }, { -3, 2 }, { 0, 4 }, { -3, 1 }, { 0, 1 }, { 5, 2 }, { 4, 3 }, { 2, 1 }, { 2, 2 },
			{ 0, 2 }, { -5, 1 }, { -3, 1 }, { -2, 2 }, { -5, 2 }, { -5, 1 }, { -3, 1 }, { -2, 4 }, { -5, 1 }, { -2, 1 }, { 4, 1 }, { 2, 1 },
			{ 0, 2 }, { 4, 2 }, { 5, 6 }
	};
	/** Os graves, um por tempo a partir do primeiro compasso: semitons a partir do dó. */
	private static final int[] BASS = { 0, 7, 4, 0, 7, 4, 5, 9, 5, 0, 7, 4, 2, 7, 5, 2, 7, 5, 2, 7, 5, 0, 7, 12 };
	/** Onde se fica de pé em cada volta: o começo e os três abajures. */
	private static final Vec3[] REST = { new Vec3(-14.6, 0, 12.5), new Vec3(-10.5, 9, 4.6), new Vec3(-9.5, 16, -10.2), new Vec3(0.5, 26, 11.5) };
	private static final float[] FACING = { -90, -100, 0, -137 };
	private static final BlockPos[] LAMP = { null, new BlockPos(-13, 10, 6), new BlockPos(-12, 17, -13), new BlockPos(3, 27, 12) };
	/** O chão de cada abajur: x de, x até, z de, z até. */
	private static final double[][] FLOOR = { null, { -13.3, -7.7, 2.7, 7.3 }, { -12.3, -6.7, -13.3, -7.7 }, { -3.3, 5.3, 7.7, 14.3 } };
	private static final double FALL = 3;
	private static final double SPRING = 1.4;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	/** Cenas: a apresentação da torre e a caixinha acordando. */
	public static final int INTRO = 1;
	public static final int WAKE = 2;
	public static final int[] SCENE = { 0, 232, 155 };
	/** Quando, na cena, a canção começa a tocar. */
	private static final int WAKE_SONG = 70;
	private static final int DOMINOES = 5;
	/** O primeiro dominó espera um pouco; depois eles caem um atrás do outro. */
	private static final int DOMINO_FIRST = 22;
	private static final int DOMINO_NEXT = 14;

	/** Manda o jogo do jogador mostrar uma cena; 0 encerra. */
	public record Scene(int kind) implements CustomPacketPayload {
		public static final Type<Scene> TYPE = new Type<>(SteelAndBlood.id("cena_da_torre"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Scene> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Scene::kind, Scene::new);

		@Override
		public Type<Scene> type() {
			return TYPE;
		}
	}

	private static final Codec<ToyTower> FULL = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.fieldOf("open").forGetter(tower -> tower.open),
			UUIDUtil.STRING_CODEC.listOf().fieldOf("seen").forGetter(tower -> List.copyOf(tower.seen))).apply(instance, ToyTower::new));
	/** Na 0.10.0 só se guardava se a torre estava aberta. */
	private static final Codec<ToyTower> CODEC = Codec.withAlternative(FULL, Codec.BOOL.xmap(open -> new ToyTower(open, List.of()), tower -> tower.open));
	private static final SavedDataType<ToyTower> TYPE = new SavedDataType<>(SteelAndBlood.id("torre"), () -> new ToyTower(false, List.of()), CODEC, null);

	/** O que se sabe de quem está subindo. */
	private static final class Climb {
		double peak;
		int lamp;
		int onLid;
		boolean told;
		ShadowHandsEntity hands;
		int held;
	}

	private boolean open;
	private int turned;
	private long lastTurn = -100;
	/** Ticks desde que a canção acabou, ou -1. */
	private int opening = -1;
	private boolean guarded;
	private boolean checked;
	private final Map<UUID, Climb> climbs = new HashMap<>();
	/** Quem já viu a apresentação. */
	private final Set<UUID> seen = new HashSet<>();
	/** Quem está assistindo a uma cena, e até que hora. */
	private final Map<UUID, Long> watching = new HashMap<>();
	/** Hora em que a caixinha acordou, ou -1. */
	private long woken = -1;
	/** Hora em que alguém pisou no primeiro dominó, ou -1. */
	private long chain = -1;

	private ToyTower(boolean open, List<UUID> seen) {
		this.open = open;
		this.seen.addAll(seen);
	}

	private static ToyTower of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	public static BlockPos origin() {
		return PaintedMap.get().point("torre");
	}

	private static Vec3 at(double x, double y, double z) {
		return Vec3.atLowerCornerOf(origin()).add(x, y, z);
	}

	public static Vec3 rest(int lamp) {
		return at(REST[lamp].x, REST[lamp].y, REST[lamp].z);
	}

	/** O berço da Cama Andante ainda está fechado neste mundo? */
	static boolean isShut(ServerLevel level, BlockPos rug) {
		return level.dimension() == PaintedKingdom.LEVEL && rug.equals(PaintedMap.get().point("cama")) && !of(level).open;
	}

	/** O mesmo, para o chefe: com a cerca fechada nada o acorda. */
	public static boolean isAsleep(Level level, BlockPos rug) {
		return level instanceof ServerLevel server && isShut(server, rug);
	}

	/** A área da torre, em volta e em cima. */
	public static boolean isTower(Level level, Vec3 pos) {
		if (level.dimension() != PaintedKingdom.LEVEL) {
			return false;
		}

		Vec3 way = pos.subtract(at(0.5, 0, 0.5));
		return way.y > -3 && way.y < 60 && (Math.hypot(way.x, way.z) < 26 || way.x < 0 && way.x > -40 && Math.abs(way.z) < 4);
	}

	private static void sound(ServerLevel level, Vec3 at, SoundEvent event, float volume, float pitch) {
		level.playSound(null, at.x, at.y, at.z, event, SoundSource.BLOCKS, volume, pitch);
	}

	private static void tell(ServerPlayer player, String key) {
		player.sendOverlayMessage(Component.translatable("message.sab.torre." + key));
	}

	// ---------- peças

	private static ToyEntity toy(ServerLevel level, int kind, int index) {
		return level.getEntities(ModEntities.TOY, toy -> toy.kind() == kind && toy.index() == index).stream().findFirst().orElse(null);
	}

	private void appear(ServerLevel level) {
		if (!level.isPositionEntityTicking(origin()) || !MapPatch.isTowerReady(level)) {
			return;
		}

		if (!guarded) {
			guarded = true;
			BlockPos o = origin();
			BossAreas.add(level, new BoundingBox(o.getX() - 38, o.getY() - 5, o.getZ() - 19, o.getX() + 20, o.getY() + 46, o.getZ() + 20));
		}

		if (chain < 0) {
			for (int i = 0; i < DOMINOES; i++) {
				domino(level, i, true);
			}
		}

		for (int kind = 0; kind < ToyEntity.COUNT.length; kind++) {
			for (int index = 0; index < ToyEntity.COUNT[kind]; index++) {
				BlockPos place = BlockPos.containing(at(ToyEntity.rest(kind, index).x, 0, ToyEntity.rest(kind, index).z));

				if (toy(level, kind, index) == null && level.isPositionEntityTicking(place)) {
					ToyEntity toy = ModEntities.TOY.create(level, EntitySpawnReason.STRUCTURE);
					toy.setup(origin(), kind, index);
					level.addFreshEntity(toy);
				}

				if (toy(level, kind, index) instanceof ToyEntity toy) {
					if (kind == ToyEntity.MOBILE) {
						toy.wake(open, opening < 0);
					} else if (kind == ToyEntity.BOX && woken < 0) {
						toy.wake(open, true);
					}
				}
			}
		}

		if (open && opening < 0) {
			for (int row = 0; row < SLIDE; row++) {
				slide(level, row, true);
			}
		}
	}

	private static BlockPos slideRow(int row) {
		return origin().offset(-6 - row, 31 - row, 0);
	}

	/** Um degrau do lençol. */
	private static boolean slide(ServerLevel level, int row, boolean shown) {
		BlockPos middle = slideRow(row);
		boolean stripe = row % 4 == 3;
		BlockState step = (stripe ? Blocks.PURPUR_STAIRS : Blocks.SMOOTH_QUARTZ_STAIRS).defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);
		BlockState hem = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(stripe ? "magenta_wool" : "white_wool")).defaultBlockState();
		boolean changed = false;

		for (int z = -2; z <= 2; z++) {
			for (int y = 0; y <= 1; y++) {
				boolean edge = Math.abs(z) == 2;

				// a primeira peça do móbile encosta na barra do lençol
				if (!edge && y == 1 || edge && row < 4) {
					continue;
				}

				BlockPos pos = middle.offset(0, y, z);
				BlockState want = edge ? hem : step;
				BlockState now = level.getBlockState(pos);

				if (shown ? now.isAir() || now.is(Blocks.LIGHT) : now.is(want.getBlock())) {
					level.setBlock(pos, shown ? want : Blocks.AIR.defaultBlockState(), FLAGS);
					changed = true;
				}
			}
		}

		return changed;
	}

	// ---------- manivela

	/** Alguém está segurando a manivela. O jogo repete o clique a cada 4 ticks. */
	public static void crank(ServerPlayer player) {
		ServerLevel level = player.level();
		ToyTower tower = of(level);

		if (player.isSpectator()) {
			return;
		}

		if (tower.open || tower.opening >= 0) {
			tell(player, "ja");
			return;
		}

		if (tower.woken < 0) {
			tower.wake(level, player);
			return;
		}

		if (level.getGameTime() < tower.woken + SCENE[WAKE]) {
			return;
		}

		if (level.getGameTime() - tower.lastTurn > 20) {
			tell(player, "segure");
		}

		tower.lastTurn = level.getGameTime();
	}

	// ---------- cenas

	private void show(ServerLevel level, ServerPlayer player, int scene) {
		watching.put(player.getUUID(), level.getGameTime() + SCENE[scene]);
		ServerPlayNetworking.send(player, new Scene(scene));
	}

	private boolean isWatching(ServerPlayer player) {
		return watching.getOrDefault(player.getUUID(), 0L) > player.level().getGameTime();
	}

	/** Primeira vez de cada jogador perto da torre: a câmera dá a volta nela e para na manivela. */
	private void present(ServerLevel level, ServerPlayer player, Vec3 way) {
		if (open || opening >= 0 || seen.contains(player.getUUID()) || isWatching(player) || !player.onGround() || player.isPassenger()
				|| player.isSpectator() || Math.hypot(way.x - 0.5, way.z - 0.5) > 21 || way.y > 3 || way.y < -2
				|| !ServerPlayNetworking.canSend(player, Scene.TYPE)) {
			return;
		}

		seen.add(player.getUUID());
		setDirty();
		show(level, player, INTRO);
	}

	/** Alguém puxou a manivela pela primeira vez: ela solta, a bailarina sobe e a canção começa sozinha. */
	private void wake(ServerLevel level, ServerPlayer cranker) {
		woken = level.getGameTime();
		ToyEntity box = toy(level, ToyEntity.BOX, 0);

		if (box != null) {
			box.wake(true, false);
		}

		for (ServerPlayer player : level.players()) {
			boolean near = isTower(level, player.position()) && player.getY() > at(0, 31.5, 0).y && player.onGround();

			if (!player.isSpectator() && (player == cranker || near) && ServerPlayNetworking.canSend(player, Scene.TYPE)) {
				show(level, player, WAKE);
			}
		}
	}

	private void wakeTick(ServerLevel level) {
		if (woken < 0) {
			return;
		}

		int t = (int) (level.getGameTime() - woken);
		Vec3 crank = at(3.4, 34.2, -1.5);

		if (t == 7 || t == 21) {
			sound(level, crank, ModEntities.TOY_STUCK, 1.4F, t == 7 ? 1.1F : 0.95F);
			level.sendParticles(ParticleTypes.CRIT, crank.x, crank.y, crank.z, 5, 0.15, 0.15, 0.15, 0.1);
		} else if (t == 38) {
			sound(level, crank, ModEntities.TOY_WAKE, 2.0F, 1);
			level.sendParticles(ParticleTypes.POOF, crank.x, crank.y, crank.z, 14, 0.2, 0.3, 0.2, 0.05);
		} else if (t == 74) {
			Vec3 stage = at(0, 37.5, -1);
			level.sendParticles(ParticleTypes.END_ROD, stage.x, stage.y, stage.z, 24, 0.9, 0.9, 0.5, 0.03);
		} else if (t == SCENE[WAKE]) {
			// quem continua segurando não perde nenhuma nota
			lastTurn = level.getGameTime() + 14;

			for (ServerPlayer player : level.players()) {
				if (isTower(level, player.position())) {
					tell(player, "segure");
				}
			}
		}
	}

	// ---------- dominós

	private static BlockState paint(boolean black) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(black ? "black_concrete" : "white_concrete")).defaultBlockState();
	}

	/** Põe ou tira os blocos de um dominó. O desenho é o mesmo do mapa. */
	private static void domino(ServerLevel level, int index, boolean standing) {
		BlockPos corner = origin().offset(-13 + index * 4, 0, 11);

		for (int y = 0; y <= index; y++) {
			for (int d = 0; d < 3; d++) {
				BlockState want = standing ? paint(y < index && (y % 2 == 0) == (d == 1)) : Blocks.AIR.defaultBlockState();

				for (int x = 0; x < 2; x++) {
					BlockPos pos = corner.offset(x, y, d);

					if (level.getBlockState(pos) != want) {
						level.setBlock(pos, want, FLAGS);
					}
				}
			}
		}
	}

	private void dominoes(ServerLevel level) {
		if (chain < 0) {
			if (!open && level.players().stream().anyMatch(player -> !player.isSpectator() && player.onGround() && isOnDomino(player, 0))) {
				chain = level.getGameTime();
				sound(level, at(-12, 1, 12.5), ModEntities.TOY_DOMINO, 0.8F, 1.3F);
			}

			return;
		}

		int t = (int) (level.getGameTime() - chain);

		for (int i = 0; i < DOMINOES; i++) {
			int fall = DOMINO_FIRST + i * DOMINO_NEXT;
			ToyEntity piece = toy(level, ToyEntity.DOMINO, i);

			if (t == fall) {
				domino(level, i, false);

				if (piece != null) {
					piece.topple(true);
				}
			} else if (t == fall + 9) {
				sound(level, at(-10 + i * 4, 1, 12.5), ModEntities.TOY_DOMINO, 1.6F, 1.15F - i * 0.08F);
				Vec3 dust = at(-9.5 + i * 4, 0.2, 12.5);
				level.sendParticles(ParticleTypes.POOF, dust.x, dust.y, dust.z, 5, 0.5, 0.1, 1, 0.02);
			} else if (t == fall + ToyEntity.DOMINO_DOWN) {
				// quem estiver no lugar vai para cima dele
				Vec3 middle = at(-12 + i * 4, 0, 12.5);

				for (ServerPlayer player : level.players()) {
					Vec3 way = player.position().subtract(middle);

					if (!player.isSpectator() && Math.abs(way.x) < 1.35 && Math.abs(way.z) < 1.85 && way.y > -0.5 && way.y < i + 1) {
						player.teleportTo(player.getX(), middle.y, middle.z + 2.4);
					}
				}

				domino(level, i, true);

				if (piece != null) {
					piece.topple(false);
				}
			}
		}

		if (t > DOMINO_FIRST + DOMINOES * DOMINO_NEXT + ToyEntity.DOMINO_DOWN) {
			chain = -1;
		}
	}

	private static boolean isOnDomino(ServerPlayer player, int index) {
		Vec3 way = player.position().subtract(at(-12 + index * 4, index + 1, 12.5));
		return Math.abs(way.x) < 1.3 && Math.abs(way.z) < 1.8 && Math.abs(way.y) < 0.1;
	}

	/** Toca nas caixas de som do jogo de quem assiste a mesma melodia, uma nota por vez. */
	public static float noteAt(int tick, int eighth) {
		int when = 0;

		for (int[] note : TUNE) {
			if (when == tick) {
				return (float) Math.pow(2, note[0] / 12.0);
			}

			when += note[1] * eighth;
		}

		return 0;
	}

	private void music(ServerLevel level) {
		long awake = woken < 0 ? -1 : level.getGameTime() - woken;
		boolean alone = awake >= WAKE_SONG && awake < SCENE[WAKE];
		boolean turning = !open && opening < 0 && (alone || level.getGameTime() - lastTurn <= 5);
		ToyEntity box = toy(level, ToyEntity.BOX, 0);

		if (box != null) {
			box.turned(turned, turning);
		}

		if (!turning) {
			return;
		}

		Vec3 from = at(0, 35, -1);

		if (turned % 8 == 0) {
			sound(level, at(3.5, 34, -1.5), ModEntities.TOY_CRANK, 0.5F, 0.9F + level.getRandom().nextFloat() * 0.2F);
		}

		float note = noteAt(turned, EIGHTH);

		if (note > 0) {
			sound(level, from, ModEntities.TOY_NOTE, 3.0F, note);
			level.sendParticles(ParticleTypes.NOTE, from.x + level.getRandom().nextGaussian(), from.y + 3.6, from.z + 1.8, 1, 0.8, 0.3, 0.6, 1);
		}

		int beat = turned - 2 * EIGHTH;

		if (beat >= 0 && beat % (2 * EIGHTH) == 0 && beat / (2 * EIGHTH) < BASS.length) {
			sound(level, from, ModEntities.TOY_BASS, 2.0F, (float) Math.pow(2, BASS[beat / (2 * EIGHTH)] / 12.0));
		}

		if (++turned >= SONG) {
			opening = 0;
			box.turned(turned, false);
		}
	}

	private void unfold(ServerLevel level) {
		if (opening < 0) {
			return;
		}

		if (opening == 4) {
			sound(level, at(0, 36, -1), ModEntities.TOY_DONE, 3.0F, 1);
			level.sendParticles(ParticleTypes.FIREWORK, at(0.5, 40, 0.5).x, at(0, 41, 0).y, at(0.5, 0, 0.5).z, 40, 2.5, 0.6, 2.5, 0.12);
		}

		int row = opening - 24;

		if (row == 0) {
			open = true;
			setDirty();
			sound(level, at(-10, 28, 0.5), ModEntities.TOY_SHEET, 3.0F, 1);

			for (int i = 0; i < ToyEntity.COUNT[ToyEntity.MOBILE]; i++) {
				if (toy(level, ToyEntity.MOBILE, i) instanceof ToyEntity piece) {
					piece.wake(true, false);
				}
			}

			for (ServerPlayer player : level.players()) {
				if (isTower(level, player.position()) || player.position().distanceTo(Vec3.atCenterOf(PaintedMap.get().point("cama"))) < 50) {
					tell(player, "abriu");
				}
			}
		}

		if (row >= 0 && row < SLIDE) {
			slide(level, row, true);
			Vec3 step = Vec3.atCenterOf(slideRow(row));
			level.sendParticles(ParticleTypes.CLOUD, step.x, step.y + 0.6, step.z, 3, 0.3, 0.2, 1.2, 0.03);
		}

		BlockPos rug = PaintedMap.get().point("cama");

		if (opening == 60) {
			sound(level, at(-38, 3, 0.5), ModEntities.TOY_CRIB, 4.0F, 1);
		}

		if (opening >= 62 && (opening - 62) % 6 == 0 && BedArena.sink(level, rug, (opening - 62) / 6)) {
			opening = -1;
			return;
		}

		opening++;
	}

	/** Fechado: a cerca fica de pé e ninguém do lado de dentro. */
	private void guard(ServerLevel level) {
		BlockPos rug = PaintedMap.get().point("cama");

		if (!level.isPositionEntityTicking(rug) || opening >= 0) {
			return;
		}

		// quem já venceu a Cama Andante antes de a torre existir não precisa subir
		if (!open && Morning.isHere()) {
			open = true;
			setDirty();
			BedArena.lowerCrib(level, rug);
		}

		if (open) {
			// o mundo pode ter fechado enquanto a cerca descia
			if (!checked && level.getEntities(ModEntities.WALKING_BED, bed -> bed.isIntroduced()).isEmpty()) {
				BedArena.lowerCrib(level, rug);
			}

			checked = true;
			return;
		}

		if (!BedArena.isCribUp(level, rug)) {
			BedArena.raiseCrib(level, rug);
		}

		for (ServerPlayer player : List.copyOf(level.players())) {
			Vec3 way = player.position().subtract(Vec3.atBottomCenterOf(rug));

			if (!player.isCreative() && !player.isSpectator() && way.horizontalDistance() < 22.6 && way.y > -4 && way.y < 20) {
				Vec3 out = at(-36, 0, 0.5);
				player.stopRiding();
				player.teleportTo(level, out.x, out.y, out.z, java.util.Set.of(), -90, -20, true);
				tell(player, "fechado");
			}
		}
	}

	// ---------- quem sobe

	private void follow(ServerLevel level, ServerPlayer player) {
		Climb climb = climbs.get(player.getUUID());

		if (!player.isAlive() || !isTower(level, player.position())) {
			if (climb != null && climb.hands == null) {
				climbs.remove(player.getUUID());
			}

			if (climb == null || climb.hands == null) {
				return;
			}
		}

		if (climb == null) {
			climbs.put(player.getUUID(), climb = new Climb());
			climb.peak = player.getY();
		}

		if (climb.hands != null) {
			held(level, player, climb);
			return;
		}

		present(level, player, player.position().subtract(at(0, 0, 0)));
		double y = player.getY() - origin().getY();
		climb.peak = Math.max(climb.peak, player.getY());

		if (player.isSpectator() || player.getAbilities().flying) {
			climb.peak = player.getY();
			return;
		}

		if (!player.onGround()) {
			return;
		}

		double fell = climb.peak - player.getY();
		climb.peak = player.getY();
		Vec3 way = player.position().subtract(at(0, 0, 0));

		if (y < 0.6 && fell > FALL && !open) {
			grab(level, player, climb);
			return;
		}

		for (int lamp = climb.lamp + 1; lamp < LAMP.length; lamp++) {
			double[] floor = FLOOR[lamp];

			if (Math.abs(way.y - REST[lamp].y) < 0.3 && way.x > floor[0] && way.x < floor[1] && way.z > floor[2] && way.z < floor[3]) {
				light(level, player, climb, lamp);
			}
		}

		if (!climb.told && !open && way.y > 31.9 && way.y < 32.5) {
			climb.told = true;
			tell(player, "topo");
		}

		boolean lid = Math.abs(way.y - 17) < 0.2 && way.x > -8 && way.x < -4 && way.z > 8 && way.z < 12;
		climb.onLid = lid ? climb.onLid + 1 : 0;

		if (climb.onLid == 7) {
			launch(level, player);
		}
	}

	private static void light(ServerLevel level, ServerPlayer player, Climb climb, int lamp) {
		climb.lamp = lamp;
		BlockPos pos = origin().offset(LAMP[lamp]);
		BlockState bulb = level.getBlockState(pos);

		if (bulb.hasProperty(BlockStateProperties.LIT) && !bulb.getValue(BlockStateProperties.LIT)) {
			level.setBlock(pos, bulb.setValue(BlockStateProperties.LIT, true), FLAGS);
		}

		Vec3 at = Vec3.atCenterOf(pos);
		sound(level, at, ModEntities.TOY_LAMP, 1.2F, 0.9F + lamp * 0.1F);
		level.sendParticles(ParticleTypes.WAX_ON, at.x, at.y, at.z, 16, 0.4, 0.4, 0.4, 0.5);
		tell(player, "abajur");
	}

	private static void launch(ServerLevel level, ServerPlayer player) {
		ToyEntity clown = toy(level, ToyEntity.CLOWN, 0);

		if (clown != null) {
			clown.launch();
		}

		player.setDeltaMovement(player.getDeltaMovement().x, SPRING, player.getDeltaMovement().z);
		player.connection.send(new ClientboundSetEntityMotionPacket(player));
		sound(level, player.position(), ModEntities.TOY_SPRING, 1.6F, 1);
		level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY(), player.getZ(), 12, 0.8, 0.1, 0.8, 0.05);
	}

	/** Caiu: a poça de sombra se abre debaixo dele. */
	private static void grab(ServerLevel level, ServerPlayer player, Climb climb) {
		ShadowHandsEntity hands = ModEntities.SHADOW_HANDS.create(level, EntitySpawnReason.TRIGGERED);
		hands.setCaptive(player);
		hands.snapTo(player.getX(), player.getY(), player.getZ(), 0, 0);
		level.addFreshEntity(hands);
		climb.hands = hands;
		climb.held = 0;
	}

	private static void held(ServerLevel level, ServerPlayer player, Climb climb) {
		climb.held++;

		if (climb.held == ShadowHandsEntity.WARNING + 4) {
			player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 34, 0, false, false, false));

			// tira 1 coração, mas a queda nunca mata
			float pain = Math.min(2, player.getHealth() - 1);

			if (pain > 0) {
				player.hurtServer(level, level.damageSources().magic(), pain);
			}
		}

		if (climb.held >= ShadowHandsEntity.WARNING + 20 || !player.isAlive() || climb.hands.isRemoved()) {
			climb.hands = null;
			player.stopRiding();

			if (player.isAlive()) {
				bring(level, player, climb.lamp);
				tell(player, climb.lamp > 0 ? "voltou" : "comeco");
			}

			climb.peak = player.getY();
		}
	}

	private static void bring(ServerLevel level, ServerPlayer player, int lamp) {
		Vec3 to = rest(lamp);
		player.teleportTo(level, to.x, to.y, to.z, java.util.Set.of(), FACING[lamp], 0, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
	}

	static void tick(ServerLevel level) {
		ToyTower tower = of(level);

		for (ServerPlayer player : List.copyOf(level.players())) {
			tower.follow(level, player);
		}

		tower.wakeTick(level);
		tower.dominoes(level);
		tower.music(level);
		tower.unfold(level);

		if (level.getGameTime() % 20 == 7) {
			tower.appear(level);
			tower.guard(level);
		}
	}

	// ---------- testes e comandos

	/** Volta ao começo (ou já resolvida): cerca, lençol, abajures e canção. */
	public static void set(ServerLevel level, boolean open) {
		ToyTower tower = of(level);
		BlockPos rug = PaintedMap.get().point("cama");
		tower.open = open;
		tower.turned = 0;
		tower.opening = -1;
		tower.climbs.clear();
		tower.woken = -1;
		tower.chain = -1;
		level.getEntities(ModEntities.TOY, toy -> true).forEach(Entity::discard);
		tower.setDirty();

		for (int row = 0; row < SLIDE; row++) {
			slide(level, row, open);
		}

		for (BlockPos lamp : LAMP) {
			BlockState bulb = lamp == null ? null : level.getBlockState(origin().offset(lamp));

			if (bulb != null && bulb.hasProperty(BlockStateProperties.LIT)) {
				level.setBlock(origin().offset(lamp), bulb.setValue(BlockStateProperties.LIT, false), FLAGS);
			}
		}

		if (open) {
			BedArena.lowerCrib(level, rug);
		}
	}

	/** Só para os testes: um mundo salvo na 0.10.0, em que se guardava só um sim ou não. */
	public static boolean readsOldSave() {
		return CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, net.minecraft.nbt.ByteTag.valueOf(true)).result().map(tower -> tower.open).orElse(false);
	}

	/** Esquece quem já viu a apresentação. */
	public static void forgetScenes(ServerLevel level) {
		of(level).seen.clear();
		of(level).setDirty();
	}

	public static boolean isAwake(ServerLevel level) {
		return of(level).woken >= 0;
	}

	public static boolean isOpen(ServerLevel level) {
		return of(level).open;
	}

	public static int turned(ServerLevel level) {
		return of(level).turned;
	}

	public static int lamp(ServerPlayer player) {
		Climb climb = of(player.level()).climbs.get(player.getUUID());
		return climb == null ? -1 : climb.lamp;
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Scene.TYPE, Scene.CODEC);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("torre").executes(context -> {
							forgetScenes(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL));
							set(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL), false);
							return 1;
						}).then(Commands.literal("abrir").executes(context -> {
							set(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL), true);
							return 1;
						})))));

		// quem cai da torre é pego pelas mãos: a queda em si não machuca
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(entity instanceof ServerPlayer player && isTower(entity.level(), entity.position())
						&& (source.is(DamageTypeTags.IS_FALL) || of(player.level()).isWatching(player))));

		// clicar num abajur aceso leva de volta ao chão
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.dimension() != PaintedKingdom.LEVEL || player.isSpectator()) {
				return InteractionResult.PASS;
			}

			BlockPos pos = hit.getBlockPos().subtract(origin());

			for (BlockPos lamp : LAMP) {
				if (pos.equals(lamp) || lamp != null && pos.equals(lamp.below())) {
					if (player instanceof ServerPlayer server) {
						Climb climb = of(server.level()).climbs.get(player.getUUID());

						if (climb != null && climb.hands == null) {
							climb.lamp = 0;
							bring(server.level(), server, 0);
							climb.peak = server.getY();
							tell(server, "desceu");
						}
					}

					return InteractionResult.SUCCESS;
				}
			}

			return InteractionResult.PASS;
		});
	}
}
