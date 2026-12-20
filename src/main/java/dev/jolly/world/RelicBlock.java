package dev.jolly.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** A block of a {@link Relic}: which piece, and which way the whole thing faces. What loses its hold on the ground falls down. */
public class RelicBlock extends Block {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	private static boolean falling;
	public final Relic relic;
	public final IntegerProperty part;

	public RelicBlock(BlockBehaviour.Properties properties, Relic relic) {
		this.relic = relic; // both are needed by createBlockStateDefinition, which the parent calls
		this.part = IntegerProperty.create("part", 0, Math.max(1, relic.pieces().size() - 1));
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(part, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, part);
	}

	public Relic.Piece piece(BlockState state) {
		return relic.pieces().get(Math.min(state.getValue(part), relic.pieces().size() - 1));
	}

	/** The block all of it is placed from. */
	public BlockPos origin(BlockState state, BlockPos pos) {
		return pos.subtract(relic.offset(Math.min(state.getValue(part), relic.pieces().size() - 1), state.getValue(FACING)));
	}

	/** Puts all of it where there is room, standing on the given ground. Pieces that would be inside something are left out. */
	public void put(LevelAccessor level, BlockPos origin, Direction facing, @Nullable BlockState ground, int flags) {
		for (int i = 0; i < relic.pieces().size(); i++) {
			BlockPos pos = origin.offset(relic.offset(i, facing));
			if (level.isOutsideBuildHeight(pos) || !level.getBlockState(pos).canBeReplaced()) continue;
			level.setBlock(pos, defaultBlockState().setValue(FACING, facing).setValue(part, i), flags);
			if (ground == null || relic.pieces().get(i).cell().getY() > 0) continue;
			for (BlockPos below = pos.below(); pos.getY() - below.getY() <= 4 && level.getBlockState(below).canBeReplaced(); below = below.below())
				level.setBlock(below, ground, flags); // on a slope it would hang in the air
		}
	}

	private Map<BlockPos, Integer> pieces(Level level, BlockPos origin, Direction facing) {
		Map<BlockPos, Integer> found = new HashMap<>();
		for (int i = 0; i < relic.pieces().size(); i++) {
			BlockPos pos = origin.offset(relic.offset(i, facing));
			if (level.getBlockState(pos) == defaultBlockState().setValue(FACING, facing).setValue(part, i)) found.put(pos, i);
		}
		return found;
	}

	/** Takes all of it away, without a trace. */
	public void clear(Level level, BlockState state, BlockPos pos) {
		falling = true;
		pieces(level, origin(state, pos), state.getValue(FACING)).keySet().forEach(p -> level.removeBlock(p, false));
		falling = false;
	}

	/** Brings down what is no longer joined to a piece on the ground, once the piece at a place is gone. */
	private void fall(ServerLevel level, BlockState state, BlockPos gone, boolean drop) {
		if (falling || relic.pieces().size() == 1) return;
		Map<BlockPos, Integer> loose = pieces(level, origin(state, gone), state.getValue(FACING));
		loose.remove(gone);
		ArrayDeque<BlockPos> firm = new ArrayDeque<>();
		loose.forEach((p, i) -> {
			if (relic.pieces().get(i).cell().getY() == 0) firm.add(p);
		});
		firm.forEach(loose::remove);
		while (!firm.isEmpty()) {
			BlockPos at = firm.poll();
			for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) if (loose.remove(p) != null) firm.add(p.immutable());
		}
		falling = true;
		loose.keySet().forEach(p -> level.destroyBlock(p, drop));
		falling = false;
	}

	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (level instanceof ServerLevel world) fall(world, state, pos, !player.preventsBlockDrops());
		return super.playerWillDestroy(level, pos, state, player);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		fall(level, state, pos, true);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	/** The item places the first piece; the rest follows. */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable net.minecraft.world.entity.LivingEntity by, net.minecraft.world.item.ItemStack stack) {
		if (level.isClientSide()) return;
		falling = true;
		level.removeBlock(pos, false);
		falling = false;
		put(level, pos, state.getValue(FACING), null, UPDATE_ALL);
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return relic.kind().equals("plant") ? Shapes.empty() : piece(state).shape()[Relic.turn(state.getValue(FACING))];
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		VoxelShape shape = piece(state).shape()[Relic.turn(state.getValue(FACING))];
		return shape.isEmpty() ? Block.column(12, 0, 12) : shape;
	}

	@Override
	protected VoxelShape getOcclusionShape(BlockState state) {
		return Shapes.empty();
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}
}
