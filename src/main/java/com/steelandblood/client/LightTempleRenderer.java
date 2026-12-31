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
import net.minecraft.world.phys.AABB;

import com.steelandblood.entity.LightTempleEntity;
import com.steelandblood.world.LightPuzzle;

/** Espelhos, vidros, selos e a luz do Templo da Luz. */
public class LightTempleRenderer extends EntityRenderer<LightTempleEntity, LightTempleRenderer.State> {
	private static final int GOLD = 0xFFE2B03A;
	private static final int PALE = 0xFFEDEBF2;
	/** Luz branca, vermelha, azul e amarela. */
	private static final int[] LIGHT = { 0xFFFFF2B8, 0xFFFF4A38, 0xFF3FA2FF, 0xFFFFD21E };
	private static final int[] GLASS = { 0xB0FFFFFF, 0xB0E04038, 0xB03A7FE0, 0xB0F2C52E };
	private static final int[] GROUPS = { 0xFFE07A1E, 0xFF2AA79A, 0xFF8A3FB4 };
	/** Altura do meio dos espelhos e da luz. */
	private static final double HIGH = 2.15;
	private static final int CELL = LightPuzzle.CELL;

	public static class State extends EntityRenderState {
		LightPuzzle puzzle;
		int bits;
		LightPuzzle.Light light;
		final float[] angles = new float[16];
	}

	public LightTempleRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(LightTempleEntity temple, float partial) {
		int size = LightPuzzle.SIDE * CELL;
		return new AABB(temple.getX() - 4, temple.getY() - 1, temple.getZ() - 4, temple.getX() + size + 4, temple.getY() + 10,
				temple.getZ() + size + 4);
	}

	@Override
	public boolean shouldRender(LightTempleEntity temple, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z,
			float partial) {
		return frustum.isVisible(getBoundingBoxForCulling(temple, partial));
	}

	@Override
	public void extractRenderState(LightTempleEntity temple, State state, float partial) {
		super.extractRenderState(temple, state, partial);

		if (state.puzzle != temple.puzzle() || state.bits != temple.bits() || state.light == null) {
			state.puzzle = temple.puzzle();
			state.bits = temple.bits();
			state.light = state.puzzle.trace(state.bits);
		}

		for (int i = 0; i < state.puzzle.mirrors.length; i++) {
			float r = temple.turned(i, partial);
			r = r * r * (3 - 2 * r);
			state.angles[i] = (state.bits >> i & 1) != 0 ? -45 - 90 * (1 - r) : 45 - 90 * (1 - r);
		}
	}

