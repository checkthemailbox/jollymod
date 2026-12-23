package dev.jolly.feature;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ores as money, for Jolly Eats and the Jabba races: what each is worth, a lump of coal being one. */
public final class Ores {
	private Ores() {}

	private static final Map<Item, Integer> WORTH = new LinkedHashMap<>();

	static {
		for (Item i : new Item[] {Items.COAL, Items.RAW_COPPER, Items.COPPER_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI, Items.QUARTZ, Items.AMETHYST_SHARD, Items.COAL_ORE, Items.DEEPSLATE_COAL_ORE, Items.NETHER_QUARTZ_ORE}) WORTH.put(i, 1);
		for (Item i : new Item[] {Items.COPPER_ORE, Items.DEEPSLATE_COPPER_ORE, Items.RAW_IRON, Items.IRON_INGOT, Items.IRON_ORE, Items.DEEPSLATE_IRON_ORE, Items.REDSTONE_ORE, Items.DEEPSLATE_REDSTONE_ORE}) WORTH.put(i, 3);
		for (Item i : new Item[] {Items.RAW_GOLD, Items.GOLD_INGOT, Items.GOLD_ORE, Items.DEEPSLATE_GOLD_ORE, Items.NETHER_GOLD_ORE, Items.LAPIS_ORE, Items.DEEPSLATE_LAPIS_ORE}) WORTH.put(i, 4);
		for (Item i : new Item[] {Items.EMERALD, Items.EMERALD_ORE, Items.DEEPSLATE_EMERALD_ORE}) WORTH.put(i, 8);
		for (Item i : new Item[] {Items.DIAMOND, Items.DIAMOND_ORE, Items.DEEPSLATE_DIAMOND_ORE}) WORTH.put(i, 12);
		for (Item i : new Item[] {Items.NETHERITE_SCRAP, Items.ANCIENT_DEBRIS}) WORTH.put(i, 40);
	}

	/** How many of an ore something costs. */
	public static int price(Item ore, int worth) {
		return Math.ceilDiv(worth, WORTH.get(ore));
	}

	public static String id(Item ore) {
		return BuiltInRegistries.ITEM.getKey(ore).toString();
	}

	/** An ore by its id, or null if it is no ore. */
	public static @Nullable Item of(String id) {
		Identifier key = Identifier.tryParse(id);
		Item item = key == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(key);
		return WORTH.containsKey(item) ? item : null;
	}

	public static int count(Player p, Item ore) {
		return p.getInventory().countItem(ore);
	}

	/** Every kind of ore a player has with them. */
	public static List<Item> held(Player p) {
		return new ArrayList<>(WORTH.keySet()).stream().filter(i -> count(p, i) > 0).toList();
	}

	/** Takes so many from a player, or none if there are not enough. */
	static boolean take(ServerPlayer p, Item ore, int n) {
		if (n <= 0 || count(p, ore) < n) return false;
		p.getInventory().clearOrCountMatchingItems(s -> s.is(ore), false, n, p.inventoryMenu.getCraftSlots());
		return true;
	}

	static void give(ServerPlayer p, Item ore, int n) {
		int most = ore.getDefaultMaxStackSize();
		for (int left = n; left > 0; left -= most) Guns.give(p, new ItemStack(ore, Math.min(most, left)));
	}

	static String text(Item ore, int n) {
		return n + " " + new ItemStack(ore).getHoverName().getString();
	}
}
