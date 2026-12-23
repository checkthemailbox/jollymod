package dev.jolly.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import dev.jolly.entity.Car;
import dev.jolly.entity.JabbaTrips;
import dev.jolly.entity.JabbaWorker;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * A garage that the mechanic puts up near a broken car when there is none about (see Tow), and that is gone again once he is
 * done and nobody is near it. The land it stands on is saved with the world until then, and put back block for block, also
 * after the game was closed or crashed in between. It only ever stands on natural land.
 */
public final class PopUp {
	private PopUp() {}

	/** What it takes up, from the garage's corner: the garage with a level yard in front of it. */
	private static final BlockPos FROM = new BlockPos(-6, -9, -1), TO = new BlockPos(20, 10, 24);
	private static final int NEAR = 40, FAR = 110, QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private record Place(ResourceKey<Level> level, BlockPos corner, List<BlockState> palette, int[] land) {
		static final Codec<Place> CODEC = RecordCodecBuilder.create(i -> i.group(ResourceKey.codec(Registries.DIMENSION).fieldOf("level").forGetter(Place::level), BlockPos.CODEC.fieldOf("corner").forGetter(Place::corner),
			BlockState.CODEC.listOf().fieldOf("palette").forGetter(Place::palette), Codec.INT_STREAM.xmap(IntStream::toArray, Arrays::stream).fieldOf("land").forGetter(Place::land)).apply(i, Place::new));

		AABB area() {
			return PopUp.area(corner);
		}
	}

	private static final class Places extends SavedData {
		static final SavedDataType<Places> TYPE = new SavedDataType<>(JollyMod.id("popup_garages"), () -> new Places(List.of()),
			Place.CODEC.listOf().xmap(Places::new, p -> p.all), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
		final List<Place> all;

		Places(List<Place> all) {
			this.all = new ArrayList<>(all);
		}

		static Places get(MinecraftServer server) {
			return server.overworld().getDataStorage().computeIfAbsent(TYPE);
		}
	}

