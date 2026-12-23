package dev.jolly.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;

import java.util.List;
import java.util.stream.Stream;

/**
 * The game's own biomes, with the mod's among them. The land is divided into patches; in most of them a biome of the mod
 * takes the place of those of the game's that it is made for, so the climate still fits. The caves have patches of their own, on each storey.
 */
public class LandBiomes extends BiomeSource {
	/** A biome above ground, and those it may take the place of. */
	private record Surface(Holder<Biome> biome, HolderSet<Biome> replaces) {
		private static final Codec<Surface> CODEC = RecordCodecBuilder.create(i -> i.group(Biome.CODEC.fieldOf("biome").forGetter(Surface::biome),
			RegistryCodecs.holderSet(Registries.BIOME).fieldOf("replaces").forGetter(Surface::replaces)).apply(i, Surface::new));
	}

	/** A biome of the caves, and the storeys it is found on (0 is the highest). */
	private record Cave(Holder<Biome> biome, List<Integer> storeys) {
		private static final Codec<Cave> CODEC = RecordCodecBuilder.create(i -> i.group(Biome.CODEC.fieldOf("biome").forGetter(Cave::biome),
			Codec.INT.listOf().fieldOf("storeys").forGetter(Cave::storeys)).apply(i, Cave::new));
	}

	public static final MapCodec<LandBiomes> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		BiomeSource.CODEC.fieldOf("base").forGetter(b -> b.base),
		Surface.CODEC.listOf().fieldOf("surface").forGetter(b -> b.surface),
		Cave.CODEC.listOf().fieldOf("caves").forGetter(b -> b.caves)).apply(i, LandBiomes::new));

	/** How wide the patches are, and how many of them the mod gets. */
	private static final int PATCH = 480, CAVE_PATCH = 200;
	private static final double SHARE = 0.65;

	private final BiomeSource base;
	private final List<Surface> surface;
	private final List<Cave> caves;

	private LandBiomes(BiomeSource base, List<Surface> surface, List<Cave> caves) {
		this.base = base;
		this.surface = surface;
		this.caves = caves;
	}

	@Override
	protected MapCodec<LandBiomes> codec() {
		return CODEC;
	}

	@Override
	protected Stream<Holder<Biome>> collectPossibleBiomes() {
		return Stream.of(base.possibleBiomes().stream(), surface.stream().map(Surface::biome), caves.stream().map(Cave::biome)).flatMap(s -> s);
	}

	@Override
	public BiomeResolver createResolver(Climate.Sampler sampler) {
		return mixed(base.createResolver(sampler));
	}

	@Override
	public BiomeResolver createResolverForChunk(Climate.Sampler sampler, int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
		return mixed(base.createResolverForChunk(sampler, x, y, z, sizeX, sizeY, sizeZ));
	}

	private BiomeResolver mixed(BiomeResolver game) {
		return (x, y, z) -> {
			Holder<Biome> biome = game.getNoiseBiome(x, y, z);
			int height = y * 4;
			boolean wet = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER);
			if (height < (wet ? 28 : 48)) { // the land is higher than that wherever there is no water (LandFunction)
				if (biome.is(Biomes.DEEP_DARK)) return biome;
				int storey = height >= 0 ? 0 : height >= -32 ? 1 : 2;
				double roll = patch(31 + storey, x * 4, z * 4, CAVE_PATCH) / SHARE;
				if (roll >= 1) return biome;
				List<Cave> here = caves.stream().filter(c -> c.storeys.contains(storey)).toList();
				return here.isEmpty() ? biome : here.get((int) (roll * here.size())).biome;
			}
			if (wet) return biome;
			List<Surface> here = surface.stream().filter(s -> s.replaces.contains(biome)).toList();
			if (here.isEmpty()) return biome;
			double roll = patch(30, x * 4, z * 4, PATCH) / SHARE;
			return roll >= 1 ? biome : here.get((int) (roll * here.size())).biome;
		};
	}

	/** A number from 0 to 1 that is the same all over a patch: each has a middle, and the nearest one counts. */
	private static double patch(int kind, int x, int z, int size) {
		double wx = x + 20 * Math.sin(z * 0.031) + 7 * Math.sin(z * 0.11), wz = z + 20 * Math.sin(x * 0.029) + 7 * Math.sin(x * 0.12), best = Double.MAX_VALUE;
		int i = Math.floorDiv(x, size), j = Math.floorDiv(z, size), at = 0, to = 0;
		for (int a = i - 1; a <= i + 1; a++) for (int b = j - 1; b <= j + 1; b++) {
			double dx = (a + Roads.hash(LandFunction.seed, kind + 10, a, b)) * size - wx, dz = (b + Roads.hash(LandFunction.seed, kind + 20, a, b)) * size - wz;
			if (dx * dx + dz * dz >= best) continue;
			best = dx * dx + dz * dz;
			at = a;
			to = b;
		}
		return Roads.hash(LandFunction.seed, kind, at, to);
	}

	@Override
	public void addDebugInfo(List<String> result, BlockPos feet, Climate.Sampler sampler) {
		base.addDebugInfo(result, feet, sampler);
	}
}
