package com.steelandblood.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.Cogs;

/** A engrenagem nas costas do jogador e o corpo dele, que se dobra conforme o peso. */
public final class CogLayer<M extends HumanoidModel<AvatarRenderState>> extends RenderLayer<AvatarRenderState, M> {
	private static final RenderStateDataKey<Integer> COG = RenderStateDataKey.create(() -> "sab engrenagem");
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/engrenagens.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/engrenagens_glow.png");
	/** O modelo usa 17,8 unidades por bloco; o jogador usa 16. */
	private static final float SIZE = 17.8F / 16;
	static final int MOTOR = 1 << 4;
	private static final int STRAPS = 1 << 5;
	/** Raio de cada engrenagem, até o meio dos dentes, em unidades do modelo. */
	static final float[] RADIUS = { 6.4F, 9.6F, 12, 16 };
	static final float[] THICK = { 3.2F, 3.6F, 4.2F, 5 };
	private static final float[] HEIGHT = { 17.4F, 17.2F, 17.2F, 18.4F };
	private static final float[] LEAN = { 4, 11, 24, 37 };
	private static final float[] STRIDE = { 0.95F, 0.88F, 0.72F, 0.55F };

	private static PartModel model;
	private static float[] still;

	public CogLayer(RenderLayerParent<AvatarRenderState, M> parent) {
		super(parent);
	}

	public static void carry(AvatarRenderState state, Player player) {
		int kind = player == null ? -1 : Cogs.carried(player);
		state.setData(COG, kind);

		if (kind >= 0) {
			state.showCape = false;
		}
	}

	static void emit(int groups, PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
		if (model == null) {
			model = new PartModel("/sab_boss/engrenagens.bin.gz", List.of("parada"));
			still = model.pose(0, 0);
		}

		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> model.emit(still, groups, entry, consumer, light, overlay, false));

		// só a de jade tem pedras que brilham
		if ((groups & 1 << Cogs.JADE) != 0) {
			collector.submitCustomGeometry(pose, RenderTypes.eyes(GLOW),
					(entry, consumer) -> model.emit(still, groups, entry, consumer, light, OverlayTexture.NO_OVERLAY, true));
		}
	}

	/** Inclina o corpo a partir da cintura e leva os braços até a engrenagem. */
	public static void bend(HumanoidModel<?> body, HumanoidRenderState human) {
		if (!(human instanceof AvatarRenderState state)) {
			return;
		}

		int kind = state.getDataOrDefault(COG, -1);

		if (kind < 0 || state.swimAmount > 0 || state.isFallFlying) {
			return;
		}

		float swing = Mth.cos(state.walkAnimationPos * 0.6662F) * Math.min(1, state.walkAnimationSpeed);
		float shake = kind == Cogs.BRASS ? Mth.sin(state.ageInTicks * 2.6F) * 0.012F : 0;
		float lean = LEAN[kind] * Mth.DEG_TO_RAD + (kind == Cogs.BRASS ? 0.035F * Math.abs(swing) : 0);
		float roll = swing * new float[] { 0.02F, 0.035F, 0.06F, 0.09F }[kind] + shake;

		if (!state.isCrouching) {
			float down = 12 - 12 * Mth.cos(lean);
			float ahead = -12 * Mth.sin(lean);
			body.body.xRot = lean;
			body.body.zRot = roll;
			body.body.y = down;
			body.body.z = ahead;
			body.head.y = down;
			body.head.z = ahead;
			body.rightArm.y = down + 2 * Mth.cos(lean);
			body.rightArm.z = ahead + 2 * Mth.sin(lean);
			body.leftArm.y = body.rightArm.y;
			body.leftArm.z = body.rightArm.z;
		} else {
			lean = body.body.xRot;
		}

		body.rightLeg.xRot *= STRIDE[kind];
		body.leftLeg.xRot *= STRIDE[kind];

		switch (kind) {
			case Cogs.IRON -> body.leftArm.setRotation(lean - 0.84F + swing * 0.05F, 0, 0.42F);
			case Cogs.JADE -> {
				body.rightArm.setRotation(lean - 0.8F + swing * 0.07F, 0, -0.42F);
				body.leftArm.setRotation(lean - 0.8F - swing * 0.07F, 0, 0.42F);
			}
			case Cogs.COPPER -> {
				body.rightArm.setRotation(lean + 0.59F + swing * 0.07F, 0, 0.52F);
				body.leftArm.setRotation(lean + 0.59F - swing * 0.07F, 0, -0.52F);
			}
			default -> {
				body.rightArm.setRotation(lean - 3.42F + shake * 2, 0, -0.14F);
				body.leftArm.setRotation(lean - 3.42F - shake * 2, 0, 0.14F);
			}
		}
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		int kind = state.getDataOrDefault(COG, -1);

		if (kind < 0 || state.isInvisible) {
			return;
		}

		int overlay = state.hasRedOverlay ? OverlayTexture.pack(0.0F, true) : OverlayTexture.NO_OVERLAY;
		pose.pushPose();
		getParentModel().root().translateAndRotate(pose);
		getParentModel().body.translateAndRotate(pose);
		pose.scale(SIZE, SIZE, SIZE);
		pose.rotateDegrees(Axis.XP, 180);
		emit(STRAPS, pose, collector, light, overlay);
		pose.translate(0, (HEIGHT[kind] - 24) / 17.8F, -(3.3F + THICK[kind] / 2) / 17.8F);
		emit(1 << kind, pose, collector, light, overlay);
		pose.popPose();
	}

	/** Ícone do que está nas costas, ao lado da barra de itens. */
	static void hud(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();

		if (client.player == null || BossCutscene.active()) {
			return;
		}

		int kind = Cogs.carried(client.player);

		if (kind < 0) {
			return;
		}

		int x = graphics.guiWidth() / 2 + 98;
		int y = graphics.guiHeight() - 23;
		graphics.fill(x, y, x + 22, y + 22, 0xA0000000);
		graphics.fill(x + 1, y + 1, x + 21, y + 21, 0x60E2B84A);
		graphics.item(new ItemStack(ModItems.COGS.get(kind)), x + 3, y + 3);
	}
}