	private static double at(double cell) {
		return (cell + 0.5) * CELL;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		LightPuzzle puzzle = state.puzzle;
		int light = Math.max(state.lightCoords >> 20 & 15, 12) << 20 | 0xB0;

		for (int i = 0; i < puzzle.mirrors.length; i++) {
			panel(pose, collector, puzzle.mirrors[i], state.angles[i], GOLD, 0xFF9FD4EE, light, false);
		}

		for (LightPuzzle.Spot spot : puzzle.splitters) {
			panel(pose, collector, spot, spot.extra() != 0 ? -45 : 45, PALE, 0x70F4FAFF, light, true);
		}

		for (LightPuzzle.Spot spot : puzzle.glasses) {
			panel(pose, collector, spot, puzzle.isAcross(spot) ? 90 : 0, GOLD, GLASS[spot.extra()], light, true);
		}

		// correntes no chão entre os espelhos ligados
		Flat.solid(pose, collector, (entry, consumer) -> {
			for (int i = 0; i < puzzle.linked.length; i++) {
				if (puzzle.linked[i] < 0) {
					continue;
				}

				LightPuzzle.Spot a = puzzle.mirrors[i], b = puzzle.mirrors[puzzle.linked[i]];
				int color = GROUPS[Math.max(0, puzzle.group(i))];
				double lane = 0.14 * (i % 3 - 1);
				strip(consumer, entry, at(a.x()), at(a.z()) + lane, at(b.x()) + lane, at(a.z()) + lane, color, light);
				strip(consumer, entry, at(b.x()) + lane, at(a.z()) + lane, at(b.x()) + lane, at(b.z()), color, light);
			}

			for (int i = 0; i < puzzle.seals.length; i++) {
				seal(consumer, entry, puzzle.seals[i], (state.light.seals() >> i & 1) != 0, light);
			}
		});
		List<LightPuzzle.Beam> beams = state.light.beams();
		float pulse = 0.09F + 0.012F * (float) Math.sin(state.ageInTicks * 0.3);
		Flat.solid(pose, collector, (entry, consumer) -> {
			for (LightPuzzle.Beam beam : beams) {
				beam(consumer, entry, beam, pulse, LIGHT[beam.color()]);
			}
		});
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(Flat.WHITE), (entry, consumer) -> {
			for (LightPuzzle.Beam beam : beams) {
				beam(consumer, entry, beam, pulse * 2.4F, LIGHT[beam.color()] & 0xFFFFFF | 0x50000000);
			}
		});
		super.submit(state, pose, collector, camera);
	}

	private static void strip(com.mojang.blaze3d.vertex.VertexConsumer consumer, PoseStack.Pose pose, double x0, double z0, double x1, double z1,
			int color, int light) {
		Flat.box(consumer, pose, Math.min(x0, x1) - 0.09, 0, Math.min(z0, z1) - 0.09, Math.max(x0, x1) + 0.09, 0.03, Math.max(z0, z1) + 0.09,
				color, light);
	}

	private static void beam(com.mojang.blaze3d.vertex.VertexConsumer consumer, PoseStack.Pose pose, LightPuzzle.Beam beam, double wide, int color) {
		double[] x = { edge(beam.x0()), edge(beam.x1()) };
		double[] z = { edge(beam.z0()), edge(beam.z1()) };
		Flat.box(consumer, pose, Math.min(x[0], x[1]) - wide, HIGH - wide, Math.min(z[0], z[1]) - wide, Math.max(x[0], x[1]) + wide, HIGH + wide,
				Math.max(z[0], z[1]) + wide, color, Flat.BRIGHT);
	}

	/** Fora do tabuleiro, a luz para na parede (ou sai da torre do sol). */
	private static double edge(int cell) {
		return cell < 0 ? -1.95 : cell >= LightPuzzle.SIDE ? LightPuzzle.SIDE * CELL + 1 : at(cell);
	}

	/** Moldura de pé no pedestal, com o vidro no meio. */
	private static void panel(PoseStack pose, SubmitNodeCollector collector, LightPuzzle.Spot spot, float angle, int frame, int glass, int light,
			boolean clear) {
		pose.pushPose();
		pose.translate(at(spot.x()), 1, at(spot.z()));
		Flat.solid(pose, collector, (entry, consumer) -> {
			Flat.box(consumer, entry, -0.45, 0, -0.45, 0.45, 0.14, 0.45, Flat.shade(frame, 0.8F), light);
			Flat.box(consumer, entry, -0.13, 0.14, -0.13, 0.13, 0.3, 0.13, Flat.shade(frame, 0.7F), light);
		});
		pose.rotateDegrees(Axis.YP, angle);
		Flat.solid(pose, collector, (entry, consumer) -> {
			Flat.box(consumer, entry, -1.35, 0.25, -0.12, 1.35, 0.45, 0.12, frame, light);
			Flat.box(consumer, entry, -1.35, 1.95, -0.12, 1.35, 2.15, 0.12, frame, light);
			Flat.box(consumer, entry, -1.35, 0.45, -0.12, -1.15, 1.95, 0.12, frame, light);
			Flat.box(consumer, entry, 1.15, 0.45, -0.12, 1.35, 1.95, 0.12, frame, light);

			if (!clear) {
				Flat.box(consumer, entry, -1.15, 0.45, -0.05, 1.15, 1.95, 0.05, glass, light);
				Flat.box(consumer, entry, -0.9, 1.45, -0.055, -0.3, 1.75, 0.055, 0xFFDDF3FC, light);
				Flat.box(consumer, entry, -0.9, 1.15, -0.055, -0.65, 1.4, 0.055, 0xFFDDF3FC, light);
			}
		});

		if (clear) {
			collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(Flat.WHITE), (entry, consumer) ->
					Flat.box(consumer, entry, -1.15, 0.45, -0.04, 1.15, 1.95, 0.04, glass, light));
		}

		pose.popPose();
	}

	/** Roda dourada na parede, acesa ou apagada. */
	private static void seal(com.mojang.blaze3d.vertex.VertexConsumer consumer, PoseStack.Pose pose, LightPuzzle.Seal seal, boolean lit, int light) {
		int color = LIGHT[seal.color()];
		boolean west = seal.dx() != 0;
		double middle = west ? at(seal.z()) : at(seal.x());

		for (int ring = 0; ring < 3; ring++) {
			double radius = new double[] { 1.75, 1.4, 0.8 }[ring];
			int tone = ring == 0 ? GOLD : ring == 1 ? lit ? color : Flat.shade(color, 0.45F) : lit ? 0xFFFFFFFF : 0xFF2A2622;
			int glow = lit && ring > 0 ? Flat.BRIGHT : light;
			double deep = -1.98 + 0.05 * (ring + 1);

			for (int i = 0; i < 12; i++) {
				double a = i * Math.PI / 6, b = (i + 1) * Math.PI / 6;
				double[][] p = { { 0, 0 }, { Math.cos(a) * radius, Math.sin(a) * radius }, { Math.cos(b) * radius, Math.sin(b) * radius },
						{ 0, 0 } };

				for (double[] v : p) {
					Flat.vertex(consumer, pose, west ? deep : middle + v[0], HIGH + v[1], west ? middle + v[0] : deep, tone, glow);
				}
			}
		}
	}
}
