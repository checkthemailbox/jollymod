package dev.jolly.block;

import dev.jolly.feature.Christmas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A wrapped gift. Right-click to unwrap it: it pops into a random present (or coal if you were naughty). */
public class PresentBlock extends Block {
	private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 12, 14);

	/** Whether it is from somebody who gives only the best. */
	public static final net.minecraft.world.level.block.state.properties.BooleanProperty RARE = net.minecraft.world.level.block.state.properties.BooleanProperty.create("rare");

	public PresentBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(RARE, false));
	}

	@Override
	protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(RARE);
	}

	/** Not a full block, so without this mobs try to walk through it and get stuck. */
	@Override
	protected boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
		return false;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel server) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			ItemStack gift = state.getValue(RARE) ? Christmas.rareGift(server.getRandom()) : Christmas.rollGift(server.getRandom());
			Block.popResource(level, pos, gift);
			server.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 20, 0.4, 0.4, 0.4, 0.05);
			server.sendParticles(ParticleTypes.FIREWORK, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 15, 0.2, 0.3, 0.2, 0.08);
			level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.6F, 1.6F);
			level.playSound(null, pos, SoundEvents.WOOL_BREAK, SoundSource.BLOCKS, 1.0F, 1.0F);
			player.sendOverlayMessage(Component.literal("🎁 You unwrapped: ").append(gift.getHoverName()).append(" x" + gift.getCount()));
		}
		return InteractionResult.SUCCESS;
	}
}
