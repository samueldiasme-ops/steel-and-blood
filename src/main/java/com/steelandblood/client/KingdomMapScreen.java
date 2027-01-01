package com.steelandblood.client;

import java.util.Comparator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.CaveMap;
import com.steelandblood.world.Cogs;
import com.steelandblood.world.KingdomMap;
import com.steelandblood.world.PaintedKingdom;

/** A folha do Mapa do Reino, e o pedaço dela no canto da tela enquanto o mapa está na mão. */
public final class KingdomMapScreen extends Screen {
	private static final Identifier SHEET = SteelAndBlood.id("textures/gui/mapa/reino.png");
	private static final int SHEET_W = 832;
	private static final int SHEET_H = 640;
	private static final int OFFSET = 20;
	private static final double PER_BLOCK = 0.75;
	private static final int LEGEND_X = 638;
	private static final int LEGEND_WIDE = 164;
	private static final int CREAM = 0xFFFFF4D6;
	/** Blocos que cabem no mapa pequeno, e o lado dele na tela. */
	private static final int SMALL_BLOCKS = 220;
	private static final int SMALL = 92;

	private static KingdomMap.State state;
	private float scale;
	private float left;
	private float top;
	private int ticks;

	private KingdomMapScreen() {
		super(Component.translatable("gui.sab.reino.titulo"));
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(KingdomMap.State.TYPE, (news, context) -> context.client().execute(() -> {
			state = news;

			if (news.open()) {
				context.client().gui.setScreen(new KingdomMapScreen());
				context.client().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1));
			}
		}));
		HudElementRegistry.addLast(SteelAndBlood.id("mapa_do_reino"), KingdomMapScreen::hud);
	}

	@Override
	protected void init() {
		scale = Math.min((width - 8F) / SHEET_W, (height - 8F) / SHEET_H);
		left = (width - SHEET_W * scale) / 2;
		top = (height - SHEET_H * scale) / 2;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void tick() {
		ticks++;

		if (minecraft.player == null || !minecraft.player.isAlive() || !KingdomMap.isHolding(minecraft.player)) {
			onClose();
		}
	}

	/** Lugar do mundo na folha, em pixels da textura. */
	public static double sheet(double at) {
		return OFFSET + at * PER_BLOCK;
	}

	public static KingdomMap.State state() {
		return state;
	}

	private static boolean isInside(LocalPlayer player) {
		return player.level().dimension() == PaintedKingdom.LEVEL;
	}

	private static Component name(KingdomMap.Place place) {
		return Component.translatable("gui.sab.reino.local." + place.name());
	}

	private static Component region(KingdomMap.Place place) {
		return Component.translatable("biome.sab." + (place.name().equals("noite") && state.morning() ? "manha" : place.name()));
	}

	private static boolean isBeaten(KingdomMap.Place place) {
		return place.boss() >= 0 && (state.beaten() >> place.boss() & 1) != 0;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);

		if (state == null || minecraft.player == null) {
			return;
		}

		graphics.pose().pushMatrix();
		graphics.pose().translate(left, top);
		graphics.pose().scale(scale, scale);
		graphics.blit(SHEET, 0, 0, SHEET_W, SHEET_H, 0, 1, 0, 1);

		for (KingdomMap.Place region : KingdomMap.REGIONS) {
			label(graphics, region(region), sheet(region.x()), sheet(region.z()), 1.9F, 0xFF7C1414);
		}

		for (KingdomMap.Place place : KingdomMap.PLACES) {
			double x = sheet(place.x());
			double y = sheet(place.z());
			dot(graphics, x, y, place.boss() < 0 ? CaveMapScreen.BLUE : isBeaten(place) ? CaveMapScreen.GREEN : CaveMapScreen.RED, 5);
			label(graphics, name(place), x, y + under(place), 1.35F, CaveMapScreen.INK);
		}

		marks(graphics, 1.6F, ticks);
		legend(graphics);
		graphics.pose().popMatrix();
	}

	/** Os nomes de lugares vizinhos não ficam um em cima do outro. */
	private static int under(KingdomMap.Place place) {
		return switch (place.name()) {
			case "berco", "templo", "gigante" -> -13;
			case "sino" -> 13;
			default -> 13;
		};
	}

	/** Nome com uma sombra clara, para ler em cima do desenho. */
	private void label(GuiGraphicsExtractor graphics, Component text, double x, double y, float size, int color) {
		double half = font.width(text) * size / 2 + 3;
		double at = Math.clamp(x, OFFSET + half + 4, OFFSET + KingdomMap.SIDE * PER_BLOCK - half - 4);

		for (int i = 0; i < 8; i++) {
			CaveMapScreen.write(graphics, font, text, at + Math.round(Math.cos(i * Math.PI / 4)) * size, y + Math.round(Math.sin(i * Math.PI / 4)) * size,
					size, CREAM, true);
		}

		CaveMapScreen.write(graphics, font, text, at, y, size, color, true);
	}

	private static void dot(GuiGraphicsExtractor graphics, double x, double y, int color, int half) {
		int cx = (int) Math.round(x);
		int cy = (int) Math.round(y);
		graphics.fill(cx - half, cy - half + 1, cx + half, cy + half - 1, CREAM);
		graphics.fill(cx - half + 1, cy - half, cx + half - 1, cy + half, CREAM);
		graphics.fill(cx - half + 2, cy - half + 2, cx + half - 2, cy + half - 2, color);
	}

	private void legend(GuiGraphicsExtractor graphics) {
		LocalPlayer player = minecraft.player;
		boolean inside = isInside(player);
		double middle = LEGEND_X + LEGEND_WIDE / 2.0;
		fit(graphics, title, middle, 50, 2.2F, CaveMapScreen.RED, true, LEGEND_WIDE - 8);
		fit(graphics, inside ? here(player) : Component.translatable("gui.sab.reino.fora"), middle, 76, 1.45F, CaveMapScreen.INK, true, LEGEND_WIDE - 8);

		if (inside) {
			fit(graphics, Component.literal(player.blockPosition().getX() + "  " + player.blockPosition().getY() + "  " + player.blockPosition().getZ()), middle,
					94, 1.3F, CaveMapScreen.BLUE, true, LEGEND_WIDE - 8);
		}

		List<KingdomMap.Place> places = inside
				? KingdomMap.PLACES.stream().sorted(Comparator.comparingDouble(place -> far(player, place))).toList()
				: KingdomMap.PLACES;
		int y = 122;

		for (KingdomMap.Place place : places) {
			dot(graphics, LEGEND_X + 10, y, place.boss() < 0 ? CaveMapScreen.BLUE : isBeaten(place) ? CaveMapScreen.GREEN : CaveMapScreen.RED, 5);
			fit(graphics, name(place), LEGEND_X + 21, y - 5, 1.3F, CaveMapScreen.INK, false, LEGEND_WIDE - 24);
			Component under = isBeaten(place) ? Component.translatable("gui.sab.reino.vencido")
					: inside ? Component.translatable("gui.sab.reino.blocos", Math.round(far(player, place))) : Component.empty();
			fit(graphics, under, LEGEND_X + 21, y + 7, 1.05F, isBeaten(place) ? CaveMapScreen.GREEN : 0xFF7A5630, false, LEGEND_WIDE - 24);
			y += 30;
		}

		CaveMapScreen.arrow(graphics, LEGEND_X + 12, 560, 0, 1.3F, CaveMapScreen.ME);
		fit(graphics, Component.translatable("gui.sab.mapa.voce"), LEGEND_X + 28, 560, 1.3F, CaveMapScreen.INK, false, 50);

		for (int i = 0; i < Math.min(2, state.others().size()); i++) {
			CaveMapScreen.arrow(graphics, LEGEND_X + 12, 582 + i * 20, 0, 1.3F, CaveMapScreen.FRIEND);
			fit(graphics, Component.literal(state.others().get(i).name()), LEGEND_X + 28, 582 + i * 20, 1.3F, CaveMapScreen.INK, false, LEGEND_WIDE - 32);
		}
	}

	private static double far(LocalPlayer player, KingdomMap.Place place) {
		return Math.hypot(player.getX() - place.x(), player.getZ() - place.z());
	}

	/** O lugar em que o jogador está: um dos pontos, se estiver bem perto, ou o bioma. */
	private static Component here(LocalPlayer player) {
		if (Cogs.isCave(player.position()) && player.getY() < 64) {
			return Component.translatable("gui.sab.reino.caverna");
		}

		KingdomMap.Place near = KingdomMap.PLACES.stream().min(Comparator.comparingDouble(place -> far(player, place))).orElseThrow();

		if (far(player, near) < 30) {
			return name(near);
		}

		return player.level().getBiome(player.blockPosition()).unwrapKey()
				.map(key -> key.identifier().getPath().equals("noite") && state.morning() ? "manha" : key.identifier().getPath())
				.map(path -> (Component) Component.translatable("biome.sab." + path)).orElse(Component.empty());
	}

	private void fit(GuiGraphicsExtractor graphics, Component text, double x, double y, float size, int color, boolean centered, double room) {
		CaveMapScreen.write(graphics, font, text, x, y, (float) Math.min(size, room / Math.max(1, font.width(text))), color, centered);
	}

	private static void marks(GuiGraphicsExtractor graphics, float size, int ticks) {
		for (CaveMap.Other other : state.others()) {
			CaveMapScreen.arrow(graphics, sheet(other.at().x), sheet(other.at().z), other.yaw(), size, CaveMapScreen.FRIEND);
		}

		LocalPlayer player = Minecraft.getInstance().player;

		if (isInside(player)) {
			float beat = 1 + 0.14F * (float) Math.sin(ticks * 0.35);
			CaveMapScreen.arrow(graphics, sheet(player.getX()), sheet(player.getZ()), player.getYRot(), size * beat, CaveMapScreen.ME);
		}
	}

	private static void hud(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();

		if (client.player == null || state == null || BossCutscene.active() || client.gui.screen() instanceof KingdomMapScreen
				|| !KingdomMap.isHolding(client.player) || !isInside(client.player) || client.player.getMainHandItem().is(ModItems.CAVE_MAP)) {
			return;
		}

		double half = SMALL_BLOCKS * PER_BLOCK / 2;
		float zoom = (float) (SMALL / (half * 2));
		double edge = OFFSET + KingdomMap.SIDE * PER_BLOCK - half;
		double x = Math.clamp(sheet(client.player.getX()), OFFSET + half, edge);
		double y = Math.clamp(sheet(client.player.getZ()), OFFSET + half, edge);
		int x0 = graphics.guiWidth() - SMALL - 8;
		int y0 = 8;
		CaveMapScreen.frame(graphics, x0, y0, SMALL);
		graphics.blit(SHEET, x0, y0, x0 + SMALL, y0 + SMALL, (float) ((x - half) / SHEET_W), (float) ((x + half) / SHEET_W),
				(float) ((y - half) / SHEET_H), (float) ((y + half) / SHEET_H));
		graphics.enableScissor(x0, y0, x0 + SMALL, y0 + SMALL);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x0, y0);
		graphics.pose().scale(zoom, zoom);
		graphics.pose().translate((float) (half - x), (float) (half - y));

		for (KingdomMap.Place place : KingdomMap.PLACES) {
			dot(graphics, sheet(place.x()), sheet(place.z()), place.boss() < 0 ? CaveMapScreen.BLUE : isBeaten(place) ? CaveMapScreen.GREEN
					: CaveMapScreen.RED, 6);
		}

		marks(graphics, 1.6F, client.player.tickCount);
		graphics.pose().popMatrix();
		graphics.disableScissor();
		Component name = here(client.player);
		graphics.text(client.font, name, x0 + (SMALL - client.font.width(name)) / 2, y0 + SMALL + 6, 0xFFFFF0C8);
	}
}
