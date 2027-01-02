package com.steelandblood.client;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.joml.Vector3f;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.LastAppleEntity;
import com.steelandblood.world.OakShape;

/** A Última Maçã, montada com as texturas do próprio carvalho do jogo: dormindo, não dá para separar de uma árvore. */
final class LastAppleRenderer extends EntityRenderer<LastAppleEntity, LastAppleRenderer.State> {
	private static final Identifier LOG = Identifier.withDefaultNamespace("block/oak_log");
	private static final Identifier LOG_TOP = Identifier.withDefaultNamespace("block/oak_log_top");
	private static final Identifier LEAVES = Identifier.withDefaultNamespace("block/oak_leaves");
	private static final Identifier SNOW = Identifier.withDefaultNamespace("block/snow");
	private static final Identifier FACE = SteelAndBlood.id("textures/entity/ultima_maca.png");
	private static final Identifier FACE_GLOW = SteelAndBlood.id("textures/entity/ultima_maca_glow.png");
	private static final float PX = 1 / 16F;
	private static final int FACES = 5;
	/** Medidas da pose: quanto subiu, pernas abertas, passo, inclinações, braços, tremor, maçã e giro do corpo. */
	private static final int RISE = 0, SPREAD = 1, STEP = 2, LEAN = 3, TILT = 4, LEFT = 5, RIGHT = 9, ARMS = 13, JITTER = 14, APPLE = 15, TWIST = 16;
	private static final int PARTS = 17;
	private static final Set<Long> FILLED = new HashSet<>();

	private static long key(int x, int y, int z) {
		return (x + 8L) << 16 | (y + 8L) << 8 | z + 8L;
	}

	static {
		for (OakShape.Cell cell : OakShape.CELLS) {
			FILLED.add(key(cell.x(), cell.y(), cell.z()));
		}
	}

	private final ItemModelResolver items;

	static class State extends EntityRenderState {
		final float[] pose = new float[PARTS];
		final ItemStackRenderState apple = new ItemStackRenderState();
		int anim;
		float time;
		float yaw;
		int face;
		boolean hurt;
		boolean hasApple;
		int green;
		boolean ring;
	}

