package com.steelandblood.client;

import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import com.steelandblood.entity.TailorEntity;
import com.steelandblood.item.HatItem;
import com.steelandblood.world.Atelier;

/** A tela do Seu Carretel: escolhe o molde e corta o cobertor levando a tesoura pela linha. */
public final class SewingScreen extends AtelierScreen {
	/** Contorno de cada molde, em pontos da tela de 320 por 180. */
	private static final int[][] SHAPES = {
			{ 42, 88, 44, 68, 53, 53, 70, 45, 92, 44, 112, 51, 122, 66, 124, 80, 146, 86, 148, 94, 122, 96, 80, 97, 48, 94 },
			{ 42, 90, 42, 62, 50, 46, 66, 38, 98, 38, 114, 46, 122, 62, 122, 82, 147, 84, 149, 92, 124, 97, 82, 99, 46, 97 },
			{ 52, 76, 54, 60, 64, 47, 80, 41, 100, 41, 116, 49, 125, 64, 126, 76, 147, 82, 148, 90, 124, 90, 78, 88, 74, 108, 38, 108, 42, 84 },
			{ 44, 88, 48, 68, 60, 56, 80, 51, 80, 42, 56, 40, 54, 33, 84, 35, 112, 31, 113, 38, 87, 42, 88, 51, 108, 57, 120, 70, 122, 82, 146, 87, 146,
					95, 82, 98, 48, 95 },
			{ 40, 84, 32, 72, 44, 72, 50, 55, 66, 45, 80, 43, 80, 34, 90, 32, 90, 43, 108, 48, 120, 62, 123, 74, 148, 78, 150, 88, 124, 92, 82, 98, 50, 95 } };
	private static final int REACH = 11;
	private static final int SEWING = 44;

	private final List<HatItem> stock = Atelier.stock(TailorEntity.SPOOL);
	private int chosen;
	/** O contorno, um ponto por passo da tesoura. */
	private float[][] line = trace(0);
	private float cut;
	private boolean held;
	private int lost;
	private int sewing;
	private int done;

	public SewingScreen(TailorEntity tailor) {
		super(Component.translatable("gui.sab.carretel.titulo"), tailor, "mesa");
	}

	private static float[][] trace(int shape) {
		java.util.ArrayList<float[]> out = new java.util.ArrayList<>();
		int[] p = SHAPES[shape];

		for (int i = 0; i < p.length; i += 2) {
			float x0 = p[i], y0 = p[i + 1], x1 = p[(i + 2) % p.length], y1 = p[(i + 3) % p.length];
			int steps = Math.max(1, Math.round((float) Math.hypot(x1 - x0, y1 - y0)));

			for (int k = 0; k < steps; k++) {
				out.add(new float[] { x0 + (x1 - x0) * k / steps, y0 + (y1 - y0) * k / steps });
			}
		}

		out.add(out.get(0));
		return out.toArray(float[][]::new);
	}

	/** Troca de molde e recomeça o corte. */
	public void choose(int index) {
		if (sewing > 0) {
			return;
		}

		chosen = index;
		line = trace(index);
		cut = 0;
		held = false;
		done = 0;
		sound(cloth("place"), 1.2F, 0.7F);
	}

	public float progress() {
		return cut / (line.length - 1);
	}

	/** Onde a tesoura está agora, na tela (os testes seguem a linha por aqui). */
	public double[] scissors(int ahead) {
		float[] at = line[Math.min(line.length - 1, (int) cut + ahead)];
		return new double[] { left + at[0], top + at[1] };
	}

	public boolean isSewing() {
		return sewing > 0;
	}

