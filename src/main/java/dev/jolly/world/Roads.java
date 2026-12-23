package dev.jolly.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidStructure;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.structures.JungleTempleStructure;
import net.minecraft.world.level.levelgen.structure.structures.WoodlandMansionStructure;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where the overworld's roads run, worked out from the seed alone, so every chunk agrees without knowing its neighbours:
 * a net of winding roads about {@link #SPACING} blocks apart, north-south (alongZ) and east-west, that cross each other level.
 * "s" is how far along a road something is (its z or its x), and a road's number is k. A road follows the land smoothed out,
 * with extra crests in it, through tunnels and over bridges where the land is too steep or under water, and swings out around
 * villages. It never ends.
 */
public class Roads {
	public static final int SPACING = 512;
	/** Half the width of the asphalt, and the middle of a lane, in blocks from the middle of the road. */
	public static final double HALF = 4.5, LANE = 2.3;
	/** The land's height is looked at every so many blocks, and a road climbs at most so much between two of those. */
	private static final int NODE = 16, REACH = 26;
	private static final double CLIMB = 2.5;

	private static volatile @Nullable Roads current;

	private final ServerLevel level;
	private final ChunkGenerator generator;
	private final RandomState random;
	final long seed;
	private final int sea;
	private final ConcurrentHashMap<Long, Integer> land = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Long, Double> bends = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<Long, Double> nodes = new ConcurrentHashMap<>();

	private Roads(ServerLevel level, NoiseBasedChunkGenerator generator) {
		this.level = level;
		this.generator = generator;
		random = level.getChunkSource().randomState();
		seed = level.getSeed();
		sea = generator.getSeaLevel();
	}

	/** For a land that has its own plan of straight roads (Calora). */
	protected Roads() {
		this(0);
	}

	/** Only where roads run, as far as the seed alone tells. */
	Roads(long seed) {
		level = null;
		generator = null;
		random = null;
		sea = 0;
		this.seed = seed;
	}

	/** The roads of this level, or null where there are none (other dimensions, flat worlds). */
	public static @Nullable Roads of(ServerLevel level) {
		Calora calora = Calora.of(level);
		if (calora != null) return calora.roads;
		if (level.dimension() != Level.OVERWORLD || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator noise)) return null;
		Roads roads = current;
		if (roads == null || roads.level != level) current = roads = new Roads(level, noise);
		return roads;
	}

	public static void forget() {
		current = null;
	}

	private double hash(long a, long b, long c) {
		return hash(seed, a, b, c);
	}

	static double hash(long seed, long a, long b, long c) {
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
		return line(alongZ, k) + wave * (bend(alongZ, k, j) + (hash(alongZ ? 5 : 6, k, j) * 2 - 1) * 30 * Math.sin(2 * Math.PI * t));
	}

	/** How far a road swings out between two crossings: a little, or as far as it takes to get past a village. */
	public double bend(boolean alongZ, int k, int j) {
		Double known = bends.get(key(alongZ, k, j));
		if (known != null) return known;
		if (bends.size() > 10_000) bends.clear();
		double usual = (hash(alongZ ? 3 : 4, k, j) * 2 - 1) * 45, best = usual, most = -1e9;
		if (level == null) return usual;
		double middle = line(alongZ, k), from = line(!alongZ, j), length = line(!alongZ, j + 1) - from;
		List<double[]> avoid = alongZ ? buildings(middle - 280, from - 100, middle + 280, from + length + 100) : buildings(from - 100, middle - 280, from + length + 100, middle + 280);
		for (double tried : new double[] {usual, 80, -80, 140, -140}) {
			double room = 0;
			for (double[] b : avoid) for (double s = 0; s <= length; s += 8) {
				double t = s / length, c = middle + Mth.square(Math.sin(Math.PI * t)) * (tried + (hash(alongZ ? 5 : 6, k, j) * 2 - 1) * 30 * Math.sin(2 * Math.PI * t));
				room = Math.min(room, Math.hypot((alongZ ? c : from + s) - b[0], (alongZ ? from + s : c) - b[1]) - b[2]);
			}
			if (room > most) {
				most = room;
				best = tried;
			}
		}
		bends.put(key(alongZ, k, j), best);
		return best;
	}

	/** The villages and other big buildings that will stand in an area, before any of it is generated: x, z and how far to stay away. */
	private List<double[]> buildings(double x0, double z0, double x1, double z1) {
		List<double[]> out = new ArrayList<>();
		if (!level.getServer().getWorldGenSettings().options().generateStructures()) return out;
		var state = level.getChunkSource().getGeneratorState();
		for (var set : state.possibleStructureSets()) {
			if (!(set.value().placement() instanceof RandomSpreadStructurePlacement spread)) continue;
			for (var entry : set.value().structures()) {
				Structure structure = entry.structure().value();
				int size = structure instanceof JigsawStructure && structure.step() == GenerationStep.Decoration.SURFACE_STRUCTURES ? 80
					: structure instanceof WoodlandMansionStructure ? 75 : structure instanceof DesertPyramidStructure || structure instanceof JungleTempleStructure ? 40 : 0;
				if (size == 0) continue;
				int step = spread.spacing();
				for (int gx = Math.floorDiv(Mth.floor(x0) >> 4, step); gx <= Math.floorDiv(Mth.floor(x1) >> 4, step); gx++)
					for (int gz = Math.floorDiv(Mth.floor(z0) >> 4, step); gz <= Math.floorDiv(Mth.floor(z1) >> 4, step); gz++) {
						ChunkPos at = spread.getPotentialStructureChunk(state.getLevelSeed(), gx * step, gz * step);
						if (at.getMinBlockX() < x0 || at.getMinBlockX() > x1 || at.getMinBlockZ() < z0 || at.getMinBlockZ() > z1 || !spread.isStructureChunk(state, at.x(), at.z())) continue;
						structure.findValidGenerationPoint(new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(), random.createClimateSampler(SamplerContext.builder().build()),
							random, level.getServer().getStructureTemplateManager(), seed, at, level, structure.biomes()::contains))
							.ifPresent(stub -> out.add(new double[] {stub.position().getX(), stub.position().getZ(), size}));
					}
			}
		}
		return out;
	}

	/** Blocks from the middle of a road, measured straight across it: positive on the side of larger x (or z). */
	public double across(boolean alongZ, int k, double x, double z) {
		double s = alongZ ? z : x, lean = centre(alongZ, k, s + 1) - centre(alongZ, k, s - 1);
		return ((alongZ ? x : z) - centre(alongZ, k, s)) / Math.sqrt(1 + lean * lean / 4);
	}

	/** Blocks to the middle of the nearest road. */
	public double away(double x, double z) {
		return Math.min(Math.abs(across(true, nearest(true, x, z), x, z)), Math.abs(across(false, nearest(false, x, z), x, z)));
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

	/** Whether it goes through the mountain there: a cutting would be too deep. */
	public boolean tunnel(boolean alongZ, int k, double s) {
		int n = Mth.floor(s / NODE);
		return Mth.lerp(s / NODE - n, land(alongZ, k, n), land(alongZ, k, n + 1)) > height(alongZ, k, s) + 14;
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
