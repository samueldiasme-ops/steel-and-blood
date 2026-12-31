package com.steelandblood.entity;

import java.util.Arrays;
import java.util.List;

/** Animações do Castelo Esquecido. Cada uma mora em um dos arquivos de modelo: inteiro, desmontado, avalanche, fortaleza... */
public enum CastleAnim {
	/** Antes de alguém chegar perto ele é só um castelinho de praia. */
	SLEEP(5, "mini", 2, true),
	IDLE(0, "idle", 80, true),
	WALK(0, "walk", 32, true),
	INTRO(0, "intro", 100, false),
	SUMMON(0, "chama", 60, false),
	WAVE(0, "onda", 64, false),
	BUCKET(0, "balde", 112, false),
	TOWERS(0, "torres", 52, false),
	BRIDGE(0, "ponte", 96, false),
	THROW(0, "capanga", 52, false),
	LAUGH(0, "riso", 54, false),
	LAMENT(0, "lamento", 54, false),
	SNEEZE(0, "espirro", 42, false),
	RISE(0, "surge", 34, false),
	SCREAM(0, "grita", 38, false),
	/** Desmonta: na avalanche e na passagem para a segunda fase. */
	CRUMBLE(1, "cai", 48, false),
	SLIDE(2, "rola", 24, true),
	FORT_IDLE(3, "idle", 80, true),
	FORT_RISE(3, "sobe", 80, false),
	FORT_THROW(3, "joga", 24, false),
	FORT_PADDLE(3, "pa", 20, false),
	FORT_HURT(3, "ai", 22, false),
	FORT_OPEN(3, "abre", 36, false),
	FORT_OPEN_PADDLE(3, "abre_pa", 20, false),
	FORT_GULP(3, "engole", 48, false),
	DEATH(4, "desaba", 150, false);

	/** Pá no chão: as duas ondas. */
	public static final int[] WAVES = { 20, 42 };
	public static final int BUCKET_THROW = 19;
	public static final int BUCKET_SLAM = 92;
	public static final int[] TOWER_SHOTS = { 20, 22, 25, 27, 30, 32, 34 };
	public static final int BRIDGE_FIRST = 14;
	public static final int BRIDGE_LAST = 78;
	public static final int BRIDGE_BITE = 81;
	public static final int THROW_PICK = 5;
	public static final int THROW_RELEASE = 32;
	/** Desmontado por esse tanto, a avalanche começa a andar. */
	public static final int SLIDE_START = 16;
	public static final int SLIDE_TICKS = 34;
	public static final int FORT_RELEASE = 12;
	public static final int FORT_OPEN_RELEASE = 24;
	/** A pá encosta na bola. */
	public static final int PADDLE_HIT = 10;
	public static final int TITLE_IN = 42;
	public static final int TITLE_OUT = 84;

	/** Nomes das animações de cada arquivo, na ordem de {@link #slot}. */
	public static final String[] MODELS = { "castelo", "castelo_pedacos", "castelo_avalanche", "fortaleza", "fortaleza_pedacos",
			"castelo_soltos" };

	public final int model;
	public final String file;
	public final int length;
	public final boolean loop;

	CastleAnim(int model, String file, int length, boolean loop) {
		this.model = model;
		this.file = file;
		this.length = length;
		this.loop = loop;
	}

	public static List<String> files(int model) {
		return model == 5 ? CastlePropEntity.FILES : Arrays.stream(values()).filter(anim -> anim.model == model).map(anim -> anim.file).toList();
	}

	/** Posição desta animação dentro do arquivo dela. */
	public int slot() {
		return files(model).indexOf(file);
	}

	/** Já é a fortaleza (ou os pedaços dela). */
	public boolean isFortress() {
		return model == 3 || model == 4;
	}

	/** Raio da onda de areia, em blocos, tantos ticks depois da pancada. */
	public static float waveRadius(float ticks) {
		return 1.4F + ticks * 0.47F;
	}
}
