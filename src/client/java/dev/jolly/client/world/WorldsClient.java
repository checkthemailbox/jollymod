package dev.jolly.client.world;

import net.fabricmc.fabric.api.client.model.loading.v1.BlockStateResolver;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.BiFunction;
import java.util.function.Function;

/** How the ground made of slopes looks. */
public final class WorldsClient {
	private WorldsClient() {}

	/** A model made by code, from textures by name. */
	private static BlockStateResolver made(BiFunction<BlockState, Function<String, Material.Baked>, BlockStateModel> make) {
		return ctx -> ctx.block().getStateDefinition().getPossibleStates().forEach(s -> ctx.setModel(s, new BlockStateModel.UnbakedRoot() {
			@Override
			public BlockStateModel bake(BlockState state, ModelBaker baker) {
				return make.apply(state, name -> baker.materials().get(new Material(Identifier.parse(name)), () -> "slope " + name));
			}

			@Override
			public Object visualEqualityGroup(BlockState state) {
				return state;
			}

			@Override
			public void resolveDependencies(Resolver resolver) {}
		}));
	}

	public static void init() {
		ModelLoadingPlugin.register(ctx -> {
			ctx.registerBlockStateResolver(dev.jolly.JollyRegistry.ASPHALT, made((s, textures) -> new SlopeModel(textures.apply("jollymod:block/asphalt"), textures.apply("jollymod:block/asphalt"), textures.apply("jollymod:block/road_paint"), false)));
			ctx.registerBlockStateResolver(dev.jolly.JollyRegistry.GRASS_SLOPE, made((s, textures) -> new SlopeModel(textures.apply("minecraft:block/grass_block_top"), textures.apply("minecraft:block/dirt"), textures.apply("jollymod:block/road_paint"), true)));
		});
	}
}
