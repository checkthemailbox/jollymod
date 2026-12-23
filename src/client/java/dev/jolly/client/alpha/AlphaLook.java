package dev.jolly.client.alpha;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.jolly.JollyMod;
import dev.jolly.feature.Alpha;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Shows blocks, items and creatures as they looked in Alpha, while the player is in the Alpha world. The pictures come from {@link AlphaPack}. */
public final class AlphaLook {
	private AlphaLook() {}

	/** Pictures of creatures and worn things in the old game, and which of today's they stand in for: those with the same layout. */
	static final Map<String, String> OLD = new HashMap<>(Map.ofEntries(
		Map.entry("char.png", ""), Map.entry("mob/creeper.png", "creeper/creeper"), Map.entry("mob/zombie.png", "zombie/zombie"), Map.entry("mob/skeleton.png", "skeleton/skeleton"),
		Map.entry("mob/spider.png", "spider/spider"), Map.entry("mob/spider_eyes.png", "spider/spider_eyes"), Map.entry("mob/slime.png", "slime/slime"), Map.entry("mob/pig.png", "pig/pig_temperate"),
		Map.entry("mob/cow.png", "cow/cow_temperate"), Map.entry("mob/chicken.png", "chicken/chicken_temperate"), Map.entry("mob/sheep.png", "sheep/sheep"), Map.entry("mob/sheep_fur.png", "sheep/sheep_wool")));
	static final Set<String> SQUARE = Set.of("char.png", "mob/zombie.png", "mob/pig.png", "mob/cow.png");
	static {
		for (String[] m : new String[][] {{"chain", "chainmail"}, {"iron", "iron"}, {"diamond", "diamond"}, {"gold", "gold"}}) {
			OLD.put("armor/" + m[0] + "_1.png", "equipment/humanoid/" + m[1]);
			OLD.put("armor/" + m[0] + "_2.png", "equipment/humanoid_leggings/" + m[1]);
		}
	}

	private static final Map<Identifier, Identifier> TEXTURES = new HashMap<>();
	static {
		OLD.forEach((old, now) -> TEXTURES.put(Identifier.withDefaultNamespace("textures/entity/" + now + ".png"), JollyMod.id("textures/alpha/" + name(old) + ".png")));
		TEXTURES.put(Identifier.withDefaultNamespace("textures/entity/equipment/humanoid/netherite.png"), JollyMod.id("textures/alpha/netherite_1.png"));
		TEXTURES.put(Identifier.withDefaultNamespace("textures/entity/equipment/humanoid_leggings/netherite.png"), JollyMod.id("textures/alpha/netherite_2.png"));
		for (int i = 0; i < 10; i++) TEXTURES.put(Identifier.withDefaultNamespace("textures/block/destroy_stage_" + i + ".png"), JollyMod.id("textures/block/alpha/destroy_stage_" + i + ".png"));
	}

	static String name(String old) {
		return old.substring(old.indexOf('/') + 1, old.length() - 4);
	}

	private static @Nullable BlockStateModelSet today;
	private static @Nullable Models models;
	private static final Map<Identifier, Identifier> items = new ConcurrentHashMap<>();
	private static boolean there;

	/** After resources were loaded: whether the old pictures are among them. */
	public static void reload() {
		there = Minecraft.getInstance().getResourceManager().getResource(JollyMod.id("textures/alpha/char.png")).isPresent();
		items.clear();
	}

	private static @Nullable Boolean land;

	/** What is drawn next is in another world than the player: in the Alpha world, or not; null: no more. */
	static void land(@Nullable Boolean alpha) {
		land = alpha;
	}

	public static boolean on() {
		if (land != null && RenderSystem.isOnRenderThread()) return there && land;
		return there && Alpha.in(Minecraft.getInstance().level);
	}

	public static Identifier steve() {
		return there ? JollyMod.id("textures/alpha/char.png") : Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
	}

	public static Identifier texture(Identifier now) {
		Identifier old = TEXTURES.get(now);
		return old != null && on() ? old : now;
	}

	public static Identifier item(Identifier now) {
		if (!now.getNamespace().equals("minecraft") || !on()) return now;
		return items.computeIfAbsent(now, id -> {
			Identifier old = JollyMod.id("alpha/" + id.getPath());
			return Minecraft.getInstance().getResourceManager().getResource(old.withPath(p -> "items/" + p + ".json")).isPresent() ? old : id;
		});
	}