	private static net.minecraft.sounds.SoundEvent cloth(String what) {
		return net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("block.wool." + what));
	}

	private void follow(double x, double y) {
		if (!held || sewing > 0) {
			return;
		}

		int from = (int) cut;
		int best = -1;
		double near = REACH;

		// só anda para a frente, e só até onde o mouse acompanhou a linha
		for (int i = from; i < Math.min(line.length, from + 26); i++) {
			double far = Math.hypot(left + line[i][0] - x, top + line[i][1] - y);

			if (far < near) {
				near = far;
				best = i;
			}
		}

		if (best < 0) {
			held = false;
			lost = 30;
			sound(SoundEvents.VILLAGER_NO, 1.4F, 0.5F);
			return;
		}

		if (best > from) {
			if (best / 14 != from / 14) {
				sound(SoundEvents.SHEEP_SHEAR, 1.2F + best % 3 * 0.1F, 0.5F);
			}

			cut = best;
		}

		if (cut >= line.length - 3) {
			cut = line.length - 1;
			held = false;
			sewing = SEWING;
		}
	}

	@Override
	public void tick() {
		super.tick();
		lost = Math.max(0, lost - 1);
		done = Math.max(0, done - 1);

		if (sewing > 0) {
			if (sewing % 5 == 0) {
				sound(cloth("hit"), 1.6F, 0.6F);
			}

			if (--sewing == 0) {
				trade(stock.get(chosen));
				cut = 0;
				done = 60;
			}
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();
		float partial = graphics.partialTicks();

		if (held) {
			follow(mouseX, mouseY);
		}

		cloth(graphics);
		ItemStack hat = new ItemStack(stock.get(chosen));
		graphics.centeredText(font, Component.translatable("gui.sab.carretel.assim"), left + 236, top + 28, 0xFFFFD26E);
		preview(graphics, hat, 174, 36, 299, 106, 50, 0.52F, 24 + 10 * (float) Math.sin((ticks + partial) * 0.05));
		graphics.centeredText(font, hat.getHoverName(), left + 236, top + 105, CREAM);

		for (int i = 0; i < stock.size(); i++) {
			int x = 20 + i * 33;
			boolean hot = over(mouseX, mouseY, x, 120, x + 30, 150);
			panel(graphics, x, 120, x + 30, 150, i == chosen ? 0xFFFFE282 : hot ? 0xFFFFF8E6 : 0xFFEFE4C8, i == chosen ? 0xFFD8404A : 0xFF785432);
			graphics.pose().pushMatrix();
			graphics.pose().translate(left + x + 3, top + 123);
			graphics.pose().scale(1.5F, 1.5F);
			graphics.item(new ItemStack(stock.get(i)), 0, 0);
			graphics.pose().popMatrix();

			if (hot) {
				graphics.setTooltipForNextFrame(font, new ItemStack(stock.get(i)).getHoverName(), mouseX, mouseY);
			}
		}

		panel(graphics, 20, 154, 162, 177, 0xFF3A2214, GOLD);
		price(graphics, 25, 157);
		figure(graphics, sewing > 0 ? TailorEntity.WORK : done > 22 ? TailorEntity.GIVE : TailorEntity.IDLE,
				done > 22 && sewing == 0 ? 60 - done + partial : ticks + partial, -14, Float.NaN, 0.1F, 244, 112, 312, 180, 38, 0.86F);
		String speech = done > 0 ? "pronto" : sewing > 0 ? "costura" : !canPay() ? "sem" : lost > 0 ? "saiu" : cut > 0 ? "curva" : "fala";
		bubble(graphics, Component.translatable("gui.sab.carretel." + speech), 256, 122, true);
	}

	private void cloth(GuiGraphicsExtractor graphics) {
		int[] p = SHAPES[chosen];

		// papel do molde por cima do cobertor, linha por linha
		for (int y = 30; y < 110; y++) {
			float[] cross = new float[24];
			int count = 0;

			for (int i = 0; i < p.length; i += 2) {
				float x0 = p[i], y0 = p[i + 1], x1 = p[(i + 2) % p.length], y1 = p[(i + 3) % p.length];

				if (y0 <= y + 0.5F != y1 <= y + 0.5F) {
					cross[count++] = x0 + (x1 - x0) * (y + 0.5F - y0) / (y1 - y0);
				}
			}

			java.util.Arrays.sort(cross, 0, count);

			for (int i = 0; i + 1 < count; i += 2) {
				graphics.fill(left + Math.round(cross[i]), top + y, left + Math.round(cross[i + 1]), top + y + 1, sewing > 0 ? 0x50FAF0D6 : 0xC8FAF0D6);
			}
		}

		for (int i = 0; i < line.length; i++) {
			int x = left + Math.round(line[i][0]);
			int y = top + Math.round(line[i][1]);

			if (sewing > 0) {
				boolean sewn = i < (1 - sewing / (float) SEWING) * line.length;

				if (i % 6 < 3) {
					graphics.fill(x - 1, y - 1, x + 1, y + 1, sewn ? 0xFFD8404A : 0xFFFFD23C);
				}
			} else if (i <= cut && cut > 0) {
				graphics.fill(x - 1, y - 1, x + 1, y + 1, 0xFFFFD23C);
			} else if (i % 6 < 3) {
				graphics.fill(x - 1, y - 1, x + 1, y + 1, 0xFF3C3030);
			}
		}

		if (sewing == 0) {
			if (cut == 0 && !held) {
				graphics.centeredText(font, Component.translatable("gui.sab.carretel.dica1"), left + 88, top + 64, 0xFFFFFFFF);
				graphics.centeredText(font, Component.translatable("gui.sab.carretel.dica2"), left + 88, top + 75, 0xFFFFFFFF);
			}

			shears(graphics);
		}

		panel(graphics, 58, 103, 122, 112, 0xFF3A2214, 0xFF1E120A);
		float full = sewing > 0 ? 1 - sewing / (float) SEWING : progress();
		graphics.fill(left + 60, top + 105, left + 60 + Math.round(60 * full), top + 110, sewing > 0 ? 0xFFD8404A : 0xFFFFD23C);
	}

	/** A tesoura, parada na linha, chamando para ser puxada. */
	private void shears(GuiGraphicsExtractor graphics) {
		float[] at = line[(int) cut];
		float shake = lost > 0 ? (float) Math.sin(ticks * 2.4) * 1.5F : held ? 0 : (float) Math.sin(ticks * 0.25) * 1.2F;
		int x = left + Math.round(at[0] + shake);
		int y = top + Math.round(at[1]);
		int open = held && ticks % 4 < 2 ? 1 : 3;

		for (int i = 0; i < 9; i++) {
			int wide = Math.round(i * open / 9F);
			graphics.fill(x + i, y - wide - 1, x + i + 2, y - wide + 1, 0xFFE4EAF2);
			graphics.fill(x + i, y + wide - 1, x + i + 2, y + wide + 1, 0xFFB4BCC8);
		}

		for (int side : new int[] { -1, 1 }) {
			int cy = y + side * (open + 2);
			graphics.fill(x + 9, cy - 3, x + 16, cy + 3, 0xFFD8404A);
			graphics.fill(x + 11, cy - 1, x + 14, cy + 1, 0xFF6A4A8A);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		if (event.isLeftMouse()) {
			for (int i = 0; i < stock.size(); i++) {
				if (over(event.x(), event.y(), 20 + i * 33, 120, 50 + i * 33, 150)) {
					choose(i);
					return true;
				}
			}

			double[] at = scissors(0);

			if (sewing == 0 && Math.hypot(at[0] + 5 - event.x(), at[1] - event.y()) < 16) {
				if (canPay()) {
					held = true;
					done = 0;
				} else {
					sound(SoundEvents.VILLAGER_NO, 1.4F, 0.6F);
				}

				return true;
			}
		}

		return super.mouseClicked(event, twice);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		held = false;
		return super.mouseReleased(event);
	}
}
