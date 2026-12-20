package dev.jolly.entity;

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

	/** The game's own blocks, without tools, weapons, armor, food, seeds and the like. */
	public static List<Item> items() {
		if (items == null) items = BuiltInRegistries.ITEM.stream().filter(i -> {
			var id = BuiltInRegistries.ITEM.getKey(i);
			String name = id.getPath();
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

	private static final Pattern PLANT = Pattern.compile(".*_(leaves|sapling|propagule|roots|fungus)");
	private static final List<JabbaJob.Choice> NETHER_BLOCKS = List.of(
		abroad(Blocks.NETHERRACK, null), abroad(Blocks.NETHER_QUARTZ_ORE, null), abroad(Blocks.NETHER_GOLD_ORE, null), abroad(Blocks.GLOWSTONE, null), abroad(Blocks.MAGMA_BLOCK, null),
		abroad(Blocks.SOUL_SAND, Biomes.SOUL_SAND_VALLEY), abroad(Blocks.SOUL_SOIL, Biomes.SOUL_SAND_VALLEY), abroad(Blocks.BASALT, Biomes.BASALT_DELTAS), abroad(Blocks.BLACKSTONE, Biomes.BASALT_DELTAS),
		abroad(Blocks.CRIMSON_STEM, Biomes.CRIMSON_FOREST), abroad(Blocks.CRIMSON_NYLIUM, Biomes.CRIMSON_FOREST), abroad(Blocks.NETHER_WART_BLOCK, Biomes.CRIMSON_FOREST), abroad(Blocks.SHROOMLIGHT, Biomes.CRIMSON_FOREST),
		abroad(Blocks.WARPED_STEM, Biomes.WARPED_FOREST), abroad(Blocks.WARPED_NYLIUM, Biomes.WARPED_FOREST), abroad(Blocks.WARPED_WART_BLOCK, Biomes.WARPED_FOREST)),
		END_BLOCKS = List.of(abroad(Blocks.END_STONE, null), abroad(Blocks.CHORUS_PLANT, Biomes.END_HIGHLANDS));

	private static JabbaJob.Choice abroad(Block block, @Nullable ResourceKey<Biome> land) {
		return new JabbaJob.Choice(JabbaJob.Kind.MINE, block, s -> s.is(block), 0, land == null ? null : b -> b.is(land));
	}

	private static String name(JabbaJob.Choice choice) {
		return BuiltInRegistries.BLOCK.getKey(choice.icon()).getPath();
	}

	/** What he breaks to get or craft an item. Null for what grows, is sheared or dyed and so on: that only takes him time. */
	public static @Nullable Source source(Item item) {
		var id = BuiltInRegistries.ITEM.getKey(item);
		if (!id.getNamespace().equals("minecraft")) return null;
		String n = id.getPath();
		var level = end(item) ? Level.END : nether(item) ? Level.NETHER : Level.OVERWORLD;
		var choices = level == Level.END ? END_BLOCKS : level == Level.NETHER ? NETHER_BLOCKS : JabbaJob.CHOICES;
		for (var c : choices) if (name(c).equals(n)) return new Source(c, level, 1);
		if (PLANT.matcher(n).matches()) return null;
		String from = null;
		double each = n.endsWith("_slab") ? 0.5 : 1;
		if (level == Level.END) from = n.startsWith("end_stone") ? "end_stone" : n.startsWith("purpur") ? "chorus_plant" : null;
		else if (level == Level.NETHER) {
			from = n.contains("crimson") ? "crimson_stem" : n.contains("warped") ? "warped_stem" : n.contains("nether_brick") ? "netherrack" : n.contains("quartz") ? "nether_quartz_ore"
				: n.contains("blackstone") ? "blackstone" : n.contains("basalt") ? "basalt" : null;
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

	/** The most he brings at once: what fits in his pack, with an hour of crafting and 256 blocks to break. */
	public static int most(Item item) {
		Source source = source(item);
		int most = Math.min(Math.min(256, item.getDefaultMaxStackSize() * Jabba.STORAGE), LONGEST / Math.max(1, seconds(item)));
		return source == null ? most : Math.max(1, Math.min(most, (int) (MINED / source.each)));
	}
}
