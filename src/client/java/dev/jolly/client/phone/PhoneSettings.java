package dev.jolly.client.phone;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.jolly.JollyMod;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Everything the Settings app can change, saved to config/jollymod-phone.json. */
public class PhoneSettings {
	public int wallpaper = 0;
	public int phoneColor = 0;
	public boolean darkMode = true;
	public float brightness = 1.0F;
	public float phoneSize = 1.0F;
	public boolean sounds = true;
	public boolean haptics = true;
	public boolean doNotDisturb = false;
	public boolean airplaneMode = false;
	public boolean notifications = true;
	public boolean batteryPercent = true;
	public boolean clock24h = false;
	public boolean lockScreen = true;
	public boolean showPocketsHud = true;
	public boolean snowOnWallpaper = true;
	public String homepage = "https://www.google.com";
	public String deviceName = "";
	public List<String> notes = new ArrayList<>(List.of("Christmas list:\n- presents for everyone\n- cookies for Santa\n- carrots for Rudolph"));
	public List<String> bookmarks = new ArrayList<>(List.of("https://www.google.com", "https://www.youtube.com", "https://minecraft.wiki", "https://www.noradsanta.org"));

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("jollymod-phone.json");
	}

	public static PhoneSettings load() {
		try {
			if (Files.exists(file())) {
				PhoneSettings s = GSON.fromJson(Files.readString(file()), PhoneSettings.class);
				if (s != null) return s;
			}
		} catch (Exception e) {
			JollyMod.LOG.warn("Could not read phone settings, using defaults", e);
		}
		return new PhoneSettings();
	}

	public void save() {
		try {
			Files.writeString(file(), GSON.toJson(this));
		} catch (Exception e) {
			JollyMod.LOG.warn("Could not save phone settings", e);
		}
	}
}
