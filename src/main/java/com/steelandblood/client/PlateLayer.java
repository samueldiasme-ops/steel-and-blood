package com.steelandblood.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;

/** As peças em relevo das armaduras: escotilha e garrafas do Escafandrista, bigorna e ombreiras da Bigorna Viva. */
public final class PlateLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/armaduras.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/armaduras_glow.png");
	private static final int DIVER_HEAD = 1;
	private static final int DIVER_BODY = 1 << 1;
	private static final int ANVIL_HEAD = 1 << 2;
	private static final int ANVIL_BODY = 1 << 3;
	private static final int ANVIL_RIGHT = 1 << 4;
	private static final int ANVIL_LEFT = 1 << 5;
	private static PartModel model;
	private static float[] still;

	public PlateLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		if (state.isInvisible) {
			return;
		}

		int overlay = state.hasRedOverlay ? OverlayTexture.pack(0.0F, true) : OverlayTexture.NO_OVERLAY;
		M body = getParentModel();

		if (state.headEquipment.is(ModItems.DIVER.helmet())) {
			part(DIVER_HEAD, body.head, 0, 24, pose, collector, light, overlay);
		} else if (state.headEquipment.is(ModItems.ANVIL.helmet())) {
			part(ANVIL_HEAD, body.head, 0, 24, pose, collector, light, overlay);
		}

		if (state.chestEquipment.is(ModItems.DIVER.chestplate())) {
			part(DIVER_BODY, body.body, 0, 24, pose, collector, light, overlay);
		} else if (state.chestEquipment.is(ModItems.ANVIL.chestplate())) {
			part(ANVIL_BODY, body.body, 0, 24, pose, collector, light, overlay);
			part(ANVIL_RIGHT, body.rightArm, -5, 22, pose, collector, light, overlay);
			part(ANVIL_LEFT, body.leftArm, 5, 22, pose, collector, light, overlay);
		}
	}

	/** Prende as peças na parte do corpo; x e y são onde a junta dela fica no desenho. */
	private void part(int groups, ModelPart bone, float x, float y, PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
		if (model == null) {
			model = new PartModel("/sab_boss/armaduras.bin.gz", List.of("parada"));
			still = model.pose(0, 0);
		}

		pose.pushPose();
		getParentModel().root().translateAndRotate(pose);
		bone.translateAndRotate(pose);
		pose.rotateDegrees(Axis.XP, 180);
		pose.translate(-x / 16, -y / 16, 0);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> model.emit(still, groups, entry, consumer, light, overlay, false));

		// olhos e fornalha acesos mesmo no escuro
		if (groups >= ANVIL_HEAD) {
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
					(entry, consumer) -> model.emit(still, groups, entry, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY, true));
		}

		pose.popPose();
	}
}
