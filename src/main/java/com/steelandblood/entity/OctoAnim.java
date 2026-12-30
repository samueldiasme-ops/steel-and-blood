package com.steelandblood.entity;

import java.util.Arrays;
import java.util.List;

/** Animações do Polvo do Ralo, com os mesmos nomes do arquivo do modelo. */
public enum OctoAnim {
	/** Só a tampa no ralo, antes de alguém chegar perto. */
	SLEEP("sleep", 60, true),
	INTRO("intro", 234, false),
	IDLE("idle", 80, true),
	LID("lid", 100, false, 1.3F),
	BOAT_CLOSE("barco1", 38, false, 1.35F),
	BOAT_NEAR("barco2", 38, false, 1.35F),
	BOAT_FAR("barco3", 38, false, 1.35F),
	BOAT_EDGE("barco4", 38, false, 1.35F),
	INK("ink", 60, false, 1.35F),
	HALF("half", 80, false),
	WHIRL("whirl", 128, false, 1.1F),
	BITE("bite", 26, false),
	WAVE("wave", 60, false, 1.3F),
	DEATH("death", 248, false);

	/** Barcada: o barco bate na água. */
	public static final int BOAT_HIT = 20;
	/** Tampa giratória: primeiro e último instante em que ela varre. */
	public static final int LID_FIRST = 27;
	public static final int LID_LAST = 85;
	/** Onda: os tentáculos batem e o anel sai do ralo. */
	public static final int WAVE_HIT = 30;
	public static final int HALF_SNAP = 20;
	public static final int WHIRL_FIRST = 14;
	public static final int WHIRL_LAST = 116;
	public static final int TITLE_IN = 165;
	public static final int TITLE_OUT = 212;

	public static final List<String> FILES = Arrays.stream(values()).map(anim -> anim.file).toList();

	public final String file;
	/** Duração em ticks de animação (20 por segundo no ritmo 1). */
	public final int length;
	public final boolean loop;

	/** Ticks de animação por tick do jogo: os golpes são mais rápidos do que foram desenhados. */
	public final float pace;

	OctoAnim(String file, int length, boolean loop) {
		this(file, length, loop, 1);
	}

	OctoAnim(String file, int length, boolean loop, float pace) {
		this.pace = pace;
		this.file = file;
		this.length = length;
		this.loop = loop;
	}

	public boolean isBoat() {
		return this == BOAT_CLOSE || this == BOAT_NEAR || this == BOAT_FAR || this == BOAT_EDGE;
	}

	/** A que distância do ralo o barco cai, em blocos. */
	public double boatReach() {
		return switch (this) {
			case BOAT_CLOSE -> 9.5;
			case BOAT_NEAR -> 13;
			case BOAT_FAR -> 16.5;
			default -> 20;
		};
	}

	/** Raio do anel da onda, em blocos. */
	public static float waveRadius(float ticks) {
		return 6.5F + (ticks - WAVE_HIT) * 0.66F;
	}

	/** Ângulo da tampa em graus: 0 na frente do Polvo, crescendo para a esquerda dele. */
	public static float lidAngle(float ticks) {
		return 360 * (Math.max(ticks, LID_FIRST) / 20 - 2.2F);
	}

	/** A que distância do ralo a tampa passa: a segunda volta vai mais longe. */
	public static float lidReach(float ticks) {
		float t = ticks / 20;
		return OctopusEntity.SCALE * (60 + (56 + 62 * smooth((t - 2.45F) / 0.5F)) * smooth((t - 1.3F) / 0.4F) * (1 - smooth((t - 4.1F) / 0.4F))) / 17.8F;
	}

	private static float smooth(float x) {
		x = Math.clamp(x, 0.0F, 1.0F);
		return x * x * (3 - 2 * x);
	}
}
