package com.steelandblood.entity;

import java.util.Arrays;
import java.util.List;

/** Animações do Soldado que Esperou: primeiro as do gigante, depois as do soldadinho que estava dentro dele. */
public enum SoldierAnim {
	/** Ajoelhado na espada, esperando. */
	SLEEP("dorme", 80, true, false),
	IDLE("idle", 80, true, false),
	WALK("anda", 34, true, false),
	/** Golpe Preso: ergue, segura o quanto quiser e desce. */
	RAISE("ergue", 25, false, false),
	HOLD("segura", 20, true, false),
	STRIKE("desce", 55, false, false),
	/** Vaivém: rente ao chão, na altura da cabeça e a pancada. */
	SWEEP("vaivem", 104, false, false),
	/** Carga e Cotovelo: corre fazendo curva, vira e bate de novo. */
	CHARGE("carga", 122, false, false),
	/** Corda Solta: quatro voltas cada vez mais rápidas e a pancada que corre o pátio. */
	SPIN("gira", 146, false, false),
	INTRO("intro", 192, false, false),
	/** O peito arrebenta e o soldadinho sai. */
	BREAK("parte", 118, false, false),

	GUARD("idle", 24, true, true),
	RUN("corre", 10, true, true),
	COMBO_A("seqa", 48, false, true),
	COMBO_B("seqb", 50, false, true),
	COMBO_C("seqc", 46, false, true),
	/** Para e toma fôlego: a brecha. */
	BREATHE("cansa", 16, true, true),
	/** Parado, ouvindo a Caixinha de Música. */
	LISTEN("ouve", 100, true, true),
	WAKE("acorda", 14, false, true),
	DEATH("morte", 178, false, true),
	/** Em posição de sentido, esperando a última ordem do jogador. */
	ATTENTION("sentido", 40, true, true),
	REST("fim", 168, false, true),
	/** Sentado, encostado na espada do gigante, para sempre. */
	RESTING("descansa", 20, true, true);

	// ticks de cada golpe
	public static final int STRIKE_HIT = 6;
	public static final int STRIKE_FREE = 40;
	public static final int LOW_FROM = 23, LOW_TO = 31;
	public static final int HIGH_FROM = 42, HIGH_TO = 50;
	public static final int SWEEP_HIT = 65;
	public static final int RUN_FROM = 27, RUN_MIDDLE = 44, RUN_TO = 64;
	public static final int TURN_FROM = 66, SWIPE_FROM = 82, SWIPE_TO = 86;
	public static final int SPIN_FROM = 27, SPIN_TO = 87, SPIN_HIT = 104;
	// cena de entrada
	public static final int EYES = 52, STAND = 68, STOMP = 137;
	public static final int TITLE_IN = 138, TITLE_OUT = 180;
	// o peito que arrebenta
	public static final int KNEEL = 31, CRACK = 58, LEAP = 75, LAND = 89;
	/** Quantos blocos à frente do gigante o soldadinho cai, e onde ele para no fim. */
	public static final double LANDS = 7.87, RESTS = 6.29;
	// o fim
	public static final int SIT = 70, GIFT = 104;

	public final String file;
	public final int length;
	public final boolean loop;
	public final boolean small;

	SoldierAnim(String file, int length, boolean loop, boolean small) {
		this.file = file;
		this.length = length;
		this.loop = loop;
		this.small = small;
	}

	/** Posição no arquivo de modelo. */
	public int index() {
		return small ? ordinal() - GUARD.ordinal() : ordinal();
	}

	public static List<String> giantFiles() {
		List<String> files = new java.util.ArrayList<>(Arrays.stream(values()).filter(anim -> !anim.small).map(anim -> anim.file).toList());
		files.add("casca");
		return files;
	}

	public static List<String> smallFiles() {
		List<String> files = new java.util.ArrayList<>(Arrays.stream(values()).filter(anim -> anim.small).map(anim -> anim.file).toList());
		files.add("nasce");
		return files;
	}

	/** Cenas com câmera própria. */
	public boolean isScene() {
		return this == INTRO || this == BREAK || this == DEATH || this == REST;
	}

	public boolean isCombo() {
		return this == COMBO_A || this == COMBO_B || this == COMBO_C;
	}

	/** Da última batida em diante, ele já não luta mais. */
	public boolean isOver() {
		return ordinal() >= DEATH.ordinal();
	}
}
