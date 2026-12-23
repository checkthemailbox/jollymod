package dev.jolly.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The land of Calora, a sunny coast that never ends: a neon beach strip, towers, suburbs with pools, docks, farmland, marshes
 * and long roads over the sea. A column of blocks depends only on the seed and its place, so chunks never have to agree on
 * anything. Streets run every {@link #CELL} blocks; what stands between four of them (a cell) is decided for all of it.
 */
public final class Calora extends ChunkGenerator {
	public static final MapCodec<Calora> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Biome.CODEC.fieldOf("biome").forGetter(c -> c.biome)).apply(i, i.stable(Calora::new)));
	public static final int CELL = 96, HEIGHT = 256, SEA = 62, GROUND = 63;
	/** Blocks from the middle of a street to the end of the asphalt, and to the end of the pavement. */
	public static final int ASPHALT = 5, PAVEMENT = 8, INSIDE = CELL - 2 * PAVEMENT;

	public enum Zone { SEA, COAST, MARSH, FARMS, SUBURB, DOCKS, CITY, STRIP, DOWNTOWN, PARK, POLICE, HOSPITAL, GUNS, GAS }

	private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(), SAND = Blocks.SAND.defaultBlockState(), GRASS = Blocks.GRASS_BLOCK.defaultBlockState(),
		WALK = concrete(DyeColor.LIGHT_GRAY), WHITE = concrete(DyeColor.WHITE), GREY = concrete(DyeColor.GRAY), QUARTZ = Blocks.SMOOTH_QUARTZ.defaultBlockState(), LAMP = Blocks.SEA_LANTERN.defaultBlockState(),
		TRUNK = Blocks.JUNGLE_LOG.defaultBlockState(), FROND = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), BUSH = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
		POST = Blocks.IRON_BARS.defaultBlockState(), LADDER = Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, net.minecraft.core.Direction.SOUTH);
	private static final BlockState[] PASTEL = {WHITE, concrete(DyeColor.PINK), concrete(DyeColor.LIGHT_BLUE), concrete(DyeColor.YELLOW), QUARTZ, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.CUT_COPPER.waxed().oxidized().defaultBlockState(), terracotta(DyeColor.WHITE)};
	private static final BlockState[] GLASS = {glass(DyeColor.LIGHT_BLUE), glass(DyeColor.CYAN), glass(DyeColor.BLUE), glass(DyeColor.GRAY)};
	private static final BlockState[] ROOF = {terracotta(DyeColor.ORANGE), terracotta(DyeColor.RED), terracotta(DyeColor.CYAN)};
	private static final BlockState[] CONTAINER = {concrete(DyeColor.RED), concrete(DyeColor.BLUE), concrete(DyeColor.ORANGE), concrete(DyeColor.GREEN), WHITE};

	private static BlockState concrete(DyeColor c) {
		return Blocks.CONCRETE.pick(c).defaultBlockState();
	}

	private static BlockState terracotta(DyeColor c) {
		return Blocks.DYED_TERRACOTTA.pick(c).defaultBlockState();
	}

	private static BlockState glass(DyeColor c) {
		return Blocks.STAINED_GLASS.pick(c).defaultBlockState();
	}

	private final Holder<Biome> biome;
	private final ConcurrentHashMap<Long, Zone> zones = new ConcurrentHashMap<>();
	private volatile long seed;
	public final CaloraRoads roads = new CaloraRoads();

	public Calora(Holder<Biome> biome) {
		super(new FixedBiomeSource(biome));
		this.biome = biome;
	}

	/** Straight streets, as Traffic wants to know them. */
	public static final class CaloraRoads extends Roads {
		@Override
		public double line(boolean alongZ, int k) {
			return k * CELL;
		}

		@Override
		public int before(boolean alongZ, double s) {
			return (int) Math.floor(s / CELL);
		}

		@Override
		public int nearest(boolean alongZ, double x, double z) {
			return (int) Math.round((alongZ ? x : z) / CELL);
		}

		@Override
		public double centre(boolean alongZ, int k, double s) {
			return k * CELL;
		}

		@Override
		public double across(boolean alongZ, int k, double x, double z) {
			return (alongZ ? x : z) - k * CELL;
		}

		@Override
		public double height(boolean alongZ, int k, double s) {
			return GROUND + 1;
		}
	}

	// ---------- the plan ----------

	private double hash(long a, long b, long c) {
		long h = seed ^ a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
		h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
		h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
		return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
	}

	private int pick(int n, long a, long b, long c) {
		return (int) (hash(a, b, c) * n);
	}

	/** Smooth noise from -1 to 1. */
	private double noise(double x, double z, long salt) {
		int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
		double fx = x - ix, fz = z - iz;
		fx = fx * fx * (3 - 2 * fx);
		fz = fz * fz * (3 - 2 * fz);
		double a = hash(ix, iz, salt) * (1 - fx) + hash(ix + 1, iz, salt) * fx, b = hash(ix, iz + 1, salt) * (1 - fx) + hash(ix + 1, iz + 1, salt) * fx;
		return (a * (1 - fz) + b * fz) * 2 - 1;
	}

	/** Above 0 it is land, up to 0.08 beach. */
	private double coast(double x, double z) {
		double wild = 0.18 + noise(x / 1100, z / 1100, 1) * 0.8 + noise(x / 260, z / 260, 2) * 0.13, w = middle(x, z);
		return wild * (1 - w) + (330 - x) / 1100 * w + noise(x / 60, z / 60, 3) * 0.02;
	}

	/** 1 in the middle of the world, where there is always the big city with its beach to the east, to 0 far out. */
	private static double middle(double x, double z) {
		return Math.exp(-(x * x + z * z) / (900.0 * 900));
	}

	public Zone zone(int i, int j) {
		if (zones.size() > 50_000) zones.clear();
		return zones.computeIfAbsent((long) i << 32 | j & 0xFFFFFFFFL, key -> plan(i, j));
	}

	private Zone plan(int i, int j) {
		double least = 9, most = -9;
		for (int a = 0; a <= 4; a++) for (int b = 0; b <= 4; b++) {
			double c = coast((i + a / 4.0) * CELL, (j + b / 4.0) * CELL);
			least = Math.min(least, c);
			most = Math.max(most, c);
		}
		if (most < 0) return Zone.SEA;
		if (least < 0.09) return Zone.COAST;
		double x = (i + 0.5) * CELL, z = (j + 0.5) * CELL, town = noise(x / 1500, z / 1500, 4) * 0.8 + noise(x / 400, z / 400, 5) * 0.35 + 0.22 + middle(x, z) * 0.4, roll = hash(i, j, 6);
		if (town < -0.32) return Zone.MARSH;
		if (town < -0.08) return Zone.FARMS;
		if (roll < 0.05) return Zone.GAS;
		if (roll < 0.08) return Zone.POLICE;
		if (roll < 0.1) return Zone.GUNS;
		if (roll < 0.12) return Zone.HOSPITAL;
		if (roll < 0.18) return Zone.PARK;
		if (least < 0.17) return town > 0.05 ? Zone.STRIP : Zone.DOCKS;
		return town > 0.42 ? Zone.DOWNTOWN : town > 0.2 ? Zone.CITY : hash(Math.floorDiv(i, 4), Math.floorDiv(j, 4), 7) < 0.15 ? Zone.DOCKS : Zone.SUBURB;
	}

	/** The way in of the nearest place of a kind, or null if there is none for a long way. */
	public @Nullable BlockPos nearest(Zone kind, BlockPos from) {
		int i = Math.floorDiv(from.getX(), CELL), j = Math.floorDiv(from.getZ(), CELL);
		for (int r = 0; r < 24; r++) for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++)
			if (Math.max(Math.abs(a), Math.abs(b)) == r && zone(i + a, j + b) == kind) return new BlockPos((i + a) * CELL + CELL / 2, GROUND + 1, (j + b) * CELL + PAVEMENT + 20);
		return null;
	}

	/** A place on a shelf for something on display. */
	public record Shelf(BlockPos at, net.minecraft.core.Direction facing) {}

	/** What is where in a store. counter: a block that is only there once it is furnished; spots: where customers stand. */
	public record Store(Zone zone, net.minecraft.world.phys.AABB inside, BlockPos clerk, BlockPos counter, List<Shelf> shelves, List<net.minecraft.world.phys.Vec3> spots) {}

	/** The store of a cell, or null. */
	public @Nullable Store store(int i, int j) {
		Zone zone = zone(i, j);
		int x = i * CELL + PAVEMENT, z = j * CELL + PAVEMENT, y = GROUND + 1;
		java.util.ArrayList<Shelf> shelves = new java.util.ArrayList<>();
		if (zone == Zone.GUNS) {
			x += (INSIDE - 26) / 2;
			z += 24;
			for (int u = 5; u <= 21; u += 2) shelves.add(new Shelf(new BlockPos(x + u, y + 1 + u / 2 % 2, z + 18), net.minecraft.core.Direction.NORTH));
			return new Store(zone, new net.minecraft.world.phys.AABB(x, y, z, x + 26, y + 5, z + 20), new BlockPos(x + 13, y, z + 17), new BlockPos(x + 10, y, z + 16), shelves, List.of());
		}
		if (zone != Zone.GAS) return null;
		x += 26;
		z += 46;
		for (int v : new int[] {6, 10}) for (int u = 4; u <= 15; u += 2) for (int h = 0; h < 2; h++) {
			shelves.add(new Shelf(new BlockPos(x + u, y + h, z + v - 1), net.minecraft.core.Direction.NORTH));
			shelves.add(new Shelf(new BlockPos(x + u + 1, y + h, z + v + 1), net.minecraft.core.Direction.SOUTH));
		}
		java.util.ArrayList<net.minecraft.world.phys.Vec3> spots = new java.util.ArrayList<>();
		for (double v : new double[] {3.5, 8.5, 12.4}) for (int u = 3; u <= 18; u += 3) spots.add(new net.minecraft.world.phys.Vec3(x + u + 0.5, y, z + v));
		return new Store(zone, new net.minecraft.world.phys.AABB(x, y, z, x + 28, y + 5, z + 16), new BlockPos(x + 22, y, z + 6), new BlockPos(x + 21, y, z + 6), shelves, spots);
	}

	/** Puts into a store that was made before there was anything in it what belongs there now. */
	public void furnish(net.minecraft.server.level.ServerLevel level, Store store) {
		BlockState[] o = new BlockState[HEIGHT];
		var box = store.inside;
		for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(box.getMinPosition()), BlockPos.containing(box.getMaxPosition()))) {
			if (at.getY() != GROUND + 1 || !level.isLoaded(at)) continue;
			column(at.getX(), at.getZ(), o);
			for (int y = GROUND; y <= GROUND + 4; y++) {
				BlockPos b = at.atY(y);
				if (o[y] != null && level.getBlockState(b).isAir()) level.setBlock(b, o[y], Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
	}

	/** Beside every gas station's store stood a portal that was always lit; the ones in older worlds still lead home. */
	private static final int OUT_U = 62, OUT_V = 42;

	/** Whether a portal here is one of those, and not one that somebody built. */
	public boolean wayOut(BlockPos at) {
		int u = Math.floorMod(at.getX(), CELL) - PAVEMENT - OUT_U, v = Math.floorMod(at.getZ(), CELL) - PAVEMENT - OUT_V;
		return u >= 0 && u < 4 && v == 0 && zone(Math.floorDiv(at.getX(), CELL), Math.floorDiv(at.getZ(), CELL)) == Zone.GAS;
	}

	private static boolean built(Zone z) {
		return z.ordinal() >= Zone.SUBURB.ordinal();
	}

	/** Whether a street has asphalt between two crossings: every fourth runs on for ever, the others only through towns. */
	private boolean street(boolean alongZ, int k, int j) {
		return Math.floorMod(k, 4) == 0 || built(alongZ ? zone(k - 1, j) : zone(j, k - 1)) || built(alongZ ? zone(k, j) : zone(j, k));
	}

	// ---------- a column ----------

	private static void fill(BlockState[] o, int from, int to, BlockState s) {
		for (int y = Math.max(0, from); y <= to && y < o.length; y++) o[y] = s;
	}

	/** Everything at x, z, from the bottom up; null is air. */
	void column(int x, int z, BlockState[] o) {
		Arrays.fill(o, null);
		int i = Math.floorDiv(x, CELL), j = Math.floorDiv(z, CELL), lx = Math.floorMod(x, CELL), lz = Math.floorMod(z, CELL);
		Zone zone = zone(i, j);
		double c = coast(x, z);
		int top = GROUND;
		BlockState skin = GRASS, under = Blocks.DIRT.defaultBlockState();
		if (c < 0.08) {
			skin = under = SAND;
			top = c < 0 ? SEA - 2 - (int) Math.min(26, -c * 160) : c < 0.03 ? SEA : GROUND;
		} else if (zone == Zone.MARSH) {
			double wet = noise(x / 14.0, z / 14.0, 8) + noise(x / 45.0, z / 45.0, 9) * 0.6;
			if (wet > 0.1) {
				top = SEA - 1;
				skin = Blocks.MUD.defaultBlockState();
			}
		}
		o[0] = Blocks.BEDROCK.defaultBlockState();
		fill(o, 1, top - 4, Blocks.STONE.defaultBlockState());
		fill(o, top - 3, top - 1, under);
		o[top] = skin;
		fill(o, top + 1, SEA, WATER);
		boolean land = top == GROUND;

		// how far from the middle of the nearest street along z (a) and along x (b), and whether those are there
		int kz = lx < CELL / 2 ? i : i + 1, kx = lz < CELL / 2 ? j : j + 1, da = x - kz * CELL, db = z - kx * CELL;
		double a = Math.abs(da + 0.5), b = Math.abs(db + 0.5);
		boolean north = street(true, kz, j), east = street(false, kx, i);
		// where streets meet, the one that ends there still reaches the middle
		boolean onA = a < ASPHALT && (north || b < PAVEMENT && street(true, kz, kx == j ? j - 1 : j + 1)), onB = b < ASPHALT && (east || a < PAVEMENT && street(false, kx, kz == i ? i - 1 : i + 1));
		boolean sideA = a < PAVEMENT && north, sideB = b < PAVEMENT && east;
		if (onA || onB) {
			if (!land) causeway(o, top, da, db, onA && b >= PAVEMENT ? z : x);
			boolean crossing = a < PAVEMENT && b < PAVEMENT;
			SlopeBlock.Line line = SlopeBlock.Line.NONE;
			if (!crossing) {
				int d = onA ? da : db, s = onA ? z : x;
				if (d == 0 && Math.floorMod(s, 6) < 3) line = onA ? SlopeBlock.Line.YELLOW_Z : SlopeBlock.Line.YELLOW_X;
				else if (d == -ASPHALT || d == ASPHALT - 1) line = onA ? SlopeBlock.Line.WHITE_Z : SlopeBlock.Line.WHITE_X;
			}
			o[GROUND] = JollyRegistry.ASPHALT.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 8).setValue(SlopeBlock.LINE, line);
			return;
		}
		if (sideA || sideB) {
			if (!land) causeway(o, top, da, db, sideA ? z : x);
			o[GROUND] = WALK;
			int s = sideA ? Math.floorMod(z, 24) : Math.floorMod(x, 24), out = (int) (sideA ? a : b);
			if (!land || !built(zone) && zone != Zone.COAST) {
				if (!land && out == PAVEMENT - 1 && !(a < PAVEMENT && b < PAVEMENT)) o[GROUND + 1] = WHITE; // the railing
			} else if (!(a < PAVEMENT && b < PAVEMENT) && s == 12 && out == 6) { // a street lamp
				fill(o, GROUND + 1, GROUND + 5, POST);
				o[GROUND + 6] = LAMP;
			}
			if (built(zone) || zone == Zone.COAST) streetPalms(o, x, z, da, db, sideA);
			return;
		}
		if (zone == Zone.COAST || zone == Zone.SEA) {
			shore(o, x, z, c, top);
			return;
		}
		int u = lx - PAVEMENT, v = lz - PAVEMENT;
		switch (zone) {
			case MARSH -> marsh(o, x, z, top);
			case FARMS -> farms(o, i, j, u, v, x, z);
			case PARK -> park(o, i, j, u, v, x, z);
			case DOWNTOWN -> lots(o, i, j, u, v, 38, 38, this::tower);
			case CITY -> lots(o, i, j, u, v, 38, 38, this::flats);
			case STRIP -> lots(o, i, j, u, v, 38, 80, this::hotel);
			case SUBURB -> lots(o, i, j, u, v, 25, 38, this::villa);
			case DOCKS -> lots(o, i, j, u, v, 80, 38, this::warehouse);
			case POLICE, HOSPITAL, GUNS -> service(o, zone, i, j, u, v);
			case GAS -> gas(o, u, v);
			default -> {}
		}
	}

	/** A road over water: a deck on pillars. */
	private static void causeway(BlockState[] o, int top, int da, int db, int s) {
		o[GROUND - 1] = WHITE;
		if (Math.floorMod(s, 16) < 2 && (Math.abs(da + 0.5) > 5 || Math.abs(db + 0.5) > 5)) fill(o, top, GROUND - 2, WHITE);
	}

	/** One frond-topped trunk, dx and dz away. */
	private static void palm(BlockState[] o, int dx, int dz, int base, int tall) {
		int ax = Math.abs(dx), az = Math.abs(dz), far = Math.max(ax, az);
		if (dx == 0 && dz == 0) {
			fill(o, base + 1, base + tall, TRUNK);
			o[base + tall + 1] = FROND;
		} else if (far <= 4 && (ax == 0 || az == 0 || ax == az && far <= 3)) { // eight fronds, hanging at the tips
			int y = base + tall + (far == 1 ? 1 : far == 2 ? 1 : far == 3 ? 0 : -1);
			if (o[y] == null) o[y] = FROND;
		}
	}

	private void streetPalms(BlockState[] o, int x, int z, int da, int db, boolean alongZ) {
		int along = alongZ ? z : x, d = alongZ ? da : db, near = Math.floorDiv(along + 12, 24) * 24, side = d < 0 ? -7 : 6, k = Math.floorMod(near, CELL);
		if (k == 0) return; // not on a crossing
		palm(o, alongZ ? d - side : along - near, alongZ ? along - near : d - side, GROUND, 7 + pick(4, near, d < 0 ? 1 : 0, alongZ ? 10 : 11));
	}

	/** Palms strewn over an area, one at most in every square of so many blocks. */
	private void scatter(BlockState[] o, int x, int z, int step, double chance, int base, long salt) {
		for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
			int i = Math.floorDiv(x, step) + a, j = Math.floorDiv(z, step) + b;
			if (hash(i, j, salt) > chance) continue;
			int px = i * step + pick(step, i, j, salt + 1), pz = j * step + pick(step, i, j, salt + 2);
			if (Math.abs(px - x) > 4 || Math.abs(pz - z) > 4 || coast(px, pz) < 0.035 || nearStreet(px) || nearStreet(pz)) continue;
			palm(o, x - px, z - pz, base, 7 + pick(5, i, j, salt + 3));
		}
	}

	private static boolean nearStreet(int x) {
		int l = Math.floorMod(x, CELL);
		return l < PAVEMENT + 4 || l > CELL - PAVEMENT - 5;
	}

	// ---------- the wild ----------

	private void shore(BlockState[] o, int x, int z, double c, int top) {
		scatter(o, x, z, 15, 0.45, GROUND, 20);
		if (c < 0.03 || c >= 0.08) return;
		// parasols with towels under them, and a lifeguard's hut here and there
		int i = Math.floorDiv(x, 9), j = Math.floorDiv(z, 9), dx = Math.floorMod(x, 9) - 4, dz = Math.floorMod(z, 9) - 4, r = Math.max(Math.abs(dx), Math.abs(dz));
		if (coast(i * 9 + 4, j * 9 + 4) > 0.036 && coast(i * 9 + 4, j * 9 + 4) < 0.074 && hash(i, j, 24) < 0.3) {
			DyeColor colour = List.of(DyeColor.PINK, DyeColor.YELLOW, DyeColor.CYAN, DyeColor.ORANGE, DyeColor.WHITE).get(pick(5, i, j, 25));
			if (r == 0) fill(o, GROUND + 1, GROUND + 2, Blocks.OAK_FENCE.defaultBlockState());
			if (r <= 1) o[GROUND + 3] = Blocks.WOOL.pick((dx + dz & 1) == 0 ? colour : DyeColor.WHITE).defaultBlockState();
			if (dz == 2 && (dx == 0 || dx == 1)) o[GROUND + 1] = Blocks.CARPET.pick(colour).defaultBlockState();
		}
	}

	private void marsh(BlockState[] o, int x, int z, int top) {
		double roll = hash(x, z, 30);
		if (top < SEA) {
			if (roll < 0.02) o[SEA + 1] = Blocks.LILY_PAD.defaultBlockState();
		} else if (roll < 0.35) o[GROUND + 1] = Blocks.SHORT_GRASS.defaultBlockState();
		// mangroves: a round crown on a crooked foot
		for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
			int i = Math.floorDiv(x, 13) + a, j = Math.floorDiv(z, 13) + b;
			if (hash(i, j, 31) > 0.5) continue;
			int px = i * 13 + pick(13, i, j, 32), pz = j * 13 + pick(13, i, j, 33), tall = 5 + pick(4, i, j, 34);
			if (nearStreet(px) || nearStreet(pz)) continue;
			int dx = x - px, dz = z - pz, d = dx * dx + dz * dz;
			if (d == 0) fill(o, top + 1, GROUND + tall, Blocks.MANGROVE_LOG.defaultBlockState());
			else if (d <= 2) fill(o, top + 1, SEA + 1, Blocks.MANGROVE_ROOTS.defaultBlockState());
			if (d > 0 && d <= 14) for (int y = GROUND + tall - 1; y <= GROUND + tall + 2; y++) if (d + (y - GROUND - tall) * (y - GROUND - tall) * 3 <= 13) o[y] = Blocks.MANGROVE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		}
	}

	private void farms(BlockState[] o, int i, int j, int u, int v, int x, int z) {
		double roll = hash(i, j, 40);
		if (roll < 0.45 && u > 4 && v > 4 && u < INSIDE - 5 && v < INSIDE - 5) { // orange groves and cane, in rows
			if (roll < 0.22) {
				int dx = Math.floorMod(u, 7) - 3, dz = Math.floorMod(v, 7) - 3, d = dx * dx + dz * dz;
				if (d == 0) fill(o, GROUND + 1, GROUND + 2, Blocks.OAK_LOG.defaultBlockState());
				if (d <= 5) fill(o, GROUND + 3, GROUND + (d <= 2 ? 5 : 4), hash(x, z, 41) < 0.12 ? concrete(DyeColor.ORANGE) : BUSH);
			} else if (Math.floorMod(u, 5) < 3) fill(o, GROUND + 1, GROUND + 3, Blocks.BAMBOO.defaultBlockState());
			return;
		}
		if (hash(x, z, 42) < 0.25) o[GROUND + 1] = Blocks.SHORT_GRASS.defaultBlockState();
		scatter(o, x, z, 17, 0.35, GROUND, 43);
	}

	private void park(BlockState[] o, int i, int j, int u, int v, int x, int z) {
		double r = Math.hypot(u - INSIDE / 2.0 + 0.5, v - INSIDE / 2.0 + 0.5);
		if (r < 11) { // a round fountain
			o[GROUND] = r < 9 ? WATER : QUARTZ;
			if (r < 9) o[GROUND - 1] = r < 4 ? LAMP : QUARTZ;
			else o[GROUND + 1] = r > 10 ? null : QUARTZ;
			if (r < 1.5) fill(o, GROUND, GROUND + 5, QUARTZ);
			return;
		}
		if (r < 15 || Math.abs(u - v) < 3 || Math.abs(u + v - INSIDE + 1) < 3) {
			o[GROUND] = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
			return;
		}
		if (hash(x, z, 50) < 0.06) o[GROUND + 1] = (hash(x, z, 51) < 0.5 ? Blocks.PINK_TULIP : Blocks.ALLIUM).defaultBlockState();
		scatter(o, x, z, 12, 0.6, GROUND, 52);
	}

	// ---------- buildings ----------

	private interface Building {
		/** u, v: the place in a lot of w by d; id: a number of the lot's own. */
		void build(BlockState[] o, int u, int v, int w, int d, long id);
	}

	private void lots(BlockState[] o, int i, int j, int u, int v, int w, int d, Building building) {
		int gap = w == 25 ? 2 : 4, a = u / (w + gap), b = v / (d + gap), lu = u % (w + gap), lv = v % (d + gap);
		if (lu >= w || lv >= d) {
			o[GROUND] = Blocks.STONE_BRICKS.defaultBlockState();
			return;
		}
		building.build(o, lu, lv, w, d, lot(i, j, a, b));
	}

	/** Storeys of an office or flat: floors, a glass front, lights in some rooms, a ladder in the core and a way in at the bottom. */
	private void storeys(BlockState[] o, int u, int v, int w, int d, int storeys, int each, BlockState wall, BlockState window, int pillar, long id, boolean offices) {
		int edge = Math.min(Math.min(u, w - 1 - u), Math.min(v, d - 1 - v)), top = GROUND + storeys * each, along = u == 0 || u == w - 1 ? v : u, length = u == 0 || u == w - 1 ? d : w;
		boolean door = edge == 0 && Math.abs(along - length / 2) <= 1;
		int cu = u - w / 2, cv = v - d / 2;
		boolean shaft = storeys > 1 && cu == 0 && cv == 0, core = storeys > 1 && Math.abs(cu) <= 1 && Math.abs(cv) <= 1;
		o[GROUND] = QUARTZ;
		for (int s = 0; s < storeys; s++) {
			int y = GROUND + s * each;
			for (int h = 1; h <= each; h++) {
				BlockState b = null;
				if (edge == 0) b = door && s == 0 && h <= 3 ? null : h == each || along % pillar == 0 ? wall : window;
				else if (h == each) b = shaft ? null : (u % 6 == 3 && v % 6 == 3 && hash(id, s, (u / 6) * 31L + v / 6) < 0.35) ? LAMP : wall;
				if (core && !shaft && !(cu == 0 && cv == 1)) b = wall;
				if (core && cu == 0 && cv == 1 && h > 2) b = wall;
				if (shaft) b = LADDER;
				if (offices && b == null && edge > 0 && !core && h < 3) b = office(u, v, w, d, s, id, h);
				o[y + h] = b;
			}
		}
		if (edge == 0) o[top + 1] = wall;
	}

	/** Desks stand in rows, in squares of so many blocks. */
	private static final int DESK_U = 5, DESK_V = 4;
	private static final BlockState DESK = Blocks.OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP),
		CHAIR = Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.SOUTH);

	/** Whether something is a part of a desk. */
	public static boolean furniture(BlockState s) {
		return s.is(DESK.getBlock()) || s.is(CHAIR.getBlock()) || s.is(JollyRegistry.COMPUTER);
	}

	/** What a square of an office floor holds: 0 a desk, 1 a plant, 2 a water cooler, 3 a cabinet; -1 nothing. The core, and in the entrance hall the way to it, stay free. */
	private int square(int a, int b, int w, int d, int s, long id) {
		int u = 2 + a * DESK_U - w / 2, v = 2 + b * DESK_V - d / 2, wide = w - 3 - w / 2, deep = d - 3 - d / 2;
		if (a < 0 || b < 0 || u + 1 > wide || v + 2 > deep + 1) return -1;
		boolean acrossU = u + 1 >= -2 && u <= 2, acrossV = v + 1 >= -2 && v <= 2;
		if (acrossU && acrossV || s == 0 && (acrossU || acrossV)) return -1;
		double roll = hash(id, s + 1000, a * 100L + b);
		return roll < 0.74 ? 0 : roll < 0.82 ? 1 : roll < 0.9 ? 2 : roll < 0.96 ? 3 : -1;
	}

	/** What stands in an office, h (1 or 2) blocks above the floor of a storey, or null. */
	private @Nullable BlockState office(int u, int v, int w, int d, int s, long id, int h) {
		if (u < 2 || v < 2) return null;
		int a = (u - 2) / DESK_U, b = (v - 2) / DESK_V, mu = (u - 2) % DESK_U, mv = (v - 2) % DESK_V, kind = square(a, b, w, d, s, id);
		if (mu > 1 || mv > 1 || kind < 0) return null;
		if (kind == 0) {
			if (mv == 1) return mu == 0 && h == 1 ? CHAIR : null;
			if (h == 1) return DESK;
			return mu == 0 ? JollyRegistry.COMPUTER.defaultBlockState() : hash(id, s + 2000, a * 100L + b) < 0.35 ? Blocks.POTTED_FERN.defaultBlockState() : null;
		}
		if (mu > 0 || mv > 0) return kind == 3 && mv == 0 ? Blocks.BARREL.defaultBlockState() : null;
		return kind == 1 ? h == 1 ? terracotta(DyeColor.ORANGE) : BUSH : kind == 2 ? h == 1 ? QUARTZ : GLASS[0] : Blocks.BARREL.defaultBlockState();
	}

	/** A building full of offices: its corner, size, storeys and how high one is. */
	public record Office(long id, int x, int z, int w, int d, int storeys, int each) {
		public net.minecraft.world.phys.AABB inside() {
			return new net.minecraft.world.phys.AABB(x, GROUND + 1, z, x + w, GROUND + storeys * each, z + d);
		}

		/** The storey at a height. */
		public int floor(double y) {
			return Math.clamp(((int) Math.floor(y) - GROUND - 1) / each, 0, storeys - 1);
		}

		private BlockPos at(int u, int v, int s) {
			return new BlockPos(x + u, GROUND + 1 + s * each, z + v);
		}
	}

	/** The hotel (a: 0 or 1), tower or police station of a cell, whose storeys can be used for something; or null. */
	public @Nullable Office building(int i, int j, int a) {
		int x = i * CELL + PAVEMENT, z = j * CELL + PAVEMENT;
		long id = lot(i, j, a, 0);
		return switch (zone(i, j)) {
			case STRIP -> new Office(id, x + a * 42 + 2, z + 2, 34, 48, 5 + pick(6, id, 1, 62), 4);
			case DOWNTOWN -> {
				int in = plaza(id);
				yield new Office(id, x + a * 42 + in, z + in, 38 - 2 * in, 38 - 2 * in, towerStoreys(id), 5);
			}
			case POLICE -> new Office(i * 7919L + j, x + (INSIDE - 56) / 2, z + 24, 56, 36, 3, 5);
			default -> null;
		};
	}

	/** A place at the kerb of a street in town, or null if the cell is not in one. */
	public @Nullable BlockPos kerb(int i, int j, net.minecraft.util.RandomSource random) {
		return built(zone(i, j)) ? new BlockPos(i * CELL + ASPHALT, GROUND + 1, j * CELL + 20 + random.nextInt(CELL - 40)) : null;
	}

	/** The offices with a wall within so many blocks (less than a cell), the nearest first. */
	public List<Office> offices(BlockPos from, int far) {
		java.util.ArrayList<Office> out = new java.util.ArrayList<>();
		int i0 = Math.floorDiv(from.getX(), CELL), j0 = Math.floorDiv(from.getZ(), CELL);
		for (int i = i0 - 1; i <= i0 + 1; i++) for (int j = j0 - 1; j <= j0 + 1; j++) {
			Zone zone = zone(i, j);
			if (zone != Zone.DOWNTOWN && zone != Zone.CITY) continue;
			for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
				long id = lot(i, j, a, b);
				boolean tower = zone == Zone.DOWNTOWN;
				int in = tower ? plaza(id) : 2;
				out.add(new Office(id, i * CELL + PAVEMENT + a * 42 + in, j * CELL + PAVEMENT + b * 42 + in, 38 - 2 * in, 38 - 2 * in, tower ? towerStoreys(id) : flatStoreys(id), tower ? 5 : 4));
			}
		}
		java.util.function.ToDoubleFunction<Office> away = o -> Math.hypot(Math.max(0, Math.abs(from.getX() - o.x - o.w / 2.0) - o.w / 2.0), Math.max(0, Math.abs(from.getZ() - o.z - o.d / 2.0) - o.d / 2.0));
		out.removeIf(o -> away.applyAsDouble(o) > far);
		out.sort(java.util.Comparator.comparingDouble(away));
		return out;
	}

	/** The chairs at the desks of a storey. */
	public List<BlockPos> chairs(Office o, int s) {
		java.util.ArrayList<BlockPos> out = new java.util.ArrayList<>();
		for (int a = 0; a < o.w / DESK_U; a++) for (int b = 0; b < o.d / DESK_V; b++) if (square(a, b, o.w, o.d, s, o.id) == 0) out.add(o.at(2 + a * DESK_U, 3 + b * DESK_V, s));
		return out;
	}

	/** Where somebody stands at a water cooler or a cabinet of a storey. */
	public List<net.minecraft.world.phys.Vec3> errands(Office o, int s) {
		java.util.ArrayList<net.minecraft.world.phys.Vec3> out = new java.util.ArrayList<>();
		for (int a = 0; a < o.w / DESK_U; a++) for (int b = 0; b < o.d / DESK_V; b++) if (square(a, b, o.w, o.d, s, o.id) >= 2) out.add(net.minecraft.world.phys.Vec3.atBottomCenterOf(o.at(2 + a * DESK_U, 3 + b * DESK_V, s)));
		return out;
	}

	/** Puts desks on an empty storey of a tower that is older than they are; not where somebody built something. */
	public void furnish(net.minecraft.server.level.ServerLevel level, Office o, int s) {
		java.util.HashMap<BlockPos, BlockState> missing = new java.util.HashMap<>();
		for (int u = 1; u < o.w - 1; u++) for (int v = 1; v < o.d - 1; v++) for (int h = 1; h <= 2; h++) {
			if (Math.abs(u - o.w / 2) <= 1 && Math.abs(v - o.d / 2) <= 1) continue;
			BlockState want = office(u, v, o.w, o.d, s, o.id, h);
			BlockPos at = o.at(u, v, s).above(h - 1);
			BlockState is = level.getBlockState(at);
			if (is.isAir()) {
				if (want != null) missing.put(at, want);
			} else if (want == null || !is.is(want.getBlock())) return;
		}
		missing.forEach((at, state) -> level.setBlock(at, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
	}

	private int plaza(long id) {
		return 3 + pick(4, id, 1, 60);
	}

	private int towerStoreys(long id) {
		return 9 + (int) (Math.pow(hash(id, 2, 60), 1.8) * 25);
	}

	private int flatStoreys(long id) {
		return 3 + pick(6, id, 1, 61);
	}

	private static long lot(int i, int j, int a, int b) {
		return ((long) i * 31 + a) * 100_003L + (j * 31L + b);
	}

	private void tower(BlockState[] o, int u, int v, int w, int d, long id) {
		int in = plaza(id);
		if (Math.min(Math.min(u, w - 1 - u), Math.min(v, d - 1 - v)) < in) { // the plaza around it
			o[GROUND] = Blocks.POLISHED_ANDESITE.defaultBlockState();
			if ((u == 1 || u == w - 2) && (v == 1 || v == d - 2)) o[GROUND + 1] = BUSH;
			return;
		}
		u -= in;
		v -= in;
		w -= 2 * in;
		d -= 2 * in;
		int storeys = towerStoreys(id);
		BlockState wall = hash(id, 3, 60) < 0.5 ? WHITE : hash(id, 4, 60) < 0.5 ? GREY : QUARTZ, window = GLASS[pick(GLASS.length, id, 5, 60)];
		storeys(o, u, v, w, d, storeys, 5, wall, window, hash(id, 6, 60) < 0.5 ? 4 : 99, id, true);
		int edge = Math.min(Math.min(u, w - 1 - u), Math.min(v, d - 1 - v)), top = GROUND + storeys * 5;
		if (edge == 0 && hash(id, 7, 60) < 0.6) o[top] = o[top + 1] = neon(id); // a crown of light
		if (edge >= 6 && !(u == w / 2 && v == d / 2)) fill(o, top + 1, top + 5, edge == 6 ? wall : null);
		if (u == w / 2 + 3 && v == d / 2 && hash(id, 8, 60) < 0.5) fill(o, top + 1, top + 18, POST);
	}

	private void flats(BlockState[] o, int u, int v, int w, int d, long id) {
		int storeys = flatStoreys(id);
		if (u < 2 || v < 2 || u >= w - 2 || v >= d - 2) {
			o[GROUND] = WALK;
			// balconies on every other storey
			boolean face = (u == 1 || u == w - 2) != (v == 1 || v == d - 2) && u > 0 && v > 0 && u < w - 1 && v < d - 1;
			int along = u == 1 || u == w - 2 ? v : u;
			if (face && along % 8 > 2) for (int s = 1; s < storeys; s++) {
				o[GROUND + s * 4] = QUARTZ;
				o[GROUND + s * 4 + 1] = POST;
			}
			return;
		}
		BlockState wall = PASTEL[pick(PASTEL.length, id, 2, 61)];
		storeys(o, u - 2, v - 2, w - 4, d - 4, storeys, 4, wall, GLASS[pick(2, id, 3, 61)], 3, id, true);
		if (u % 9 == 4 && v % 9 == 4) o[GROUND + storeys * 4 + 1] = GREY; // on the roof
	}

	/** On the beach front: rounded steps, eyebrows over the windows and lines of neon. */
	private void hotel(BlockState[] o, int u, int v, int w, int d, long id) {
		if (v >= 52) { // the pool behind it
			int pu = u - w / 2, pv = v - 66;
			double r = Math.hypot(pu / 13.0, pv / 9.0);
			o[GROUND] = r < 1 ? WATER : r < 1.25 ? QUARTZ : Blocks.SMOOTH_SANDSTONE.defaultBlockState();
			if (r < 1) {
				o[GROUND - 1] = WATER;
				o[GROUND - 2] = pu % 5 == 0 && pv % 5 == 0 ? LAMP : concrete(DyeColor.CYAN);
			}
			if (v < d - 5) for (int side : new int[] {5, w - 6}) for (int at : new int[] {57, 72}) palm(o, u - side, v - at, GROUND, 8);
			return;
		}
		int storeys = 5 + pick(6, id, 1, 62);
		BlockState wall = PASTEL[pick(5, id, 2, 62)], light = neon(id);
		int corner = 5, cu = Math.min(u, w - 1 - u), cv = Math.min(v, 51 - v);
		if (cu < 2 || cv < 2) {
			o[GROUND] = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
			if ((cu == 1 && cv >= corner + 1 || cv == 1 && cu >= corner + 1) && cu > 0 && cv > 0) for (int s = 1; s <= storeys; s++) o[GROUND + s * 4] = s % 2 == 0 ? light : wall;
			return;
		}
		if (cu - 2 + cv - 2 < corner - 2) { // rounded corners
			o[GROUND] = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
			return;
		}
		int bu = u - 2, bv = v - 2, bw = w - 4, bd = 48;
		storeys(o, bu, bv, bw, bd, storeys, 4, wall, GLASS[0], 5, id, false);
		if (cu - 2 + cv - 2 == corner - 2) fill(o, GROUND + 1, GROUND + storeys * 4 + 1, wall);
		if (v == 2 && Math.abs(bu - bw / 2) <= 2) { // the fin with the name's glow over the door
			fill(o, GROUND + 5, GROUND + storeys * 4 + 9, wall);
			if (bu == bw / 2) fill(o, GROUND + 6, GROUND + storeys * 4 + 8, light);
		}
	}

	private static BlockState neonOf(int n) {
		return JollyRegistry.NEON[n].defaultBlockState();
	}

	private BlockState neon(long id) {
		return neonOf(pick(JollyRegistry.NEON.length, id, 9, 60));
	}

	private void villa(BlockState[] o, int u, int v, int w, int d, long id) {
		if (hash(id, 1, 63) < 0.5) v = d - 1 - v;
		if (hash(id, 2, 63) < 0.5) u = w - 1 - u;
		BlockState wall = PASTEL[pick(PASTEL.length, id, 3, 63)], roof = ROOF[pick(ROOF.length, id, 4, 63)];
		if (u >= 2 && u <= 6 && v < 12) o[GROUND] = Blocks.STONE_BRICKS.defaultBlockState(); // the drive
		if ((u == 0 || u == w - 1 || v == d - 1) && v > 9) o[GROUND + 1] = BUSH;
		if (v >= 28 && v <= 34 && u >= 7 && u <= 18) { // the pool
			boolean rim = v == 28 || v == 34 || u == 7 || u == 18;
			o[GROUND] = rim ? QUARTZ : WATER;
			if (!rim) {
				o[GROUND - 1] = WATER;
				o[GROUND - 2] = (u + v) % 4 == 0 ? LAMP : concrete(DyeColor.CYAN);
			}
			return;
		}
		palm(o, u - 20, v - 5, GROUND, 7 + pick(3, id, 5, 63));
		int hu = u - 2, hv = v - 11, hw = w - 4, hd = 14, tall = hash(id, 6, 63) < 0.4 ? 2 : 1;
		if (hu < -1 || hv < -1 || hu > hw || hv > hd) return;
		int up = GROUND + tall * 4, edge = Math.min(Math.min(hu, hw - 1 - hu), Math.min(hv, hd - 1 - hv));
		if (edge >= 0) {
			o[GROUND] = Blocks.OAK_PLANKS.defaultBlockState();
			for (int s = 0; s < tall; s++) for (int h = 1; h <= 4; h++) {
				int along = hu == 0 || hu == hw - 1 ? hv : hu;
				boolean door = s == 0 && hv == 0 && hu == hw / 2 && h <= 2, garage = s == 0 && hv == 0 && hu >= 1 && hu <= 4 && h <= 3;
				o[GROUND + s * 4 + h] = edge == 0 ? door || garage ? null : h < 4 && h > 1 && along % 4 != 0 && !(hv == 0 && hu < 6) ? GLASS[0] : wall : h == 4 ? hu % 6 == 3 && hv % 6 == 3 ? LAMP : QUARTZ : null;
			}
		}
		o[up + 1 + Math.min(4, edge + 1)] = roof;
		for (int y = up + 1; y < up + 1 + Math.min(4, edge + 1); y++) if (edge >= 0 && (hu == 0 || hu == hw - 1 || hv == 0 || hv == hd - 1)) o[y] = wall;
	}

	private void warehouse(BlockState[] o, int u, int v, int w, int d, long id) {
		o[GROUND] = GREY;
		if (hash(id, 1, 64) < 0.45) { // a yard of containers
			int a = u / 9, b = v / 5;
			if (u % 9 >= 7 || v % 5 >= 3 || u < 2 || v < 3) return;
			int stack = pick(4, id, a * 100L + b, 65);
			for (int s = 0; s < stack; s++) fill(o, GROUND + 1 + s * 3, GROUND + 3 + s * 3, CONTAINER[pick(CONTAINER.length, id, a * 1000L + b * 10L + s, 66)]);
			return;
		}
		int edge = Math.min(Math.min(u - 3, w - 4 - u), Math.min(v - 3, d - 4 - v));
		if (edge < 0) return;
		boolean gate = edge == 0 && v == 3 && Math.floorMod(u, 18) < 6;
		if (edge == 0) for (int h = 1; h <= 9; h++) o[GROUND + h] = gate && h <= 5 ? null : h == 7 && u % 3 != 0 ? GLASS[3] : terracotta(DyeColor.LIGHT_GRAY);
		o[GROUND + 10] = u % 10 == 5 && v % 8 == 4 ? LAMP : Blocks.CUT_COPPER.waxed().oxidized().defaultBlockState();
		if (edge > 2 && hash(id, u / 4 * 100L + v / 4, 67) < 0.2 && u % 4 < 3 && v % 4 < 3) fill(o, GROUND + 1, GROUND + 2, Blocks.BARREL.defaultBlockState());
	}

	/** The police station, the hospital and the gun shop: a low house with a sign in light on its roof and a car park. */
	private void service(BlockState[] o, Zone zone, int i, int j, int u, int v) {
		o[GROUND] = GREY;
		BlockState wall = zone == Zone.HOSPITAL ? WHITE : zone == Zone.POLICE ? QUARTZ : Blocks.DEEPSLATE_TILES.defaultBlockState(), light = neonOf(zone == Zone.HOSPITAL ? 0 : zone == Zone.POLICE ? 1 : 3);
		int w = zone == Zone.GUNS ? 26 : 56, d = zone == Zone.GUNS ? 20 : 36, storeys = zone == Zone.HOSPITAL ? 5 : zone == Zone.POLICE ? 3 : 1, bu = u - (INSIDE - w) / 2, bv = v - 24;
		if (bu < 0 || bv < 0 || bu >= w || bv >= d) {
			if (v < 18 && v > 3 && u % 5 == 0) o[GROUND] = WHITE; // parking bays
			return;
		}
		storeys(o, bu, bv, w, d, storeys, 5, wall, GLASS[zone == Zone.GUNS ? 3 : 0], 4, i * 7919L + j, false);
		int top = GROUND + storeys * 5;
		if (bv == 0) o[top + 1] = light;
		// a cross, a badge or an arrow over the door
		int su = Math.abs(bu - w / 2);
		if (bv == 0 && su <= 3) for (int h = 2; h <= 8; h++) {
			int sv = Math.abs(h - 5);
			boolean on = zone == Zone.HOSPITAL ? su == 0 || sv == 0 : zone == Zone.POLICE ? su + sv <= 3 : sv == 0 || su == h - 5 + 1;
			o[top + h] = on ? light : su <= 3 ? wall : null;
		}
		if (zone == Zone.GUNS && bv == d - 4 && bu >= 8 && bu <= 18) o[GROUND + 1] = JollyRegistry.GUN_COUNTER.defaultBlockState();
	}

	private static void gas(BlockState[] o, int u, int v) {
		o[GROUND] = GREY;
		if (u >= 20 && u < 60 && v >= 12 && v < 32) { // the roof over the pumps
			o[GROUND + 6] = u % 8 == 4 && v % 8 == 4 ? LAMP : WHITE;
			if (u == 20 || u == 59 || v == 12 || v == 31) o[GROUND + 6] = o[GROUND + 7] = neonOf(3);
			if ((u == 24 || u == 55) && (v == 15 || v == 28)) fill(o, GROUND + 1, GROUND + 5, WHITE);
			if (v == 21 && (u == 30 || u == 40 || u == 50)) o[GROUND + 1] = JollyRegistry.GAS_PUMP.defaultBlockState();
		}
		if (u >= 26 && u < 54 && v >= 46 && v < 62) {
			int edge = Math.min(Math.min(u - 26, 53 - u), Math.min(v - 46, 61 - v));
			for (int h = 1; h <= 5; h++) o[GROUND + h] = h == 5 ? edge > 0 && u % 6 == 2 && v % 6 == 2 ? LAMP : WHITE : edge > 0 || v == 46 && Math.abs(u - 40) < 2 && h < 4 ? null : v == 46 ? GLASS[0] : WHITE;
			if (edge == 0) o[GROUND + 6] = neonOf(3);
			else shop(o, u - 26, v - 46);
		}
	}

	/** Inside a gas station's store: two rows of shelves, fridges along the back and the counter with the till. */
	private static void shop(BlockState[] o, int u, int v) {
		o[GROUND] = (u + v) % 2 == 0 ? WHITE : WALK;
		if ((v == 6 || v == 10) && u >= 4 && u <= 16) {
			fill(o, GROUND + 1, GROUND + 2, WHITE);
			o[GROUND + 3] = Blocks.CARPET.pick(v == 6 ? DyeColor.PINK : DyeColor.CYAN).defaultBlockState();
		}
		if (v == 14 && u >= 3 && u <= 18) { // cold drinks behind glass
			fill(o, GROUND + 1, GROUND + 3, u % 4 == 2 ? GREY : GLASS[0]);
			o[GROUND + 4] = GREY;
		}
		if (u == 21 && v >= 3 && v <= 10 || v == 10 && u > 21) o[GROUND + 1] = QUARTZ;
		if (u == 21 && v == 6) o[GROUND + 1] = Blocks.CUT_COPPER.waxed().oxidized().defaultBlockState(); // the till
		if (u == 26 && v >= 2 && v <= 11) fill(o, GROUND + 1, GROUND + 3, v % 3 == 0 ? LAMP : GREY);
	}

	// ---------- what the game asks for ----------

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long levelSeed) {
		if (seed != levelSeed) {
			seed = levelSeed;
			zones.clear();
		}
		return ChunkGeneratorStructureState.createForFlat(random, levelSeed, getOrigin(random), biomeSource, java.util.stream.Stream.empty());
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random, StructureManager structures, BiomeManager biomes, @Nullable WorldGenRegion region, Set<Holder<Biome>> possible) {
		return CompletableFuture.supplyAsync(() -> {
			Heightmap floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG), surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
			BlockState[] o = new BlockState[HEIGHT];
			BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
			int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
			for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
				column(x0 + x, z0 + z, o);
				for (int y = 0; y < HEIGHT; y++) {
					if (o[y] == null) continue;
					at.set(x0 + x, y, z0 + z);
					chunk.setBlockState(at, o[y]);
					floor.update(x, y, z, o[y]);
					surface.update(x, y, z, o[y]);
					if (o[y].is(Blocks.IRON_BARS) || o[y].getBlock() == JollyRegistry.GAS_PUMP) chunk.markPosForPostProcessing(at);
				}
			}
			return chunk;
		}, net.minecraft.util.Util.backgroundExecutor().forName("calora"));
	}

	@Override
	public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
		BlockState[] o = new BlockState[HEIGHT];
		column(x, z, o);
		for (int y = HEIGHT - 1; y >= 0; y--) if (o[y] != null && type.isOpaque().test(o[y])) return y + 1;
		return 0;
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
		BlockState[] o = new BlockState[HEIGHT];
		column(x, z, o);
		for (int y = 0; y < HEIGHT; y++) if (o[y] == null) o[y] = AIR;
		return new NoiseColumn(0, o);
	}

	@Override
	public void addDebugScreenInfo(List<String> out, RandomState random, BlockPos feet, SamplerContext context) {
		out.add("Calora: " + zone(Math.floorDiv(feet.getX(), CELL), Math.floorDiv(feet.getZ(), CELL)));
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {}

	@Override
	public int getMinY() {
		return 0;
	}

	@Override
	public int getGenDepth() {
		return HEIGHT;
	}

	@Override
	public int getSeaLevel() {
		return SEA + 1;
	}

	/** The generator of a level, if it is Calora. */
	public static @Nullable Calora of(net.minecraft.world.level.Level level) {
		return level instanceof net.minecraft.server.level.ServerLevel s && s.getChunkSource().getGenerator() instanceof Calora c ? c : null;
	}
}
