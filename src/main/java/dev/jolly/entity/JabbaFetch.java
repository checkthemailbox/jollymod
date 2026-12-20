package dev.jolly.entity;

import net.minecraft.resources.Identifier;
import java.util.stream.Stream;
import java.util.Map;
import java.util.HashMap;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

import java.util.List;
import java.util.regex.Pattern;

/** What a Jabba can be sent out to get, and how long he is busy with it. Better things take longer. */
public final class JabbaFetch {
	private JabbaFetch() {}

	/** Not to be had in survival, or nothing without its contents. */
	private static final Pattern NEVER = Pattern.compile("air|.*command_block.*|.*spawn_egg|barrier|light|structure_.*|jigsaw|debug_stick|bedrock|knowledge_book|end_portal_frame|.*spawner|vault"
		+ "|reinforced_deepslate|petrified_.*|budding_amethyst|test_.*|infested_.*|farmland|dirt_path|potion|.*_potion|tipped_arrow|enchanted_book|written_book|filled_map|suspicious_stew");
	/** Too good to be had for nothing, also as part of a schematic. */
	private static final Pattern STRONG = Pattern.compile("netherite_block|ancient_debris|diamond_block|emerald_block|.*shulker_box|wither_skeleton_skull");
	/** Ore, blocks that are nothing but ingots and gems, and blocks that do something rather than build something. Fine in a schematic, where he takes his time for them. */
	private static final Pattern NOT_LISTED = Pattern.compile(".*_ore|raw_.*_block|(gold|iron|lapis|redstone|coal)_block|tnt|.*anvil|enchanting_table|ender_chest|hopper|dispenser|dropper|crafter|observer|.*piston|.*rail"
		+ "|repeater|comparator|.*furnace|smoker|brewing_stand|jukebox|lodestone|respawn_anchor|daylight_detector|target|tripwire_hook|lever|.*sculk.*|.*_(head|skull|egg)|cake|heavy_core|creaking_heart");
	/** Found only in the Nether, or made of what is. */
	private static final Pattern NETHER = Pattern.compile("nether.*|red_nether.*|.*_nether_bricks|.*(crimson|warped|soul_|blackstone|glowstone|quartz|ghast).*|basalt|polished_basalt|magma_.*|blaze_.*|shroomlight|weeping_vines|twisting_vines"
		+ "|wither_rose|piglin_.*|respawn_anchor");
	/** Found only in the End. */
	private static final Pattern END = Pattern.compile("end_stone.*|purpur.*|chorus_.*|end_rod|dragon_.*");
	private static final int LONGEST = 3600, MINED = 256;
	private static List<Item> items;

	/** The game's own blocks and a few things made of plants and stones, without tools, weapons, armor, food, seeds and the like. */
	public static List<Item> items() {
		if (items == null) items = BuiltInRegistries.ITEM.stream().filter(i -> {
			var id = BuiltInRegistries.ITEM.getKey(i);
			String name = id.getPath();
			if (id.getNamespace().equals("minecraft") && MATERIALS.matcher(name).matches()) return true;
			return i instanceof BlockItem block && id.equals(BuiltInRegistries.BLOCK.getKey(block.getBlock())) && id.getNamespace().equals("minecraft") && !never(name) && !strong(i) && !NOT_LISTED.matcher(name).matches();
		}).toList();
		return items;
	}

	static boolean never(String name) {
		return NEVER.matcher(name).matches();
	}

	static boolean strong(Item item) {
		return item.components().getOrDefault(DataComponents.RARITY, Rarity.COMMON).compareTo(Rarity.RARE) >= 0
			|| STRONG.matcher(BuiltInRegistries.ITEM.getKey(item).getPath()).matches();
	}

	/** He has to go through a Nether portal for it. */
	public static boolean nether(Item item) {
		return from(NETHER, item);
	}

	/** He has to go through an End portal for it. */
	public static boolean end(Item item) {
		return from(END, item);
	}

	private static boolean from(Pattern land, Item item) {
		var id = BuiltInRegistries.ITEM.getKey(item);
		return id.getNamespace().equals("minecraft") && land.matcher(id.getPath()).matches();
	}

