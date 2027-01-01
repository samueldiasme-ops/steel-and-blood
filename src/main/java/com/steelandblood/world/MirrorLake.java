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
import org.joml.Vector3f;
import org.joml.Vector4f;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeLayer;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.block.ModBlocks;
import com.steelandblood.entity.BallerinaEntity;
import com.steelandblood.entity.IceLineEntity;
import com.steelandblood.entity.ModEntities;

/** O Lago Espelhado, palco da Bailarina de Gelo, e a escada que sobe dele quando ela cai. */
public final class MirrorLake extends SavedData {
	private static final int REACH = 27;
	private static final int WON = 1;
	private static final int CALM = 2;
	private static final Codec<MirrorLake> CODEC = Codec.INT.xmap(MirrorLake::new, data -> data.bits);
	private static final SavedDataType<MirrorLake> TYPE =
			new SavedDataType<>(SteelAndBlood.id("lago_espelhado"), () -> new MirrorLake(0), CODEC, null);

	private static volatile boolean calm;
	/** Quanto o palco está apagado na tela deste jogador: 0 normal, 1 só o holofote. */
	private static volatile float dark;
	private static List<List<BlockPos>> stair;

	private int bits;

	private MirrorLake(int bits) {
		this.bits = bits;
	}

	public static void initialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ServerLevel level = server.getLevel(PaintedKingdom.LEVEL);
			calm = level != null && (level.getDataStorage().computeIfAbsent(TYPE).bits & CALM) != 0;
		});
	}

	/** A Bailarina já foi vencida e ainda não foi chamada de volta? */
	public static boolean isCalm() {
		return calm;
	}

	static void set(ServerLevel level, boolean beaten) {
		MirrorLake data = level.getDataStorage().computeIfAbsent(TYPE);
		data.bits = beaten ? data.bits | CALM : data.bits & ~CALM;
		data.setDirty();
		calm = beaten;
	}

	/** Ela caiu. É a primeira vez neste mundo? */
	public static boolean win(ServerLevel level) {
		MirrorLake data = level.getDataStorage().computeIfAbsent(TYPE);
		boolean first = (data.bits & WON) == 0;
		data.bits |= WON;
		data.setDirty();

		if (level.dimension() == PaintedKingdom.LEVEL) {
			set(level, true);
		}

		return first;
	}

	/** O chefe está no palco de verdade (e não solto num campo, por comando)? */
	public static boolean isArena(ServerLevel level, BlockPos anchor) {
		return BossAreas.contains(level, anchor);
	}

	/** Protege a área e põe a Bailarina debaixo do gelo. */
	public static void place(ServerLevel level, BlockPos anchor) {
		BossAreas.add(level, new BoundingBox(anchor.getX() - REACH, anchor.getY() - 13, anchor.getZ() - REACH,
				anchor.getX() + REACH, anchor.getY() + 19, anchor.getZ() + REACH));
		AABB area = new AABB(anchor).inflate(40);
		level.getEntitiesOfClass(BallerinaEntity.class, area).forEach(Entity::discard);
		level.getEntitiesOfClass(IceLineEntity.class, area).forEach(Entity::discard);
		BallerinaEntity boss = ModEntities.BALLERINA.create(level, EntitySpawnReason.COMMAND);
		Vec3 home = Vec3.atBottomCenterOf(anchor);
		boss.setAnchor(anchor);
		boss.snapTo(home.x, home.y, home.z, 0, 0);
		boss.place(home);
		boss.play(com.steelandblood.entity.BallerinaAnim.SLEEP);
		level.addFreshEntity(boss);
	}

	/** Os degraus, de baixo para cima. */
	public static List<List<BlockPos>> stair() {
		if (stair == null) {
			TreeMap<Integer, List<BlockPos>> rows = new TreeMap<>();

			try (BufferedReader in = new BufferedReader(new InputStreamReader(
					MirrorLake.class.getResourceAsStream("/sab_mapa/escada_de_gelo.txt"), StandardCharsets.UTF_8))) {
				for (String line = in.readLine(); line != null; line = in.readLine()) {
					String[] p = line.split(" ");
					BlockPos pos = new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
					rows.computeIfAbsent(pos.getY(), y -> new ArrayList<>()).add(pos);
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}

			stair = List.copyOf(rows.values());
		}

		return stair;
	}

	/** Sobe um degrau por tick; com um número enorme, garante que todos estejam lá. */
	public static void raiseStair(ServerLevel level, BlockPos anchor, int step) {
		if (level.dimension() != PaintedKingdom.LEVEL || !anchor.equals(PaintedMap.get().point("bailarina"))) {
			return;
		}

		List<List<BlockPos>> rows = stair();

		if (step == Integer.MAX_VALUE) {
			rows.forEach(row -> row.forEach(pos -> step(level, pos)));
			return;
		}

		if (step >= rows.size()) {
			return;
		}

		List<BlockPos> row = rows.get(step);
		row.forEach(pos -> step(level, pos));
		Vec3 at = Vec3.atCenterOf(row.get(row.size() / 2));
		level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 0.6, at.z, 18, 1, 0.3, 1, 0.05);

		if (step % 2 == 0) {
			level.playSound(null, at.x, at.y, at.z, ModEntities.BALLERINA_STAIR, SoundSource.BLOCKS, 3.0F, 0.7F + step * 0.018F);
		}
	}

	private static void step(ServerLevel level, BlockPos pos) {
		if (!level.getBlockState(pos).is(ModBlocks.ICE_STEP)) {
			level.setBlock(pos, ModBlocks.ICE_STEP.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	// ---------- o escuro da terceira fase

	public static void setDark(float value) {
		dark = value;
	}

	private interface Blend<T> {
		T apply(T value, float share);
	}

	private static <T> void layer(EnvironmentAttributeSystem.Builder builder, Level level, EnvironmentAttribute<T> attribute, Blend<T> blend) {
		EnvironmentAttributeLayer.Positional<T> layer = (value, position, biomes) -> {
			float share = level.isClientSide() ? dark : 0;
			return share <= 0 ? value : blend.apply(value, share);
		};
		builder.addPositionalLayer(attribute, layer);
	}

	public static void addTo(EnvironmentAttributeSystem.Builder builder, Level level) {
		if (!level.isClientSide()) {
			return;
		}

		Vector3f night = new Vector3f(0.008F, 0.014F, 0.035F), blue = new Vector3f(0.45F, 0.6F, 1);
		layer(builder, level, EnvironmentAttributes.SKY_LIGHT_FACTOR, (value, share) -> Mth.lerp(share, value, 0.05F));
		layer(builder, level, EnvironmentAttributes.STAR_BRIGHTNESS, (value, share) -> Mth.lerp(share, value, 0.35F));
		layer(builder, level, EnvironmentAttributes.SKY_COLOR, (value, share) -> value.lerp(night, share, new Vector3f()));
		layer(builder, level, EnvironmentAttributes.FOG_COLOR, (value, share) -> value.lerp(night, share, new Vector3f()));
		layer(builder, level, EnvironmentAttributes.SKY_LIGHT_COLOR, (value, share) -> value.lerp(blue, share, new Vector3f()));
		Vector4f none = new Vector4f(0, 0, 0, 0), clouds = new Vector4f(0.02F, 0.03F, 0.06F, 0.4F);
		layer(builder, level, EnvironmentAttributes.SUNRISE_SUNSET_COLOR, (value, share) -> value.lerp(none, share, new Vector4f()));
		layer(builder, level, EnvironmentAttributes.CLOUD_COLOR, (value, share) -> value.lerp(clouds, share, new Vector4f()));
		layer(builder, level, EnvironmentAttributes.SUN_ANGLE, (value, share) -> value + Mth.wrapDegrees(180 - value) * share);
		layer(builder, level, EnvironmentAttributes.MOON_ANGLE, (value, share) -> value + Mth.wrapDegrees(180 - value) * share);
	}
}
