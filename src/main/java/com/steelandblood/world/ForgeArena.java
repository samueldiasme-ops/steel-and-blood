package com.steelandblood.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import com.steelandblood.block.SwordStandBlock;
import com.steelandblood.block.SwordStandBlockEntity;

/** Comando /sab forja: constrói a caverna e a arena do Ferreiro Caído na frente de quem usa. */
public class ForgeArena {
	private static final Item[] SWORDS = {
			Items.IRON_SWORD, Items.GOLDEN_SWORD, Items.IRON_SWORD, Items.DIAMOND_SWORD,
			Items.IRON_SWORD, Items.GOLDEN_SWORD, Items.IRON_SWORD, Items.DIAMOND_SWORD,
			Items.IRON_SWORD, Items.GOLDEN_SWORD, Items.NETHERITE_SWORD, Items.GOLDEN_SWORD };

	public static void initialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("sab")
						.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
						.then(Commands.literal("forja").executes(context -> build(context.getSource())))));
	}

	private static int build(CommandSourceStack source) {
		try (InputStream raw = ForgeArena.class.getResourceAsStream("/sab_structures/forja.gz");
				BufferedReader in = new BufferedReader(
						new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8))) {
			// Cabeçalho: tamanho (x y z) e o ponto onde o jogador chega
			String[] header = in.readLine().split(" ");
			int sizeX = Integer.parseInt(header[0]);
			int sizeZ = Integer.parseInt(header[2]);
			int startX = Integer.parseInt(header[3]);
			int startY = Integer.parseInt(header[4]);
			int startZ = Integer.parseInt(header[5]);

			Direction facing = Direction.fromYRot(source.getRotation().y);
			Rotation rotation = switch (facing) {
				case WEST -> Rotation.CLOCKWISE_90;
				case NORTH -> Rotation.CLOCKWISE_180;
				case EAST -> Rotation.COUNTERCLOCKWISE_90;
				default -> Rotation.NONE;
			};

			BlockState[] palette = new BlockState[Integer.parseInt(in.readLine())];
			for (int i = 0; i < palette.length; i++) {
				palette[i] = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, in.readLine(), false)
						.blockState().rotate(rotation);
			}

			ServerLevel level = source.getLevel();
			BlockPos feet = BlockPos.containing(source.getPosition());
			// Sobe a construção se não houver profundidade suficiente (mundo plano, por exemplo)
			int bottom = Math.max(feet.getY() - startY, level.getMinY() + 1);
			BlockPos start = new BlockPos(feet.getX(), bottom + startY, feet.getZ()).relative(facing, 2);

			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
			int cell = 0;
			int placed = 0;
			String line;
			List<BlockPos> stands = new ArrayList<>();

			while ((line = in.readLine()) != null) {
				String[] run = line.split(" ");
				int count = Integer.parseInt(run[0]);
				int index = Integer.parseInt(run[1]);

				for (int n = 0; n < count; n++, cell++) {
					if (index < 0) {
						continue; // fora da caverna: mantém o terreno
					}

					int x = cell % sizeX;
					int z = cell / sizeX % sizeZ;
					int y = cell / sizeX / sizeZ;
					BlockPos offset = new BlockPos(x - startX, y - startY, z - startZ).rotate(rotation);
					level.setBlock(pos.setWithOffset(start, offset), palette[index], flags);

					if (palette[index].getBlock() instanceof SwordStandBlock) {
						stands.add(pos.immutable());
					}

					if (!palette[index].isAir()) {
						placed++;
					}
				}
			}

			// Parede de armas: liberada quando o Ferreiro morrer
			for (int i = 0; i < stands.size(); i++) {
				if (level.getBlockEntity(stands.get(i)) instanceof SwordStandBlockEntity stand) {
					stand.setSword(new ItemStack(SWORDS[i % SWORDS.length]));
				}
			}

			int sizeY = Integer.parseInt(header[1]);
			BlockPos first = start.offset(new BlockPos(-startX, -startY, -startZ).rotate(rotation));
			BlockPos last = start.offset(
					new BlockPos(sizeX - 1 - startX, sizeY - 1 - startY, sizeZ - 1 - startZ).rotate(rotation));
			BossAreas.add(level, BoundingBox.fromCorners(first, last));

			if (source.getEntity() instanceof ServerPlayer player) {
				BlockPos arrival = start.relative(facing, 1);
				player.teleportTo(arrival.getX() + 0.5, arrival.getY(), arrival.getZ() + 0.5);
			}

			int total = placed;
			source.sendSuccess(() -> Component.literal("Forja do Ferreiro criada: " + total + " blocos"), true);
			return total;
		} catch (IOException | CommandSyntaxException e) {
			source.sendFailure(Component.literal("Não deu para criar a forja: " + e.getMessage()));
			return 0;
		}
	}
}
