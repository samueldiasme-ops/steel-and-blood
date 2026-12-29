package com.steelandblood.entity;

/** Animações do Ferreiro, com os mesmos nomes do arquivo do modelo. */
public enum BossAnim {
	IDLE("idle", 42, true),
	WALK("walk", 24, true),
	KICK("kick", 47, false),
	HAMMER("hammer", 47, false),
	SLAM("slam", 50, false),
	SPIN("spin", 88, false),
	PULL("pull", 80, false),
	ROAR("roar", 50, false),
	/** Apresentação: soco no chão, martelo ao alto e rugido. */
	INTRO("intro", 176, false),
	/** Pega brasas do chão e joga. */
	EMBER("ember", 100, false),
	CHARGE_AIM("charge_aim", 20, false),
	CHARGE_TURN("charge_turn", 20, false),
	CHARGE_RUN("charge_run", 6, true),
	DIZZY("dizzy", 140, false),
	DEATH_LOW("death_low", 26, false),
	DEATH_WALK("death_walk", 20, true),
	DEATH_END("death_end", 208, false);

	/** Momentos da cena final, em ticks desde o começo de DEATH_END. */
	public static final int DEATH_SLAM = 48;
	public static final int DEATH_SHAKE = 55;
	public static final int DEATH_FALL = 74;
	public static final int DEATH_HIT = 85;
	public static final int DEATH_DOWN = 108;
	public static final int DEATH_DROP = 118;
	/** Fim da câmera da cena final. */
	public static final int DEATH_CAMERA = 130;
	/** As brasas saem da mão e chegam ao chão. */
	public static final int EMBER_THROW = 65;
	public static final int EMBER_LAND = 84;

	public final String file;
	/** Duração em ticks (20 por segundo). */
	public final int length;
	public final boolean loop;

	BossAnim(String file, int length, boolean loop) {
		this.file = file;
		this.length = length;
		this.loop = loop;
	}

	public boolean isDeath() {
		return this == DEATH_LOW || this == DEATH_WALK || this == DEATH_END;
	}

	/** A câmera do jogador está presa à cena? */
	public boolean isCutscene(float ticks) {
		return this == INTRO || this == DEATH_END && ticks < DEATH_CAMERA;
	}

	public static BossAnim byName(String name) {
		for (BossAnim anim : values()) {
			if (anim.file.equals(name)) {
				return anim;
			}
		}

		throw new IllegalArgumentException(name);
	}
}
