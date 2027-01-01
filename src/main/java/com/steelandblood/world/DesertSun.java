package com.steelandblood.world;

import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.serialization.Codec;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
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
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeLayer;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.steelandblood.SteelAndBlood;

/** Nas Areias Vazias é sempre meio-dia e o sol queima quem está sem chapéu, até o Castelo Esquecido cair. */
public final class DesertSun extends SavedData {
	/** O que protege a cabeça do sol. */
	public static final TagKey<Item> HATS = TagKey.create(Registries.ITEM, SteelAndBlood.id("protege_do_sol"));
	public static final float DAMAGE = 1;
	private static final ResourceKey<DamageType> BURN = ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("sol"));
	private static final Codec<DesertSun> CODEC = Codec.BOOL.xmap(DesertSun::new, data -> data.set);
	private static final SavedDataType<DesertSun> TYPE =
			new SavedDataType<>(SteelAndBlood.id("sol"), () -> new DesertSun(false), CODEC, null);
	private static final int REACH = 24;
	private static final int STEPS = 2;

	/** O dia já voltou a andar? Lido também pelas contas de luz do servidor. */
	private static volatile boolean calm;
	/** Quanto o sol parado do meio-dia já foi embora na tela deste jogador. */
	private static volatile float leaving;

	/** Avisa o jogo do jogador se o sol ainda está parado, e se ele deve mudar agora na frente dele. */
	public record Noon(boolean calm, boolean changing) implements CustomPacketPayload {
		public static final Type<Noon> TYPE = new Type<>(SteelAndBlood.id("sol"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Noon> CODEC =
				StreamCodec.composite(ByteBufCodecs.BOOL, Noon::calm, ByteBufCodecs.BOOL, Noon::changing, Noon::new);

		@Override
		public Type<Noon> type() {
			return TYPE;
		}
	}

	private boolean set;

	private DesertSun(boolean set) {
		this.set = set;
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Noon.TYPE, Noon.CODEC);
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ServerLevel level = server.getLevel(PaintedKingdom.LEVEL);
			NEAR.clear();
			calm = level != null && level.getDataStorage().computeIfAbsent(TYPE).set;
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> tell(handler.getPlayer(), false));
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("sol").executes(context -> {
							set(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL), false);
							return 1;
						}))
						.then(Commands.literal("brisa").executes(context -> {
							set(context.getSource().getServer().getLevel(PaintedKingdom.LEVEL), true);
							return 1;
						}))));
	}

	public static boolean isCalm() {
		return calm;
	}

	public static void setLeaving(float value) {
		leaving = value;
	}

	private static void tell(ServerPlayer player, boolean changing) {
		if (ServerPlayNetworking.canSend(player, Noon.TYPE)) {
			ServerPlayNetworking.send(player, new Noon(calm, changing));
		}
	}

	/** O castelo caiu (o dia volta a andar) ou foi chamado de volta (meio-dia outra vez). */
	public static void set(ServerLevel level, boolean goneDown) {
		if (level == null || level.dimension() != PaintedKingdom.LEVEL || calm == goneDown) {
			return;
		}

		DesertSun data = level.getDataStorage().computeIfAbsent(TYPE);
		data.set = goneDown;
		data.setDirty();
		calm = goneDown;

		for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
			tell(player, player.level() == level);

			if (player.level() == level && share(player.position()) > 0) {
				player.connection.send(new ClientboundSetTitlesAnimationPacket(20, 80, 30));
				player.connection.send(new ClientboundSetSubtitleTextPacket(
						Component.translatable(calm ? "biome.sab.areias.brisa" : "biome.sab.areias.sol")
								.withStyle(calm ? ChatFormatting.YELLOW : ChatFormatting.RED)));
				player.connection.send(new ClientboundSetTitleTextPacket(
						Component.translatable("biome.sab.areias").withStyle(ChatFormatting.GOLD)));
			}
		}
	}

	/** 0 fora das Areias Vazias, 1 dentro delas; no meio do caminho, o sol vai subindo. */
	public static float share(Vec3 position) {
		PaintedMap map = PaintedMap.get();
		int inside = 0;
		int total = 0;

		for (int i = -STEPS; i <= STEPS; i++) {
			for (int j = -STEPS; j <= STEPS; j++) {
				inside += map.isDesert(Mth.floor(position.x + i * REACH / (double) STEPS),
						Mth.floor(position.z + j * REACH / (double) STEPS)) ? 1 : 0;
				total++;
			}
		}

		return Math.clamp((inside / (float) total - 0.15F) / 0.45F, 0F, 1F);
	}

	// ---------- queimar

	/** Está de chapéu ou boné no espaço de acessório? */
	public static boolean isCovered(ServerPlayer player) {
		return com.steelandblood.item.Accessory.get(player).is(HATS);
	}

	/** Quem está perto do deserto, e quando foi avisado pela última vez. */
	private static final java.util.Map<java.util.UUID, Long> NEAR = new java.util.HashMap<>();
	private static final long QUIET = 20 * 60;

	/** O Moldureiro avisa quem chega sem nada na cabeça, um pouco antes da areia. */
	private static void warn(ServerLevel level, ServerPlayer player) {
		boolean near = share(player.position()) > 0;
		Long before = NEAR.get(player.getUUID());

		if (!near) {
			// guarda a hora do aviso, mas já conta como saída
			if (before != null && before > 0) {
				NEAR.put(player.getUUID(), -before);
			}

			return;
		}

		if (before != null && (before > 0 || level.getGameTime() + before < QUIET) || player.isSpectator() || !player.isAlive() || isCovered(player)) {
			return;
		}

		NEAR.put(player.getUUID(), Math.max(1, level.getGameTime()));
		MeiCalls.call(player, MeiCalls.SUN);
	}

	/** O sol pega neste jogador agora? Na sombra e de chapéu, não. */
	public static boolean isBurning(ServerPlayer player) {
		BlockPos head = BlockPos.containing(player.getEyePosition());
		return !calm && player.isAlive() && !player.isCreative() && !player.isSpectator()
				&& PaintedMap.get().isDesert(head.getX(), head.getZ()) && player.level().canSeeSky(head)
				&& !isCovered(player);
	}

	/** Aqui é o meio-dia parado das Areias Vazias? */
	public static boolean isNoon(ServerLevel level, BlockPos pos) {
		return !calm && level.dimension() == PaintedKingdom.LEVEL && PaintedMap.get().isDesert(pos.getX(), pos.getZ());
	}

	static void tick(ServerLevel level) {
		if (calm || level.getGameTime() % 20 != 9) {
			return;
		}

		for (ServerPlayer player : level.players()) {
			warn(level, player);

			if (isBurning(player) && !com.steelandblood.entity.CastleEntity.isWatching(player)) {
				// o sol não pode servir de escudo: quem apanhou agora continua apanhando igual
				int before = player.getInvulnerableTime();
				player.hurtServer(level, level.damageSources().source(BURN), DAMAGE);
				player.setInvulnerableTime(before);
			}
		}
	}

	// ---------- céu

	private interface Blend<T> {
		T apply(T value, float share);
	}

	private static <T> void layer(EnvironmentAttributeSystem.Builder builder, Level level, EnvironmentAttribute<T> attribute, Blend<T> blend) {
		EnvironmentAttributeLayer.Positional<T> layer = (value, position, biomes) -> {
			float high = level.isClientSide() ? 1 - leaving : calm ? 0 : 1;
			float share = high <= 0 ? 0 : share(position) * high;
			return share <= 0 ? value : blend.apply(value, share);
		};
		builder.addPositionalLayer(attribute, layer);
	}

	private static void angle(EnvironmentAttributeSystem.Builder builder, Level level, EnvironmentAttribute<Float> attribute, float noon) {
		layer(builder, level, attribute, (value, share) -> value + Mth.wrapDegrees(noon - value) * share);
	}

	public static void addTo(EnvironmentAttributeSystem.Builder builder, Level level) {
		if (level.dimension() != PaintedKingdom.LEVEL) {
			return;
		}

		angle(builder, level, EnvironmentAttributes.SUN_ANGLE, 0);
		angle(builder, level, EnvironmentAttributes.MOON_ANGLE, 180);
		angle(builder, level, EnvironmentAttributes.STAR_ANGLE, 0);
		layer(builder, level, EnvironmentAttributes.STAR_BRIGHTNESS, (value, share) -> Mth.lerp(share, value, 0));
		layer(builder, level, EnvironmentAttributes.SKY_LIGHT_FACTOR, (value, share) -> Mth.lerp(share, value, 1));
		Vector3f sky = new Vector3f(0.55F, 0.8F, 1), fog = new Vector3f(1, 0.93F, 0.76F), white = new Vector3f(1, 1, 1);
		layer(builder, level, EnvironmentAttributes.SKY_COLOR, (value, share) -> value.lerp(sky, share, new Vector3f()));
		layer(builder, level, EnvironmentAttributes.FOG_COLOR, (value, share) -> value.lerp(fog, share, new Vector3f()));
		layer(builder, level, EnvironmentAttributes.SKY_LIGHT_COLOR, (value, share) -> value.lerp(white, share, new Vector3f()));
		Vector4f none = new Vector4f(1, 0.8F, 0.5F, 0), clouds = new Vector4f(1, 1, 1, 0.35F);
		layer(builder, level, EnvironmentAttributes.SUNRISE_SUNSET_COLOR, (value, share) -> value.lerp(none, share, new Vector4f()));
		layer(builder, level, EnvironmentAttributes.CLOUD_COLOR, (value, share) -> value.lerp(clouds, share, new Vector4f()));
		layer(builder, level, EnvironmentAttributes.SKY_LIGHT_LEVEL, (value, share) -> share > 0.5F ? Float.valueOf(15) : value);
		layer(builder, level, EnvironmentAttributes.MONSTERS_BURN, (value, share) -> share > 0.5F ? Boolean.TRUE : value);
	}
}
