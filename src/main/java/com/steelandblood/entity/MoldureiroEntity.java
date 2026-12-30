package com.steelandblood.entity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.block.ModBlocks;
import com.steelandblood.world.MeiCalls;

/**
 * O Moldureiro, na casa dele, em cada vila: conta do desenho, pede 10 barras de ouro e 5 de ferro para a moldura
 * e entrega o quadro que leva ao reino. Quem já pagou e perdeu o quadro ganha outro.
 */
public class MoldureiroEntity extends Mob {
	public static final int GOLD = 10;
	public static final int IRON = 5;

	public static final int PAINT = 0;
	public static final int WAVE = 1;
	public static final int TALK = 2;
	public static final int NO = 3;
	public static final int GIVE = 4;
	public static final List<String> FILES = List.of("paint", "wave", "talk", "no", "give");

	/** Marcas no jogador: já ouviu a história e já pagou pela moldura. */
	private static final String MET = "sab_moldureiro";
	private static final String PAID = "sab_moldura_paga";
	private static final int TALK_MEETING = 880;
	private static final int TALK_DELIVERY = 720;
	/** Quando ele começa a martelar e quando entrega, contando do pagamento. */
	private static final int HAMMER_AT = 95;
	private static final int HAND_OVER = 72;
	private static final int TIPS = 5;

	private static final EntityDataAccessor<Integer> ANIM =
			SynchedEntityData.defineId(MoldureiroEntity.class, EntityDataSerializers.INT);

	private int ticks;
	private int talking;
	private int tip;
	private Vec3 home;
	private float homeYaw;
	/** Para quem ele está fazendo a moldura, e há quanto tempo. */
	private UUID serving;
	private int serveTicks;
	private final Map<UUID, Integer> clicked = new HashMap<>();
	private int clientAnimStart;

