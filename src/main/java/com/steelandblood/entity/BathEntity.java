package com.steelandblood.entity;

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

import com.steelandblood.world.DuckBath;

/** As peças da Banheira do Patinho: válvulas, torneira fria, sabonete, tampa, botão, ralo, jatos e tentáculo. */
public class BathEntity extends Entity implements Raft {
	public static final int VALVE = 0;
	public static final int TAP = 1;
	public static final int SOAP = 2;
	public static final int PLUG = 3;
	public static final int BUTTON = 4;
	public static final int DRAIN = 5;
	public static final int JET = 6;
	public static final int TENTACLE = 7;
	public static final int[] COUNT = { 3, 1, 1, 1, 1, 1, 3, 2 };

	/** Estados. Válvula: parada, emperrada, puxada ao contrário. Tampa: gancho, na mão, no ralo. */
	public static final int IDLE = 0;
	public static final int STUCK = 1;
	public static final int REVERSE = 2;
	public static final int CARRIED = 1;
	public static final int PLACED = 2;
	/** Tentáculo: escondido, saindo e segurando, indo embora. */
	public static final int GRABBING = 1;
	public static final int LEAVING = 2;

	private static final float[] WIDE = { 2, 2, 5, 2.4F, 3, 1, 1, 3 };
	private static final float[] HIGH = { 2.9F, 2.9F, 1.6F, 1.2F, 3, 0.5F, 0.5F, 5 };

	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(BathEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(BathEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> SINCE = SynchedEntityData.defineId(BathEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> TURNS = SynchedEntityData.defineId(BathEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> HOLDER = SynchedEntityData.defineId(BathEntity.class, EntityDataSerializers.INT);
	/** Quem boia sobe e desce com a água: de que altura, para qual, a partir de quando e por quantos ticks. */
	private static final EntityDataAccessor<Float> FROM = SynchedEntityData.defineId(BathEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> TO = SynchedEntityData.defineId(BathEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> START = SynchedEntityData.defineId(BathEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> LENGTH = SynchedEntityData.defineId(BathEntity.class, EntityDataSerializers.INT);

	/** Só no servidor: quando levou o último golpe. */
	public long lastHit;

	/** Voltas do volante mostradas neste jogo, correndo atrás das do servidor. */
	private float shown;
	private float shownBefore;

	public BathEntity(EntityType<? extends BathEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(KIND, 0);
		builder.define(STATE, 0);
		builder.define(SINCE, -1000);
		builder.define(TURNS, 0);
		builder.define(HOLDER, -1);
		builder.define(FROM, 0F);
		builder.define(TO, 0F);
		builder.define(START, 0);
		builder.define(LENGTH, 0);
	}

	public void setup(int kind, int index, Vec3 at) {
		entityData.set(KIND, kind * 16 + index);
		refreshDimensions();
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

	public int state() {
		return entityData.get(STATE);
	}

	public void state(int state) {
		if (state != state()) {
			entityData.set(STATE, state);
			entityData.set(SINCE, (int) time());
		}
	}

	/** Começa de novo a animação deste estado. */
	public void restart(int state) {
		entityData.set(STATE, state);
		entityData.set(SINCE, (int) time());
	}

	/** Ticks neste estado. */
	public float since(float partial) {
		return time() - entityData.get(SINCE) + partial;
	}

	public void turn(int by) {
		entityData.set(TURNS, entityData.get(TURNS) + by);
	}

	/** Giro do volante, em voltas. */
	public float turns(float partial) {
		return shownBefore + (shown - shownBefore) * partial;
	}

	public void hold(Entity holder) {
		entityData.set(HOLDER, holder == null ? -1 : holder.getId());
	}

	public Entity holder() {
		return entityData.get(HOLDER) < 0 ? null : level().getEntity(entityData.get(HOLDER));
	}

	private long time() {
		return level().getGameTime();
	}

	// ---------- boiar

	/** Altura da água, em blocos contados do fundo da banheira; muda devagar até a nova. */
	public void water(double from, double to, long start, int length) {
		entityData.set(FROM, (float) from);
		entityData.set(TO, (float) to);
		entityData.set(START, (int) start);
		entityData.set(LENGTH, length);
	}

	public double surface(double time) {
		return DuckBath.between(entityData.get(FROM), entityData.get(TO), entityData.get(START), entityData.get(LENGTH), time);
	}

	/** O sabonete boia, e a válvula amarela vai em cima dele. */
	private boolean floats() {
		return kind() == SOAP || kind() == VALVE && index() == DuckBath.YELLOW || kind() == DRAIN;
	}

	/** Altura desta peça acima da água. */
	private double above() {
		return kind() == VALVE ? 1.1 : kind() == SOAP ? -0.5 : 0;
	}

	@Override
	public Vec3 drift() {
		return new Vec3(0, surface(time()) - surface(time() - 1), 0);
	}

	@Override
	public boolean carries(Entity rider) {
		var box = getBoundingBox();
		return kind() == SOAP && Math.abs(rider.getY() - box.maxY) < 0.2 && rider.getBoundingBox().inflate(0, 0.25, 0).intersects(box);
	}

	@Override
	public void tick() {
		setOldPosAndRot();

		// a primeira válvula tem o número zero, que o jogo não avisa que chegou
		if (getBbWidth() != WIDE[kind()]) {
			refreshDimensions();
		}

		if (floats() && entityData.get(TO) != 0) {
			setPos(getX(), DuckBath.origin().getY() + surface(time()) + above(), getZ());
		}

		if (level().isClientSide()) {
			shownBefore = shown;
			float way = entityData.get(TURNS) - shown;
			shown += Math.abs(way) > 6 ? way : Math.clamp(way, -0.06F, 0.06F);
		}
	}

	// ---------- quem toca

	@Override
	public boolean isPickable() {
		return !isRemoved() && switch (kind()) {
			case VALVE, TAP -> true;
			case PLUG -> state() == IDLE;
			case TENTACLE -> state() == GRABBING;
			default -> false;
		};
	}

	@Override
	public InteractionResult interact(Player who, InteractionHand hand, Vec3 at) {
		if (kind() != VALVE && kind() != TAP && kind() != PLUG) {
			return InteractionResult.PASS;
		}

		if (hand == InteractionHand.MAIN_HAND && who instanceof ServerPlayer player) {
			DuckBath.touch(player, this);
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return kind() == TENTACLE && state() == GRABBING && source.getEntity() instanceof ServerPlayer && DuckBath.hitTentacle(level, this);
	}

	@Override
	public boolean canBeCollidedWith(Entity other) {
		return kind() == SOAP && (level().isClientSide() || !(other instanceof Player));
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
