package com.steelandblood.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.Accessory;
import com.steelandblood.mixin.ContainerScreenAccessor;

/** O espaço de acessório, ao lado do boneco no inventário. */
public final class AccessorySlot extends AbstractWidget {
	private static final Identifier EMPTY = SteelAndBlood.id("textures/gui/acessorio.png");
	private final AbstractContainerScreen<?> screen;
	private final int x;
	private final int y;

	private AccessorySlot(AbstractContainerScreen<?> screen, int x, int y) {
		super(0, 0, 18, 18, Component.translatable("container.sab.acessorio"));
		this.screen = screen;
		this.x = x;
		this.y = y;
		follow();
	}

	static void initialize() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof InventoryScreen inventory) {
				Screens.getWidgets(screen).add(new AccessorySlot(inventory, 76, 7));
			} else if (screen instanceof CreativeModeInventoryScreen creative) {
				Screens.getWidgets(screen).add(new AccessorySlot(creative, 126, 19));
			}

			if (screen instanceof AbstractContainerScreen<?> container) {
				ScreenEvents.beforeExtract(screen).register((shown, graphics) -> follow(container));
				// no inventário, o grupo da armadura e da outra mão cobre este canto e ficaria com o clique
				ScreenMouseEvents.allowMouseClick(screen).register((shown, event) -> Screens.getWidgets(shown).stream()
						.noneMatch(widget -> widget instanceof AccessorySlot slot && slot.take(event)));
			}
		});
	}

	private void follow() {
		ContainerScreenAccessor at = (ContainerScreenAccessor) screen;
		setX(at.sab$left() + x);
		setY(at.sab$top() + y);
		boolean shown = !(screen instanceof CreativeModeInventoryScreen creative) || creative.isInventoryOpen();
		visible = shown;
		active = shown;
	}

	/** Chamado todo quadro, mesmo escondido. */
	static void follow(AbstractContainerScreen<?> screen) {
		Screens.getWidgets(screen).forEach(widget -> {
			if (widget instanceof AccessorySlot slot) {
				slot.follow();
			}
		});
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
		int left = getX();
		int top = getY();
		graphics.fill(left, top, left + 18, top + 18, 0xFF8B8B8B);
		graphics.fill(left, top, left + 17, top + 1, 0xFF373737);
		graphics.fill(left, top, left + 1, top + 17, 0xFF373737);
		graphics.fill(left + 1, top + 17, left + 18, top + 18, 0xFFFFFFFF);
		graphics.fill(left + 17, top + 1, left + 18, top + 18, 0xFFFFFFFF);
		Minecraft client = Minecraft.getInstance();
		ItemStack hat = client.player == null ? ItemStack.EMPTY : Accessory.get(client.player);

		if (hat.isEmpty()) {
			graphics.blit(EMPTY, left + 1, top + 1, left + 17, top + 17, 0, 1, 0, 1);
		} else {
			graphics.item(hat, left + 1, top + 1);
		}

		if (isHovered()) {
			graphics.fill(left + 1, top + 1, left + 17, top + 17, 0x80FFFFFF);
			Font font = client.font;

			if (screen.getMenu().getCarried().isEmpty()) {
				if (hat.isEmpty()) {
					graphics.setComponentTooltipForNextFrame(font, List.of(getMessage(),
							Component.translatable("container.sab.acessorio.dica").withStyle(net.minecraft.ChatFormatting.GRAY)), graphics.mouseX(), graphics.mouseY());
				} else {
					graphics.setTooltipForNextFrame(font, hat, graphics.mouseX(), graphics.mouseY());
				}
			}
		}
	}

	private boolean take(MouseButtonEvent event) {
		boolean mine = active && event.isLeftMouse() && event.x() >= getX() && event.x() < getX() + 18 && event.y() >= getY() && event.y() < getY() + 18;

		if (mine) {
			onClick(event, false);
		}

		return mine;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean twice) {
		ClientPlayNetworking.send(new Accessory.Click());
	}

	@Override
	public void playDownSound(SoundManager sounds) {
		// o som é o de vestir, que vem do servidor
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
