package com.steelandblood.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.world.MeiCalls;

/** Quadro do Metre Mei no canto: retrato animado, voz e legenda escrita junto com a fala. */
public final class MeiCall {
	private static final int PICTURE_WIDTH = 222;
	private static final int PICTURE_HEIGHT = 142;
	/** Folhas de 4 x 7 quadros, 10 quadros por segundo; a legenda tem 20 marcas por segundo. */
	private static final int PER_SHEET = 28;
	private static final int WIDTH = 125;
	private static final int HEIGHT = 157;
	private static final int LEFT = 8;
	private static final int TOP = 8;
	private static final int SLIDE = 10;
	private static final int ROWS = 5;

	private static final class Voice extends AbstractTickableSoundInstance {
		private int leaving = -1;

		private Voice(String name) {
			super(SoundEvent.createVariableRangeEvent(SteelAndBlood.id("mei_" + name)), SoundSource.VOICE,
					SoundInstance.createUnseededRandom());
			volume = 1;
			relative = true;
			attenuation = SoundInstance.Attenuation.NONE;
		}

		@Override
		public void tick() {
			if (leaving >= 0) {
				volume = leaving / 8.0F;

				if (leaving-- == 0) {
					stop();
				}
			}
		}
	}

	private static String name;
	private static int[] lines;
	private static int[] shown;
	private static Voice voice;
	private static int ticks;
	private static int closing;
	private static int sheet = -1;

	private MeiCall() {
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(MeiCalls.Call.TYPE,
				(call, context) -> context.client().execute(() -> start(call.name())));
		ClientTickEvents.END_CLIENT_TICK.register(MeiCall::tick);
		HudElementRegistry.addLast(SteelAndBlood.id("mei_call"), MeiCall::draw);
	}

	public static boolean active() {
		return name != null && closing == 0;
	}

	/** Linha da legenda que está na tela (os testes conferem). */
	public static int line() {
		return name == null ? -1 : lines[Math.min(ticks, lines.length - 1)];
	}

	/** Onde começa o que vai embaixo do quadro. */
	static int below(int y) {
		return name == null ? y : Math.max(y, TOP + HEIGHT + 6);
	}

	private static void start(String call) {
		finish();
		Minecraft client = Minecraft.getInstance();

		try (BufferedReader in = new BufferedReader(new InputStreamReader(
				MeiCall.class.getResourceAsStream("/sab_mei/" + call + ".txt"), StandardCharsets.UTF_8))) {
			List<String[]> marks = in.lines().map(line -> line.split(" ")).toList();
			lines = marks.stream().mapToInt(mark -> Integer.parseInt(mark[0])).toArray();
			shown = marks.stream().mapToInt(mark -> Integer.parseInt(mark[1])).toArray();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		name = call;
		ticks = 0;
		closing = 0;

		// conversa ainda sem gravação: ele só resmunga no começo de cada fala
		if (client.getSoundManager().getSoundEvent(SteelAndBlood.id("mei_" + call)) != null) {
			voice = new Voice(call);
			client.getSoundManager().play(voice);
		}
	}

	private static void finish() {
		if (voice != null) {
			Minecraft.getInstance().getSoundManager().stop(voice);
			voice = null;
		}

		if (sheet >= 0) {
			Minecraft.getInstance().getTextureManager().release(texture(sheet));
			sheet = -1;
		}

		name = null;
	}

	private static void tick(Minecraft client) {
		if (name == null) {
			return;
		}

		if (client.level == null || client.player == null) {
			finish();
			return;
		}

		if (client.isPaused()) {
			return;
		}

		ticks++;

		if (voice == null && closing == 0 && ticks < lines.length && ticks > 1 && shown[ticks] > 0 && shown[ticks - 1] == 0) {
			client.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
					net.minecraft.core.Holder.direct(lines[ticks] % 3 == 1 ? net.minecraft.sounds.SoundEvents.VILLAGER_YES
							: net.minecraft.sounds.SoundEvents.VILLAGER_AMBIENT), 0.72F + lines[ticks] % 4 * 0.05F, 0.5F));
		}

		// a apresentação do chefe e a morte do jogador encerram a conversa
		if (closing == 0 && (BossCutscene.active() || !client.player.isAlive())) {
			closing = 1;

			if (voice != null) {
				voice.leaving = 8;
			}
		} else if (closing == 0 && ticks >= lines.length - SLIDE) {
			closing = 1;
		} else if (closing > 0 && ++closing > SLIDE) {
			finish();
		}
	}

	private static Identifier texture(int index) {
		return SteelAndBlood.id("textures/gui/mei/" + name + "_" + index + ".png");
	}

	private static void draw(GuiGraphicsExtractor graphics) {
		if (name == null) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float in = 1 - Math.min(1, (ticks + partial) / SLIDE);
		float out = closing == 0 ? 0 : Math.min(1, (closing + partial) / SLIDE);
		int x = Math.round(LEFT - (WIDTH + 20) * (in * in * in + out * out * out));
		int y = TOP;
		graphics.fill(x, y, x + WIDTH, y + HEIGHT, 0xFF966C22);
		graphics.fill(x + 1, y + 1, x + WIDTH - 1, y + HEIGHT - 1, 0xFFECC452);
		graphics.fill(x + 4, y + 4, x + WIDTH - 4, y + HEIGHT - 4, 0xFF966C22);
		graphics.fill(x + 5, y + 5, x + WIDTH - 5, y + HEIGHT - 5, 0xFF120E1A);

		int mark = Math.min(ticks, lines.length - 1);
		int frame = mark / 2;

		if (frame / PER_SHEET != sheet) {
			if (sheet >= 0) {
				client.getTextureManager().release(texture(sheet));
			}

			sheet = frame / PER_SHEET;
		}

		float u = frame % PER_SHEET % 4 * PICTURE_WIDTH / 1024.0F;
		float v = frame % PER_SHEET / 4 * PICTURE_HEIGHT / 1024.0F;
		graphics.blit(texture(sheet), x + 7, y + 7, x + 7 + PICTURE_WIDTH / 2, y + 7 + PICTURE_HEIGHT / 2, u,
				u + PICTURE_WIDTH / 1024.0F, v, v + PICTURE_HEIGHT / 1024.0F);
		graphics.fill(x + 7, y + 79, x + WIDTH - 7, y + 90, 0xFF463014);
		graphics.text(client.font, Component.translatable(name.equals(MeiCalls.CONFESSION) ? "mei.sab.name.real" : "mei.sab.name"), x + 10, y + 81, 0xFFFFDC6E, true);

		// quebra as linhas pela frase inteira, para as palavras não pularem enquanto aparecem
		String text = Component.translatable("mei.sab." + name + "." + lines[mark]).getString();
		int left = Math.round(text.length() * shown[mark] / 255.0F);
		int row = 0;

		for (FormattedText part : client.font.splitIgnoringLanguage(FormattedText.of(text), WIDTH - 18)) {
			String line = part.getString(999);

			// fala comprida: as linhas novas começam no alto do quadro outra vez
			if (row > 0 && row % ROWS == 0 && left > 0) {
				graphics.fill(x + 7, y + 91, x + WIDTH - 7, y + HEIGHT - 7, 0xFF120E1A);
			}

			graphics.text(client.font, line.substring(0, Math.clamp(left, 0, line.length())), x + 9, y + 93 + row % ROWS * 10, 0xFFF0ECE4, true);
			left -= line.length() + 1;
			row++;
		}
	}
}
