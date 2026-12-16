package dev.jolly.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/** A string of blinking bulbs stuck flat on one face of a block (usually leaves). */
public class ChristmasLightsBlock extends Block {
	/** The side of this block space the lights hang on; the supporting block is in that direction. */
	public static final EnumProperty<Direction> ATTACH = BlockStateProperties.FACING;
	/** 0 red/green mix, 1 warm white, 2 multicolor, 3 blue/white: each blinks with its own rhythm. */
	public static final IntegerProperty STYLE = IntegerProperty.create("style", 0, 3);

	private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);
	static {
		SHAPES.put(Direction.NORTH, Block.box(0, 0, 0, 16, 16, 1));
		SHAPES.put(Direction.SOUTH, Block.box(0, 0, 15, 16, 16, 16));
		SHAPES.put(Direction.WEST, Block.box(0, 0, 0, 1, 16, 16));
		SHAPES.put(Direction.EAST, Block.box(15, 0, 0, 16, 16, 16));
		SHAPES.put(Direction.DOWN, Block.box(0, 0, 0, 16, 1, 16));
		SHAPES.put(Direction.UP, Block.box(0, 15, 0, 16, 16, 16));
	}

	public ChristmasLightsBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(ATTACH, Direction.NORTH).setValue(STYLE, 2));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(ATTACH, STYLE);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES.get(state.getValue(ATTACH));
	}

	public static boolean canAttachTo(BlockState support) {
		return !support.isAir() && !(support.getBlock() instanceof ChristmasLightsBlock) && !support.is(Blocks.WATER) && !support.is(Blocks.LAVA)
			&& support.getFluidState().isEmpty();
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return canAttachTo(level.getBlockState(pos.relative(state.getValue(ATTACH))));
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
		Direction attach = ctx.getClickedFace().getOpposite();
		BlockState state = defaultBlockState().setValue(ATTACH, attach).setValue(STYLE, ctx.getLevel().getRandom().nextInt(4));
		return state.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? state : null;
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir,
									 BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
		return dir == state.getValue(ATTACH) && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
	}
}
