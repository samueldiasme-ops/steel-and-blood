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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.BathEntity;
import com.steelandblood.world.DuckBath;

/** As peças da banheira: volantes, sabonete, tampa, botão, redemoinho, jatos de água e o tentáculo. */
public class BathRenderer extends EntityRenderer<BathEntity, BathRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/banheira.png");
	static final int BODY = 1;
	static final int HEAD = 1 << 1;
	static final int BEAK = 1 << 2;
	static final int WING_RIGHT = 1 << 3;
	static final int WING_LEFT = 1 << 4;
	static final int LIDS = 1 << 5;
	private static final int WHEEL = 6;
	private static final int STAND = 1 << 9;
	private static final int SOAP = 1 << 10;
	private static final int PLUG = 1 << 11;
	private static final int ARM = 1 << 12;
	private static final int ARM_HURT = 1 << 13;
	private static final int BUTTON = 1 << 14;
	private static final int COLD = 1 << 15;
	private static final int FOAM = 1 << 16;
	private static final int JET = 1 << 17;
	private static final int LINK = 1 << 18;

	private static PartModel model;
	private static float[] still;

	public static class State extends EntityRenderState {
		int kind;
		int index;
		int state;
		float since;
		float turns;
		double time;
		double drop;
		Vec3 holder;
	}

	public BathRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(BathEntity piece, float partial) {
		return switch (piece.kind()) {
			case BathEntity.JET -> piece.getBoundingBox().inflate(3, 18, 3);
			case BathEntity.TENTACLE -> piece.getBoundingBox().inflate(9, 14, 5);
			case BathEntity.DRAIN -> piece.getBoundingBox().inflate(9, 2, 9);
			default -> piece.getBoundingBox().inflate(4, 10, 4);
		};
	}

	@Override
	public boolean shouldRender(BathEntity piece, Frustum frustum, double x, double y, double z, float partial) {
		return frustum.isVisible(getBoundingBoxForCulling(piece, partial));
	}

	@Override
	public void extractRenderState(BathEntity piece, State state, float partial) {
		super.extractRenderState(piece, state, partial);
		state.kind = piece.kind();
		state.index = piece.index();
		state.state = piece.state();
		state.since = piece.since(partial);
		state.turns = piece.turns(partial);
		state.time = piece.level().getGameTime() + (double) partial;
		// quanto falta do bico da torneira até a água
		state.drop = piece.getY() - DuckBath.origin().getY() - piece.surface(state.time);
		Entity holder = piece.holder();
		state.holder = holder == null ? null : holder.getPosition(partial).subtract(piece.getPosition(partial));
	}

	static int bright(int light) {
		// coisa de banheiro é clara mesmo debaixo da tempestade
		return Math.max(light >> 20 & 15, 0) << 20 | Math.max(light & 0xFF, 0x90);
	}

	static void part(int groups, PoseStack pose, SubmitNodeCollector collector, int light) {
		if (model == null) {
			model = new PartModel("/sab_boss/banheira.bin.gz", List.of("parada"));
			still = model.pose(0, 0);
		}

		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> model.emit(still, groups, entry, consumer, light, OverlayTexture.NO_OVERLAY, false));
	}

	private static float smooth(float x) {
		float r = Math.clamp(x, 0F, 1F);
		return r * r * (3 - 2 * r);
	}

	/** Volante emperrado: dois trancos. */
	private static float jam(State state) {
		return state.state == BathEntity.STUCK && state.since < 12 ? (float) Math.sin(state.since * 1.6) * 11 * (1 - state.since / 12) : 0;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		int light = bright(state.lightCoords);
		pose.pushPose();

		switch (state.kind) {
			case BathEntity.VALVE, BathEntity.TAP -> {
				boolean onSoap = state.kind == BathEntity.VALVE && state.index == DuckBath.YELLOW;

				if (onSoap) {
					// sem gelo, o sabonete inteiro gira no lugar da válvula
					pose.rotateDegrees(Axis.YP, 90);
				} else {
					// as da beirada olham para dentro da banheira
					pose.rotateDegrees(Axis.YP, 90);
				}

				part(STAND, pose, collector, light);
				pose.translate(0, 1.5, 0.55);
				pose.rotateDegrees(Axis.ZP, state.turns * -216 + jam(state));
				part(state.kind == BathEntity.TAP ? COLD : 1 << WHEEL + state.index, pose, collector, light);
			}
			case BathEntity.SOAP -> {
				pose.translate(0, 0.5, 0);
				pose.rotateDegrees(Axis.YP, state.turns * 360);
				part(SOAP, pose, collector, light);
			}
			case BathEntity.PLUG -> plug(state, pose, collector, light);
			case BathEntity.BUTTON -> {
				float up = state.state == 0 ? 0 : 9 * smooth((state.since - 14) / 26);
				float in = state.state == 0 ? 0 : 0.5F * smooth(state.since / 3);
				pose.translate(0, 1.5 + up + Math.sin(state.time * 0.1) * 0.05, -in);
				part(BUTTON, pose, collector, light);

				for (int side = -1; side <= 1; side += 2) {
					for (double y = 1.5; y < 9.4 - up; y += 0.42) {
						pose.pushPose();
						pose.translate(side * 1.1, y, -0.4);
						part(LINK, pose, collector, light);
						pose.popPose();
					}
				}
			}
			case BathEntity.DRAIN -> {
				if (state.state == 1) {
					float grow = smooth(state.since / 25);

					for (int arm = 0; arm < 4; arm++) {
						for (int k = 0; k < 9; k++) {
							double angle = arm * Math.PI / 2 + k * 0.42 - state.time * 0.16;
							double wide = (1.2 + k * 0.86) * grow;
							float size = (0.35F + 0.07F * k) * grow;
							pose.pushPose();
							pose.translate(Math.cos(angle) * wide, 0.02 - 0.5 / (1 + wide), Math.sin(angle) * wide);
							pose.rotateDegrees(Axis.YP, (float) (k * 50 + state.time * 6));
							pose.scale(size, size * 0.6F, size);
							part(FOAM, pose, collector, light);
							pose.popPose();
						}
					}
				}
			}
			case BathEntity.JET -> jet(state, pose, collector, light);
			case BathEntity.TENTACLE -> tentacle(state, pose, collector, light);
			default -> {
			}
		}

		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	private static void plug(State state, PoseStack pose, SubmitNodeCollector collector, int light) {
		if (state.state == BathEntity.CARRIED && state.holder != null) {
			pose.translate(state.holder.x, state.holder.y + 2.25, state.holder.z);
			pose.rotateDegrees(Axis.YP, (float) state.time * 4);
			part(PLUG, pose, collector, light);
			return;
		}

		if (state.state == BathEntity.PLACED) {
			pose.translate(0, 0.25, 0);
			pose.scale(1.5F, 1, 1.5F);
			part(PLUG, pose, collector, light);
			return;
		}

		// no gancho, pendurada pela corrente
		pose.translate(0, 1.2, 0);
		pose.rotateDegrees(Axis.ZP, (float) Math.sin(state.time * 0.07) * 4);

		for (double y = 0.9; y < 1.9; y += 0.42) {
			pose.pushPose();
			pose.translate(0, y, 0);
			part(LINK, pose, collector, light);
			pose.popPose();
		}

		pose.rotateDegrees(Axis.XP, 6);
		part(PLUG, pose, collector, light);
	}

	private static void jet(State state, PoseStack pose, SubmitNodeCollector collector, int light) {
		if (state.drop <= 0.2 || state.state == 0 && state.since > 9) {
			return;
		}

		// a água desce do bico ao abrir e termina de cair ao fechar
		double head = state.state == 1 ? 0 : state.since * 1.6;
		double tail = state.state == 1 ? Math.min(state.drop, state.since * 1.6) : state.drop;
		boolean shower = state.index == 1;

		for (int k = 0; k < (shower ? 9 : 1); k++) {
			double x = shower ? Math.cos(k * 0.7) * (k == 8 ? 0 : 2.3) : 0, z = shower ? Math.sin(k * 0.7) * (k == 8 ? 0 : 2.3) : 0;

			for (double y = head; y < tail; y++) {
				float wide = (shower ? 0.34F : 1.25F) * (1 + 0.14F * (float) Math.sin(y * 1.7 - state.time * 1.9 + k));
				float high = (float) Math.min(1, tail - y);
				pose.pushPose();
				pose.translate(x, -y - high, z);
				pose.scale(wide, high, wide);
				part(JET, pose, collector, Math.max(light, 0xB0));
				pose.popPose();
			}
		}
	}

	private static Vec3 bend(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double u) {
		double v = 1 - u;
		return a.scale(v * v * v).add(b.scale(3 * v * v * u)).add(c.scale(3 * v * u * u)).add(d.scale(u * u * u));
	}

	/** Sai do lago por fora da banheira, passa por cima e agarra a válvula. */
	private static void tentacle(State state, PoseStack pose, SubmitNodeCollector collector, int light) {
		float out = state.state == BathEntity.GRABBING ? smooth(state.since / 14) : state.state == BathEntity.LEAVING ? 1 - smooth(state.since / 16) : 0;

		if (out <= 0) {
			return;
		}

		double t = state.time;
		double low = -17 * (1 - out);
		// cada golpe faz ele encolher e ficar vermelho por um instante
		float hurt = state.turns % 1;
		boolean red = hurt > 0.02F && hurt < 0.98F;
		double grip = state.state == BathEntity.GRABBING ? t * -0.12 : 0;
		Vec3 a = new Vec3(-5.5, -13, 1.2), b = new Vec3(-7.5, 9 + low, 1.6), c = new Vec3(-1.5, 11.5 + low + (red ? 1.5 : 0), 0.6);
		Vec3 d = new Vec3(0.9, 1.6 + low + Math.sin(grip) * 0.9 + (red ? 1 : 0), Math.cos(grip) * 0.9);
		int count = 44;
		Vec3 last = a;

		for (int i = 1; i <= count; i++) {
			double u = i / (double) count;
			Vec3 at = bend(a, b, c, d, u).add(Math.sin(t * 0.13 + u * 8) * 0.3 * u, 0, Math.cos(t * 0.11 + u * 7) * 0.35 * u);
			Vec3 way = at.subtract(last);
			float wide = (float) (1.25 * (1 - u * 0.68));
			pose.pushPose();
			pose.translate(last);
			pose.rotateDegrees(Axis.YP, (float) Math.toDegrees(Math.atan2(way.x, way.z)));
			pose.rotateDegrees(Axis.XP, (float) Math.toDegrees(Math.atan2(way.horizontalDistance(), way.y)));
			pose.scale(wide, (float) way.length() * 1.25F, wide);
			part(red ? ARM_HURT : ARM, pose, collector, light);
			pose.popPose();
			last = at;
		}
	}
}
