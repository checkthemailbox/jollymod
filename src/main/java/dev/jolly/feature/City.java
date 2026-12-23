package dev.jolly.feature;

import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.entity.Car;
import dev.jolly.entity.Motorist;
import dev.jolly.net.Net;
import dev.jolly.world.Calora;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Life in Calora: people on the pavements, crimes and the police that come for them. What a player does wrong adds heat, and the
 * heat makes one to six stars; out of sight of the police they fade again. Whoever is caught pays and starts at a police station,
 * and whoever falls wakes up at a hospital with everything they had.
 */
public final class City {
	private City() {}

	public static final ResourceKey<Level> CALORA = ResourceKey.create(Registries.DIMENSION, JollyMod.id("calora"));
	/** The heat each star needs. */
	private static final double[] STARS = {1, 6, 15, 32, 60, 88};
	private static final int PEOPLE = 14, FADE = 20 * 10;
	/** Stolen cars: the police only come when it is this many, with no more than so many ticks between them. */
	private static final int THEFTS = 3, THEFT_GAP = 20 * 60 * 4;
	/** How fast officers run, as a part of their speed: faster than a walk, slower than a sprint. */
	private static final double RUN = 0.6;
	private static final String KNOWN = "jollymod.calora";

	private static final class Record {
		double heat;
		/** Ticks since the police saw them, and how long one has stood right beside them. */
		int unseen, held;
		/** Whether they hold a gun up, and for how many ticks an officer has looked into it. */
		boolean aims;
		int threat;
		int stolen;
		long lastTheft;
	}

	private static final Map<UUID, Record> records = new HashMap<>();

	public static boolean in(Level level) {
		return level.dimension() == CALORA;
	}

	public static int stars(ServerPlayer player) {
		Record r = records.get(player.getUUID());
		int stars = 0;
		if (r != null && in(player.level())) while (stars < 6 && r.heat >= STARS[stars]) stars++;
		return stars;
	}

	/** Sets the stars outright (0 to 6). */
	public static void setStars(ServerPlayer player, int stars) {
		Record r = records.computeIfAbsent(player.getUUID(), id -> new Record());
		r.heat = stars <= 0 ? 0 : STARS[Math.min(stars, 6) - 1];
		r.unseen = r.held = 0;
	}

