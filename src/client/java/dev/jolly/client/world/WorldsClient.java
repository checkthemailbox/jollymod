package dev.jolly.client.world;

import dev.jolly.JollyMod;
import dev.jolly.world.RelicBlock;
import dev.jolly.world.SmoothBlock;
import dev.jolly.world.Worlds;
import net.fabricmc.fabric.api.client.model.loading.v1.BlockStateResolver;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.BiFunction;
import java.util.function.Function;

/** How the things of {@link Worlds} look. */
public final class WorldsClient {
	private WorldsClient() {}

	/** A model made by code, from textures by name. */
	private static BlockStateResolver made(BiFunction<BlockState, Function<String, Material.Baked>, BlockStateModel> make) {
		return ctx -> ctx.block().getStateDefinition().getPossibleStates().forEach(s -> ctx.setModel(s, new BlockStateModel.UnbakedRoot() {
			@Override
			public BlockStateModel bake(BlockState state, ModelBaker baker) {
				return make.apply(state, name -> baker.materials().get(new Material(JollyMod.id("block/" + name)), () -> "jollymod " + name));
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
			for (String name : Worlds.NAMES) {
				for (String kind : new String[] {"_ground", "_rock"}) ctx.registerBlockStateResolver(Worlds.block(name + kind), made((s, textures) -> new SmoothModel(textures.apply(name + kind), textures.apply(name + "_rock"))));
				ctx.registerBlockStateResolver(Worlds.block(name + "_ore"), made((s, textures) -> {
					var ore = textures.apply(name + "_ore_" + s.getValue(SmoothBlock.Ore.KIND).getSerializedName());
					return new SmoothModel(ore, ore);
				}));
			}
			ctx.registerBlockStateResolver(dev.jolly.JollyRegistry.ASPHALT, made((s, textures) -> new SlopeModel(textures.apply("asphalt"), textures.apply("asphalt"), textures.apply("road_paint"), false)));
			ctx.registerBlockStateResolver(dev.jolly.JollyRegistry.GRASS_SLOPE, made((s, textures) -> new SlopeModel(textures.apply("grass_slope"), textures.apply("slope_dirt"), textures.apply("road_paint"), true)));
			for (RelicBlock relic : Worlds.RELICS) {
				String name = relic.relic.dimension();
				String[] textures = {name + "_wood", name + "_rock", "ruin", "bone", "iron", "crystal", name + "_ground"};
				String dust = switch (relic.relic.kind()) {
					case "wood" -> textures[0];
					case "plant" -> textures[6];
					default -> textures[1];
				};
				ctx.registerBlockStateResolver(relic, made((s, baked) -> {
					Material.Baked[] all = new Material.Baked[textures.length];
					for (int i = 0; i < all.length; i++) all[i] = baked.apply(textures[i]);
					return new RelicModel(all, baked.apply(dust));
				}));
			}
		});
		Worlds.MOTES.forEach((name, type) -> ParticleProviderRegistry.getInstance().register(type, sprites -> (options, level, x, y, z, xd, yd, zd, random) -> new Mote(level, x, y, z, xd, yd, zd, sprites.get(random), name)));
		Worlds.CREATURES.forEach((name, type) -> EntityRendererRegistry.register(type, ctx -> new CreatureRenderer(ctx, name, type.getWidth() * 0.6F)));
	}
}
