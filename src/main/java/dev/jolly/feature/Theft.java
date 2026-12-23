package dev.jolly.feature;

import dev.jolly.entity.Car;
import dev.jolly.entity.Motorist;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Somebody takes a car from its driver: they walk round to the driver's door (their own game does that, along a path from here), and
 * then everybody near sees one of two animations, through the door or through the window. What it leads to happens here, at the
 * moments the animation (see Clip) names: the driver out on the street, the thief at the wheel.
 */
public final class Theft {
	private Theft() {}

	private static final class Job {
		Car car;
		ServerPlayer thief;
		Motorist victim;
		Clip clip;
		Vec3 door;
		/** Ticks on the way to the door, and since the animation began. */
		int walked, age = -1;
	}

	private static final List<Job> jobs = new ArrayList<>();

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> jobs.removeIf(Theft::over));
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> jobs.clear());
	}

	public static boolean busy(Entity thief) {
		return jobs.stream().anyMatch(j -> j.thief == thief);
	}

	/** Whether a car has to stand still for it. */
	public static boolean holds(@Nullable Entity car) {
		return jobs.stream().anyMatch(j -> j.car == car && (j.age < 0 || j.age < j.clip.mark("seated") * 20));
	}

	/** From the space of the animations and the car's model (y up, the front at -z, the driver at -x) into the world. */
	public static Vec3 world(Vec3 car, float yaw, Vec3 v) {
		return new Vec3(-v.x, v.y, -v.z).yRot(-yaw * Mth.DEG_TO_RAD).add(car);
	}

	/** The animations are made for the Civic: how far everybody moves for another car's seat. The height only counts as far as they sit in it. */
	public static Vec3 shift(Car.Kind kind) {
		Vec3 a = kind.seat(0), b = Car.Kind.CIVIC_TYPE_R.seat(0);
		return new Vec3(b.x - a.x, a.y - b.y, b.z - a.z);
	}

	private static Vec3 spot(Job j, String who, float t) {
		Clip.Key k = j.clip.at(who + ".root", t);
		Vec3 s = shift(j.car.kind());
		return world(j.car.position(), j.car.getYRot(), new Vec3(k.at().x + s.x, 0, k.at().z + s.z));
	}

	/** False if it can't be done here (no room at the door): then the driver is out at once. */
	public static boolean start(ServerPlayer thief, Car car, Motorist victim) {
		if (busy(thief) || holds(car) || thief.isPassenger() || !ServerPlayNetworking.canSend(thief, Net.WalkS2C.TYPE)) return false;
		Job j = new Job();
		j.car = car;
		j.thief = thief;
		j.victim = victim;
		// with a gun in the hand, or every other time, the window goes
		j.clip = Clip.of(Guns.held(thief) != null || thief.getRandom().nextBoolean() ? "steal_smash" : "steal_door");
		j.door = spot(j, "thief", 0);
		List<Vec3> way = way(j);
		if (way == null) return false;
		City.getOut(car, victim);
		jobs.add(j);
		ServerPlayNetworking.send(thief, new Net.WalkS2C(way));
		return true;
	}

	/** Round the car to the driver's door, on the shorter side that is free; null if there is none. */
	private static @Nullable List<Vec3> way(Job j) {
		if (!free(j, j.door)) return null;
		Vec3 d = j.thief.position().subtract(j.car.position()).yRot(j.car.getYRot() * Mth.DEG_TO_RAD);
		double x = -d.x, z = -d.z;
		if (x < -1.2) return List.of(j.door);
		List<Vec3> best = null;
		double least = 1e9;
		for (double end : new double[] {-3, 3}) {
			List<Vec3> way = new ArrayList<>();
			if (Math.abs(z) < 2.8 && x > 1) way.add(world(j.car.position(), j.car.getYRot(), new Vec3(Math.max(1.6, x), 0, end)));
			else way.add(world(j.car.position(), j.car.getYRot(), new Vec3(Mth.clamp(x, -1.6, 1.6), 0, end)));
			way.add(world(j.car.position(), j.car.getYRot(), new Vec3(-1.6, 0, end)));
			way.add(j.door);
			if (!way.stream().allMatch(p -> free(j, p))) continue;
			double far = Math.abs(z - end);
			if (far < least) {
				least = far;
				best = way;
			}
		}
		return best;
	}

	private static boolean free(Job j, Vec3 at) {
		return j.car.level().noBlockCollision(null, AABB.ofSize(at.add(0, 1.2, 0), 0.6, 1.5, 0.6));
	}

	private static boolean over(Job j) {
		ServerLevel level = j.thief.level();
		if (j.thief.isRemoved() || !j.thief.isAlive() || j.car.isRemoved() || j.car.level() != level || j.thief.distanceToSqr(j.car) > 12 * 12) {
			Net.near(level, j.car.position(), new Net.SceneS2C("", j.car.getId(), j.thief.getId(), -1, j.car.position(), 0, false));
			return true;
		}
		if (j.age < 0) { // on the way to the door
			boolean there = j.thief.position().subtract(j.door).horizontalDistance() < 0.35;
			if (!there && ++j.walked < 80) return false;
			if (!there || j.victim.getVehicle() != j.car) { // something was in the way, or the driver left by themself
				if (j.victim.getVehicle() == j.car) j.victim.thrownOut(j.thief);
				ServerPlayNetworking.send(j.thief, new Net.WalkS2C(List.of()));
				return true;
			}
			Net.near(level, j.car.position(), new Net.SceneS2C(j.clip.name, j.car.getId(), j.thief.getId(), j.victim.getId(), j.car.position(), j.car.getYRot(), false));
		}
		j.age++;
		if (at(j, "smash")) j.car.setLost(j.car.lost() | Car.BROKEN_WINDOW);
		if (at(j, "out") && j.victim.getVehicle() == j.car) {
			j.victim.thrownOut(j.thief);
			Vec3 to = spot(j, "victim", j.clip.seconds);
			if (free(j, to)) j.victim.snapTo(to.x, to.y, to.z, j.car.getYRot() + 70, 0);
			j.victim.dazed = (int) (j.clip.seconds * 20) - j.age;
		}
		if (at(j, "close")) j.thief.startRiding(j.car);
		return j.age > j.clip.seconds * 20;
	}

	private static boolean at(Job j, String moment) {
		return j.clip.marks.containsKey(moment) && j.age == Math.round(j.clip.mark(moment) * 20);
	}
}
