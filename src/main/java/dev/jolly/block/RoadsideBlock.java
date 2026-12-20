package dev.jolly.block;

import dev.jolly.entity.Car;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The gas station's pump and signs and the garage's sign (models made in Blender: blender/build_roadside.py). They are
 * taller and wider than a block; the shape reaches into the blocks around. Right-click a pump to fill up the nearest car,
 * for free.
 */
public class RoadsideBlock extends HorizontalDirectionalBlock {
	public enum Type { PUMP, GAS_SIGN, GARAGE_SIGN }

	private final Type type;
	private final Map<Direction, VoxelShape> shapes;

	public RoadsideBlock(Type type, BlockBehaviour.Properties properties) {
		super(properties);
		this.type = type;
		this.shapes = Shapes.rotateHorizontal(switch (type) {
			case PUMP -> Shapes.or(Block.box(2, 0, 3, 14, 2, 13), Block.box(3, 2, 4, 13, 32, 12));
			case GAS_SIGN -> Shapes.or(Block.box(-7, 0, 7, -5, 15, 9), Block.box(21, 0, 7, 23, 15, 9), Block.box(-14.5, 14, 7, 30.5, 32, 9));
			case GARAGE_SIGN -> Block.box(-14.5, 0, 6.8, 30.5, 16, 9.2);
		});
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
		return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return shapes.get(state.getValue(FACING));
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (type != Type.PUMP) return InteractionResult.PASS;
		if (level instanceof ServerLevel server) {
			Car best = null;
			double bestD = 7 * 7;
			for (Car car : server.getEntitiesOfClass(Car.class, new net.minecraft.world.phys.AABB(pos).inflate(7), c -> !c.isRemoved())) {
				double d = car.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos));
				if (d < bestD) {
					bestD = d;
					best = car;
				}
			}
			if (best == null) player.sendOverlayMessage(Component.literal("Park a car by the pump to fill it up"));
			else if (best.fuel() >= 0.99F) player.sendOverlayMessage(Component.literal("The tank is already full"));
			else {
				best.setFuel(1);
				best.refreshRecord();
				server.playSound(null, pos, SoundEvents.BUCKET_FILL_LAVA, SoundSource.BLOCKS, 1, 1.3F);
				player.sendOverlayMessage(Component.literal("Filled up! Fuel: 100% (free at Jolly Gas)"));
			}
		}
		return InteractionResult.SUCCESS;
	}
}
