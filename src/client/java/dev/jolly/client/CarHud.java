package dev.jolly.client;

import dev.jolly.entity.Car;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * The dashboard, bottom right while you drive: speed, the gearbox (R N 1 2 3 4 5, the gear you're in lit up), the fuel
 * gauge and how damaged the car is.
 */
public final class CarHud {
	private CarHud() {}

	private static @Nullable Car last;

	/** Keeps the gear the driver picks in step with the car's: the car's own gear when they take the wheel. */
	public static void tick(Minecraft mc) {
		Car car = CarGears.driving();
		if (car != last) {
			if (last != null) last.localGear = Integer.MIN_VALUE;
			if (car != null && car.localGear == Integer.MIN_VALUE) car.localGear = car.gear(); // the car's own, unless they already shifted
			last = car;
		}
		// a quick tap of Space still pulls the handbrake, for a moment (holding it keeps it on)
		if (car != null) while (mc.options.keyJump.consumeClick()) car.handbrakeTap = Math.max(car.handbrakeTap, 4);
	}

	public static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		Car car = mc.player != null && mc.player.getVehicle() instanceof Car c ? c : null;
		if (car == null) return;
		boolean driver = car.getControllingPassenger() == mc.player;
		Font font = mc.font;
		int w = 124, h = 52, x = g.guiWidth() - w - 6, y = g.guiHeight() - h - 32; // bottom right, clear of the chat and the pocket slot
		g.fill(x, y, x + w, y + h, 0xB0101014);
		g.fill(x, y, x + w, y + 1, 0x60FFFFFF);

		// speed
		int kmh = Math.round(Math.abs(car.clientSpeed) * (float) Car.KMH);
		text(g, font, Integer.toString(kmh), x + 6, y + 5, 0xFFFFFFFF, 1.6F);
		text(g, "km/h", font, x + 8 + Math.round(font.width(Integer.toString(kmh)) * 1.6F), y + 10, 0xFFA0A0A8, 0.7F);

		// the gearbox
		int gear = car.gear();
		for (int i = Car.REVERSE; i <= Car.TOP_GEAR; i++) {
			int gx = x + 58 + (i + 1) * 9, gy = y + 5;
			boolean on = i == gear;
			int lit = i < 0 ? 0xFFE0453A : i == 0 ? 0xFFF2C230 : 0xFF34C759;
			g.fill(gx, gy, gx + 8, gy + 11, on ? lit : 0x40FFFFFF);
			String name = CarGears.name(i);
			g.text(font, name, gx + 4 - font.width(name) / 2, gy + 2, on ? 0xFF000000 : 0xFFB0B0B8, false);
		}
		if (driver) text(g, VrPlayers.on() ? "grips shift" : "scroll to shift", font, x + 64, y + 18, 0xFF8E8E93, 0.6F);

		// fuel
		float fuel = car.fuel();
		int fy = y + 27;
		text(g, "FUEL", font, x + 6, fy + 1, 0xFFB0B0B8, 0.7F);
		int bx = x + 30, bw = w - 66;
		g.fill(bx, fy, bx + bw, fy + 7, 0xFF2A2A30);
		int fuelColor = fuel < 0.15F ? (mc.player.tickCount / 8 % 2 == 0 ? 0xFFE0453A : 0xFF8A2A24) : fuel < 0.35F ? 0xFFF2C230 : 0xFF34C759;
		g.fill(bx, fy, bx + Math.round(bw * Mth.clamp(fuel, 0, 1)), fy + 7, fuelColor);
		text(g, Math.round(fuel * 100) + "%", font, bx + bw + 4, fy + 1, 0xFFFFFFFF, 0.7F);

		// damage
		float health = 1 - car.wear();
		int cy = y + 39;
		text(g, "CAR", font, x + 6, cy + 1, 0xFFB0B0B8, 0.7F);
		g.fill(bx, cy, bx + bw, cy + 7, 0xFF2A2A30);
		int healthColor = car.wrecked() ? 0xFFE0453A : health < 0.4F ? 0xFFFF8A1F : 0xFF3AA0FF;
		g.fill(bx, cy, bx + Math.round(bw * Mth.clamp(health, 0, 1)), cy + 7, healthColor);
		text(g, car.wrecked() ? "WRECK" : Math.round(health * 100) + "%", font, bx + bw + 4, cy + 1, car.wrecked() ? 0xFFE0453A : 0xFFFFFFFF, 0.7F);
		if (fuel <= 0) text(g, "OUT OF FUEL: right-click it with coal", font, x, y - 8, 0xFFE0453A, 0.7F);
		else if (car.wrecked()) text(g, "Take it to a mechanic to fix it", font, x, y - 8, 0xFFE0453A, 0.7F);
	}

	private static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color, float scale) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.text(font, s, 0, 0, color, true);
		g.pose().popMatrix();
	}

	private static void text(GuiGraphicsExtractor g, String s, Font font, int x, int y, int color, float scale) {
		text(g, font, s, x, y, color, scale);
	}
}
