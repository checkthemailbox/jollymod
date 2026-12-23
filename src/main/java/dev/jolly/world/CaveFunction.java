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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The caves of worlds made with this mod: three storeys of halls with floors to walk on, joined by wide tunnels. Slopes lead
 * from a storey to the one below, some halls of the upper two are one deep pit with a path winding down its wall, and
 * most upper halls have a way out: a tunnel that climbs to a mouth in open ground, away from the roads.
 * Below 0 is open, above is rock, in tenths of a block's distance to the wall.
 *
 * @param offset how high the land is, as {@link LandFunction} gives it
 * @param rough  makes walls and floors uneven
 * @param mouths only the ways out: for the ground just below the grass, which the other caves must not break through
 */
public record CaveFunction(DensityFunction offset, DensityFunction rough, boolean mouths) implements DensityFunction {
	public static final MapCodec<CaveFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		DensityFunction.CODEC.fieldOf("offset").forGetter(CaveFunction::offset),
		DensityFunction.CODEC.fieldOf("rough").forGetter(CaveFunction::rough),
		com.mojang.serialization.Codec.BOOL.fieldOf("mouths").forGetter(CaveFunction::mouths)).apply(i, CaveFunction::new));
	/** Halls stand in a grid of this many blocks, each somewhere in the middle half of its cell. No tunnel reaches further than the next cell. */
	private static final int CELL = 112;
	/** The floors of the storeys. The game puts water at about 20 and -20 (lava too down there), so the upper two have shallow lakes; below -54 everything is lava. */
	private static final int[] FLOOR = {21, -19, -46};
	private static final int[] TALLEST = {30, 28, 17};

	@Override
	public DensitySampler compileSampler(CompileContext context) {
		return new Sampler(offset.compileSampler(context), rough.compileSampler(context), mouths, new ConcurrentHashMap<>());
	}

	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		return new CaveFunction(rule.rewrite(offset), rule.rewrite(rough), mouths);
	}

	@Override
	public Interval range() {
		return Interval.of(-1, 1);
	}

	@Override
	public int domainAxes() {
		return AXIS_X | AXIS_Y | AXIS_Z;
	}

	@Override
	public MapCodec<CaveFunction> codec() {
		return CODEC;
	}

	/** pit: how far down its floor is below the storey it belongs to (0 for a hall with a floor). */
	public record Hall(int storey, float x, float floor, float z, float wide, float tall, float pit) {
		/** Distance to the wall, below 0 inside. */
		private float distance(float x, float y, float z, float bumps) {
			float dx = x - this.x, dz = z - this.z, out = Mth.sqrt(dx * dx + dz * dz);
			if (out > wide + 12) return 12;
			if (pit > 0 && y < floor) {
				// a path as wide as a cart goes round the wall once, from the bottom up to a ledge at this storey
				float round = (float) ((Math.atan2(dz, dx) + Math.PI) / (2 * Math.PI)), top = floor - pit * (1 - round);
				float path = Math.max(wide - 7 - out, Math.max(y - top, top - 5 - y)), ledge = Math.max(wide - 6 - out, floor - 5 - y);
				return Math.max(Math.max(out - wide, floor - pit - y), -Math.min(path, ledge));
			}
			double way = Math.atan2(dz, dx), shape = this.x + this.z; // not round, but with bays
			float up = (y - floor) / tall, side = out / (wide * (0.85F + 0.15F * (float) (Math.sin(3 * way + shape) * 0.6 + Math.sin(5 * way + shape * 1.7) * 0.4)));
			return Math.max(floor + (pit > 0 ? 0 : bumps * 1.5F * Mth.clamp((out - 6) / 10, 0, 1)) - y, (Mth.sqrt(side * side + up * up) - 1) * Math.min(wide, tall));
		}
	}

	/** From one floor to another, swaying to the sides. */
	public record Tunnel(float x0, float y0, float z0, float x1, float y1, float z1, float wide, float tall, float sway, boolean mouth) {
		private float distance(float x, float y, float z) {
			float dx = x1 - x0, dz = z1 - z0, length = Mth.sqrt(dx * dx + dz * dz), t = ((x - x0) * dx + (z - z0) * dz) / (length * length), at = Mth.clamp(t, 0, 1);
			float side = ((x - x0) * dz - (z - z0) * dx) / length - sway * Mth.sin((float) (at * Math.PI * 2)), past = (t - at) * length, out = Mth.sqrt(side * side + past * past);
			if (out > wide + 12) return 12;
			float floor = Mth.lerp(mouth ? at : at * at * (3 - 2 * at), y0, y1), up = (y - floor) / tall, w = out / wide;
			return Math.max(floor - y, (Mth.sqrt(w * w + up * up) - 1) * wide);
		}
	}

	public record Cell(List<Hall> halls, List<Tunnel> tunnels) {}

	private static double hash(long a, long b, long c) {
		return Roads.hash(LandFunction.seed, a, b, c);
	}

	/** Where the halls of a cell stand, one above the other. */
	private static float middle(int axis, int i, int j) {
		return (float) (((axis == 0 ? i : j) + 0.25 + 0.5 * hash(41 + axis, i, j)) * CELL);
	}

	private static float floor(int storey, int i, int j) {
		return FLOOR[storey] + (float) (hash(43 + storey, i, j) * 6 - 3);
	}

	/** land: how high the ground is at x, z. */
	public static Cell plan(int i, int j, java.util.function.IntBinaryOperator land) {
		List<Hall> halls = new ArrayList<>();
		List<Tunnel> tunnels = new ArrayList<>();
		float x = middle(0, i, j), z = middle(1, i, j);
		boolean sea = land.applyAsInt(Math.round(x), Math.round(z)) < 60, pit = !sea && hash(50, i, j) < 0.16;
		for (int s = sea ? 1 : 0; s < FLOOR.length; s++) {
			float floor = floor(s, i, j);
			double size = hash(51 + s, i, j);
			if (s == 0 && pit) halls.add(new Hall(s, x, floor, z, 26, 24, floor - floor(1, i, j)));
			// one in four is only where tunnels meet
			else halls.add(size < 0.25 ? new Hall(s, x, floor, z, 10, 9, 0)
				: new Hall(s, x, floor, z, (float) (16 + 28 * (size - 0.25) / 0.75), TALLEST[s] * (float) (0.45 + 0.55 * hash(54 + s, i, j)), 0));
			for (int way = 0; way < 2; way++) {
				if (hash(57 + 2 * s + way, i, j) > 0.85) continue;
				tunnels.add(tunnel(s, i, j, s, i + 1 - way, j + way));
			}
			if (s + 1 < FLOOR.length && hash(63 + s, i, j) < 0.6) tunnels.add(tunnel(s, i, j, s + 1, i + 1, s == 0 ? j + 1 : j - 1));
		}
		// the way out: the first of a few directions where it ends in open land by no road
		double turn = hash(65, i, j) * 2 * Math.PI;
		if (!sea && hash(66, i, j) < 0.85) for (int k = 0; k < 8; k++) {
			double angle = turn + k * Math.PI / 4;
			float floor = floor(0, i, j), dx = (float) Math.cos(angle), dz = (float) Math.sin(angle);
			int up = land.applyAsInt(Math.round(x + dx * 108), Math.round(z + dz * 108));
			if (up > 92) continue; // on top of a rock
			boolean open = true;
			for (int far = 48; far <= 120 && open; far += 12) {
				int px = Math.round(x + dx * far), pz = Math.round(z + dz * far);
				open = land.applyAsInt(px, pz) >= 64 && (far < 60 || LandFunction.roads().away(px, pz) > 40);
			}
			if (!open) continue;
			tunnels.add(new Tunnel(x, floor, z, x + dx * 108, up, z + dz * 108, 5.5F, 8, 5, true));
			break;
		}
		return new Cell(halls, tunnels);
	}

	private static Tunnel tunnel(int s, int i, int j, int s1, int i1, int j1) {
		double a = hash(70 + s * 3 + s1, i + i1 * 31L, j + j1 * 31L), b = hash(80 + s * 3 + s1, i + i1 * 31L, j + j1 * 31L);
		return new Tunnel(middle(0, i, j), floor(s, i, j), middle(1, i, j), middle(0, i1, j1), floor(s1, i1, j1), middle(1, i1, j1),
			(float) (4 + 3.5 * a * a), (float) (6 + 5 * a), (float) (b * 28 - 14), false);
	}

	private record Sampler(DensitySampler offset, DensitySampler rough, boolean mouths, ConcurrentHashMap<Long, Cell> cells) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
			for (int z = 0; z < volume.sizeZ(); z++) for (int x = 0; x < volume.sizeX(); x++) {
				Cell near = near(context, volume.blockX(x), volume.blockZ(z));
				for (int y = 0; y < volume.sizeY(); y++) out.set(volume.indexUnchecked(x, y, z), sample(context, near, volume.blockX(x), volume.blockY(y), volume.blockZ(z)));
			}
		}

		@Override
		public float sampleValue(SamplerContext context, int x, int y, int z) {
			return sample(context, near(context, x, z), x, y, z);
		}

		private float sample(SamplerContext context, Cell near, int x, int y, int z) {
			if (near.halls.isEmpty() && near.tunnels.isEmpty()) return 1;
			float bumps = rough.sampleValue(context, x, y, z), wall = 12;
			for (Hall hall : near.halls) wall = Math.min(wall, hall.distance(x, y, z, bumps));
			for (Tunnel tunnel : near.tunnels) wall = Math.min(wall, tunnel.distance(x, y, z));
			return Mth.clamp((wall + bumps * 1.6F) / 10, -1, 1);
		}

		/** What is close enough to matter in the column at x, z. */
		private Cell near(SamplerContext context, int x, int z) {
			int i = Math.floorDiv(x, CELL), j = Math.floorDiv(z, CELL);
			List<Hall> halls = new ArrayList<>();
			List<Tunnel> tunnels = new ArrayList<>();
			for (int a = i - 1; a <= i + 1; a++) for (int b = j - 1; b <= j + 1; b++) {
				long key = (long) a << 32 | b & 0xFFFFFFFFL;
				Cell cell = cells.get(key);
				if (cell == null) {
					if (cells.size() > 20_000) cells.clear();
					cells.put(key, cell = plan(a, b, (px, pz) -> Mth.floor(128 + 128 * offset.sampleValue(context, px, 0, pz))));
				}
				if (!mouths) for (Hall hall : cell.halls) if (Mth.square(hall.x - x) + Mth.square(hall.z - z) < Mth.square(hall.wide + 13)) halls.add(hall);
				for (Tunnel tunnel : cell.tunnels) {
					if (mouths && !tunnel.mouth) continue;
					float dx = tunnel.x1 - tunnel.x0, dz = tunnel.z1 - tunnel.z0, length = Mth.sqrt(dx * dx + dz * dz), reach = tunnel.wide + 13 + Math.abs(tunnel.sway);
					float along = ((x - tunnel.x0) * dx + (z - tunnel.z0) * dz) / length, side = ((x - tunnel.x0) * dz - (z - tunnel.z0) * dx) / length;
					if (Math.abs(side) < reach && along > -reach && along < length + reach) tunnels.add(tunnel);
				}
			}
			return new Cell(halls, tunnels);
		}
	}
}
