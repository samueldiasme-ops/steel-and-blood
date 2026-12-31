package com.steelandblood.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.world.LightPuzzle;
import com.steelandblood.world.LightTemple;

/** Guarda e desenha o Templo da Luz: fica no canto noroeste do tabuleiro, no chão. */
public class LightTempleEntity extends Entity {
	/** De quanto em quanto tempo a rajada gira um espelho qualquer: 90 segundos. */
	public static final int GUST_TICKS = 1800;
	public static final int TURN_TICKS = 12;

	private static final EntityDataAccessor<Integer> VARIANT =
			SynchedEntityData.defineId(LightTempleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> BITS =
			SynchedEntityData.defineId(LightTempleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> SOLVED =
			SynchedEntityData.defineId(LightTempleEntity.class, EntityDataSerializers.BOOLEAN);

	private int gust;
	private int opening;
	private int resting;
	private int shownBits;
	private final int[] turnedAt = new int[16];

	public LightTempleEntity(EntityType<? extends LightTempleEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
		java.util.Arrays.fill(turnedAt, -100);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(VARIANT, 0);
		builder.define(BITS, 0);
		builder.define(SOLVED, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (BITS.equals(key)) {
			int now = bits();

			for (int i = 0; i < turnedAt.length; i++) {
				if (((shownBits ^ now) >> i & 1) != 0) {
					turnedAt[i] = tickCount;
				}
			}

			shownBits = now;
		}
	}

	public void setup(int variant) {
		entityData.set(VARIANT, variant);
		entityData.set(BITS, puzzle().start);
		entityData.set(SOLVED, false);
	}

	public LightPuzzle puzzle() {
		return LightPuzzle.of(entityData.get(VARIANT));
	}

	public int bits() {
		return entityData.get(BITS);
	}

	public boolean isSolved() {
		return entityData.get(SOLVED);
	}

	/** 0 logo depois do giro, 1 quando o espelho parou. */
	public float turned(int mirror, float partial) {
		return Math.clamp((tickCount - turnedAt[mirror] + partial) / TURN_TICKS, 0.0F, 1.0F);
	}

	/** Meio de uma casa, no chão. */
	public Vec3 cell(double x, double z) {
		return position().add((x + 0.5) * LightPuzzle.CELL, 0, (z + 0.5) * LightPuzzle.CELL);
	}

	/** Espelho na casa deste bloco, ou -1. */
	public int mirrorAt(BlockPos pos) {
		int x = pos.getX() - getBlockX();
		int z = pos.getZ() - getBlockZ();
		int y = pos.getY() - getBlockY();
		int size = LightPuzzle.SIDE * LightPuzzle.CELL;
		return x < 0 || z < 0 || y < 0 || y > 3 || x >= size || z >= size ? -1 : puzzle().mirrorAt(x / LightPuzzle.CELL, z / LightPuzzle.CELL);
	}

	/** Alguém empurrou um espelho. */
	public boolean push(ServerLevel level, int mirror) {
		if (isSolved() || resting > 0) {
			return false;
		}

		resting = 7;
		change(level, puzzle().turn(bits(), mirror), mirror);
		return true;
	}

	private void sound(ServerLevel level, Vec3 at, SoundEvent event, float volume, float pitch) {
		level.playSound(null, at.x, at.y + 1, at.z, event, SoundSource.BLOCKS, volume, pitch);
	}

	private void change(ServerLevel level, int bits, int mirror) {
		LightPuzzle puzzle = puzzle();
		int before = puzzle.trace(bits()).seals();
		int after = puzzle.trace(bits).seals();
		Vec3 at = cell(puzzle.mirrors[mirror].x(), puzzle.mirrors[mirror].z());
		entityData.set(BITS, bits);
		sound(level, at, ModEntities.TEMPLE_MIRROR, 1.4F, 0.95F + random.nextFloat() * 0.1F);

		if (Integer.bitCount(after) > Integer.bitCount(before)) {
			sound(level, at, ModEntities.TEMPLE_SEAL, 3.0F, 0.9F + Integer.bitCount(after) * 0.12F);
		} else if (Integer.bitCount(after) < Integer.bitCount(before)) {
			sound(level, at, ModEntities.TEMPLE_DARK, 2.0F, 1.0F);
		}

		if (after == (1 << puzzle.seals.length) - 1) {
			entityData.set(SOLVED, true);
			opening = 0;
		}
	}

	/** Só para os testes e comandos: põe os espelhos na combinação certa menos um giro. */
	public void almost(ServerLevel level) {
		entityData.set(BITS, puzzle().turn(puzzle().solution, 0));
	}

	/** Só para os testes: a rajada vem no próximo tick. */
	public void hurry() {
		gust = GUST_TICKS;
	}

	@Override
	public void tick() {
		super.tick();

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		if (resting > 0) {
			resting--;
		}

		if (isSolved()) {
			if (opening < 60) {
				opening++;

				if (opening == 14) {
					sound(level, LightTemple.door(blockPosition()), ModEntities.TEMPLE_DOOR, 4.0F, 1.0F);

					for (ServerPlayer player : level.players()) {
						if (player.position().distanceTo(cell(5, 5)) < 50) {
							player.sendOverlayMessage(Component.translatable("message.sab.temple_open"));
						}
					}
				}

				LightTemple.open(level, blockPosition(), opening - 14);
			}

			return;
		}

		boolean visited = level.players().stream().anyMatch(player -> !player.isSpectator() && isInside(player));

		if (!visited) {
			return;
		}

		if (++gust == GUST_TICKS - 50) {
			sound(level, cell(5, 5), ModEntities.TEMPLE_GUST, 3.0F, 1.0F);
		}

		if (gust > GUST_TICKS - 50) {
			for (int i = 0; i < 6; i++) {
				Vec3 at = cell(random.nextDouble() * 11 - 0.5, random.nextDouble() * 11 - 0.5);
				level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState()), at.x,
						at.y + 1 + random.nextDouble() * 3, at.z, 0, -1, 0.05, 0.3, 1);
				level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 1 + random.nextDouble() * 2, at.z, 0, -0.5, 0, 0.15, 1);
			}
		}

		if (gust >= GUST_TICKS) {
			gust = 0;
			int mirror = random.nextInt(puzzle().mirrors.length);
			int next = bits() ^ 1 << mirror;

			// a rajada atrapalha, mas nunca resolve sozinha
			if (puzzle().isSolved(next)) {
				return;
			}

			change(level, next, mirror);

			for (ServerPlayer player : level.players()) {
				if (isInside(player)) {
					player.sendOverlayMessage(Component.translatable("message.sab.temple_gust"));
				}
			}
		}
	}

	private boolean isInside(Entity entity) {
		Vec3 way = entity.position().subtract(cell(5, 5));
		return Math.abs(way.x) < 26 && Math.abs(way.z) < 26 && Math.abs(way.y) < 14;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		entityData.set(VARIANT, input.getIntOr("Variant", 0));
		entityData.set(BITS, input.getIntOr("Bits", puzzle().start));
		entityData.set(SOLVED, input.getBooleanOr("Solved", false));
		opening = isSolved() ? 60 : 0;
		gust = input.getIntOr("Gust", 0);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putInt("Variant", entityData.get(VARIANT));
		output.putInt("Bits", bits());
		output.putBoolean("Solved", isSolved());
		output.putInt("Gust", gust);
	}
}
