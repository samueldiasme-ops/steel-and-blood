package com.steelandblood.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.world.ToyTower;

/**
 * As peças do Móbile do Berço que se mexem. O lugar de cada uma sai da hora do mundo, igual no servidor e no
 * cliente; quem está em cima é levado junto pelo próprio jogo dele. Não são salvas: {@link ToyTower} as refaz.
 */
public class ToyEntity extends Entity implements Raft {
	/** Almofadas do carrossel, balanços, caixa-surpresa, peças do móbile e caixinha de música. */
	public static final int CUSHION = 0;
	public static final int SWING = 1;
	public static final int CLOWN = 2;
	public static final int MOBILE = 3;
	public static final int BOX = 4;
	/** Dominós: só aparecem enquanto estão tombados; de pé, são blocos. */
	public static final int DOMINO = 5;
	public static final int[] COUNT = { 4, 2, 1, 5, 1, 5 };

	public static final double RING = 6.5;
	/** Uma volta do carrossel em 12 segundos. */
	private static final int LAP = 240;
	private static final double SWAY = 3.5;
	private static final int SWAY_LAP = 120;
	/** O móbile balança 14 graus para cada lado, em 10 segundos. */
	private static final double ROCK = 14;
	private static final int ROCK_LAP = 200;
	private static final double STEP = 50;
	/** Dominó: tomba, fica no chão e se levanta. */
	public static final int DOMINO_DOWN = 82;
	public static final double ARM = 7.6;
	/** Quem para em cima de uma peça do móbile tem quase 1 segundo antes de ela descer. */
	private static final int PATIENCE = 18;
	private static final double SINK = 0.05;
	private static final double RISE = 0.1;
	private static final double DEEPEST = 4;
	private static final float[] WIDE = { 3, 3.4F, 4, 4.2F, 1.7F, 0.5F };
	private static final float[] HIGH = { 0.8F, 0.4F, 0.1F, 0.5F, 2.4F, 0.1F };

