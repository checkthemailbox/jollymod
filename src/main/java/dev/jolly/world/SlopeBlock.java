package dev.jolly.world;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Car;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ground in eighths of a block, stacked like snow: roads and the grass beside them go up and down hills on it. The client
 * draws them as one smooth slope (see SlopeModel), and that is what you walk on and point at; cars drive on the steps. Asphalt can carry a painted line.
 */
public class SlopeBlock extends SnowLayerBlock {
	public static final EnumProperty<Line> LINE = EnumProperty.create("line", Line.class);
	private static final VoxelShape[] SHAPES = Block.boxes(8, eighths -> Block.column(16, 0, eighths * 2));

	/** The shapes of smooth tops, by the heights of their corners in sixteenths. */
	private static final Map<Integer, VoxelShape> SMOOTH = new ConcurrentHashMap<>();
	/** Into how many steps a side of the smooth top is cut to walk on. */
	private static final int CUTS = 4;
	/** What a column beside a block ends in: nothing near its height, a slope, ordinary ground, or something built. */
	private static final int NONE = 0, GRASS = 1, ASPHALT = 2, GROUND = 3, WALL = 4;

	public enum Line implements StringRepresentable {
		NONE, YELLOW_X, YELLOW_Z, WHITE_X, WHITE_Z;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	public SlopeBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(LAYERS, 1).setValue(LINE, Line.NONE));
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return smooth(state, level, pos, context);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return smooth(state, level, pos, context);
	}

	/** As it is drawn, for whoever walks there or looks at it; the plain step for cars, and where the neighbours can't be read (while land is made). */
	private static VoxelShape smooth(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		VoxelShape step = SHAPES[state.getValue(LAYERS)];
		if (!(level instanceof Level) || !(context instanceof EntityCollisionContext c) || c.getEntity() == null || c.getEntity() instanceof Car) return step;
		if (level.getBlockState(pos.above()).getBlock() instanceof SlopeBlock) return SHAPES[8];
		int key = 0;
		for (float h : Around.of(level, pos).corners()) key = key << 6 | Math.clamp(Math.round(h * 16), 0, 32); // collisions only look one block down
		return SMOOTH.computeIfAbsent(key, SlopeBlock::shape);
	}

	/** How high the smooth surface is where somebody's feet are, or the ground right beside it; NaN if there is no slope at their feet. */
	public static double surface(Level level, Vec3 feet) {
		for (int dy = 1; dy >= -1; dy--) {
			BlockPos at = BlockPos.containing(feet).above(dy);
			BlockState state = level.getBlockState(at);
			if (dy < 1 && state.isSolidRender()) {
				for (int i = 0; i < 8; i++) // the edge of their feet may be on it already
					if (level.getBlockState(BlockPos.containing(feet.x + ((i & 1) - 0.5) * 0.7, at.getY() + (i >> 2), feet.z + ((i >> 1 & 1) - 0.5) * 0.7)).getBlock() instanceof SlopeBlock) return at.getY() + 1;
				return Double.NaN;
			}
			if (!(state.getBlock() instanceof SlopeBlock)) continue;
			float[] h = Around.of(level, at).corners();
			return at.getY() + Mth.lerp2(feet.x - at.getX(), feet.z - at.getZ(), h[0], h[2], h[1], h[3]);
		}
		return Double.NaN;
	}

	private static VoxelShape shape(int key) {
		float[] h = new float[4];
		for (int c = 0; c < 4; c++) h[c] = (key >> (3 - c) * 6 & 63) / 16F;
		VoxelShape shape = Shapes.empty();
		for (int x = 0; x < CUTS; x++) for (int z = 0; z < CUTS; z++) {
			double y = Mth.lerp2((x + 0.5) / CUTS, (z + 0.5) / CUTS, h[0], h[2], h[1], h[3]);
			if (y > 0) shape = Shapes.or(shape, Shapes.box(x / (double) CUTS, 0, z / (double) CUTS, (x + 1) / (double) CUTS, y, (z + 1) / (double) CUTS));
		}
		return shape;
	}

	/** The nine columns around a block and in it, by (dx + 1) * 3 + dz + 1: what they are, how high, and the bottom of their slope block. */
	public record Around(int[] kind, float[] top, float[] base) {
		public static Around of(BlockGetter level, BlockPos pos) {
			BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
			Around a = new Around(new int[9], new float[9], new float[9]);
			for (int i = 0; i < 9; i++) for (int dy = i == 4 ? 0 : 2; dy >= -3; dy--) {
				BlockState state = level.getBlockState(at.setWithOffset(pos, i / 3 - 1, dy, i % 3 - 1));
				if (state.getBlock() instanceof SlopeBlock) {
					a.kind[i] = state.is(JollyRegistry.ASPHALT) ? ASPHALT : GRASS;
					a.top[i] = dy + state.getValue(SnowLayerBlock.LAYERS) / 8F;
				} else if (state.isSolidRender()) {
					a.kind[i] = state.is(BlockTags.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) ? GROUND : WALL;
					a.top[i] = dy + 1;
				} else continue;
				a.base[i] = dy;
				break;
			}
			return a;
		}

		public boolean slope(int i) {
			return kind[i] == GRASS || kind[i] == ASPHALT;
		}

		/** How high corner c (x * 2 + z) of the middle block is for the slope in column i: the same for all slopes that join there. */
		public float corner(int c, int i) {
			int[] cells = new int[4];
			for (int k = 0; k < 4; k++) cells[k] = ((c >> 1) + (k >> 1)) * 3 + (c & 1) + (k & 1);
			int in = 1 << i;
			for (int round = 0; round < 3; round++) for (int k : cells) for (int m : cells) // banks are steep, but a road does not bend down over its edge
				if ((in >> m & 1) != 0 && slope(k) && Math.abs(top[k] - top[m]) < (kind[k] == GRASS && kind[m] == GRASS ? 2.6F : 0.8F)) in |= 1 << k;
			float sum = 0, floor = -9;
			int n = 0;
			boolean road = false;
			for (int k : cells) if ((in >> k & 1) != 0) {
				sum += top[k];
				n++;
				road |= kind[k] == ASPHALT;
				floor = Math.max(floor, base[k]); // or the earth under it would show
			}
			float h = sum / n, ground = 9;
			if (!road) for (int k : cells) if (kind[k] == GROUND && Math.abs(top[k] - h) < 1.3F) ground = Math.min(ground, top[k]);
			return Math.max(floor, ground < 9 ? ground : h);
		}

		/** The height of each corner of the middle block's top, by x * 2 + z. */
		public float[] corners() {
			float[] h = new float[4];
			for (int c = 0; c < 4; c++) h[c] = corner(c, 4);
			return h;
		}
	}

	/** Its smooth surface can be lower than the block, so it hides nothing but the ground below. */
	@Override
	protected VoxelShape getOcclusionShape(BlockState state) {
		return SHAPES[1];
	}

	/** Unlike snow it holds anywhere and does not melt. */
	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return true;
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
		return state;
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {}

	@Override
	protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
		return context.getItemInHand().is(asItem()) && super.canBeReplaced(state, context);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(LINE);
	}
}