	public MoldureiroEntity(EntityType<? extends MoldureiroEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.KNOCKBACK_RESISTANCE, 1)
				.add(Attributes.MOVEMENT_SPEED, 0);
	}

	/** O lugar dele: se algo o empurrar, ele volta. */
	public void setHome(Vec3 at, float yaw) {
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
		builder.define(ANIM, PAINT);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (ANIM.equals(key) && level().isClientSide()) {
			clientAnimStart = tickCount;
		}
	}

	public int anim() {
		return entityData.get(ANIM);
	}

	public float animTime(float partial) {
		return (level().isClientSide() ? tickCount - clientAnimStart : ticks) + partial;
	}

	private void play(int anim) {
		if (anim() != anim) {
			entityData.set(ANIM, anim);
			ticks = 0;
		}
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

		Player near = level.getNearestPlayer(this, 9);

		if (near != null && near.isSpectator()) {
			near = null;
		}

		if (serving != null && level.getPlayerByUUID(serving) instanceof Player customer) {
			near = customer;
		}

		float wanted = near == null ? homeYaw
				: (float) (Mth.atan2(near.getZ() - getZ(), near.getX() - getX()) * Mth.RAD_TO_DEG) - 90;
		turn(getYRot() + Math.clamp(Mth.wrapDegrees(wanted - getYRot()), -9F, 9F));

		if (serving != null) {
			serve(level);
			return;
		}

		if (talking > 0) {
			talking--;

			if (near == null) {
				talking = 0;
			}

			play(TALK);
		} else if (anim() == NO && ticks < 40) {
			return;
		} else if (near instanceof ServerPlayer player && !player.entityTags().contains(MET)) {
			if (anim() != WAVE) {
				playSound(SoundEvents.VILLAGER_YES, 1, 0.75F);
			}

			play(WAVE);
		} else {
			play(PAINT);

			if (ticks % 80 == 20) {
				playSound(SoundEvents.BRUSH_GENERIC, 0.5F, 0.8F);
			}
		}
	}

	/** Bate os pregos, mostra o quadro pronto e entrega. */
	private void serve(ServerLevel level) {
		int at = ++serveTicks;

		if (at < 0) {
			play(TALK);
			return;
		}

		play(GIVE);

		if (at < 40 && at % 9 == 5) {
			playSound(SoundEvents.VILLAGER_WORK_TOOLSMITH, 0.7F, 1.4F);
			Vec3 front = Vec3.directionFromRotation(0, getYRot()).scale(0.7);
			level.sendParticles(ParticleTypes.CRIT, getX() + front.x, getY() + 1.1, getZ() + front.z, 6, 0.15, 0.1, 0.15, 0.2);
		}

		if (at == 44) {
			playSound(SoundEvents.VILLAGER_CELEBRATE, 1, 0.8F);
			playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 0.8F);
		}

		if (at == HAND_OVER) {
			if (level.getPlayerByUUID(serving) instanceof ServerPlayer player && player.distanceTo(this) < 24) {
				ItemStack painting = new ItemStack(ModBlocks.DREAM_PAINTING.asItem());

				if (!player.addItem(painting)) {
					Block.popResource(level, player.blockPosition(), painting);
				}

				level.sendParticles(ParticleTypes.WAX_ON, player.getX(), player.getY() + 1.2, player.getZ(), 40, 0.5, 0.7, 0.5, 2);
				level.playSound(null, player.blockPosition(), SoundEvents.PAINTING_PLACE, getSoundSource(), 1, 1);
				player.sendOverlayMessage(Component.translatable("message.sab.framer.done"));
			}
		}

		if (at >= 90) {
			serving = null;
			play(talking > 0 ? TALK : PAINT);
		}
	}

	private static int count(Player player, Item item) {
		int total = 0;

		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			total += stack.is(item) ? stack.getCount() : 0;
		}

		return total;
	}

	private static void take(Player player, Item item, int amount) {
		for (int slot = 0; slot < player.getInventory().getContainerSize() && amount > 0; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);

			if (stack.is(item)) {
				int part = Math.min(amount, stack.getCount());
				stack.shrink(part);
				amount -= part;
			}
		}

		player.getInventory().setChanged();
	}

	@Override
	protected InteractionResult mobInteract(Player who, InteractionHand hand) {
		if (!(who instanceof ServerPlayer player) || hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.SUCCESS;
		}

		// um clique segurado não vira várias conversas
		Integer last = clicked.put(player.getUUID(), tickCount);

		if (last != null && tickCount - last < 10) {
			return InteractionResult.SUCCESS;
		}

		if (serving != null) {
			if (!serving.equals(player.getUUID())) {
				say(player, Component.translatable("message.sab.framer.wait"));
			}
		} else if (player.addTag(MET)) {
			MeiCalls.call(player, MeiCalls.MEETING);
			talking = TALK_MEETING;
			playSound(SoundEvents.VILLAGER_AMBIENT, 1, 0.75F);
		} else if (player.entityTags().contains(PAID)) {
			again(player);
		} else {
			sell(player);
		}

		return InteractionResult.SUCCESS;
	}

	private void sell(ServerPlayer player) {
		int gold = Math.max(0, GOLD - count(player, Items.GOLD_INGOT));
		int iron = Math.max(0, IRON - count(player, Items.IRON_INGOT));

		if (!player.hasInfiniteMaterials()) {
			if (gold > 0 || iron > 0) {
				say(player, gold == 0 ? Component.translatable("message.sab.framer.iron", iron)
						: iron == 0 ? Component.translatable("message.sab.framer.gold", gold)
						: Component.translatable("message.sab.framer.both", gold, iron));

				if (talking == 0) {
					play(NO);
					playSound(SoundEvents.VILLAGER_NO, 1, 0.75F);
				}

				return;
			}

			take(player, Items.GOLD_INGOT, GOLD);
			take(player, Items.IRON_INGOT, IRON);
		}

		player.addTag(PAID);
		serving = player.getUUID();
		serveTicks = -HAMMER_AT;
		talking = TALK_DELIVERY;
		playSound(SoundEvents.VILLAGER_YES, 1, 0.75F);
		MeiCalls.call(player, MeiCalls.DELIVERY);
	}

	/** Já pagou: agachado, ganha outro quadro; em pé, ouve um conselho. */
	private void again(ServerPlayer player) {
		if (count(player, ModBlocks.DREAM_PAINTING.asItem()) == 0 && player.isShiftKeyDown()) {
			serving = player.getUUID();
			serveTicks = 0;
			say(player, Component.translatable("message.sab.framer.again"));
			playSound(SoundEvents.VILLAGER_NO, 1, 0.75F);
			return;
		}

		boolean lost = count(player, ModBlocks.DREAM_PAINTING.asItem()) == 0 && tip % 2 == 0;
		say(player, Component.translatable(lost ? "message.sab.framer.lost" : "message.sab.framer.tip." + tip / 2 % TIPS));
		tip++;
		talking = Math.max(talking, 70);
		playSound(SoundEvents.VILLAGER_AMBIENT, 1, 0.75F);
	}

	private void say(ServerPlayer player, Component text) {
		player.sendOverlayMessage(text);
	}

	/** Ninguém machuca o Moldureiro; só o comando de apagar funciona. */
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

		if (home != null) {
			output.store("home", Vec3.CODEC, home);
			output.putFloat("home_yaw", homeYaw);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		home = input.read("home", Vec3.CODEC).orElse(null);
		homeYaw = input.getFloatOr("home_yaw", 0);
	}

	/** Centro do bloco, para os testes e para a casa. */
	public BlockPos homePos() {
		return home == null ? blockPosition() : BlockPos.containing(home);
	}
}
