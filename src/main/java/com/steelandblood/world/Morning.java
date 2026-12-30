package com.steelandblood.world;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.steelandblood.SteelAndBlood;

/** Quando a Cama Andante morre, a Noite sem Fim amanhece para sempre e vira a Manhã sem Medo. */
public final class Morning extends SavedData {
	private static final Codec<Morning> CODEC = Codec.BOOL.xmap(Morning::new, data -> data.come);
	private static final SavedDataType<Morning> TYPE =
			new SavedDataType<>(SteelAndBlood.id("manha"), () -> new Morning(false), CODEC, null);
	private static final ResourceKey<Biome> NIGHT = ResourceKey.create(Registries.BIOME, SteelAndBlood.id("noite"));
	private static final ResourceKey<Biome> DAY = ResourceKey.create(Registries.BIOME, SteelAndBlood.id("manha"));

	/** Pedaços do mapa que já trocaram de bioma desde que o mundo abriu. */
	private static final LongSet PAINTED = new LongOpenHashSet();
	/** Já amanheceu? Lido também pelas contas de luz do servidor. */
	private static volatile boolean here;

	/** Avisa o jogo do jogador se já é manhã, e se o sol deve nascer agora na frente dele. */
	public record Sun(boolean up, boolean rising) implements CustomPacketPayload {
		public static final Type<Sun> TYPE = new Type<>(SteelAndBlood.id("manha"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Sun> CODEC =
				StreamCodec.composite(ByteBufCodecs.BOOL, Sun::up, ByteBufCodecs.BOOL, Sun::rising, Sun::new);

		@Override
		public Type<Sun> type() {
			return TYPE;
		}
	}

	private boolean come;

	private Morning(boolean come) {
		this.come = come;
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Sun.TYPE, Sun.CODEC);
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			PAINTED.clear();
			ServerLevel level = server.getLevel(PaintedKingdom.LEVEL);
			here = level != null && level.getDataStorage().computeIfAbsent(TYPE).come;
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> tell(handler.getPlayer(), false));
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("manha").executes(context -> {
							set(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL), true);
							return 1;
						}))
						.then(Commands.literal("noite").executes(context -> {
							set(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL), false);
							return 1;
						}))));
	}

	static boolean isHere() {
		return here;
	}

	/** Os bichos da antiga noite estão em paz neste mundo? */
	public static boolean isPeaceful(ServerLevel level) {
		return here && level.dimension() == PaintedKingdom.LEVEL;
	}

	private static void tell(ServerPlayer player, boolean rising) {
		if (ServerPlayNetworking.canSend(player, Sun.TYPE)) {
			ServerPlayNetworking.send(player, new Sun(here, rising));
		}
	}

	/** O medo virou cinza: amanhece. */
	public static void rise(ServerLevel level) {
		if (level.dimension() == PaintedKingdom.LEVEL && !here) {
			set(level, true);
		}
	}

	/** A Cama Andante foi chamada de volta: a noite cai até ela morrer outra vez. */
	static void fall(ServerLevel level) {
		if (here) {
			set(level, false);
		}
	}

	private static void set(ServerLevel level, boolean up) {
		if (level == null) {
			return;
		}

		Morning data = level.getDataStorage().computeIfAbsent(TYPE);
		data.come = up;
		data.setDirty();
		here = up;
		PAINTED.clear();
		paint(level);

		for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
			tell(player, player.level() == level);

			if (player.level() == level && EndlessNight.night(player.position()) > 0) {
				player.connection.send(new ClientboundSetTitlesAnimationPacket(20, 80, 30));
				player.connection.send(new ClientboundSetSubtitleTextPacket(
						Component.translatable(up ? "biome.sab.manha.sub" : "biome.sab.noite.sub")
								.withStyle(up ? ChatFormatting.YELLOW : ChatFormatting.LIGHT_PURPLE)));
				player.connection.send(new ClientboundSetTitleTextPacket(
						Component.translatable(up ? "biome.sab.manha" : "biome.sab.noite")
								.withStyle(up ? ChatFormatting.GOLD : ChatFormatting.DARK_PURPLE)));
			}
		}
	}

	static void tick(ServerLevel level) {
		if (here && level.getGameTime() % 20 == 0) {
			paint(level);
		}
	}

	/** Troca o bioma dos pedaços carregados; o resto troca quando alguém chegar perto. */
	private static void paint(ServerLevel level) {
		Holder<Biome> old = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(here ? NIGHT : DAY);
		Holder<Biome> fresh = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(here ? DAY : NIGHT);
		List<ChunkAccess> changed = new ArrayList<>();

		for (long key : PaintedMap.get().endlessNightChunks()) {
			if (PAINTED.contains(key)) {
				continue;
			}

			ChunkAccess chunk = level.getChunkSource().getChunkNow((int) key, (int) (key >> 32));

			if (chunk == null) {
				continue;
			}

			PAINTED.add(key);
			boolean[] found = { false };
			chunk.fillBiomes((x, y, z) -> {
				Holder<Biome> biome = chunk.getBiome(x, y, z);

				if (!biome.is(old)) {
					return biome;
				}

				found[0] = true;
				return fresh;
			});

			if (found[0]) {
				chunk.markUnsaved();
				changed.add(chunk);
			}
		}

		if (!changed.isEmpty()) {
			level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
		}
	}
}
