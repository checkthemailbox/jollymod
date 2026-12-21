package dev.jolly.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Where the overworld's roads run, worked out from the seed alone, so every chunk agrees without knowing its neighbours:
 * a net of winding roads about {@link #SPACING} blocks apart, north-south (alongZ) and east-west, that cross each other level.
 * "s" is how far along a road something is (its z or its x), and a road's number is k. A road follows the land smoothed out,
 * with extra crests in it, through tunnels and over bridges where the land is too steep.
 */
public final class Roads {
	public static final int SPACING = 512;
	/** Half the width of the asphalt, and the middle of a lane, in blocks from the middle of the road. */
	public static final double HALF = 4.5, LANE = 2.3;
	/** The land's height is looked at every so many blocks, and a road climbs at most so much between two of those. */
	private static final int NODE = 16, REACH = 26;
	/** Water wider than so many of those is a sea. */
	private static final int SEA = 9;
	private static final double CLIMB = 2.5;

	private static volatile @Nullable Roads current;

	private final ServerLevel level;
	private final ChunkGenerator generator;
	private final RandomState random;
	private final long seed;
	private final int sea;
	private final ConcurrentHashMap<Long, Integer> land = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Long, Double> nodes = new ConcurrentHashMap<>();

	private Roads(ServerLevel level, NoiseBasedChunkGenerator generator) {
		this.level = level;
		this.generator = generator;
		random = level.getChunkSource().randomState();
		seed = level.getSeed();
		sea = generator.getSeaLevel();
	}

	/** The roads of this level, or null where there are none (other dimensions, flat worlds). */
	public static @Nullable Roads of(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator noise)) return null;
		Roads roads = current;
		if (roads == null || roads.level != level) current = roads = new Roads(level, noise);
		return roads;
	}

	public static void forget() {
		current = null;
	}

	private double hash(long a, long b, long c) {
		long h = seed ^ a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
		h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
		h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
		return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
	}

	/** Where road k lies at its crossings: it winds in between. */
	public double line(boolean alongZ, int k) {
		return k * SPACING + Math.floor(hash(alongZ ? 1 : 2, k, 0) * 120 - 60);
	}

	/** The number of the last road of the other direction at or before s. */
	public int before(boolean alongZ, double s) {
		int j = Mth.floor(s / SPACING);
		if (line(!alongZ, j) > s) return j - 1;
		return line(!alongZ, j + 1) <= s ? j + 1 : j;
	}

	/** The road of a direction nearest to a place. */
	public int nearest(boolean alongZ, double x, double z) {
		double across = alongZ ? x : z, s = alongZ ? z : x;
		int best = 0;
		double least = 1e9;
		for (int k = Mth.floor(across / SPACING) - 1; k <= Mth.floor(across / SPACING) + 1; k++) {
			double d = Math.abs(centre(alongZ, k, s) - across);
			if (d < least) {
				least = d;
				best = k;
			}
		}
		return best;
	}

	/** The middle of a road (x for one along z, z for one along x). */
	public double centre(boolean alongZ, int k, double s) {
		int j = before(alongZ, s);
		double from = line(!alongZ, j), t = (s - from) / (line(!alongZ, j + 1) - from), wave = Mth.square(Math.sin(Math.PI * t));
		int a = alongZ ? 3 : 4;
		return line(alongZ, k) + wave * ((hash(a, k, j) * 2 - 1) * 45 + (hash(a + 2, k, j) * 2 - 1) * 30 * Math.sin(2 * Math.PI * t));
	}

	/** Blocks from the middle of a road, measured straight across it: positive on the side of larger x (or z). */
	public double across(boolean alongZ, int k, double x, double z) {
		double s = alongZ ? z : x, lean = centre(alongZ, k, s + 1) - centre(alongZ, k, s - 1);
		return ((alongZ ? x : z) - centre(alongZ, k, s)) / Math.sqrt(1 + lean * lean / 4);
	}

	private static long key(boolean alongZ, int k, int n) {
		return (long) k << 33 | (alongZ ? 1L << 32 : 0) | n & 0xFFFFFFFFL;
	}

	private int land(boolean alongZ, int k, int n) {
		if (land.size() > 100_000) land.clear();
		return land.computeIfAbsent(key(alongZ, k, n), key -> {
			int s = n * NODE, c = Mth.floor(centre(alongZ, k, s));
			int y = generator.getBaseHeight(alongZ ? c : s, alongZ ? s : c, Heightmap.Types.WORLD_SURFACE_WG, level, random);
			return y;
		});
	}

	/** Whether the road is built there: it bridges rivers and lakes, but ends at the shore of a sea. */
	public boolean exists(boolean alongZ, int k, double s) {
		int n = Mth.floor(s / NODE);
		if (!wet(alongZ, k, n) || !wet(alongZ, k, n + 1)) return true;
		int from = n, to = n + 1;
		while (from > n - SEA && wet(alongZ, k, from - 1)) from--;
		while (to < n + SEA && wet(alongZ, k, to + 1)) to++;
		return to - from < SEA;
	}

	/** Whether it goes through the mountain there: a cutting would be too deep. */
	public boolean tunnel(boolean alongZ, int k, double s) {
		int n = Mth.floor(s / NODE);
		return Mth.lerp(s / NODE - n, land(alongZ, k, n), land(alongZ, k, n + 1)) > height(alongZ, k, s) + 14;
	}

	private boolean wet(boolean alongZ, int k, int n) {
		return land(alongZ, k, n) <= sea;
	}

	/** The road's height at a node before smoothing: between the lowest and the highest line that never climbs too fast. */
	private double envelope(boolean alongZ, int k, int n) {
		double low = 1e9, high = -1e9;
		for (int m = -REACH; m <= REACH; m++) {
			double y = Mth.clamp(land(alongZ, k, n + m), sea + 1, sea + 65), slack = CLIMB * Math.abs(m);
			low = Math.min(low, y + slack);
			high = Math.max(high, y - slack);
		}
		return low * 0.7 + high * 0.3;
	}

	private double node(boolean alongZ, int k, int n) {
		if (nodes.size() > 100_000) nodes.clear();
		Double known = nodes.get(key(alongZ, k, n));
		if (known != null) return known;
		double y = (envelope(alongZ, k, n - 1) + 2 * envelope(alongZ, k, n) + envelope(alongZ, k, n + 1)) / 4;
		nodes.put(key(alongZ, k, n), y);
		return y;
	}

	private double base(boolean alongZ, int k, double s) {
		int n = Mth.floor(s / NODE);
		return Mth.catmullrom((float) (s / NODE - n), (float) node(alongZ, k, n - 1), (float) node(alongZ, k, n), (float) node(alongZ, k, n + 1), (float) node(alongZ, k, n + 2));
	}

	/** A crest in about half of all stretches of 80 blocks: at speed a car takes off over it. */
	private double crest(boolean alongZ, int k, double s) {
		int cell = Mth.floor(s / 80);
		double roll = hash(alongZ ? 7 : 8, k, cell);
		if (roll > 0.55) return 0;
		double u = (s - cell * 80 - 10 - 30 * hash(alongZ ? 9 : 10, k, cell)) / 30;
		return u <= 0 || u >= 1 ? 0 : (2 + 1.5 * roll / 0.55) * Mth.square(Math.sin(Math.PI * u));
	}

	private static double smooth(double from, double to, double x) {
		double t = Mth.clamp((x - from) / (to - from), 0, 1);
		return t * t * (3 - 2 * t);
	}

	/** How high the asphalt is, in blocks. */
	public double height(boolean alongZ, int k, double s) {
		int j = before(alongZ, s);
		double from = line(!alongZ, j), to = line(!alongZ, j + 1);
		if (to - s < s - from) j++;
		double cross = j == before(alongZ, s) ? from : to, away = Math.abs(s - cross);
		// both roads meet at one height: each bends to it on the way there
		double mine = base(alongZ, k, cross), level = (mine + base(!alongZ, j, line(alongZ, k))) / 2;
		double y = base(alongZ, k, s) + (level - mine) * (1 - smooth(10, 190, away)) + crest(alongZ, k, s);
		return Mth.lerp(smooth(9, 45, away), level, y);
	}
}
