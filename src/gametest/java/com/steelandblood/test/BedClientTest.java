package com.steelandblood.test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.client.BossCutscene;
import com.steelandblood.entity.BedAnim;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.PapaSonhosEntity;
import com.steelandblood.entity.ShadowHandsEntity;
import com.steelandblood.entity.WalkingBedEntity;
import com.steelandblood.item.ModItems;
import com.steelandblood.item.PatchworkBlanketItem;
import com.steelandblood.world.BedArena;

/** Luta inteira com a Cama Andante na arena do reino, Papa-Sonhos, drops e cobertor. */
public class BedClientTest implements FabricClientGameTest {
	private static final BlockPos RUG = new BlockPos(112, 69, 174);
	private static final Vec3 HOME = Vec3.atBottomCenterOf(RUG);
	/** Em cima da cama gigante: plano, aberto e fora da área do chefe. */
	private static final Vec3 BEDTOP = new Vec3(112.5, 86, 126.5);

	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.languageCode = "pt_br";
			client.getLanguageManager().setSelected("pt_br");
			client.reloadResourcePacks();
			client.options.renderDistance().set(10);
		});
		context.waitTicks(100);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(40);
			server.runCommand("gamemode creative @p");
			server.runCommand("execute as @p run sab quadro");
			context.waitTicks(60);
			server.runCommand("sab torre abrir");
			tp(112.5, 74, 197, 180, 18);
			context.waitTicks(200);
			drops();
			goldenApples();
			sleeping();
			noSpawns();
			intro();
			retry();
			phaseOne();
			phaseTwo();
			archer();
			together();
			fight();
			death();
			morning();
			recall();
			dreamEater();
			blanket();
		}

		log("FIM falhas=" + failures.size());

		if (!failures.isEmpty()) {
			throw new AssertionError(String.join("; ", failures));
		}
	}

	// ---------- ajudas

	private static void log(String message) {
		System.out.println("SABTEST " + message);
	}

	private void check(String name, boolean ok, String detail) {
		log((ok ? "OK    " : "FALHA ") + name + " (" + detail + ")");

		if (!ok) {
			failures.add(name + " " + detail);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	private static WalkingBedEntity boss(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.WALKING_BED, boss -> true).get(0);
	}

	private void tp(double x, double y, double z, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
	}

	private void song(int want, String what) {
		int state = context.computeOnClient(c -> com.steelandblood.client.BossMusic.state());
		check(what, state == want, "trecho " + state);
	}

	private void photo(String name) {
		context.takeScreenshot(name);
		log("foto " + name);
	}

	private void restore() {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.removeAllEffects();
			player.setHealth(player.getMaxHealth());
			player.getFoodData().setFoodLevel(10);
		});
	}

	/** Perdeu de 1 a max golpes desse dano, com a vida cheia em 20? */
	private boolean took(float damage, int max) {
		float lost = 20 - health();

		for (int n = 1; n <= max; n++) {
			if (Math.abs(lost - n * damage) < 0.35F) {
				return true;
			}
		}

		return false;
	}

	private float health() {
		return server.computeOnServer(s -> player(s).getHealth());
	}

	/** Chefe no meio do tapete, olhando para o sul, e o jogador na frente dele. */
	private void stage(double distance) {
		server.runOnServer(s -> {
			WalkingBedEntity boss = boss(s);
			boss.snapTo(HOME.x, HOME.y, HOME.z - 6, 0, 0);
			boss.setYBodyRot(0);
			boss.setYHeadRot(0);
		});
		tp(HOME.x, HOME.y, HOME.z - 6 + distance, 180, 0);
		context.waitTicks(12);
		server.runOnServer(s -> {
			WalkingBedEntity boss = boss(s);
			boss.getNavigation().stop();
			boss.snapTo(HOME.x, HOME.y, HOME.z - 6, 0, 0);
		});
		restore();
	}

	private void begin(BedAnim anim) {
		server.runOnServer(s -> boss(s).begin(anim, player(s)));
	}

	private void settle() {
		for (int i = 0; i < 400; i++) {
			BedAnim anim = server.computeOnServer(s -> boss(s).anim());

			if (anim == BedAnim.IDLE || anim == BedAnim.IDLE2 || anim == BedAnim.WALK || anim == BedAnim.WALK2) {
				return;
			}

			context.waitTick();
		}

		check("animação termina", false, "ficou presa em " + server.computeOnServer(s -> boss(s).anim()));
	}

	private void outside(boolean on) {
		context.runOnClient(client -> client.options.setCameraType(on ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON));
	}

	// ---------- partes

	private void drops() {
		int[] bones = server.computeOnServer(s -> {
			ServerLevel level = player(s).level();
			LivingEntity mob = ModEntities.SKELETON_GUARD.create(level, EntitySpawnReason.COMMAND);
			int[] out = { 99, 0, 0, 0 };

			for (int i = 0; i < 1000; i++) {
				int[] count = new int[1];
				mob.dropFromLootTable(level, level.damageSources().generic(), true, mob.getLootTable().orElseThrow(), stack -> {
					if (stack.is(Items.BONE)) {
						count[0] += stack.getCount();
					} else if (stack.is(Items.IRON_SWORD)) {
						out[2]++;
						out[3] += stack.isDamaged() ? 0 : 1;
					}
				});
				out[0] = Math.min(out[0], count[0]);
				out[1] = Math.max(out[1], count[0]);
			}

			return out;
		});
		check("esqueleto solta de 3 a 5 ossos", bones[0] == 3 && bones[1] == 5, bones[0] + " a " + bones[1]);
		check("espada danificada em cerca de 10%", bones[2] > 65 && bones[2] < 140 && bones[3] == 0,
				bones[2] + " em 1000, inteiras " + bones[3]);
		int[] tears = server.computeOnServer(s -> {
			ServerLevel level = player(s).level();
			LivingEntity mob = ModEntities.PAPA_SONHOS.create(level, EntitySpawnReason.COMMAND);
			int[] out = { 99, 0, 0 };

			for (int i = 0; i < 300; i++) {
				int[] count = new int[1];
				mob.dropFromLootTable(level, level.damageSources().generic(), true, mob.getLootTable().orElseThrow(),
						stack -> count[0] += stack.is(Items.GHAST_TEAR) ? stack.getCount() : stack.is(com.steelandblood.item.ModItems.NIGHTMARE_THREAD) ? 0 : 100);
				out[0] = Math.min(out[0], count[0]);
				out[1] = Math.max(out[1], count[0]);
			}

			for (int i = 0; i < 5000; i++) {
				PapaSonhosEntity papa = ModEntities.PAPA_SONHOS.create(level, EntitySpawnReason.NATURAL);
				papa.finalizeSpawn(level, level.getCurrentDifficultyAt(RUG), EntitySpawnReason.NATURAL, null);
				out[2] += papa.isGolden() ? 1 : 0;
			}

			return out;
		});
		check("Papa-Sonhos solta de 1 a 3 lágrimas", tears[0] == 1 && tears[1] == 3, tears[0] + " a " + tears[1]);
		check("dourado em cerca de 2%", tears[2] > 65 && tears[2] < 140, tears[2] + " em 5000");
	}

	/** Mata dourados de verdade e conta as maçãs. */
	private void goldenApples() {
		int apples = server.computeOnServer(s -> {
			ServerLevel level = player(s).level();

			for (int i = 0; i < 400; i++) {
				PapaSonhosEntity papa = papa(s, BEDTOP.x, BEDTOP.z, true);
				papa.hurtServer(level, papa.damageSources().genericKill(), 1000);
				papa.discard();
			}

			var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(BlockPos.containing(BEDTOP)).inflate(12));
			int count = items.stream().filter(i -> i.getItem().is(Items.GOLDEN_APPLE)).mapToInt(i -> i.getItem().getCount()).sum();
			items.forEach(net.minecraft.world.entity.Entity::discard);
			return count;
		});
		check("maçã dourada em cerca de 20%", apples > 50 && apples < 115, apples + " em 400");
	}

	private void sleeping() {
		int count = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.WALKING_BED, b -> true).size());
		check("uma cama no tapete", count == 1, "achadas " + count);
		check("ela dorme até alguém chegar", server.computeOnServer(s -> boss(s).anim()) == BedAnim.SLEEP, "anim");
		photo("c01-dormindo");
	}

	/** Nenhum mob nasce na área do chefe. */
	private void noSpawns() {
		server.runOnServer(s -> {
			for (String mob : new String[] { "minecraft:zombie", "minecraft:creeper", "minecraft:sheep", "sab:papa_sonhos" }) {
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(player(s).level()).withSuppressedOutput(),
						"summon " + mob + " 118 69 180");
			}
		});
		context.waitTicks(5);
		int inside = server.computeOnServer(s -> player(s).level().getEntitiesOfClass(Mob.class, new AABB(RUG).inflate(23, 12, 23),
				m -> !(m instanceof WalkingBedEntity)).size());
		check("nenhum mob nasce na área do chefe", inside == 0, "achados " + inside);
	}

	private void intro() {
		server.runCommand("gamemode survival @p");
		tp(HOME.x + 2, HOME.y, HOME.z + 13, 180, 0);
		context.waitTicks(12);
		check("a cena começa ao chegar perto", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		context.waitTicks(46);
		photo("c02-olhos");
		song(1, "a caixinha de música toca na cena");
		context.waitTicks(48);
		photo("c03-maos");
		context.waitTicks(40);
		photo("c04-rugido");
		context.waitTicks(28);
		photo("c05-nome");
		check("a grade de berço sobe", server.computeOnServer(s -> BedArena.isCribUp(player(s).level(), RUG)), "grade");
		check("ninguém se machuca na cena", health() == 20, "vida " + health());
		context.waitTicks(70);
		check("a cena termina", !context.computeOnClient(c -> BossCutscene.active()), "câmera");
		Set<BedAnim> first = watch(500);
		check("usa os dois ataques da fase 1", first.contains(BedAnim.JUMP) && first.contains(BedAnim.HIDDEN), first.toString());
		server.runOnServer(s -> boss(s).setPassive(true));
		settle();
		server.runOnServer(s -> boss(s).setHealth(800));
		double length = context.computeOnClient(c -> com.steelandblood.client.BossMusic.checkSong(true));
		check("a música da cama abre e os laços não param", length > 157 && length < 159, "duração " + length);
		check("vida do chefe", server.computeOnServer(s -> boss(s).getMaxHealth()) == 800, "vida " + server.computeOnServer(s -> boss(s).getMaxHealth()));
	}

	/** Vai até o desenho, tira foto e toca nele de verdade, com o botão direito. */
	private void touchDrawing(com.steelandblood.block.BossDrawingBlock.Boss boss, double dx, double dz, double yaw, String name) {
		BlockPos at = com.steelandblood.world.BossDrawings.place(boss);
		server.runCommand("gamemode survival @p");
		server.runOnServer(s -> player(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY));
		tp(at.getX() + 0.5 + dx, at.getY(), at.getZ() + 0.5 + dz, yaw, 14);
		context.waitTicks(60);
		var state = server.computeOnServer(s -> player(s).level().getBlockState(at));
		boolean full = state.is(com.steelandblood.block.ModBlocks.BOSS_DRAWING)
				&& state.getValue(com.steelandblood.block.BossDrawingBlock.FULL);
		check("o desenho do chefe está na porta, cheio (" + name + ")", full, state.toString());
		photo(name + "-1-cheio");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(12);
		state = server.computeOnServer(s -> player(s).level().getBlockState(at));
		check("tocar no desenho solta o chefe (" + name + ")", state.is(com.steelandblood.block.ModBlocks.BOSS_DRAWING)
				&& !state.getValue(com.steelandblood.block.BossDrawingBlock.FULL), state.toString());
		photo(name + "-2-vazio");
	}

	/** Quem morre ou sai e volta entra direto na luta, sem a cena. */
	private void retry() {
		server.runOnServer(s -> boss(s).setPassive(false));
		server.runCommand("gamemode creative @p");
		context.waitTicks(125);
		check("sem ninguém, ele volta a dormir", server.computeOnServer(s -> boss(s).anim() == BedAnim.SLEEP), "animação");
		server.runCommand("gamemode survival @p");
		tp(HOME.x + 2, HOME.y, HOME.z + 13, 180, 0);
		context.waitTicks(14);
		check("na segunda vez não tem cena", !context.computeOnClient(c -> BossCutscene.active()), "câmera");
		check("e a luta já começa", server.computeOnServer(s -> boss(s).isIntroduced() && BedArena.isCribUp(player(s).level(), RUG)), "luta");
		server.runOnServer(s -> boss(s).setPassive(true));
		context.waitTicks(40);
	}

	/** O desenho na porta chama o chefe de volta, com cena e tudo. */
	private void recall() {
		server.runCommand("sab manha");
		context.waitTicks(200);
		touchDrawing(com.steelandblood.block.BossDrawingBlock.Boss.CAMA, 2.6, 0, 90, "z1-cama");
		check("ele está de volta", server.computeOnServer(s -> !player(s).level().getEntities(ModEntities.WALKING_BED, b -> true).isEmpty()), "chefe");
		context.waitTicks(170);
		photo("z1-cama-3-noite");
		tp(HOME.x + 2, HOME.y, HOME.z + 13, 180, 0);
		context.waitTicks(14);
		check("chamado de volta, ele tem a cena de novo", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		context.waitTicks(230);
		server.runOnServer(s -> {
			boss(s).setPassive(true);
			player(s).setHealth(20);
			boss(s).setHealth(1);
		});
		context.waitTicks(120);
		server.runOnServer(s -> boss(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 40));
		context.waitTicks(250);
		check("morre outra vez", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.WALKING_BED, b -> true).isEmpty()), "chefe");
		check("e amanhece outra vez", server.computeOnServer(s -> player(s).level().getBiome(player(s).blockPosition())
				.getRegisteredName().equals("sab:manha")), "bioma");
		server.runCommand("sab noite");
		context.waitTicks(20);
	}

	private void phaseOne() {
		stage(8);
		settle();
		boolean head = server.computeOnServer(s -> {
			WalkingBedEntity boss = boss(s);
			boss.snapTo(HOME.x, HOME.y, HOME.z - 6, 0, 0);
			Vec3 from = HOME.add(0, 1.7, 0);
			return boss.hitsHead(from, from.add(0, 0, -5)) && !boss.hitsHead(from.add(0, 3.2, 0), from.add(0, 3.2, -5))
					&& !boss.hitsHead(from.add(0, -1.5, 0), from.add(0, -1.5, -5));
		});
		check("cabeça na altura certa", head, "raio");
		float before = server.computeOnServer(s -> boss(s).getHealth());
		server.runOnServer(s -> boss(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 10));
		float lost = before - server.computeOnServer(s -> boss(s).getHealth());
		check("ele leva dano", lost >= 10 && lost <= 15, "perdeu " + lost);

		stage(8);
		begin(BedAnim.JUMP);
		context.waitTicks(13);
		photo("c06-pulo");
		context.waitTicks(14);
		check("pulo tira o dano certo", took(WalkingBedEntity.JUMP_DAMAGE, 1), "vida " + health());
		settle();

		// quem sai de baixo não leva
		stage(8);
		begin(BedAnim.JUMP);
		context.waitTicks(12);
		tp(HOME.x + 12, HOME.y, HOME.z + 8, 90, 0);
		context.waitTicks(20);
		check("dá para fugir do pulo", health() == 20, "vida " + health());
		settle();

		// a onda do pulo: parado leva, pulando na hora não
		stage(8);
		begin(BedAnim.JUMP);
		context.waitTicks(12);
		tp(HOME.x + 7, HOME.y, HOME.z + 8, 90, 0);
		context.waitTicks(8);
		photo("c06b-onda");
		context.waitTicks(3);
		photo("c06c-onda");
		context.waitTicks(9);
		check("a onda pega quem fica no chão", took(WalkingBedEntity.RING_DAMAGE, 1), "vida " + health());
		settle();
		stage(8);
		begin(BedAnim.JUMP);
		context.waitTicks(12);
		tp(HOME.x + 7, HOME.y, HOME.z + 8, 90, 0);
		context.getInput().holdKey(options -> options.keyJump);
		context.waitTicks(24);
		context.getInput().releaseKey(options -> options.keyJump);
		log("pulando sem parar na onda: vida " + health());
		settle();

		stage(9);
		begin(BedAnim.HIDE);
		context.waitTicks(34);
		photo("c07-poca");
		float closed = server.computeOnServer(s -> boss(s).getHealth());
		server.runOnServer(s -> boss(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 10));
		check("fechada, não leva dano", closed == server.computeOnServer(s -> boss(s).getHealth()), "vida " + closed);
		context.waitTicks(7);
		check("mãos seguram", server.computeOnServer(s -> player(s).isPassenger()), "preso");
		check("mãos tiram o dano certo", took(WalkingBedEntity.HAND_DAMAGE, 1), "vida " + health());
		outside(true);
		context.waitTicks(4);
		photo("c08-maos");
		outside(false);
		context.waitTicks(26);
		check("mãos soltam", !server.computeOnServer(s -> player(s).isPassenger()), "solto");
		settle();
	}

	private void phaseTwo() {
		stage(8);
		server.runOnServer(s -> boss(s).setHealth(300));
		context.waitTicks(36);
		photo("c09-quebra");
		context.waitTicks(16);
		photo("c10-rugido2");
		check("segunda fase", server.computeOnServer(s -> boss(s).isSecondPhase()), "fase");
		song(2, "a música muda na segunda fase");
		settle();

		stage(5.2);
		begin(BedAnim.CLUBS);
		context.waitTicks(8);
		photo("c11-porretes");
		context.waitTicks(8);
		check("porretes tiram o dano certo", took(WalkingBedEntity.CLUB_DAMAGE, 1), "vida " + health());
		settle();

		stage(8);
		begin(BedAnim.BLANKET);
		context.waitTicks(17);
		photo("c12-cobertor");
		context.waitTicks(20);
		check("cobertor cobre", server.computeOnServer(s -> boss(s).coveredId() == player(s).getId()), "coberto");
		photo("c13-escuro");
		context.waitTicks(54);
		check("cobertor sai em 3 s", server.computeOnServer(s -> boss(s).coveredId()) == 0, "livre");
		check("cobertor não machuca", health() == 20, "vida " + health());
		settle();

		stage(6.5);
		begin(BedAnim.BITE_AIM);
		context.waitTicks(30);
		check("bocão engole", server.computeOnServer(s -> boss(s).isSwallowing(player(s))), "na boca");
		photo("c15-na-boca");
		context.waitTicks(12);
		outside(true);
		context.waitTicks(3);
		photo("c16-mastigando");
		outside(false);
		context.waitTicks(40);
		check("cospe de volta", !server.computeOnServer(s -> player(s).isPassenger()), "solto");
		check("bocão tira o dano certo", took(3 * WalkingBedEntity.CHEW_DAMAGE + WalkingBedEntity.SPIT_DAMAGE, 1), "vida " + health());
		settle();
	}

	/** Quem fica longe, parado mirando o arco, é arrastado até a cama. */
	private void archer() {
		stage(18);
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		server.runOnServer(s -> boss(s).setPassive(false));
		boolean caught = false;
		double nearest = 99;
		int when = -1;

		for (int i = 0; i < 160; i++) {
			context.waitTick();
			boolean held = server.computeOnServer(s -> player(s).getVehicle() instanceof ShadowHandsEntity hands && hands.isDragging());

			if (held && !caught) {
				caught = true;
				when = i;
				outside(true);
				context.waitTicks(6);
				photo("d01-arrastado");
				context.waitTicks(6);
				photo("d02-arrastado-perto");
				outside(false);
			}

			if (caught) {
				nearest = Math.min(nearest, server.computeOnServer(s -> player(s).position().subtract(boss(s).position()).horizontalDistance()));

				if (nearest < 5 && !held) {
					break;
				}
			}
		}

		check("a sombra arrasta quem fica longe", caught && nearest < 5, "agarrado em " + when + " ticks, chegou a " + nearest + " blocos");
		server.runOnServer(s -> boss(s).setPassive(true));
		settle();
		restore();
	}

	/** Dois jogadores: a sombra vai nos dois ao mesmo tempo. O segundo é de mentira, só para contar as poças. */
	private void together() {
		stage(16);
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();
			ServerPlayer friend = net.fabricmc.fabric.api.entity.FakePlayer.get(level);
			friend.snapTo(HOME.x + 14, HOME.y, HOME.z + 4, 0, 0);
			level.players().add(friend);
			boss(s).setPassive(false);
		});
		int most = 0;

		for (int i = 0; i < 400 && most < 2; i++) {
			context.waitTick();
			most = Math.max(most, server.computeOnServer(s -> player(s).level().getEntities(ModEntities.SHADOW_HANDS, h -> h.isDragging()).size()));
		}

		check("com dois jogadores, a sombra pega os dois juntos", most >= 2, "poças " + most);
		boolean mixed = false;

		for (int i = 0; i < 400; i++) {
			context.waitTick();

			if (i % 10 == 0) {
				server.runOnServer(s -> {
					ServerPlayer friend = net.fabricmc.fabric.api.entity.FakePlayer.get(player(s).level());
					Vec3 at = boss(s).position().add(5, 0, 1);
					friend.snapTo(at.x, HOME.y, at.z, 0, 0);
				});
			}

			mixed |= server.computeOnServer(s -> (boss(s).anim() == BedAnim.CLUBS || boss(s).anim() == BedAnim.BLANKET || boss(s).anim() == BedAnim.BITE_AIM)
					&& !player(s).level().getEntities(ModEntities.SHADOW_HANDS, h -> !h.isDragging()).isEmpty());
		}

		check("ataca um enquanto a sombra ataca o outro", mixed, "ao mesmo tempo " + mixed);
		server.runOnServer(s -> {
			player(s).level().players().remove(net.fabricmc.fabric.api.entity.FakePlayer.get(player(s).level()));
			boss(s).setPassive(true);
		});
		settle();
		restore();
	}

	/** Deixa a inteligência dele lutar sozinha. */
	private Set<BedAnim> watch(int ticks) {
		Set<BedAnim> seen = EnumSet.noneOf(BedAnim.class);
		double farthest = 0;

		for (int i = 0; i < ticks; i++) {
			if (i % 10 == 0) {
				restore();
			}

			seen.add(server.computeOnServer(s -> boss(s).anim()));
			farthest = Math.max(farthest, server.computeOnServer(s -> player(s).position().subtract(HOME).horizontalDistance()));
			context.waitTick();
		}

		check("jogador não é jogado para fora", farthest < 23.5, "até " + farthest);
		return seen;
	}

	private void fight() {
		server.runOnServer(s -> {
			boss(s).setPassive(false);
			boss(s).setHealth(290);
		});
		Set<BedAnim> seen = watch(1300);
		check("usa os três ataques da fase 2", seen.contains(BedAnim.CLUBS) && seen.contains(BedAnim.BLANKET)
				&& seen.contains(BedAnim.BITE_AIM), seen.toString());
		server.runOnServer(s -> boss(s).setHealth(190));
		Set<BedAnim> mad = watch(500);
		photo("c17-furia");
		check("com um quarto da vida ele fica furioso", server.computeOnServer(s -> boss(s).isFurious()), mad.toString());
		double far = server.computeOnServer(s -> boss(s).position().subtract(HOME).horizontalDistance());
		check("não sai do tapete", far < 22, "a " + far + " do meio");
		restore();
		settle();
		server.runOnServer(s -> boss(s).setPassive(true));
		settle();
	}

	private void death() {
		stage(8);
		server.runOnServer(s -> boss(s).setHealth(1));
		context.waitTicks(12);
		server.runOnServer(s -> boss(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 20));
		context.waitTicks(20);
		check("cena da morte", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		context.waitTicks(38);
		photo("c17-porta");
		song(3, "na morte toca o final da música");
		context.waitTicks(12);
		photo("c17b-fogo");
		context.waitTicks(16);
		photo("c17c-grito");
		context.waitTicks(28);
		photo("c18-cai-queimando");
		context.waitTicks(26);
		photo("c18b-cabeca");
		context.waitTicks(24);
		photo("c18c-cinza");
		context.waitTicks(26);
		photo("c18d-fim");
		context.waitTicks(46);
		check("ele some", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.WALKING_BED, b -> true).isEmpty()), "chefe");
		check("a grade desce", !server.computeOnServer(s -> BedArena.isCribUp(player(s).level(), RUG)), "grade");
		int[] loot = server.computeOnServer(s -> {
			int[] out = new int[4];
			List<ItemStack> all = new ArrayList<>();
			player(s).level().getEntitiesOfClass(ItemEntity.class, new AABB(RUG).inflate(30)).forEach(i -> all.add(i.getItem()));

			for (int i = 0; i < player(s).getInventory().getContainerSize(); i++) {
				all.add(player(s).getInventory().getItem(i));
			}

			for (ItemStack stack : all) {
				String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
				out[0] += id.endsWith("_wool") ? stack.getCount() : 0;
				out[1] += stack.is(Items.DARK_OAK_LOG) ? stack.getCount() : 0;
				out[2] += stack.is(ModItems.TEDDY_BUTTON) ? stack.getCount() : 0;
				out[3] += stack.is(ModItems.PATCHWORK_BLANKET) ? stack.getCount() : 0;
			}

			return out;
		});
		check("drops do chefe", loot[0] >= 18 && loot[0] <= 72 && loot[1] >= 12 && loot[1] <= 48 && loot[2] == 2 && loot[3] == 2,
				"lã " + loot[0] + ", madeira " + loot[1] + ", botão " + loot[2] + ", cobertor " + loot[3]);
		photo("c19-drops");
	}

	/** Depois do chefe, a Noite sem Fim vira manhã para sempre e muda de nome. */
	private void morning() {
		context.waitTicks(20);
		photo("d01-amanhecendo");
		context.waitTicks(70);
		photo("d02-nome-novo");
		context.waitTicks(100);
		server.runCommand("time set midnight");
		context.waitTicks(20);
		float light = context.computeOnClient(c -> c.level.environmentAttributes().getValue(
				net.minecraft.world.attribute.EnvironmentAttributes.SKY_LIGHT_FACTOR, c.player.position(),
				new net.minecraft.world.attribute.SpatialAttributeInterpolator()));
		check("é dia no bioma mesmo à meia-noite", light > 0.9F, "luz do céu " + light);
		String here = context.computeOnClient(c -> c.level.getBiome(c.player.blockPosition()).unwrapKey().orElseThrow().identifier().toString());
		String there = server.computeOnServer(s -> player(s).level().getBiome(player(s).blockPosition()).unwrapKey().orElseThrow().identifier().toString());
		check("o bioma muda de nome", here.equals("sab:manha") && there.equals("sab:manha"), here + " e " + there);
		clearPapas();
		server.runCommand("gamemode survival @p");
		tp(BEDTOP.x, BEDTOP.y, BEDTOP.z + 6.5, 180, 4);
		context.waitTicks(10);
		server.runOnServer(s -> {
			player(s).setHealth(20);
			player(s).getFoodData().setFoodLevel(10);
			papa(s, BEDTOP.x - 1.5, BEDTOP.z, false).setTarget(player(s));
			papa(s, BEDTOP.x + 1.5, BEDTOP.z, true).setTarget(player(s));
		});
		context.waitTicks(260);
		photo("d05-papas-amigos");
		check("de manhã o Papa-Sonhos não ataca", health() == 20, "vida " + health());
		server.runOnServer(s -> player(s).level().getEntities(ModEntities.PAPA_SONHOS, p -> true)
				.forEach(p -> p.hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 2)));
		context.waitTicks(120);
		check("nem quando apanha", health() == 20, "vida " + health());
		clearPapas();
		server.runCommand("gamemode spectator @p");
		tp(178, 104, 236, 140, 22);
		context.waitTicks(170);
		photo("d03-manha-de-longe");
		tp(112.5, 82, 204, 180, 14);
		context.waitTicks(80);
		photo("d04-manha-no-quarto");
		server.runCommand("sab noite");
		context.waitTicks(200);
		float dark = context.computeOnClient(c -> c.level.environmentAttributes().getValue(
				net.minecraft.world.attribute.EnvironmentAttributes.SKY_LIGHT_FACTOR, c.player.position(),
				new net.minecraft.world.attribute.SpatialAttributeInterpolator()));
		check("o comando traz a noite de volta", dark < 0.4F, "luz do céu " + dark);
		server.runCommand("time set noon");
		server.runCommand("gamemode survival @p");
	}

	private PapaSonhosEntity papa(MinecraftServer s, double x, double z, boolean golden) {
		ServerLevel level = player(s).level();
		PapaSonhosEntity papa = ModEntities.PAPA_SONHOS.create(level, EntitySpawnReason.COMMAND);
		papa.snapTo(x, 86, z, 0, 0);
		papa.setYHeadRot(0);
		papa.setYBodyRot(0);
		papa.setGolden(golden);
		papa.setPersistenceRequired();
		level.addFreshEntity(papa);
		return papa;
	}

	private void clearPapas() {
		server.runOnServer(s -> player(s).level().getEntities(ModEntities.PAPA_SONHOS, p -> true).forEach(net.minecraft.world.entity.Entity::discard));
	}

	private void dreamEater() {
		clearPapas();
		server.runCommand("gamemode creative @p");
		tp(BEDTOP.x, BEDTOP.y, BEDTOP.z + 6.5, 180, -8);
		server.runOnServer(s -> {
			papa(s, BEDTOP.x - 1.8, BEDTOP.z + 1, false).setNoAi(true);
			papa(s, BEDTOP.x + 1.8, BEDTOP.z + 1, true).setNoAi(true);
		});
		context.waitTicks(30);
		photo("p01-normal-e-dourado");
		clearPapas();
		server.runCommand("gamemode survival @p");
		restore();
		tp(BEDTOP.x, BEDTOP.y, BEDTOP.z + 8, 180, 0);
		server.runOnServer(s -> papa(s, BEDTOP.x, BEDTOP.z, false));
		boolean dark = false;

		for (int i = 0; i < 260 && !dark; i++) {
			dark = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.PAPA_SONHOS, p -> true).get(0).anim()) == PapaSonhosEntity.DARK;
			context.waitTick();
		}

		context.waitTicks(14);
		photo("p02-so-os-olhos");
		check("apaga a lua quando alguém chega perto", dark, "apagou " + dark);
		clearPapas();
		server.runOnServer(s -> papa(s, BEDTOP.x, BEDTOP.z + 4, false));
		restore();
		// tocha na mão: ele foge
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TORCH)));
		boolean scared = false;

		for (int i = 0; i < 80 && !scared; i++) {
			scared = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.PAPA_SONHOS, p -> true).get(0).anim()) == PapaSonhosEntity.COVER;
			context.waitTick();
		}

		context.waitTicks(8);
		photo("p04-medo-da-tocha");
		context.waitTicks(80);
		double away = server.computeOnServer(s -> player(s).distanceTo(player(s).level().getEntities(ModEntities.PAPA_SONHOS, p -> true).get(0)));
		check("foge da tocha", scared && away > 6, "assustou " + scared + ", ficou a " + away);
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
		clearPapas();
		server.runCommand("gamemode creative @p");
		tp(150.5, 90, 200.5, 180, 0);
		int found = 0;

		for (int i = 0; i < 12 && found == 0; i++) {
			context.waitTicks(100);
			found = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.PAPA_SONHOS, p -> true).size());
		}

		log("nasceram no bosque, voando: " + found);
		int ground = server.computeOnServer(s -> player(s).level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 140, 190));
		tp(140.5, ground, 190.5, 180, 0);
		found = 0;

		for (int i = 0; i < 24 && found == 0; i++) {
			context.waitTicks(100);
			found = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.PAPA_SONHOS, p -> true).size());
		}

		check("Papa-Sonhos nascem sozinhos no bioma", found > 0, "achados " + found);
		photo("p05-bosque");
		clearPapas();
	}

	private void blanket() {
		server.runCommand("gamemode survival @p");
		restore();
		tp(HOME.x, HOME.y, HOME.z, 180, 0);
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();
			Mob zombie = ModEntities.SKELETON_GUARD.create(level, EntitySpawnReason.COMMAND);
			zombie.snapTo(HOME.x, HOME.y, HOME.z - 9, 0, 0);
			zombie.setCustomName(net.minecraft.network.chat.Component.literal("teste"));
			zombie.setPersistenceRequired();
			level.addFreshEntity(zombie);
			zombie.setTarget(player(s));
			player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.PATCHWORK_BLANKET));
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
			player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
		});
		server.runOnServer(s -> player(s).getMainHandItem().use(player(s).level(), player(s), InteractionHand.MAIN_HAND));
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(4);
		photo("b1-caindo");
		context.waitTicks(16);
		photo("b2-coberto");
		outside(false);
		context.waitTicks(20);
		photo("b3-de-dentro");
		String state = server.computeOnServer(s -> {
			var list = player(s).level().getEntities(ModEntities.SKELETON_GUARD, z -> true);
			return "escondido " + PatchworkBlanketItem.isHiding(player(s)) + ", alvo "
					+ (list.isEmpty() ? "sem zumbi" : list.get(0).getTarget()) + ", espera "
					+ player(s).getCooldowns().isOnCooldown(player(s).getMainHandItem());
		});
		check("cobertor esconde", state.equals("escondido true, alvo null, espera true"), state);
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(116);
		photo("b4-fim");
		context.waitTicks(20);
		check("o esconderijo acaba em 8 s", !server.computeOnServer(s -> PatchworkBlanketItem.isHiding(player(s))), "fim");
		check("o cobertor some depois", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.BLANKET, b -> true).isEmpty()), "entidade");
		check("volta a ser visível", !server.computeOnServer(s -> player(s).isInvisible()), "invisível");
		// flechada também revela
		String hit = server.computeOnServer(s -> {
			ServerPlayer player = player(s);
			player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(player.getMainHandItem()));
			player.getMainHandItem().use(player.level(), player, InteractionHand.MAIN_HAND);
			boolean before = PatchworkBlanketItem.isHiding(player);
			var guard = player.level().getEntities(ModEntities.SKELETON_GUARD, z -> true).get(0);
			var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(player.level(), player, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
			guard.hurtServer(player.level(), player.damageSources().arrow(arrow, player), 4);
			return before + " " + PatchworkBlanketItem.isHiding(player);
		});
		check("machucar de longe também revela", hit.equals("true false"), hit);
	}
}
