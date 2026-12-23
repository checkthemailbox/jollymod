package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Car;
import dev.jolly.entity.CarRecords;
import dev.jolly.entity.JabbaTrips;
import dev.jolly.entity.JabbaWorker;
import dev.jolly.net.Net;
import dev.jolly.world.Roads;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * The mechanic, called with the phone's Roadside app. He drives up in his own car, music on, takes the player and their
 * damaged car in tow to his garage, fixes it there, and drives them back to where it broke down. If there is no garage about
 * he puts one up nearby (see PopUp). Only the ends of each way are driven, along the road or on the straightest line over
 * the land; in between the view goes dark, however far the garage is.
 * His car is moved from here, not by its engine.
 */
public final class Tow {
	private Tow() {}

	public enum Part { CALLED, COMING, WAITING, LEAVING, DARK, ARRIVING, IN, FIXING, OUT, BYE }

	/** Blocks per tick (54 km/h), how fast he gets there, the length of the rope, and how near a car must be to be seen to. */
	private static final double CRUISE = 0.75, PULL = 0.012, ROPE = 7, NEAR = 64;
	private static final int ROLL = 60;

	/** Where he stops and which way he drives, how far there is room before and after that, and the road he follows, if any. */
	private record Line(Vec3 stop, Vec3 dir, double in, double out, @Nullable Lane lane) {
		Vec3 at(double s) {
			return lane == null ? stop.add(dir.scale(s)) : lane.at(s, stop.y);
		}

		float yaw(double s) {
			Vec3 to = at(s + 1).subtract(at(s - 1));
			return (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
		}
	}

	/** A side of a road (see Roads): from a place along it, one way or the other, so far from its middle. */
	private record Lane(Roads roads, boolean alongZ, int road, double from, int way, double side) {
		Vec3 at(double s, double y) {
			double along = from + way * s, across = roads.centre(alongZ, road, along) + side;
			return alongZ ? new Vec3(across, y, along) : new Vec3(along, y, across);
		}
	}

	private static final class Trip {
		UUID carId;
		Part part = Part.CALLED;
		/** Ticks in this part. */
		int age;
		/** On the way back, with the car fixed. */
		boolean back;
		ServerLevel level, crashLevel, shopLevel;
		Vec3 crash;
		/** The garage's corner (see Roadside), or null when he has to put one up. */
		BlockPos shop;
		Car tow, broken;
		JabbaWorker jabba;
		Line line;
		double s, v;
		Vec3 from;
		float fromYaw;
		boolean dark;
	}

