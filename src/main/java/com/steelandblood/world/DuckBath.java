package com.steelandblood.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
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
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.block.BathIceBlock;
import com.steelandblood.block.ModBlocks;
import com.steelandblood.entity.BathEntity;
import com.steelandblood.entity.DuckEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.item.ModItems;

/**
 * A Banheira do Patinho: três tanques com cinco medidas de água, um pato gigante para pilotar e um Polvo que
 * trapaceia. Quem leva o pato até o fim abre o caminho para a ilha do James, para sempre naquele mundo.
 *
 * <p>Os lugares são contados do canto da banheira: u para o norte (o caminho do pato), s para o leste e y do fundo.</p>
 */
public final class DuckBath extends SavedData {
	public static final int RED = 0;
	public static final int YELLOW = 1;
	public static final int BLUE = 2;
	private static final int TANKS = 3;
	private static final int LONG = 21;
	private static final int STEP = 23;
	public static final int FULL = 4;
	/** Medidas de água no começo, e o que cada válvula faz com os três tanques. Dá para resolver em 9 giros, e nunca trava. */
	private static final int[] START = { 2, 1, 2 };
	private static final int[][] EFFECT = { { 2, -1, -1 }, { -1, 1, 0 }, { 0, -2, 2 } };
	private static final int ROWS = 12;
	/** Ticks para a água andar um bloco. */
	private static final int PER_ROW = 8;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	public static final int CHILL = 18;
	public static final int ICE = 160;
	public static final int DRAIN_TIME = 440;
	private static final double DRAIN_U = 56.5;
	private static final int GRAB = 130;
	private static final int HITS = 4;

	/** Metade do pato: para a frente, para trás e para os lados. */
	private static final double AHEAD = 6.6;
	private static final double BEHIND = 5.8;
	private static final double SIDE = 3.1;
	private static final double LANE = 4.6;

	/** Cenas: a apresentação, o botão abrindo a última comporta e a chegada na ilha. */
	public static final int INTRO = 1;
	public static final int RELEASE = 2;
	public static final int LAND = 3;
	public static final int[] SCENE = { 0, 262, 104, 196 };

	/** Manda o jogo do jogador mostrar uma cena; 0 encerra. */
	public record Scene(int kind) implements CustomPacketPayload {
		public static final Type<Scene> TYPE = new Type<>(SteelAndBlood.id("cena_da_banheira"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Scene> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Scene::kind, Scene::new);

		@Override
		public Type<Scene> type() {
			return TYPE;
		}
	}

