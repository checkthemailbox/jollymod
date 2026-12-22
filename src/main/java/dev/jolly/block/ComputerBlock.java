package dev.jolly.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A screen and a keyboard on an office desk, for somebody who sits south of it. */
public class ComputerBlock extends Block {
	private static final VoxelShape SHAPE = Shapes.or(Block.box(1, 0, 3, 15, 13, 7), Block.box(3, 0, 10, 13, 1, 14));

	public ComputerBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}
}
