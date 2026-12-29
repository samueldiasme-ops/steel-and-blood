package com.steelandblood.world;

import java.util.Optional;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import com.steelandblood.SteelAndBlood;

/** Onde ficou o centro da última arena da forja, para o Ferreiro nascer no lugar certo. */
public class ForgeData extends SavedData {
	private static final Codec<ForgeData> CODEC =
			BlockPos.CODEC.listOf().xmap(list -> new ForgeData(list.stream().findFirst()),
					data -> data.center.stream().toList());

	private static final SavedDataType<ForgeData> TYPE =
			new SavedDataType<>(SteelAndBlood.id("forge"), ForgeData::new, CODEC, null);

	private Optional<BlockPos> center;

	public ForgeData() {
		this.center = Optional.empty();
	}

	private ForgeData(Optional<BlockPos> center) {
		this.center = center;
	}

	static void set(ServerLevel level, BlockPos pos) {
		ForgeData data = level.getDataStorage().computeIfAbsent(TYPE);
		data.center = Optional.of(pos);
		data.setDirty();
	}

	static Optional<BlockPos> center(ServerLevel level) {
		ForgeData data = level.getDataStorage().get(TYPE);
		return data == null ? Optional.empty() : data.center;
	}
}
