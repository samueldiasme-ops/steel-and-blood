package com.steelandblood.test;

import net.minecraft.world.phys.Vec3;

/** Onde está a câmera dos vídeos; nula quando é a do jogador. */
public final class FilmCamera {
	public static volatile Vec3 at;
	public static volatile float yaw;
	public static volatile float pitch;

	private FilmCamera() {
	}

	public static void look(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from);
		yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
		at = from;
	}
}
