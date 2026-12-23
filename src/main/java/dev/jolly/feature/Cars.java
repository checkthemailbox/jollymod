package dev.jolly.feature;

import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.entity.Car;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;


/**
 * Cars you can find: now and then a brand new overworld chunk gets a car parked in it, usually an everyday one,
 * rarely a sports car and very rarely a supercar or hypercar. A chosen chunk gets its car once its entities are loaded
 * (when a player comes near), since new chunks at the edge of view distance can't hold entities yet.
 */
public final class Cars {
	private Cars() {}

	/** About one new chunk in this many gets a car. */
	private static final int CHUNKS_PER_CAR = 200;
	/** Chosen chunks still waiting for their car (oldest first; the oldest are dropped past 512). */
	private static final java.util.LinkedHashSet<Long> pending = new java.util.LinkedHashSet<>();
	/** How many chunks were picked and how many cars were parked since the server started (for the game test). */
	public static int picked, parked;
	/** Where the last one was parked (for the game test). */
	public static BlockPos lastParked;

	public static void init() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
			if (generated && level.dimension() == Level.OVERWORLD && JollyMod.config.naturalCars
				&& level.getRandom().nextInt(CHUNKS_PER_CAR) == 0) {
				pending.add(chunk.getPos().pack());
				if (pending.size() > 512) pending.remove(pending.iterator().next());
				picked++;
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(Cars::tick);
		// the driver shifted gears
		net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(dev.jolly.net.Net.CarGearC2S.TYPE, (pkt, ctx) -> {
			if (ctx.player().level().getEntity(pkt.car()) instanceof Car car && car.getControllingPassenger() == ctx.player()) car.setGear(pkt.gear());
		});
		// the driver's game felt a crash: the car (and the one it hit) take the damage
		net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(dev.jolly.net.Net.CarCrashC2S.TYPE, (pkt, ctx) -> {
			var player = ctx.player();
			if (!(player.level() instanceof ServerLevel level) || !(level.getEntity(pkt.car()) instanceof Car car) || car.getControllingPassenger() != player) return;
			double impact = Math.min(Float.isFinite(pkt.impact()) ? pkt.impact() : 0, car.kind().maxSpeed * car.tune().top() * 1.2);
			net.minecraft.world.phys.Vec3 dir = new net.minecraft.world.phys.Vec3(pkt.dirX(), 0, pkt.dirZ());
			net.minecraft.world.phys.Vec3 hit = new net.minecraft.world.phys.Vec3(pkt.hitX(), 0, pkt.hitZ());
			if (!(dir.lengthSqr() > 0.01) || !Double.isFinite(dir.x) || !Double.isFinite(dir.z) || !(hit.lengthSqr() < 9)) return;
			dir = dir.normalize();
			car.collided(level, impact, dir, hit, pkt.victim() >= 0 && level.getEntity(pkt.victim()) instanceof Car other && other != car && other.distanceToSqr(car) < 8 * 8 ? other : null);
		});
		// the driver's car tips over: everyone else must see it
		net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(dev.jolly.net.Net.CarTiltC2S.TYPE, (pkt, ctx) -> {
			if (Float.isFinite(pkt.flip()) && Float.isFinite(pkt.nose()) && ctx.player().level().getEntity(pkt.car()) instanceof Car car && car.getControllingPassenger() == ctx.player())
				car.setTilt(pkt.tumbling(), pkt.flip(), pkt.nose());
		});
		// a button in a gas station attendant's or a mechanic's screen
		net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(dev.jolly.net.Net.WorkerC2S.TYPE, (pkt, ctx) -> {
			if (ctx.player().level().getEntity(pkt.worker()) instanceof dev.jolly.entity.JabbaWorker worker) worker.act(ctx.player(), pkt.action(), pkt.car());
		});
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s -> pending.clear());
	}

	private static void tick(MinecraftServer server) {
		if (!JollyMod.config.naturalCars) pending.clear(); // turned off: chunks already picked stay empty too
		if (pending.isEmpty() || server.getTickCount() % 10 != 0) return;
		ServerLevel level = server.overworld();
		int done = 0;
		for (var it = pending.iterator(); it.hasNext() && done < 4; ) {
			long chunk = it.next();
			if (!level.areEntitiesLoaded(chunk)) continue;
			it.remove();
			done++;
			for (int attempt = 0; attempt < 6; attempt++) if (park(level, ChunkPos.unpack(chunk))) break; // a few spots, in case the first is water or a tree
		}
	}

	private static boolean park(ServerLevel level, ChunkPos chunk) {
		RandomSource random = level.getRandom();
		int x = chunk.getMinBlockX() + 4 + random.nextInt(8), z = chunk.getMinBlockZ() + 4 + random.nextInt(8);
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		BlockPos pos = new BlockPos(x, y, z);
		// stand on the first block under any snow layers: only dry, solid land (not water, leaves or ice)
		while (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.SNOW) || level.getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.SNOW)) pos = pos.below();
		BlockState ground = level.getBlockState(pos.below());
		if (ground.getCollisionShape(level, pos.below()).isEmpty() || ground.is(BlockTags.LEAVES) || ground.is(BlockTags.ICE)
			|| !level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.below()).isEmpty()) return false;
		y = pos.getY();
		Car car = JollyRegistry.CAR.create(level, EntitySpawnReason.CHUNK_GENERATION);
		if (car == null) return false;
		car.setKind(pick(random));
		car.restore(0.2F + random.nextFloat() * 0.5F, random.nextFloat() * 0.3F, 0, null, null); // somebody left it here: part of a tank, a few dents
		car.snapTo(x + 0.5, y + 0.2, z + 0.5, random.nextFloat() * 360F, 0); // a snow layer or two may still be under it: it settles
		if (!level.noCollision(car, car.getBoundingBox().move(0, 0.3, 0))) return false;
		level.addFreshEntity(car);
		parked++;
		lastParked = pos;
		return true;
	}

	static Car.Kind pick(RandomSource random) {
		double total = 0;
		for (Car.Kind k : Car.Kind.values()) total += k.spawnWeight;
		double roll = random.nextDouble() * total;
		for (Car.Kind k : Car.Kind.values()) {
			roll -= k.spawnWeight;
			if (roll < 0) return k;
		}
		return Car.Kind.values()[0];
	}
}
