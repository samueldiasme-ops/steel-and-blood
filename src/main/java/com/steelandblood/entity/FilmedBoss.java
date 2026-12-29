package com.steelandblood.entity;

import net.minecraft.world.entity.Entity;

/** Chefe que tem cenas com câmera própria. */
public interface FilmedBoss {
	/** O jogador está assistindo a uma cena deste chefe? */
	boolean isShowing(Entity viewer, float partial);

	/** Ticks desde o começo da animação atual. */
	float animTime(float partial);

	/** A cena é a apresentação (e não a morte)? */
	boolean inIntro();
}
