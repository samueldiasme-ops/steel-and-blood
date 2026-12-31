package com.steelandblood.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.TailorEntity;
import com.steelandblood.item.HatItem;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.Atelier;

/** O que as duas telas de troca têm em comum: o quadro de 320 por 180, o preço, os balões e os bonecos. */
abstract class AtelierScreen extends Screen {
	static final int WIDTH = 320;
	static final int HEIGHT = 180;
	static final int CREAM = 0xFFFFF0C8;
	static final int GOLD = 0xFFFFDC6E;
	static final int BROWN = 0xFF3C2212;

	final TailorEntity tailor;
	private final Identifier background;
	int left;
	int top;
	int ticks;

	AtelierScreen(Component title, TailorEntity tailor, String background) {
		super(title);
		this.tailor = tailor;
		this.background = SteelAndBlood.id("textures/gui/atelie/" + background + ".png");
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(Atelier.Open.TYPE, (open, context) -> context.client().execute(() -> {
			Minecraft client = context.client();

			if (client.level != null && client.level.getEntity(open.entity()) instanceof TailorEntity tailor) {
				client.gui.setScreen(open.kind() == TailorEntity.RACK ? new RackScreen(tailor) : new SewingScreen(tailor));
			}
		}));
	}

	@Override
	protected void init() {
		left = (width - WIDTH) / 2;
		top = (height - HEIGHT) / 2;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void tick() {
		ticks++;

		if (minecraft.player == null || !minecraft.player.isAlive() || tailor.isRemoved() || tailor.distanceTo(minecraft.player) > 9) {
			onClose();
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.blit(background, left, top, left + WIDTH, top + HEIGHT, 0, 1, 0, 1);
		graphics.centeredText(font, title, left + WIDTH / 2, top + 6, CREAM);
	}

	boolean canPay() {
		return minecraft.player != null && (minecraft.player.hasInfiniteMaterials() || Atelier.blankets(minecraft.player) > 0);
	}

	void trade(HatItem hat) {
		ClientPlayNetworking.send(new Atelier.Trade(tailor.getId(), ModItems.HATS.indexOf(hat)));
	}

	void sound(SoundEvent event, float pitch, float volume) {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(event), pitch, volume));
	}

	boolean over(double x, double y, int x0, int y0, int x1, int y1) {
		return x >= left + x0 && x < left + x1 && y >= top + y0 && y < top + y1;
	}

	/** Caixa de cantos cortados, com borda. */
	void panel(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int fill, int edge) {
		graphics.fill(left + x0 + 1, top + y0, left + x1 - 1, top + y1, edge);
		graphics.fill(left + x0, top + y0 + 1, left + x1, top + y1 - 1, edge);
		graphics.fill(left + x0 + 1, top + y0 + 1, left + x1 - 1, top + y1 - 1, fill);
	}

	/** O cobertor, o nome dele e quantos o jogador tem. */
	void price(GuiGraphicsExtractor graphics, int x, int y) {
		int have = Atelier.blankets(minecraft.player);
		boolean free = minecraft.player.hasInfiniteMaterials();
		graphics.item(new ItemStack(ModItems.PATCHWORK_BLANKET), left + x, top + y);
		graphics.text(font, Component.translatable("gui.sab.atelie.preco"), left + x + 20, top + y, CREAM);
		graphics.text(font, free ? Component.translatable("gui.sab.atelie.criativo") : Component.translatable("gui.sab.atelie.tem", have),
				left + x + 20, top + y + 10, have > 0 || free ? 0xFFA8E68C : 0xFFFF8A7A);
	}

	/** Balão de fala, com o rabicho apontando para um lado. */
	void bubble(GuiGraphicsExtractor graphics, Component text, int x, int y, boolean tailRight) {
		int wide = font.width(text) + 10;
		int x0 = tailRight ? x - wide : x;

		for (int i = 0; i < 6; i++) {
			// o rabicho sai do lado, na altura do meio do balão
			int at = tailRight ? x - 1 + i : x - i;
			graphics.fill(left + at, top + y + 5 + i / 2, left + at + 1, top + y + 11 - i / 2, BROWN);
		}

		panel(graphics, x0, y, x0 + wide, y + 15, 0xFFFCF4DE, BROWN);
		graphics.text(font, text, left + x0 + 5, top + y + 4, BROWN, false);
	}

	/** O próprio jogador, com o chapéu escolhido na cabeça. */
	void preview(GuiGraphicsExtractor graphics, ItemStack hat, int x0, int y0, int x1, int y1, float size, float down, float turn) {
		EntityRenderState state = minecraft.getEntityRenderDispatcher().extractEntity(minecraft.player, 1);

		if (state instanceof AvatarRenderState avatar) {
			avatar.bodyRot = 180 + turn;
			avatar.yRot = turn * 0.3F;
			avatar.xRot = 0;
			avatar.isCrouching = false;
			avatar.isPassenger = false;
			avatar.hasRedOverlay = false;
			avatar.walkAnimationSpeed = 0;
			avatar.pose = net.minecraft.world.entity.Pose.STANDING;
			HatLayer.wear(avatar, hat);
		}

		clean(state);
		graphics.entity(state, size, new Vector3f(0, 0.9F + down, 0), new Quaternionf().rotateZ((float) Math.PI), null,
				left + x0, top + y0, left + x1, top + y1);
	}

	/** O boneco de quem faz a troca, em cima da tela. */
	void figure(GuiGraphicsExtractor graphics, int anim, float time, float turn, float spin, float tilt, int x0, int y0, int x1, int y1, float size,
			float up) {
		TailorRenderer.State state = new TailorRenderer.State();
		state.entityType = tailor.getType();
		state.kind = tailor.kind();
		state.anim = anim;
		state.time = time;
		state.yaw = 180 + turn;
		state.spin = spin;
		state.ageInTicks = ticks;
		clean(state);
		graphics.entity(state, size, new Vector3f(0, up, 0), new Quaternionf().rotateZ((float) Math.PI).rotateX(tilt), null, left + x0, top + y0,
				left + x1, top + y1);
	}

	private static void clean(EntityRenderState state) {
		state.lightCoords = 0xF000F0;
		state.shadowPieces.clear();
		state.outlineColor = 0;
		state.nameTag = null;
	}
}
