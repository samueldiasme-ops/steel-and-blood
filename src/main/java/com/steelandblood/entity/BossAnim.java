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
	DEATH("death", 40, false);

	public final String file;
	/** Duração em ticks (20 por segundo). */
	public final int length;
	public final boolean loop;

	BossAnim(String file, int length, boolean loop) {
		this.file = file;
		this.length = length;
		this.loop = loop;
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
