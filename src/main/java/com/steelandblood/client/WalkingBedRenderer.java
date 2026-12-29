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
import com.steelandblood.entity.BedAnim;
import com.steelandblood.entity.WalkingBedEntity;

public class WalkingBedRenderer extends EntityRenderer<WalkingBedEntity, WalkingBedRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/cama.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/cama_glow.png");
	private static final Identifier BLANKET = SteelAndBlood.id("textures/entity/cobertor.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final int ALL = ~0;
	/** O manto de retalhos nas costas dele. */
	private static final int CAPE = 1 << 1;
	/** Porta, luz, fogo e cinza da morte: não escurecem com o corpo. */
	private static final int SCENE = 1 << 2;

	private static final float[] EMBER = { 1, 0.52F, 0.26F };
	private static final float[] COAL = { 0.2F, 0.16F, 0.17F };

	private static PartModel body;
	private static PartModel blanket;

	public static class State extends EntityRenderState {
		BedAnim anim = BedAnim.SLEEP;
		float time;
		float yaw;
		boolean hurt;
		boolean bare;
		/** Sombra de onde ele vai cair, relativa ao chefe; nula quando não há. */
		Vec3 shadow;
		float shadowSize;
		/** Cobertor no ar e em cima do jogador. */
		Vec3 flying;
		float flight;
		Vec3 covered;
	}

	public WalkingBedRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 2.0F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(WalkingBedEntity boss, float partial) {
		return super.getBoundingBoxForCulling(boss, partial).inflate(24);
	}

	@Override
	public void extractRenderState(WalkingBedEntity boss, State state, float partial) {
		super.extractRenderState(boss, state, partial);
		state.anim = boss.anim();
		float t = boss.animTime(partial);
		state.time = t;
		state.yaw = boss.getViewYRot(partial);
		state.hurt = boss.hurtTime > 0 && boss.anim() != BedAnim.DEATH;
		// é sempre noite ali: um pouco de luz própria para ele não virar um borrão
		int glow = boss.anim().isCutscene(t) ? 13 : 11;
		state.lightCoords = state.lightCoords & ~0xFF | Math.max(glow, state.lightCoords >> 4 & 15) << 4;
		Vec3 position = boss.getPosition(partial);
		state.shadow = null;

		if (state.anim == BedAnim.JUMP && t >= 2 && t < BedAnim.JUMP_LAND) {
			state.shadow = boss.land().subtract(position);
			state.shadowSize = Math.min(1, t / 12) * 4.4F;
		}

		state.flying = null;
		float flight = (t - BedAnim.BLANKET_THROW) / (BedAnim.BLANKET_LAND - BedAnim.BLANKET_THROW);

		if (state.anim == BedAnim.BLANKET && flight >= 0 && flight < 1.15F) {
			float r = Math.min(1, flight);
			Vec3 hand = new Vec3(-1, 2.8, 3.4).yRot(-state.yaw * (float) Math.PI / 180);
			state.flight = r;
			state.flying = hand.lerp(boss.land().subtract(position).add(0, 0.8, 0), r).add(0, 2.2 * 4 * r * (1 - r) * 0.5, 0);
		}

		Entity victim = boss.coveredId() == 0 ? null : boss.level().getEntity(boss.coveredId());
		state.covered = victim == null || BedVeil.isUnder(victim) ? null : victim.getPosition(partial).subtract(position);
		state.bare = victim != null || state.flying != null;
	}

	private static List<String> blanketAnims() {
		return List.of("fly", "on");
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (body == null) {
			body = new PartModel("/sab_boss/cama.bin.gz", BedAnim.FILES);
			blanket = new PartModel("/sab_boss/cobertor.bin.gz", blanketAnims());
		}

		PartModel model = body;
		float[] parts = model.pose(state.anim.ordinal(), state.time);
		int overlay = OverlayTexture.pack(0.0F, state.hurt);
		int groups = (state.bare ? ALL & ~CAPE : ALL) & ~SCENE;
		boolean dying = state.anim == BedAnim.DEATH;
		int color = dying ? burnt(state.time) : -1;

		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> model.emit(parts, groups, entry, consumer, state.lightCoords, overlay, false, color));
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
				(entry, consumer) -> model.emit(parts, groups, entry, consumer, FULL_BRIGHT, overlay, true, color));

		if (dying) {
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
					(entry, consumer) -> model.emit(parts, SCENE, entry, consumer, state.lightCoords, overlay, false));
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
					(entry, consumer) -> model.emit(parts, SCENE, entry, consumer, FULL_BRIGHT, overlay, true));
		}

		pose.popPose();

		if (state.shadow != null) {
			Puddle.submit(pose, collector, state.shadow, state.shadowSize, 0, false);
		}

		if (state.flying != null) {
			float size = 0.7F + 0.9F * state.flight;
			pose.pushPose();
			pose.translate(state.flying);
			pose.rotateDegrees(Axis.YP, state.time * 9);
			pose.rotateDegrees(Axis.XP, 70 * (1 - state.flight));
			pose.scale(size, size, size);
			cloth(pose, collector, 0, state.lightCoords);
			pose.popPose();
		}

		if (state.covered != null) {
			float sway = 1 + 0.03F * (float) Math.sin(state.time * 1.2F);
			pose.pushPose();
			pose.translate(state.covered);
			pose.scale(sway, 1 / sway, sway);
			cloth(pose, collector, 1, state.lightCoords);
			pose.popPose();
		}

		super.submit(state, pose, collector, camera);
	}

	/** Cor do corpo na morte: vira brasa e depois carvão. */
	private static int burnt(float t) {
		float hot = smooth((t - BedAnim.DEATH_FIRE) / 10);
		float coal = smooth((t - BedAnim.DEATH_FIRE - 10) / 32);
		int color = 0xFF;

		for (int i = 0; i < 3; i++) {
			float value = (1 + (EMBER[i] - 1) * hot) * (1 - coal) + COAL[i] * coal;
			color = color << 8 | Math.round(255 * value);
		}

		return color;
	}

	private static float smooth(float x) {
		float u = Math.clamp(x, 0.0F, 1.0F);
		return u * u * (3 - 2 * u);
	}

	private static void cloth(PoseStack pose, SubmitNodeCollector collector, int anim, int light) {
		PartModel model = blanket;
		float[] parts = model.pose(anim, 0);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(BLANKET),
				(entry, consumer) -> model.emit(parts, ALL, entry, consumer, light, OverlayTexture.NO_OVERLAY, false));
	}
}
