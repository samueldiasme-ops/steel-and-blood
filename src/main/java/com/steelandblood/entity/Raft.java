package com.steelandblood.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Uma peça que se mexe e leva junto quem está de pé em cima dela. */
public interface Raft {
	boolean carries(Entity rider);

	/** Quanto andou no último tick. */
	Vec3 drift();
}