	LastAppleRenderer(EntityRendererProvider.Context context) {
		super(context);
		items = context.getItemModelResolver();
		atlas = context.getAtlas(AtlasIds.BLOCKS);
		shadowRadius = 0;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(LastAppleEntity mob, float partial) {
		return super.getBoundingBoxForCulling(mob, partial).inflate(3.5, 5, 3.5);
	}

	@Override
	public void extractRenderState(LastAppleEntity mob, State state, float partial) {
		super.extractRenderState(mob, state, partial);
		float dying = mob.deathTime > 0 ? mob.deathTime + partial : 0;
		int before = mob.previousAnim();
		float beforeTime = mob.previousTime();
		state.anim = mob.animId();
		state.time = mob.animTime(partial);

		if (dying > 0) {
			before = state.anim;
			beforeTime = state.time - dying;
			state.anim = LastAppleEntity.DEATH;
			state.time = dying;
		}

		float length = state.anim == LastAppleEntity.DEATH ? 8 : 5;
		float blend = state.anim == LastAppleEntity.SLEEP ? 0 : 1 - Math.min(1, state.time / length);
		float[] now = pose(state.anim, state.time);

		if (blend > 0) {
			float[] old = pose(before, beforeTime);
			blend = blend * blend * (3 - 2 * blend);

			for (int i = 0; i < PARTS; i++) {
				now[i] += (old[i] - now[i]) * blend;
			}
		}

		System.arraycopy(now, 0, state.pose, 0, PARTS);
		state.yaw = mob.getViewYRot(partial);
		state.hurt = mob.hurtTime > 0 || mob.deathTime > 0 && mob.deathTime < 8;
		state.face = face(state.anim, state.time, mob.tickCount);
		state.green = mob.level().getBiome(mob.blockPosition()).value().getFoliageColor();
		state.hasApple = dying < LastAppleEntity.APPLE_FALLS;
		state.ring = state.anim == LastAppleEntity.SHAKE && state.time < LastAppleEntity.SNOWS + 2 * LastAppleEntity.SNOW_EVERY;
		items.updateForNonLiving(state.apple, new ItemStack(Items.GOLDEN_APPLE), ItemDisplayContext.FIXED, mob);
	}

	// ---------- pose

	private static float ease(float from, float to, float time) {
		float u = Math.clamp((time - from) / (to - from), 0.0F, 1.0F);
		return u * u * (3 - 2 * u);
	}

	private static void arm(float[] p, int at, float shoulder, float out, float elbow, float bend) {
		p[at] = shoulder;
		p[at + 1] = out;
		p[at + 2] = elbow;
		p[at + 3] = bend;
	}

	private static float[] pose(int anim, float t) {
		float[] p = new float[PARTS];

		if (anim == LastAppleEntity.SLEEP) {
			return p;
		}

		p[RISE] = 11;
		p[SPREAD] = 1;
		p[ARMS] = 1;
		float breath = Mth.sin(t * 0.11F);
		arm(p, LEFT, -8 + 3 * breath, 42 + 3 * breath, -30, -6);
		arm(p, RIGHT, -8 - 3 * breath, 42 + 3 * breath, -30, -6);
		p[TILT] = 1.2F * breath;
		p[APPLE] = 7 * Mth.sin(t * 0.16F);

		switch (anim) {
			case LastAppleEntity.WAKE -> {
				float up = ease(9, 20, t);
				float open = ease(13, 24, t);
				p[RISE] = 11 * up;
				p[SPREAD] = up;
				p[ARMS] = open;
				float flung = ease(15, 21, t) * (1 - ease(23, 30, t));
				arm(p, LEFT, -8 - 30 * flung, 42 + 62 * flung, -30, 30 * flung);
				arm(p, RIGHT, -8 - 30 * flung, 42 + 62 * flung, -30, 30 * flung);
				p[LEAN] = -9 * flung;
				p[JITTER] = 3.2F * (1 - ease(6, 22, t));
				p[APPLE] = 16 * Mth.sin(t * 0.7F) * (1 - t / 34);
			}
			case LastAppleEntity.ROOT -> rooted(p, t, 4, 24);
			case LastAppleEntity.WALK -> {
				float s = Mth.sin(t * Mth.TWO_PI / 28);
				p[STEP] = 24 * s;
				p[TILT] = 4.5F * s;
				p[LEAN] = 4;
				p[LEFT] = 20 * s;
				p[RIGHT] = -20 * s;
				p[APPLE] = 14 * Mth.sin(t * Mth.TWO_PI / 28 - 0.9F);
			}
			case LastAppleEntity.SWING -> {
				// o corpo gira para trás, para e solta o braço de uma vez
				float back = ease(0, 9, t) * (1 - ease(13, 17, t));
				float through = ease(13, 17, t) * (1 - ease(21, 33, t));
				p[TWIST] = 52 * back - 62 * through;
				p[TILT] = -7 * back + 6 * through;
				p[LEAN] = -4 * back + 9 * through;
				float up = ease(0, 8, t) * (1 - ease(22, 33, t));
				p[RIGHT] += -6 * up;
				p[RIGHT + 1] += 44 * up;
				p[RIGHT + 2] += 24 * up;
				p[LEFT] += 22 * up;
				p[APPLE] = 24 * through - 12 * back;
			}
			case LastAppleEntity.SHAKE -> {
				float warn = ease(0, 8, t) * (1 - ease(44, 54, t));
				float wild = ease(0, 16, t) * (1 - ease(42, 52, t));
				arm(p, LEFT, -8 * (1 - warn), 42 + 88 * warn, -30 * (1 - warn), 22 * warn);
				arm(p, RIGHT, -8 * (1 - warn), 42 + 88 * warn, -30 * (1 - warn), 22 * warn);
				p[JITTER] = 4.5F * wild;
				p[APPLE] = 20 * Mth.sin(t * 0.9F) * wild;
			}
			case LastAppleEntity.DEATH -> {
				rooted(p, t, 24, 42);
				float hit = (1 - ease(4, 20, t));
				p[LEAN] += -7 * hit;
				p[JITTER] = 2 * (1 - ease(0, 12, t));
				p[APPLE] = 14 * Mth.sin(t * 0.5F) * (1 - ease(10, 34, t));
			}
			default -> {
			}
		}

		return p;
	}

	/** Recolhe os braços e desce até o tronco encostar no chão. */
	private static void rooted(float[] p, float t, float from, float to) {
		float down = ease(from, to, t);
		float in = ease(from - 6, to - 6, t);

		for (int i : new int[] { LEFT, RIGHT }) {
			for (int k = 0; k < 4; k++) {
				p[i + k] *= 1 - in;
			}
		}

		p[ARMS] = 1 - in;
		p[RISE] = 11 * (1 - down);
		p[SPREAD] = 1 - down;
		p[TILT] *= 1 - down;
		p[APPLE] *= 1 - down;
	}

	/** 0 sem rosto, 1 meio aberto, 2 bravo, 3 boca aberta, 4 olhos fechados. */
	private static int face(int anim, float t, int age) {
		return switch (anim) {
			case LastAppleEntity.SLEEP -> 0;
			case LastAppleEntity.WAKE -> t < 5 ? 0 : t < 9 ? 1 : t < 15 || t > 25 ? 2 : 3;
			case LastAppleEntity.SWING -> t > 11 && t < 22 ? 3 : 2;
			case LastAppleEntity.SHAKE -> t > 12 && t < 46 ? 3 : 2;
			case LastAppleEntity.ROOT -> t < 8 ? 1 : t < 20 ? 4 : 0;
			case LastAppleEntity.DEATH -> t < 8 ? 3 : t < 18 ? 1 : t < 36 ? 4 : 0;
			default -> age % 83 < 3 ? 1 : 2;
		};
	}

	// ---------- desenho

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float[] p = state.pose;
		int light = state.lightCoords;
		int overlay = OverlayTexture.pack(0.0F, state.hurt);
		float shiver = p[JITTER] * Mth.sin(state.time * 2.7F);
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);

