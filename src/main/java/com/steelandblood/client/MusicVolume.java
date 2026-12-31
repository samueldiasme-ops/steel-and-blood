package com.steelandblood.client;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;

import net.fabricmc.loader.api.FabricLoader;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A barra de volume só das músicas do mod, na tela de Música e Sons. */
public final class MusicVolume {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("steel-and-blood.properties");
	private static final String KEY = "musica";
	private static final Logger LOG = LoggerFactory.getLogger("sab");
	private static OptionInstance<Double> option;

	/** Músicas que obedecem a esta barra, e não à barra de música do Minecraft. */
	public interface Song {
	}

	private MusicVolume() {
	}

	public static OptionInstance<Double> option() {
		if (option == null) {
			option = new OptionInstance<>("options.sab.music", OptionInstance.cachedConstantTooltip(Component.translatable("options.sab.music.tooltip")),
					(caption, value) -> value == 0 ? Options.genericValueLabel(caption, Component.translatable("options.off"))
							: Options.genericValueLabel(caption, Component.literal(Math.round(value * 100) + "%")),
					OptionInstance.UnitDouble.INSTANCE, load(), value -> changed());
		}

		return option;
	}

	/** De 0 a 1, já com o volume geral do jogo. */
	public static float of(float volume) {
		return Math.clamp(volume, 0.0F, 1.0F) * option().get().floatValue()
				* Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER);
	}

	private static void changed() {
		Minecraft.getInstance().getSoundManager().refreshCategoryVolume(SoundSource.MUSIC);
		Properties properties = new Properties();
		properties.setProperty(KEY, String.valueOf(option.get()));

		try (Writer out = Files.newBufferedWriter(FILE)) {
			properties.store(out, "Steel and Blood");
		} catch (IOException e) {
			LOG.warn("Não deu para guardar o volume da música", e);
		}
	}

	private static double load() {
		if (Files.exists(FILE)) {
			try (Reader in = Files.newBufferedReader(FILE)) {
				Properties properties = new Properties();
				properties.load(in);
				return Math.clamp(Double.parseDouble(properties.getProperty(KEY, "1")), 0.0, 1.0);
			} catch (IOException | IllegalArgumentException e) {
				LOG.warn("Não deu para ler o volume da música", e);
			}
		}

		return 1;
	}
}
