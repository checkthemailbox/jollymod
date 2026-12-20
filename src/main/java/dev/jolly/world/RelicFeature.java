package dev.jolly.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

import java.util.List;

/** Puts one of some relics (the same one may be in the list more often) on the dimension's own land. */
public record RelicFeature(List<Block> relics) implements Feature {
	public static final MapCodec<RelicFeature> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		BuiltInRegistries.BLOCK.byNameCodec().listOf(1, 64).fieldOf("relics").forGetter(RelicFeature::relics)).apply(i, RelicFeature::new));

	@Override
	public MapCodec<RelicFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		BlockState ground = level.getBlockState(origin.below());
		if (!(ground.getBlock() instanceof SmoothBlock) || !level.getBlockState(origin).isAir()) return false;
		if (!(relics.get(random.nextInt(relics.size())) instanceof RelicBlock relic)) return false;
		relic.put(level, origin, Direction.Plane.HORIZONTAL.getRandomDirection(random), ground, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		return true;
	}
}
