package com.steelandblood.entity;

import java.util.Arrays;
import java.util.List;

/** Animações da Bailarina de Gelo, na ordem do arquivo de modelo. */
public enum BallerinaAnim {
	/** Antes da luta ela só existe como reflexo, dançando debaixo do gelo. */
	SLEEP("sob", 160, true),
	IDLE("idle", 80, true),
	GLIDE("patina", 32, true),
	TURN("gira", 12, false),
	LUNGE("corte", 38, false),
	SPIN("piao", 92, false),
	LEAP("salto", 32, false),
	/** As lâminas ficam cravadas no gelo: é a hora de bater. */
	STUCK("presa", 66, false),
	/** Toca o gelo e o reflexo dela sai do outro lado. */
	MERGE("funde", 90, false),
	/** As duas paradas, lado a lado: só a falsa aparece no gelo. */
	WATCH("olha", 80, true),
	HURT("ferida", 14, false),
	TAUNT("debocha", 32, false),
	LIGHTS_OUT("apaga", 32, false),
	/** Passa baixo, com as lâminas na altura do pescoço. */
	SWEEP("abaixa", 32, true),
	INTRO("intro", 240, false),
	DEATH("morte", 352, false);

	/** No golpe, a investida acontece entre estes dois ticks. */
	public static final int DASH_FROM = 18;
	public static final int DASH_TO = 25;
	/** No salto, sai do chão e cai nestes ticks. */
	public static final int LEAP_UP = 7;
	public static final int LEAP_DOWN = 30;
	/** O reflexo atravessa o gelo. */
	public static final int TWIN_OUT = 66;
	public static final int TWIN_UP = 84;
	public static final int LIGHT_OFF = 25;
	/** Pião: a primeira rodada de lascas, o intervalo entre elas e quantas são. */
	public static final float PULSE_FIRST = 20;
	public static final float PULSE_EVERY = 8.4F;
	public static final int PULSES = 6;
	/** Metade da falha, em graus, e quanto ela anda por tick. */
	public static final float GAP = 29;
	public static final float GAP_SPEED = 2.0F;
	// cena de entrada: os toques embaixo do gelo, a explosão, a queda, o rosto que racha e as lâminas
	public static final int[] TAPS = { 15, 26, 40 };
	public static final int BURST = 48;
	public static final int LANDING = 95;
	public static final int FACE = 172;
	public static final int BLADES = 219;
	public static final int TITLE_IN = 198;
	public static final int TITLE_OUT = 232;
	// morte: a corda acabando, o corpo virando neve, a chave caindo e a escada subindo
	public static final int[] TICKS = { 41, 49, 58, 68, 79, 91, 104 };
	public static final int SNOW = 179;
	public static final int KEY = 215;
	public static final int STAIR = 290;

	public final String file;
	public final int length;
	public final boolean loop;

	BallerinaAnim(String file, int length, boolean loop) {
		this.file = file;
		this.length = length;
		this.loop = loop;
	}

	public static List<String> files() {
		return Arrays.stream(values()).map(anim -> anim.file).toList();
	}

	/** Anda de um ponto a outro durante a animação inteira? */
	public boolean isGliding() {
		return this == GLIDE || this == SWEEP;
	}

	/** Distância do meio até a frente da rodada de lascas, tantos ticks depois de sair. */
	public static float pulseRadius(float ticks) {
		return 1.4F + ticks * 0.72F;
	}
}
