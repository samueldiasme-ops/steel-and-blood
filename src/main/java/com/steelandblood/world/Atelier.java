package com.steelandblood.world;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.TailorEntity;
import com.steelandblood.item.Accessory;
import com.steelandblood.item.HatItem;
import com.steelandblood.item.ModItems;

/** A casa de telhado de cobertor: põe os três moradores no lugar e faz a troca por um Cobertor de Retalhos. */
public final class Atelier {
	/** Onde cada um fica, contando do canto da casa, e para onde olha. */
	private static final Vec3[] PLACES = { new Vec3(11.5, 0, 4.4), new Vec3(2.0, 0, 6.5), new Vec3(13.3, 0, 7.8) };
	private static final float[] YAWS = { 0, -90, 50 };

	/** Manda abrir a tela de troca de um deles. */
	public record Open(int entity, int kind) implements CustomPacketPayload {
		public static final Type<Open> TYPE = new Type<>(SteelAndBlood.id("atelie_abre"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, Open::entity, ByteBufCodecs.VAR_INT, Open::kind, Open::new);

		@Override
		public Type<Open> type() {
			return TYPE;
		}
	}

	/** O jogador terminou de cortar o boné ou pegou o chapéu. */
	public record Trade(int entity, int hat) implements CustomPacketPayload {
		public static final Type<Trade> TYPE = new Type<>(SteelAndBlood.id("atelie_troca"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Trade> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, Trade::entity, ByteBufCodecs.VAR_INT, Trade::hat, Trade::new);

		@Override
		public Type<Trade> type() {
			return TYPE;
		}
	}

	private Atelier() {
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Open.TYPE, Open.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Trade.TYPE, Trade.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Trade.TYPE, (trade, context) -> trade(context.player(), trade));
	}

	/** Os chapéus são do Cabideiro; os bonés, do Carretel. */
	public static List<HatItem> stock(int kind) {
		return kind == TailorEntity.RACK ? ModItems.HATS.subList(0, 5) : ModItems.HATS.subList(5, 10);
	}

	public static void open(ServerPlayer player, TailorEntity tailor) {
		if (ServerPlayNetworking.canSend(player, Open.TYPE)) {
			ServerPlayNetworking.send(player, new Open(tailor.getId(), tailor.kind()));
		}
	}

	public static int blankets(Player player) {
		int total = 0;

		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			total += stack.is(ModItems.PATCHWORK_BLANKET) ? stack.getCount() : 0;
		}

		return total;
	}

	private static void trade(ServerPlayer player, Trade trade) {
		if (!(player.level().getEntity(trade.entity()) instanceof TailorEntity tailor) || tailor.kind() == TailorEntity.GRANNY
				|| !player.isAlive() || player.isSpectator() || tailor.distanceTo(player) > 9
				|| trade.hat() < 0 || trade.hat() >= ModItems.HATS.size() || !stock(tailor.kind()).contains(ModItems.HATS.get(trade.hat()))) {
			return;
		}

		if (!player.hasInfiniteMaterials() && !pay(player)) {
			player.sendOverlayMessage(Component.translatable("message.sab.atelie.sem_cobertor"));
			return;
		}

		ItemStack hat = new ItemStack(ModItems.HATS.get(trade.hat()));
		tailor.give();

		if (Accessory.get(player).isEmpty()) {
			Accessory.set(player, hat);
			player.sendOverlayMessage(Component.translatable("message.sab.atelie.vestiu", hat.getHoverName()));
		} else {
			if (!player.addItem(hat)) {
				Block.popResource(player.level(), player.blockPosition(), hat);
			}

			player.sendOverlayMessage(Component.translatable("message.sab.atelie.bolsa"));
		}

		player.level().sendParticles(ParticleTypes.WAX_ON, player.getX(), player.getY() + 1.9, player.getZ(), 24, 0.4, 0.3, 0.4, 1.5);
	}

	private static boolean pay(ServerPlayer player) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);

			if (stack.is(ModItems.PATCHWORK_BLANKET)) {
				stack.shrink(1);
				player.getInventory().setChanged();
				return true;
			}
		}

		return false;
	}

	/** Confere de tempos em tempos se os três estão em casa, em mundos novos e antigos. */
	static void tick(ServerLevel level) {
		BlockPos corner = PaintedMap.get().point("atelie");

		if (level.getGameTime() % 40 != 13 || !MapPatch.isHouseReady(level)) {
			return;
		}

		for (int kind = 0; kind < 3; kind++) {
			Vec3 at = Vec3.atLowerCornerOf(corner).add(PLACES[kind]);

			if (!level.isPositionEntityTicking(BlockPos.containing(at))) {
				continue;
			}

			int wanted = kind;

			if (level.getEntities(ModEntities.TAILOR, tailor -> tailor.kind() == wanted).isEmpty()) {
				TailorEntity tailor = ModEntities.TAILOR.create(level, EntitySpawnReason.STRUCTURE);
				tailor.setHome(kind, at, YAWS[kind]);
				level.addFreshEntity(tailor);
			}
		}
	}
}
