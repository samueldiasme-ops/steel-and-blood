package com.steelandblood.world;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.BigorninhaEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.SkeletonGuardEntity;

/**
 * Os Esqueletos Guardas e as Bigorninhas têm lugar marcado no mapa. Quando um lugar fica vazio,
 * dois minutos depois alguém volta para ele, desde que ninguém esteja olhando de perto.
 */
public final class CaveKeepers extends SavedData {
	public static final int REST = 2400;
	private static final int EVERY = 100;
	/** De longe demais não dá para saber se o lugar está vazio; de perto demais, o mob surgiria na cara. */
	private static final double FAR = 64;
	private static final double CLOSE = 20;
	private static final double TERRITORY = 32;
	private static final String HOME = "sab_casa_";

	private static final Codec<CaveKeepers> CODEC = Codec.unboundedMap(Codec.STRING, Codec.LONG)
			.xmap(CaveKeepers::new, data -> data.empty);
	private static final SavedDataType<CaveKeepers> TYPE =
			new SavedDataType<>(SteelAndBlood.id("caverna_vazios"), CaveKeepers::new, CODEC, null);

	/** Lugar vazio e desde quando. */
	private final Map<String, Long> empty;

	private CaveKeepers() {
		empty = new HashMap<>();
	}

	private CaveKeepers(Map<String, Long> empty) {
		this.empty = new HashMap<>(empty);
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % EVERY == 60 && level.getDifficulty() != Difficulty.PEACEFUL && !level.players().isEmpty()) {
			check(level, REST);
		}
	}

	private static Vec3 spot(PaintedMap.Note note) {
		String[] p = note.rest().split(" ");
		return new Vec3(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]));
	}

	/** Confere cada lugar perto dos jogadores; devolve quantos mobs voltaram. */
	public static int check(ServerLevel level, int rest) {
		CaveKeepers data = level.getDataStorage().computeIfAbsent(TYPE);
		List<PaintedMap.Note> notes = PaintedMap.get().notes("ente");
		long now = level.getGameTime();
		int back = 0;

		for (int i = 0; i < notes.size(); i++) {
			PaintedMap.Note note = notes.get(i);
			boolean guard = note.rest().startsWith("esqueleto ");

			if (!guard && !note.rest().startsWith("bigorninha ")) {
				continue;
			}

			Vec3 at = spot(note);
			double nearest = level.players().stream().filter(player -> !player.isSpectator())
					.mapToDouble(player -> player.position().distanceTo(at)).min().orElse(1.0E9);

			if (nearest > FAR || !level.isPositionEntityTicking(note.pos())) {
				continue;
			}

			String key = Integer.toString(i);

			if (guard ? guarded(level, note) : anvil(level, at, HOME + key)) {
				if (data.empty.remove(key) != null) {
					data.setDirty();
				}

				continue;
			}

			Long since = data.empty.putIfAbsent(key, now);

			if (since == null) {
				data.setDirty();
				since = now;
			}

			if (now - since >= rest && nearest > CLOSE) {
				PaintedKingdom.spawn(level, note);
				data.empty.remove(key);
				data.setDirty();
				back++;
			}
		}

		return back;
	}

	private static boolean guarded(ServerLevel level, PaintedMap.Note note) {
		return level.getEntities(ModEntities.SKELETON_GUARD, SkeletonGuardEntity::isAlive).stream()
				.anyMatch(guard -> guard.home().equals(note.pos()));
	}

	/** A Bigorninha selvagem do lugar; a que ainda não tem casa fica com a mais perto. Aliada não conta. */
	private static boolean anvil(ServerLevel level, Vec3 at, String home) {
		BigorninhaEntity stray = null;

		for (BigorninhaEntity anvil : level.getEntities(ModEntities.BIGORNINHA, one -> one.isAlive() && !one.isTame())) {
			if (anvil.entityTags().contains(home)) {
				return true;
			}

			if (anvil.position().distanceTo(at) < TERRITORY && homeless(anvil)
					&& (stray == null || anvil.distanceToSqr(at) < stray.distanceToSqr(at))) {
				stray = anvil;
			}
		}

		if (stray != null) {
			stray.addTag(home);
			return true;
		}

		return false;
	}

	private static boolean homeless(Entity anvil) {
		return anvil.entityTags().stream().noneMatch(tag -> tag.startsWith(HOME));
	}
}
