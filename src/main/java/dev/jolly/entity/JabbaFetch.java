package dev.jolly.entity;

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
	private static final int LONGEST = 600;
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

	/** Seconds he needs for one. */
	public static int seconds(Item item) {
		String name = BuiltInRegistries.ITEM.getKey(item).getPath();
		Rarity rarity = item.components().getOrDefault(DataComponents.RARITY, Rarity.COMMON);
		int seconds = switch (rarity) {
			case COMMON -> 2;
			case UNCOMMON -> 30;
			case RARE -> 120;
			case EPIC -> 240;
		};
		if (name.contains("netherite") || name.contains("ancient_debris")) seconds = Math.max(seconds, 240);
		else if (name.contains("diamond") || name.contains("shulker")) seconds = Math.max(seconds, 40);
		else if (name.contains("emerald") || name.contains("gold") || name.contains("ender")) seconds = Math.max(seconds, 10);
		if (name.matches("(netherite|diamond|emerald|gold|iron|lapis|redstone|coal|copper)_block")) seconds *= 9;
		return Math.min(seconds, LONGEST);
	}

	/** The most he brings at once: what fits in his pack and in ten minutes. */
	public static int most(Item item) {
		return Math.min(Math.min(256, item.getDefaultMaxStackSize() * Jabba.STORAGE), LONGEST / seconds(item));
	}
}
