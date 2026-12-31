package com.steelandblood.client;

import java.util.ArrayList;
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

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.CogMachineEntity;
import com.steelandblood.world.Cogs;

/** A máquina do portão: painel, engrenagens que se encaixam de verdade, corrente e a grade que sobe. */
public class CogMachineRenderer extends EntityRenderer<CogMachineEntity, CogMachineRenderer.State> {
	private static final Identifier TEXTURE = SteelAndBlood.id("textures/entity/maquina_portao.png");
	private static final Identifier GLOW = SteelAndBlood.id("textures/entity/maquina_portao_glow.png");
	private static final int PANEL = 1;
	private static final int GATE = 1 << 1;
	private static final int PULLEY = 1 << 6;
	private static final int LINK = 1 << 7;
	private static final double U = Cogs.UNIT;
	/** Distância das engrenagens até a parede e altura que a grade sobe, em unidades do modelo. */
	private static final double OUT = 11;
	private static final double RISE = 103;
	private static final double PULLEY_Y = 134;
	private static final double PULLEY_X = Cogs.PIN_X[4] - 2;
	private static final int[] TEETH = { 12, 8, 20, 12, 15 };

	private static PartModel model;
	private static float[] still;

	public static class State extends EntityRenderState {
		int bits;
		/** Quanto falta para cada peça encostar no pino, de 1 a 0. */
		final float[] away = new float[Cogs.COUNT];
		float turn;
		float up;
		float jam;
		int jamPin;
		int jamCog;
	}

	public CogMachineRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(CogMachineEntity machine, float partial) {
		return new AABB(machine.getX() - 12, machine.getY() - 1, machine.getZ() - 2, machine.getX() + 4, machine.getY() + 9, machine.getZ() + 2);
	}

	@Override
	public boolean shouldRender(CogMachineEntity machine, Frustum frustum, double x, double y, double z, float partial) {
		return frustum.isVisible(getBoundingBoxForCulling(machine, partial));
	}

	private static float smooth(float x) {
		float r = Math.clamp(x, 0F, 1F);
		return r * r * (3 - 2 * r);
	}

	@Override
	public void extractRenderState(CogMachineEntity machine, State state, float partial) {
		super.extractRenderState(machine, state, partial);
		state.bits = machine.bits();

		for (int kind = 0; kind < Cogs.COUNT; kind++) {
			state.away[kind] = 1 - smooth(machine.sinceFit(kind, partial) / 6);
		}

		float t = machine.isOpen() ? machine.sinceOpen(partial) / 20 : 0;
		// arranca, gira firme enquanto a grade sobe e depois fica girando devagar
		state.turn = t <= 0 ? 0 : t < 1 ? 35 * t * t : t < 5.5F ? 35 + 70 * (t - 1) : 350 + 24 * (t - 5.5F);
		state.up = machine.isOpen() ? smooth((t - 1.1F) / 2.6F) : 0;
		state.jam = machine.sinceJam(partial);
		state.jamPin = machine.jamPin();
		state.jamCog = machine.jamCog();
	}

	/** Ângulo de cada roda, com o dente de uma no vão da outra. */
	private static double[] angles(double first) {
		double[] out = new double[TEETH.length];
		out[0] = Math.toRadians(first);

		for (int i = 1; i < out.length; i++) {
			double way = Math.atan2(Cogs.PIN_Y[i] - Cogs.PIN_Y[i - 1], Cogs.PIN_X[i] - Cogs.PIN_X[i - 1]);
			double tooth = TEETH[i - 1] * (way - out[i - 1]) / (Math.PI * 2);
			out[i] = way + Math.PI - Math.PI * 2 / TEETH[i] * (0.5 - tooth);
		}

		return out;
	}

