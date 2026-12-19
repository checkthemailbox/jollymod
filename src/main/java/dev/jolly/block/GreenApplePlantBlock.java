package dev.jolly.block;

import dev.jolly.JollyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Sprout, bush, then a little tree with five green apples. Planted with green apple seeds on farmland. */
public class GreenApplePlantBlock extends CropBlock {
	private static final VoxelShape[] SHAPES = {Block.column(8, 0, 6), Block.column(10, 0, 12), Block.column(15, 0, 16)};

	public GreenApplePlantBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected IntegerProperty getAgeProperty() {
		return BlockStateProperties.AGE_2;
	}

	@Override
	public int getMaxAge() {
		return 2;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(BlockStateProperties.AGE_2);
	}

	/** Two steps instead of wheat's seven, so each takes about three times as long. */
	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (random.nextInt(3) == 0) super.randomTick(state, level, pos, random);
	}

	@Override
	protected int getBonemealAgeIncrease(Level level) {
		return 1;
	}

	@Override
	protected ItemLike getBaseSeedId() {
		return JollyRegistry.GREEN_APPLE_SEEDS;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES[getAge(state)];
	}
}
