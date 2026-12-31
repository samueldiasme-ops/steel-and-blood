package com.steelandblood.entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.world.Atelier;

/** Os três da casa de telhado de cobertor: Dona Linha dá dicas, Seu Carretel faz bonés e o Cabideiro tem os chapéus. */
public class TailorEntity extends Mob {
	public static final int GRANNY = 0;
	public static final int SPOOL = 1;
	public static final int RACK = 2;
	public static final String[] MODELS = { "dona_linha", "seu_carretel", "cabideiro" };

	public static final int IDLE = 0;
	public static final int WAVE = 1;
	public static final int WORK = 2;
	public static final int GIVE = 3;
	private static final List<String> FILES = List.of("idle", "acena", "trabalha", "entrega");
	private static final int TIPS = 5;

	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(TailorEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> ANIM = SynchedEntityData.defineId(TailorEntity.class, EntityDataSerializers.INT);

	private int ticks;
	private int left;
	private int tip;
	private Vec3 home;
	private float homeYaw;
	private final Set<UUID> greeted = new HashSet<>();
	private final Map<UUID, Integer> clicked = new HashMap<>();
	private int clientAnimStart;

	public TailorEntity(EntityType<? extends TailorEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0);
	}

	/** Animações que existem no modelo de cada um: a Dona Linha não entrega nada. */
	public static List<String> files(int kind) {
		return kind == GRANNY ? FILES.subList(0, 3) : FILES;
	}

	public void setHome(int kind, Vec3 at, float yaw) {
		entityData.set(KIND, kind);
		home = at;
		homeYaw = yaw;
		snapTo(at.x, at.y, at.z, yaw, 0);
		turn(yaw);
	}

	private void turn(float yaw) {
		setYRot(yaw);
		setYBodyRot(yaw);
		setYHeadRot(yaw);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(KIND, GRANNY);
		builder.define(ANIM, IDLE);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (ANIM.equals(key) && level().isClientSide()) {
			clientAnimStart = tickCount;
		}
	}

	public int kind() {
		return entityData.get(KIND);
	}

	public int anim() {
		return entityData.get(ANIM);
	}

	public float animTime(float partial) {
		return (level().isClientSide() ? tickCount - clientAnimStart : ticks) + partial;
	}

	private void play(int anim, int length) {
		if (anim() != anim) {
			entityData.set(ANIM, anim);
			ticks = 0;
		}

		left = length;
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.sab.atelie." + MODELS[kind()]);
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (!(level() instanceof ServerLevel level) || !isAlive()) {
			return;
		}

		ticks++;

		if (home == null) {
			home = position();
			homeYaw = getYRot();
		}

		if (isPassenger() || tickCount % 40 == 0 && position().distanceTo(home) > 0.3) {
			stopRiding();
			teleportTo(home.x, home.y, home.z);
		}

		Player near = level.getNearestPlayer(this, 7);
		float wanted = homeYaw;

		// só o Carretel tem pés para se virar; os outros dois ficam no lugar
		if (kind() == SPOOL && near != null && !near.isSpectator()) {
			float to = (float) (Mth.atan2(near.getZ() - getZ(), near.getX() - getX()) * Mth.RAD_TO_DEG) - 90;
			wanted = homeYaw + Math.clamp(Mth.wrapDegrees(to - homeYaw), -70F, 70F);
		}

		turn(getYRot() + Math.clamp(Mth.wrapDegrees(wanted - getYRot()), -9F, 9F));

		if (tickCount % 20 == 0) {
			greeted.removeIf(id -> level.getPlayerByUUID(id) == null || level.getPlayerByUUID(id).distanceTo(this) > 14);
		}

		if (left > 0 && --left > 0) {
			if (kind() == SPOOL && anim() == WORK && ticks % 8 == 3) {
				playSound(SoundEvents.SHEEP_SHEAR, 0.4F, 1.3F);
			}

			return;
		}

		if (near != null && !near.isSpectator() && greeted.add(near.getUUID())) {
			play(WAVE, 32);
			voice(1);
		} else {
			play(IDLE, 0);
		}
	}

	/** O som de cada um: linha puxada, tesoura ou madeira rangendo. */
	private void voice(float pitch) {
		switch (kind()) {
			case GRANNY -> playSound(SoundEvents.VILLAGER_AMBIENT, 0.8F, 1.45F * pitch);
			case SPOOL -> playSound(SoundEvents.SHEEP_SHEAR, 0.9F, 1.4F * pitch);
			default -> playSound(SoundEvents.WOODEN_DOOR_OPEN, 0.7F, 0.7F * pitch);
		}
	}

	/** O jogador abriu a tela de troca. */
	public void work(int length) {
		play(WORK, length);
	}

	/** A troca deu certo: comemora. */
	public void give() {
		play(GIVE, 38);
		playSound(SoundEvents.UI_LOOM_TAKE_RESULT, 1.2F, 1);
		voice(1.1F);
	}

	@Override
	protected InteractionResult mobInteract(Player who, InteractionHand hand) {
		if (!(who instanceof ServerPlayer player) || hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.SUCCESS;
		}

		Integer last = clicked.put(player.getUUID(), tickCount);

		// um clique segurado não vira várias conversas
		if (last != null && tickCount - last < 10) {
			return InteractionResult.SUCCESS;
		}

		if (kind() == GRANNY) {
			player.sendOverlayMessage(Component.translatable("message.sab.granny." + tip++ % TIPS));
			play(WORK, 70);
			voice(1);
		} else {
			work(200);
			Atelier.open(player, this);
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, amount);
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return null;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("kind", kind());

		if (home != null) {
			output.store("home", Vec3.CODEC, home);
			output.putFloat("home_yaw", homeYaw);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		entityData.set(KIND, Math.clamp(input.getIntOr("kind", GRANNY), 0, 2));
		home = input.read("home", Vec3.CODEC).orElse(null);
		homeYaw = input.getFloatOr("home_yaw", 0);
	}
}
