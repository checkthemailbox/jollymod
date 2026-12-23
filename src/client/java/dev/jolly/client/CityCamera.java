package dev.jolly.client;

import dev.jolly.entity.Car;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The view from behind, in Calora and behind any car, trails what it looks at a little instead of being nailed to it: it catches up smoothly, swings
 * out behind a car in a bend, and comes back slowly after a wall pushed it in. While aiming it is almost stiff.
 */
public final class CityCamera {
	private CityCamera() {}

	private static @Nullable Vec3 at;
	private static float yaw, pitch, back, across, wide = 1, aim;
	private static long last;
	private static float step;

	public static boolean on() {
		var mc = Minecraft.getInstance();
		return (CityClient.inside() || mc.player != null && mc.player.getVehicle() instanceof Car) && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK;
	}

	/** How much of the way is made in this frame at so much a second. */
	private static float ease(float rate) {
		return 1 - (float) Math.exp(-step * rate);
	}

	/** Once a frame, before anything else here: where the view turns around. */
	public static Vec3 pivot(Vec3 eye, Entity who, float partialTicks) {
		long now = System.nanoTime();
		step = Math.min(0.1F, (now - last) / 1e9F);
		boolean cut = at == null || now - last > 500_000_000L || at.distanceToSqr(eye) > 36; // after a teleport
		last = now;
		aim = CityClient.aim(partialTicks);
		boolean car = who.getVehicle() instanceof Car;
		if (cut) {
			at = eye;
			yaw = who.getViewYRot(partialTicks);
			pitch = who.getViewXRot(partialTicks);
			back = 3.4F;
			across = car ? 0 : 0.7F;
			wide = 1;
			return at;
		}
		float flat = ease(car ? 16 : Mth.lerp(aim, 11, 30)), up = ease(car ? 10 : Mth.lerp(aim, 8, 25));
		at = new Vec3(Mth.lerp(flat, at.x, eye.x), Mth.lerp(up, at.y, eye.y), Mth.lerp(flat, at.z, eye.z));
		Vec3 behind = at.subtract(eye);
		double most = car ? 1.6 : 0.8;
		if (behind.length() > most) at = eye.add(behind.normalize().scale(most));
		float turn = ease(car ? 5.5F : Mth.lerp(aim, 26, 60));
		yaw += Mth.wrapDegrees(who.getViewYRot(partialTicks) - yaw) * turn;
		pitch += (who.getViewXRot(partialTicks) - pitch) * turn;
		across = Mth.lerp(ease(6), across, car ? 0 : Mth.lerp(aim, 0.7F, 0.95F));
		float fast = who.getVehicle() instanceof Car c ? Math.min(1, (float) c.moved().horizontalDistance() / 1.6F) : 0;
		wide = Mth.lerp(ease(2.5F), wide, 1 + fast * 0.16F);
		return at;
	}

	public static float yaw() {
		return yaw;
	}

	public static float pitch() {
		return pitch;
	}

	public static float across() {
		return across;
	}

	/** Wider at speed. */
	public static float wide() {
		return on() ? wide : 1;
	}

	/** In at once when there is a wall, and out again slowly. */
	public static float back(float free) {
		return back = free < back ? free : Mth.lerp(ease(5), back, free);
	}
}
