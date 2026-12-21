package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

/** Now and then a green apple falls out of a tree near a player. */
public final class FallingApples {
	private FallingApples() {}

	private static final int EVERY = 400, RANGE = 20;

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % EVERY != 0) return;
			for (ServerPlayer p : server.getPlayerList().getPlayers()) drop(p.level(), p.blockPosition());
		});
	}

	/** Looks for a tree at a few random spots and drops one apple from the first. Leaves placed by players give none. */
	public static boolean drop(ServerLevel level, BlockPos near) {
		RandomSource random = level.getRandom();
		for (int i = 0; i < 8; i++) {
			int x = near.getX() + random.nextIntBetweenInclusive(-RANGE, RANGE), z = near.getZ() + random.nextIntBetweenInclusive(-RANGE, RANGE);
			if (!dev.jolly.entity.JabbaTrips.ready(level, x, z)) continue;
			BlockPos leaves = null;
			var pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
			for (int down = 0; down < 32; down++) { // the lowest leaves with air under them
				BlockState state = level.getBlockState(pos.move(0, -1, 0));
				if (state.is(BlockTags.LEAVES) && !state.getValueOrElse(BlockStateProperties.PERSISTENT, true)) {
					if (level.isEmptyBlock(pos.below())) leaves = pos.immutable();
				} else if (!state.isAir() && !state.is(BlockTags.LOGS)) break;
			}
			if (leaves == null) continue;
			Block.popResource(level, leaves.below(), new ItemStack(JollyRegistry.GREEN_APPLE));
			return true;
		}
		return false;
	}
}
