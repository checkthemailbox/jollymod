package dev.jolly;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Server-side settings, stored in config/jollymod-server.json. */
public class JollyConfig {
	/** Close any container that shows another player's inventory or ender chest. */
	public boolean antiInvsee = true;
	/** Keep every online player in the tab list, server list ping and visible in the world. */
	public boolean antiVanish = true;
	/** Tell everyone when something tried to snoop or hide. */
	public boolean announceSnoopAttempts = true;
	/** Send enclosed ores to clients as stone, so x-ray packs and mods can't see them. */
	public boolean antiXray = true;
	/** Share of hidden blocks sent as fake ores (0 = only hide real ores, 1 = every hidden block is an ore). */
	public double antiXrayFakeOreChance = 0.15;
	/** Make every overworld biome snowy. Needs a restart; existing chunks get snow over time. */
	public boolean snowyWorld = true;
	/** Max snow layers that pile up (vanilla gamerule max_snow_accumulation_height). */
	public int snowLayers = 3;
	/** Chance per minute that clear weather turns into snowfall. */
	public double snowStartChancePerMinute = 0.15;
	/** Hang Christmas lights on tree leaves around players. */
	public boolean christmasLights = true;
	/** Fraction of exposed leaf faces that get lights. */
	public double lightDensity = 0.10;
	/** Chance Santa visits on a given night (always on Dec 24/25 real date). */
	public double santaChancePerNight = 0.30;
	public int presentsPerPlayer = 3;
	public int tpaWarmupSeconds = 5;
	public int tpaExpireSeconds = 60;
	/** /png2map: max maps per side and seconds between uploads per player. */
	public int mapArtMaxSide = 8;
	public int mapArtCooldownSeconds = 10;
	/** Dedicated server: before starting, install the newest release from GitHub and restart into it. */
	public boolean autoUpdate = true;
	/** GitHub "owner/repo" whose latest release is installed. */
	public String updateRepo = "checkthemailbox/jollymod";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public static JollyConfig load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("jollymod-server.json");
		JollyConfig cfg = new JollyConfig();
		try {
			if (Files.exists(file)) cfg = GSON.fromJson(Files.readString(file), JollyConfig.class);
			Files.writeString(file, GSON.toJson(cfg)); // writes new defaults back
		} catch (Exception e) {
			JollyMod.LOG.error("Bad config {}, using defaults", file, e);
			cfg = new JollyConfig();
		}
		return cfg;
	}
}