	/** The block he breaks for an item, where that is, and how many of them one item takes. */
	public record Source(JabbaJob.Choice choice, ResourceKey<Level> level, double each) {}

	/** Not blocks, but what grows, lies around or is made of that. */
	private static final Pattern MATERIALS = Pattern.compile("bone_meal|stick|flint|clay_ball|brick|paper|charcoal|.*_dye");
	private static final int LEAVES = 1024;
	/** What grows or lies in the Overworld: the blocks, how deep (blank: on the surface), and the land. */
	private static final Map<String, JabbaJob.Choice> GROWN = new HashMap<>();

	static {
		for (String line : """
			dandelion poppy|| plains flower_forest
			allium azure_bluet red_tulip orange_tulip white_tulip pink_tulip oxeye_daisy cornflower|| flower_forest
			lily_of_the_valley lilac rose_bush peony|| forest birch_forest flower_forest
			blue_orchid lily_pad firefly_bush|| swamp
			sugar_cane|| swamp river desert beach
			sunflower|| sunflower_plains
			wildflowers|| birch_forest old_growth_birch_forest meadow
			pink_petals|| cherry_grove
			leaf_litter|| forest dark_forest
			closed_eyeblossom pale_moss_block pale_hanging_moss|| pale_garden
			short_grass tall_grass|| plains
			bush|| plains forest
			fern large_fern|| taiga
			red_shrub shelf_mushroom|| dappled_forest
			short_dry_grass tall_dry_grass dead_bush cactus cactus_flower|| desert
			brown_mushroom red_mushroom podzol|| old_growth_pine_taiga old_growth_spruce_taiga
			brown_mushroom_block red_mushroom_block mushroom_stem|| dark_forest
			mycelium|| mushroom_fields
			pumpkin|| plains forest taiga
			melon cocoa vine|| jungle sparse_jungle
			bamboo|| bamboo_jungle
			mangrove_roots muddy_mangrove_roots|| mangrove_swamp
			kelp|| ocean cold_ocean lukewarm_ocean
			seagrass|| ocean lukewarm_ocean river
			sea_pickle|| warm_ocean
			tube_coral_block brain_coral_block bubble_coral_block fire_coral_block horn_coral_block tube_coral brain_coral bubble_coral fire_coral horn_coral|| warm_ocean
			tube_coral_fan brain_coral_fan bubble_coral_fan fire_coral_fan horn_coral_fan|| warm_ocean
			snow|| snowy_plains
			ice|| frozen_river frozen_ocean
			packed_ice|| ice_spikes
			blue_ice|| frozen_ocean deep_frozen_ocean
			moss_block azalea flowering_azalea big_dripleaf small_dripleaf hanging_roots spore_blossom|-20| lush_caves
			dripstone_block pointed_dripstone|-20| dripstone_caves
			sulfur potent_sulfur sulfur_spike cinnabar|-20| sulfur_caves
			calcite amethyst_block smooth_basalt glow_lichen|0|
			obsidian|-54|
			white_wool|| plains meadow forest
			""".strip().split("\n")) {
			String[] part = line.strip().split("\\|", 3);
			List<String> lands = List.of(part[2].strip().split(" "));
			int depth = part[1].isEmpty() ? JabbaJob.SURFACE : Integer.parseInt(part[1]);
			for (String name : part[0].split(" ")) {
				Block block = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name));
				GROWN.put(name, new JabbaJob.Choice(JabbaJob.Kind.GATHER, block, s -> s.is(block), depth,
					part[2].isBlank() ? null : b -> b.unwrapKey().filter(k -> lands.contains(k.identifier().getPath())).isPresent()));
			}
		}
		for (var tree : JabbaJob.CHOICES) if (tree.kind() == JabbaJob.Kind.CHOP)
			for (Block leaves : BuiltInRegistries.BLOCK) {
				String name = BuiltInRegistries.BLOCK.getKey(leaves).getPath(), wood = name(tree).replace("_log", "");
				if (name.equals(wood + "_leaves") || wood.equals("poplar") && name.endsWith("poplar_leaves")) GROWN.put(name, new JabbaJob.Choice(JabbaJob.Kind.GATHER, leaves, s -> s.is(leaves), JabbaJob.SURFACE, tree.land()));
			}
	}

	/** What other things are made of, and how much of it goes into one. First match counts. */
	private static final List<Map.Entry<Pattern, Map.Entry<String, Double>>> MADE = Stream.of("""
		bone_meal oak_leaves 21
		bone_block oak_leaves 189
		poplar_sapling orange_poplar_leaves 20
		mangrove_propagule mangrove_leaves 10
		paper sugar_cane 1
		white_dye lily_of_the_valley 1
		red_dye poppy 1
		yellow_dye dandelion 1
		blue_dye cornflower 1
		light_blue_dye blue_orchid 1
		magenta_dye allium 1
		orange_dye orange_tulip 1
		pink_dye pink_tulip 1
		light_gray_dye azure_bluet 1
		green_dye|lime_dye cactus 1
		cyan_dye|purple_dye cornflower 1
		brown_dye cocoa 1
		.*_wool|.*_wool_(slab|stairs) white_wool 1
		(white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black)_(carpet) white_wool 0.67
		(white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black)_(bed) white_wool 3
		.*_banner white_wool 6
		moss_carpet moss_block 0.67
		pale_moss_carpet pale_moss_block 0.67
		open_eyeblossom closed_eyeblossom 1
		golden_dandelion dandelion 1
		(stripped_)?bamboo_(block|shelf) bamboo 9
		bamboo_.*slab bamboo 2.25
		bamboo_.* bamboo 4.5
		scaffolding bamboo 1
		.*cinnabar.* cinnabar 1
		.*sulfur.* sulfur 1
		.*amethyst.* amethyst_block 1
		snow_block snow 4
		dried_kelp_block kelp 9
		carved_pumpkin|jack_o_lantern pumpkin 1
		torch coal_ore 0.25
		redstone_torch redstone_ore 0.25
		lantern iron_ore 1
		.*lightning_rod copper_ore 1
		light_weighted_pressure_plate gold_ore 2
		heavy_weighted_pressure_plate iron_ore 2
		stick oak_log 0.125
		charcoal oak_log 1
		campfire oak_log 3
		trapped_chest|note_block oak_log 2
		(cartography|fletching|smithing)_table|grindstone oak_log 1
		flint gravel 10
		clay_ball|brick clay 0.25
		""".strip().split("\n")).map(l -> l.strip().split(" ")).map(p -> Map.entry(Pattern.compile(p[0]), Map.entry(p[1], Double.parseDouble(p[2])))).toList();

	private static final List<JabbaJob.Choice> NETHER_BLOCKS = List.of(
		abroad(Blocks.NETHERRACK, null), abroad(Blocks.NETHER_QUARTZ_ORE, null), abroad(Blocks.NETHER_GOLD_ORE, null), abroad(Blocks.GLOWSTONE, null), abroad(Blocks.MAGMA_BLOCK, null),
		abroad(Blocks.SOUL_SAND, Biomes.SOUL_SAND_VALLEY), abroad(Blocks.SOUL_SOIL, Biomes.SOUL_SAND_VALLEY), abroad(Blocks.BASALT, Biomes.BASALT_DELTAS), abroad(Blocks.BLACKSTONE, Biomes.BASALT_DELTAS),
		abroad(Blocks.CRIMSON_STEM, Biomes.CRIMSON_FOREST), abroad(Blocks.CRIMSON_NYLIUM, Biomes.CRIMSON_FOREST), abroad(Blocks.NETHER_WART_BLOCK, Biomes.CRIMSON_FOREST), abroad(Blocks.SHROOMLIGHT, Biomes.CRIMSON_FOREST),
		abroad(Blocks.WARPED_STEM, Biomes.WARPED_FOREST), abroad(Blocks.WARPED_NYLIUM, Biomes.WARPED_FOREST), abroad(Blocks.WARPED_WART_BLOCK, Biomes.WARPED_FOREST),
		abroad(Blocks.CRIMSON_FUNGUS, Biomes.CRIMSON_FOREST), abroad(Blocks.CRIMSON_ROOTS, Biomes.CRIMSON_FOREST), abroad(Blocks.WEEPING_VINES, Biomes.CRIMSON_FOREST),
		abroad(Blocks.WARPED_FUNGUS, Biomes.WARPED_FOREST), abroad(Blocks.WARPED_ROOTS, Biomes.WARPED_FOREST), abroad(Blocks.NETHER_SPROUTS, Biomes.WARPED_FOREST), abroad(Blocks.TWISTING_VINES, Biomes.WARPED_FOREST)),
		END_BLOCKS = List.of(abroad(Blocks.END_STONE, null), abroad(Blocks.CHORUS_PLANT, Biomes.END_HIGHLANDS), abroad(Blocks.CHORUS_FLOWER, Biomes.END_HIGHLANDS));

	private static JabbaJob.Choice abroad(Block block, @Nullable ResourceKey<Biome> land) {
		return new JabbaJob.Choice(JabbaJob.Kind.MINE, block, s -> s.is(block), 0, land == null ? null : b -> b.is(land));
	}

	private static String name(JabbaJob.Choice choice) {
		return BuiltInRegistries.BLOCK.getKey(choice.icon()).getPath();
	}

	/** What he breaks to get or craft an item. Null for the few things he has no way to: those only take him time. */
	public static @Nullable Source source(Item item) {
		var id = BuiltInRegistries.ITEM.getKey(item);
		if (!id.getNamespace().equals("minecraft")) return null;
		String n = id.getPath();
		var level = end(item) ? Level.END : nether(item) ? Level.NETHER : Level.OVERWORLD;
		var choices = level == Level.END ? END_BLOCKS : level == Level.NETHER ? NETHER_BLOCKS : JabbaJob.CHOICES;
		for (var c : choices) if (name(c).equals(n)) return new Source(c, level, 1);
		if (level == Level.OVERWORLD) {
			if (GROWN.containsKey(n)) return new Source(GROWN.get(n), level, 1);
			if (n.startsWith("dead_") && GROWN.containsKey(n.substring(5))) return new Source(GROWN.get(n.substring(5)), level, 1); // coral dries up
			for (var made : MADE) if (made.getKey().matcher(n).matches()) {
				String of = made.getValue().getKey();
				var choice = GROWN.containsKey(of) ? GROWN.get(of) : JabbaJob.CHOICES.stream().filter(c -> name(c).equals(of)).findFirst().orElseThrow();
				return new Source(choice, level, made.getValue().getValue());
			}
			if (n.endsWith("_sapling")) return new Source(GROWN.get(n.replace("_sapling", "_leaves")), level, 20);
		}
		String from = null;
		double each = n.endsWith("_slab") ? 0.5 : 1;
		if (level == Level.END) from = n.startsWith("end_stone") ? "end_stone" : n.startsWith("purpur") || n.equals("end_rod") ? "chorus_plant" : null;
		else if (level == Level.NETHER) {
			from = n.contains("crimson") ? "crimson_stem" : n.contains("warped") ? "warped_stem" : n.contains("nether_brick") ? "netherrack" : n.contains("quartz") ? "nether_quartz_ore"
				: n.contains("blackstone") ? "blackstone" : n.contains("basalt") ? "basalt" : n.startsWith("soul_") ? "soul_sand" : null;
			if (n.contains("nether_brick") || n.contains("quartz")) each *= 4;
			if (from != null && from.endsWith("_stem")) each = wood(n);
		} else {
			String bare = n.replaceFirst("^stripped_", "");
			for (var c : choices) if (c.kind() == JabbaJob.Kind.CHOP && bare.startsWith(name(c).replace("log", ""))) return new Source(c, level, wood(n));
			if (n.matches("chest|barrel|crafting_table|bookshelf|chiseled_bookshelf|composter|lectern|loom|ladder")) {
				from = "oak_log";
				each = 2;
			} else if (n.contains("copper")) {
				from = "copper_ore";
				each = n.endsWith("copper_block") ? 3 : 1;
			} else if (n.matches("(raw_)?(iron|gold|coal|lapis|redstone)_block")) {
				from = n.replace("raw_", "").replace("block", "ore");
				each = n.matches("(lapis|redstone)_block") ? 2 : 9;
			} else if (n.matches("iron_.*|.*anvil|hopper|.*rail|cauldron|.*piston")) {
				from = "iron_ore";
				each = n.endsWith("anvil") ? 31 : n.equals("iron_bars") ? 0.4 : n.endsWith("rail") ? 0.4 : n.endsWith("piston") ? 1 : 5;
			} else if (n.contains("deepslate")) from = "deepslate";
			else if (n.contains("tuff")) from = "tuff";
			else if (n.contains("granite")) from = "granite";
			else if (n.contains("diorite")) from = "diorite";
			else if (n.contains("andesite")) from = "andesite";
			else if (n.contains("red_sandstone")) {
				from = "red_sand";
				each *= 4;
			} else if (n.contains("sandstone")) from = "sandstone";
			else if (n.contains("cobblestone") || n.contains("stone_brick") || n.matches("(smooth_)?stone.*|furnace|dispenser|dropper|observer")) from = "stone";
			else if (n.endsWith("glass") || n.endsWith("glass_pane") || n.contains("_concrete")) {
				from = "sand";
				each = n.endsWith("pane") ? 0.4 : n.contains("concrete") ? 0.5 : 1;
			} else if (n.matches("bricks|brick_.*|flower_pot|decorated_pot")) from = "clay";
			else if (n.contains("terracotta")) from = "terracotta";
			else if (n.contains("mud")) from = "mud";
			else if (n.matches("grass_block|coarse_dirt|rooted_dirt")) from = "dirt";
		}
		for (var c : choices) if (name(c).equals(from)) return new Source(c, level, each);
		return null;
	}

	/** Logs in a thing made of wood. */
	private static double wood(String n) {
		return n.matches(".*_(log|wood|stem|hyphae)") ? 1 : n.endsWith("_slab") ? 0.125 : n.matches(".*_(stairs|fence|door|trapdoor|fence_gate)") ? 0.5 : 0.25;
	}

	/** Seconds he needs to craft one, or to find what he can't mine. Nothing for what he just breaks. */
	public static int seconds(Item item) {
		String name = BuiltInRegistries.ITEM.getKey(item).getPath();
		Source source = source(item);
		if (source != null && (name(source.choice).equals(name) || name.equals("cobblestone") || name.equals("cobbled_deepslate"))) return 0;
		int seconds = switch (item.components().getOrDefault(DataComponents.RARITY, Rarity.COMMON)) {
			case COMMON -> source != null ? 4 : 12;
			case UNCOMMON -> 120;
			case RARE -> 480;
			case EPIC -> 960;
		};
		if (name.contains("netherite") || name.contains("ancient_debris")) seconds = Math.max(seconds, 960);
		else if (name.contains("diamond") || name.contains("shulker")) seconds = Math.max(seconds, 160);
		else if (name.contains("emerald") || name.contains("gold") || name.contains("ender")) seconds = Math.max(seconds, 40);
		if (name.matches("(netherite|diamond|emerald|gold|iron|lapis|redstone|coal|copper)_block")) seconds = Math.max(seconds, 40) * 3;
		return Math.min(seconds, LONGEST);
	}

	/** The most he brings at once: what fits in his pack, with an hour of crafting and 256 blocks to break, or 1024 leaves. */
	public static int most(Item item) {
		Source source = source(item);
		int most = Math.min(Math.min(256, item.getDefaultMaxStackSize() * Jabba.STORAGE), LONGEST / Math.max(1, seconds(item)));
		return source == null ? most : Math.max(1, Math.min(most, (int) ((name(source.choice).endsWith("_leaves") ? LEAVES : MINED) / source.each)));
	}
}
