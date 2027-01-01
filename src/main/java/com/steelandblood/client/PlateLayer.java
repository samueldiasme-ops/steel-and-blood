package com.steelandblood.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;

/**
 * As armaduras do mod, esculpidas em 3D. Cada conjunto tem um modelo com oito grupos de peças, e cada grupo
 * acompanha uma parte do corpo. O desenho plano do jogo fica vazio (equipment/*.json sem camadas).
 */
public final class PlateLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	private static final int HEAD = 1;
	private static final int BODY = 1 << 1;
	private static final int RIGHT_ARM = 1 << 2;
	private static final int LEFT_ARM = 1 << 3;
	private static final int RIGHT_LEG = 1 << 4;
	private static final int LEFT_LEG = 1 << 5;
	private static final int RIGHT_BOOT = 1 << 6;
	private static final int LEFT_BOOT = 1 << 7;

	/** O modelo e as texturas de um conjunto. */
	private record Plates(PartModel model, float[] still, Identifier texture, Identifier glow) {
		static Plates load(String name) {
			PartModel model = new PartModel("/sab_armadura/" + name + ".bin.gz", List.of("parada"));
			return new Plates(model, model.pose(0, 0), SteelAndBlood.id("textures/entity/armadura/" + name + ".png"),
					SteelAndBlood.id("textures/entity/armadura/" + name + "_glow.png"));
		}
	}

	private static final Map<Item, String> NAMES = new HashMap<>();
	private static final Map<String, Plates> PLATES = new HashMap<>();

	static {
		name("jade", ModItems.JADE);
		name("archer", ModItems.ARCHER);
		name("knight", ModItems.KNIGHT);
		name("reaper", ModItems.REAPER);
		name("diver", ModItems.DIVER);
		name("anvil", ModItems.ANVIL);
	}

	public PlateLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	private static void name(String name, ModItems.ArmorSet set) {
		set.pieces().forEach(piece -> NAMES.put(piece, name));
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		if (state.isBaby) {
			return;
		}

		M body = getParentModel();
		int overlay = state.hasRedOverlay ? OverlayTexture.pack(0.0F, true) : OverlayTexture.NO_OVERLAY;
		piece(state.headEquipment, pose, collector, light, overlay, HEAD, body.head, 0, 24);
		piece(state.chestEquipment, pose, collector, light, overlay, BODY, body.body, 0, 24);
		piece(state.chestEquipment, pose, collector, light, overlay, RIGHT_ARM, body.rightArm, -5, 22);
		piece(state.chestEquipment, pose, collector, light, overlay, LEFT_ARM, body.leftArm, 5, 22);
		piece(state.legsEquipment, pose, collector, light, overlay, RIGHT_LEG, body.rightLeg, -1.9F, 12);
		piece(state.legsEquipment, pose, collector, light, overlay, LEFT_LEG, body.leftLeg, 1.9F, 12);
		piece(state.feetEquipment, pose, collector, light, overlay, RIGHT_BOOT, body.rightLeg, -1.9F, 12);
		piece(state.feetEquipment, pose, collector, light, overlay, LEFT_BOOT, body.leftLeg, 1.9F, 12);
	}

	/** Prende o grupo na parte do corpo; x e y são onde a junta dela fica no desenho. */
	private void piece(ItemStack stack, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int group,
			ModelPart bone, float x, float y) {
		String name = NAMES.get(stack.getItem());

		if (name == null) {
			return;
		}

		Plates plates = PLATES.computeIfAbsent(name, Plates::load);
		RenderType type = stack.hasFoil() ? RenderTypes.armorCutoutNoCullGlint(plates.texture) : RenderTypes.entityCutout(plates.texture);
		pose.pushPose();
		getParentModel().root().translateAndRotate(pose);
		bone.translateAndRotate(pose);
		pose.rotateDegrees(Axis.XP, 180);
		pose.translate(-x / 16, -y / 16, 0);
		collector.submitCustomGeometry(pose, type,
				(entry, consumer) -> plates.model.emit(plates.still, group, entry, consumer, light, overlay, false));
		// olhos, cristais e brasas acesos mesmo no escuro
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(plates.glow),
				(entry, consumer) -> plates.model.emit(plates.still, group, entry, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY, true));
		pose.popPose();
	}
}
