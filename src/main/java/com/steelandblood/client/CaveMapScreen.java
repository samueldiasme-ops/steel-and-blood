package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.CaveMap;
import com.steelandblood.world.Cogs;
import com.steelandblood.world.PaintedKingdom;

/** A folha do Mapa da Caverna, e o pedaço dela que aparece no canto da tela enquanto o mapa está na mão. */
public final class CaveMapScreen extends Screen {
	private static final Identifier SHEET = SteelAndBlood.id("textures/gui/mapa/caverna.png");
	static final Identifier ME = SteelAndBlood.id("textures/gui/mapa/seta_eu.png");
	static final Identifier FRIEND = SteelAndBlood.id("textures/gui/mapa/seta_amigo.png");
	/** Tamanho da folha e onde o desenho começa, em pixels da textura; cada bloco são dois pixels. */
	private static final int SHEET_W = 832;
	private static final int SHEET_H = 640;
	private static final int OFFSET = 16;
	private static final int PER_BLOCK = 2;
	private static final int LEGEND_X = 556;
	private static final int LEGEND_WIDE = 232;
	static final int INK = 0xFF3A2212;
	private static final int FADED = 0xFF7A5630;
	static final int RED = 0xFFB01E1E;
	static final int BLUE = 0xFF20468C;
	static final int GREEN = 0xFF2F7A2C;
	/** Blocos que cabem no mapa pequeno, e o lado dele na tela. */
	private static final int SMALL_BLOCKS = 84;
	private static final int SMALL = 92;

	private static CaveMap.State state;
	private float scale;
	private float left;
	private float top;
	private int ticks;

