package com.steelandblood.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * O tabuleiro do Templo da Luz: espelhos que giram (alguns arrastam outro junto), vidros que dividem a luz, vidros
 * coloridos e três selos. São 120 tabuleiros prontos, cada um com uma única combinação certa.
 */
public final class LightPuzzle {
	public static final int SIDE = 11;
	/** Blocos de cada casa. */
	public static final int CELL = 4;

	/** Coisa parada numa casa; o último número é a posição (meio espelho) ou a cor (vidro). */
	public record Spot(int x, int z, int extra) {
	}

	/** Selo na parede: a última casa, a direção em que a luz sai e a cor. */
	public record Seal(int x, int z, int dx, int dz, int color) {
	}

	/** Trecho de luz entre dois centros de casa. */
	public record Beam(int x0, int z0, int x1, int z1, int color) {
	}

	public record Light(List<Beam> beams, int seals) {
	}

	private static List<LightPuzzle> all;

	public final int source;
	public final Spot[] mirrors;
	public final int solution;
	public final int start;
	public final Spot[] splitters;
	public final Spot[] glasses;
	public final Spot[] pillars;
	public final Seal[] seals;
	/** Espelho que gira junto com este, ou -1. */
	public final int[] linked;

	private LightPuzzle(String line) {
		String[] p = line.split("\\|", -1);
		source = Integer.parseInt(p[0]);
		mirrors = spots(p[1]);
		solution = bits(p[2]);
		start = bits(p[3]);
		splitters = spots(p[4]);
		glasses = spots(p[5]);
		pillars = spots(p[6]);
		seals = Arrays.stream(p[7].split(",")).map(text -> {
			int[] n = numbers(text);
			return new Seal(n[0], n[1], n[2], n[3], n[4]);
		}).toArray(Seal[]::new);
		linked = new int[mirrors.length];
		Arrays.fill(linked, -1);

		for (String text : p[8].split(",")) {
			int[] n = numbers(text);
			linked[n[0]] = n[1];
		}
	}

	private static int[] numbers(String text) {
		return Arrays.stream(text.split(":")).mapToInt(Integer::parseInt).toArray();
	}

	private static Spot[] spots(String text) {
		return Arrays.stream(text.split(",")).filter(part -> !part.isEmpty()).map(part -> {
			int[] n = numbers(part);
			return new Spot(n[0], n[1], n.length > 2 ? n[2] : 0);
		}).toArray(Spot[]::new);
	}

	private static int bits(String text) {
		int out = 0;

		for (int i = 0; i < text.length(); i++) {
			out |= (text.charAt(i) - '0') << i;
		}

		return out;
	}

	private static synchronized List<LightPuzzle> all() {
		if (all == null) {
			try (BufferedReader in = new BufferedReader(new InputStreamReader(
					LightPuzzle.class.getResourceAsStream("/sab_mapa/templo_luz.txt"), StandardCharsets.UTF_8))) {
				all = in.lines().filter(line -> !line.isBlank()).map(LightPuzzle::new).toList();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		return all;
	}

	public static int count() {
		return all().size();
	}

	public static LightPuzzle of(int variant) {
		return all().get(Math.floorMod(variant, count()));
	}

	/** Qual espelho está nesta casa, ou -1. */
	public int mirrorAt(int x, int z) {
		for (int i = 0; i < mirrors.length; i++) {
			if (mirrors[i].x == x && mirrors[i].z == z) {
				return i;
			}
		}

		return -1;
	}

	/** Cor do grupo de espelhos ligados: 0 a 2, ou -1 para os que giram sozinhos. */
	public int group(int mirror) {
		int root = mirror;
		boolean found = linked[mirror] >= 0;

		for (int step = 0; step < mirrors.length; step++) {
			int before = -1;

			for (int i = 0; i < linked.length; i++) {
				if (linked[i] == root) {
					before = i;
				}
			}

			if (before < 0) {
				break;
			}

			root = before;
			found = true;
		}

		if (!found) {
			return -1;
		}

		int order = 0;

		for (int i = 0; i < root; i++) {
			if (linked[i] >= 0 && !isLinkedTo(i)) {
				order++;
			}
		}

		return order % 3;
	}

	private boolean isLinkedTo(int mirror) {
		return Arrays.stream(linked).anyMatch(other -> other == mirror);
	}

	/** Gira um espelho (e o que estiver ligado a ele). */
	public int turn(int bits, int mirror) {
		bits ^= 1 << mirror;
		return linked[mirror] >= 0 ? bits ^ 1 << linked[mirror] : bits;
	}

	private record Ray(int x, int z, int dx, int dz, int color) {
	}

	/** Segue a luz pelo tabuleiro. */
	public Light trace(int bits) {
		List<Beam> beams = new ArrayList<>();
		Set<Ray> seen = new HashSet<>();
		ArrayDeque<Ray> queue = new ArrayDeque<>();
		queue.add(new Ray(SIDE, source, -1, 0, 0));
		int lit = 0;

		while (!queue.isEmpty()) {
			Ray ray = queue.poll();
			int x = ray.x, z = ray.z, dx = ray.dx, dz = ray.dz, color = ray.color;

			while (true) {
				int nx = x + dx, nz = z + dz;

				if (nx < 0 || nz < 0 || nx >= SIDE || nz >= SIDE) {
					beams.add(new Beam(x, z, nx, nz, color));

					for (int i = 0; i < seals.length; i++) {
						Seal seal = seals[i];

						if (seal.x == x && seal.z == z && seal.dx == dx && seal.dz == dz && seal.color == color) {
							lit |= 1 << i;
						}
					}

					break;
				}

				boolean stopped = false;

				for (Spot pillar : pillars) {
					stopped |= pillar.x == nx && pillar.z == nz;
				}

				if (stopped) {
					break;
				}

				beams.add(new Beam(x, z, nx, nz, color));

				for (Spot glass : glasses) {
					if (glass.x == nx && glass.z == nz) {
						color = glass.extra;
					}
				}

				int mirror = mirrorAt(nx, nz);

				if (mirror >= 0) {
					int turned = (bits >> mirror & 1) != 0 ? dz : -dz;
					dz = (bits >> mirror & 1) != 0 ? dx : -dx;
					dx = turned;
				}

				for (Spot splitter : splitters) {
					if (splitter.x == nx && splitter.z == nz) {
						Ray side = splitter.extra != 0 ? new Ray(nx, nz, dz, dx, color) : new Ray(nx, nz, -dz, -dx, color);

						if (seen.add(side)) {
							queue.add(side);
						}
					}
				}

				x = nx;
				z = nz;

				if (!seen.add(new Ray(x, z, dx, dz, color + 8))) {
					break;
				}
			}
		}

		return new Light(beams, lit);
	}

	public boolean isSolved(int bits) {
		return trace(bits).seals == (1 << seals.length) - 1;
	}

	/** A luz atravessa este vidro de leste a oeste (e não de norte a sul)? */
	public boolean isAcross(Spot glass) {
		return trace(solution).beams.stream().anyMatch(beam -> beam.x1 == glass.x && beam.z1 == glass.z && beam.z0 == beam.z1);
	}
}
