package dev.jolly.feature;

import com.mojang.serialization.Codec;
import dev.jolly.JollyMod;
import dev.jolly.entity.Motorist;
import dev.jolly.world.Calora;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The people who work in the towers of Calora. Only the floors around a player have any: the lowest ones for somebody in the
 * street, the one they are on and its neighbours for somebody inside.
 */
public final class Offices {
	private Offices() {}

	/** People at work around one player, how many come in one second, and ticks until a desk is taken again after a death. */
	private static final int MOST = 40, ARRIVING = 12, HIRING = 6000;
	/** Towers that were looked through once: what stands empty there afterwards is somebody's wish. */
	public static final AttachmentType<List<Long>> FURNISHED = AttachmentRegistry.create(JollyMod.id("furnished"), b -> b.persistent(Codec.LONG.listOf()));
	/** Floors done so far of the towers that are being looked through. */
	private static final Map<Long, Integer> progress = new HashMap<>();
	private static final Map<BlockPos, Long> free = new HashMap<>();

	static void clear() {
		progress.clear();
		free.clear();
	}

	static void tick(ServerLevel level, ServerPlayer p) {
		Calora land = Calora.of(level);
		if (land == null) return;
		List<Motorist> here = level.getEntitiesOfClass(Motorist.class, p.getBoundingBox().inflate(64), m -> m.desk != null && m.isAlive());
		Set<BlockPos> taken = new HashSet<>();
		for (Motorist m : here) taken.add(m.desk);
		int room = Math.min(ARRIVING, MOST - here.size());
		for (Calora.Office office : land.offices(p.blockPosition(), 40)) {
			if (!Stores.ready(level, office.inside())) continue;
			int done = furnish(level, land, office), floor = office.floor(p.getY());
			for (int s = Math.max(0, floor - 1); s <= Math.max(2, floor + 1) && s < done; s++) {
				List<Vec3> errands = land.errands(office, s);
				for (BlockPos chair : land.chairs(office, s)) {
					if (room <= 0) return;
					if (Math.floorMod(chair.hashCode(), 10) > 5 || taken.contains(chair) || level.getGameTime() < free.getOrDefault(chair, 0L)
						|| !(level.getBlockState(chair).getBlock() instanceof StairBlock) || p.distanceToSqr(Vec3.atCenterOf(chair)) < 36) continue;
					Motorist m = City.person(level, chair, Motorist.SUIT + level.getRandom().nextInt(Motorist.LOOKS - Motorist.SUIT));
					if (m == null) continue;
					m.startWork(chair, errands);
					room--;
				}
			}
		}
	}

	/** Puts desks into a tower from before there were any, a few floors at a time. Returns how many floors are done. */
	private static int furnish(ServerLevel level, Calora land, Calora.Office office) {
		long key = BlockPos.asLong(office.x(), 0, office.z());
		List<Long> furnished = level.getAttachedOrElse(FURNISHED, List.of());
		if (furnished.contains(key)) return office.storeys();
		int done = progress.getOrDefault(key, 0);
		for (int i = 0; i < 4 && done < office.storeys(); i++) land.furnish(level, office, done++);
		progress.put(key, done);
		if (done == office.storeys()) {
			progress.remove(key);
			List<Long> more = new ArrayList<>(furnished);
			more.add(key);
			level.setAttached(FURNISHED, List.copyOf(more));
		}
		return done;
	}

	/** Nobody takes the desk of somebody who died for a while. */
	static void fell(Motorist m) {
		free.put(m.desk, m.level().getGameTime() + HIRING);
	}

	/** Whether nobody is near enough to see somebody at work. */
	public static boolean unseen(Entity m) {
		return m.level().players().stream().noneMatch(p -> Math.abs(p.getY() - m.getY()) < 20 && p.position().subtract(m.position()).horizontalDistanceSqr() < 60 * 60);
	}
}
