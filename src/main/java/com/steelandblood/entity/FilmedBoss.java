package com.steelandblood.entity;

import net.minecraft.world.entity.Entity;

/** Chefe que tem cenas com câmera própria. */
public interface FilmedBoss {
	/** Força geral dos golpes de chefe e mini chefe: 30% a mais, para acompanhar os encantamentos de um nível acima. */
	float FORCE = 1.3F;
	/** Nenhum golpe passa daqui: quem está com a vida cheia nunca cai de uma vez só. */
	float STRONGEST = 19;

	/** O jogador está assistindo a uma cena deste chefe? */
	boolean isShowing(Entity viewer, float partial);

	/** Ticks desde o começo da animação atual. */
	float animTime(float partial);

	/** A cena é a apresentação (e não a morte)? */
	boolean inIntro();
}
