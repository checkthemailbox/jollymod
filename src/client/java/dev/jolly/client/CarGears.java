package dev.jolly.client;

import dev.jolly.entity.Car;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

/**
 * The manual gearbox from the driver's seat: scroll up to shift up (R, N, 1 ... 5), down to shift down. The new gear
 * shows on the dashboard at once and goes to the server, which tells everyone else (for the lever and the engine note).
 */
public final class CarGears {
	private CarGears() {}

	private static double scrolled;

	/** The car the local player drives, if any. */
	public static @Nullable Car driving() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.player.getVehicle() instanceof Car car && car.getControllingPassenger() == mc.player ? car : null;
	}

	/** True if it was a gear shift (the hotbar stays as it is). */
	public static boolean onScroll(double y) {
		Minecraft mc = Minecraft.getInstance();
		Car car = driving();
		if (car == null || mc.gui.screen() != null || mc.player.isSpectator()) return false;
		// a trackpad sends small steps: every whole notch is one shift
		if (scrolled != 0 && Math.signum(y) != Math.signum(scrolled)) scrolled = 0;
		scrolled += y;
		int steps = (int) scrolled;
		scrolled -= steps;
		if (steps != 0) shift(car, car.gear() + Integer.signum(steps));
		return true;
	}

	public static void shift(Car car, int gear) {
		gear = Math.max(Car.REVERSE, Math.min(Car.TOP_GEAR, gear));
		if (gear == car.gear()) return;
		car.localGear = gear;
		ClientPlayNetworking.send(new Net.CarGearC2S(car.getId(), gear));
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.playSound(SoundEvents.LEVER_CLICK, 0.25F, gear > 0 ? 1.4F : 1.1F);
	}

	public static String name(int gear) {
		return gear < 0 ? "R" : gear == 0 ? "N" : Integer.toString(gear);
	}
}
