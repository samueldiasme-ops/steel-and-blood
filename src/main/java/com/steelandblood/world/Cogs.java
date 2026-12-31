package com.steelandblood.world;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.CogEntity;
import com.steelandblood.entity.CogMachineEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.item.ModItems;

/**
 * As quatro engrenagens do portão do Ferreiro. O mundo guarda onde cada uma está; quem as desenha no chão ou nas
 * costas são só cópias, refeitas quando preciso. Assim nenhuma engrenagem se perde.
 */
public final class Cogs extends SavedData {
	public static final int IRON = 0;
	public static final int JADE = 1;
	public static final int COPPER = 2;
	public static final int BRASS = 3;
	public static final int COUNT = 4;
	/** Unidades do modelo por bloco. */
	public static final double UNIT = 17.8;
	/** Pinos da máquina, vistos de frente: o motor e depois ferro, latão, jade e cobre. */
	public static final double[] PIN_X = { 175, 164.29, 144.89, 123.18, 107.13 };
	public static final double[] PIN_Y = { 34, 45.89, 57.09, 43.52, 57.98 };
	/** Que engrenagem serve em cada pino (o pino 0 é o do motor). */
	public static final int[] PIN_COG = { -1, IRON, BRASS, JADE, COPPER };
	/** Quanto cada uma atrasa quem carrega. */
	private static final double[] SLOW = { -0.10, -0.20, -0.35, -0.55 };
	private static final float STRONG_HIT = 6;
	private static final int JAM_TICKS = 18;
	private static final int GATE_WIDE = 2;
	private static final int GATE_HIGH = 6;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	private static final Identifier SLOWNESS = SteelAndBlood.id("engrenagem_nas_costas");

	private static final AttachmentType<Integer> CARRIED = AttachmentRegistry.<Integer>builder()
			.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
			.buildAndRegister(SteelAndBlood.id("engrenagem"));

