package com.steelandblood.item;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.steelandblood.SteelAndBlood;

/** O espaço de acessório de cada jogador: guarda um chapéu ou boné, só visual, e todos em volta veem. */
public final class Accessory {
	private static final AttachmentType<ItemStack> HAT = AttachmentRegistry.<ItemStack>builder()
			.persistent(ItemStack.OPTIONAL_CODEC)
			.syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all())
			.copyOnDeath()
			.buildAndRegister(SteelAndBlood.id("acessorio"));

	/** O jogador clicou no espaço de acessório do inventário. */
	public record Click() implements CustomPacketPayload {
		public static final Type<Click> TYPE = new Type<>(SteelAndBlood.id("acessorio"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Click> CODEC = StreamCodec.unit(new Click());

		@Override
		public Type<Click> type() {
			return TYPE;
		}
	}

	private Accessory() {
	}

	public static void initialize() {
		PayloadTypeRegistry.serverboundPlay().register(Click.TYPE, Click.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Click.TYPE, (click, context) -> click(context.player()));
	}

	public static ItemStack get(Player player) {
		return player.getAttachedOrElse(HAT, ItemStack.EMPTY);
	}

	public static void set(Player player, ItemStack hat) {
		player.setAttached(HAT, hat);
	}

	/** Troca o que está no mouse pelo que está no espaço. No criativo o mouse é só do jogador: o chapéu volta para a bolsa. */
	private static void click(ServerPlayer player) {
		AbstractContainerMenu menu = player.containerMenu;

		if (menu != player.inventoryMenu || !player.isAlive()) {
			return;
		}

		ItemStack held = menu.getCarried();
		ItemStack worn = get(player).copy();
		System.out.println("SABTEST servidor " + held + " " + worn);

		if (!held.isEmpty() && !(held.getItem() instanceof HatItem) || held.isEmpty() && worn.isEmpty()) {
			return;
		}

		set(player, held.copy());

		if (player.hasInfiniteMaterials()) {
			if (!worn.isEmpty()) {
				player.addItem(worn);
			}
		} else {
			menu.setCarried(worn);
		}

		menu.broadcastChanges();
		player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), player.getSoundSource(), 1, 1.2F);
	}
}