	private static final Codec<DuckBath> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.fieldOf("open").forGetter(bath -> bath.open),
			UUIDUtil.STRING_CODEC.listOf().fieldOf("seen").forGetter(bath -> List.copyOf(bath.seen))).apply(instance, DuckBath::new));
	private static final SavedDataType<DuckBath> TYPE = new SavedDataType<>(SteelAndBlood.id("banheira"), () -> new DuckBath(false, List.of()), CODEC, null);

	private enum Mode {
		/** Solto na água, no ralo, engolido, bicando o botão, no tobogã, batido, chegando na ilha e descansando lá. */
		FLOAT, SWIRL, GONE, PECK, SLIDE, CRASH, LAND, REST
	}

	private enum Drain {
		SHUT, OPEN, PLUGGED
	}

	private boolean open;
	private final Set<UUID> seen = new HashSet<>();

	/** Já arrumada desde que o mundo abriu? */
	private boolean ready;
	private int[] level = START.clone();
	private final double[] from = { 2, 1, 2 };
	private long moveStart;
	private int moveLength;
	private boolean moving;
	/** Fileira de cima com água em cada tanque, e quantas fileiras de cada comporta já desceram. */
	private final int[] row = new int[TANKS];
	private final int[] gate = new int[TANKS];
	private final boolean[] want = new boolean[TANKS];
	private final long[] touched = { -100, -100, -100 };

	private int chill;
	private int ice;
	private int thaw;
	private int[] pending;

	private Drain drain = Drain.SHUT;
	private int drainLeft;
	private UUID carrier;

	private int soon = -1;
	private int grab = -1;
	private int grabLeft;
	private int hits;
	private final boolean[] beaten = new boolean[TANKS];
	private int[] before = START.clone();

	private Mode mode = Mode.FLOAT;
	private double du = BEHIND;
	private double ds;
	private double speedU;
	private double speedS;
	private float yaw = 180;
	private float pitch;
	private double sink;
	private int timer;
	private double way;
	private double speed;
	private boolean released;
	private int idle;
	private UUID duckId;

	private final Map<UUID, Long> watching = new HashMap<>();

	private DuckBath(boolean open, List<UUID> seen) {
		this.open = open;
		this.seen.addAll(seen);
	}

	private static DuckBath of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	// ---------- lugares

	public static BlockPos origin() {
		return PaintedMap.get().point("banheira");
	}

	public static Vec3 at(double u, double s, double y) {
		BlockPos o = origin();
		return new Vec3(o.getX() + 0.5 + s, o.getY() + y, o.getZ() + 1 - u);
	}

	private static BlockPos cell(int u, int s, int y) {
		return origin().offset(s, y, -u);
	}

	/** Altura da água com estas medidas, contada do fundo. */
	private static double height(double measure) {
		return 2.89 + 2 * measure;
	}

	public static double between(double from, double to, double start, double length, double time) {
		double r = length <= 0 ? 1 : Math.clamp((time - start) / length, 0.0, 1.0);
		return from + (to - from) * r;
	}

	private double measure(int tank, double time) {
		return between(from[tank], level[tank], moveStart, moveLength, time);
	}

	private double surface(int tank, double time) {
		return height(measure(tank, time));
	}

	public static boolean isBath(Level level, Vec3 pos) {
		if (level.dimension() != PaintedKingdom.LEVEL) {
			return false;
		}

		Vec3 way = pos.subtract(Vec3.atLowerCornerOf(origin()));
		return Math.abs(way.x - 0.5) < 14 && way.z < 6 && way.z > -72 && way.y > -3 && way.y < 40;
	}

	/** O tobogã e a ilha do James: fechados para quem não chega de pato. */
	private static boolean isBeyond(Vec3 pos) {
		return pos.x > 604 && pos.x < 690 && pos.z > 80 && pos.z < 169.5 && pos.y < 112
				&& (Track.get().distance(pos) < 10 || pos.subtract(island()).horizontalDistance() < 24 || Math.hypot(pos.x - 668.5, pos.z - 132) < 26);
	}

	private static Vec3 island() {
		return Vec3.atBottomCenterOf(PaintedMap.get().point("faroleiro"));
	}

	/** O tobogã: a linha do meio, um ponto a cada meio bloco, e o que há no caminho. */
	public static final class Track {
		public record Obstacle(double at, double left, double right, double half) {
		}

		private static Track instance;
		private final List<double[]> line = new ArrayList<>();
		public final List<Obstacle> obstacles = new ArrayList<>();

		public static synchronized Track get() {
			if (instance == null) {
				instance = new Track();
			}

			return instance;
		}

		private Track() {
			try (BufferedReader in = new BufferedReader(new InputStreamReader(DuckBath.class.getResourceAsStream("/sab_mapa/banheira.txt"), StandardCharsets.UTF_8))) {
				for (String text; (text = in.readLine()) != null;) {
					String[] p = text.split(" ");

					if (p[0].equals("o")) {
						obstacles.add(new Obstacle(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]), Double.parseDouble(p[4])));
					} else {
						line.add(new double[] { Double.parseDouble(p[0]), Double.parseDouble(p[1]) });
					}
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		public double length() {
			return (line.size() - 1) * 0.5;
		}

		private double[] point(double d) {
			double f = Math.clamp(d * 2, 0.0, line.size() - 1.001);
			int i = (int) f;
			double[] a = line.get(i), b = line.get(i + 1);
			return new double[] { a[0] + (b[0] - a[0]) * (f - i) + 0.5, a[1] + (b[1] - a[1]) * (f - i) + 0.5 };
		}

		/** Para onde se desce neste ponto. */
		Vec3 along(double d) {
			double[] a = point(Math.clamp(d - 1.5, 0.0, length() - 3)), b = point(Math.clamp(d + 1.5, 3.0, length()));
			return new Vec3(b[0] - a[0], 0, b[1] - a[1]).normalize();
		}

		static double high(double d, double length) {
			double p = Math.clamp(d / length, 0.0, 1.0);
			return 69.9 - 7 * (p - 0.05 * Math.sin(4 * Math.PI * p));
		}

		Vec3 at(double d, double side) {
			double[] p = point(d);
			Vec3 to = along(d);
			double over = Math.min(0, d);
			return new Vec3(p[0] - to.z * side + to.x * over, high(d, length()), p[1] + to.x * side + to.z * over);
		}

		double distance(Vec3 pos) {
			double best = 1000;

			for (int i = 0; i < line.size(); i += 4) {
				best = Math.min(best, Math.hypot(line.get(i)[0] - pos.x, line.get(i)[1] - pos.z));
			}

			return best;
		}
	}

	// ---------- avisos e sons

	private static void sound(ServerLevel level, Vec3 at, SoundEvent event, float volume, float pitch) {
		level.playSound(null, at.x, at.y, at.z, event, SoundSource.BLOCKS, volume, pitch);
	}

	private static void tell(ServerPlayer player, String key) {
		player.sendOverlayMessage(Component.translatable("message.sab.banheira." + key));
	}

	private static void tellAll(ServerLevel level, String key) {
		for (ServerPlayer player : level.players()) {
			if (isBath(level, player.position())) {
				tell(player, key);
			}
		}
	}

	private static void spray(ServerLevel level, ParticleOptions kind, Vec3 at, int count, double wide, double high, double speed) {
		level.sendParticles(kind, at.x, at.y, at.z, count, wide, high, wide, speed);
	}

	// ---------- água e comportas

	/** Molha ou seca um lugar; escadas ficam onde estão. */
	private static void wet(ServerLevel level, BlockPos pos, boolean wet, boolean lit) {
		BlockState now = level.getBlockState(pos);

		if (now.hasProperty(BlockStateProperties.WATERLOGGED) && !now.is(Blocks.LIGHT)) {
			if (now.getValue(BlockStateProperties.WATERLOGGED) != wet) {
				level.setBlock(pos, now.setValue(BlockStateProperties.WATERLOGGED, wet), FLAGS);
			}

			return;
		}

		// a luz invisível em cima do sabonete é o chão que o servidor enxerga
		BlockState wanted = wet ? Blocks.WATER.defaultBlockState()
				: lit ? Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 7) : Blocks.AIR.defaultBlockState();

		if (now != wanted) {
			level.setBlock(pos, wanted, FLAGS);
		}
	}

	private static boolean onSoap(int tank, int u, int s) {
		return tank == 1 && Math.abs(u - 38) <= 3 && s >= 1 && s <= 8;
	}

	private void fill(ServerLevel level, int tank, int y) {
		for (int u = tank * STEP; u < tank * STEP + LONG; u++) {
			for (int s = -9; s <= 9; s++) {
				wet(level, cell(u, s, y), y <= row[tank], y == row[tank] + 1 && onSoap(tank, u, s));
			}
		}
	}

	private void setRow(ServerLevel level, int tank, int to) {
		int old = row[tank];
		row[tank] = to;

		for (int y = Math.min(old, to); y <= Math.max(old, to) + 1; y++) {
			fill(level, tank, y);
		}
	}

	private static BlockState gateBlock(int y) {
		return y == ROWS ? BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("yellow_concrete")).defaultBlockState()
				: ModBlocks.BATH_GATE.defaultBlockState();
	}

	private void gateRow(ServerLevel level, int index, int y, boolean shut) {
		for (int u = index * STEP + LONG; u < (index + 1) * STEP; u++) {
			for (int s = -7; s <= 7; s++) {
				BlockPos pos = cell(u, s, y);

				if (shut) {
					BlockState bars = gateBlock(y);

					if (level.getBlockState(pos) != bars) {
						level.setBlock(pos, bars, FLAGS);
					}
				} else {
					wet(level, pos, y <= row[index], false);
				}
			}
		}
	}

	/** Pinta tudo de uma vez, do jeito que as medidas mandam. */
	private void paint(ServerLevel level) {
		moving = false;
		moveLength = 0;

		for (int i = 0; i < TANKS; i++) {
			from[i] = this.level[i];
			row[i] = 2 + 2 * this.level[i];

			for (int y = 1; y <= ROWS; y++) {
				fill(level, i, y);
			}
		}

		for (int i = 0; i < TANKS; i++) {
			want[i] = i < 2 ? this.level[i] == this.level[i + 1] : open;
			gate[i] = want[i] ? ROWS : 0;

			for (int y = 1; y <= ROWS; y++) {
				gateRow(level, i, y, !want[i]);
			}
		}

		buoy(level);
	}

	/** Conta para as peças que boiam onde está a água. */
	private void buoy(ServerLevel level) {
		double[] low = { height(from[0]), height(from[1]), height(from[2]) };
		double[] high = { height(this.level[0]), height(this.level[1]), height(this.level[2]) };
		water(piece(level, BathEntity.SOAP, 0), low[1], high[1]);
		water(piece(level, BathEntity.VALVE, YELLOW), low[1], high[1]);
		water(piece(level, BathEntity.DRAIN, 0), low[2], high[2]);

		for (int i = 0; i < TANKS; i++) {
			water(piece(level, BathEntity.JET, i), low[i], high[i]);
		}
	}

	private void water(BathEntity piece, double low, double high) {
		if (piece != null) {
			piece.water(low, high, moveStart, moveLength);
		}
	}

	private static BathEntity piece(ServerLevel level, int kind, int index) {
		return level.getEntities(ModEntities.BATH, piece -> piece.kind() == kind && piece.index() == index).stream().findFirst().orElse(null);
	}

	/** O pato da banheira; um que tenha voltado junto com alguém que saiu do jogo montado nele não conta. */
	private static DuckEntity duck(ServerLevel level) {
		UUID mine = of(level).duckId;
		return level.getEntities(ModEntities.GIANT_DUCK, duck -> !duck.isRemoved() && duck.getUUID().equals(mine)).stream().findFirst().orElse(null);
	}

	// ---------- peças

	/** Onde mora cada peça. */
	private static Vec3 home(int kind, int index) {
		return switch (kind) {
			case BathEntity.VALVE -> index == RED ? at(11.5, -11, 13) : index == YELLOW ? at(38.5, 4.5, 6) : at(57.5, -11, 13);
			case BathEntity.TAP -> at(38.5, -11, 13);
			case BathEntity.SOAP -> at(38.5, 4.5, 5);
			case BathEntity.PLUG -> at(60.5, 9, 14.6);
			case BathEntity.BUTTON -> at(67.2, 0, 14.3);
			case BathEntity.DRAIN -> at(DRAIN_U, 0, 5);
			case BathEntity.JET -> index == 0 ? at(17, -6.5, 17.6) : index == 1 ? at(33.5, 0, 22) : at(63, -6.5, 17.6);
			default -> home(BathEntity.VALVE, index == 0 ? RED : BLUE).add(0, 0.2, 0);
		};
	}

	private void appear(ServerLevel level) {
		boolean fresh = false;

		for (int kind = 0; kind < BathEntity.COUNT.length; kind++) {
			for (int index = 0; index < BathEntity.COUNT[kind]; index++) {
				if (piece(level, kind, index) == null) {
					BathEntity piece = ModEntities.BATH.create(level, EntitySpawnReason.STRUCTURE);
					piece.setup(kind, index, home(kind, index));
					level.addFreshEntity(piece);
					fresh = true;
				}
			}
		}

		if (duck(level) == null) {
			DuckEntity duck = ModEntities.GIANT_DUCK.create(level, EntitySpawnReason.STRUCTURE);
			duckId = duck.getUUID();
			dress(duck, level);
			level.addFreshEntity(duck);
		}

		for (DuckEntity stray : level.getEntities(ModEntities.GIANT_DUCK, other -> !other.getUUID().equals(duckId))) {
			stray.ejectPassengers();
			stray.discard();
		}

		if (fresh) {
			buoy(level);

			if (piece(level, BathEntity.PLUG, 0) instanceof BathEntity plug) {
				plug.state(drain == Drain.PLUGGED ? BathEntity.PLACED : BathEntity.IDLE);

				if (drain == Drain.PLUGGED) {
					plug.setPos(at(DRAIN_U, 0, 1.2));
				}
			}

			if (piece(level, BathEntity.BUTTON, 0) instanceof BathEntity button) {
				button.state(released || open ? 1 : 0);
			}
		}
	}

	/** Tudo carregado e já com o mapa novo? */
	private static boolean isLoaded(ServerLevel level) {
		if (!MapPatch.isBathReady(level)) {
			return false;
		}

		for (int u = -4; u <= 72; u += 12) {
			for (int s = -14; s <= 14; s += 14) {
				if (!level.isPositionEntityTicking(cell(u, s, 5))) {
					return false;
				}
			}
		}

		return true;
	}

	private void begin(ServerLevel level) {
		ready = true;
		BlockPos o = origin();
		BossAreas.add(level, new BoundingBox(o.getX() - 16, o.getY() - 5, o.getZ() - 71, o.getX() + 14, o.getY() + 34, o.getZ() + 6));
		BossAreas.add(level, new BoundingBox(608, o.getY() - 4, 96, 664, o.getY() + 26, 168));

		// quem já venceu o Polvo antes de a banheira existir não precisa resolver
		if (!open && Storm.isCalm()) {
			open = true;
			setDirty();
		}

		restart(level);
	}

	/** Volta ao começo, com as medidas do começo. */
	private void restart(ServerLevel level) {
		this.level = open ? new int[] { FULL, FULL, FULL } : START.clone();
		chill = 0;
		ice = 0;
		thaw = 0;
		pending = null;
		drain = open ? Drain.PLUGGED : Drain.SHUT;
		carrier = null;
		soon = -1;
		grab = -1;
		released = open;
		Arrays.fill(beaten, open);
		before = this.level.clone();
		moveStart = level.getGameTime();
		level.getEntities(ModEntities.BATH, piece -> true).forEach(Entity::discard);
		level.getEntities(ModEntities.GIANT_DUCK, duck -> true).forEach(duck -> {
			duck.ejectPassengers();
			duck.discard();
		});
		mode = Mode.FLOAT;
		du = 10;
		ds = 0;
		speedU = speedS = sink = 0;
		yaw = 180;
		pitch = 0;
		paint(level);
		appear(level);
	}

	// ---------- quem mexe

	public static void touch(ServerPlayer player, BathEntity piece) {
		ServerLevel level = player.level();
		DuckBath bath = of(level);

		if (player.isSpectator() || !bath.ready) {
			return;
		}

		switch (piece.kind()) {
			case BathEntity.VALVE -> bath.turn(level, player, piece);
			case BathEntity.TAP -> bath.freeze(level, player, piece);
			case BathEntity.PLUG -> bath.lift(level, player, piece);
			default -> {
			}
		}
	}

	private int[] turned(int[] now, int valve) {
		int[] next = now.clone();

		for (int i = 0; i < TANKS; i++) {
			next[i] += EFFECT[valve][i];

			if (next[i] < 0 || next[i] > FULL) {
				return null;
			}
		}

		return next;
	}

	/** O pato está passando por esta comporta? */
	private boolean isInGate(int index) {
		return mode == Mode.FLOAT && du + AHEAD > index * STEP + LONG - 0.3 && du - BEHIND < (index + 1) * STEP + 0.3;
	}

	private boolean isGateBusy(int[] next) {
		return next[0] != next[1] && isInGate(0) || next[1] != next[2] && isInGate(1);
	}

	private void turn(ServerLevel level, ServerPlayer player, BathEntity valve) {
		int which = valve.index();
		long now = level.getGameTime();

		if (open) {
			tell(player, "pronta");
			return;
		}

		if (now - touched[which] < 14 || moving || mode == Mode.PECK || mode == Mode.SLIDE || mode == Mode.CRASH || mode == Mode.LAND) {
			return;
		}

		touched[which] = now;

		if (soon >= 0 || grab >= 0) {
			jam(level, player, valve, "polvo");
			return;
		}

		if (which == YELLOW && ice <= 0) {
			// sem gelo, o sabonete gira junto e nada acontece
			valve.turn(1);
			piece(level, BathEntity.SOAP, 0).turn(1);
			sound(level, valve.position(), ModEntities.BATH_SLIP, 1.0F, 0.9F + level.getRandom().nextFloat() * 0.2F);
			tell(player, "sabonete");
			return;
		}

		if (which != YELLOW && (ice > 0 || chill > 0)) {
			jam(level, player, valve, "congelada");
			return;
		}

		int[] base = pending != null ? pending : this.level;
		int[] next = turned(base, which);

		if (next == null) {
			jam(level, player, valve, "trava");
			return;
		}

		if (isGateBusy(next)) {
			jam(level, player, valve, "porta");
			return;
		}

		valve.state(BathEntity.IDLE);
		valve.turn(1);
		sound(level, valve.position(), ModEntities.BATH_VALVE, 1.2F, 1);

		if (which == YELLOW) {
			pending = next;
			tell(player, "guardado");
			return;
		}

		before = this.level.clone();
		flow(level, next);

		if (!beaten[which] && (which == RED && tank() >= 1 || which == BLUE && tank() == 2 && drain == Drain.PLUGGED)) {
			soon = which;
		}
	}

	private void jam(ServerLevel level, ServerPlayer player, BathEntity valve, String why) {
		valve.restart(BathEntity.STUCK);
		sound(level, valve.position(), ModEntities.BATH_JAM, 1.0F, 0.95F + level.getRandom().nextFloat() * 0.1F);
		tell(player, why);
	}

	/** Põe a água para andar até as medidas novas. */
	private void flow(ServerLevel level, int[] next) {
		int most = 0;
		boolean shuts = false;

		for (int i = 0; i < TANKS; i++) {
			from[i] = this.level[i];
			most = Math.max(most, Math.abs(next[i] - this.level[i]));

			if (i < 2 && next[i] != next[i + 1]) {
				shuts |= gate[i] > 0;
				want[i] = false;
			}
		}

		if (shuts) {
			sound(level, at(33, 0, 10), ModEntities.BATH_GATE, 2.0F, 0.9F);
		}

		this.level = next.clone();
		moveStart = level.getGameTime() + (shuts ? ROWS + 2 : 2);
		moveLength = most * 2 * PER_ROW;
		moving = most > 0;
		buoy(level);

		for (int i = 0; i < TANKS; i++) {
			if (next[i] > from[i]) {
				sound(level, at(i * STEP + 11, 0, 8), ModEntities.BATH_FILL, 1.6F, i == 1 ? 1.05F : 0.95F);
			}
		}
	}

	private void freeze(ServerLevel level, ServerPlayer player, BathEntity tap) {
		if (open) {
			tell(player, "pronta");
			return;
		}

		if (moving || tap.since(0) < 10) {
			return;
		}

		if (soon >= 0 || grab >= 0) {
			jam(level, player, tap, "polvo");
		} else if (ice > 0 || chill > 0 || thaw > 0) {
			jam(level, player, tap, "espera");
		} else if (isInGate(0) || isInGate(1)) {
			jam(level, player, tap, "porta");
		} else {
			tap.restart(BathEntity.IDLE);
			tap.turn(1);
			chill = CHILL;
			sound(level, tap.position(), ModEntities.BATH_VALVE, 1.0F, 1.3F);
			sound(level, at(34, 0, 10), ModEntities.BATH_FREEZE, 2.0F, 1);
		}
	}

	private void lift(ServerLevel level, ServerPlayer player, BathEntity plug) {
		if (drain != Drain.OPEN || carrier != null) {
			tell(player, "tampa");
			return;
		}

		carrier = player.getUUID();
		plug.hold(player);
		plug.state(BathEntity.CARRIED);
		sound(level, plug.position(), ModEntities.BATH_JAM, 1.0F, 1.4F);
		tell(player, "mergulhe");
	}

	public static void board(ServerPlayer player, DuckEntity duck) {
		DuckBath bath = of(player.level());

		if (!player.isSpectator() && (bath.mode == Mode.FLOAT || bath.mode == Mode.SWIRL) && player.startRiding(duck)) {
			duck.quack(player.level(), 1);

			if (!bath.open) {
				tell(player, "pilote");
			}
		}
	}

	/** Quem desce do pato vai para a beirada mais perto. */
	public static Vec3 ashore(DuckEntity duck, LivingEntity rider) {
		if (!(duck.level() instanceof ServerLevel level) || duck.level().dimension() != PaintedKingdom.LEVEL) {
			return duck.position();
		}

		DuckBath bath = of(level);
		boolean west = Mth.wrapDegrees(rider.getYRot()) > 0;

		return switch (bath.mode) {
			case FLOAT, SWIRL, GONE, PECK -> at(Math.min(bath.du, 65), west ? -10.5 : 10.5, 13.05);
			case LAND, REST -> landing();
			// do tobogã só se sai de volta para a beirada
			default -> at(63, west ? -10.5 : 10.5, 13.05);
		};
	}

	private static Vec3 landing() {
		return island().add(-15.5, 0.05, 2);
	}

	// ---------- gelo

	private void frost(ServerLevel level) {
		if (chill > 0) {
			Vec3 head = at(33.5, 0, 21.5);
			spray(level, ParticleTypes.SNOWFLAKE, head.add(0, -3, 0), 26, 2.6, 3, 0.05);
			spray(level, ParticleTypes.SNOWFLAKE, at(33.5, 0, surface(1, level.getGameTime()) + 0.5), 30, 5, 0.3, 0.12);

			if (--chill == 0) {
				ice = ICE;
				ice(level, 0);

				for (ServerPlayer player : level.players()) {
					Vec3 way = player.position().subtract(at(0, 0, 0));
					double top = row[1] + 1;

					// quem estava na água fica em cima do gelo, não preso embaixo
					if (!player.isPassenger() && -way.z > STEP && -way.z < STEP + LONG && Math.abs(way.x) < 9.6 && way.y > top - 2.2 && way.y < top) {
						player.teleportTo(player.getX(), origin().getY() + top + 0.02, player.getZ());
					}
				}
			}

			return;
		}

		if (thaw > 0) {
			thaw--;
		}

		if (ice <= 0) {
			return;
		}

		ice--;

		if (ice == 105 || ice == 65 || ice == 32) {
			ice(level, ice == 105 ? 1 : ice == 65 ? 2 : 3);
			sound(level, at(34, 0, row[1]), ModEntities.BATH_CRACK, 2.0F, ice == 105 ? 1.2F : ice == 65 ? 1.05F : 0.9F);

			if (ice == 32) {
				tellAll(level, "racha");
			}
		}

		if (ice < 28 && ice > 0) {
			// vai cedendo aos pedaços
			for (int i = 0; i < 9; i++) {
				melt(level, cell(STEP + level.getRandom().nextInt(LONG), level.getRandom().nextInt(19) - 9, row[1]), true);
			}
		}

		if (ice == 0) {
			sound(level, at(34, 0, row[1]), ModEntities.BATH_BREAK, 2.4F, 1);

			for (int u = STEP; u < STEP + LONG; u++) {
				for (int s = -9; s <= 9; s++) {
					melt(level, cell(u, s, row[1]), level.getRandom().nextInt(4) == 0);
				}
			}

			thaw = 40;

			if (pending != null) {
				int[] next = pending;
				pending = null;
				flow(level, next);
			}
		}
	}

	private void ice(ServerLevel level, int cracks) {
		BlockState state = ModBlocks.BATH_ICE.defaultBlockState().setValue(BathIceBlock.CRACKS, cracks);

		for (int u = STEP; u < STEP + LONG; u++) {
			for (int s = -9; s <= 9; s++) {
				BlockPos pos = cell(u, s, row[1]);
				BlockState now = level.getBlockState(pos);

				if (now.is(Blocks.WATER) || now.is(ModBlocks.BATH_ICE)) {
					level.setBlock(pos, state, FLAGS);
				}
			}
		}
	}

	private static void melt(ServerLevel level, BlockPos pos, boolean show) {
		BlockState now = level.getBlockState(pos);

		if (!now.is(ModBlocks.BATH_ICE)) {
			return;
		}

		level.setBlock(pos, Blocks.WATER.defaultBlockState(), FLAGS);

		if (show) {
			spray(level, new BlockParticleOption(ParticleTypes.BLOCK, now), Vec3.atCenterOf(pos).add(0, 0.5, 0), 10, 0.35, 0.1, 0.1);
		}
	}

	// ---------- água andando

	private void pour(ServerLevel level) {
		long time = level.getGameTime();

		for (int i = 0; i < TANKS; i++) {
			// as comportas descem e sobem uma fileira por tick; só abrem com a água parada
			if (want[i] && gate[i] < ROWS && !moving) {
				gateRow(level, i, ROWS - gate[i], false);
				gate[i]++;
			} else if (!want[i] && gate[i] > 0) {
				gate[i]--;
				gateRow(level, i, ROWS - gate[i], true);
			}
		}

		if (moving) {
			for (int i = 0; i < TANKS; i++) {
				int wanted = (int) Math.round(2 + 2 * measure(i, time));

				if (wanted != row[i]) {
					setRow(level, i, wanted);
				}

				boolean rising = this.level[i] > from[i] && time >= moveStart;
				BathEntity jet = piece(level, BathEntity.JET, i);

				if (jet != null) {
					jet.state(rising && time < moveStart + moveLength ? 1 : 0);
				}

				if (rising && jet != null) {
					Vec3 foam = new Vec3(jet.getX(), origin().getY() + surface(i, time) + 0.2, jet.getZ());
					spray(level, ParticleTypes.SPLASH, foam, 26, i == 1 ? 2 : 0.8, 0.1, 0.4);
					spray(level, ParticleTypes.CLOUD, foam, 1, 0.6, 0.1, 0.02);
				}
			}

			if (time >= moveStart + moveLength) {
				moving = false;

				for (int i = 0; i < TANKS; i++) {
					from[i] = this.level[i];
				}

				for (int i = 0; i < 2; i++) {
					if (this.level[i] == this.level[i + 1] && !want[i]) {
						want[i] = true;
						sound(level, at((i + 1) * STEP - 1, 0, 9), ModEntities.BATH_GATE, 2.4F, 1);
						tellAll(level, "abriu");
					}
				}

				if (soon >= 0) {
					seize(level, soon);
					soon = -1;
				}
			}
		}
	}

	// ---------- o Polvo trapaceia

	private static BathEntity tentacle(ServerLevel level, int valve) {
		return piece(level, BathEntity.TENTACLE, valve == RED ? 0 : 1);
	}

	private void seize(ServerLevel level, int valve) {
		grab = valve;
		grabLeft = GRAB;
		hits = 0;
		tentacle(level, valve).restart(BathEntity.GRABBING);
		piece(level, BathEntity.VALVE, valve).restart(BathEntity.REVERSE);
		sound(level, home(BathEntity.VALVE, valve), ModEntities.BATH_TENTACLE, 2.4F, 1);
		tellAll(level, "trapaca");
	}

	private void wrestle(ServerLevel level) {
		if (grab < 0) {
			return;
		}

		grabLeft--;
		Vec3 valve = home(BathEntity.VALVE, grab);

		if (grabLeft % 14 == 0 && grabLeft < GRAB - 14) {
			sound(level, valve, ModEntities.BATH_VALVE, 0.8F, 0.7F);
			piece(level, BathEntity.VALVE, grab).turn(-1);
			spray(level, ParticleTypes.SPLASH, valve.add(0, 2, 0), 14, 0.8, 0.8, 0.2);
		}

		if (grabLeft == 0) {
			sound(level, valve, ModEntities.BATH_LAUGH, 2.0F, 1);
			release(level);
			flow(level, before);
			tellAll(level, "desfez");
		}
	}

	private void release(ServerLevel level) {
		tentacle(level, grab).restart(BathEntity.LEAVING);
		piece(level, BathEntity.VALVE, grab).state(BathEntity.IDLE);
		grab = -1;
	}

	public static boolean hitTentacle(ServerLevel level, BathEntity tentacle) {
		DuckBath bath = of(level);

		if (bath.grab < 0 || tentacle.since(0) < 8 || level.getGameTime() - tentacle.lastHit < 9) {
			return false;
		}

		tentacle.lastHit = level.getGameTime();
		tentacle.turn(1);
		Vec3 at = tentacle.position().add(0, 2.4, 0);
		sound(level, at, ModEntities.BATH_SLAP, 1.4F, 0.9F + bath.hits * 0.08F);
		spray(level, ParticleTypes.SQUID_INK, at, 14, 0.7, 0.8, 0.08);
		spray(level, ParticleTypes.CRIT, at, 10, 0.7, 0.8, 0.3);

		if (++bath.hits >= HITS) {
			bath.beaten[bath.grab] = true;
			sound(level, at, ModEntities.BATH_TENTACLE, 2.0F, 1.35F);
			bath.release(level);
			tellAll(level, "soltou");
		}

		return true;
	}

	// ---------- ralo

	private void whirl(ServerLevel level, DuckEntity duck) {
		BathEntity plug = piece(level, BathEntity.PLUG, 0);
		BathEntity hole = piece(level, BathEntity.DRAIN, 0);

		if (hole != null) {
			hole.state(drain == Drain.OPEN ? 1 : 0);
		}

		if (carrier != null && plug != null) {
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(carrier);
			Vec3 mouth = at(DRAIN_U, 0, 1);

			if (drain != Drain.OPEN || player == null || player.level() != level || !player.isAlive() || !isBath(level, player.position()) || player.isPassenger()) {
				hang(level, plug);
			} else {
				plug.setPos(player.getX(), player.getY() + 0.8, player.getZ());

				if (player.position().subtract(mouth).horizontalDistance() < 2.4 && player.getY() < mouth.y + 1.9) {
					carrier = null;
					drain = Drain.PLUGGED;
					plug.hold(null);
					plug.state(BathEntity.PLACED);
					plug.setPos(mouth.add(0, 0.2, 0));
					sound(level, mouth, ModEntities.BATH_PLUG, 2.4F, 1);
					spray(level, ParticleTypes.BUBBLE, mouth.add(0, 1, 0), 60, 1.4, 1, 0.2);
					tellAll(level, "tampado");
				}
			}
		}

		if (drain != Drain.OPEN) {
			return;
		}

		drainLeft--;

		if (drainLeft % 60 == 0) {
			sound(level, at(DRAIN_U, 0, row[2]), ModEntities.BATH_DRAIN, 2.4F, 1.1F - drainLeft * 0.0004F);
		}

		if (drainLeft % 45 == 10) {
			duck.quack(level, 1.15F + (DRAIN_TIME - drainLeft) * 0.0006F);
		}

		Vec3 top = at(DRAIN_U, 0, surface(2, level.getGameTime()));
		spray(level, ParticleTypes.SPLASH, top, 10, 2.5, 0.05, 0.2);

		if (drainLeft <= 0) {
			swallow(level, duck);
		}
	}

	private void hang(ServerLevel level, BathEntity plug) {
		carrier = null;
		plug.hold(null);
		plug.state(BathEntity.IDLE);
		plug.setPos(home(BathEntity.PLUG, 0));
	}

	private void swallow(ServerLevel level, DuckEntity duck) {
		drain = Drain.SHUT;
		mode = Mode.GONE;
		timer = 0;
		sound(level, duck.position(), ModEntities.BATH_SPLASH, 2.0F, 0.7F);

		if (piece(level, BathEntity.PLUG, 0) instanceof BathEntity plug) {
			hang(level, plug);
		}

		for (Entity rider : List.copyOf(duck.getPassengers())) {
			rider.stopRiding();
		}

		tellAll(level, "engoliu");
	}

	// ---------- o pato

	private int tank() {
		return mode == Mode.FLOAT || mode == Mode.SWIRL || mode == Mode.GONE ? Math.clamp((int) Math.floor((du + 1) / STEP), 0, 2) : 2;
	}

	private static ServerPlayer pilot(DuckEntity duck) {
		return duck.getFirstPassenger() instanceof ServerPlayer player ? player : null;
	}

	private static Input input(DuckEntity duck) {
		ServerPlayer pilot = pilot(duck);
		return pilot == null ? Input.EMPTY : pilot.getLastClientInput();
	}

	/** Altura da água debaixo do pato. */
	private double under(double time) {
		double u = du;

		for (int i = 0; i < 2; i++) {
			double door = (i + 1) * STEP - 1;

			if (Math.abs(u - door) < 7) {
				double r = Math.clamp((u - door + 7) / 14, 0.0, 1.0);
				return surface(i, time) + (surface(i + 1, time) - surface(i, time)) * r;
			}
		}

		return surface(tank(), time);
	}

	private void dress(DuckEntity duck, ServerLevel level) {
		long time = level.getGameTime();
		double bob = Math.sin(time * 0.11) * 0.09;

		switch (mode) {
			case SLIDE, CRASH -> {
				Vec3 at = Track.get().at(way, ds);
				// da água para cima do tobogã
				double lift = -DuckEntity.DRAFT + 1.05 * smooth((way + 2) / 8);
				duck.place(new Vec3(at.x, at.y + lift + sink, at.z), yaw, pitch);
			}
			case LAND, REST -> {
				Vec3 at = harbor(mode == Mode.REST ? 1000 : timer);
				duck.place(at.add(0, bob, 0), yaw, pitch);
			}
			default -> duck.place(at(du, ds, under(time) - DuckEntity.DRAFT + (ice > 0 && tank() == 1 ? 0 : bob) - sink), yaw, pitch);
		}
	}

	/** Do fim do tobogã até a praia da ilha. */
	private static Vec3 harbor(int time) {
		Track track = Track.get();
		Vec3 a = track.at(track.length(), 0);
		Vec3 b = island().add(-26.5, 0, 1.5);
		double r = 1 - Math.exp(-time / 24.0);
		Vec3 bend = track.along(track.length()).scale(9 * r * (1 - r) * 2);
		double hop = time < 16 ? Math.sin(time / 16.0 * Math.PI) * 1.1 : 0;
		return new Vec3(a.x + (b.x - a.x) * r + bend.x, origin().getY() + 3.89 - DuckEntity.DRAFT + hop, a.z + (b.z - a.z) * r + bend.z);
	}

	private void steer(ServerLevel level, DuckEntity duck) {
		long time = level.getGameTime();
		Input input = input(duck);
		boolean stuck = ice > 0 && tank() == 1 || chill > 0 && tank() == 1;
		double push = (input.forward() ? 1 : 0) - (input.backward() ? 0.7 : 0);
		double side = (input.right() ? 1 : 0) - (input.left() ? 1 : 0);
		speedU = (speedU + push * 0.022) * 0.91;
		speedS = (speedS + side * 0.018) * 0.90;

		if (stuck) {
			speedU = speedS = 0;
		}

		// a corredeira de quem acabou de abrir a comporta empurra para os lados
		for (int i = 0; i < 2 && !open; i++) {
			if (gate[i] == ROWS && Math.abs(du - (i + 1) * STEP) < 7 && speedU > 0.02) {
				speedS += Math.sin(time * 0.09 + i * 2) * 0.010;
			}
		}

		double nextU = du + speedU;
		int tank = tank();
		double low = tank * STEP + BEHIND, high = tank * STEP + LONG - AHEAD;

		if (tank > 0 && gate[tank - 1] == ROWS && ice <= 0) {
			low = (tank - 1) * STEP + BEHIND;
		}

		if (tank < 2 && gate[tank] == ROWS && ice <= 0) {
			high = (tank + 1) * STEP + LONG - AHEAD;
		} else if (tank == 2 && gate[2] == ROWS) {
			high = 1000;
		}

		// já com o bico passando, a porta não se fecha: vale até sair dela
		if (tank < 2 && isInGate(tank)) {
			high = (tank + 1) * STEP + LONG - AHEAD;
		}

		if (tank > 0 && isInGate(tank - 1)) {
			low = (tank - 1) * STEP + BEHIND;
		}

		double lane = 9.5 - SIDE;
		boolean soap = nextU + AHEAD > 36 && nextU - BEHIND < 41;

		for (int i = 0; i < 3; i++) {
			// só entra na porta quem está no meio
			double door = i * STEP + LONG;

			if (nextU + AHEAD > door && nextU - BEHIND < door + 2 && nextU < high) {
				if (Math.abs(ds) > LANE - 0.3 && du + AHEAD <= door + 0.2) {
					nextU = Math.min(nextU, door - AHEAD);
				} else {
					lane = Math.min(lane, LANE - 0.3);
				}
			}
		}

		if (soap) {
			if (ds > -1.0 && du + AHEAD <= 36.3) {
				nextU = Math.min(nextU, 36 - AHEAD);
			} else if (ds > -1.0 && du - BEHIND >= 40.7) {
				nextU = Math.max(nextU, 41 + BEHIND);
			}
		}

		if (nextU < low || nextU > high) {
			speedU = 0;
		}

		du = Math.clamp(nextU, low, Math.max(low, high));
		double right = soap && du + AHEAD > 36.05 && du - BEHIND < 40.95 ? -1.0 : lane;
		double nextS = ds + speedS;
		ds += Math.clamp(Math.clamp(nextS, -lane, Math.max(-lane, right)) - ds, -0.2, 0.2);
		yaw = Mth.rotLerp(0.12F, yaw, 180 + (float) Math.clamp(speedS * 190, -26, 26));
		pitch = (float) (-speedU * 22);
		sink *= 0.9;
		duck.flap(false);

		if (Math.abs(speedU) + Math.abs(speedS) > 0.05 && time % 2 == 0) {
			Vec3 tail = at(du - 5, ds, under(time) + 0.1);
			spray(level, ParticleTypes.SPLASH, tail, 8, 1.4, 0.05, 0.1);
		}

		if (open) {
			reopen(level, duck);
			return;
		}

		if (drain == Drain.SHUT && tank() == 2 && du > 2 * STEP + BEHIND + 2.4 && !moving) {
			drain = Drain.OPEN;
			drainLeft = DRAIN_TIME;
			mode = Mode.SWIRL;
			timer = 0;
			tellAll(level, "ralo");
			return;
		}

		if (tank() == 2 && du > 2 * STEP + LONG - AHEAD - 0.4 && input.forward()) {
			if (released) {
				launch(level, duck);
			} else if (drain == Drain.PLUGGED && this.level[2] == FULL && !moving && gate[2] == 0) {
				if (soon >= 0 || grab >= 0) {
					if (time % 40 == 0) {
						tellAll(level, "polvo");
					}
				} else {
					peck(level, duck);
				}
			} else if (time % 40 == 0 && pilot(duck) != null) {
				tell(pilot(duck), "alto");
			}
		}
	}

	/** Banheira já resolvida: comportas abertas, e o pato espera no começo para mais uma descida. */
	private void reopen(ServerLevel level, DuckEntity duck) {
		idle = duck.getPassengers().isEmpty() ? idle + 1 : 0;

		if (idle > 200 && du > 14) {
			spray(level, ParticleTypes.POOF, duck.position().add(0, 3, 0), 40, 2, 2, 0.05);
			du = 10;
			ds = 0;
			idle = 0;
		} else if (du > 2 * STEP + LONG - AHEAD - 0.2 && !duck.getPassengers().isEmpty()) {
			launch(level, duck);
		}
	}

	private void swirl(ServerLevel level, DuckEntity duck) {
		if (drain == Drain.OPEN) {
			timer++;
			double r = Math.min(1, timer / 30.0);
			double full = timer / (double) DRAIN_TIME;
			double angle = timer * (0.045 + 0.05 * full);
			double wide = 2.3 * (1 - 0.6 * full);
			du += (DRAIN_U + Math.cos(angle) * wide - du) * 0.1 * r;
			ds += (Math.sin(angle) * wide - ds) * 0.1 * r;
			yaw = Mth.wrapDegrees(yaw + (float) (3.2 + 7 * full) * (float) r);
			sink = 1.9 * full;
			pitch = (float) Math.sin(timer * 0.2) * 5;
			duck.flap(timer % 60 < 24);
			return;
		}

		// tampado: volta a ficar reto
		float off = Mth.wrapDegrees(180 - yaw);
		yaw += Math.clamp(off, -7F, 7F);
		du += Math.clamp(DRAIN_U - du, -0.05, 0.05);
		ds *= 0.95;
		sink *= 0.9;
		pitch *= 0.8F;
		duck.flap(false);

		if (Math.abs(off) < 2 && Math.abs(DRAIN_U - du) < 0.1) {
			mode = Mode.FLOAT;
			speedU = speedS = 0;
			duck.quack(level, 1);
		}
	}

	private void gone(ServerLevel level, DuckEntity duck) {
		timer++;
		sink += 0.34;
		yaw += 14;

		if (timer == 26) {
			duck.hide(true);
		} else if (timer == 60) {
			mode = Mode.FLOAT;
			du = 2 * STEP + BEHIND;
			ds = 0;
			speedU = speedS = 0;
			sink = 2;
			yaw = 180;
			pitch = 0;
			duck.hide(false);
			Vec3 at = at(du, ds, surface(2, level.getGameTime()));
			spray(level, ParticleTypes.SPLASH, at, 200, 2.6, 0.4, 0.4);
			sound(level, at, ModEntities.BATH_SPLASH, 2.0F, 1.2F);
			duck.quack(level, 1.1F);
		}
	}

	// ---------- botão e tobogã

	private void peck(ServerLevel level, DuckEntity duck) {
		mode = Mode.PECK;
		timer = 0;

		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && (player.getVehicle() == duck || isBath(level, player.position()))) {
				show(level, player, RELEASE);
			}
		}
	}

	private void pecking(ServerLevel level, DuckEntity duck) {
		timer++;
		double goal = 2 * STEP + LONG - AHEAD;
		ds *= 0.85;
		yaw = Mth.rotLerp(0.2F, yaw, 180);
		pitch *= 0.8F;
		BathEntity button = piece(level, BathEntity.BUTTON, 0);

		if (timer == 22) {
			duck.peck();
		} else if (timer == 30) {
			duck.quack(level, 1.05F);

			if (button != null) {
				button.state(1);
				sound(level, button.position(), ModEntities.BATH_BUTTON, 2.0F, 1);
				spray(level, ParticleTypes.WAX_ON, button.position().add(0, 1.5, 0.6), 24, 0.9, 0.9, 0.4);
			}
		} else if (timer == 44) {
			want[2] = true;
			released = true;
			sound(level, at(68, 0, 9), ModEntities.BATH_GATE, 2.6F, 0.95F);
		} else if (timer > 44 && timer < 90 && timer % 2 == 0) {
			spray(level, ParticleTypes.SPLASH, at(70, 0, 11), 60, 4, 0.4, 0.4);
		}

		if (timer > 62) {
			du = goal + (68.5 - goal) * smooth((timer - 62) / 42.0);
			duck.flap(true);
		}

		if (timer >= SCENE[RELEASE]) {
			launch(level, duck);
		}
	}

	private static double smooth(double r) {
		double x = Math.clamp(r, 0.0, 1.0);
		return x * x * (3 - 2 * x);
	}

	private void launch(ServerLevel level, DuckEntity duck) {
		mode = Mode.SLIDE;
		way = du - 69.5;
		speed = 0.12;
		speedS = 0;
		timer = 0;
		sink = 0;
		duck.flap(true);
		sound(level, duck.position(), ModEntities.BATH_RIDE, 2.4F, 1);

		if (!open) {
			for (Entity rider : duck.getPassengers()) {
				if (rider instanceof ServerPlayer player) {
					tell(player, "desvie");
				}
			}
		}
	}

	private void slide(ServerLevel level, DuckEntity duck) {
		Track track = Track.get();
		timer++;

		if (duck.getPassengers().isEmpty()) {
			// sem piloto ele volta para cima e espera
			back(level, duck);
			mode = Mode.FLOAT;
			du = 2 * STEP + LONG - AHEAD - 0.6;
			ds = 0;
			return;
		}

		Input input = input(duck);
		double side = (input.right() ? 1 : 0) - (input.left() ? 1 : 0);
		speed = Math.min(0.5, speed + 0.006);
		speedS = (speedS + side * 0.15) * 0.74;
		way += speed;
		ds = Math.clamp(ds + speedS, -LANE, LANE);

		if (Math.abs(ds) >= LANE) {
			speedS *= 0.2;
		}

		Vec3 to = track.along(way);
		float face = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
		yaw = Mth.rotLerp(0.35F, yaw, face + (float) speedS * 70);
		Vec3 here = track.at(way - 2, 0), ahead = track.at(way + 2, 0);
		pitch = way < 0 ? 0 : (float) Math.toDegrees(Math.atan2(here.y - ahead.y, 4)) + (float) Math.sin(timer * 0.35) * 1.6F;

		if (timer % 2 == 0) {
			Vec3 tail = track.at(way - 4, ds).add(0, 0.2, 0);
			spray(level, ParticleTypes.SPLASH, tail, 22, 2, 0.1, 0.3);
			spray(level, ParticleTypes.CLOUD, tail, 1, 1.6, 0.1, 0.02);
		}

		if (timer % 34 == 20) {
			duck.quack(level, 1.05F + level.getRandom().nextFloat() * 0.15F);
		}

		for (Track.Obstacle thing : track.obstacles) {
			if (Math.abs(way - thing.at) < thing.half + 1.2 && ds + SIDE - 0.8 > thing.left && ds - SIDE + 0.8 < thing.right) {
				mode = Mode.CRASH;
				timer = 0;
				sound(level, duck.position(), ModEntities.BATH_CRASH, 2.4F, 1);
				duck.quack(level, 0.75F);
				spray(level, ParticleTypes.CLOUD, duck.position().add(0, 2, 0), 40, 2, 1.5, 0.15);

				for (Entity rider : duck.getPassengers()) {
					if (rider instanceof ServerPlayer player) {
						float pain = Math.min(2, player.getHealth() - 1);

						if (pain > 0 && !open) {
							player.hurtServer(level, level.damageSources().magic(), pain);
						}

						tell(player, "bateu");
					}
				}

				return;
			}
		}

		if (way >= track.length() - 1) {
			land(level, duck);
		}
	}

	private void crash(ServerLevel level, DuckEntity duck) {
		timer++;
		way = Math.max(0, way - 0.32 * Math.max(0, 1 - timer / 18.0));
		yaw += 18;
		sink = Math.abs(Math.sin(timer * 0.28)) * 1.3 * Math.max(0, 1 - timer / 26.0);

		if (timer == 18) {
			for (Entity rider : duck.getPassengers()) {
				if (rider instanceof ServerPlayer player) {
					player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false, false));
				}
			}
		} else if (timer >= 28) {
			back(level, duck);
		}
	}

	private void back(ServerLevel level, DuckEntity duck) {
		mode = Mode.SLIDE;
		timer = 0;
		way = -3;
		ds = 0;
		speed = 0.02;
		speedS = 0;
		sink = 0;
		yaw = 180;
		pitch = 0;
		duck.flap(true);
	}

	private void land(ServerLevel level, DuckEntity duck) {
		boolean first = !open;
		mode = Mode.LAND;
		timer = 0;
		Vec3 at = harbor(4);
		spray(level, ParticleTypes.SPLASH, at.add(0, 0.6, 0), 500, 4, 0.6, 0.6);
		spray(level, ParticleTypes.CLOUD, at.add(0, 0.6, 0), 40, 3, 0.4, 0.1);
		sound(level, at, ModEntities.BATH_SPLASH, 3.0F, 1);

		if (!first) {
			return;
		}

		open = true;
		setDirty();
		sound(level, at, ModEntities.BATH_FANFARE, 3.0F, 1);

		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && (player.getVehicle() == duck || isBath(level, player.position()))) {
				show(level, player, LAND);
			}
		}

		// dali em diante a banheira fica cheia e aberta
		flow(level, new int[] { FULL, FULL, FULL });
	}

	private void landing(ServerLevel level, DuckEntity duck) {
		timer++;
		Vec3 now = harbor(timer), next = harbor(timer + 1);
		Vec3 to = next.subtract(now);

		if (timer < 60 && to.horizontalDistance() > 0.02) {
			yaw = Mth.rotLerp(0.2F, yaw, (float) Math.toDegrees(Math.atan2(-to.x, to.z)));
		}

		pitch = timer < 30 ? (float) Math.sin(timer * 0.4) * 9 * (1 - timer / 30F) : 0;
		duck.flap(timer < 34 || timer > 84 && timer < 110);

		if (timer < 40 && timer % 2 == 0) {
			spray(level, ParticleTypes.SPLASH, now.add(0, 0.6, 0), 30, 2.4, 0.1, 0.2);
		}

		if (timer == 58 || timer == 88) {
			duck.quack(level, timer == 58 ? 1 : 1.2F);
		}

		if (timer == 120) {
			int k = 0;

			for (Entity rider : List.copyOf(duck.getPassengers())) {
				rider.stopRiding();

				if (rider instanceof ServerPlayer player) {
					Vec3 spot = landing().add(0, 0, k++ * 1.4 - 0.7);
					player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), -95, 0, true);
				}
			}
		}

		if (timer >= 420) {
			// volta para a banheira, para quem quiser descer outra vez
			spray(level, ParticleTypes.POOF, duck.position().add(0, 3, 0), 60, 2, 2, 0.05);
			mode = Mode.FLOAT;
			du = 10;
			ds = 0;
			speedU = speedS = sink = 0;
			yaw = 180;
			pitch = 0;
			duck.flap(false);
		}
	}

	private void sail(ServerLevel level, DuckEntity duck) {
		switch (mode) {
			case FLOAT -> steer(level, duck);
			case SWIRL -> swirl(level, duck);
			case GONE -> gone(level, duck);
			case PECK -> pecking(level, duck);
			case SLIDE -> slide(level, duck);
			case CRASH -> crash(level, duck);
			case LAND, REST -> landing(level, duck);
		}

		dress(duck, level);

		if (mode == Mode.FLOAT && level.getRandom().nextInt(500) == 0) {
			duck.quack(level, 0.95F + level.getRandom().nextFloat() * 0.15F);
		}
	}

	// ---------- cenas

	private void show(ServerLevel level, ServerPlayer player, int scene) {
		if (ServerPlayNetworking.canSend(player, Scene.TYPE)) {
			watching.put(player.getUUID(), level.getGameTime() + SCENE[scene]);
			ServerPlayNetworking.send(player, new Scene(scene));
		}
	}

	private boolean isWatching(ServerPlayer player) {
		return watching.getOrDefault(player.getUUID(), 0L) > player.level().getGameTime();
	}

	private void present(ServerLevel level, ServerPlayer player) {
		Vec3 way = player.position().subtract(Vec3.atLowerCornerOf(origin()));
		boolean near = way.z > 2 && way.z < 16 && way.x > -18 && way.x < 6 && way.y > 3 || isBath(level, player.position());

		if (!open && near && !seen.contains(player.getUUID()) && !isWatching(player) && player.onGround() && !player.isPassenger()
				&& !player.isSpectator() && ServerPlayNetworking.canSend(player, Scene.TYPE)) {
			seen.add(player.getUUID());
			setDirty();
			show(level, player, INTRO);
		}
	}

	// ---------- ninguém pula a ordem

	private void guard(ServerLevel level) {
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (player.isCreative() || player.isSpectator() || player.isPassenger() || !player.isAlive()) {
				continue;
			}

			if (!open && isBeyond(player.position())) {
				boolean top = player.position().z < 170 && released;
				Vec3 out = top ? at(64, 10.5, 13.05) : at(-8, -9, 7);
				sweep(level, player, out, 180, "correnteza");
				continue;
			}

			Vec3 drainHole = Vec3.atBottomCenterOf(PaintedMap.get().point("polvo"));
			Vec3 way = player.position().subtract(drainHole);

			if (way.horizontalDistance() < 26.5 && way.y > -8 && way.y < 24 && !Storm.isCalm() && !hasLantern(player) && isPolvoAsleep(level)) {
				sweep(level, player, new Vec3(701.5, 65.1, 224.5), 180, "lanterna");
			}
		}
	}

	private static boolean isPolvoAsleep(ServerLevel level) {
		var list = level.getEntities(ModEntities.OCTOPUS, boss -> !boss.isRemoved());
		return !list.isEmpty() && list.stream().noneMatch(boss -> boss.isIntroduced());
	}

	private static boolean hasLantern(ServerPlayer player) {
		return player.getInventory().contains(new ItemStack(ModItems.KEEPER_LANTERN)) || player.isHolding(ModItems.KEEPER_LANTERN);
	}

	private static void sweep(ServerLevel level, ServerPlayer player, Vec3 out, float yaw, String key) {
		sound(level, player.position(), ModEntities.BATH_SPLASH, 1.4F, 0.8F);
		player.teleportTo(level, out.x, out.y, out.z, Set.of(), yaw, 0, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		sound(level, out, ModEntities.BATH_SPLASH, 1.4F, 1.1F);
		spray(level, ParticleTypes.SPLASH, out.add(0, 0.4, 0), 60, 0.8, 0.3, 0.3);
		tell(player, key);
	}

	private static final Identifier WIDE = SteelAndBlood.id("patinho");

	/** O pato é grande: de cima dele, a câmera de fora fica mais longe. */
	private static void widen(ServerPlayer player) {
		var zoom = player.getAttribute(Attributes.CAMERA_DISTANCE);
		boolean wide = player.getVehicle() instanceof DuckEntity;

		if (zoom != null && zoom.hasModifier(WIDE) != wide) {
			if (wide) {
				zoom.addTransientModifier(new AttributeModifier(WIDE, 9, AttributeModifier.Operation.ADD_VALUE));
			} else {
				zoom.removeModifier(WIDE);
			}
		}
	}

	// ---------- a cada tick

	static void tick(ServerLevel level) {
		DuckBath bath = of(level);

		if (level.getGameTime() % 2 == 0) {
			bath.guard(level);
		}

		if (!isLoaded(level)) {
			return;
		}

		if (!bath.ready) {
			bath.begin(level);
		}

		if (level.getGameTime() % 20 == 9) {
			bath.appear(level);
		}

		for (ServerPlayer player : level.players()) {
			bath.present(level, player);
			widen(player);
		}

		DuckEntity duck = duck(level);

		if (duck == null || piece(level, BathEntity.DRAIN, 0) == null) {
			return;
		}

		bath.frost(level);
		bath.pour(level);
		bath.wrestle(level);
		bath.whirl(level, duck);
		bath.sail(level, duck);
	}

	// ---------- testes e comandos

	/** Volta ao começo, ou já resolvida. */
	public static void set(ServerLevel level, boolean open) {
		DuckBath bath = of(level);
		bath.open = open;
		bath.setDirty();

		if (bath.ready) {
			bath.restart(level);
		}
	}

	public static void forgetScenes(ServerLevel level) {
		of(level).seen.clear();
		of(level).setDirty();
	}

	/** Só para os testes: ninguém mais precisa ver a apresentação. */
	public static void skipScene(ServerPlayer player) {
		of(player.level()).seen.add(player.getUUID());
	}

	public static boolean isOpen(ServerLevel level) {
		return of(level).open;
	}

	/** Já saiu do patinho e não está assistindo a nenhuma cena da banheira? */
	static boolean isFree(ServerLevel level, ServerPlayer player) {
		return level.dimension() == PaintedKingdom.LEVEL && of(level).open && !player.isPassenger() && !of(level).isWatching(player);
	}

	public static boolean isReady(ServerLevel level) {
		return of(level).ready;
	}

	/** Resumo do que está acontecendo: medidas, pato, ralo, polvo e gelo. */
	public static String describe(ServerLevel level) {
		DuckBath bath = of(level);
		return Arrays.toString(bath.level) + " " + bath.mode + " u=" + Math.round(bath.du * 10) / 10.0 + " s=" + Math.round(bath.ds * 10) / 10.0
				+ " d=" + Math.round(bath.way * 10) / 10.0 + " ralo=" + bath.drain + " garra=" + bath.grab + " gelo=" + bath.ice + " anda=" + bath.moving;
	}

	public static int[] measures(ServerLevel level) {
		return of(level).level.clone();
	}

	public static boolean isCalm(ServerLevel level) {
		DuckBath bath = of(level);
		return !bath.moving && bath.ice <= 0 && bath.chill <= 0 && bath.thaw <= 0 && bath.grab < 0 && bath.soon < 0;
	}

	public static double[] duckAt(ServerLevel level) {
		DuckBath bath = of(level);
		return new double[] { bath.du, bath.ds, bath.way };
	}

	public static String mode(ServerLevel level) {
		return of(level).mode.name();
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Scene.TYPE, Scene.CODEC);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("banheira").executes(context -> {
							forgetScenes(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL));
							set(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL), false);
							return 1;
						}).then(Commands.literal("abrir").executes(context -> {
							set(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL), true);
							return 1;
						})))));

		// cair dentro da banheira não machuca, e nada machuca quem está assistindo
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(entity instanceof ServerPlayer player && player.level().dimension() == PaintedKingdom.LEVEL
						&& (source.is(DamageTypeTags.IS_FALL) && isBath(entity.level(), entity.position()) || of(player.level()).isWatching(player))));
	}
}
