package dev.jolly.feature;

import dev.jolly.entity.Car;
import dev.jolly.entity.Motorist;
import dev.jolly.net.Net;
import dev.jolly.world.Calora;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Honest work in Calora: a courier brings food to three hungry people, a taxi driver takes somebody across town. Whoever is quick gets a tip. */
final class Jobs {
	private Jobs() {}

	private static final int DROPS = 3;

	private static final class Job {
		final boolean taxi;
		BlockPos at;
		/** How many are done; a taxi's fare is picked up first and set down then. */
		int done;
		long until, whole;
		int pay, earned;
		@Nullable Motorist customer;

		Job(boolean taxi) {
			this.taxi = taxi;
		}
	}

	private static final Map<UUID, Job> jobs = new HashMap<>();

	static void clear() {
		jobs.clear();
	}

	static List<Net.CityLine> lines() {
		return List.of(new Net.CityLine(0, "courier", "Jolly Eats courier", "Three meals, 5 to 12 emeralds each", "Start", CityLife.JOB),
			new Net.CityLine(0, "taxi", "Taxi driver", "Bring a car. 10 to 24 emeralds", "Start", CityLife.JOB));
	}

	static @Nullable BlockPos goal(ServerPlayer p) {
		Job job = jobs.get(p.getUUID());
		return job == null ? null : job.at;
	}

	static @Nullable String task(ServerPlayer p) {
		Job job = jobs.get(p.getUUID());
		if (job == null) return null;
		return job.taxi ? job.done == 0 ? "Taxi: pick up your fare" : "Taxi: drive your fare across town" : "Courier: meal " + (job.done + 1) + " of " + DROPS;
	}

	static void start(ServerPlayer p, String kind) {
		Job job = new Job(kind.equals("taxi"));
		if (!next(p, job, job.taxi ? 1 : 2, job.taxi ? 2 : 4)) {
			p.sendOverlayMessage(Component.literal("There is no work out here. Drive into town"));
			return;
		}
		jobs.put(p.getUUID(), job);
		CityLife.sound(p, dev.jolly.JollyRegistry.fx("order_ding"));
	}

	static void stop(ServerPlayer p) {
		Job job = jobs.remove(p.getUUID());
		if (job != null) release(job);
	}

	/** The customer goes their own way again. */
	private static void release(Job job) {
		if (job.customer == null) return;
		job.customer.stopRiding();
		job.customer.setNoAi(false);
		job.customer = null;
	}

	/** Picks the next address, so many cells away, and how long it may take. False if there is none. */
	private static boolean next(ServerPlayer p, Job job, int near, int far) {
		Calora land = Calora.of(p.level());
		if (land == null) return false;
		var random = p.getRandom();
		int i = Math.floorDiv(p.getBlockX(), Calora.CELL), j = Math.floorDiv(p.getBlockZ(), Calora.CELL);
		for (int n = 0; n < 60; n++) {
			int a = random.nextInt(far * 2 + 1) - far, b = random.nextInt(far * 2 + 1) - far;
			BlockPos at = Math.max(Math.abs(a), Math.abs(b)) < near ? null : land.kerb(i + a, j + b, random);
			if (at == null) continue;
			double away = Math.sqrt(at.distToCenterSqr(p.position()));
			job.at = at;
			job.whole = (long) (20 * (35 + away / 6));
			job.until = p.level().getGameTime() + job.whole;
			job.pay = (int) Math.round(job.taxi ? 6 + away / 45 : 4 + away / 80);
			return true;
		}
		return false;
	}

	static void tick(ServerLevel level, ServerPlayer p) {
		Job job = jobs.get(p.getUUID());
		if (job == null) return;
		long left = job.until - level.getGameTime();
		if (left <= 0 || job.customer != null && !job.customer.isAlive()) {
			end(p, job, left <= 0 ? "Too late. The customer has given up" : "Your customer is gone", false);
			return;
		}
		if (level.getGameTime() % 10 == 0) p.sendOverlayMessage(Component.literal(task(p) + "   " + CityLife.way(p, job.at, left)));
		boolean waits = !job.taxi || job.done == 0;
		if (waits && job.customer == null && job.at.closerToCenterThan(p.position(), 60) && Stores.ready(level, new AABB(job.at))) {
			job.customer = City.person(level, job.at, Motorist.anyone(level.getRandom()));
			if (job.customer != null) {
				job.customer.setNoAi(true); // stays where they said
				job.customer.setYRot(90);
				job.customer.setYBodyRot(90);
				job.customer.setYHeadRot(90);
			}
		}
		Car car = p.getVehicle() instanceof Car c && c.getFirstPassenger() == p ? c : null;
		if (job.taxi) {
			if (car == null || car.moved().horizontalDistance() > 0.08 || !job.at.closerToCenterThan(car.position(), 8)) return;
			if (job.done == 0) {
				if (job.customer == null) return;
				job.customer.setNoAi(false);
				if (!job.customer.startRiding(car, false, true)) {
					job.customer.setNoAi(true);
					p.sendOverlayMessage(Component.literal("There is no free seat in this car"));
					return;
				}
				job.done = 1;
				job.customer.playSound(SoundEvents.VILLAGER_YES, 1, 1);
				if (!next(p, job, 3, 6)) end(p, job, "Your fare has changed their mind", false);
				return;
			}
			arrived(p, job);
			end(p, job, "Fare paid: " + job.earned + " emeralds", true);
			return;
		}
		if (!job.at.closerToCenterThan(p.position(), 4)) return;
		arrived(p, job);
		if (job.customer != null) job.customer.playSound(SoundEvents.VILLAGER_YES, 1, 1);
		release(job);
		if (++job.done >= DROPS || !next(p, job, 2, 4)) end(p, job, "All delivered: " + job.earned + " emeralds", true);
	}

	private static void arrived(ServerPlayer p, Job job) {
		int pay = job.pay + ((job.until - p.level().getGameTime()) * 2 > job.whole ? 2 + job.pay / 4 : 0); // quick: a tip
		job.earned += pay;
		CityLife.earn(p, pay);
	}

	private static void end(ServerPlayer p, Job job, String how, boolean well) {
		jobs.remove(p.getUUID());
		release(job);
		p.sendOverlayMessage(Component.literal(how).withColor(well ? 0x5FE08A : 0xFF6070));
		if (!well) CityLife.sound(p, SoundEvents.VILLAGER_NO);
	}

	/** Who waits for a player, or rides with them. */
	static @Nullable Motorist customer(ServerPlayer p) {
		Job job = jobs.get(p.getUUID());
		return job == null ? null : job.customer;
	}
}