		if (p[RISE] > 0.1F) {
			for (int i = 0; i < 4; i++) {
				int x = (i & 1) == 0 ? -1 : 1;
				int z = i < 2 ? 1 : -1;
				pose.pushPose();
				pose.translate(x * 5 * PX, (p[RISE] + 0.3F) * PX, z * 5 * PX);
				pose.rotateDegrees(Axis.XP, z * -28 * p[SPREAD] + p[STEP] * (i == 0 || i == 3 ? 1 : -1));
				pose.rotateDegrees(Axis.ZP, x * 28 * p[SPREAD]);
				beam(pose, collector, 13, 0, light, overlay);
				pose.popPose();
			}
		}

		pose.translate(0, p[RISE] * PX, 0);
		pose.rotateDegrees(Axis.YP, p[TWIST]);
		pose.rotateDegrees(Axis.XP, p[LEAN] + shiver * 0.4F);
		pose.rotateDegrees(Axis.ZP, p[TILT] + shiver);
		trunk(pose, collector, p[RISE] < 0.5F, light, overlay);

		if (state.face > 0) {
			face(pose, collector, FACE, state.face, light, overlay);
			face(pose, collector, FACE_GLOW, state.face, 0xF000F0, OverlayTexture.NO_OVERLAY);
		}

		crown(pose, collector, state.green, light, overlay);

		if (state.hasApple) {
			pose.pushPose();
			pose.translate(LastAppleEntity.APPLE.x, 3, LastAppleEntity.APPLE.z);
			pose.rotateDegrees(Axis.ZP, p[APPLE]);
			pose.translate(0, -0.42F, 0);
			pose.rotateDegrees(Axis.YP, 12);
			pose.scale(0.95F, 0.95F, 0.95F);
			state.apple.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
			pose.popPose();
		}

		if (p[ARMS] > 0.02F) {
			arm(pose, collector, p, RIGHT, 1, state.green, light, overlay);
			arm(pose, collector, p, LEFT, -1, state.green, light, overlay);
		}

		pose.popPose();

		if (state.ring) {
			Rings.dots(pose, collector, Vec3.ZERO, (float) LastAppleEntity.SNOW_RADIUS, state.time * 2, 0xFFBFE6FF);
		}

		if (state.anim == LastAppleEntity.SHAKE) {
			clumps(pose, collector, 46, LastAppleEntity.SNOWS - 9, 0.68F, state.time, light);
		} else if (state.anim == LastAppleEntity.WAKE) {
			clumps(pose, collector, 14, 1, 0.4F, state.time, light);
		}