	private static final Codec<Cogs> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("bits").forGetter(cogs -> cogs.bits),
			Codec.BOOL.fieldOf("open").forGetter(cogs -> cogs.open),
			Vec3.CODEC.listOf().fieldOf("spots").forGetter(cogs -> List.of(cogs.spots))).apply(instance, Cogs::new));
	private static final SavedDataType<Cogs> TYPE = new SavedDataType<>(SteelAndBlood.id("engrenagens"), Cogs::new, CODEC, null);

	/** Engrenagens já encaixadas, um bit por tipo. */
	private int bits;
	private boolean open;
	/** Onde cada uma está, ou o último lugar firme por onde passou quem a carrega. */
	private final Vec3[] spots = new Vec3[COUNT];

	/** Presas na máquina, prestes a serem cuspidas: quantos ticks faltam. */
	private final int[] jammed = new int[COUNT];
	private final int[] jamPin = new int[COUNT];
	/** De onde a engrenagem voa até cair no lugar dela. */
	private final Vec3[] tossed = new Vec3[COUNT];
	private int opening = -1;
	private final Map<UUID, Double> walked = new HashMap<>();
	private final Map<UUID, Vec3> before = new HashMap<>();

	private Cogs() {
		for (int kind = 0; kind < COUNT; kind++) {
			spots[kind] = home(kind);
		}
	}

	private Cogs(int bits, boolean open, List<Vec3> saved) {
		this();
		this.bits = bits;
		this.open = open;

		for (int kind = 0; kind < Math.min(COUNT, saved.size()); kind++) {
			spots[kind] = saved.get(kind);
		}
	}

	private static Cogs of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	// ---------- lugares

	/** O apoio de cada engrenagem, numa sala da caverna. */
	public static Vec3 home(int kind) {
		return Vec3.atBottomCenterOf(PaintedMap.get().notes("engrenagem").get(kind).pos()).add(0, 0.5, 0);
	}

	/** Meio do vão, no chão, na face da parede. */
	public static Vec3 machine() {
		BlockPos gate = PaintedMap.get().point("maquina");
		return new Vec3(gate.getX() + 0.5, gate.getY(), gate.getZ());
	}

	public static Vec3 pin(int pin) {
		return machine().add(-PIN_X[pin] / UNIT, PIN_Y[pin] / UNIT, -0.75);
	}

	private static boolean isPanel(BlockPos pos) {
		BlockPos gate = PaintedMap.get().point("maquina");
		int x = gate.getX() - pos.getX();
		int y = pos.getY() - gate.getY();
		return pos.getZ() == gate.getZ() && x >= 3 && x <= 11 && y >= 0 && y <= 6;
	}

	private static boolean isCave(Vec3 at) {
		return at.x > 556 && at.x < 798 && at.y > 26 && at.y < 82 && at.z > 504 && at.z < 798;
	}

	// ---------- quem carrega

	/** Tipo da engrenagem nas costas, ou -1. */
	public static int carried(Player player) {
		return player.getAttachedOrElse(CARRIED, -1);
	}

	private static void load(ServerPlayer player, int kind) {
		if (kind < 0) {
			player.removeAttached(CARRIED);
		} else {
			player.setAttached(CARRIED, kind);
		}

		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);

		if (kind < 0) {
			speed.removeModifier(SLOWNESS);
		} else {
			speed.addOrUpdateTransientModifier(new AttributeModifier(SLOWNESS, SLOW[kind], AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	private static void sound(ServerLevel level, Vec3 at, SoundEvent event, float volume, float pitch) {
		level.playSound(null, at.x, at.y, at.z, event, SoundSource.BLOCKS, volume, pitch);
	}

	/** Som de cada tamanho: a pequena é aguda, a gigante é grave. */
	private static float pitch(int kind) {
		return 1.45F - kind * 0.25F;
	}

	private static void tell(ServerPlayer player, String key, Object... args) {
		player.sendOverlayMessage(Component.translatable("message.sab.engrenagem." + key, args));
	}

	/** Alguém clicou numa engrenagem no chão. */
	public static void take(ServerPlayer player, CogEntity cog) {
		if (player.isSpectator() || !player.isAlive() || cog.isRemoved()) {
			return;
		}

		if (carried(player) >= 0) {
			tell(player, "uma");
			return;
		}

		Cogs cogs = of(player.level());
		int kind = cog.kind();
		cog.discard();
		cogs.spots[kind] = cog.position();
		cogs.setDirty();
		load(player, kind);
		sound(player.level(), player.position(), ModEntities.COG_LIFT, 1.2F, pitch(kind));
		tell(player, "pegou", Component.translatable(ModItems.COGS.get(kind).getDescriptionId()));
	}

	/** Só no criativo: traz a engrenagem deste tipo para as costas, tirando de onde estiver. */
	public static void summon(ServerPlayer player, int kind) {
		if (player.level().dimension() != PaintedKingdom.LEVEL || !isCave(player.position())) {
			tell(player, "reino");
			return;
		}

		if (carried(player) >= 0) {
			tell(player, "uma");
			return;
		}

		ServerLevel level = player.level();
		Cogs cogs = of(level);

		if ((cogs.bits >> kind & 1) != 0) {
			tell(player, "ocupado");
			return;
		}

		level.players().stream().filter(other -> carried(other) == kind).forEach(other -> load(other, -1));
		level.getEntities(ModEntities.COG, cog -> cog.kind() == kind).forEach(Entity::discard);
		cogs.spots[kind] = player.position();
		cogs.setDirty();
		load(player, kind);
		sound(level, player.position(), ModEntities.COG_LIFT, 1.2F, pitch(kind));
	}

	/** A engrenagem cai das costas, no último lugar firme. */
	private void drop(ServerLevel level, ServerPlayer player, boolean here) {
		int kind = carried(player);

		if (kind < 0) {
			return;
		}

		load(player, -1);

		if (here && player.onGround() && isFirm(level, player)) {
			spots[kind] = player.position();
		}

		tossed[kind] = spots[kind].add(0, 1.3, 0);
		setDirty();
		spawn(level, kind);
		sound(level, spots[kind], ModEntities.COG_DROP, 1.4F, pitch(kind));
	}

	private static boolean isFirm(ServerLevel level, ServerPlayer player) {
		return !player.isInLava() && !player.isInWater() && isCave(player.position())
				&& level.getBlockState(player.blockPosition()).getFluidState().isEmpty();
	}

	// ---------- máquina

	private static int nearestPin(Vec3 hit) {
		Vec3 way = hit.subtract(machine());
		double best = 27;
		int found = -1;

		for (int pin = 1; pin < PIN_X.length; pin++) {
			double far = Math.hypot(-way.x * UNIT - PIN_X[pin], way.y * UNIT - PIN_Y[pin]);

			if (far < best) {
				best = far;
				found = pin;
			}
		}

		return found;
	}

	private static CogMachineEntity entity(ServerLevel level) {
		return level.getEntities(ModEntities.COG_MACHINE, machine -> true).stream().findFirst().orElse(null);
	}

	private int missing() {
		return COUNT - Integer.bitCount(bits);
	}

	private void touch(ServerLevel level, ServerPlayer player, Vec3 hit) {
		int kind = carried(player);

		if (kind < 0) {
			if (missing() == 1) {
				tell(player, "falta");
			} else {
				tell(player, "faltam", missing());
			}

			return;
		}

		int pin = nearestPin(hit);

		if (pin < 0) {
			tell(player, "mire");
			return;
		}

		if ((bits >> PIN_COG[pin] & 1) != 0) {
			tell(player, "ocupado");
			return;
		}

		CogMachineEntity machine = entity(level);

		if (machine == null) {
			return;
		}

		load(player, -1);
		Vec3 at = pin(pin);

		if (PIN_COG[pin] != kind) {
			jammed[kind] = JAM_TICKS;
			jamPin[kind] = pin;
			machine.jam(pin, kind);
			sound(level, at, ModEntities.COG_JAM, 1.6F, 1);
			tell(player, "errada");
			return;
		}

		bits |= 1 << kind;
		setDirty();
		machine.show(bits, false);
		sound(level, at, ModEntities.COG_FIT, 1.6F, pitch(kind));
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z - 0.2, 14, 0.3, 0.3, 0.1, 0.3);

		if (missing() == 0) {
			opening = 0;
		} else if (missing() == 1) {
			tell(player, "certa1");
		} else {
			tell(player, "certa", missing());
		}
	}

	private void tickMachine(ServerLevel level) {
		CogMachineEntity machine = entity(level);

		for (int kind = 0; kind < COUNT; kind++) {
			if (jammed[kind] > 0) {
				Vec3 at = pin(jamPin[kind]);

				if (jammed[kind] % 4 == 0) {
					level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z - 0.2, 6, 0.3, 0.3, 0.1, 0.4);
				}

				if (--jammed[kind] == 0) {
					level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z - 0.3, 14, 0.25, 0.25, 0.15, 0.08);
					sound(level, at, ModEntities.COG_SPIT, 1.6F, 1);
					Vec3 floor = machine();
					spots[kind] = new Vec3(Math.clamp(at.x + level.getRandom().nextDouble() * 2 - 1, floor.x - 9, floor.x - 4), floor.y, floor.z - 3.6);
					tossed[kind] = at;
					setDirty();
					spawn(level, kind);
				}
			}
		}

		// o mundo pode ter fechado entre a última peça e o portão
		if (!open && opening < 0 && missing() == 0) {
			opening = 0;
		}

		if (opening < 0 || machine == null) {
			return;
		}

		Vec3 at = machine();

		if (opening == 10) {
			open = true;
			setDirty();
			machine.show(bits, true);
			sound(level, pin(2), ModEntities.COG_TURN, 2.0F, 1);

			for (ServerPlayer player : level.players()) {
				if (player.position().distanceTo(at) < 48) {
					tell(player, "abriu");
				}
			}
		} else if (opening == 32) {
			sound(level, at.add(0, 3, 0), ModEntities.COG_GATE, 2.5F, 1);
		}

		if (opening >= 34 && (opening - 34) % 8 == 0 && (opening - 34) / 8 < GATE_HIGH) {
			row(level, (opening - 34) / 8, false);
		}

		if (opening > 10 && opening % 20 == 5) {
			Vec3 chimney = at.add(-191 / UNIT, 2.1, -0.6);
			level.sendParticles(ParticleTypes.CLOUD, chimney.x, chimney.y, chimney.z, 8, 0.1, 0.2, 0.1, 0.04);
		}

		if (++opening > 100) {
			opening = -1;
		}
	}

	/** Uma fileira de barreiras no vão: é ela que segura o jogador, a grade é só desenho. */
	private static void row(ServerLevel level, int y, boolean closed) {
		BlockPos gate = PaintedMap.get().point("maquina");

		for (int x = -GATE_WIDE; x <= GATE_WIDE; x++) {
			BlockPos pos = gate.offset(x, y, 1);
			BlockState now = level.getBlockState(pos);

			if (closed ? now.isAir() : now.is(Blocks.BARRIER)) {
				level.setBlock(pos, closed ? Blocks.BARRIER.defaultBlockState() : Blocks.AIR.defaultBlockState(), FLAGS);
			}
		}
	}

	// ---------- cópias no mundo

	private void spawn(ServerLevel level, int kind) {
		CogEntity cog = ModEntities.COG.create(level, EntitySpawnReason.STRUCTURE);
		cog.setup(kind, spots[kind].distanceTo(home(kind)) < 0.1, tossed[kind] == null ? Vec3.ZERO : tossed[kind].subtract(spots[kind]));
		cog.snapTo(spots[kind].x, spots[kind].y, spots[kind].z, 0, 0);
		tossed[kind] = null;
		level.addFreshEntity(cog);
	}

	private void appear(ServerLevel level) {
		BlockPos gate = PaintedMap.get().point("maquina");

		if (level.isPositionEntityTicking(gate) && MapPatch.isCogReady(level, gate) && MapPatch.isCogReady(level, gate.west(12))
				&& entity(level) == null) {
			BossAreas.add(level, new BoundingBox(gate.getX() - 16, gate.getY() - 3, gate.getZ() - 4, gate.getX() + 14, gate.getY() + 20,
					gate.getZ() + 22));
			CogMachineEntity machine = ModEntities.COG_MACHINE.create(level, EntitySpawnReason.STRUCTURE);
			Vec3 at = machine();
			machine.snapTo(at.x, at.y, at.z, 0, 0);
			machine.show(bits, open);
			level.addFreshEntity(machine);

			if (opening < 0) {
				for (int y = 0; y < GATE_HIGH; y++) {
					row(level, y, !open);
				}
			}
		}

		for (int kind = 0; kind < COUNT; kind++) {
			int wanted = kind;
			BlockPos pos = BlockPos.containing(spots[kind]);

			if ((bits >> kind & 1) == 0 && jammed[kind] == 0 && level.isPositionEntityTicking(pos) && MapPatch.isCogReady(level, pos)
					&& level.players().stream().noneMatch(player -> carried(player) == wanted)
					&& level.getEntities(ModEntities.COG, cog -> cog.kind() == wanted).isEmpty()) {
				spawn(level, kind);
			}
		}
	}

	private void follow(ServerLevel level, ServerPlayer player) {
		int kind = carried(player);

		if (kind < 0) {
			walked.remove(player.getUUID());
			before.remove(player.getUUID());
			return;
		}

		if (!player.isAlive() || player.isSpectator()) {
			drop(level, player, false);
			return;
		}

		if (!isCave(player.position())) {
			drop(level, player, false);
			tell(player, "caverna");
			return;
		}

		Vec3 now = player.position();
		Vec3 last = before.put(player.getUUID(), now);

		// teleporte: a engrenagem fica onde estava
		if (last != null && last.distanceTo(now) > 16) {
			drop(level, player, false);
			return;
		}

		if (!player.onGround()) {
			return;
		}

		if (isFirm(level, player)) {
			spots[kind] = now;

			if (level.getGameTime() % 40 == 0) {
				setDirty();
			}
		}

		double way = last == null ? 0 : now.subtract(last).horizontalDistance();
		double total = walked.merge(player.getUUID(), way, Double::sum);

		if (kind >= COPPER && total > (kind == BRASS ? 1.5 : 1.9)) {
			walked.put(player.getUUID(), 0.0);
			sound(level, now, ModEntities.COG_STEP, kind == BRASS ? 0.9F : 0.45F, kind == BRASS ? 0.95F : 1.25F);

			if (kind == BRASS) {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, player.getBlockStateOn()), now.x, now.y + 0.1, now.z, 8, 0.25, 0.02,
						0.25, 0.05);
			}
		}
	}

	static void tick(ServerLevel level) {
		Cogs cogs = of(level);

		for (ServerPlayer player : List.copyOf(level.players())) {
			cogs.follow(level, player);
		}

		// quem saiu do quadro com ela nas costas deixou a engrenagem para trás
		if (level.getGameTime() % 5 == 0) {
			for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
				if (player.level() != level && carried(player) >= 0) {
					load(player, -1);
				}
			}
		}

		cogs.tickMachine(level);

		if (level.getGameTime() % 10 == 3) {
			cogs.appear(level);
			cogs.release(level);
		}
	}

	/** Mundo antigo: quem ficou do lado de dentro com o portão fechado passa para o lado de fora. */
	private void release(ServerLevel level) {
		if (open || opening >= 0) {
			return;
		}

		Vec3 at = machine();

		for (ServerPlayer player : level.players()) {
			Vec3 way = player.position().subtract(at);

			if (way.z > 1.9 && way.z < 3.4 && Math.abs(way.x) < 2.6 && way.y > -0.5 && way.y < 6 && !player.isSpectator()) {
				player.teleportTo(at.x, at.y, at.z - 2);
			}
		}
	}

	// ---------- testes e comandos

	/** Volta tudo ao começo: engrenagens nos apoios e portão fechado. */
	public static void reset(ServerLevel level) {
		Cogs cogs = of(level);
		level.players().forEach(player -> load(player, -1));
		level.getEntities(ModEntities.COG, cog -> true).forEach(Entity::discard);
		level.getEntities(ModEntities.COG_MACHINE, machine -> true).forEach(Entity::discard);
		cogs.bits = 0;
		cogs.open = false;
		cogs.opening = -1;

		for (int kind = 0; kind < COUNT; kind++) {
			cogs.spots[kind] = home(kind);
			cogs.jammed[kind] = 0;
			cogs.tossed[kind] = null;
		}

		cogs.setDirty();
	}

	public static int bits(ServerLevel level) {
		return of(level).bits;
	}

	public static boolean isOpen(ServerLevel level) {
		return of(level).open;
	}

	public static Vec3 spot(ServerLevel level, int kind) {
		return of(level).spots[kind];
	}

	public static void initialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("engrenagens").executes(context -> {
							ServerLevel kingdom = context.getSource().getServer().getLevel(PaintedKingdom.LEVEL);

							if (kingdom != null) {
								reset(kingdom);
							}

							return 1;
						}))));
		UseBlockCallback.EVENT.register(Cogs::click);
		UseItemCallback.EVENT.register((player, level, hand) -> {
			var item = player.getItemInHand(hand).getItem();

			if (player instanceof ServerPlayer server && carried(player) >= 0 && (item instanceof ProjectileWeaponItem || item instanceof TridentItem)) {
				tell(server, "ataque");
				server.containerMenu.sendAllDataToRemote();
				return InteractionResult.FAIL;
			}

			return InteractionResult.PASS;
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer server && carried(player) >= 0) {
				tell(server, "ataque");
				return InteractionResult.FAIL;
			}

			return InteractionResult.PASS;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity instanceof ServerPlayer player && taken >= STRONG_HIT && carried(player) >= 0
					&& player.level().dimension() == PaintedKingdom.LEVEL) {
				of(player.level()).drop(player.level(), player, true);
				tell(player, "caiu");
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player && carried(player) >= 0 && player.level().dimension() == PaintedKingdom.LEVEL) {
				of(player.level()).drop(player.level(), player, false);
			}
		});
	}

	private static InteractionResult click(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (player.isSpectator() || level.dimension() != PaintedKingdom.LEVEL) {
			return InteractionResult.PASS;
		}

		boolean panel = isPanel(hit.getBlockPos()) && hit.getDirection() == Direction.NORTH;

		if (panel) {
			if (level instanceof ServerLevel server && hand == InteractionHand.MAIN_HAND) {
				Cogs cogs = of(server);

				if (!cogs.open && cogs.opening < 0) {
					cogs.touch(server, (ServerPlayer) player, hit.getLocation());
				}
			}

			return InteractionResult.SUCCESS;
		}

		if (carried(player) >= 0 && player.isSecondaryUseActive()) {
			if (level instanceof ServerLevel server && hand == InteractionHand.MAIN_HAND) {
				of(server).drop(server, (ServerPlayer) player, true);
			}

			return InteractionResult.SUCCESS;
		}

		return InteractionResult.PASS;
	}
}
