package com.steelandblood.client;

import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import com.mojang.blaze3d.platform.InputConstants;

import com.steelandblood.entity.TailorEntity;
import com.steelandblood.item.HatItem;
import com.steelandblood.world.Atelier;

/** A tela do Cabideiro: gira os galhos e pega o chapéu que estiver na frente. */
public final class RackScreen extends AtelierScreen {
	private static final int CHEER = 40;
	private final List<HatItem> stock = Atelier.stock(TailorEntity.RACK);
	/** Pode passar de 5 ou ficar negativo: assim ele gira sempre pelo caminho mais curto. */
	private int chosen;
	private float turn;
	private float lastTurn;
	private int cheer;

	public RackScreen(TailorEntity tailor) {
		super(Component.translatable("entity.sab.atelie.cabideiro"), tailor, "cabide");
	}

	public HatItem chosen() {
		return stock.get(Math.floorMod(chosen, stock.size()));
	}

	/** Gira uma posição para um lado ou para o outro. */
	public void turn(int by) {
		chosen += by;
		sound(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.8F + Math.floorMod(chosen, 5) * 0.06F, 0.6F);
	}

	/** Pega o chapéu da frente. */
	public void take() {
		if (cheer > 0) {
			return;
		}

		if (!canPay()) {
			sound(SoundEvents.VILLAGER_NO, 1.2F, 0.7F);
			return;
		}

		cheer = CHEER;
		trade(chosen());
	}

	@Override
	public void tick() {
		super.tick();
		lastTurn = turn;
		turn += (-72F * chosen - turn) * 0.32F;
		cheer = Math.max(0, cheer - 1);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		float partial = graphics.partialTicks();
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();
		float cheering = cheer > 0 ? CHEER - cheer + partial : 0;
		float spin = lastTurn + (turn - lastTurn) * partial + (cheer > 0 ? 360 * smooth(cheering / 30) : 0);
		figure(graphics, cheer > 0 ? TailorEntity.GIVE : TailorEntity.IDLE, cheer > 0 ? cheering : ticks + partial, 0, spin, 0.24F, 34, 16, 286, 142, 47,
				1.45F);
		bubble(graphics, Component.translatable(cheer > 0 ? "gui.sab.cabideiro.pronto" : canPay() ? "gui.sab.cabideiro.fala" : "gui.sab.cabideiro.sem"),
				198, 22, false);
		arrow(graphics, 12, false, mouseX, mouseY);
		arrow(graphics, 286, true, mouseX, mouseY);
		panel(graphics, 80, 136, 240, 178, 0xFF3A2214, GOLD);
		graphics.centeredText(font, new ItemStack(chosen()).getHoverName(), left + 160, top + 141, GOLD);
		price(graphics, 86, 156);
		boolean ready = canPay() && cheer == 0;
		boolean hot = ready && over(mouseX, mouseY, 196, 156, 236, 173);
		panel(graphics, 196, 156, 236, 173, ready ? hot ? 0xFF62B454 : 0xFF4C9640 : 0xFF5A5048, 0xFF1E3C1A);
		graphics.centeredText(font, Component.translatable("gui.sab.atelie.trocar"), left + 216, top + 161, ready ? 0xFFFFFFFF : 0xFFB0A89C);
	}

	private static float smooth(float value) {
		float at = Math.clamp(value, 0, 1);
		return at * at * (3 - 2 * at);
	}

	private void arrow(GuiGraphicsExtractor graphics, int x, boolean right, int mouseX, int mouseY) {
		boolean hot = over(mouseX, mouseY, x, 68, x + 22, 90);
		panel(graphics, x, 68, x + 22, 90, hot ? 0xFF7A5230 : 0xFF5C3A22, GOLD);

		for (int i = 0; i < 7; i++) {
			int at = left + x + (right ? 14 - i : 7 + i);
			graphics.fill(at, top + 79 - i, at + 1, top + 79 + i + 1, CREAM);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		if (event.isLeftMouse()) {
			if (over(event.x(), event.y(), 12, 68, 34, 90)) {
				turn(-1);
				return true;
			}

			if (over(event.x(), event.y(), 286, 68, 308, 90)) {
				turn(1);
				return true;
			}

			if (over(event.x(), event.y(), 196, 156, 236, 173)) {
				take();
				return true;
			}
		}

		return super.mouseClicked(event, twice);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double across, double along) {
		if (along != 0) {
			turn(along > 0 ? -1 : 1);
			return true;
		}

		return super.mouseScrolled(x, y, across, along);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		switch (event.key()) {
			case InputConstants.KEY_LEFT, InputConstants.KEY_A -> turn(-1);
			case InputConstants.KEY_RIGHT, InputConstants.KEY_D -> turn(1);
			case InputConstants.KEY_RETURN -> take();
			default -> {
				return super.keyPressed(event);
			}
		}

		return true;
	}
}