		super.submit(state, pose, collector, camera);
	}

	private static void arm(PoseStack pose, SubmitNodeCollector collector, float[] p, int at, int side, int green, int light, int overlay) {
		float out = p[ARMS];
		pose.pushPose();
		pose.translate(side * (3 + 6 * out) * PX, 2.35F, 0);
		pose.rotateDegrees(Axis.XP, p[at]);
		pose.rotateDegrees(Axis.ZP, side * p[at + 1]);
		pose.scale(1, out, 1);
		beam(pose, collector, 16, 2, light, overlay);
		pose.translate(0, -15 * PX, 0);
		pose.rotateDegrees(Axis.XP, p[at + 2]);
		pose.rotateDegrees(Axis.ZP, side * p[at + 3]);
		beam(pose, collector, 15, 0, light, overlay);
		pose.translate(0, -18 * PX, 0);
		float size = 0.72F * out;
		pose.scale(size, size, size);
		int tint = green;
		collector.submitCustomGeometry(pose, RenderTypes.cutoutMovingBlock(), (entry, raw) -> {
			Brush brush = new Brush(raw, sprite(LEAVES));
			for (Direction side2 : Direction.values()) {
				square(brush, entry, side2, -0.5F, -0.5F, -0.5F, 1, 1, 1, 0, 0, 1, 1, tint, light, overlay);
			}
		});
		pose.popPose();
	}

	/** Galho de 6 por 6 que desce do ponto de giro; a textura fica no tamanho certo, sem esticar. */
	private static void beam(PoseStack pose, SubmitNodeCollector collector, int down, int up, int light, int overlay) {
		float x = -3 * PX, y = -down * PX, high = (down + up) * PX, wide = 6 * PX;
		collector.submitCustomGeometry(pose, RenderTypes.cutoutMovingBlock(), (entry, raw) -> {
			Brush brush = new Brush(raw, sprite(LOG));
			for (Direction side : new Direction[] { Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST }) {
				float u = side.get2DDataValue() * 2.5F * PX;
				float top = Math.min(high, 1);
				// mais comprido que um bloco? a textura recomeça
				square(brush, entry, side, x, y + high - top, x, wide, top, wide, u, 0, u + wide, top, -1, light, overlay);

				if (high > 1) {
					square(brush, entry, side, x, y, x, wide, high - 1, wide, u, 0, u + wide, high - 1, -1, light, overlay);
				}
			}
		});
		collector.submitCustomGeometry(pose, RenderTypes.cutoutMovingBlock(), (entry, raw) -> {
			Brush brush = new Brush(raw, sprite(LOG_TOP));
			square(brush, entry, Direction.DOWN, x, y, x, wide, high, wide, 5 * PX, 5 * PX, 11 * PX, 11 * PX, -1, light, overlay);
			square(brush, entry, Direction.UP, x, y, x, wide, high, wide, 5 * PX, 5 * PX, 11 * PX, 11 * PX, -1, light, overlay);
		});
	}

	/** O tronco vai até dentro da copa, e aparece pelos furos das folhas. */
	private static void trunk(PoseStack pose, SubmitNodeCollector collector, boolean grounded, int light, int overlay) {
		collector.submitCustomGeometry(pose, RenderTypes.cutoutMovingBlock(), (entry, raw) -> {
			Brush brush = new Brush(raw, sprite(LOG));

			for (int i = 0; i < CORNERS.length; i++) {
				OakShape.Cell cell = OakShape.CELLS.get(i);

				if (cell.trunk()) {
					for (Direction side : new Direction[] { Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST }) {
						square(brush, entry, side, -0.5F, cell.y(), -0.5F, 1, 1, 1, 0, 0, 1, 1, -1, light, overlay,
								cell.y() == 0 && !grounded ? BRIGHT : CORNERS[i][side.ordinal()]);
					}
				}
			}
		});
		collector.submitCustomGeometry(pose, RenderTypes.cutoutMovingBlock(), (entry, raw) -> square(new Brush(raw, sprite(LOG_TOP)), entry, Direction.DOWN, -0.5F,
				0, -0.5F, 1, 1, 1, 0, 0, 1, 1, -1, light, overlay));
	}

	private static void face(PoseStack pose, SubmitNodeCollector collector, Identifier texture, int frame, int light, int overlay) {
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (entry, raw) -> square(new Brush(raw, null), entry, Direction.SOUTH, -0.5F, 1,
				-0.5F, 1, 2, light == 0xF000F0 ? 1.012F : 1.006F, (frame - 1) / (float) (FACES - 1), 0, frame / (float) (FACES - 1), 1, -1, light, overlay));
	}

	/** Cada folha com as suas seis faces, como no jogo; entre duas folhas, só a face de dentro que aparece pelos furos. */
	private static void crown(PoseStack pose, SubmitNodeCollector collector, int green, int light, int overlay) {
		List<OakShape.Cell> cells = OakShape.CELLS;
		collector.submitCustomGeometry(pose, RenderTypes.cutoutMovingBlock(), (entry, raw) -> {
			Brush brush = new Brush(raw, sprite(LEAVES));
			for (int i = 0; i < CORNERS.length; i++) {
				OakShape.Cell cell = cells.get(i);

				if (!cell.trunk()) {
					for (Direction side : Direction.values()) {
						square(brush, entry, side, cell.x() - 0.5F, cell.y(), cell.z() - 0.5F, 1, 1, 1, 0, 0, 1, 1, green, light, overlay,
								CORNERS[i][side.ordinal()]);
					}
				}
			}
		});
		collector.submitCustomGeometry(pose, RenderTypes.cutoutMovingBlock(), (entry, raw) -> {
			Brush brush = new Brush(raw, sprite(SNOW));
			for (OakShape.Cell cell : cells) {
				if (OakShape.covered(cell)) {
					for (Direction side : Direction.values()) {
						boolean flat = side.getAxis() == Direction.Axis.Y;

						if (side == Direction.DOWN || !flat && FILLED.contains(key(cell.x() + side.getStepX(), cell.y() + 1, cell.z() + side.getStepZ()))) {
							continue;
						}

						square(brush, entry, side, cell.x() - 0.5F, cell.y() + 1, cell.z() - 0.5F, 1, 2 * PX, 1, 0, flat ? 0 : 14 * PX, 1, 1, -1, light,
								overlay);
					}
				}
			}
		});
	}

	/** Torrões de neve caindo da copa; cada um tem a sua hora e o seu lugar. */
	private static void clumps(PoseStack pose, SubmitNodeCollector collector, int count, float from, float every, float time, int light) {
		collector.submitCustomGeometry(pose, RenderTypes.cutoutMovingBlock(), (entry, raw) -> {
			Brush brush = new Brush(raw, sprite(SNOW));
			Random random = new Random(7);

			for (int i = 0; i < count; i++) {
				double a = random.nextDouble() * Math.PI * 2, far = Math.sqrt(random.nextDouble()) * 2.7;
				float size = 0.16F + random.nextInt(4) * 0.06F;
				float age = time - from - i * every;
				float fallen = 0.034F * age * age;

				if (age < 0 || fallen > 5.4F) {
					continue;
				}

				float left = Math.max(0, 1 - Math.max(0, fallen - 3.6F) / 1.8F);
				float y = Math.max(0, 3.6F - fallen), s = size * left;
				float x = (float) (Math.cos(a) * far), z = (float) (Math.sin(a) * far);

				for (Direction side : Direction.values()) {
					square(brush, entry, side, x - s / 2, y, z - s / 2, s, s, s, 0, 0, size, size, -1, light, OverlayTexture.NO_OVERLAY);
				}
			}
		});
	}

	private static TextureAtlas atlas;

	private static TextureAtlasSprite sprite(Identifier name) {
		return atlas.getSprite(name);
	}

	/** Onde pintar e com que pedaço do atlas dos blocos; sem pedaço, a textura é inteira. */
	private record Brush(VertexConsumer out, TextureAtlasSprite sprite) {
	}

	private static final float[] BRIGHT = { 1, 1, 1, 1 };
	/** Sombra dos cantos de cada bloco da árvore, calculada como o jogo faz: bloco, lado e ponta. */
	private static final float[][][] CORNERS = new float[OakShape.CELLS.size()][6][];

	static {
		for (int i = 0; i < CORNERS.length; i++) {
			OakShape.Cell cell = OakShape.CELLS.get(i);

			for (Direction side : Direction.values()) {
				CORNERS[i][side.ordinal()] = corners(cell, side);
			}
		}
	}

	/** As pontas na ordem em que são desenhadas, de 0 a 1 em cada eixo. */
	private static int[][] points(Direction side) {
		return switch (side) {
			case SOUTH -> new int[][] { { 0, 1, 1 }, { 0, 0, 1 }, { 1, 0, 1 }, { 1, 1, 1 } };
			case NORTH -> new int[][] { { 1, 1, 0 }, { 1, 0, 0 }, { 0, 0, 0 }, { 0, 1, 0 } };
			case WEST -> new int[][] { { 0, 1, 0 }, { 0, 0, 0 }, { 0, 0, 1 }, { 0, 1, 1 } };
			case EAST -> new int[][] { { 1, 1, 1 }, { 1, 0, 1 }, { 1, 0, 0 }, { 1, 1, 0 } };
			case UP -> new int[][] { { 0, 1, 0 }, { 0, 1, 1 }, { 1, 1, 1 }, { 1, 1, 0 } };
			case DOWN -> new int[][] { { 0, 0, 1 }, { 0, 0, 0 }, { 1, 0, 0 }, { 1, 0, 1 } };
		};
	}

	private static float open(int x, int y, int z) {
		return y < 0 || FILLED.contains(key(x, y, z)) ? 0.2F : 1;
	}

	private static float[] corners(OakShape.Cell cell, Direction side) {
		int x = cell.x() + side.getStepX(), y = cell.y() + side.getStepY(), z = cell.z() + side.getStepZ();
		float[] light = new float[4];
		int[][] points = points(side);

		for (int i = 0; i < 4; i++) {
			int a = points[i][0] * 2 - 1, b = points[i][1] * 2 - 1, c = points[i][2] * 2 - 1;
			light[i] = switch (side.getAxis()) {
				case X -> open(x, y, z) + open(x, y + b, z) + open(x, y, z + c) + open(x, y + b, z + c);
				case Y -> open(x, y, z) + open(x + a, y, z) + open(x, y, z + c) + open(x + a, y, z + c);
				case Z -> open(x, y, z) + open(x + a, y, z) + open(x, y + b, z) + open(x + a, y + b, z);
			} / 4;
		}

		return light;
	}

	/** Sombra de cada lado, igual à dos blocos do mundo, para onde quer que a árvore esteja virada. */
	private static float shade(PoseStack.Pose pose, Direction side) {
		Vector3f way = pose.pose().transformDirection(new Vector3f(side.getStepX(), side.getStepY(), side.getStepZ())).normalize();
		return way.x * way.x * 0.6F + way.z * way.z * 0.8F + way.y * way.y * (way.y > 0 ? 1 : 0.5F);
	}

	private static void square(Brush brush, PoseStack.Pose pose, Direction side, float x, float y, float z, float w, float h, float d, float u0, float v0,
			float u1, float v1, int tint, int light, int overlay) {
		square(brush, pose, side, x, y, z, w, h, d, u0, v0, u1, v1, tint, light, overlay, BRIGHT);
	}

	/** Um lado de uma caixa: canto de baixo, tamanhos e o pedaço da textura, com v=0 em cima. A luz já vai na cor. */
	private static void square(Brush brush, PoseStack.Pose pose, Direction side, float x, float y, float z, float w, float h, float d, float u0, float v0,
			float u1, float v1, int tint, int light, int overlay, float[] corners) {
		int[][] points = points(side);
		float shade = shade(pose, side);
		// o desenho dos blocos não tem o vermelho de quem apanha: ele vai na cor
		float less = brush.sprite != null && overlay != OverlayTexture.NO_OVERLAY ? 0.5F : 1;

		for (int i = 0; i < 4; i++) {
			float s = shade * corners[i];
			int color = ARGB.color(255, (int) (ARGB.red(tint) * s + (1 - less) * (255 - ARGB.red(tint) * s) * 0.95F), (int) (ARGB.green(tint) * s * less),
					(int) (ARGB.blue(tint) * s * less));
			float u = i < 2 ? u0 : u1, v = i == 0 || i == 3 ? v0 : v1;
			brush.out.addVertex(pose, x + points[i][0] * w, y + points[i][1] * h, z + points[i][2] * d).setColor(color)
					.setUv(brush.sprite == null ? u : brush.sprite.getU(u), brush.sprite == null ? v : brush.sprite.getV(v)).setOverlay(overlay).setLight(light)
					.setNormal(0, 1, 0);
		}
	}
}
