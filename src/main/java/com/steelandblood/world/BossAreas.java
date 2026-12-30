package com.steelandblood.world;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;

import com.steelandblood.SteelAndBlood;

/**
 * Áreas de boss: nenhum mob aparece dentro delas e, fora do modo criativo, não dá para
 * colocar nem quebrar blocos e itens lá dentro. Toda arena nova deve chamar {@link #add}.
 * Só passam os tipos listados na tag sab:boss_area_allowed (os próprios chefes).
 */
public class BossAreas extends SavedData {
	static final TagKey<EntityType<?>> ALLOWED =
			TagKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("boss_area_allowed"));

	private static final Codec<BossAreas> CODEC =
			BoundingBox.CODEC.listOf().xmap(BossAreas::new, data -> data.areas);

	private static final SavedDataType<BossAreas> TYPE =
			new SavedDataType<>(SteelAndBlood.id("boss_areas"), BossAreas::new, CODEC, null);

	/** Mobs a remover no fim do tick (não se remove uma entidade enquanto ela está carregando). */
	private static final List<Mob> PENDING = new ArrayList<>();

	private final List<BoundingBox> areas;

	public BossAreas() {
		this.areas = new ArrayList<>();
	}

	private BossAreas(List<BoundingBox> areas) {
		this.areas = new ArrayList<>(areas);
	}

	public static void add(ServerLevel level, BoundingBox area) {
		BossAreas data = level.getDataStorage().computeIfAbsent(TYPE);

		if (!data.areas.contains(area)) {
			data.areas.add(area);
			data.setDirty();
		}

		// Tira o que já estava dentro quando a arena foi criada
		for (Mob mob : level.getEntitiesOfClass(Mob.class,
				new net.minecraft.world.phys.AABB(area.minX(), area.minY(), area.minZ(),
						area.maxX() + 1, area.maxY() + 1, area.maxZ() + 1))) {
			if (isBlocked(mob)) {
				mob.discard();
			}
		}
	}

	/** Esquece a área cujo meio, visto de cima, é este ponto. */
	static void removeCentered(ServerLevel level, BlockPos center) {
		BossAreas data = level.getDataStorage().computeIfAbsent(TYPE);

		if (data.areas.removeIf(area -> (area.minX() + area.maxX()) / 2 == center.getX() && (area.minZ() + area.maxZ()) / 2 == center.getZ())) {
			data.setDirty();
		}
	}

	static void discardLater(Mob mob) {
		PENDING.add(mob);
	}

	private static boolean isBlocked(Mob mob) {
		// Aldeões, pets domados e mobs com nome que o jogador levar continuam
		return mob.getType().getCategory() != MobCategory.MISC
				&& !mob.hasCustomName()
				&& !(mob instanceof TamableAnimal pet && pet.isTame())
				&& !mob.getType().builtInRegistryHolder().is(ALLOWED);
	}

	public static boolean contains(ServerLevel level, BlockPos pos) {
		BossAreas data = level.getDataStorage().get(TYPE);
		return data != null && data.areas.stream().anyMatch(area -> area.isInside(pos));
	}

	/** Itens que colocam alguma coisa no mundo. */
	private static boolean isPlacing(Item item) {
		return item instanceof BlockItem || item instanceof BucketItem || item instanceof FlintAndSteelItem
				|| item instanceof FireChargeItem || item instanceof SpawnEggItem || item instanceof HangingEntityItem
				|| item instanceof ArmorStandItem || item instanceof EndCrystalItem || item instanceof BoatItem
				|| item instanceof MinecartItem || item instanceof BoneMealItem;
	}

	/** Recusa o uso e devolve o inventário certo para o jogo do jogador. */
	private static InteractionResult refuse(Player player) {
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.containerMenu.sendAllDataToRemote();
		}

		return InteractionResult.FAIL;
	}

	public static void initialize() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.getBlockState(hit.getBlockPos()).is(com.steelandblood.block.ModBlocks.BOSS_DRAWING)) {
				return InteractionResult.PASS;
			}

			if (level instanceof ServerLevel server && !player.isCreative()
					&& isPlacing(player.getItemInHand(hand).getItem())
					&& (contains(server, hit.getBlockPos())
							|| contains(server, hit.getBlockPos().relative(hit.getDirection())))) {
				return refuse(player);
			}

			return InteractionResult.PASS;
		});

		// Também não se quebra nada dentro da área
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
				!(level instanceof ServerLevel server && !player.isCreative() && contains(server, pos)));

		// Baldes são usados "no ar", mirando um líquido ou bloco
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level instanceof ServerLevel server && !player.isCreative()
					&& player.getItemInHand(hand).getItem() instanceof BucketItem
					&& contains(server, player.blockPosition())) {
				return refuse(player);
			}

			return InteractionResult.PASS;
		});

		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob mob && isBlocked(mob)) {
				BossAreas data = level.getDataStorage().get(TYPE);

				if (data != null && data.areas.stream().anyMatch(area -> area.isInside(mob.blockPosition()))) {
					PENDING.add(mob);
				}
			}
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			PENDING.forEach(Mob::discard);
			PENDING.clear();
		});
	}
}
