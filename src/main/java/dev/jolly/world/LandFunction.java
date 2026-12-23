package dev.jolly.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Interval;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

import java.util.concurrent.ConcurrentHashMap;

/**
 * How high the overworld is in worlds made with this mod (data/jollymod/worldgen/noise_settings/land.json; older worlds keep the land they have). It is wild land laid out like a
 * town: wide level ground in terraces, cut by grassy lanes into lots. Many lots are flat and open, some are ponds, and others
 * stand up like buildings: steps a few blocks high, and towers of rock with flat tops that crowd together like the
 * middle of a town, highest where the game's biomes have their mountains. Along the roads (see {@link Roads}) the ground stays level, so there is room for shops.
 * Oceans, rivers and biomes stay where the game has them.
 */
public record LandFunction(DensityFunction continents, DensityFunction erosion, DensityFunction ridges) implements DensityFunction {
	public static final MapCodec<LandFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		DensityFunction.CODEC.fieldOf("continents").forGetter(LandFunction::continents),
		DensityFunction.CODEC.fieldOf("erosion").forGetter(LandFunction::erosion),
		DensityFunction.CODEC.fieldOf("ridges").forGetter(LandFunction::ridges)).apply(i, LandFunction::new));
	/** About how far apart the lanes are, and half their width. */
	private static final int LOT = 78, LANE = 7;
	/** How high the ground is (right) by how far inland it is (left): deep sea, shelf, beach, land. */
	private static final float[][] COAST = {{-1.1F, 70}, {-1.02F, 38}, {-0.51F, 34}, {-0.44F, 46}, {-0.2F, 53}, {-0.14F, 63.4F}, {-0.09F, 66}};
	/** How high the highest lots are (right) by the game's erosion (left). */
	private static final float[][] TALL = {{-0.6F, 104}, {-0.35F, 80}, {-0.15F, 44}, {0.1F, 24}, {0.4F, 14}};

	/** The world's seed: a function is not told it, and the roads depend on it. Set before any land is made (JollyMod). */
	public static volatile long seed;

	@Override
	public DensitySampler compileSampler(CompileContext context) {
		return new Sampler(continents.compileSampler(context), erosion.compileSampler(context), ridges.compileSampler(context), new ConcurrentHashMap<>());
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		return new LandFunction(rule.rewrite(continents), rule.rewrite(erosion), rule.rewrite(ridges));
	}

	@Override
	public Interval range() {
		return Interval.of(offset(20), offset(230));
	}

	@Override
	public int domainAxes() {
		return AXIS_X | AXIS_Z;
	}

	@Override
	public MapCodec<LandFunction> codec() {
		return CODEC;
	}

	private static float offset(float y) {
		return (y - 128) / 128;
	}

	private static float along(float[][] line, float x) {
		if (x <= line[0][0]) return line[0][1];
		for (int i = 1; i < line.length; i++) if (x < line[i][0]) return Mth.lerp((x - line[i - 1][0]) / (line[i][0] - line[i - 1][0]), line[i - 1][1], line[i][1]);
		return line[line.length - 1][1];
	}

	private static float smooth(double from, double to, double x) {
		float t = (float) Mth.clamp((x - from) / (to - from), 0, 1);
		return t * t * (3 - 2 * t);
	}

	/** The level ground, without lots: it rises inland and away from rivers, four blocks at a time, over gentle ramps. */
	private static float ground(float inland, float ridge) {
		float rise = Mth.clamp(inland * 22, 0, 16) + Mth.clamp((Math.abs(ridge) - 0.1F) * 14, 0, 8), steps = rise / 4;
		return along(COAST, inland) + (inland < -0.09F ? 0 : (Mth.floor(steps) + smooth(0.55, 1, Mth.frac(steps))) * 4);
	}

	/** A lot: the height of its ground, and how far it stands above that. */
	private record Lot(float ground, float tall) {}

	private record Sampler(DensitySampler continents, DensitySampler erosion, DensitySampler ridges, ConcurrentHashMap<Long, Lot> lots) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
			for (int z = 0; z < volume.sizeZ(); z++) for (int x = 0; x < volume.sizeX(); x++)
				out.setRange(volume.indexUnchecked(x, 0, z), volume.sizeY(), sampleValue(context, volume.blockX(x), 0, volume.blockZ(z)));
		}

		@Override
		public float sampleValue(SamplerContext context, int x, int y, int z) {
			return offset(height(context, x, z));
		}

		private float height(SamplerContext context, int x, int z) {
			float inland = continents.sampleValue(context, x, 0, z), ridge = ridges.sampleValue(context, x, 0, z), river = Math.abs(ridge);
			float ground = ground(inland, ridge);
			if (inland < -0.2F) return ground;
			float room = smooth(0.085, 0.12, river) * smooth(-0.1, -0.05, inland); // no lots by the water
			if (room > 0) ground += room * lot(context, x, z, ground);
			return Mth.lerp(smooth(0.035, 0.07, river), Math.min(ground, 57), ground);
		}

		/** How far the lot here stands above (or lies below) the ground around it. */
		private float lot(SamplerContext context, int x, int z, float ground) {
			double wx = x + 5 * Math.sin(z * 0.045) + 2 * Math.sin(z * 0.13), wz = z + 5 * Math.sin(x * 0.041) + 2 * Math.sin(x * 0.12); // no ruler was used
			int i = cell(1, wx), j = cell(2, wz);
			double x0 = line(1, i), x1 = line(1, i + 1), z0 = line(2, j), z1 = line(2, j + 1);
			double in = Math.min(Math.min(wx - x0, x1 - wx), Math.min(wz - z0, z1 - wz)) - LANE;
			if (in <= 0) return 0;
			Lot lot = lots.get((long) i << 32 | j & 0xFFFFFFFFL);
			if (lot == null) {
				if (lots.size() > 50_000) lots.clear();
				lots.put((long) i << 32 | j & 0xFFFFFFFFL, lot = plan(context, i, j, (int) (x0 + x1) / 2, (int) (z0 + z1) / 2));
			}
			if (lot.tall == 0) return 0;
			float road = smooth(28, 37, roads().away(x, z));
			if (road == 0) return 0;
			// low ones have sloping sides; tall ones stand on a base and get narrower at the top
			float up = lot.tall < 0 ? smooth(0, 7, in) * lot.tall : lot.tall <= 8 ? smooth(0, 9, in) * lot.tall
				: lot.tall < 20 ? smooth(0, 4, in) * lot.tall
				: smooth(0, 4, in) * 8 + smooth(8, 12, in) * (lot.tall < 40 ? lot.tall - 8 : lot.tall * 0.72F - 8) + (lot.tall < 40 ? 0 : smooth(16, 20, in) * lot.tall * 0.28F);
			return road * (up + (lot.ground - ground) * smooth(0, 4, in));
		}

		private Lot plan(SamplerContext context, int i, int j, int x, int z) {
			float ground = ground(continents.sampleValue(context, x, 0, z), ridges.sampleValue(context, x, 0, z)), tall = along(TALL, erosion.sampleValue(context, x, 0, z));
			double roll = Roads.hash(seed, 21, i, j);
			if (roll < 0.05) return new Lot(ground, -7);
			// every few lots there is a middle of town, where most of them stand up, and higher the nearer they are to it
			int a = Math.floorDiv(i, 9), b = Math.floorDiv(j, 9);
			double town = Math.max(0, 1 - Math.hypot(i - a * 9 - 2 - Roads.hash(seed, 24, a, b) * 5, j - b * 9 - 2 - Roads.hash(seed, 25, a, b) * 5) / 4.5), open = 0.55 - 0.45 * town;
			tall *= (float) (0.8 + 0.9 * town);
			return new Lot(ground, roll < open ? 0 : Math.max(1, Math.round(tall * Math.pow((roll - open) / (1 - open), 1.5 - town) / 4)) * 4);
		}

		private static double line(int axis, int i) {
			return i * LOT + Roads.hash(seed, axis + 21, i, 0) * 30 - 15;
		}

		private static int cell(int axis, double at) {
			int i = Mth.floor(at / LOT);
			return line(axis, i) > at ? i - 1 : line(axis, i + 1) <= at ? i + 1 : i;
		}
	}

	private static volatile Roads plan;

	/** The roads of this world as they run where no village is in the way. */
	static Roads roads() {
		Roads roads = plan;
		if (roads == null || roads.seed != seed) plan = roads = new Roads(seed);
		return roads;
	}
}
