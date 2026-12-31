package com.steelandblood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.HenchmanEntity;

/** Os três capangas, com o nome e a barrinha de vida em cima, e a linha do Anzol. */
public class HenchmanRenderer extends EntityRenderer<HenchmanEntity, HenchmanRenderer.State> {
	private static final PartModel[] MODELS = new PartModel[3];

	public static class State extends EntityRenderState {
		int kind;
		int anim;
		int before;
		float time;
		float beforeTime;
		float yaw;
		boolean hurt;
		Component name;
		float health;
		Vec3 line;
		Vec3 tip;
	}

	public HenchmanRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.45F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(HenchmanEntity mob, float partial) {
		return super.getBoundingBoxForCulling(mob, partial).inflate(mob.line() == null ? 3 : 20);
	}

	@Override
	public void extractRenderState(HenchmanEntity mob, State state, float partial) {
		super.extractRenderState(mob, state, partial);
		state.kind = mob.kind();
		state.anim = mob.animId();
		state.time = mob.animTime(partial);
		state.before = mob.previousAnim();
		state.beforeTime = mob.previousTime();
		state.yaw = mob.getViewYRot(partial);
		state.hurt = mob.hurtTime > 0 && mob.isAlive();
		boolean shown = mob.isAlive() && !mob.isAway() && state.anim != HenchmanEntity.DIG && !(state.anim == HenchmanEntity.RISE && state.time < 8);
		state.name = shown ? mob.getDisplayName() : null;
		state.health = Math.clamp(mob.getHealth() / mob.getMaxHealth(), 0, 1);
		Vec3 line = mob.line();
		state.line = line == null ? null : line.subtract(mob.getPosition(partial));

		if (line != null) {
			state.tip = mob.ahead(1.45, 1.75).subtract(mob.position()).add(0, 1.3, 0);
		}

		state.nameTag = null;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		int kind = state.kind;

		if (MODELS[kind] == null) {
			MODELS[kind] = new PartModel("/sab_boss/" + HenchmanEntity.MODELS[kind] + ".bin.gz", HenchmanEntity.files(kind));
		}

		int last = HenchmanEntity.files(kind).size() - 1;
		int anim = Math.min(state.anim, last);
		boolean cut = anim == HenchmanEntity.DEATH || anim == HenchmanEntity.RISE || anim >= HenchmanEntity.DIG
				|| state.before >= HenchmanEntity.DIG || state.before == HenchmanEntity.DEATH || kind == HenchmanEntity.RAKE && anim == HenchmanEntity.STRIKE;
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		CastleRenderer.draw(MODELS[kind], HenchmanEntity.MODELS[kind], anim, state.time, cut ? -1 : Math.min(state.before, last), state.beforeTime,
				cut ? 0 : Math.max(0, 1 - state.time / 3), ~0, pose, collector, state.lightCoords, OverlayTexture.pack(0.0F, state.hurt));
		pose.popPose();

		if (state.line != null) {
			Vec3 tip = state.tip;
			Vec3 end = state.line;
			Flat.solid(pose, collector, (entry, consumer) -> {
				Vec3 at = tip;

				for (int i = 1; i <= 10; i++) {
					double r = i / 10.0;
					Vec3 next = tip.lerp(end, r).add(0, Math.sin(Math.PI * r) * 0.35, 0);
					Flat.rope(consumer, entry, at, next, 0.025, 0xFFF6F2E8, Flat.BRIGHT);
					at = next;
				}

				Flat.box(consumer, entry, end.x - 0.035, end.y - 0.18, end.z - 0.035, end.x + 0.035, end.y + 0.06, end.z + 0.035, 0xFFB9BEC8, Flat.BRIGHT);
				Flat.box(consumer, entry, end.x - 0.035, end.y - 0.22, end.z - 0.035, end.x + 0.15, end.y - 0.15, end.z + 0.035, 0xFFB9BEC8, Flat.BRIGHT);
				Flat.box(consumer, entry, end.x + 0.09, end.y - 0.22, end.z - 0.035, end.x + 0.15, end.y - 0.06, end.z + 0.035, 0xFFB9BEC8, Flat.BRIGHT);
			});
		}

		if (state.name != null) {
			label(state, pose, collector, camera);
		}

		super.submit(state, pose, collector, camera);
	}

	/** Nome e barrinha, sempre virados para quem olha. */
	private void label(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		Font font = getFont();
		pose.pushPose();
		pose.translate(0, state.kind == HenchmanEntity.HOOK ? 2.55 : 2.5, 0);
		pose.mulPose(new org.joml.Matrix4f().rotation(camera.orientation));
		float health = state.health;
		Flat.solid(pose, collector, (entry, consumer) -> {
			Flat.rect(consumer, entry, -0.54, -0.07, 0.54, 0.07, 0, 0xFF140C0A);
			Flat.rect(consumer, entry, -0.5, -0.035, 0.5, 0.035, 0.005, 0xFF4A1E1E);

			if (health > 0) {
				Flat.rect(consumer, entry, -0.5, -0.035, -0.5 + health, 0.035, 0.01, 0xFFE83838);
			}
		});
		pose.translate(0, 0.32, 0);
		pose.scale(0.025F, -0.025F, 0.025F);
		collector.order(1).submitText(pose, -font.width(state.name) / 2F, 0, state.name.getVisualOrderText(), true, Font.DisplayMode.NORMAL,
				Flat.BRIGHT, 0xFFFFFFFF, 0, 0);
		pose.popPose();
	}
}
