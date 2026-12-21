package dev.jolly.entity;

import dev.jolly.JollyMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * A temporary crater: a wide dent spreads out from the impact as a shockwave over a couple of seconds and
 * is put back exactly a few seconds later. Each batch of blocks (states and block entities, so chest
 * contents too) is written to disk in the world folder before it is removed, without drops. Creatures
 * caught in it take no fall damage and are put back where they stood. If the server stops at any point,
 * the saved batches are restored, at the latest on the next start, so the world is never left with the hole.
 */
public final class Crater {
	/** 12 chunks: about a normal view distance. Further out nobody can see it, it would only cost lag. */
	public static final int RADIUS = 192, DEPTH = 28;
	public static final long RESTORE_MS = 5000; // wall clock: after a lag spike the server runs ticks faster to catch up
	/** Blocks removed or put back per tick, so the work is spread out instead of freezing the server. */
	private static final int BUDGET = 30_000;
	/** Remove: tell clients, no neighbour updates, no drops, no block entity side effects (contents dropping). */
	private static final int REMOVE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
	/** Put back: tell clients, no neighbour updates, no on-place reactions (TNT, falling sand, etc.). */
	private static final int RESTORE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;

	private enum Phase { IDLE, BLASTING, WAITING, RESTORING }

	private static Phase phase = Phase.IDLE;
	private static @Nullable ServerLevel level;
	private static BlockPos centre = BlockPos.ZERO;
	private static long[] columns = new long[0]; // x/z of every column in the dent, nearest first
	private static int nextColumn, part;
	private static long restoreAt;
	private static final List<UUID> caught = new ArrayList<>();