	public static void init() {
		Offices.clear(); // what it keeps in the world has to be known before one is loaded
		ServerTickEvents.END_SERVER_TICK.register(City::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
			records.clear();
			Stores.clear();
			Offices.clear();
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (entity instanceof Motorist m && in(m.level()) && source.getEntity() instanceof ServerPlayer p && taken > 0) {
				crime(p, m, m.isPolice() ? 1 : 0.35);
				panic(p, 14);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!(entity instanceof Motorist m) || !in(m.level())) return;
			m.spawnAtLocation((ServerLevel) m.level(), new ItemStack(Items.EMERALD, 1 + m.getRandom().nextInt(4)));
			if (m.isPolice()) m.spawnAtLocation((ServerLevel) m.level(), new ItemStack(Guns.BULLETS, 8 + m.getRandom().nextInt(9)));
			if (m.isClerk()) Stores.clerkFell((ServerLevel) m.level(), m);
			if (m.desk != null) Offices.fell(m);
			if (source.getEntity() instanceof ServerPlayer p) {
				crime(p, m, m.isPolice() ? 4 : 1.5);
				panic(p, 24);
			}
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer p) || !in(p.level()) || source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) return true;
			wakeUp(p, Calora.Zone.HOSPITAL, "Knocked out", 5, "The hospital took ");
			return false;
		});
	}

	// ---------- crimes ----------

	/** Something a player did to somebody. It only counts if that one, or anybody else, is there to call the police. */
	public static void crime(ServerPlayer player, @Nullable Motorist victim, double heat) {
		if (!in(player.level())) return;
		boolean told = victim != null && victim.isAlive() || player.level().getEntitiesOfClass(Motorist.class, player.getBoundingBox().inflate(40), m -> m != victim && m.isAlive() && (m.isPolice() || m.hasLineOfSight(player))).size() > 0;
		if (told) wanted(player, heat);
	}

	/** The police know of it. */
	static void wanted(ServerPlayer player, double heat) {
		Record r = records.computeIfAbsent(player.getUUID(), id -> new Record());
		r.heat = Math.min(100, r.heat + heat);
		r.unseen = 0;
	}

	/** Took somebody's car. One or two are let go. */
	public static void stole(ServerPlayer player, Motorist victim) {
		if (!in(player.level())) return;
		Record r = records.computeIfAbsent(player.getUUID(), id -> new Record());
		long now = player.level().getGameTime();
		r.stolen = now - r.lastTheft > THEFT_GAP ? 1 : r.stolen + 1;
		r.lastTheft = now;
		if (r.stolen >= THEFTS) crime(player, victim, 1);
	}

	/** Shots scare everybody near, and some call the police. */
	static void shotHeard(ServerPlayer player) {
		if (!in(player.level())) return;
		crime(player, null, 0.06);
		panic(player, 28);
	}

	/** Everybody on foot within so many blocks runs from a player. */
	private static void panic(ServerPlayer player, double far) {
		for (Motorist m : player.level().getEntitiesOfClass(Motorist.class, player.getBoundingBox().inflate(far), m -> !m.isPolice() && !m.isPassenger())) m.frighten(player);
	}

	static void aims(ServerPlayer player, boolean on) {
		records.computeIfAbsent(player.getUUID(), id -> new Record()).aims = on;
	}

	/** What people do when a player points a gun at them: hands up, down on the ground, or away; drivers leave their cars, and officers draw. */
	private static void threaten(ServerPlayer p, Record r, int ticks) {
		if (!r.aims || Guns.held(p) == null) {
			r.threat = 0;
			return;
		}
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		boolean officer = false;
		for (Motorist m : p.level().getEntitiesOfClass(Motorist.class, p.getBoundingBox().inflate(20), m -> m.isAlive() && m.hasLineOfSight(p))) {
			Vec3 to = m.getBoundingBox().getCenter().subtract(eye);
			boolean aimedAt = to.normalize().dot(look) > (to.length() < 5 ? 0.9 : 0.965);
			if (m.isPolice()) officer |= aimedAt;
			else if (m.isClerk()) {
				if (aimedAt && to.length() < 9) Stores.rob(p, m, ticks);
			} else if (aimedAt && m.getVehicle() instanceof Car car) {
				if (to.length() > 12 || car.moved().horizontalDistance() > 0.35) continue;
				m.stopRiding();
				m.frighten(p);
			} else if (aimedAt) m.threatened(p);
			else if (to.length() < 9 && !m.isPassenger()) m.frighten(p); // they saw it
		}
		r.threat = officer ? r.threat + ticks : 0;
		if (r.threat >= 16 && r.threat - ticks < 16) crime(p, null, 1.5);
	}

	private static void tick(MinecraftServer server) {
		ServerLevel level = server.getLevel(CALORA);
		if (level == null) return;
		for (ServerPlayer p : level.players()) {
			if (!p.isAlive()) continue;
			if (p.addTag(KNOWN)) {
				Guns.give(p, new ItemStack(Guns.Gun.PISTOL.item));
				Guns.give(p, new ItemStack(Guns.BULLETS, 48));
				p.sendSystemMessage(Component.literal("Ready to go home? Order a ride with the Ride Home app on your phone (J).").withColor(0x76B900));
			}
			Record r = records.computeIfAbsent(p.getUUID(), id -> new Record());
			int stars = stars(p);
			if (r.heat > 0 && ++r.unseen > FADE) { // a star less for every while out of sight
				r.heat = stars > 1 ? STARS[stars - 2] : 0;
				r.unseen = FADE / 2;
			}
			if (server.getTickCount() % 4 == 0) threaten(p, r, 4);
			if (server.getTickCount() % 20 == 15) Stores.tick(level, p);
			if (server.getTickCount() % 20 == 10) Offices.tick(level, p);
			if (server.getTickCount() % 20 == 15) Roadside.calora(level, p);
			CityLife.tick(level, p);
			if (server.getTickCount() % 10 == 0) send(level, p, stars, r.unseen < 40);
			if (p.isSpectator()) continue;
			if (server.getTickCount() % 20 == 5) people(level, p);
			if (server.getTickCount() % 100 == 25 && stars > 0) police(level, p, stars);
		}
	}

	private static void send(ServerLevel level, ServerPlayer p, int stars, boolean seen) {
		if (!ServerPlayNetworking.canSend(p, Net.CityS2C.TYPE)) return;
		List<Net.Spot> spots = new ArrayList<>();
		Calora land = Calora.of(level);
		if (land != null) for (Calora.Zone zone : new Calora.Zone[] {Calora.Zone.POLICE, Calora.Zone.HOSPITAL, Calora.Zone.GUNS, Calora.Zone.GAS}) {
			BlockPos at = land.nearest(zone, p.blockPosition());
			if (at != null) spots.add(new Net.Spot(zone.ordinal(), at.getX(), at.getZ()));
		}
		BlockPos goal = CityLife.goal(p);
		if (goal != null) spots.add(new Net.Spot(Net.GOAL, goal.getX(), goal.getZ()));
		ServerPlayNetworking.send(p, new Net.CityS2C(stars, seen, spots));
	}

	/** Back on their feet in front of a hospital or police station, with a bill of so many emeralds. */
	private static void wakeUp(ServerPlayer p, Calora.Zone where, String title, int bill, String who) {
		ServerLevel level = p.level();
		setStars(p, 0);
		p.stopRiding();
		CityLife.caught(p);
		int paid = p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.EMERALD), false, bill, p.inventoryMenu.getCraftSlots());
		p.setHealth(p.getMaxHealth());
		p.getFoodData().eat(20, 1);
		p.clearFire();
		p.removeAllEffects();
		Calora land = Calora.of(level);
		BlockPos at = land == null ? null : land.nearest(where, p.blockPosition());
		if (at == null) at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.blockPosition());
		p.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, java.util.Set.of(), 180, 0, true);
		p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(who + paid + (paid == 1 ? " emerald" : " emeralds"))));
		p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title).withColor(0xFF5FB8)));
	}

	// ---------- people ----------

	/** A spot on a pavement some way from the player, or null. */
	private static @Nullable BlockPos pavement(ServerLevel level, ServerPlayer p, double from, double to) {
		RandomSource random = level.getRandom();
		double turn = random.nextDouble() * Math.PI * 2, far = Mth.nextDouble(random, from, to);
		double x = p.getX() + Math.cos(turn) * far, z = p.getZ() + Math.sin(turn) * far;
		if (random.nextBoolean()) x = Math.round(x / Calora.CELL) * Calora.CELL + (random.nextBoolean() ? 7.5 : -7.5);
		else z = Math.round(z / Calora.CELL) * Calora.CELL + (random.nextBoolean() ? 7.5 : -7.5);
		BlockPos at = BlockPos.containing(x, Calora.GROUND + 1, z);
		return level.isPositionEntityTicking(at) && level.getBlockState(at.below()).is(net.minecraft.world.level.block.Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIGHT_GRAY))
			&& level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir() ? at : null;
	}

	static @Nullable Motorist person(ServerLevel level, BlockPos at, int look) {
		Motorist m = JollyRegistry.MOTORIST.create(level, EntitySpawnReason.EVENT);
		if (m == null) return null;
		m.setLook(look);
		m.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
		level.addFreshEntity(m);
		return m;
	}

	private static void people(ServerLevel level, ServerPlayer p) {
		if (level.getEntitiesOfClass(Motorist.class, p.getBoundingBox().inflate(64), m -> !m.isPassenger() && !m.isPolice() && m.desk == null).size() >= PEOPLE) return;
		for (int i = 0; i < 4; i++) {
			BlockPos at = pavement(level, p, 22, 60);
			if (at != null) person(level, at, Motorist.anyone(level.getRandom()));
		}
	}

	// ---------- police ----------

	/** Sends more of them until there are enough for the stars. */
	private static void police(ServerLevel level, ServerPlayer p, int stars) {
		int most = new int[] {0, 2, 3, 4, 6, 8, 10}[stars];
		List<Motorist> here = level.getEntitiesOfClass(Motorist.class, p.getBoundingBox().inflate(90), m -> m.isPolice() && m.isAlive());
		for (Motorist m : here) if (m.prey == null) after(m, p);
		if (here.size() >= most) return;
		RandomSource random = level.getRandom();
		int look = stars >= 6 || stars >= 4 && random.nextBoolean() ? Motorist.SWAT : Motorist.COP;
		Calora land = Calora.of(level);
		if (land == null) return;
		for (int i = 0; i < 6; i++) { // a car with two of them, driving up
			boolean alongZ = random.nextBoolean();
			double ahead = (random.nextBoolean() ? 1 : -1) * Mth.nextDouble(random, 60, 95), s = (alongZ ? p.getZ() : p.getX()) + ahead;
			int k = land.roads.nearest(alongZ, p.getX(), p.getZ());
			Motorist driver = Traffic.put(level, land.roads, alongZ, k, s, ahead > 0 ? -1 : 1, look, look == Motorist.SWAT ? Car.Kind.CYBERTRUCK : null);
			if (driver == null) continue;
			after(driver, p);
			Motorist partner = person(level, driver.blockPosition(), look);
			if (partner != null) {
				partner.startRiding(driver.getVehicle(), true, false);
				after(partner, p);
			}
			return;
		}
		BlockPos at = pavement(level, p, 30, 50); // no street near: on foot
		if (at != null) {
			Motorist m = person(level, at, look);
			if (m != null) after(m, p);
		}
	}

	private static void after(Motorist m, ServerPlayer p) {
		m.prey = p;
		m.chase = 20 * 120;
		if (m.getVehicle() instanceof Car car) car.setPolice(2);
	}

	/** Everybody out of a car, but one. */
	static void getOut(Car car, @Nullable Entity but) {
		for (Entity e : List.copyOf(car.getPassengers())) if (e instanceof Motorist && e != but) e.stopRiding();
	}

	/** One tick of an officer who is after a player: on foot, or in the passenger seat. */
	public static void officer(ServerLevel level, Motorist m) {
		if (!(m.prey instanceof ServerPlayer p) || p.level() != level || !p.isAlive() || p.isSpectator() || Rides.on(p) || stars(p) == 0 || m.distanceToSqr(p) > 110 * 110) {
			m.prey = null;
			m.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			return;
		}
		int stars = stars(p);
		boolean swat = m.look() == Motorist.SWAT, sees = m.hasLineOfSight(p);
		double far = m.distanceTo(p);
		Record r = records.get(p.getUUID());
		if (sees && far < 60) r.unseen = 0;
		if (m.getMainHandItem().isEmpty()) m.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack((swat ? Guns.Gun.RIFLE : stars >= 3 ? Guns.Gun.SMG : Guns.Gun.PISTOL).item));
		m.getLookControl().setLookAt(p, 60, 60);
		if (!m.isPassenger()) {
			if (far > (stars == 1 ? 1.8 : 14) || !sees) {
				if (m.tickCount % 10 == 0) m.getNavigation().moveTo(p, RUN);
			} else {
				m.getNavigation().stop();
				m.setYRot(m.getYHeadRot());
			}
			// whoever stands still beside an officer is caught
			if (far < 2.6 && sees && p.getDeltaMovement().horizontalDistance() < 0.12 && !(p.getVehicle() instanceof Car car && car.moved().horizontalDistance() > 0.1)) {
				if (++r.held > 45) {
					wakeUp(p, Calora.Zone.POLICE, "Caught", stars * 5, "Your fine: ");
					return;
				}
			} else if (r.held > 0 && m.tickCount % 3 == 0) r.held--;
		}
		// from two stars on they shoot: in short bursts, and the farther the worse
		if (stars < 2 || !sees || far > (swat ? 60 : 40)) return;
		int beat = m.tickCount + m.getId() * 7;
		if (swat || stars >= 3 ? beat % 34 < 9 && beat % 3 == 0 : beat % 26 == 0) {
			Vec3 at = p.getEyePosition().subtract(0, 0.4, 0).add(p.getRootVehicle() instanceof Car c ? c.moved().scale(2) : p.getKnownMovement().scale(2));
			Guns.fire(level, m, Guns.held(m) == null ? Guns.Gun.PISTOL : Guns.held(m), at.subtract(m.getEyePosition()).normalize(), 2.4, swat ? 0.5F : 0.4F);
		}
	}

	/** Where somebody on the pavement walks next: on along the street they are at; a customer to another shelf. */
	public static @Nullable Vec3 stroll(Motorist m) {
		if (m.shop != null) return m.shop.spots().get(m.getRandom().nextInt(m.shop.spots().size()));
		int a = (int) Math.round(m.getX() / Calora.CELL) * Calora.CELL, b = (int) Math.round(m.getZ() / Calora.CELL) * Calora.CELL;
		double da = m.getX() - a, db = m.getZ() - b, on = (m.getRandom().nextInt(4) == 0 ? -1 : 1) * Mth.nextDouble(m.getRandom(), 10, 22);
		boolean alongZ = Math.abs(da) < Math.abs(db);
		if (Math.min(Math.abs(da), Math.abs(db)) > 14) return null;
		double facing = alongZ ? Mth.cos(m.getYRot() * Mth.DEG_TO_RAD) : -Mth.sin(m.getYRot() * Mth.DEG_TO_RAD);
		on *= facing < 0 ? -1 : 1;
		return alongZ ? new Vec3(a + (da < 0 ? -7.5 : 7.5), m.getY(), m.getZ() + on) : new Vec3(m.getX() + on, m.getY(), b + (db < 0 ? -7.5 : 7.5));
	}
}