	private static final Map<UUID, Trip> trips = new HashMap<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.MechanicC2S.TYPE, (p, c) -> call(c.player()));
		ServerTickEvents.END_SERVER_TICK.register(server -> trips.entrySet().removeIf(e -> {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			if (p != null && p.isAlive() && !over(p, e.getValue())) return false;
			end(p, e.getValue());
			return true;
		}));
		// before the player is saved: his car must not be saved with them
		ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> {
			Trip t = trips.remove(h.player.getUUID());
			if (t != null) end(h.player, t);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			trips.forEach((who, t) -> end(server.getPlayerList().getPlayer(who), t));
			trips.clear();
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			Trip t = trips.get(entity.getUUID());
			return t == null || t.part != Part.LEAVING && t.part != Part.DARK && t.part != Part.ARRIVING || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
		});
	}

	/** What he is doing for a player, or null. */
	public static @Nullable Part part(ServerPlayer p) {
		Trip t = trips.get(p.getUUID());
		return t == null ? null : t.part;
	}

	private static void say(ServerPlayer p, String text) {
		p.sendSystemMessage(Component.literal("<Jabba the Mechanic> " + text));
	}

	private static boolean damaged(Car car) {
		return car.wear() > 0 || car.lost() != 0;
	}

	public static void call(ServerPlayer p) {
		if (!p.isAlive() || p.isSpectator() || Rides.on(p) || Theft.busy(p)) return;
		if (trips.containsKey(p.getUUID())) {
			say(p, "I'm already on your job!");
			return;
		}
		Car broken = null;
		for (var e : CarRecords.get(p.level().getServer()).of(p.getUUID())) {
			Car car = CarRecords.find(p.level().getServer(), e.getValue());
			if (car == null || car.level() != p.level() || car.locked() || car.hauled || !damaged(car) || car.distanceTo(p) > NEAR) continue;
			if (broken == null || car.distanceToSqr(p) < broken.distanceToSqr(p)) broken = car;
		}
		if (broken == null) say(p, "I don't see a damaged car of yours near you. Stand by it and call me again!");
		else if (!(Math.abs(ground(p.level(), broken.getX(), broken.getZ(), broken.getY()) - broken.getY()) < 3)) say(p, "I can't drive to your car there. It has to stand on the ground!");
		else {
			BlockPos shop = near(p);
			if (shop == null && PopUp.find(p.level(), p.blockPosition()) == null && (shop = Roadside.garage(p.level().getServer(), p.blockPosition())) == null && p.level().dimension() == net.minecraft.world.level.Level.OVERWORLD) {
				say(p, "There's no free ground for my garage anywhere near you. Call me again from somewhere else!");
				return;
			}
			Trip t = new Trip();
			t.carId = broken.carId();
			t.broken = broken;
			t.level = t.crashLevel = p.level();
			t.crash = broken.position();
			t.shop = shop;
			t.shopLevel = p.level().getServer().overworld();
			trips.put(p.getUUID(), t);
			say(p, "Stay right there, I'm on my way. You'll hear me coming!");
		}
	}

	/** A garage of the world's own that is close enough to be loaded, or null. */
	private static @Nullable BlockPos near(ServerPlayer p) {
		BlockPos shop = p.level().dimension() != net.minecraft.world.level.Level.OVERWORLD ? null : Roadside.garage(p.level().getServer(), p.blockPosition());
		return shop != null && shop.closerThan(p.blockPosition(), 200) && JabbaTrips.ready(p.level(), shop.getX(), shop.getZ()) ? shop : null;
	}

	private static void next(Trip t, Part part) {
		t.part = part;
		t.age = 0;
	}

	/** One tick; true once he is done. */
	private static boolean over(ServerPlayer p, Trip t) {
		t.age++;
		if (t.part != Part.DARK && p.level() != t.level) return true; // somebody took them elsewhere
		if (t.part != Part.DARK && t.part != Part.BYE && t.broken.isRemoved()) return true;
		if (t.tow != null && (t.tow.isRemoved() || t.jabba.isRemoved())) return true;
		switch (t.part) {
			case CALLED -> {
				if (t.age < 60) return false;
				t.crash = t.broken.position();
				if (!set(t, p, 110, 60)) {
					say(p, "Sorry, I can't find a way to you there!");
					return true;
				}
				next(t, Part.COMING);
			}
			case COMING -> {
				if (!drive(t, true)) return false;
				say(p, "There you are! Hop in, I'll tow your car to my shop.");
				next(t, Part.WAITING);
			}
			case WAITING -> {
				t.tow.guest = p.getUUID();
				if (p.getVehicle() == t.tow) {
					hook(t);
					next(t, Part.LEAVING);
				} else if (t.back ? p.getVehicle() == t.broken : t.broken.position().distanceTo(t.crash) > 16) {
					say(p, t.back ? "Driving yourself? Take care out there!" : "It still drives? Then you don't need me!");
					return leave(t);
				} else if (t.age > 3600) {
					say(p, "I can't wait all day. Call me when you need me!");
					return leave(t);
				}
			}
			case LEAVING -> {
				if (p.getVehicle() != t.tow) { // got out on the way
					unhook(t);
					settle(t);
					return leave(t);
				}
				boolean end = drive(t, false);
				if (!t.dark && t.s > t.line.out - 18) fade(p, t, true);
				if (t.dark && (end || t.s > t.line.out - 2)) {
					t.broken.refreshRecord();
					gone(t);
					if (t.shop == null) {
						t.shop = PopUp.find(t.crashLevel, BlockPos.containing(t.crash));
						if (t.shop != null) {
							t.shopLevel = t.crashLevel;
							PopUp.build(t.shopLevel, t.shop);
						} else if ((t.shop = Roadside.garage(p.level().getServer(), BlockPos.containing(t.crash))) == null && t.crashLevel == t.shopLevel) {
							say(p, "Somebody took the spot for my garage. Call me again!");
							return true;
						}
					}
					t.level = t.back ? t.crashLevel : t.shopLevel;
					Vec3 to = t.back ? t.crash : t.shop == null ? Dimensions.home(p).position() : Vec3.atBottomCenterOf(t.shop.offset(7, 0, 14));
					p.stopRiding();
					p.teleportTo(t.level, to.x, to.y, to.z, Set.of(), p.getYRot(), p.getXRot(), true);
					next(t, Part.DARK);
				}
			}
			case DARK -> {
				if (p.level() != t.level) return true;
				if (t.shop == null) { // called from a city without a free spot: he puts it up in the overworld, once the land there is loaded
					if (t.age < 30 || t.age < 300 && !(p.connection.hasClientLoaded() && loaded(t.level, p.blockPosition()))) return false;
					t.shop = PopUp.find(t.level, p.blockPosition());
					if (t.shop == null) {
						say(p, "I found no free ground for my garage. Your car is still where you left it!");
						p.teleportTo(t.crashLevel, t.crash.x, t.crash.y, t.crash.z, Set.of(), p.getYRot(), p.getXRot(), true);
						return true;
					}
					PopUp.build(t.level, t.shop);
					p.teleportTo(t.level, t.shop.getX() + 7.5, t.shop.getY(), t.shop.getZ() + 14.5, Set.of(), p.getYRot(), p.getXRot(), true);
					fade(p, t, true);
					t.age = 0;
					return false;
				}
				if (t.age < 30 || t.age < 160 && !(p.connection.hasClientLoaded() && loaded(t.level, p.blockPosition()))) return false;
				if (!set(t, p, 50, 60)) { // the player is there, and the car stays theirs where it was
					say(p, "Sorry, I lost my way with your car. It is still where you left it!");
					return true;
				}
				Car car = JabbaWorker.deliver(t.level, t.carId, t.line.at(t.s - ROPE).with(Direction.Axis.Y, t.tow.getY()), t.line.yaw(t.s - ROPE));
				if (car == null) return true;
				t.broken = car;
				hook(t);
				t.tow.guest = p.getUUID();
				p.startRiding(t.tow, true, true);
				next(t, Part.ARRIVING);
			}
			case ARRIVING -> {
				if (t.age == 6) fade(p, t, false);
				boolean there = drive(t, true);
				if (p.getVehicle() != t.tow && !there) return false; // got out early: he stops where he meant to
				if (!there) return false;
				t.tow.guest = null;
				if (p.getVehicle() == t.tow) p.stopRiding();
				unhook(t);
				if (t.back) settle(t);
				if (t.back) {
					say(p, "Here we are, right where you broke down. Drive safe!");
					return leave(t);
				}
				p.teleportTo(t.level, t.shop.getX() + 10.7, t.shop.getY(), t.shop.getZ() + 14.5, Set.of(), 155, 10, true); // beside the door, looking in
				say(p, "Welcome to my shop! Give me a moment with your car.");
				t.jabba.stopRiding();
				roll(t);
				next(t, Part.IN);
			}
			case IN -> {
				Vec3 bay = Vec3.atBottomCenterOf(t.shop.offset(7, 0, 6));
				boolean free = t.level.getEntitiesOfClass(Car.class, AABB.ofSize(bay, 5, 3, 7), c -> c != t.broken).isEmpty();
				if (free || t.age > 1) { // with another car in there he works on it outside
					if (!rolled(t, bay, 0)) return false;
				}
				t.broken.hauled = false;
				t.jabba.fix(p, t.broken);
				next(t, Part.FIXING);
			}
			case FIXING -> {
				if (t.jabba.busy()) return false;
				if (damaged(t.broken)) { // he had another job first
					t.jabba.fix(p, t.broken);
					return false;
				}
				say(p, "Good as new! Hop in, I'll drive you both back.");
				t.jabba.ride = t.tow;
				t.back = true;
				roll(t);
				next(t, Part.OUT);
			}
			case OUT -> {
				if (t.broken.hauled && rolled(t, t.line.at(-ROPE), t.line.yaw(-ROPE))) {
					unhook(t);
					settle(t);
				}
				if (t.broken.hauled || t.jabba.getVehicle() != t.tow && t.age < 300) return false;
				t.jabba.ride = null;
				if (t.jabba.getVehicle() != t.tow) t.jabba.startRiding(t.tow, true, true);
				t.v = 0;
				next(t, Part.WAITING);
			}
			case BYE -> {
				return drive(t, false);
			}
		}
		return false;
	}

	/** Drives off alone; the one who works at the garage goes back to his post instead. */
	private static boolean leave(Trip t) {
		t.tow.guest = null;
		next(t, Part.BYE);
		return t.jabba.atWork();
	}

	/** Whatever happened: nobody is left in his car, and theirs is free again. */
	private static void end(@Nullable ServerPlayer p, Trip t) {
		if (p != null && t.dark) fade(p, t, false);
		if (t.tow != null) {
			if (p != null && p.getVehicle() == t.tow) p.stopRiding();
			gone(t);
		}
		if (t.broken.hauled) {
			unhook(t);
			if (!t.broken.isRemoved()) settle(t);
		}
		PopUp.release(t.shop);
	}

	private static void gone(Trip t) {
		t.jabba.ride = null;
		t.jabba.stopRiding();
		if (t.jabba.atWork()) t.jabba.toPost();
		else t.jabba.discard();
		t.tow.discard();
		t.tow = null;
	}

	private static void fade(ServerPlayer p, Trip t, boolean on) {
		t.dark = on;
		if (ServerPlayNetworking.canSend(p, Net.DarkS2C.TYPE)) ServerPlayNetworking.send(p, new Net.DarkS2C(on));
	}

	// ---------- his car ----------

	/** Finds his way past the broken car or the garage's door, and puts him at its beginning. */
	private static boolean set(Trip t, ServerPlayer p, double in, double out) {
		boolean shop = t.part == Part.DARK && !t.back;
		if (shop) {
			Vec3 door = Vec3.atBottomCenterOf(t.shop.offset(7, 0, 19));
			t.line = line(t.level, d -> door.add(d.scale(ROPE + 1)), t.shop.getY(), in, out);
		} else {
			t.line = road(t.level, t.crash, in, out);
			if (t.line == null) t.line = line(t.level, d -> {
				Vec3 side = new Vec3(-d.z, 0, d.x); // past the car on the side where the player isn't
				return t.crash.add(side.scale(p.position().subtract(t.crash).dot(side) > 0 ? -3.4 : 3.4));
			}, t.crash.y, in, out);
		}
		if (t.line == null) return false;
		Car tow = JollyRegistry.CAR.create(t.level, EntitySpawnReason.TRIGGERED);
		if (tow == null) return false;
		t.s = -t.line.in;
		t.v = CRUISE;
		tow.setKind(Car.Kind.CYBERTRUCK);
		tow.traffic = tow.hauled = true;
		Vec3 at = t.line.at(t.s);
		double y = t.line.lane == null ? height(t.level, at.x, at.z) : t.line.lane.roads.height(t.line.lane.alongZ, t.line.lane.road, t.line.lane.from + t.line.lane.way * t.s) + 1;
		tow.snapTo(at.x, under(t.level, at.x, at.z, y), at.z, t.line.yaw(t.s), 0);
		t.jabba = shop ? JabbaWorker.mechanic(t.level, t.shop) : JabbaWorker.driver(t.level, tow.blockPosition(), t.line.yaw(t.s));
		if (t.jabba == null) return false;
		t.level.addFreshEntity(tow);
		t.jabba.snapTo(at.x, tow.getY(), at.z, t.line.yaw(t.s), 0);
		t.jabba.startRiding(tow, true, true);
		t.tow = tow;
		return true;
	}

	/** One tick along his way, to the stop or to its end; true once there. */
	private static boolean drive(Trip t, boolean stop) {
		double left = (stop ? 0 : t.line.out) - t.s;
		t.v = Math.min(Math.min(CRUISE, t.v + PULL), stop ? Math.sqrt(2 * PULL * Math.max(0, left)) + 0.02 : CRUISE);
		if (left <= t.v) t.v = Math.max(0, left);
		t.s += t.v;
		put(t.level, t.tow, t.line.at(t.s), t.line.yaw(t.s), 0.5);
		if (t.broken.hauled) { // on the rope, like a trailer
			Vec3 way = t.tow.position().subtract(t.broken.position()).multiply(1, 0, 1);
			if (way.length() > ROPE) put(t.level, t.broken, t.tow.position().subtract(way.normalize().scale(ROPE)),
				Mth.approachDegrees(t.broken.getYRot(), (float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG), 6), 0.5);
		}
		return left <= t.v + 0.01;
	}

	/** Moves a car over the ground, gently up and down. */
	private static void put(ServerLevel level, Car car, Vec3 to, float yaw, double quick) {
		double y = car.getY(), h = under(level, to.x, to.z, y);
		if (!Double.isNaN(h)) y += Mth.clamp((h - y) * quick, -0.4, 0.4);
		car.setPos(to.x, y, to.z);
		car.setYRot(yaw);
		car.setOnGround(true);
	}

	/** Sets their car down on its wheels where it can be driven away: where it is, or the nearest place that will do. */
	private static void settle(Trip t) {
		Car car = t.broken;
		Vec3 at = car.position();
		float yaw = car.getYRot();
		for (double far = 0; far <= 24; far++) for (int i = 0; i < (far == 0 ? 1 : 16); i++) {
			double a = i * Math.PI / 8, x = at.x + Math.cos(a) * far, z = at.z + Math.sin(a) * far, y = under(t.level, x, z, at.y);
			if (!safe(t.level, car, x, y, z)) continue;
			float turn = Float.NaN;
			for (int k = 0; k < 8 && Float.isNaN(turn); k++) { // its nose where there is room to go
				float way = yaw + (k + 1) / 2 * (k % 2 == 0 ? 45 : -45);
				Vec3 go = new Vec3(-Mth.sin(way * Mth.DEG_TO_RAD), 0, Mth.cos(way * Mth.DEG_TO_RAD));
				boolean room = true;
				double last = y;
				for (int s = 2; s <= 10 && room; s += 2) {
					double next = under(t.level, x + go.x * s, z + go.z * s, last);
					room = Math.abs(next - last) <= 1.1 && safe(t.level, car, x + go.x * s, next, z + go.z * s);
					last = next;
				}
				if (room) turn = way;
			}
			if (Float.isNaN(turn)) continue;
			car.snapTo(x, y + 0.02, z, turn, 0);
			car.setDeltaMovement(Vec3.ZERO);
			car.setTilt(false, 0, 0);
			car.setGear(1);
			car.refreshRecord();
			return;
		}
		car.setPos(at.x, height(t.level, at.x, at.z) + 0.02, at.z); // nowhere is good: on top, at least
	}

	/** Whether a car fits there: on dry, fairly level ground, and nothing in it. */
	private static boolean safe(ServerLevel level, Car car, double x, double y, double z) {
		if (Double.isNaN(y)) return false;
		AABB box = AABB.ofSize(new Vec3(x, y + 0.8, z), 2, 1.5, 2);
		return level.noBlockCollision(null, box) && !level.containsAnyLiquid(box.move(0, -0.5, 0)) && !level.noBlockCollision(null, box.move(0, -0.4, 0))
			&& y - Math.min(Math.min(ground(level, x - 0.95, z - 0.95, y), ground(level, x + 0.95, z + 0.95, y)), Math.min(ground(level, x - 0.95, z + 0.95, y), ground(level, x + 0.95, z - 0.95, y))) < 1.1
			&& level.getEntitiesOfClass(Car.class, box.inflate(1), c -> c != car && !c.isRemoved() && !c.hauled).isEmpty();
	}

	private static void hook(Trip t) {
		t.broken.ejectPassengers();
		t.broken.setLocked(true);
		t.broken.setTilt(false, 0, 0);
		t.broken.hauled = true;
		t.broken.setTowedBy(t.tow);
		t.level.playSound(null, t.broken.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.NEUTRAL, 1, 0.8F);
	}

	private static void unhook(Trip t) {
		t.broken.setTowedBy(null);
		t.broken.hauled = false;
		t.broken.setLocked(false);
		t.broken.refreshRecord();
	}

	/** Begins to push the car in or out through the garage's door. */
	private static void roll(Trip t) {
		t.broken.setLocked(true);
		t.broken.hauled = true;
		t.from = t.broken.position();
		t.fromYaw = t.broken.getYRot();
	}

	/** One tick of that, round the point in front of the door; true once there. */
	private static boolean rolled(Trip t, Vec3 to, float yaw) {
		float f = Math.min(1, t.age / (float) ROLL);
		f = f * f * (3 - 2 * f);
		Vec3 door = Vec3.atBottomCenterOf(t.shop.offset(7, 0, 18));
		Vec3 at = t.from.lerp(door, f).lerp(door.lerp(to, f), f);
		double end = t.part == Part.OUT ? under(t.level, to.x, to.z, t.from.y) : to.y;
		t.broken.setPos(at.x, Mth.lerp(f, t.from.y, end), at.z);
		t.broken.setYRot(Mth.rotLerp(f, t.fromYaw, yaw));
		t.broken.setOnGround(true);
		return t.age >= ROLL;
	}

	// ---------- the land ----------

	/** How high the ground is, or NaN where the land isn't loaded. */
	private static double height(ServerLevel level, double x, double z) {
		if (!JabbaTrips.ready(level, Mth.floor(x), Mth.floor(z))) return Double.NaN;
		BlockPos under = new BlockPos(Mth.floor(x), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z)) - 1, Mth.floor(z));
		double top = level.getBlockState(under).getCollisionShape(level, under).max(Direction.Axis.Y);
		return under.getY() + (top > 0 && top < 1 ? top : 1);
	}

	/** The ground a car at about this height would come down on: also in a tunnel, and not on top of a tree. */
	private static double ground(ServerLevel level, double x, double z, double from) {
		if (!JabbaTrips.ready(level, Mth.floor(x), Mth.floor(z))) return Double.NaN;
		int top = Mth.floor(from + 2);
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(Mth.floor(x), top, Mth.floor(z));
		for (; at.getY() > top - 14; at.move(Direction.DOWN)) {
			var state = level.getBlockState(at);
			if (state.is(net.minecraft.tags.BlockTags.LEAVES) || state.is(net.minecraft.tags.BlockTags.LOGS)) continue;
			double high = state.getCollisionShape(level, at).max(Direction.Axis.Y);
			if (!state.getFluidState().isEmpty()) high = Math.max(high, 0.9);
			if (high > 0) return at.getY() == top ? height(level, x, z) : at.getY() + Math.min(1, high);
		}
		return height(level, x, z);
	}

	/** The same for its whole width: the highest ground under its middle and its corners, or it would stand in a slope. */
	private static double under(ServerLevel level, double x, double z, double from) {
		double most = ground(level, x, z, from);
		for (int i = 0; i < 4; i++) most = Math.max(most, ground(level, x + (i % 2 == 0 ? 0.98 : -0.98), z + (i < 2 ? 0.98 : -0.98), from));
		return most;
	}

	private static boolean loaded(ServerLevel level, BlockPos at) {
		for (int x = -48; x <= 48; x += 16) for (int z = -48; z <= 48; z += 16)
			if (!JabbaTrips.ready(level, at.getX() + x, at.getZ() + z)) return false;
		return level.areEntitiesLoaded(ChunkPos.containing(at).pack()) && level.isPositionEntityTicking(at);
	}

	/** Along the road that a car stands on, on the side of it where the car isn't; null if it isn't on a road. */
	private static @Nullable Line road(ServerLevel level, Vec3 car, double in, double out) {
		Roads roads = Roads.of(level);
		if (roads == null) return null;
		for (boolean alongZ : new boolean[] {true, false}) {
			int k = roads.nearest(alongZ, car.x, car.z);
			double off = roads.across(alongZ, k, car.x, car.z), from = alongZ ? car.z : car.x;
			if (Math.abs(off) > Roads.HALF + 1 || Math.abs(roads.height(alongZ, k, from) + 1 - car.y) > 3) continue;
			double side = off > 0 ? Math.min(-Roads.LANE, off - 3.6) : Math.max(Roads.LANE, off + 3.6);
			Lane lane = new Lane(roads, alongZ, k, from, (side > 0) == alongZ ? -1 : 1, side); // people drive on the right
			double[] far = new double[2];
			for (int way = 0; way < 2; way++) for (double s = 0; s <= (way == 0 ? in : out); s += 2) {
				double along = from + lane.way * (way == 0 ? -s : s);
				if (!Traffic.asphalt(level, roads, alongZ, k, along)) break;
				far[way] = s;
			}
			if (far[0] >= 30 && far[1] >= 30) return new Line(lane.at(0, car.y), Vec3.ZERO, far[0], far[1], lane);
		}
		return null;
	}

	/**
	 * The flattest and longest of 16 straight ways through a stop; stop tells where it is for a direction. Null if there is none.
	 * shortcut: a straight line that climbs over what it can't avoid, find a real way round if that looks silly in a town.
	 */
	private static @Nullable Line line(ServerLevel level, UnaryOperator<Vec3> stop, double y, double in, double out) {
		Line best = null;
		double least = Double.MAX_VALUE;
		for (int i = 0; i < 16; i++) {
			double a = i * Math.PI / 8;
			Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a)), at = stop.apply(dir);
			double[] far = new double[2];
			double cost = 0;
			for (int way = 0; way < 2; way++) {
				double last = y;
				for (double s = 0; s <= (way == 0 ? in : out); s++) {
					Vec3 spot = at.add(dir.scale(way == 0 ? -s : s));
					double h = height(level, spot.x, spot.z);
					if (Double.isNaN(h) || !level.isPositionEntityTicking(BlockPos.containing(spot))) break;
					double step = Math.abs(h - last);
					cost += step > 1.01 ? 4 * step : step * 0.5;
					if (!level.getFluidState(BlockPos.containing(spot.x, h - 0.5, spot.z)).isEmpty()) cost += 1;
					last = h;
					far[way] = s;
				}
			}
			cost += (in + out - far[0] - far[1]) * 0.3;
			if (far[0] < 16 || far[1] < 16 || cost >= least) continue;
			least = cost;
			best = new Line(at, dir, far[0], far[1], null);
		}
		return best;
	}
}
