package dev.jolly.world;

import com.mojang.serialization.MapCodec;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the piece of a road (see {@link Roads}) that runs through a chunk: asphalt with lines, grass shoulders and slopes cut
 * into or heaped against the land, lamps, bridges over water and dips, tunnels through mountains. The road itself goes on
 * whatever is in its way (Roads keeps it away from villages); only its banks leave buildings alone. It runs before trees and plants, so those grow around it.
 */
public record RoadFeature() implements Feature {
	public static final MapCodec<RoadFeature> CODEC = MapCodec.unit(new RoadFeature());
	private static final int SHOULDER = 7, SIDE = 22, HEADROOM = 7;

	@Override
	public MapCodec<RoadFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		Roads roads = JollyMod.config.roads ? Roads.of(level.getLevel()) : null;
		if (roads == null || roads instanceof Calora.CaloraRoads) return false;
		int x0 = origin.getX(), z0 = origin.getZ();
		int kz = roads.nearest(true, x0 + 8, z0 + 8), kx = roads.nearest(false, x0 + 8, z0 + 8);
		boolean northSouth = Math.abs(roads.across(true, kz, x0 + 8, z0 + 8)) < SIDE + 13, eastWest = Math.abs(roads.across(false, kx, x0 + 8, z0 + 8)) < SIDE + 13;
		if (!northSouth && !eastWest) return false;
		List<BoundingBox> buildings = buildings(level, x0, z0);
		for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
			double a = northSouth ? roads.across(true, kz, x + 0.5, z + 0.5) : 99, b = eastWest ? roads.across(false, kx, x + 0.5, z + 0.5) : 99;
			boolean alongZ = Math.abs(a) <= Math.abs(b);
			double d = alongZ ? a : b, away = Math.abs(d);
			if (away > SIDE) continue;
			int s = alongZ ? z : x;
			double lean = roads.centre(alongZ, alongZ ? kz : kx, s + 1.5) - roads.centre(alongZ, alongZ ? kz : kx, s - 0.5), wide = Math.sqrt(1 + lean * lean / 4);
			column(level, buildings, x, z, d, d * wide - 0.5, (Roads.HALF - 0.5) * wide, s, roads.height(alongZ, alongZ ? kz : kx, s + 0.5), alongZ, Math.max(Math.abs(a), Math.abs(b)) < 8,
				roads.tunnel(alongZ, alongZ ? kz : kx, s + 0.5) && Math.max(Math.abs(a), Math.abs(b)) > SIDE);
		}
		return true;
	}

	/** The boxes of everything built on or near the surface here. */
	private static List<BoundingBox> buildings(WorldGenLevel level, int x, int z) {
		List<BoundingBox> out = new ArrayList<>();
		if (!(level instanceof WorldGenRegion region)) return out;
		BoundingBox here = new BoundingBox(x - 2, -64, z - 2, x + 17, 400, z + 17);
		for (var start : level.getLevel().structureManager().forWorldGenRegion(region).startsForStructure(x >> 4, z >> 4, s -> true))
			for (var piece : start.getPieces()) if (piece.getBoundingBox().intersects(here)) out.add(piece.getBoundingBox());
		return out;
	}

	private static void column(WorldGenLevel level, List<BoundingBox> buildings, int x, int z, double d, double left, double edge, int s, double height, boolean alongZ, boolean crossing, boolean tunnel) {
		double away = Math.abs(d);
		int eighths = (int) Math.round(height * 8), y = Math.floorDiv(eighths - 1, 8), layers = eighths - y * 8;
		int roofs = 0;
		for (BoundingBox b : buildings) if (x >= b.minX() - 1 && x <= b.maxX() + 1 && z >= b.minZ() - 1 && z <= b.maxZ() + 1 && b.maxY() >= y - 3 && b.minY() <= y + HEADROOM + 2) {
			if (away >= SHOULDER) return;
			roofs = Math.max(roofs, b.maxY());
		}
		// the first free block above solid ground, and above ground or water
		int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z), top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
		boolean wet = top > ground, bridge = !tunnel && (wet || ground < y - 6);
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, ground - 1, z);
		BlockState land = level.getBlockState(at);
		boolean grass = land.is(BlockTags.DIRT) || land.is(Blocks.GRASS_BLOCK) || land.is(Blocks.PODZOL) || land.is(Blocks.MYCELIUM);
		if (land.isAir() || !land.getFluidState().isEmpty()) land = Blocks.STONE.defaultBlockState();

		if (away < Roads.HALF || away < SHOULDER && bridge) {
			boolean asphalt = away < Roads.HALF;
			BlockState under = bridge ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
			set(level, at.setY(y), asphalt ? asphalt(left, edge, s, layers, alongZ, crossing) : Blocks.SMOOTH_STONE.defaultBlockState());
			set(level, at.setY(y - 1), under);
			if (bridge) {
				set(level, at.setY(y - 2), under);
				if (Math.floorMod(s, 24) < 2 && away < 5.5 && away > 3) for (int h = y - 3; h >= ground - 1; h--) set(level, at.setY(h), Blocks.STONE_BRICKS.defaultBlockState());
				if (away >= SHOULDER - 1.2) for (int h = 1; h <= 1; h++) set(level, at.setY(y + h), Blocks.STONE_BRICKS.defaultBlockState()); // the railing
			} else for (int h = y - 2; h >= ground; h--) set(level, at.setY(h), Blocks.DIRT.defaultBlockState());
			clear(level, at, y + (asphalt || away < SHOULDER - 1.2 ? 1 : 2), tunnel ? y + HEADROOM - 1 : Math.max(Math.max(top, roofs), y + HEADROOM));
			if (tunnel) roof(level, at, y, away, s);
			return;
		}
		if (tunnel) {
			if (away < SHOULDER) {
				for (int h = y - 1; h < y + HEADROOM; h++) set(level, at.setY(h), Blocks.STONE_BRICKS.defaultBlockState());
				roof(level, at, y, away, s);
			}
			return;
		}
		if (bridge) return;
		// beside the road: level for a bit, then the land may rise or fall away only so fast
		double over = Math.max(0, away - SHOULDER);
		double wanted = Mth.clamp((double) ground, height - over * 0.5, height + over * 0.75 + over * over * 0.05);
		if (over > 0 && wanted == ground) return;
		eighths = (int) Math.round(wanted * 8);
		y = Math.floorDiv(eighths - 1, 8);
		layers = eighths - y * 8;
		for (int h = Math.min(ground, y - 1); h < y; h++) set(level, at.setY(h), h == y - 1 && !grass ? land : Blocks.DIRT.defaultBlockState());
		clear(level, at, y + 1, Math.max(top, y + 1));
		if (grass) set(level, at.setY(y), JollyRegistry.GRASS_SLOPE.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers));
		else if (layers >= 4) set(level, at.setY(y), land);
		else set(level, at.setY(y), Blocks.AIR.defaultBlockState());
		if (Math.floorMod(s, 40) == (d > 0 ? 0 : 20) && away >= 5.6 && away < 6.6 && !crossing) { // a lamp every 20 blocks, on alternating sides
			for (int h = 1; h <= 4; h++) set(level, at.setY(y + h), Blocks.DARK_OAK_FENCE.defaultBlockState());
			set(level, at.setY(y + 5), Blocks.LANTERN.defaultBlockState());
		}
	}

	/** left: from the middle of the road to the block's side of smaller x (or z), straight along x (or z); edge: to the white line. Each line is one block wide in every row. */
	private static BlockState asphalt(double left, double edge, int s, int layers, boolean alongZ, boolean crossing) {
		SlopeBlock.Line line = SlopeBlock.Line.NONE;
		if (!crossing) {
			if (left <= 0 && left > -1 && Math.floorMod(s, 6) < 3) line = alongZ ? SlopeBlock.Line.YELLOW_Z : SlopeBlock.Line.YELLOW_X;
			else if (left <= edge && left > edge - 1 || left <= -edge && left > -edge - 1) line = alongZ ? SlopeBlock.Line.WHITE_Z : SlopeBlock.Line.WHITE_X;
		}
		return JollyRegistry.ASPHALT.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers).setValue(SlopeBlock.LINE, line);
	}

	private static void roof(WorldGenLevel level, BlockPos.MutableBlockPos at, int y, double away, int s) {
		set(level, at.setY(y + HEADROOM), away < 1 && Math.floorMod(s, 10) == 0 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
	}

	/** Makes room, and walls off any water or lava beside or above it: it would run onto the road. */
	private static void clear(WorldGenLevel level, BlockPos.MutableBlockPos at, int from, int to) {
		BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
		for (int h = from; h <= to; h++) {
			if (!level.getBlockState(at.setY(h)).isAir()) set(level, at, Blocks.AIR.defaultBlockState());
			for (Direction d : Direction.values())
				if ((d.getAxis().isHorizontal() || d == Direction.UP && h == to) && !level.getFluidState(next.setWithOffset(at, d)).isEmpty()) set(level, next, Blocks.STONE.defaultBlockState());
		}
	}

	private static void set(WorldGenLevel level, BlockPos at, BlockState state) {
		if (!level.getBlockState(at).is(Blocks.BEDROCK)) level.setBlock(at, state, Block.UPDATE_CLIENTS);
	}
}
