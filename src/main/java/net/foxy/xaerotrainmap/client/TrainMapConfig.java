package net.foxy.xaerotrainmap.client;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.fabricmc.loader.api.FabricLoader;
import net.foxy.xaerotrainmap.XaeroTrainMap;

/**
 * Small client config replacing the Create 6 client config options this mod
 * used to depend on ({@code showTrainMapOverlay} and {@code trainMapColorTheme}).
 */
public class TrainMapConfig {

	public enum Theme {
		PURPLE,
		GREY,
		WHITE
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir()
		.resolve("xaerotrainmap-client.json");

	private static TrainMapConfig instance;

	public boolean showTrainMapOverlay = true;
	public String trainMapColorTheme = Theme.PURPLE.name();

	public static TrainMapConfig get() {
		if (instance == null)
			load();
		return instance;
	}

	public static void load() {
		TrainMapConfig loaded = new TrainMapConfig();
		if (Files.exists(PATH)) {
			try (Reader reader = Files.newBufferedReader(PATH, StandardCharsets.UTF_8)) {
				TrainMapConfig fromDisk = GSON.fromJson(reader, TrainMapConfig.class);
				if (fromDisk != null)
					loaded = fromDisk;
			} catch (Exception e) {
				XaeroTrainMap.LOGGER.warn("Could not read {}", PATH, e);
			}
		}
		instance = loaded;
		save();
	}

	public static void save() {
		if (instance == null)
			return;
		try {
			Files.createDirectories(PATH.getParent());
			try (Writer writer = Files.newBufferedWriter(PATH, StandardCharsets.UTF_8)) {
				GSON.toJson(instance, writer);
			}
		} catch (IOException e) {
			XaeroTrainMap.LOGGER.warn("Could not write {}", PATH, e);
		}
	}

	public Theme theme() {
		try {
			return Theme.valueOf(trainMapColorTheme);
		} catch (Exception e) {
			return Theme.PURPLE;
		}
	}

	public void toggleOverlay() {
		showTrainMapOverlay = !showTrainMapOverlay;
		save();
	}
}
