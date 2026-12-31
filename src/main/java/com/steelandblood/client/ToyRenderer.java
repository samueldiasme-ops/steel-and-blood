package com.steelandblood.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.ToyEntity;
import com.steelandblood.world.ToyTower;

/** Almofadas, balanços, palhaço de mola, peças do móbile, bailarina e manivela. */
public class ToyRenderer extends EntityRenderer<ToyEntity, ToyRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/mobile_do_berco.png");
	private static final int CUSHION = 0;
	private static final int ARM = 1 << 4;
	private static final int HUB = 1 << 5;
	private static final int PLANK = 6;
	private static final int ROPE = 1 << 8;
	private static final int LINK = 1 << 9;
	private static final int CLOWN = 1 << 10;
	private static final int COIL = 1 << 11;
	/** Estrela, lua, planeta, estrela, lua. */
	private static final int[] HANGING = { 1 << 12, 1 << 13, 1 << 14, 1 << 12, 1 << 13 };
	private static final int DANCER = 1 << 15;
	private static final int CRANK = 1 << 16;
	private static final int ROD = 1 << 17;
	private static final int DOMINO = 18;
	private static final float U = 17.8F;
	/** Altura dos braços do móbile, contada do chão da torre. */
	private static final double BEAM = 39;

	private static PartModel model;
	private static float[] still;

	public static class State extends EntityRenderState {
		int kind;
		int index;
		double angle;
		double sway;
		double height;
		float launch;
		float turns;
		double time;
		double arm;
		float fall;
		float wake;
		float wide;
	}

	public ToyRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(ToyEntity toy, float partial) {
		return toy.getBoundingBox().inflate(9, 13, 9);
	}

	@Override
	public boolean shouldRender(ToyEntity toy, Frustum frustum, double x, double y, double z, float partial) {
		return frustum.isVisible(getBoundingBoxForCulling(toy, partial));
	}

	@Override
	public void extractRenderState(ToyEntity toy, State state, float partial) {
		super.extractRenderState(toy, state, partial);
		// a peça é desenhada onde estava no tick passado mais um pedaço, como todo o resto
		double time = toy.level().getGameTime() - 1 + (double) partial;
		state.kind = toy.kind();
		state.index = toy.index();
		state.time = time;
		state.angle = toy.angle(time);
		state.sway = toy.sway(time);
		state.height = toy.getBbHeight();
		state.launch = toy.sinceLaunch(partial);
		state.turns = toy.turns(partial);
		state.arm = toy.arm(time);
		state.fall = toy.sinceFall(partial);
		state.wake = toy.sinceWake(partial);
		state.wide = toy.wide();
	}

	private static void part(int groups, PoseStack pose, SubmitNodeCollector collector, int light) {
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> model.emit(still, groups, entry, consumer, light, OverlayTexture.NO_OVERLAY, false));
	}

	/** Corda esticada entre dois pontos. */
	private static void rope(Vec3 from, Vec3 to, PoseStack pose, SubmitNodeCollector collector, int light) {
		Vec3 way = to.subtract(from);
		pose.pushPose();
		pose.translate(from);
		pose.rotateDegrees(Axis.YP, (float) Math.toDegrees(Math.atan2(way.x, way.z)));
		pose.rotateDegrees(Axis.XP, (float) Math.toDegrees(Math.atan2(way.horizontalDistance(), way.y)));
		pose.scale(1, (float) way.length() * U, 1);
		part(ROPE, pose, collector, light);
		pose.popPose();
	}

	private static float smooth(float x) {
		float r = Math.clamp(x, 0F, 1F);
		return r * r * (3 - 2 * r);
	}

	/** Emperrada, a manivela dá dois trancos; na terceira ela solta e gira cada vez mais rápido. */
	private static float crank(float t) {
		if (t < 0) {
			return 0;
		}

		float stuck = 16 * (bump(t, 8, 9) + 1.5F * bump(t, 22, 10));
		float loose = Math.clamp(t - 38, 0F, 32F);
		// chega aos 9 graus por tick da canção
		return stuck + 9 * loose * loose / 64;
	}

	private static float bump(float t, float at, float length) {
		return t > at && t < at + length ? (float) Math.sin((t - at) / length * Math.PI) : 0;
	}

	/** Dominó: bate no seguinte, espera ele cair e deita; no fim se levanta. */
	private static float tilt(int high, float t) {
		float lean = high >= 5 || high <= 2 ? 90 : (float) Math.toDegrees(Math.asin(2.0 / high));
		float first = Math.min(lean, 90 * (t / 9) * (t / 9));
		float then = lean + (90 - lean) * smooth((t - 16) / 6);
		return Math.max(first, t > 16 ? then : 0) * (1 - smooth((t - 68) / 13));
	}

	/** Pula, passa um pouco do ponto, balança e volta para a caixa. */
	private static float jump(float t) {
		if (t > 70) {
			return 0;
		}

		float up = 5.6F * (float) (1 - Math.exp(-t * 0.55) * Math.cos(t * 0.75));
		float back = Math.clamp((t - 40) / 28, 0F, 1F);
		return Math.max(0, up * (1 - back * back * (3 - 2 * back)));
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new PartModel("/sab_boss/mobile_do_berco.bin.gz", List.of("parada"));
			still = model.pose(0, 0);
		}

		// brinquedo é feito para ser visto: um mínimo de luz mesmo na noite do bioma
		int light = Math.max(state.lightCoords >> 20 & 15, 0) << 20 | Math.max(state.lightCoords & 0xFF, 0x80);
		pose.pushPose();
		pose.translate(0, state.height, 0);

		switch (state.kind) {
			case ToyEntity.CUSHION -> {
				part(1 << CUSHION + state.index, pose, collector, light);
				pose.translate(-Math.cos(state.angle) * ToyEntity.RING, 0, -Math.sin(state.angle) * ToyEntity.RING);
				pose.rotateDegrees(Axis.YP, (float) -Math.toDegrees(state.angle));
				part(state.index == 0 ? ARM | HUB : ARM, pose, collector, light);
			}
			case ToyEntity.SWING -> {
				float size = state.wide / 4;
				pose.pushPose();
				pose.scale(size, 1, size);
				part(1 << PLANK + state.index, pose, collector, light);
				pose.popPose();

				for (int side = -1; side <= 1; side += 2) {
					for (int end = -1; end <= 1; end += 2) {
						rope(new Vec3(side * 30 / U * size, 0, end * 21.5 / U * size), new Vec3(-state.sway + side * 1.5, 8, end * 0.35), pose, collector, light);
					}
				}
			}
			case ToyEntity.CLOWN -> {
				float rise = jump(state.launch);
				float neck = rise - 45 / U;

				if (neck > 0) {
					int rings = 15;

					for (int i = 0; i < rings; i++) {
						pose.pushPose();
						pose.translate(0, neck * (i + 0.2F) / rings, 0);
						part(COIL, pose, collector, light);
						pose.popPose();
					}
				}

				pose.translate(0, rise + 0.02F, 0);
				pose.rotateDegrees(Axis.YP, 180);
				pose.rotateDegrees(Axis.ZP, rise > 0.1F ? (float) Math.sin(state.launch * 0.5) * 5 : 0);
				part(CLOWN, pose, collector, light);
			}
			case ToyEntity.MOBILE -> {
				double up = ToyTower.origin().getY() + BEAM - state.y - state.height;
				Vec3 knot = new Vec3(0, 3.4, 0);
				float size = state.wide / 5;

				for (int i = 0; i < 3; i++) {
					double a = Math.toRadians(60 + i * 120);
					rope(new Vec3(Math.cos(a) * 2.1 * size, -0.1, Math.sin(a) * 2.1 * size), knot, pose, collector, light);
				}

				for (double y = 3.4; y < up - 0.2; y += 9 / U) {
					pose.pushPose();
					pose.translate(0, y, 0);
					part(LINK, pose, collector, light);
					pose.popPose();
				}

				// o braço listrado, do meio da torre até em cima da peça
				pose.pushPose();
				pose.translate(-Math.cos(state.arm) * ToyEntity.ARM, up + 0.5, -Math.sin(state.arm) * ToyEntity.ARM);
				pose.rotateDegrees(Axis.YP, (float) -Math.toDegrees(state.arm));
				part(ROD, pose, collector, light);
				pose.popPose();
				pose.scale(size, 1, size);
				pose.rotateDegrees(Axis.YP, (float) Math.sin(state.time * 0.03 + state.index * 2) * 5 + state.index * 72);
				part(HANGING[state.index], pose, collector, light);
			}
			case ToyEntity.DOMINO -> {
				if (state.fall >= 0) {
					pose.translate(1, 0, 0);
					pose.rotateDegrees(Axis.ZP, -tilt(state.index + 1, state.fall));
					pose.translate(-1, 0, 0);
					part(1 << DOMINO + state.index, pose, collector, light);
				}
			}
			default -> {
				Vec3 rest = ToyEntity.rest(state.kind, 0);
				float awake = state.wake;
				float turn = crank(awake) + state.turns * 9 + ToyScene.twitch();
				// a bailarina dorme dentro da caixa e sobe girando
				float rise = smooth((awake - 48) / 26);
				float spin = awake < 0 ? 0 : 500 * smooth((awake - 48) / 40);
				int stage = awake > 40 ? 0xF000F0 : light;
				pose.pushPose();
				pose.translate(-rest.x, 36 - rest.y, -1 - rest.z);
				pose.translate(0, -2.75F * (1 - rise) + Math.abs((float) Math.sin(state.turns * 0.157)) * 0.06F, 0);
				pose.rotateDegrees(Axis.YP, spin + state.turns * 7);
				part(DANCER, pose, collector, stage);
				pose.popPose();
				pose.translate(3.0 - rest.x, 34.2 - rest.y, -1.5 - rest.z);
				pose.rotateDegrees(Axis.XP, turn);
				part(CRANK, pose, collector, light);
			}
		}

		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