	public static synchronized BlockStateModelSet blocks(BlockStateModelSet now) {
		if (!on()) return now;
		if (today != now) {
			today = now;
			models = new Models(now);
		}
		return models;
	}

	/** The blocks as they look everywhere else. */
	public static BlockStateModelSet today() {
		BlockStateModelSet set = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		return set instanceof Models m ? m.now : set;
	}

	private static final class Models extends BlockStateModelSet {
		private final BlockStateModelSet now;
		private final TextureAtlas atlas = (TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
		private final Map<BlockState, BlockStateModel> made = new ConcurrentHashMap<>();

		private Models(BlockStateModelSet now) {
			super(Map.of(), now.missingModel());
			this.now = now;
		}

		@Override
		public BlockStateModel get(BlockState state) {
			return made.computeIfAbsent(state, s -> {
				BlockStateModel model = now.get(s);
				return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("minecraft") ? new Model(this, model) : model;
			});
		}

		private Material.Baked old(Material.Baked m) {
			TextureAtlasSprite old = old(m.sprite());
			return old == null ? m : new Material.Baked(old, m.forceTranslucent());
		}

		/** The old picture for one of today's, or null. */
		private @Nullable TextureAtlasSprite old(TextureAtlasSprite now) {
			Identifier name = now.contents().name();
			if (!name.getNamespace().equals("minecraft") || !name.getPath().startsWith("block/")) return null;
			String block = name.getPath().substring(6);
			Identifier old = JollyMod.id("block/alpha/" + switch (block) {
				case "grass_block_side_overlay" -> "none";
				case "furnace_top" -> "stone";
				default -> block;
			});
			TextureAtlasSprite sprite = atlas.getSprite(old);
			return sprite.contents().name().equals(old) ? sprite : null;
		}

		private BakedQuad old(BakedQuad q) {
			TextureAtlasSprite from = q.materialInfo().sprite(), to = old(from);
			if (to == null) return q;
			var m = q.materialInfo();
			return new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(), move(q.packedUV0(), from, to), move(q.packedUV1(), from, to), move(q.packedUV2(), from, to), move(q.packedUV3(), from, to),
				q.direction(), BakedQuad.MaterialInfo.of(new Material.Baked(to, false), to.transparency(), -1, m.shadeDirectionOverride(), m.lightEmission()));
		}

		private static long move(long uv, TextureAtlasSprite from, TextureAtlasSprite to) {
			return UVPair.pack(to.getU((UVPair.unpackU(uv) - from.getU0()) / (from.getU1() - from.getU0())), to.getV((UVPair.unpackV(uv) - from.getV0()) / (from.getV1() - from.getV0())));
		}
	}

	private record Model(Models set, BlockStateModel now, Map<BlockStateModelPart, BlockStateModelPart> made) implements BlockStateModel {
		private Model(Models set, BlockStateModel now) {
			this(set, now, java.util.Collections.synchronizedMap(new IdentityHashMap<>()));
		}

		@Override
		public void collectParts(RandomSource random, List<BlockStateModelPart> out) {
			List<BlockStateModelPart> parts = new ArrayList<>();
			now.collectParts(random, parts);
			for (BlockStateModelPart part : parts) out.add(made.computeIfAbsent(part, p -> new Part(set, p)));
		}

		@Override
		public Material.Baked particleMaterial() {
			return set.old(now.particleMaterial());
		}

		@Override
		public int materialFlags() {
			return now.materialFlags();
		}
	}

	/** With the light of each side of a block, not smoothed over its corners: that came later. */
	private static final class Part implements BlockStateModelPart {
		private final BlockStateModelPart now;
		private final Material.Baked particle;
		private final Map<Direction, List<BakedQuad>> sides = new EnumMap<>(Direction.class);
		private final List<BakedQuad> rest;

		private Part(Models set, BlockStateModelPart now) {
			this.now = now;
			particle = set.old(now.particleMaterial());
			for (Direction d : Direction.values()) sides.put(d, now.getQuads(d).stream().map(set::old).toList());
			rest = now.getQuads(null).stream().map(set::old).toList();
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable Direction direction) {
			return direction == null ? rest : sides.get(direction);
		}

		@Override
		public boolean useAmbientOcclusion() {
			return false;
		}

		@Override
		public Material.Baked particleMaterial() {
			return particle;
		}

		@Override
		public int materialFlags() {
			return now.materialFlags();
		}
	}
}
