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
	/** Park a car now and then in newly generated overworld chunks. */
	public boolean naturalCars = true;
	/** The light, shadows, mirrors and glow in Calora (off: the game as it is, and faster). */
	public boolean caloraShaders = true;
	/** Build roads, with bridges and tunnels, in newly generated overworld chunks. */
	public boolean roads = true;
	/** Villagers driving on those roads, with police and now and then a road rager: at most this many cars around each player (0 = none). */
	public int trafficPerPlayer = 7;
	/** Whoever is hurt bleeds. */
	public boolean blood = true;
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