	private static final EntityDataAccessor<BlockPos> ORIGIN = SynchedEntityData.defineId(ToyEntity.class, EntityDataSerializers.BLOCK_POS);
	/** Tipo * 16 + número. */
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(ToyEntity.class, EntityDataSerializers.INT);
	/** Móbile: quanto já tinha descido, e a hora em que alguém subiu ou saiu. */
	private static final EntityDataAccessor<Float> FROM = SynchedEntityData.defineId(ToyEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> SINCE = SynchedEntityData.defineId(ToyEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DOWN = SynchedEntityData.defineId(ToyEntity.class, EntityDataSerializers.BOOLEAN);

	/** Hora em que a torre se acalmou (canção tocada), ou a hora em que a caixinha acordou; 0 é ainda não. */
	private static final EntityDataAccessor<Integer> WOKEN = SynchedEntityData.defineId(ToyEntity.class, EntityDataSerializers.INT);

	/** Voltas da manivela mostradas neste jogo, sempre correndo atrás das do servidor. */
	private float shown;
	private float shownBefore;

	public ToyEntity(EntityType<? extends ToyEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(ORIGIN, BlockPos.ZERO);
		builder.define(KIND, 0);
		builder.define(FROM, 0F);
		builder.define(SINCE, 0);
		builder.define(DOWN, false);
		builder.define(WOKEN, 0);
	}

	public void setup(BlockPos origin, int kind, int index) {
		entityData.set(ORIGIN, origin);
		entityData.set(KIND, kind * 16 + index);
		refreshDimensions();
		Vec3 at = spot(time());
		snapTo(at.x, at.y, at.z, 0, 0);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (KIND.equals(key)) {
			refreshDimensions();
		}
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		return EntityDimensions.fixed(WIDE[kind()], HIGH[kind()]);
	}

	public int kind() {
		return entityData.get(KIND) / 16;
	}

	public int index() {
		return entityData.get(KIND) % 16;
	}

	private long time() {
		return level().getGameTime();
	}

	// ---------- onde está

	/** Ângulo da almofada em volta do mastro. */
	public double angle(double time) {
		return index() * Math.PI / 2 + time % LAP * Math.PI * 2 / LAP;
	}

	public double sway(double time) {
		return Math.sin(time % SWAY_LAP * Math.PI * 2 / SWAY_LAP) * (index() == 0 ? SWAY : -SWAY);
	}

	/** Direção do braço desta peça do móbile. Depois da canção ele para virado para um lado, longe do lençol. */
	public double arm(double time) {
		double rock = Math.sin(time % ROCK_LAP * Math.PI * 2 / ROCK_LAP) * ROCK;
		int calm = entityData.get(WOKEN);
		double r = calm == 0 ? 0 : Math.clamp((time - calm) / 30, 0.0, 1.0);
		return Math.toRadians(34 - index() * STEP + rock + (ROCK - rock) * r);
	}

	private double sunk(double time) {
		double since = time - entityData.get(SINCE);
		double from = entityData.get(FROM);
		return entityData.get(DOWN) ? Math.min(Math.max(DEEPEST, from), from + Math.max(0, since - PATIENCE) * SINK) : Math.max(0, from - Math.max(0, since) * RISE);
	}

	/** Meio da face de cima, contado do canto da coluna do meio da torre. */
	public static Vec3 rest(int kind, int index) {
		return switch (kind) {
			case CUSHION -> new Vec3(0.5, 10, 0.5);
			case SWING -> index == 0 ? new Vec3(-9.5, 16, -3.5) : new Vec3(-9.5, 17, 2.2);
			case CLOWN -> new Vec3(-6, 17, 10);
			case MOBILE -> {
				double angle = Math.toRadians(34 - index * STEP);
				yield new Vec3(0.5 + ARM * Math.cos(angle), 27 + index, 0.5 + ARM * Math.sin(angle));
			}
			case DOMINO -> new Vec3(-12 + index * 4, 0.1, 12.5);
			default -> new Vec3(4, 35.4, -1.5);
		};
	}

	/** Meio da face de cima neste instante. */
	public Vec3 top(double time) {
		Vec3 at = Vec3.atLowerCornerOf(entityData.get(ORIGIN)).add(rest(kind(), index()));

		return switch (kind()) {
			case CUSHION -> at.add(Math.cos(angle(time)) * RING, 0, Math.sin(angle(time)) * RING);
			case SWING -> at.add(sway(time), 0, 0);
			case MOBILE -> Vec3.atLowerCornerOf(entityData.get(ORIGIN)).add(0.5 + Math.cos(arm(time)) * ARM, rest(MOBILE, index()).y - sunk(time),
					0.5 + Math.sin(arm(time)) * ARM);
			default -> at;
		};
	}

	private Vec3 spot(double time) {
		return top(time).add(0, -HIGH[kind()], 0);
	}

	/** Quanto andou no último tick. */
	@Override
	public Vec3 drift() {
		return spot(time()).subtract(spot(time() - 1));
	}

	public boolean isFloor() {
		return kind() == CUSHION || kind() == SWING || kind() == MOBILE;
	}

	/** Alguém está de pé aqui em cima? */
	@Override
	public boolean carries(Entity rider) {
		var box = getBoundingBox();
		return isFloor() && Math.abs(rider.getY() - box.maxY) < 0.17 && rider.getBoundingBox().inflate(0, 0.2, 0).intersects(box);
	}

	@Override
	public void tick() {
		if (entityData.get(ORIGIN).equals(BlockPos.ZERO)) {
			return;
		}

		setOldPosAndRot();
		Vec3 at = spot(time());
		setPos(at.x, at.y, at.z);

		if (kind() == MOBILE && level() instanceof ServerLevel level) {
			boolean pressed = level.players().stream().anyMatch(player -> !player.isSpectator() && player.onGround() && carries(player));

			if (pressed != entityData.get(DOWN)) {
				entityData.set(FROM, (float) sunk(time()));
				entityData.set(SINCE, (int) time());
				entityData.set(DOWN, pressed);
			}
		}

		if (kind() == BOX && level().isClientSide()) {
			shownBefore = shown;
			shown += Math.clamp(entityData.get(SINCE) - shown, -4F, entityData.get(DOWN) ? 1.5F : 0.6F);
		}
	}

	// ---------- caixa-surpresa e caixinha de música

	public void launch() {
		entityData.set(SINCE, (int) time());
		entityData.set(DOWN, true);
	}

	/** Ticks desde que o palhaço pulou. */
	public float sinceLaunch(float partial) {
		return entityData.get(DOWN) ? time() - entityData.get(SINCE) + partial : 10000;
	}

	/** Ticks desde que o dominó tombou, ou -1 de pé. */
	public float sinceFall(float partial) {
		return entityData.get(DOWN) ? time() - entityData.get(SINCE) + partial : -1;
	}

	public void topple(boolean down) {
		entityData.set(SINCE, (int) time());
		entityData.set(DOWN, down);
	}

	/** Móbile: para de balançar. Caixinha: acorda. */
	public void wake(boolean now, boolean longAgo) {
		if (now != (entityData.get(WOKEN) != 0)) {
			entityData.set(WOKEN, !now ? 0 : longAgo ? 1 : (int) time());
		}
	}

	/** Ticks desde que a caixinha acordou, ou -1. */
	public float sinceWake(float partial) {
		return entityData.get(WOKEN) == 0 ? -1 : time() - entityData.get(WOKEN) + partial;
	}

	public float wide() {
		return WIDE[kind()];
	}

	public void turned(int ticks, boolean turning) {
		entityData.set(SINCE, ticks);
		entityData.set(DOWN, turning);
	}

	public float turns(float partial) {
		return shownBefore + (shown - shownBefore) * partial;
	}

	@Override
	public boolean isPickable() {
		return kind() == BOX && !isRemoved();
	}

	@Override
	public InteractionResult interact(Player who, InteractionHand hand, Vec3 at) {
		if (kind() != BOX) {
			return InteractionResult.PASS;
		}

		if (hand == InteractionHand.MAIN_HAND && who instanceof ServerPlayer player) {
			ToyTower.crank(player);
		}

		return InteractionResult.CONSUME;
	}

	/**
	 * Só o jogo de quem anda sabe que há chão aqui. No servidor a peça está um tick à frente ou atrás, e ele
	 * acharia que o jogador entrou nela.
	 */
	@Override
	public boolean canBeCollidedWith(Entity other) {
		return isFloor() && (level().isClientSide() || !(other instanceof Player));
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
