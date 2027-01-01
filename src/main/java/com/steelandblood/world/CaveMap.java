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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;

/** O Mapa da Caverna: as salas, onde cada engrenagem está agora e quem anda por lá. */
public final class CaveMap {
	public static final int PRICE = 10;
	/** Canto do desenho, em blocos, e o tamanho dele. */
	public static final int MIN_X = 552;
	public static final int MIN_Z = 500;
	public static final int WIDE = 256;
	public static final int LONG = 304;
	public static final Vec3 ENTRANCE = new Vec3(580.5, 70, 528.5);

	/** Uma sala: o nome, o meio e até onde ela vai. */
	public record Room(String name, double x, double z, double reach) {
	}

	public static final List<Room> ROOMS = List.of(new Room("entrada", 580, 528, 9), new Room("ante", 608, 552, 12),
			new Room("bocas", 640, 576, 15), new Room("poco", 592, 610, 12), new Room("mina", 694, 564, 12), new Room("ponte", 684, 598, 21),
			new Room("ninho", 736, 556, 15), new Room("desab", 638, 636, 8), new Room("catedral", 694, 652, 27), new Room("lago", 612, 670, 19),
			new Room("esquecida", 706, 710, 13), new Room("correntes", 736, 656, 12), new Room("brasas", 780, 610, 15),
			new Room("portao", 768, 684, 14), new Room("arena", 768, 768, 40));

	/** O que muda no mapa: peças encaixadas, quem carrega cada uma, onde elas estão e os outros jogadores. */
	public record State(boolean open, int bits, List<String> carriers, List<Vec3> spots, List<Other> others) implements CustomPacketPayload {
		public static final Type<State> TYPE = new Type<>(SteelAndBlood.id("mapa_da_caverna"));
		public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, State::open,
				ByteBufCodecs.VAR_INT, State::bits,
				ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(Cogs.COUNT)), State::carriers,
				Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(Cogs.COUNT)), State::spots,
				Other.CODEC.apply(ByteBufCodecs.list(64)), State::others, State::new);

		@Override
		public Type<State> type() {
			return TYPE;
		}
	}

	public record Other(String name, Vec3 at, float yaw) {
		static final StreamCodec<RegistryFriendlyByteBuf, Other> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Other::name,
				Vec3.STREAM_CODEC, Other::at, ByteBufCodecs.FLOAT, Other::yaw, Other::new);
	}

	private CaveMap() {
	}

	/** Sala mais perto deste ponto, contando da beirada dela. */
	public static Room nearest(double x, double z) {
		Room best = ROOMS.get(0);

		for (Room room : ROOMS) {
			if (edge(room, x, z) < edge(best, x, z)) {
				best = room;
			}
		}

		return best;
	}

	public static double edge(Room room, double x, double z) {
		return Math.hypot(x - room.x(), z - room.z()) - room.reach();
	}

	public static boolean isHolding(Player player) {
		return player.getMainHandItem().is(ModItems.CAVE_MAP) || player.getOffhandItem().is(ModItems.CAVE_MAP);
	}

	public static void send(ServerPlayer player, boolean open) {
		ServerLevel kingdom = player.level().getServer().getLevel(PaintedKingdom.LEVEL);

		if (kingdom == null || !ServerPlayNetworking.canSend(player, State.TYPE)) {
			return;
		}

		List<String> carriers = new ArrayList<>();
		List<Vec3> spots = new ArrayList<>();
		List<Other> others = new ArrayList<>();

		for (int kind = 0; kind < Cogs.COUNT; kind++) {
			int wanted = kind;
			ServerPlayer carrier = kingdom.players().stream().filter(other -> Cogs.carried(other) == wanted).findFirst().orElse(null);
			carriers.add(carrier == null ? "" : carrier.getGameProfile().name());
			spots.add(carrier == null ? Cogs.spot(kingdom, kind) : carrier.position());
		}

		for (ServerPlayer other : kingdom.players()) {
			if (other != player && !other.isSpectator() && others.size() < 64 && Cogs.isCave(other.position())) {
				others.add(new Other(other.getGameProfile().name(), other.position(), other.getYRot()));
			}
		}

		ServerPlayNetworking.send(player, new State(open, Cogs.bits(kingdom), carriers, spots, others));
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % 5 == 0) {
			for (ServerPlayer player : level.players()) {
				if (isHolding(player)) {
					send(player, false);
				}
			}
		}
	}

	/** Põe o mapa na primeira troca do Garimpeiro, também no que já morava num mundo antigo. */
	public static void stock(Villager trader) {
		stock(trader, ModItems.CAVE_MAP, PRICE);
	}

	static void stock(Villager trader, Item map, int price) {
		MerchantOffers offers = trader.getOffers();

		if (offers.stream().noneMatch(offer -> offer.getResult().is(map))) {
			offers.add(0, new MerchantOffer(new ItemCost(Items.DIAMOND, price), new ItemStack(map), 99999, 0, 0.0F));
		}
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(State.TYPE, State.CODEC);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager villager && villager.entityTags().contains(ForgeCave.TRADER_TAG)) {
				stock(villager);
			}
		});
	}
}
