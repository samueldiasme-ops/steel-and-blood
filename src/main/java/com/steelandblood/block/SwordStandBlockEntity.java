package com.steelandblood.block;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/** Guarda a espada do suporte. Ela aparece na parede como um "item display" do próprio jogo. */
public class SwordStandBlockEntity extends BlockEntity {
	private static final String TAG = "sab_stand";

	private ItemStack sword = ItemStack.EMPTY;

	public SwordStandBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.SWORD_STAND_ENTITY, pos, state);
	}

	public ItemStack getSword() {
		return sword;
	}

	public void setSword(ItemStack stack) {
		sword = stack;
		setChanged();

		if (level instanceof ServerLevel server) {
			removeDisplay(server);

			if (!stack.isEmpty()) {
				spawnDisplay(server);
			}
		}
	}

	private void removeDisplay(ServerLevel server) {
		for (Display.ItemDisplay display : server.getEntitiesOfClass(Display.ItemDisplay.class,
				new AABB(worldPosition), entity -> entity.entityTags().contains(TAG))) {
			display.discard();
		}
	}

	private static ListTag floats(float... values) {
		ListTag list = new ListTag();

		for (float value : values) {
			list.add(FloatTag.valueOf(value));
		}

		return list;
	}

	private void spawnDisplay(ServerLevel server) {
		CompoundTag tag = new CompoundTag();
		tag.put("item", ItemStack.CODEC
				.encodeStart(server.registryAccess().createSerializationContext(NbtOps.INSTANCE), sword)
				.getOrThrow());
		tag.putString("item_display", "fixed");

		// O desenho da espada é na diagonal: gira 135 graus para a ponta apontar para o chão
		CompoundTag transformation = new CompoundTag();
		transformation.put("translation", floats(0.0F, -0.03F, -0.31F));
		transformation.put("left_rotation", floats(0.0F, 0.0F, -0.92388F, 0.38268F));
		transformation.put("scale", floats(0.9F, 0.9F, 0.9F));
		transformation.put("right_rotation", floats(0.0F, 0.0F, 0.0F, 1.0F));
		tag.put("transformation", transformation);

		ListTag tags = new ListTag();
		tags.add(StringTag.valueOf(TAG));
		tag.put("Tags", tags);

		Direction facing = getBlockState().getValue(SwordStandBlock.FACING);
		EntityType.create(EntityTypes.ITEM_DISPLAY,
				TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), tag), server,
				EntitySpawnReason.TRIGGERED).ifPresent(entity -> {
					entity.snapTo(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
							facing.toYRot(), 0.0F);
					server.addFreshEntity(entity);
				});
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (level instanceof ServerLevel server) {
			removeDisplay(server);
			Containers.dropItemStack(server, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, sword);
			sword = ItemStack.EMPTY;
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);

		if (!sword.isEmpty()) {
			output.store("sword", ItemStack.CODEC, sword);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		sword = input.read("sword", ItemStack.CODEC).orElse(ItemStack.EMPTY);
	}
}
