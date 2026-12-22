package dev.jolly.feature;

import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.entity.Car;
import dev.jolly.entity.Motorist;
import dev.jolly.net.Net;
import dev.jolly.world.Roads;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Villagers driving on the roads near players. They keep right, slow down for bends and crossings, turn off now and then and
 * stop behind what is in their way. Some are police: they chase whoever crashes into people, runs them over or steals a car,
 * and fine them. A few are road ragers, who come after a player's car and ram it, until the police get them.
 */
public final class Traffic {
	private Traffic() {}

	/** Cars farther than this from every player disappear. */
	public static final int FAR = 150;
	private static final double CRUISE = 0.5, HURRY = 1.05;
	private static final int CHASE = 60 * 20, FINE = 8;
	/** Who the police are after, and until which server tick. */
	private static final Map<UUID, Integer> wanted = new HashMap<>();

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 11) spawn(server);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
			wanted.clear();
			Roads.forget();
		});
		Car.shoveDriver = (driver, car, push, turn, roll) -> {
			if (ServerPlayNetworking.canSend(driver, Net.CarShoveS2C.TYPE))
				ServerPlayNetworking.send(driver, new Net.CarShoveS2C(car.getId(), (float) push.x, (float) push.y, (float) push.z, turn, roll));
		};
	}

	// ---------- coming and going ----------

	private static void spawn(MinecraftServer server) {
		int most = JollyMod.config.trafficPerPlayer;
		if (most <= 0) return;
		if (JollyMod.config.roads) spawn(server, server.overworld(), most);
		ServerLevel city = server.getLevel(City.CALORA);
		if (city != null) spawn(server, city, most * 2);
	}

	private static void spawn(MinecraftServer server, ServerLevel level, int most) {
		Roads roads = Roads.of(level);
		if (roads == null) return;
		for (ServerPlayer player : level.players()) {
			if (player.isSpectator()) continue;
			int cars = level.getEntitiesOfClass(Motorist.class, new AABB(player.blockPosition()).inflate(FAR), Motorist::isPassenger).size();
			if (cars >= most) continue;
			RandomSource random = level.getRandom();
			for (int attempt = 0; attempt < 4; attempt++) {
				boolean alongZ = random.nextBoolean();
				double reach = Math.min(120, server.getPlayerList().getSimulationDistance() * 16 - 20), ahead = (random.nextBoolean() ? 1 : -1) * Mth.nextDouble(random, Math.min(48, reach * 0.7), reach);
				double s = (alongZ ? player.getZ() : player.getX()) + ahead;
				int k = roads.nearest(alongZ, alongZ ? player.getX() : s, alongZ ? s : player.getZ());
				if (Math.abs(roads.centre(alongZ, k, s) - (alongZ ? player.getX() : player.getZ())) > 110) continue;
				int role = random.nextFloat() < (City.in(level) ? 0.05F : wanted(player) ? 0.6F : 0.13F) ? Motorist.COP : random.nextFloat() < 0.08F ? Motorist.RAGER : Motorist.anyone(random);
				// they come towards the player
				if (put(level, roads, alongZ, k, s, ahead > 0 ? -1 : 1, role, null) != null) break;
			}
		}
	}

	/** Puts a driver in a car on a road, if there is asphalt and room; null otherwise. */
	public static @Nullable Motorist put(ServerLevel level, Roads roads, boolean alongZ, int road, double s, int way, int role, Car.@Nullable Kind kind) {
		double across = roads.centre(alongZ, road, s) + lane(alongZ, way), x = alongZ ? across : s, z = alongZ ? s : across;
		BlockPos at = BlockPos.containing(x, 0, z);
		if (!level.isPositionEntityTicking(at)) return null;
		at = at.atY((int) Math.round(roads.height(alongZ, road, s)) + 1);
		while (at.getY() > level.getMinY() + 2 && level.getBlockState(at).isAir() && at.getY() > roads.height(alongZ, road, s) - 3) at = at.below();
		if (!level.getBlockState(at).is(JollyRegistry.ASPHALT)) return null;
		Car car = JollyRegistry.CAR.create(level, EntitySpawnReason.EVENT);
		Motorist driver = JollyRegistry.MOTORIST.create(level, EntitySpawnReason.EVENT);
		if (car == null || driver == null) return null;
		car.setKind(kind != null ? kind : role == Motorist.COP || role == Motorist.RAGER && level.getRandom().nextBoolean() ? Car.Kind.MUSTANG : Cars.pick(level.getRandom()));
		car.snapTo(x, at.getY() + 1.05, z, heading(alongZ ? 0 : way, alongZ ? way : 0), 0);
		if (!level.noCollision(car) || !level.getEntitiesOfClass(Car.class, car.getBoundingBox().inflate(6)).isEmpty()) return null;
		car.traffic = true;
		if (role == Motorist.COP || role == Motorist.SWAT) car.setPolice(1);
		driver.setLook(role);
		driver.alongZ = alongZ;
		driver.road = road;
		driver.way = way;
		driver.snapTo(x, at.getY() + 1.05, z, car.getYRot(), 0);
		level.addFreshEntity(car);
		level.addFreshEntity(driver);
		driver.startRiding(car, true, false);
		return driver;
	}

	/** People drive on the right. */
	private static double lane(boolean alongZ, int way) {
		return (alongZ ? -way : way) * Roads.LANE;
	}

	private static float heading(double dx, double dz) {
		return (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
	}

	// ---------- driving ----------

	/** One tick at the wheel. */
	public static void drive(ServerLevel level, Motorist m, Car car) {
		Roads roads = Roads.of(level);
		if (roads == null || car.wrecked() || car.locked() || !car.tumbling() && car.overturned()) {
			if (++m.stuck > 30) { // it doesn't drive any more: out
				m.stopRiding();
				m.angry();
			}
			return;
		}
		if (car.fuel() < 0.2F) car.setFuel(1); // they fill up somewhere
		double x = car.getX(), z = car.getZ(), speed = Math.hypot(car.getDeltaMovement().x, car.getDeltaMovement().z);
		if (m.look() == Motorist.RAGER || m.isPolice()) hunt(level, m, car, speed);
		Vec3 target;
		double wish;
		if (m.prey != null) {
			Vec3 there = m.prey.position();
			double gap = there.subtract(car.position()).horizontalDistance();
			Vec3 moves = m.prey.getRootVehicle() instanceof Car c ? c.moved() : Vec3.ZERO;
			target = there.add(moves.scale(Math.min(20, gap / Math.max(0.4, speed)))); // where they will be
			wish = m.isPolice() && gap < 12 ? Mth.clamp((gap - 6) * 0.08, 0, HURRY) : HURRY;
		} else {
			double s = m.alongZ ? z : x;
			int before = roads.before(m.alongZ, s), next = m.way > 0 ? before + 1 : before;
			double left = (roads.line(!m.alongZ, next) - s) * m.way;
			if (left < 7 && m.crossing != next) { // at a crossing: straight on, or into the other road
				m.crossing = next;
				if (level.getRandom().nextInt(5) < 2) {
					m.crossing = m.road;
					m.alongZ = !m.alongZ;
					m.road = next;
					m.way = level.getRandom().nextBoolean() ? 1 : -1;
					s = m.alongZ ? z : x;
				}
			}
			double ahead = s + m.way * (6 + speed * 9), across = roads.centre(m.alongZ, m.road, ahead) + lane(m.alongZ, m.way);
			target = m.alongZ ? new Vec3(across, 0, ahead) : new Vec3(ahead, 0, across);
			wish = left < 22 ? 0.3 : CRUISE;
			// no road further on (not loaded yet, or land from before the roads): turn round
			if (car.tickCount % 10 == 0 && !asphalt(level, roads, m.alongZ, m.road, s + m.way * 12)) {
				m.way = -m.way;
				m.crossing = Integer.MIN_VALUE;
			}
		}
		float off = Mth.wrapDegrees(heading(target.x - x, target.z - z) - car.getYRot());
		wish *= Mth.clamp(1 - Math.abs(off) / 70, 0.3, 1);
		if (m.prey == null || m.isPolice()) wish = Math.min(wish, room(level, m, car, speed));
		car.botSteer = Mth.clamp(-off / 10, -1, 1);
		car.botGas = speed < wish;
		car.botBrake = speed > wish + 0.04;
		if (m.stuck > 0 && m.stuck % 110 == 0 && (m.prey == null || wish > 0.1)) m.back = 25; // nose to nose with something: back off and try again
		int gear = 1;
		if (m.back > 0) {
			m.back--;
			car.botSteer = -car.botSteer;
			car.botGas = speed < 0.2;
			car.botBrake = false;
			gear = Car.REVERSE;
		} else
		while (gear < Car.TOP_GEAR && car.kind().gearTop(gear) * 0.92 < speed) gear++;
		if (car.gear() != gear) car.setGear(gear);
		// standing still for too long: hoot, then give up when nobody is watching
		m.stuck = speed < 0.03 ? m.stuck + 1 : 0;
		if (m.stuck % 100 == 60 && m.prey == null) car.playSound(SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 1.5F, 1.4F);
		if (m.stuck > 300 && level.getNearestPlayer(car, 24) == null || m.stuck > 1200) m.leave();
	}

	private static boolean asphalt(ServerLevel level, Roads roads, boolean alongZ, int road, double s) {
		int across = Mth.floor(roads.centre(alongZ, road, s)), along = Mth.floor(s), y = (int) Math.round(roads.height(alongZ, road, s));
		BlockPos at = new BlockPos(alongZ ? across : along, y, alongZ ? along : across);
		if (!level.isPositionEntityTicking(at)) return false;
		for (int h = 1; h >= -2; h--) if (level.getBlockState(at.above(h)).is(JollyRegistry.ASPHALT)) return true;
		return false;
	}

	/** How fast it may go for what stands or drives in its way. */
	private static double room(ServerLevel level, Motorist m, Car car, double speed) {
		float yaw = car.getYRot() * Mth.DEG_TO_RAD;
		Vec3 forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
		double most = 9;
		for (Entity e : level.getEntities(car, car.getBoundingBox().expandTowards(forward.scale(6 + speed * 16)).inflate(1), e -> (e instanceof Car || e instanceof LivingEntity) && e.getVehicle() == null && e != m.prey)) {
			Vec3 to = e.position().subtract(car.position());
			double ahead = to.dot(forward), beside = Math.abs(to.x * forward.z - to.z * forward.x);
			if (ahead < 1 || beside > (e instanceof Car ? 1.9 : 1.5) || Math.abs(to.y) > 3) continue;
			double free = Math.max(0, (ahead - (e instanceof Car ? 6.2 : 4)) * 0.075);
			// where two cross each other's way one of them goes first, or both would wait for ever
			if (e.getFirstPassenger() instanceof Motorist && Mth.degreesDifferenceAbs(e.getYRot(), car.getYRot()) > 35 && car.getId() < e.getId()) free = Math.max(free, 0.15);
			most = Math.min(most, free);
		}
		return most;
	}

	// ---------- police and ragers ----------

	private static boolean wanted(ServerPlayer player) {
		if (City.in(player.level())) return City.stars(player) > 0;
		Integer until = wanted.get(player.getUUID());
		if (until == null) return false;
		if (player.level().getServer().getTickCount() < until && player.isAlive()) return true;
		wanted.remove(player.getUUID());
		return false;
	}

	/** A player did something wrong on the road: any police near enough to notice come after them. */
	public static void offence(ServerPlayer player, BlockPos where) {
		ServerLevel level = player.level();
		if (City.in(level)) {
			City.crime(player, level.getNearestEntity(Motorist.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat(), null, where.getX(), where.getY(), where.getZ(), new AABB(where).inflate(6)), 1.2);
			return;
		}
		if (level.getEntitiesOfClass(Motorist.class, new AABB(where).inflate(90), m -> m.look() == Motorist.COP && m.isPassenger()).isEmpty()) return;
		if (!wanted(player)) player.sendOverlayMessage(Component.literal("The police are after you!"));
		wanted.put(player.getUUID(), level.getServer().getTickCount() + CHASE);
	}

	/** Two cars crashed (from Car). */
	public static void crashed(ServerLevel level, Car a, Car b, double impact) {
		if (impact < 0.3) return;
		if (b.getFirstPassenger() instanceof Motorist victim) {
			victim.angry();
			if (a.getFirstPassenger() instanceof ServerPlayer player) offence(player, b.blockPosition());
		}
		if (a.getFirstPassenger() instanceof Motorist rager && rager.look() == Motorist.RAGER && rager.prey != null) rager.hits++;
	}

	/** A car hit somebody on foot (from Car). */
	public static void ranOver(ServerLevel level, @Nullable LivingEntity driver, LivingEntity target) {
		if (driver instanceof ServerPlayer player && (target instanceof Motorist || target instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)) offence(player, target.blockPosition());
	}

	/** Whom a cop or a rager goes after. */
	private static void hunt(ServerLevel level, Motorist m, Car car, double speed) {
		boolean cop = m.isPolice();
		if (m.calm > 0) m.calm--;
		if (m.prey != null) {
			boolean over = m.prey.isRemoved() || !m.prey.isAlive() || m.prey.level() != level || m.prey.distanceToSqr(car) > 110 * 110 || --m.chase <= 0
				|| (cop ? m.prey instanceof ServerPlayer p && !wanted(p) : m.hits >= 2 || !(m.prey.getVehicle() instanceof Car));
			if (cop && !over && City.in(level) && m.prey instanceof ServerPlayer p) { // there the police get out
				Vec3 moves = p.getRootVehicle() instanceof Car c ? c.moved() : Vec3.ZERO;
				if (p.distanceToSqr(car) < 16 * 16 && moves.horizontalDistance() < 0.15 || m.stuck > 60 && p.distanceToSqr(car) < 45 * 45) {
					City.getOut(car);
					return;
				}
			} else if (cop && !over) over = arrest(level, m, car);
			if (over) {
				m.prey = null;
				m.near = m.hits = 0;
				m.calm = cop ? 40 : 20 * 40;
				if (cop) car.setPolice(1);
				back(level, m, car);
			} else if (cop && car.tickCount % 10 == 0) car.playSound(SoundEvents.NOTE_BLOCK_BIT.value(), 3, car.tickCount % 20 == 0 ? 1.19F : 0.89F); // the siren
			else if (!cop && car.tickCount % 50 == 0) {
				m.angry();
				car.playSound(SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 2, 1.4F);
			}
			return;
		}
		if (m.calm > 0 || car.tickCount % 20 != 0) return;
		if (cop) {
			for (Motorist other : level.getEntitiesOfClass(Motorist.class, car.getBoundingBox().inflate(70), o -> o.look() == Motorist.RAGER && o.prey != null)) m.prey = other;
			for (ServerPlayer player : level.players()) if (player.distanceToSqr(car) < 90 * 90 && wanted(player)) m.prey = player;
			if (m.prey != null) car.setPolice(2);
		} else if (level.getRandom().nextInt(4) == 0) {
			for (ServerPlayer player : level.players())
				if (player.distanceToSqr(car) < 55 * 55 && player.getVehicle() instanceof Car theirs && theirs.getFirstPassenger() == player && !player.isSpectator()) m.prey = player;
			if (m.prey != null) m.angry();
		}
		m.chase = cop ? CHASE : 35 * 20;
	}

	/** Beside somebody who stopped (two seconds): a fine for a player, and a rager is taken away. */
	private static boolean arrest(ServerLevel level, Motorist m, Car car) {
		Vec3 moves = m.prey.getRootVehicle() instanceof Car c ? c.moved() : Vec3.ZERO;
		m.near = m.prey.distanceToSqr(car) < 9 * 9 && moves.horizontalDistance() < 0.12 ? m.near + 1 : 0;
		if (m.near < 40) return false;
		if (m.prey instanceof ServerPlayer player) {
			int paid = player.getInventory().clearOrCountMatchingItems(s -> s.is(Items.EMERALD), false, FINE, player.inventoryMenu.getCraftSlots());
			player.sendSystemMessage(Component.literal(paid > 0 ? "<Officer> That's a fine of " + paid + (paid == 1 ? " emerald" : " emeralds") + ". Drive carefully!" : "<Officer> No emeralds on you? A warning, then. Drive carefully!"));
			wanted.remove(player.getUUID());
		} else if (m.prey instanceof Motorist rager) {
			level.sendParticles(ParticleTypes.POOF, rager.getX(), rager.getY() + 1, rager.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
			rager.discard();
		}
		level.playSound(null, car.getX(), car.getY(), car.getZ(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1, 0.9F);
		return true;
	}

	/** Back to the nearest road. */
	private static void back(ServerLevel level, Motorist m, Car car) {
		Roads roads = Roads.of(level);
		if (roads == null) return;
		int a = roads.nearest(true, car.getX(), car.getZ()), b = roads.nearest(false, car.getX(), car.getZ());
		m.alongZ = Math.abs(roads.across(true, a, car.getX(), car.getZ())) < Math.abs(roads.across(false, b, car.getX(), car.getZ()));
		m.road = m.alongZ ? a : b;
		m.crossing = Integer.MIN_VALUE;
	}
}