	private CaveMapScreen() {
		super(Component.translatable("gui.sab.mapa.titulo"));
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(CaveMap.State.TYPE, (news, context) -> context.client().execute(() -> {
			state = news;

			if (news.open()) {
				context.client().gui.setScreen(new CaveMapScreen());
				context.client().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.9F, 1));
			}
		}));
		HudElementRegistry.addLast(SteelAndBlood.id("mapa_da_caverna"), CaveMapScreen::hud);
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

		if (minecraft.player == null || !minecraft.player.isAlive() || !CaveMap.isHolding(minecraft.player)) {
			onClose();
		}
	}

	/** Lugar do mundo na folha, em pixels da textura. */
	public static double sheetX(double x) {
		return OFFSET + (x - CaveMap.MIN_X) * PER_BLOCK;
	}

	public static double sheetY(double z) {
		return OFFSET + (z - CaveMap.MIN_Z) * PER_BLOCK;
	}

	public static CaveMap.State state() {
		return state;
	}

	private static boolean isInCave(LocalPlayer player) {
		return player.level().dimension() == PaintedKingdom.LEVEL && Cogs.isCave(player.position());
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

		for (CaveMap.Room room : CaveMap.ROOMS) {
			double[] at = label(room);
			halo(graphics, font, Component.translatable("gui.sab.mapa.sala." + room.name()), sheetX(room.x() + at[0]), sheetY(room.z() + at[1]), 1.35F, INK);
		}

		marks(graphics, 1.9F, 1.5F, ticks);
		legend(graphics);
		graphics.pose().popMatrix();
	}

	/** O nome fica ao lado da sala, onde não tapa o caminho: blocos para leste e para sul do meio dela. */
	private static double[] label(CaveMap.Room room) {
		return switch (room.name()) {
			case "entrada" -> new double[] { 0, -14 };
			case "ante" -> new double[] { 10, -18 };
			case "bocas" -> new double[] { 4, -18 };
			case "mina" -> new double[] { -34, -16 };
			case "ponte" -> new double[] { 51, 10 };
			case "ninho" -> new double[] { 46, -2 };
			case "brasas" -> new double[] { 0, -19 };
			case "poco", "esquecida" -> new double[] { 0, 21 };
			case "lago" -> new double[] { 0, 27 };
			case "desab" -> new double[] { 0, 12 };
			case "catedral" -> new double[] { -28, 40 };
			case "correntes" -> new double[] { -4, -26 };
			case "portao" -> new double[] { 21, 22 };
			default -> new double[] { 0, 0 };
		};
	}

	/** Nome com uma borda clara, para ler em cima do desenho. */
	static void halo(GuiGraphicsExtractor graphics, Font font, Component text, double x, double y, float size, int color) {
		for (int i = 0; i < 8; i++) {
			write(graphics, font, text, x + Math.round(Math.cos(i * Math.PI / 4)) * size, y + Math.round(Math.sin(i * Math.PI / 4)) * size, size, 0xFFEBD9AE, true);
		}

		write(graphics, font, text, x, y, size, color, true);
	}

	private void legend(GuiGraphicsExtractor graphics) {
		LocalPlayer player = minecraft.player;
		boolean inside = isInCave(player);
		double middle = LEGEND_X + LEGEND_WIDE / 2.0;
		write(graphics, font, title, middle, 60, Math.min(2.2F, LEGEND_WIDE / (float) font.width(title)), RED, true);
		Component here;

		if (inside) {
			CaveMap.Room room = CaveMap.nearest(player.getX(), player.getZ());
			boolean tunnel = CaveMap.edge(room, player.getX(), player.getZ()) > 0;
			here = Component.translatable("gui.sab.mapa." + (tunnel ? "corredor" : "aqui"), Component.translatable("gui.sab.mapa.sala." + room.name()));
		} else {
			here = Component.translatable("gui.sab.mapa.fora");
		}

		fit(graphics, here, middle, 92, 1.6F, INK, true);

		if (!inside) {
			fit(graphics, Component.translatable("gui.sab.mapa.entrada", "580 70 528"), middle, 112, 1.6F, INK, true);
		}

		for (int kind = 0; kind < Cogs.COUNT; kind++) {
			int y = 146 + kind * 62;
			item(graphics, kind, LEGEND_X + 20, y + 16, 2.3F);
			fit(graphics, Component.translatable(ModItems.COGS.get(kind).getDescriptionId()), LEGEND_X + 44, y + 7, 1.55F, INK, false);
			fit(graphics, status(player, kind, inside), LEGEND_X + 44, y + 25, 1.4F, color(kind), false);
		}

		int y = 418;
		dashes(graphics, LEGEND_X + 4, y, RED, 9, 5, 4);
		fit(graphics, Component.translatable("gui.sab.mapa.caminho"), LEGEND_X + 52, y, 1.45F, INK, false);
		dashes(graphics, LEGEND_X + 4, y + 28, BLUE, 5, 6, 4);
		fit(graphics, Component.translatable("gui.sab.mapa.pecas"), LEGEND_X + 52, y + 28, 1.45F, INK, false);
		write(graphics, font, Component.literal("x"), LEGEND_X + 22, y + 55, 2.6F, RED, true);
		fit(graphics, Component.translatable("gui.sab.mapa.portao"), LEGEND_X + 52, y + 56, 1.45F, INK, false);
		arrow(graphics, LEGEND_X + 22, y + 84, 0, 1.5F, ME);
		fit(graphics, Component.translatable("gui.sab.mapa.voce"), LEGEND_X + 52, y + 84, 1.45F, INK, false);
		int friends = 0;

		for (CaveMap.Other other : state.others()) {
			if (friends < 2) {
				arrow(graphics, LEGEND_X + 22, y + 112 + friends * 26, 0, 1.5F, FRIEND);
				fit(graphics, Component.literal(other.name()), LEGEND_X + 52, y + 112 + friends++ * 26, 1.45F, INK, false);
			}
		}
	}

	private static boolean isFitted(int kind) {
		return (state.bits() >> kind & 1) != 0;
	}

	private static Component status(LocalPlayer player, int kind, boolean inside) {
		if (isFitted(kind)) {
			return Component.translatable("gui.sab.mapa.encaixada");
		}

		if (!state.carriers().get(kind).isEmpty()) {
			return Component.translatable("gui.sab.mapa.com", state.carriers().get(kind));
		}

		Vec3 spot = state.spots().get(kind);
		Component room = Component.translatable("gui.sab.mapa.sala." + CaveMap.nearest(spot.x, spot.z).name());
		return inside ? Component.translatable("gui.sab.mapa.lugar", room, Math.round(spot.distanceTo(player.position()))) : room;
	}

	private static int color(int kind) {
		return isFitted(kind) ? GREEN : state.carriers().get(kind).isEmpty() ? BLUE : FADED;
	}

	/** Engrenagens que faltam, os amigos e, por cima, o jogador. */
	private static void marks(GuiGraphicsExtractor graphics, float cog, float arrow, int ticks) {
		Minecraft client = Minecraft.getInstance();

		for (int kind = 0; kind < Cogs.COUNT; kind++) {
			if (!isFitted(kind) && state.carriers().get(kind).isEmpty()) {
				Vec3 spot = state.spots().get(kind);
				item(graphics, kind, sheetX(spot.x), sheetY(spot.z), cog);
			}
		}

		for (CaveMap.Other other : state.others()) {
			arrow(graphics, sheetX(other.at().x), sheetY(other.at().z), other.yaw(), arrow, FRIEND);
		}

		LocalPlayer player = client.player;

		if (isInCave(player)) {
			float beat = 1 + 0.12F * (float) Math.sin(ticks * 0.35);
			arrow(graphics, sheetX(player.getX()), sheetY(player.getZ()), player.getYRot(), arrow * beat, ME);
		}
	}

	private static void item(GuiGraphicsExtractor graphics, int kind, double x, double y, float size) {
		graphics.pose().pushMatrix();
		graphics.pose().translate((float) x, (float) y);
		graphics.pose().scale(size, size);
		graphics.item(new ItemStack(ModItems.COGS.get(kind)), -8, -8);
		graphics.pose().popMatrix();
	}

	/** A seta da textura aponta para cima, que no mapa é o norte; no jogo o norte é o giro de 180 graus. */
	static void arrow(GuiGraphicsExtractor graphics, double x, double y, float yaw, float size, Identifier picture) {
		graphics.pose().pushMatrix();
		graphics.pose().translate((float) x, (float) y);
		graphics.pose().rotate((float) Math.toRadians(yaw + 180));
		graphics.pose().scale(size, size);
		graphics.blit(picture, -8, -7, 8, 9, 0, 1, 0, 1);
		graphics.pose().popMatrix();
	}

	private static void dashes(GuiGraphicsExtractor graphics, int x, int y, int color, int on, int off, int thick) {
		for (int at = 0; at + on <= 38; at += on + off) {
			graphics.fill(x + at, y - thick / 2, x + at + on, y + thick - thick / 2, color);
		}
	}

	/** Escreve encolhendo o que não couber na legenda. */
	private void fit(GuiGraphicsExtractor graphics, Component text, double x, double y, float size, int color, boolean centered) {
		double room = centered ? LEGEND_WIDE - 8 : LEGEND_X + LEGEND_WIDE - 4 - x;
		write(graphics, font, text, x, y, (float) Math.min(size, room / font.width(text)), color, centered);
	}

	static void write(GuiGraphicsExtractor graphics, Font font, Component text, double x, double y, float size, int color, boolean centered) {
		graphics.pose().pushMatrix();
		graphics.pose().translate((float) x, (float) y);
		graphics.pose().scale(size, size);
		graphics.text(font, text, centered ? -font.width(text) / 2 : 0, -4, color, false);
		graphics.pose().popMatrix();
	}

	static void frame(GuiGraphicsExtractor graphics, int x0, int y0, int side) {
		graphics.fill(x0 - 3, y0 - 3, x0 + side + 3, y0 + side + 3, INK);
		graphics.fill(x0 - 2, y0 - 2, x0 + side + 2, y0 + side + 2, 0xFFD2A860);
		graphics.fill(x0 - 1, y0 - 1, x0 + side + 1, y0 + side + 1, INK);
	}

	/** O pedaço do mapa em volta do jogador, no canto de cima, à direita. */
	private static void hud(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();

		if (client.player == null || state == null || BossCutscene.active() || client.gui.screen() instanceof CaveMapScreen
				|| !CaveMap.isHolding(client.player) || !isInCave(client.player)) {
			return;
		}

		// com os dois mapas nas mãos, vale o da mão principal
		if (client.player.getMainHandItem().is(ModItems.KINGDOM_MAP)) {
			return;
		}

		float zoom = SMALL / (float) (SMALL_BLOCKS * PER_BLOCK);
		double half = SMALL_BLOCKS;
		double x = Math.clamp(sheetX(client.player.getX()), OFFSET + half, OFFSET + CaveMap.WIDE * PER_BLOCK - half);
		double y = Math.clamp(sheetY(client.player.getZ()), OFFSET + half, OFFSET + CaveMap.LONG * PER_BLOCK - half);
		int x0 = graphics.guiWidth() - SMALL - 8;
		int y0 = 8;
		frame(graphics, x0, y0, SMALL);
		graphics.blit(SHEET, x0, y0, x0 + SMALL, y0 + SMALL, (float) ((x - half) / SHEET_W), (float) ((x + half) / SHEET_W),
				(float) ((y - half) / SHEET_H), (float) ((y + half) / SHEET_H));
		graphics.enableScissor(x0, y0, x0 + SMALL, y0 + SMALL);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x0, y0);
		graphics.pose().scale(zoom, zoom);
		graphics.pose().translate((float) (half - x), (float) (half - y));
		marks(graphics, 1.5F, 1.25F, client.player.tickCount);
		graphics.pose().popMatrix();
		graphics.disableScissor();
		CaveMap.Room room = CaveMap.nearest(client.player.getX(), client.player.getZ());

		if (CaveMap.edge(room, client.player.getX(), client.player.getZ()) <= 0) {
			Component name = Component.translatable("gui.sab.mapa.sala." + room.name());
			graphics.text(client.font, name, x0 + (SMALL - client.font.width(name)) / 2, y0 + SMALL + 6, 0xFFFFF0C8);
		}
	}
}
