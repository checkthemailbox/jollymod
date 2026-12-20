package dev.jolly.feature;

import dev.jolly.JollyMod;
import dev.jolly.mixin.ItemFrameAccessor;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The gas station store: goods on display in glow item frames along the aisles. Left-click one to buy it with emeralds
 * (it says no if you don't have enough); look at one to see its price. The same goods Jabba sells at the counter.
 */
public final class Shop {
	private Shop() {}

	/** What the store sells: an item id (jollymod's own unless it has a namespace), its price in emeralds, how many you get. */
	public record Good(String id, int price, int count) {
		public Item item() {
			Item item = BuiltInRegistries.ITEM.getValue(id.contains(":") ? net.minecraft.resources.Identifier.parse(id) : JollyMod.id(id));
			return item;
		}
	}

	public static final List<Good> GOODS = List.of(
		new Good("candy_cane", 1, 4), new Good("peppermint", 1, 4), new Good("gumdrop", 1, 4), new Good("gingerbread_cookie", 1, 3),
		new Good("hot_cocoa", 1, 2), new Good("hot_coffee", 1, 2), new Good("star_cookie", 2, 1), new Good("golden_walnut", 3, 1),
		new Good("green_apple", 1, 2), new Good("minecraft:coal", 1, 8));

	/** On the item in a store frame: which good it is (an index in GOODS), and its price and count, for the client's price tag. */
	public static final String KEY = "jolly_shop", PRICE = "jolly_price", COUNT = "jolly_count";
	private static final Map<UUID, Long> lastBuy = new HashMap<>();

	public static void init() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!(entity instanceof ItemFrame frame) || good(frame.getItem()) == null) return InteractionResult.PASS;
			if (player.isCreative() && player.isShiftKeyDown()) return InteractionResult.PASS; // creative + sneak: take the frame down
			if (player instanceof ServerPlayer sp) buy(sp, frame);
			return InteractionResult.SUCCESS;
		});
	}

	/** The good this store frame item stands for, or null if it isn't one. */
	public static @Nullable Good good(ItemStack display) {
		CustomData data = display.get(DataComponents.CUSTOM_DATA);
		if (data == null) return null;
		CompoundTag tag = data.copyTag();
		if (!tag.contains(KEY)) return null;
		int i = tag.getIntOr(KEY, -1);
		return i >= 0 && i < GOODS.size() ? GOODS.get(i) : null;
	}

	/** How many emeralds the player carries. */
	public static int emeralds(Player player) {
		var inv = player.getInventory();
		int n = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.EMERALD)) n += inv.getItem(i).getCount();
		return n;
	}

	private static void buy(ServerPlayer player, ItemFrame frame) {
		long now = player.level().getGameTime();
		Long last = lastBuy.get(player.getUUID());
		if (last != null && now - last < 4) return; // one buy per click
		lastBuy.put(player.getUUID(), now);
		Good g = good(frame.getItem());
		if (g == null || g.item() == Items.AIR) return;
		String name = new ItemStack(g.item()).getHoverName().getString();
		int have = emeralds(player);
		if (have < g.price() && !player.isCreative()) {
			player.sendOverlayMessage(Component.literal("Not enough emeralds: " + name + " costs " + price(g.price()) + ", you have " + have).withStyle(ChatFormatting.RED));
			player.level().playSound(null, frame.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.6F, 1.2F);
			return;
		}
		if (!player.isCreative()) {
			var inv = player.getInventory();
			int left = g.price();
			for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
				ItemStack s = inv.getItem(i);
				if (!s.is(Items.EMERALD)) continue;
				int take = Math.min(left, s.getCount());
				s.shrink(take);
				left -= take;
			}
		}
		ItemStack bought = new ItemStack(g.item(), g.count());
		if (!player.getInventory().add(bought)) player.spawnAtLocation(player.level(), bought);
		player.level().playSound(null, frame.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.4F);
		player.sendOverlayMessage(Component.literal("Bought " + g.count() + "× " + name + " for " + price(g.price())).withStyle(ChatFormatting.GREEN));
	}

	public static String price(int emeralds) {
		return emeralds + (emeralds == 1 ? " emerald" : " emeralds");
	}

	/** Puts a good on display: a fixed glow item frame at pos, on the block behind it, facing the way given. */
	public static void display(ServerLevel level, BlockPos pos, Direction facing, int good) {
		Good g = GOODS.get(good);
		if (g.item() == Items.AIR) return;
		ItemStack shown = new ItemStack(g.item());
		String name = shown.getHoverName().getString();
		shown.set(DataComponents.CUSTOM_NAME, Component.literal(name + (g.count() > 1 ? " ×" + g.count() : "") + " · " + price(g.price()))
			.withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GREEN)));
		CustomData.update(DataComponents.CUSTOM_DATA, shown, tag -> {
			tag.putInt(KEY, good);
			tag.putInt(PRICE, g.price());
			tag.putInt(COUNT, g.count());
		});
		GlowItemFrame frame = new GlowItemFrame(level, pos, facing);
		((ItemFrameAccessor) frame).jolly$setFixed(true);
		frame.setItem(shown, false);
		level.addFreshEntity(frame);
	}
}
