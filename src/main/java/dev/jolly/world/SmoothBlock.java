package dev.jolly.world;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Land of the dimensions: an ordinary full block, but drawn as one smooth surface with the others of its kind (see SmoothModel). */
public class SmoothBlock extends Block {
	public SmoothBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	/** Rock with something in it. */
	public static class Ore extends SmoothBlock {
		public static final EnumProperty<Kind> KIND = EnumProperty.create("ore", Kind.class);

		public enum Kind implements StringRepresentable {
			IRON, GOLD, DIAMOND, SOUL;

			@Override
			public String getSerializedName() {
				return name().toLowerCase(java.util.Locale.ROOT);
			}
		}

		public Ore(BlockBehaviour.Properties properties) {
			super(properties);
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(KIND);
		}
	}
}
