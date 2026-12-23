package dev.jolly.feature;

import dev.jolly.net.Net;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The way home from the mod's dimensions, ordered with an app on the phone: Jensen drives up, the player gets in, and at the other end
 * they get out again. The car and its driver are only pictures in the players' games (see Scenes there); here is only who rides,
 * where to, and that nothing happens to them on the way.
 */
public final class Rides {
	private Rides() {}

	/** Where the player stands when the car stops beside them, in the car's space (STAND in build_anims.py). */
	private static final Vec3 STAND = new Vec3(1.7, 0, 0.72);

	private static final class Ride {
		/** On the way out of the dimension, waiting for the other world, or getting out there; and since when. */
		int part, age;
	}

	/** A place for the car: which way it stands, and whether it has to come through the air. */
	private record Place(float yaw, boolean fly) {}

	private static final Map<UUID, Ride> rides = new HashMap<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.RideC2S.TYPE, (p, c) -> call(c.player()));
		ServerTickEvents.END_SERVER_TICK.register(server -> rides.entrySet().removeIf(e -> {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			return p == null || !p.isAlive() || over(p, e.getValue());
		}));
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> rides.clear());
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !on(entity) || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY));
	}

	public static boolean on(Entity who) {
		return rides.containsKey(who.getUUID());
	}

	/** Whether a world is one that Jensen fetches people from. */
	public static boolean from(Level level) {
		return Dimensions.ALL.stream().anyMatch(place -> place.level() == level.dimension());
	}

	public static void call(ServerPlayer p) {
		if (!from(p.level()) || on(p) || Theft.busy(p) || !p.isAlive() || p.isSpectator()) return;
		if (p.isPassenger() || !p.onGround()) {
			p.sendOverlayMessage(Component.literal("Get out and stand on the ground first"));
			return;
		}
		Place place = place(p.level(), p.position());
		rides.put(p.getUUID(), new Ride());
		show(p, "ride_in", place == null ? new Place(p.getYRot(), true) : place);
	}

	private static void show(ServerPlayer p, String clip, Place place) {
		Net.near(p.level(), p.position(), new Net.SceneS2C(clip, -1, p.getId(), -1, p.position().subtract(Theft.world(Vec3.ZERO, place.yaw, STAND)), place.yaw, place.fly));
	}

	private static boolean over(ServerPlayer p, Ride r) {
		r.age++;
		if (r.part == 0) {
			if (!from(p.level())) return true; // somebody took them elsewhere
			if (r.age < Clip.of("ride_in").mark("gone") * 20) return false;
			p.setPortalCooldown();
			p.teleport(Dimensions.home(p));
			r.part = 1;
			r.age = 0;
		} else if (r.part == 1) {
			if (r.age < 5 || !p.connection.hasClientLoaded() && r.age < 1200) return false;
			Place place = arrive(p);
			show(p, "ride_out", place);
			r.part = 2;
			r.age = 0;
		} else return r.age > Clip.of("ride_out").mark("free") * 20 + 10;
		return false;
	}

	/** Moves them a few blocks to where a car can stop, away from the portal they once went into; the picture still covers their view. */
	private static Place arrive(ServerPlayer p) {
		ServerLevel level = p.level();
		Vec3 best = p.position();
		Place found = null;
		search:
		for (int far = 3; far <= 9; far += 2) for (int i = 0; i < 8; i++) {
			double turn = i * Math.PI / 4;
			for (int up = 3; up >= -3; up--) {
				BlockPos at = BlockPos.containing(p.getX() + Math.cos(turn) * far, p.getY() + up, p.getZ() + Math.sin(turn) * far);
				Vec3 stand = Vec3.atBottomCenterOf(at);
				if (!level.getBlockState(at.below()).isSolid() || !level.getFluidState(at).isEmpty() || !level.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(stand))) continue;
				Place here = place(level, stand);
				if (here == null || found != null && here.fly) break;
				best = stand;
				found = here;
				if (!here.fly) break search;
				break;
			}
		}
		if (found == null) found = new Place(p.getYRot(), true);
		p.teleportTo(level, best.x, best.y, best.z, Set.of(), found.yaw - 40, 12, true);
		return found;
	}

	/** How a car can stop beside somebody: on the longest free way, or down from the sky if none is long enough; null if there is no room at all. */
	private static @org.jetbrains.annotations.Nullable Place place(ServerLevel level, Vec3 stand) {
		Place best = null;
		int longest = -1;
		for (int i = 0; i < 16; i++) {
			float yaw = i * 22.5F;
			Vec3 car = stand.subtract(Theft.world(Vec3.ZERO, yaw, STAND));
			int in = 0, out = 0;
			while (in <= 20 && free(level, car, yaw, in)) in += 2;
			while (out <= 40 && free(level, car, yaw, -out)) out += 2;
			if (in < 4 || out < 4 || in + out <= longest) continue;
			longest = in + out;
			best = new Place(yaw, in <= 20 || out <= 20);
		}
		return best;
	}

	/** Room for a car so far along its way, and ground under it. */
	private static boolean free(ServerLevel level, Vec3 car, float yaw, double z) {
		AABB box = AABB.ofSize(Theft.world(car, yaw, new Vec3(0, 0.95, z)), 2, 1.1, 2);
		return level.noBlockCollision(null, box) && !level.noBlockCollision(null, box.move(0, -0.9, 0)) && !level.containsAnyLiquid(box.move(0, -0.9, 0));
	}
}