	/** The corners of the ones he still needs. */
	private static final Set<BlockPos> used = new HashSet<>();

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 11) return;
			Places places = Places.get(server);
			if (places.all.removeIf(p -> !used.contains(p.corner) && gone(server, p))) places.setDirty();
		});
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s -> used.clear());
		// it is only lent: or everybody would call him for his anvil
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> !(level instanceof ServerLevel server)
			|| Places.get(server.getServer()).all.stream().noneMatch(p -> p.level == level.dimension() && p.area().contains(Vec3.atCenterOf(pos))));
	}

	public static int count(MinecraftServer server) {
		return Places.get(server).all.size();
	}

	private static AABB area(BlockPos corner) {
		return AABB.encapsulatingFullBlocks(corner.offset(FROM), corner.offset(TO));
	}

	private static Iterable<BlockPos> blocks(BlockPos corner, int bottom) {
		return BlockPos.betweenClosed(corner.offset(FROM).atY(corner.getY() + bottom), corner.offset(TO));
	}

	/** The best place for one: loaded land not far away, as flat and dry as there is, with nothing on it that somebody built. Null if there is none. */
	public static @Nullable BlockPos find(ServerLevel level, BlockPos from) {
		record Spot(BlockPos corner, double cost) {}
		List<Spot> spots = new ArrayList<>();
		for (int dx = -FAR; dx <= FAR; dx += 5) for (int dz = -FAR; dz <= FAR; dz += 5) {
			double far = Math.hypot(dx, dz);
			if (far < NEAR || far > FAR) continue;
			BlockPos corner = from.offset(dx - 7, 0, dz - 11);
			if (!ticking(level, corner)) continue;
			int[] ys = new int[63];
			int n = 0, wet = 0;
			for (int x = FROM.getX(); x <= TO.getX(); x += 4) for (int z = FROM.getZ(); z <= TO.getZ(); z += 3) {
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, corner.getX() + x, corner.getZ() + z);
				ys[n++] = y;
				if (!level.getFluidState(new BlockPos(corner.getX() + x, y - 1, corner.getZ() + z)).isEmpty()) wet++;
			}
			Arrays.sort(ys, 0, n);
			int y = ys[n / 2];
			double rough = 0;
			for (int i = 0; i < n; i++) rough += Math.abs(ys[i] - y);
			spots.add(new Spot(corner.atY(y), rough / n * 4 + wet * 10.0 / n + far * 0.04));
		}
		spots.sort(java.util.Comparator.comparingDouble(Spot::cost));
		for (Spot s : spots.subList(0, Math.min(200, spots.size()))) if (free(level, s.corner)) return s.corner;
		return null;
	}

	private static boolean ticking(ServerLevel level, BlockPos corner) {
		for (int x : new int[] {FROM.getX(), 7, TO.getX()}) for (int z : new int[] {FROM.getZ(), 11, TO.getZ()}) {
			BlockPos at = corner.offset(x, 0, z);
			if (!JabbaTrips.ready(level, at.getX(), at.getZ()) || !level.isPositionEntityTicking(at)) return false;
		}
		return true;
	}

	private static boolean free(ServerLevel level, BlockPos corner) {
		if (corner.getY() + FROM.getY() <= level.getMinY() || corner.getY() + TO.getY() >= level.getMaxY()) return false;
		for (BlockPos pos : blocks(corner, -1)) if (!natural(level.getBlockState(pos))) return false;
		return Places.get(level.getServer()).all.stream().noneMatch(p -> p.level == level.dimension() && p.area().intersects(area(corner)))
			&& level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, area(corner).inflate(4), e -> e instanceof Car || e instanceof Player || e instanceof net.minecraft.world.entity.decoration.HangingEntity || e instanceof net.minecraft.world.entity.decoration.ArmorStand).isEmpty();
	}

	/** Whether it is land that nobody can have built: only that is ever cleared away. */
	private static boolean natural(BlockState s) {
		if (s.isAir()) return true;
		if (s.hasBlockEntity() || s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) return false;
		return s.is(Blocks.WATER) || s.canBeReplaced() || s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.GRASS_BLOCKS) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD)
			|| s.is(BlockTags.OVERWORLD_NATURAL_LOGS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.SNOW) || s.is(BlockTags.ICE) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.TERRACOTTA) || s.is(BlockTags.ORES)
			|| s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.CACTUS) || s.is(Blocks.SUGAR_CANE) || s.is(Blocks.KELP) || s.is(Blocks.KELP_PLANT)
			|| s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.MUSHROOM_STEM);
	}

	/** Puts one up where find said; it stays until release. */
	static void build(ServerLevel level, BlockPos corner) {
		build(level, corner, (l, c) -> Roadside.popUp(l, c, FROM, TO));
	}

	/** The same with something else than a garage on it. */
	static void build(ServerLevel level, BlockPos corner, java.util.function.BiConsumer<ServerLevel, BlockPos> what) {
		List<BlockState> palette = new ArrayList<>();
		List<Integer> land = new ArrayList<>();
		for (BlockPos pos : blocks(corner, FROM.getY())) {
			BlockState s = level.getBlockState(pos);
			int i = palette.indexOf(s);
			if (i < 0) {
				i = palette.size();
				palette.add(s);
			}
			land.add(i);
		}
		Places places = Places.get(level.getServer());
		places.all.add(new Place(level.dimension(), corner, palette, land.stream().mapToInt(i -> i).toArray()));
		places.setDirty();
		used.add(corner);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area(corner), e -> !(e instanceof Player))) e.teleportTo(corner.getX() + 7.5, corner.getY(), corner.getZ() + 23.5); // not into a wall
		for (BlockPos pos : blocks(corner, -1)) if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
		what.accept(level, corner);
	}

	/** He doesn't need it any more. */
	static void release(@Nullable BlockPos corner) {
		used.remove(corner);
	}

	/** Puts the land back, once no player is near and no car stands in it; true when that is done. */
	private static boolean gone(MinecraftServer server, Place p) {
		ServerLevel level = server.getLevel(p.level);
		if (level == null) return false;
		if (level.players().stream().anyMatch(who -> p.area().inflate(20).contains(who.position()))) return false;
		boolean loaded = true;
		for (int x = p.corner.getX() + FROM.getX() >> 4; x <= p.corner.getX() + TO.getX() >> 4; x++) for (int z = p.corner.getZ() + FROM.getZ() >> 4; z <= p.corner.getZ() + TO.getZ() >> 4; z++) {
			level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, new ChunkPos(x, z), 2); // lasts two seconds
			loaded &= JabbaTrips.ready(level, x << 4, z << 4) && level.areEntitiesLoaded(new ChunkPos(x, z).pack());
		}
		if (!loaded || !level.getEntitiesOfClass(Car.class, p.area(), c -> !c.isRemoved()).isEmpty()) return false;
		for (JabbaWorker w : level.getEntitiesOfClass(JabbaWorker.class, p.area().inflate(8), JabbaWorker::atWork)) {
			level.sendParticles(ParticleTypes.POOF, w.getX(), w.getY() + 1, w.getZ(), 20, 0.5, 0.6, 0.5, 0.02);
			w.discard();
		}
		int i = 0;
		for (BlockPos pos : blocks(p.corner, FROM.getY())) {
			BlockState was = p.palette.get(p.land[i++]);
			if (level.getBlockState(pos) == was) continue;
			if (level.getBlockEntity(pos) instanceof Container c) { // what somebody put in there
				Containers.dropContents(level, pos, c);
				c.clearContent();
			}
			level.setBlock(pos, was, QUIET);
		}
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.area()))
			e.teleportTo(e.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, e.getBlockX(), e.getBlockZ()), e.getZ());
		return true;
	}
}