	private Crater() {}

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> restoreAll(server)); // a crater left by a stop or crash
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (busy()) restoreAll(server);
		});
		ServerTickEvents.END_SERVER_TICK.register(Crater::tick);
	}

	public static boolean busy() {
		return phase != Phase.IDLE;
	}

	public static Path dir(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve("jolly_crater");
	}

	/** Starts the shockwave at {@code impact}. Does nothing if a crater is already under way or unrestored. */
	public static boolean blast(ServerLevel lvl, BlockPos impact) {
		MinecraftServer server = lvl.getServer();
		if (busy() || Files.exists(dir(server))) return false;
		List<long[]> cols = new ArrayList<>();
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				long d2 = (long) x * x + (long) z * z;
				if (d2 <= (long) RADIUS * RADIUS) cols.add(new long[] {d2, BlockPos.asLong(impact.getX() + x, 0, impact.getZ() + z)});
			}
		}
		cols.sort((a, b) -> Long.compare(a[0], b[0]));
		columns = cols.stream().mapToLong(c -> c[1]).toArray();
		ListTag creatures = new ListTag();
		caught.clear();
		for (Entity e : lvl.getEntitiesOfClass(LivingEntity.class, new AABB(impact).inflate(RADIUS + 8, 400, RADIUS + 8))) {
			CompoundTag t = new CompoundTag();
			t.putString("u", e.getUUID().toString());
			t.putDouble("x", e.getX());
			t.putDouble("y", e.getY());
			t.putDouble("z", e.getZ());
			t.putFloat("yr", e.getYRot());
			t.putFloat("xr", e.getXRot());
			creatures.add(t);
			caught.add(e.getUUID());
		}
		CompoundTag meta = new CompoundTag();
		meta.putString("dim", lvl.dimension().identifier().toString());
		meta.put("ent", creatures);
		try {
			Files.createDirectories(dir(server));
			NbtIo.writeCompressed(meta, dir(server).resolve("meta.dat"));
		} catch (IOException e) {
			JollyMod.LOG.error("Could not save the crater copy, so nothing was removed", e);
			return false;
		}
		level = lvl;
		centre = impact;
		nextColumn = 0;
		part = 0;
		phase = Phase.BLASTING;
		return true;
	}

	private static void tick(MinecraftServer server) {
		if (!busy() || level == null) return;
		for (UUID id : caught) { // nobody dies from the fall into the hole
			Entity e = level.getEntity(id);
			if (e != null) e.resetFallDistance();
		}
		switch (phase) {
			case BLASTING -> {
				if (!blastBatch(server)) {
					restoreAll(server); // could not save: put back what was already removed
					return;
				}
				if (nextColumn >= columns.length) {
					phase = Phase.WAITING;
					restoreAt = System.currentTimeMillis() + RESTORE_MS;
					JollyMod.LOG.info("Crater at {}: saved {} parts", centre, part);
				}
			}
			case WAITING -> {
				if (System.currentTimeMillis() >= restoreAt) phase = Phase.RESTORING;
			}
			case RESTORING -> {
				if (restoreNextPart(server)) finish(server);
			}
			default -> {}
		}
	}

	/** Copies the next batch of columns to disk, then removes them. False if the copy could not be saved. */
	private static boolean blastBatch(MinecraftServer server) {
		ServerLevel lvl = level;
		Map<BlockState, Integer> palette = new HashMap<>();
		ListTag paletteTag = new ListTag(), blockEntities = new ListTag();
		List<Long> positions = new ArrayList<>();
		List<Integer> states = new ArrayList<>();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		double reach = 0;
		while (nextColumn < columns.length && positions.size() < BUDGET) {
			BlockPos col = BlockPos.of(columns[nextColumn++]);
			if (!JabbaTrips.ready(lvl, col.getX(), col.getZ())) continue; // outside every player's view: nobody would see it
			int dx = col.getX() - centre.getX(), dz = col.getZ() - centre.getZ();
			double r = Math.sqrt(dx * dx + dz * dz) / RADIUS;
			reach = r;
			int ground = lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, col.getX(), col.getZ());
			int top = lvl.getHeight(Heightmap.Types.WORLD_SURFACE, col.getX(), col.getZ());
			// a bowl: deepest at the impact, shallow at the rim
			int bottom = Math.max(lvl.getMinY() + 1, ground - (int) Math.round(DEPTH * (1 - r * r)) - 1);
			for (int y = bottom; y < top; y++) { // bottom up, so blocks go back onto their supports
				p.set(col.getX(), y, col.getZ());
				BlockState state = lvl.getBlockState(p);
				if (state.isAir()) continue;
				Integer idx = palette.get(state);
				if (idx == null) {
					palette.put(state, idx = palette.size());
					paletteTag.add(NbtUtils.writeBlockState(state));
				}
				positions.add(p.asLong());
				states.add(idx);
				BlockEntity be = lvl.getBlockEntity(p);
				if (be != null) {
					CompoundTag t = new CompoundTag();
					t.putLong("p", p.asLong());
					t.put("t", be.saveWithFullMetadata(lvl.registryAccess()));
					blockEntities.add(t);
				}
			}
		}
		if (positions.isEmpty()) return true;
		CompoundTag root = new CompoundTag();
		root.put("palette", paletteTag);
		root.put("pos", new LongArrayTag(positions.stream().mapToLong(Long::longValue).toArray()));
		root.put("state", new IntArrayTag(states.stream().mapToInt(Integer::intValue).toArray()));
		root.put("be", blockEntities);
		try {
			NbtIo.writeCompressed(root, dir(server).resolve("part_%04d.dat".formatted(part++)));
		} catch (IOException e) {
			JollyMod.LOG.error("Could not save the crater copy; putting it back", e);
			return false;
		}
		// empty containers first so nothing spills, then clear (top down, so nothing hangs in the air)
		for (int i = positions.size() - 1; i >= 0; i--) {
			p.set(BlockPos.of(positions.get(i)));
			if (lvl.getBlockEntity(p) instanceof Clearable c) c.clearContent();
			lvl.setBlock(p, Blocks.AIR.defaultBlockState(), REMOVE);
		}
		// the shockwave: a ring of blasts at the current edge
		double ring = reach * RADIUS;
		for (int i = 0; i < 24; i++) {
			double a = i * Math.PI * 2 / 24 + reach * 7;
			double x = centre.getX() + Math.cos(a) * ring, z = centre.getZ() + Math.sin(a) * ring;
			int y = lvl.isLoaded(BlockPos.containing(x, 0, z)) ? lvl.getHeight(Heightmap.Types.WORLD_SURFACE, (int) x, (int) z) : centre.getY();
			lvl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, x, y + 1, z, 1, 1, 1, 1, 0);
		}
		if (part % 4 == 1) lvl.playSound(null, centre.getX() + ring, centre.getY(), centre.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.WEATHER, 30F, 0.4F);
		return true;
	}

	private static List<Path> parts(MinecraftServer server) {
		try (Stream<Path> s = Files.list(dir(server))) {
			return s.filter(f -> f.getFileName().toString().startsWith("part_")).sorted().toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	private static @Nullable ServerLevel savedLevel(MinecraftServer server) {
		try {
			CompoundTag meta = NbtIo.readCompressed(dir(server).resolve("meta.dat"), NbtAccounter.unlimitedHeap());
			return server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(meta.getString("dim").orElse("minecraft:overworld"))));
		} catch (IOException e) {
			return server.overworld();
		}
	}

	/** Puts back one saved part and deletes it. True when no parts are left. */
	private static boolean restoreNextPart(MinecraftServer server) {
		List<Path> left = parts(server);
		if (left.isEmpty()) return true;
		Path file = left.getFirst();
		ServerLevel lvl = level != null ? level : savedLevel(server);
		if (lvl == null) return true;
		CompoundTag root;
		try {
			root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
		} catch (IOException e) {
			JollyMod.LOG.error("Could not read the crater copy {}; it is kept for another try", file, e);
			return true;
		}
		ListTag paletteTag = root.getListOrEmpty("palette");
		BlockState[] palette = new BlockState[paletteTag.size()];
		for (int i = 0; i < palette.length; i++) palette[i] = NbtUtils.readBlockState(lvl.holderLookup(Registries.BLOCK), paletteTag.getCompoundOrEmpty(i));
		long[] positions = root.getLongArray("pos").orElse(new long[0]);
		int[] states = root.getIntArray("state").orElse(new int[0]);
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int i = 0; i < positions.length; i++) {
			// a container placed in the hole meanwhile spills its items rather than losing them
			lvl.setBlock(p.set(BlockPos.of(positions[i])), palette[states[i]], RESTORE);
		}
		ListTag blockEntities = root.getListOrEmpty("be");
		for (int i = 0; i < blockEntities.size(); i++) {
			CompoundTag t = blockEntities.getCompoundOrEmpty(i);
			BlockPos pos = BlockPos.of(t.getLongOr("p", 0));
			BlockEntity be = lvl.getBlockEntity(pos);
			if (be == null) continue;
			be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, lvl.registryAccess(), t.getCompoundOrEmpty("t")));
			be.setChanged();
			lvl.sendBlockUpdated(pos, be.getBlockState(), be.getBlockState(), Block.UPDATE_CLIENTS);
		}
		try {
			Files.delete(file);
		} catch (IOException e) {
			JollyMod.LOG.error("Could not delete the crater copy {}", file, e);
			return true;
		}
		return left.size() == 1;
	}

	/** Puts creatures back where they stood and removes the saved copy. */
	private static void finish(MinecraftServer server) {
		ServerLevel lvl = level != null ? level : savedLevel(server);
		Path meta = dir(server).resolve("meta.dat");
		if (lvl != null && Files.exists(meta)) {
			try {
				ListTag creatures = NbtIo.readCompressed(meta, NbtAccounter.unlimitedHeap()).getListOrEmpty("ent");
				for (int i = 0; i < creatures.size(); i++) {
					CompoundTag t = creatures.getCompoundOrEmpty(i);
					Entity e = lvl.getEntity(UUID.fromString(t.getString("u").orElse("00000000-0000-0000-0000-000000000000")));
					if (e == null) continue;
					double x = t.getDoubleOr("x", e.getX()), y = t.getDoubleOr("y", e.getY()), z = t.getDoubleOr("z", e.getZ());
					if (e instanceof ServerPlayer sp) sp.connection.teleport(x, y, z, t.getFloatOr("yr", 0), t.getFloatOr("xr", 0));
					else e.teleportTo(x, y, z);
					e.setDeltaMovement(Vec3.ZERO);
					e.resetFallDistance();
				}
			} catch (IOException e) {
				JollyMod.LOG.error("Could not read {}", meta, e);
			}
		}
		if (parts(server).isEmpty()) {
			try {
				Files.deleteIfExists(meta);
				Files.deleteIfExists(dir(server));
			} catch (IOException e) {
				JollyMod.LOG.error("Could not delete the crater copy", e);
			}
		}
		phase = Phase.IDLE;
		level = null;
		caught.clear();
		JollyMod.LOG.info("Crater restored");
	}

	/** Puts back everything saved, all at once (server start or stop). */
	public static void restoreAll(MinecraftServer server) {
		if (!Files.isDirectory(dir(server))) {
			phase = Phase.IDLE;
			return;
		}
		while (!restoreNextPart(server)) {
			// one part at a time until none are left
		}
		finish(server);
	}
}
