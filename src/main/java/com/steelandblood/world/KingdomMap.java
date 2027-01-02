package com.steelandblood.world;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;

/** O Mapa do Reino do Quadro: os lugares, quem já foi vencido e onde estão os jogadores. */
public final class KingdomMap {
	public static final int PRICE = 5;
	/** Blocos de cada lado do quadro. */
	public static final int SIDE = 800;

	/** Um lugar do reino; boss é o bit de quem mora nele, ou -1. */
	public record Place(String name, double x, double z, int boss) {
	}

	public static final List<Place> PLACES = List.of(new Place("vila", 390, 670, -1), new Place("caverna", 580, 524, 0),
			new Place("mobile", 176, 178, -1), new Place("berco", 112, 174, 1), new Place("banheira", 655, 246, -1),
			new Place("farol", 666, 106, -1), new Place("ralo", 706, 184, 2), new Place("atelie", 268, 625, -1),
			new Place("templo", 122, 747, -1), new Place("castelo", 70, 736, 3), new Place("soldado", 400, 94, 5), new Place("bailarina", 458, 146, 4),
			new Place("sino", 470, 96, -1), new Place("arvore", 199, 437, -1), new Place("labirinto", 303, 693, -1));

	/** As regiões, com o nome do bioma. */
	public static final List<Place> REGIONS = List.of(new Place("noite", 138, 58, -1), new Place("picos", 372, 46, -1), new Place("lago", 690, 52, -1),
			new Place("sonho", 396, 282, -1), new Place("outono", 190, 372, -1), new Place("areias", 130, 600, -1), new Place("forjas", 650, 640, -1));

	public record State(boolean open, int beaten, boolean morning, List<CaveMap.Other> others) implements CustomPacketPayload {
		public static final Type<State> TYPE = new Type<>(SteelAndBlood.id("mapa_do_reino"));
		public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, State::open,
				ByteBufCodecs.VAR_INT, State::beaten, ByteBufCodecs.BOOL, State::morning,
				CaveMap.Other.CODEC.apply(ByteBufCodecs.list(64)), State::others, State::new);

		@Override
		public Type<State> type() {
			return TYPE;
		}
	}

	private KingdomMap() {
	}

	public static boolean isHolding(Player player) {
		return player.getMainHandItem().is(ModItems.KINGDOM_MAP) || player.getOffhandItem().is(ModItems.KINGDOM_MAP);
	}

	public static void send(ServerPlayer player, boolean open) {
		ServerLevel kingdom = player.level().getServer().getLevel(PaintedKingdom.LEVEL);

		if (kingdom == null || !ServerPlayNetworking.canSend(player, State.TYPE)) {
			return;
		}

		List<CaveMap.Other> others = new ArrayList<>();

		for (ServerPlayer other : kingdom.players()) {
			if (other != player && !other.isSpectator() && others.size() < 64) {
				others.add(new CaveMap.Other(other.getGameProfile().name(), other.position(), other.getYRot()));
			}
		}

		boolean morning = Morning.isPeaceful(kingdom);
		int beaten = (ForgeData.isQuiet(kingdom) ? 1 : 0) | (morning ? 2 : 0) | (Storm.isCalm() ? 4 : 0) | (DesertSun.isCalm() ? 8 : 0) | (MirrorLake.isCalm() ? 16 : 0)
				| (SoldierYard.isCalm() ? 32 : 0);
		ServerPlayNetworking.send(player, new State(open, beaten, morning, others));
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % 10 == 1) {
			for (ServerPlayer player : level.players()) {
				if (isHolding(player)) {
					send(player, false);
				}
			}
		}
	}

	/** A Padeira é a aliada com a profissão de fazendeira; em mundos antigos ela não tem a marca com o nome. */
	public static boolean isBaker(Villager villager) {
		return villager.entityTags().contains("sab_aliado")
				&& villager.getVillagerData().profession().is(net.minecraft.world.entity.npc.villager.VillagerProfession.FARMER);
	}

	public static void stock(Villager baker) {
		CaveMap.stock(baker, ModItems.KINGDOM_MAP, PRICE);
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(State.TYPE, State.CODEC);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager villager && isBaker(villager)) {
				stock(villager);
			}
		});
	}
}
