package com.steelandblood.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.HatItem;

/** O chapéu ou boné na cabeça do jogador, no lugar do desenho do capacete. */
public final class HatLayer<M extends HumanoidModel<AvatarRenderState>> extends RenderLayer<AvatarRenderState, M> {
	private static final RenderStateDataKey<Integer> HAT = RenderStateDataKey.create(() -> "sab chapéu");
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/chapeus.png");
	/** O modelo foi desenhado com 17,8 unidades por bloco; a cabeça do jogador usa 16. */
	private static final float SIZE = 17.8F / 16 * 1.02F;
	private static PartModel model;

	public HatLayer(RenderLayerParent<AvatarRenderState, M> parent) {
		super(parent);
	}

	/** Troca o capacete pelo chapéu, só no desenho. */
	public static void wear(AvatarRenderState state, ItemStack hat) {
		boolean worn = hat.getItem() instanceof HatItem;
		state.setData(HAT, worn ? ((HatItem) hat.getItem()).model() : -1);

		if (worn) {
			state.headEquipment = ItemStack.EMPTY;
			state.headItem.clear();
			state.wornHeadType = null;
		}
	}

	static PartModel model() {
		if (model == null) {
			model = new PartModel("/sab_boss/chapeus.bin.gz", List.of("palha", "explorador", "guardasol", "balde", "retalhos", "b_retalhos",
					"b_trena", "b_nuca", "b_helice", "b_patinho"));
		}

		return model;
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		int hat = state.getDataOrDefault(HAT, -1);

		if (hat < 0 || state.isInvisible) {
			return;
		}

		PartModel hats = model();
		float[] parts = hats.pose(hat, state.ageInTicks % 16);
		pose.pushPose();
		getParentModel().root().translateAndRotate(pose);
		getParentModel().head.translateAndRotate(pose);
		pose.scale(SIZE, SIZE, SIZE);
		pose.rotateDegrees(Axis.XP, 180);
		pose.translate(0, -24 / 17.8, 0);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (entry, consumer) -> hats.emit(parts, ~0, entry, consumer, light,
				state.hasRedOverlay ? OverlayTexture.pack(0.0F, true) : OverlayTexture.NO_OVERLAY, false));
		pose.popPose();
	}
}
