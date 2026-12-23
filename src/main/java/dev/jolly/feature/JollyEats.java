package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Elf;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** Jolly Eats: food ordered on the phone and paid for with ores (Ores). An elf comes running with the bag. */
public final class JollyEats {
	private JollyEats() {}

	/** A dish on the menu: what it is worth in Ores, and what is in the bag. */
	public record Meal(String name, String text, int worth, Supplier<List<ItemStack>> food) {}

	public static final List<Meal> MENU = List.of(
		new Meal("Steak and potatoes", "4 steaks, 4 baked potatoes", 8, () -> List.of(new ItemStack(Items.COOKED_BEEF, 4), new ItemStack(Items.BAKED_POTATO, 4))),
		new Meal("Chicken bucket", "8 cooked chicken", 8, () -> List.of(new ItemStack(Items.COOKED_CHICKEN, 8))),
		new Meal("Salmon box", "5 salmon, 3 dried kelp", 6, () -> List.of(new ItemStack(Items.COOKED_SALMON, 5), new ItemStack(Items.DRIED_KELP, 3))),
		new Meal("Pumpkin pies", "4 pumpkin pies", 5, () -> List.of(new ItemStack(Items.PUMPKIN_PIE, 4))),
		new Meal("Elf's sweet bag", "Candy canes, gumdrops, cocoa", 5, () -> List.of(good("candy_cane", 4), good("gumdrop", 4), good("gingerbread_cookie", 3), good("hot_cocoa", 2))),
		new Meal("Golden feast", "2 golden apples, 8 golden carrots", 48, () -> List.of(new ItemStack(Items.GOLDEN_APPLE, 2), new ItemStack(Items.GOLDEN_CARROT, 8))));

	private static ItemStack good(String name, int n) {
		return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(dev.jolly.JollyMod.id(name)), n);
	}

	/** Ticks until the elf sets off, and until it stops walking and simply is there. */
	private static final int COOKING = 20 * 12, WALK = 20 * 14;

	private static final class Order {
		final int meal;
		long at;
		@Nullable Elf elf;
		boolean brought;

		Order(int meal, long at) {
			this.meal = meal;
			this.at = at;
		}
	}

	private static final Map<UUID, Order> orders = new HashMap<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.EatsC2S.TYPE, (p, c) -> order(c.player(), p.meal(), p.ore()));
		ServerTickEvents.END_SERVER_TICK.register(server -> orders.entrySet().removeIf(e -> {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			return p == null || p.isAlive() && tick(p, e.getValue());
		}));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> settle(handler.player));
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> s.getPlayerList().getPlayers().forEach(JollyEats::settle));
	}

	/** Whoever leaves gets what they paid for at once. */
	private static void settle(ServerPlayer p) {
		Order order = orders.remove(p.getUUID());
		if (order == null) return;
		if (order.elf != null) order.elf.discard();
		if (!order.brought) Guns.give(p, bag(MENU.get(order.meal)));
	}

	private static ItemStack bag(Meal meal) {
		ItemStack bag = new ItemStack(JollyRegistry.JOLLY_EATS_BAG);
		bag.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(meal.food.get()));
		return bag;
	}

	private static void order(ServerPlayer p, int meal, String id) {
		Item ore = Ores.of(id);
		if (meal < 0 || meal >= MENU.size() || ore == null) return;
		if (orders.containsKey(p.getUUID())) {
			Christmas.notifyPhone(p, "Jolly Eats", "One order at a time", "Your elf is still on the way.");
			return;
		}
		if (!Ores.take(p, ore, Ores.price(ore, MENU.get(meal).worth))) return;
		orders.put(p.getUUID(), new Order(meal, p.level().getServer().getTickCount() + COOKING));
		p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(JollyRegistry.fx("order_ding")), SoundSource.PLAYERS, p.getX(), p.getY(), p.getZ(), 1, 1, 0));
		Christmas.notifyPhone(p, "Jolly Eats", "Order placed", MENU.get(meal).name + " is being packed.");
	}

	/** True once an order is over and done with. */
	private static boolean tick(ServerPlayer p, Order o) {
		int now = p.level().getServer().getTickCount();
		if (now < o.at) return false;
		ServerLevel level = p.level();
		if (o.brought) { // off it goes
			if (now < o.at + 50) return false;
			poof(level, o.elf);
			o.elf.discard();
			return true;
		}
		if (o.elf == null || o.elf.isRemoved() || o.elf.level() != level) {
			o.elf = JollyRegistry.ELF.create(level, EntitySpawnReason.EVENT);
			if (o.elf == null) return false;
			Vec3 from = place(level, p, 9, 15);
			o.elf.snapTo(from.x, from.y, from.z, 0, 0);
			o.elf.setItemInHand(InteractionHand.MAIN_HAND, bag(MENU.get(o.meal)));
			o.elf.setPermanentlyInvulnerable(true);
			o.elf.setCustomName(Component.literal("Jolly Eats"));
			level.addFreshEntity(o.elf);
			poof(level, o.elf);
			o.at = now;
			Christmas.notifyPhone(p, "Jolly Eats", "Your elf is here", "Look around, it is bringing " + MENU.get(o.meal).name + ".");
			return false;
		}
		if (o.elf.distanceToSqr(p) > 2.4 * 2.4) {
			if (now % 8 == 0) o.elf.getNavigation().moveTo(p, 1.5);
			if (now - o.at < WALK) return false;
			Vec3 to = place(level, p, 1, 2); // it cannot get there on foot
			o.elf.snapTo(to.x, to.y, to.z, 0, 0);
			poof(level, o.elf);
		}
		o.elf.getNavigation().stop();
		o.elf.getLookControl().setLookAt(p);
		o.elf.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		Guns.give(p, o.elf.getMainHandItem().copy());
		o.elf.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		o.elf.playSound(JollyRegistry.ELF_LAUGH, 1, 1);
		p.sendOverlayMessage(Component.literal("Enjoy your meal! Open the bag to get at it."));
		o.brought = true;
		o.at = now;
		return false;
	}

	private static void poof(ServerLevel level, net.minecraft.world.entity.Entity e) {
		level.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 0.7, e.getZ(), 14, 0.25, 0.4, 0.25, 0.02);
	}

	/** Somewhere to stand so far from a player, on about the same height; where they stand themself if there is nothing else. */
	static Vec3 place(ServerLevel level, ServerPlayer p, int near, int far) {
		var random = level.getRandom();
		for (int n = 0; n < 60; n++) {
			double a = random.nextDouble() * Math.PI * 2, d = near + random.nextDouble() * (far - near);
			BlockPos at = BlockPos.containing(p.getX() + Math.cos(a) * d, p.getY(), p.getZ() + Math.sin(a) * d);
			if (!level.isPositionEntityTicking(at)) continue;
			for (int h : new int[] {0, 1, -1, 2, -2, 3, -3, 4}) {
				BlockPos b = at.above(h);
				if (level.getBlockState(b.below()).isFaceSturdy(level, b.below(), net.minecraft.core.Direction.UP) && level.getBlockState(b).getCollisionShape(level, b).isEmpty()
					&& level.getBlockState(b.above()).getCollisionShape(level, b.above()).isEmpty() && level.getFluidState(b).isEmpty()) return Vec3.atBottomCenterOf(b);
			}
		}
		return p.position();
	}
}
