package com.steelandblood.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.block.ModBlocks;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.SoldierEntity;

/** O pátio do Soldado que Esperou, o portão que a Chave de Corda abre e quem já venceu. */
public final class SoldierYard extends SavedData {
	private static final int REACH = 28;
	private static final int WON = 1;
	private static final int CALM = 2;
	private static final int OPEN = 4;
	private static final int ROW_TICKS = 6;
	private static final Codec<SoldierYard> CODEC = Codec.INT.xmap(SoldierYard::new, data -> data.bits);
	private static final SavedDataType<SoldierYard> TYPE =
			new SavedDataType<>(SteelAndBlood.id("patio_do_soldado"), () -> new SoldierYard(0), CODEC, null);

	private static volatile boolean calm;
	private static List<List<BlockPos>> gate;

	private int bits;

	private SoldierYard(int bits) {
		this.bits = bits;
	}

	public static void initialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ServerLevel level = server.getLevel(PaintedKingdom.LEVEL);
			calm = level != null && (level.getDataStorage().computeIfAbsent(TYPE).bits & CALM) != 0;
		});
	}

	/** O Soldado já descansou e ainda não foi chamado de volta? */
	public static boolean isCalm() {
		return calm;
	}

	static void set(ServerLevel level, boolean beaten) {
		SoldierYard data = level.getDataStorage().computeIfAbsent(TYPE);
		data.bits = beaten ? data.bits | CALM : data.bits & ~CALM;
		data.setDirty();
		calm = beaten;
	}

	/** Ele descansou. É a primeira vez neste mundo? */
	public static boolean win(ServerLevel level) {
		SoldierYard data = level.getDataStorage().computeIfAbsent(TYPE);
		boolean first = (data.bits & WON) == 0;
		data.bits |= WON;
		data.setDirty();

		if (level.dimension() == PaintedKingdom.LEVEL) {
			set(level, true);
		}

		return first;
	}

	public static boolean isOpen(ServerLevel level) {
		return (level.getDataStorage().computeIfAbsent(TYPE).bits & OPEN) != 0;
	}

	/** Protege a área e põe o Soldado ajoelhado no meio do pátio. */
	public static void place(ServerLevel level, BlockPos anchor) {
		BossAreas.add(level, new BoundingBox(anchor.getX() - REACH, anchor.getY() - 4, anchor.getZ() - REACH,
				anchor.getX() + REACH, anchor.getY() + 25, anchor.getZ() + REACH));
		level.getEntitiesOfClass(SoldierEntity.class, new AABB(anchor).inflate(40)).forEach(Entity::discard);
		SoldierEntity boss = ModEntities.SOLDIER.create(level, EntitySpawnReason.COMMAND);
		Vec3 home = Vec3.atBottomCenterOf(anchor);
		boss.setAnchor(anchor);
		boss.snapTo(home.x, home.y, home.z, 0, 0);
		boss.place(home, 0);
		boss.play(com.steelandblood.entity.SoldierAnim.SLEEP);
		level.addFreshEntity(boss);
	}

	/** As fileiras do portão, de baixo para cima. */
	public static List<List<BlockPos>> gate() {
		if (gate == null) {
			TreeMap<Integer, List<BlockPos>> rows = new TreeMap<>();

			try (BufferedReader in = new BufferedReader(new InputStreamReader(
					SoldierYard.class.getResourceAsStream("/sab_mapa/portao_do_soldado.txt"), StandardCharsets.UTF_8))) {
				for (String line = in.readLine(); line != null; line = in.readLine()) {
					String[] p = line.split(" ");
					BlockPos pos = new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
					rows.computeIfAbsent(pos.getY(), y -> new ArrayList<>()).add(pos);
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}

			gate = List.copyOf(rows.values());
		}

		return gate;
	}

	/** A chave girou: o portão sobe, fileira por fileira. */
	public static void open(ServerLevel level) {
		SoldierYard data = level.getDataStorage().computeIfAbsent(TYPE);

		if (level.dimension() != PaintedKingdom.LEVEL || (data.bits & OPEN) != 0) {
			return;
		}

		data.bits |= OPEN;
		data.setDirty();
		Vec3 at = Vec3.atCenterOf(gate().get(0).get(gate().get(0).size() / 2));
		level.playSound(null, at.x, at.y, at.z, ModEntities.SOLDIER_GATE, SoundSource.BLOCKS, 3, 1);

		for (ServerPlayer player : level.players()) {
			if (player.position().distanceTo(at) < 24) {
				player.sendOverlayMessage(Component.translatable("message.sab.soldier_opens"));
			}
		}
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % ROW_TICKS != 0 || !isOpen(level)) {
			return;
		}

		for (List<BlockPos> row : gate()) {
			if (!level.isPositionEntityTicking(row.get(0))) {
				return;
			}

			List<BlockPos> shut = row.stream().filter(pos -> isGate(level.getBlockState(pos))).toList();

			if (shut.isEmpty()) {
				continue;
			}

			for (BlockPos pos : shut) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.TOY_GATE.defaultBlockState()), pos.getX() + 0.5, pos.getY() + 0.5,
						pos.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.05);
			}

			return;
		}
	}

	private static boolean isGate(BlockState state) {
		return state.is(ModBlocks.TOY_GATE) || state.is(ModBlocks.TOY_LOCK);
	}
}