	private static void part(int groups, PoseStack pose, SubmitNodeCollector collector, int light, boolean glow) {
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE),
				(entry, consumer) -> model.emit(still, groups, entry, consumer, light, OverlayTexture.NO_OVERLAY, false));

		if (glow) {
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(GLOW),
					(entry, consumer) -> model.emit(still, groups, entry, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY, true));
		}
	}

	private static void cog(int groups, int pin, double angle, double out, PoseStack pose, SubmitNodeCollector collector, int light) {
		pose.pushPose();
		pose.translate(Cogs.PIN_X[pin] / U, Cogs.PIN_Y[pin] / U, (OUT + out) / U);
		pose.rotateDegrees(Axis.ZP, (float) Math.toDegrees(angle) - 90);
		CogLayer.emit(groups, pose, collector, light, OverlayTexture.NO_OVERLAY);
		pose.popPose();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (model == null) {
			model = new PartModel("/sab_boss/maquina_portao.bin.gz", List.of("parada"));
			still = model.pose(0, 0);
		}

		// a parede fica no escuro: um mínimo de luz para dar para ler a máquina
		int light = Math.max(state.lightCoords >> 20 & 15, 0) << 20 | Math.max(state.lightCoords & 0xFF, 0x90);
		boolean shaking = state.jam >= 0 && state.jam < 17;
		int lamps = Integer.bitCount(state.bits);
		pose.pushPose();
		// quem olha para a máquina olha para o sul
		pose.rotateDegrees(Axis.YP, 180);
		part(PANEL | ((1 << lamps) - 1) << 2, pose, collector, light, true);
		double[] turned = angles(90 + state.turn);
		cog(CogLayer.MOTOR, 0, turned[0] + (shaking ? Math.sin(state.jam * 3) * 0.05 : 0), 0, pose, collector, light);

		for (int pin = 1; pin < Cogs.PIN_COG.length; pin++) {
			int kind = Cogs.PIN_COG[pin];

			if ((state.bits >> kind & 1) != 0) {
				cog(1 << kind, pin, turned[pin], 30 * state.away[kind], pose, collector, light);
			}
		}

		if (shaking && state.jamPin > 0) {
			cog(1 << state.jamCog, state.jamPin, Math.PI / 2 + Math.sin(state.jam * 3) * 0.07, 4 + 26 * (1 - smooth(state.jam / 4)), pose, collector, light);
		}

		pose.pushPose();
		pose.translate(0, RISE * state.up / U, -1.0);
		part(GATE, pose, collector, light, false);
		pose.popPose();
		chain(state.up * RISE, pose, collector, light);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	/** Da última engrenagem até a roldana, por cima da parede e descendo no meio do vão. */
	private static void chain(double moved, PoseStack pose, SubmitNodeCollector collector, int light) {
		double[] x = { PULLEY_X, PULLEY_X, 0, 0 };
		double[] y = { Cogs.PIN_Y[4], PULLEY_Y, PULLEY_Y, 122 };
		List<PoseStack.Pose> links = new ArrayList<>();
		double along = 5 - moved % 10;
		int count = 0;

		for (int leg = 0; leg < 3; leg++) {
			double dx = x[leg + 1] - x[leg], dy = y[leg + 1] - y[leg], length = Math.hypot(dx, dy);

			for (; along < length; along += 5) {
				pose.pushPose();
				pose.translate((x[leg] + dx * along / length) / U, (y[leg] + dy * along / length) / U, 7.5 / U);
				pose.rotateDegrees(Axis.ZP, (float) Math.toDegrees(Math.atan2(dy, dx)) - 90);
				pose.rotateDegrees(Axis.YP, count++ % 2 * 90);
				links.add(pose.last().copy());
				pose.popPose();
			}

			along -= length;
		}

		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (entry, consumer) -> {
			for (PoseStack.Pose link : links) {
				model.emit(still, LINK, link, consumer, light, OverlayTexture.NO_OVERLAY, false);
			}
		});

		for (double at : new double[] { PULLEY_X, 0 }) {
			pose.pushPose();
			pose.translate(at / U, PULLEY_Y / U, 6 / U);
			pose.rotateDegrees(Axis.ZP, (float) (-moved * 10));
			part(PULLEY, pose, collector, light, false);
			pose.popPose();
		}
	}
}
