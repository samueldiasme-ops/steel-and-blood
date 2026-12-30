package com.steelandblood.world;

import com.mojang.serialization.Codec;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.steelandblood.SteelAndBlood;

/** No Lago Fundo é sempre tempestade, até o Polvo do Ralo morrer: aí o tempo limpa e não chove mais lá. */
public final class Storm extends SavedData {
	private static final int UNKNOWN = 0;
	private static final int RAGING = 1;
	private static final int CALM = 2;
	private static final Codec<Storm> CODEC = Codec.INT.xmap(Storm::new, data -> data.state);
	private static final SavedDataType<Storm> TYPE =
			new SavedDataType<>(SteelAndBlood.id("tempestade"), () -> new Storm(UNKNOWN), CODEC, null);
	private static final int REACH = 24;
	private static final int STEPS = 2;

	private static boolean calm;

	/** Avisa o jogo do jogador se a tempestade acabou, e se ela deve ir embora agora na frente dele. */
	public record Weather(boolean calm, boolean changing) implements CustomPacketPayload {
		public static final Type<Weather> TYPE = new Type<>(SteelAndBlood.id("tempestade"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Weather> CODEC =
				StreamCodec.composite(ByteBufCodecs.BOOL, Weather::calm, ByteBufCodecs.BOOL, Weather::changing, Weather::new);

		@Override
		public Type<Weather> type() {
			return TYPE;
		}
	}

	private int state;

	private Storm(int state) {
		this.state = state;
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Weather.TYPE, Weather.CODEC);
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ServerLevel level = server.getLevel(PaintedKingdom.LEVEL);
			calm = level != null && level.getDataStorage().computeIfAbsent(TYPE).state == CALM;
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> tell(handler.getPlayer(), false));
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("tempestade").executes(context -> {
							set(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL), RAGING, true);
							return 1;
						}))
						.then(Commands.literal("calmaria").executes(context -> {
							set(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL), CALM, true);
							return 1;
						}))));
	}

	/** O tempo já limpou neste mundo? */
	public static boolean isCalm() {
		return calm;
	}

	/** 0 longe do lago, 1 dentro dele; no meio do caminho, a chuva vai chegando. */
	public static float share(Vec3 position) {
		PaintedMap map = PaintedMap.get();
		int inside = 0;
		int total = 0;

		for (int i = -STEPS; i <= STEPS; i++) {
			for (int j = -STEPS; j <= STEPS; j++) {
				inside += map.isLake(Mth.floor(position.x + i * REACH / (double) STEPS),
						Mth.floor(position.z + j * REACH / (double) STEPS)) ? 1 : 0;
				total++;
			}
		}

		return Math.clamp((inside / (float) total - 0.15F) / 0.45F, 0F, 1F);
	}

	/** Este lugar é do lago? A chuva dele não molha os vizinhos. */
	public static boolean isOver(int x, int z) {
		return PaintedMap.get().isLake(x, z);
	}

	/** O Polvo morreu: o tempo limpa. */
	public static void clear(ServerLevel level) {
		if (level.dimension() == PaintedKingdom.LEVEL && !calm) {
			set(level, CALM, true);
		}
	}

	/** O Polvo foi chamado de volta: a tempestade volta até ele morrer outra vez. */
	static void gather(ServerLevel level) {
		if (calm) {
			set(level, RAGING, true);
		}
	}

	private static void tell(ServerPlayer player, boolean changing) {
		if (ServerPlayNetworking.canSend(player, Weather.TYPE)) {
			ServerPlayNetworking.send(player, new Weather(calm, changing));
		}
	}

	private static void set(ServerLevel level, int state, boolean announce) {
		if (level == null) {
			return;
		}

		Storm data = level.getDataStorage().computeIfAbsent(TYPE);
		data.state = state;
		data.setDirty();
		boolean before = calm;
		calm = state == CALM;

		for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
			tell(player, player.level() == level);

			if (announce && before != calm && player.level() == level && share(player.position()) > 0) {
				player.connection.send(new ClientboundSetTitlesAnimationPacket(20, 80, 30));
				player.connection.send(new ClientboundSetSubtitleTextPacket(
						Component.translatable(calm ? "biome.sab.lago.calmo" : "biome.sab.lago.tempestade")
								.withStyle(calm ? ChatFormatting.YELLOW : ChatFormatting.GRAY)));
				player.connection.send(new ClientboundSetTitleTextPacket(
						Component.translatable("biome.sab.lago").withStyle(calm ? ChatFormatting.AQUA : ChatFormatting.DARK_AQUA)));
			}
		}
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % 20 != 5) {
			return;
		}

		Storm data = level.getDataStorage().computeIfAbsent(TYPE);

		if (data.state == UNKNOWN) {
			BlockPos drain = PaintedMap.get().point("polvo");

			if (level.isLoaded(drain) && !level.players().isEmpty()) {
				// mundo de antes da tempestade existir: a tampa no ralo diz que o Polvo já morreu
				set(level, level.getBlockState(drain.above()).is(Blocks.POLISHED_BLACKSTONE_WALL) ? CALM : RAGING, false);
			}
		}

		if (calm) {
			return;
		}

		for (ServerPlayer player : level.players()) {
			// um raio ao longe de tempos em tempos, só para clarear e trovejar
			if (level.getRandom().nextInt(16) == 0 && share(player.position()) > 0.5F) {
				flash(level, player);
			}
		}
	}

	private static void flash(ServerLevel level, ServerPlayer player) {
		for (int attempt = 0; attempt < 12; attempt++) {
			double angle = level.getRandom().nextDouble() * Math.PI * 2;
			double distance = 45 + level.getRandom().nextDouble() * 40;
			int x = Mth.floor(player.getX() + Math.cos(angle) * distance);
			int z = Mth.floor(player.getZ() + Math.sin(angle) * distance);

			if (!level.hasChunk(x >> 4, z >> 4) || !PaintedMap.get().isLake(x, z)) {
				continue;
			}

			BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);

			if (BossAreas.contains(level, at)) {
				continue;
			}

			LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
			bolt.snapTo(Vec3.atBottomCenterOf(at));
			bolt.setVisualOnly(true);
			level.addFreshEntity(bolt);
			return;
		}
	}
}
