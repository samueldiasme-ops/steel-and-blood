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

	/** Depois que o Ferreiro cai, a caverna fica em silêncio até ser gerada de novo. */
	private static final java.util.Set<ServerLevel> QUIET = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

	public static void silence(ServerLevel level) {
		QUIET.add(level);
	}

	static boolean isQuiet(ServerLevel level) {
		return QUIET.contains(level);
	}

	static void set(ServerLevel level, BlockPos pos) {
		QUIET.remove(level);
		ForgeData data = level.getDataStorage().computeIfAbsent(TYPE);
		data.center = Optional.of(pos);
		data.setDirty();
	}

	static Optional<BlockPos> center(ServerLevel level) {
		ForgeData data = level.getDataStorage().get(TYPE);
		return data == null ? Optional.empty() : data.center;
	}
}
