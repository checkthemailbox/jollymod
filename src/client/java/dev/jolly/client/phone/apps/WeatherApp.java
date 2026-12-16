package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.Ui;
import net.minecraft.client.Minecraft;
import dev.jolly.client.phone.Canvas;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;

import java.util.Locale;

/** Weather where you stand: biome, temperature, snow, time of day and a cozy forecast. */
public class WeatherApp extends PhoneApp {
	public WeatherApp() {
		super("Weather", "weather", 0xFF3A8DFF);
	}

	@Override
	public boolean lightStatusBar() {
		return true;
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		Player p = mc.player;
		if (level == null || p == null) return;
		BlockPos pos = p.blockPosition();
		Biome biome = level.getBiome(pos).value();
		boolean snowing = level.isRaining() && biome.coldEnoughToSnow(pos, level.getSeaLevel());
		boolean raining = level.isRaining() && !snowing;
		boolean night = level.isDarkOutside();
		int top = night ? 0xFF0B1430 : snowing ? 0xFF6F8AA8 : 0xFF2F80ED;
		int bottom = night ? 0xFF243B6B : snowing ? 0xFFB8C6D6 : 0xFF7CC4FF;
		g.fillGradient(0, 0, w, h, top, bottom);
		String biomeName = level.getBiome(pos).unwrapKey().map(k -> k.identifier().getPath().replace('_', ' ')).orElse("somewhere");
		int temp = Math.round(biome.getBaseTemperature() * 30 - 8 - (night ? 5 : 0) - (float) Math.max(0, p.getY() - 90) / 8);
		Ui.centered(g, capital(biomeName), w / 2F, 44, 0xFFFFFFFF, 1.3F);
		Ui.centered(g, temp + "°", w / 2F + 4, 62, 0xFFFFFFFF, 5F);
		String cond = snowing ? "Snow" : raining ? (level.isThundering() ? "Thunderstorms" : "Rain") : night ? "Clear Night" : "Sunny";
		Ui.centered(g, cond, w / 2F, 108, 0xFFFFFFFF, 1F);
		Ui.centered(g, "H:" + (temp + 3) + "°  L:" + (temp - 6) + "°", w / 2F, 121, 0xE0FFFFFF, 0.85F);

		Ui.round(g, 10, 142, w - 20, 74, 14, 0x30000000);
		Ui.text(g, snowing ? "Snow will keep piling up. Bring a shovel!" : "Bundle up, it's winter out there.", 18, 150, 0xFFFFFFFF, 0.6F);
		g.fill(18, 161, w - 18, 162, 0x40FFFFFF);
		long time = level.getOverworldClockTime() % 24000;
		for (int i = 0; i < 6; i++) {
			int x = 18 + i * (w - 36) / 6;
			long hour = (time / 1000 + 6 + i) % 24;
			Ui.text(g, i == 0 ? "Now" : String.format(Locale.ROOT, "%02d", hour), x + 2, 168, 0xFFFFFFFF, 0.65F);
			boolean nightH = hour < 6 || hour >= 19;
			if (snowing || raining) Ui.text(g, snowing ? "❄" : "☂", x + 3, 182, 0xFFFFFFFF, 1F);
			else Ui.circle(g, x + 7, 186, 4, nightH ? 0xFFE8E8F0 : Ui.YELLOW);
			Ui.text(g, (temp - (nightH ? 4 : 0)) + "°", x + 2, 198, 0xFFFFFFFF, 0.65F);
		}
		Ui.round(g, 10, 224, (w - 26) / 2, 60, 14, 0x30000000);
		Ui.text(g, "WORLD TIME", 18, 232, 0xC0FFFFFF, 0.55F);
		long mins = (time + 6000) % 24000 * 1440 / 24000;
		Ui.text(g, String.format(Locale.ROOT, "%02d:%02d", mins / 60, mins % 60), 18, 246, 0xFFFFFFFF, 1.6F);
		Ui.round(g, 16 + (w - 26) / 2, 224, (w - 26) / 2, 60, 14, 0x30000000);
		Ui.text(g, "ALTITUDE", 24 + (w - 26) / 2, 232, 0xC0FFFFFF, 0.55F);
		Ui.text(g, "Y " + pos.getY(), 24 + (w - 26) / 2, 246, 0xFFFFFFFF, 1.6F);
	}

	private static String capital(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}
}
