package com.steelandblood.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.BlanketEntity;

/** O cobertor em cima do jogador, com dois olhinhos espiando pela frente. */
public class BlanketRenderer extends EntityRenderer<BlanketEntity, BlanketRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/cobertor.png");
	private static final Identifier WHITE = Identifier.withDefaultNamespace("textures/block/snow.png");

	private static PartModel model;

	public static class State extends EntityRenderState {
		/** Onde o jogador está, relativo ao cobertor; nulo quando não se desenha. */
		Vec3 at;
		float yaw;
		float time;
		float fall;
		float lift;
		float height;
		float walk;
	}

	public BlanketRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(BlanketEntity entity, float partial) {
		return super.getBoundingBoxForCulling(entity, partial).inflate(3);
	}

	@Override
	public void extractRenderState(BlanketEntity entity, State state, float partial) {
		super.extractRenderState(entity, state, partial);
		Entity owner = entity.level().getEntity(entity.ownerId());

		if (owner == null || BedVeil.isUnder(owner)) {
			state.at = null;
			return;
		}

		// segue o jogador quadro a quadro, sem o atraso da rede
		state.at = owner.getPosition(partial).subtract(entity.getPosition(partial));
		state.yaw = owner.getViewYRot(partial);
		state.time = entity.tickCount + partial;
		state.fall = Math.min(1, state.time / BlanketEntity.FALL);
		state.lift = entity.liftProgress(partial);
		state.height = owner.getBbHeight() / 1.8F;
		state.walk = (float) Math.min(1, owner.position().subtract(owner.xOld, owner.position().y, owner.zOld).horizontalDistance() * 6);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.at == null) {
			return;
		}

		if (model == null) {
			model = new PartModel("/sab_boss/cobertor.bin.gz", List.of("fly", "on"));
		}

		// cai esticado, amassa ao bater na cabeça e volta
		float fall = state.fall * state.fall;
		float squash = state.time < BlanketEntity.FALL ? 1.15F : 1 - 0.16F * (float) (Math.exp(-(state.time - BlanketEntity.FALL) * 0.35) * Math.cos((state.time - BlanketEntity.FALL) * 0.9));
		float open = state.lift > 0 ? 0 : fall;
		float up = 2.4F * (1 - fall) + 2.2F * state.lift;
		float wide = 0.92F + 0.02F * (float) Math.sin(state.time * 0.9F) + 0.35F * (1 - fall) + 0.5F * state.lift;
		float tall = Math.max(0.06F, (state.lift > 0 ? 1 - state.lift : 0.15F + 0.85F * fall) * squash * state.height * 0.95F);
		float step = (float) Math.sin(state.time * 0.8F) * state.walk;
		PartModel m = model;
		float[] parts = m.pose(1, 0);
		int light = state.lightCoords;

		pose.pushPose();
		pose.translate(state.at.add(0, up + Math.abs(step) * 0.06, 0));
		pose.rotateDegrees(Axis.YP, -state.yaw + state.lift * 140);
		pose.rotateDegrees(Axis.ZP, step * 5);
		pose.rotateDegrees(Axis.XP, state.walk * 6);
		pose.scale(wide, tall, wide);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> m.emit(parts, ~0, entry, consumer, light, OverlayTexture.NO_OVERLAY, false));

		// espiando: a fresta e os olhos, que piscam
		if (open >= 1) {
			boolean blink = state.time % 46 < 3;
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (entry, consumer) -> {
				float z = 0.735F;
				quad(consumer, entry, -0.36F, 1.52F, 0.36F, 1.76F, z, 0xFF0B0814, light);

				if (!blink) {
					quad(consumer, entry, -0.22F, 1.57F, -0.09F, 1.71F, z + 0.004F, 0xFFF4F0E4, 0xF000F0);
					quad(consumer, entry, 0.09F, 1.57F, 0.22F, 1.71F, z + 0.004F, 0xFFF4F0E4, 0xF000F0);
				}
			});
		}

		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	private static void quad(com.mojang.blaze3d.vertex.VertexConsumer consumer, PoseStack.Pose pose, float x0, float y0, float x1,
			float y1, float z, int color, int light) {
		float[][] corners = { { x0, y1 }, { x0, y0 }, { x1, y0 }, { x1, y1 } };

		for (float[] c : corners) {
			consumer.addVertex(pose, c[0], c[1], z).setColor(color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(light).setNormal(pose, 0, 1, 0);
		}
	}
}
