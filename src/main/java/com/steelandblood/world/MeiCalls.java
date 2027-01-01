package com.steelandblood.world;

import net.minecraft.commands.Commands;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.ModEntities;

/** Chamadas do Metre Mei: ao entrar na caverna, perto do James (uma vez por jogador) e depois da vitória. */
public final class MeiCalls {
	public static final String ENTRANCE = "entrada";
	public static final String VICTORY = "final";
	/** Antes do James, o Faroleiro Afogado. */
	public static final String JAMES = "james";
	/** Na casa do Moldureiro: o pedido da moldura e a entrega do quadro. */
	public static final String MEETING = "encontro";
	public static final String DELIVERY = "entrega";
	/** Depois do Castelo Esquecido: quem é a criança do sonho. */
	public static final String CONFESSION = "explica";
	/** Perto das Areias Vazias sem chapéu: onde arrumar um. */
	public static final String SUN = "sol";
	/** Marca no jogador que já ouviu a chamada da entrada. */
	private static final String HEARD = "sab_mei_entrada";
	private static final String HEARD_JAMES = "sab_mei_james";
	/** A conversa começa quando o patinho deixa o jogador na praia da ilha, antes de o James acordar. */
	private static final double NEAR_JAMES = 28;

	/** Avisa o jogo do jogador qual chamada tocar. */
	public record Call(String name) implements CustomPacketPayload {
		public static final Type<Call> TYPE = new Type<>(SteelAndBlood.id("mei"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Call> CODEC =
				StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Call::name, Call::new);

		@Override
		public Type<Call> type() {
			return TYPE;
		}
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Call.TYPE, Call.CODEC);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(commands())));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) {
				return;
			}

			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				ServerLevel level = player.level();

				if (!player.isSpectator() && player.isAlive() && CaveData.isInCave(level, player.blockPosition())
						&& !level.canSeeSky(player.blockPosition()) && !ForgeData.isQuiet(level) && player.addTag(HEARD)) {
					call(player, ENTRANCE);
				}

				if (!player.isSpectator() && player.isAlive() && nearJames(level, player) && player.addTag(HEARD_JAMES)) {
					call(player, JAMES);
				}
			}
		});
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> commands() {
		var mei = Commands.literal("mei");

		for (String name : new String[] { ENTRANCE, VICTORY, JAMES, MEETING, DELIVERY, CONFESSION, SUN }) {
			mei.then(Commands.literal(name).executes(context -> {
				call(context.getSource().getPlayerOrException(), name);
				return 1;
			}));
		}

		return mei;
	}

	private static boolean nearJames(ServerLevel level, ServerPlayer player) {
		return DuckBath.isFree(level, player) && !level.getEntities(ModEntities.KEEPER, james -> james.isAlive()
				&& james.position().distanceTo(player.position()) < NEAR_JAMES).isEmpty();
	}

	/** Cada jogador ouve cada conversa uma vez só, mesmo que o chefe seja chamado de novo. */
	public static void callOnce(ServerPlayer player, String name) {
		if (player.addTag("sab_mei_" + name)) {
			call(player, name);
		}
	}

	public static void call(ServerPlayer player, String name) {
		if (ServerPlayNetworking.canSend(player, Call.TYPE)) {
			ServerPlayNetworking.send(player, new Call(name));
		}
	}

	/** Caverna nova: a história começa de novo para todos. */
	static void forget(MinecraftServer server) {
		server.getPlayerList().getPlayers().forEach(player -> {
			player.removeTag(HEARD);
			player.removeTag(HEARD_JAMES);
			player.removeTag("sab_mei_" + VICTORY);
		});
	}

	private MeiCalls() {
	}
}
