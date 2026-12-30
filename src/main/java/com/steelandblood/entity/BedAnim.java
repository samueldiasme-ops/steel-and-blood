package com.steelandblood.entity;

import java.util.Arrays;
import java.util.List;

/** Animações da Cama Andante, com os mesmos nomes do arquivo do modelo. */
public enum BedAnim {
	/** Uma cama comum, antes de a encontrarem. */
	SLEEP("sleep", 4, true),
	INTRO("intro", 218, false),
	IDLE("idle", 42, true),
	WALK("walk", 12, true),
	JUMP("jump", 46, false, 1.35F),
	HIDE("hide", 22, false, 1.4F),
	HIDDEN("hidden", 40, true, 1.3F),
	SHOW("show", 24, false, 1.3F),
	BREAK("break", 80, false),
	IDLE2("idle2", 42, true),
	WALK2("walk2", 12, true),
	CLUBS("clubs", 74, false, 1.4F),
	BLANKET("blanket", 36, false, 1.4F),
	BITE_AIM("bite_aim", 17, false, 1.3F),
	BITE("bite", 8, false),
	CHEW("chew", 24, true),
	SPIT("spit", 30, false, 1.3F),
	DEATH("death", 216, false);

	/** Pulo: sai do chão e cai. */
	public static final int JUMP_UP = 11;
	public static final int JUMP_LAND = 26;
	/** A cama quebra. */
	public static final int BREAK_SNAP = 27;
	/** O cobertor sai da mão e chega. */
	public static final int BLANKET_THROW = 17;
	public static final int BLANKET_LAND = 29;
	/** O nome aparece e some na apresentação. */
	public static final int TITLE_IN = 147;
	public static final int TITLE_OUT = 198;
	public static final int DEATH_CAMERA = 215;
	/** A porta se escancara e, logo depois, a luz bate e ele pega fogo. */
	public static final int DEATH_DOOR = 64;
	public static final float DEATH_FIRE = 67.2F;

	public static final List<String> FILES = Arrays.stream(values()).map(anim -> anim.file).toList();

	public final String file;
	/** Duração em ticks de animação (20 por segundo no ritmo 1). */
	public final int length;
	public final boolean loop;

	/** Ticks de animação por tick do jogo: os golpes são mais rápidos do que foram desenhados. */
	public final float pace;

	BedAnim(String file, int length, boolean loop) {
		this(file, length, loop, 1);
	}

	BedAnim(String file, int length, boolean loop, float pace) {
		this.pace = pace;
		this.file = file;
		this.length = length;
		this.loop = loop;
	}

	public boolean isCutscene(float ticks) {
		return this == INTRO || this == DEATH && ticks < DEATH_CAMERA;
	}
}
