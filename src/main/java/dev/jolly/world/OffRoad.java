package dev.jolly.world;

import com.mojang.serialization.MapCodec;
import dev.jolly.JollyMod;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;

/** Keeps wide trees, giant mushrooms and spikes far enough from a road that nothing solid hangs over it. */
public record OffRoad() implements PlacementFilter {
	public static final MapCodec<OffRoad> CODEC = MapCodec.unit(new OffRoad());
	private static final int ROOM = 13;

	@Override
	public boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos origin) {
		Roads roads = JollyMod.config.roads ? Roads.of(context.getLevel().getLevel()) : null;
		return roads == null || roads.away(origin.getX() + 0.5, origin.getZ() + 0.5) > ROOM;
	}

	@Override
	public MapCodec<OffRoad> codec() {
		return CODEC;
	}
}
