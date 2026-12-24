package dev.jolly.feature;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import dev.jolly.entity.Car;
import net.minecraft.server.level.ServerLevel;

/** What the game of whoever drives a car tells the server, and the other way round. */
public final class Cars {
	private Cars() {}

	public static void init() {
		Car.shoveDriver = (driver, car, push, turn, roll) -> {
			if (ServerPlayNetworking.canSend(driver, dev.jolly.net.Net.CarShoveS2C.TYPE))
				ServerPlayNetworking.send(driver, new dev.jolly.net.Net.CarShoveS2C(car.getId(), (float) push.x, (float) push.y, (float) push.z, turn, roll));
		};
		// the driver shifted gears
		ServerPlayNetworking.registerGlobalReceiver(dev.jolly.net.Net.CarGearC2S.TYPE, (pkt, ctx) -> {
			if (ctx.player().level().getEntity(pkt.car()) instanceof Car car && car.getControllingPassenger() == ctx.player()) car.setGear(pkt.gear());
		});
		// the driver's game felt a crash: the car (and the one it hit) take the damage
		ServerPlayNetworking.registerGlobalReceiver(dev.jolly.net.Net.CarCrashC2S.TYPE, (pkt, ctx) -> {
			var player = ctx.player();
			if (!(player.level() instanceof ServerLevel level) || !(level.getEntity(pkt.car()) instanceof Car car) || car.getControllingPassenger() != player) return;
			double impact = Math.min(Float.isFinite(pkt.impact()) ? pkt.impact() : 0, car.kind().maxSpeed * 1.2);
			net.minecraft.world.phys.Vec3 dir = new net.minecraft.world.phys.Vec3(pkt.dirX(), 0, pkt.dirZ());
			net.minecraft.world.phys.Vec3 hit = new net.minecraft.world.phys.Vec3(pkt.hitX(), 0, pkt.hitZ());
			if (!(dir.lengthSqr() > 0.01) || !Double.isFinite(dir.x) || !Double.isFinite(dir.z) || !(hit.lengthSqr() < 9)) return;
			dir = dir.normalize();
			car.collided(level, impact, dir, hit, pkt.victim() >= 0 && level.getEntity(pkt.victim()) instanceof Car other && other != car && other.distanceToSqr(car) < 8 * 8 ? other : null);
		});
		// the driver's car tips over: everyone else must see it
		ServerPlayNetworking.registerGlobalReceiver(dev.jolly.net.Net.CarTiltC2S.TYPE, (pkt, ctx) -> {
			if (Float.isFinite(pkt.flip()) && Float.isFinite(pkt.nose()) && ctx.player().level().getEntity(pkt.car()) instanceof Car car && car.getControllingPassenger() == ctx.player())
				car.setTilt(pkt.tumbling(), pkt.flip(), pkt.nose());
		});
	}
}
