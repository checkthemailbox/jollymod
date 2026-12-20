package dev.jolly.entity;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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
	private static final int LONGEST = 600;
	private static List<Item> items;

	public static List<Item> items() {
		if (items == null) items = BuiltInRegistries.ITEM.stream().filter(i -> !NEVER.matcher(BuiltInRegistries.ITEM.getKey(i).getPath()).matches()).toList();
		return items;
	}

	static boolean never(String name) {
		return NEVER.matcher(name).matches();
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
