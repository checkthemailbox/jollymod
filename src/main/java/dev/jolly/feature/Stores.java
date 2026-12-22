package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Motorist;
import dev.jolly.mixin.ItemFrameAccessor;
import dev.jolly.world.Calora;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The stores of Calora, in the gas stations and the gun shops: goods on the shelves, a clerk behind the counter who sells them,
 * customers, and a till. Whoever points a gun at the clerk gets what is in it, bit by bit, while the alarm brings the police.
 */
public final class Stores {
	private Stores() {}

	/** Ticks of being aimed at until the till is empty, until it is full again, and until a new clerk comes. */
	private static final int EMPTYING = 160, REFILL = 12000, HIRING = 3600;

	private static final class Till {
		long fullAt, clerkAt, aimedAt;
		int done;
		boolean alarm;
		@Nullable UUID robber;
	}

	private static final Map<BlockPos, Till> tills = new HashMap<>();

	private static Till till(Calora.Store store) {
		return tills.computeIfAbsent(store.clerk(), at -> new Till());
	}

	static void clear() {
		tills.clear();
	}

	// ---------- a store that is open ----------

	/** Opens the stores around a player, and calls the police when a robber walks off. */
	static void tick(ServerLevel level, ServerPlayer p) {
		Calora land = Calora.of(level);
		if (land == null) return;
		int i = Math.floorDiv(p.getBlockX(), Calora.CELL), j = Math.floorDiv(p.getBlockZ(), Calora.CELL);
		for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
			Calora.Store store = land.store(i + a, j + b);
			if (store == null || store.clerk().distSqr(p.blockPosition()) > 64 * 64) continue;
			if (ready(level, store.inside())) open(level, land, store, p);
		}
	}

	/** Whether all of a building is loaded, with whoever is in it. */
	static boolean ready(ServerLevel level, net.minecraft.world.phys.AABB inside) {
		return ChunkPos.rangeClosed(ChunkPos.containing(BlockPos.containing(inside.getMinPosition())), ChunkPos.containing(BlockPos.containing(inside.getMaxPosition())))
			.allMatch(c -> level.isPositionEntityTicking(c.getWorldPosition()) && level.areEntitiesLoaded(c.pack()));
	}

	private static void open(ServerLevel level, Calora land, Calora.Store store, ServerPlayer p) {
		long now = level.getGameTime();
		Till till = till(store);
		if (level.getBlockState(store.counter()).isAir()) land.furnish(level, store); // from before there was anything in them
		if (level.getEntitiesOfClass(ItemFrame.class, store.inside()).isEmpty()) shelves(level, store);
		List<Motorist> here = level.getEntitiesOfClass(Motorist.class, store.inside(), m -> m.isAlive() && !m.isPolice());
		if (here.stream().noneMatch(Motorist::isClerk) && now >= till.clerkAt) {
			Motorist m = City.person(level, store.clerk(), Motorist.CLERK);
			if (m != null) m.post = store.clerk();
			till.done = 0;
			till.robber = null;
		}
		boolean quiet = now >= till.fullAt && till.robber == null && store.zone() == Calora.Zone.GAS;
		if (quiet && here.stream().filter(m -> !m.isClerk()).count() < 3 && level.getRandom().nextInt(4) == 0 && !store.inside().inflate(8).contains(p.position())) {
			Motorist m = City.person(level, BlockPos.containing(store.spots().get(level.getRandom().nextInt(store.spots().size()))), Motorist.anyone(level.getRandom()));
			if (m != null) m.shop = store;
		}
		if (till.robber != null && !till.alarm && now - till.aimedAt > 50) alarm(level, store, till);
	}

	private static void shelves(ServerLevel level, Calora.Store store) {
		if (store.zone() == Calora.Zone.GAS) {
			int n = 0;
			for (Calora.Shelf shelf : store.shelves()) Shop.display(level, shelf.at(), shelf.facing(), n++ * 7 % Shop.GOODS.size());
			return;
		}
		Guns.Gun[] guns = Guns.Gun.values();
		for (int n = 0; n < store.shelves().size(); n++) {
			ItemFrame frame = new ItemFrame(level, store.shelves().get(n).at(), store.shelves().get(n).facing());
			((ItemFrameAccessor) frame).jolly$setFixed(true);
			frame.setItem(new ItemStack(guns[n % guns.length].item), false);
			level.addFreshEntity(frame);
		}
	}

	// ---------- buying ----------

	/** What the clerk of a gas station sells: what is on the shelves, and a hot meal. */
	private static List<Guns.Good> goods() {
		List<Guns.Good> out = new ArrayList<>();
		for (Shop.Good g : Shop.GOODS) if (g.item() != Items.AIR) out.add(new Guns.Good(new ItemStack(g.item(), g.count()), g.price()));
		for (Item item : new Item[] {Items.BREAD, Items.COOKED_BEEF, Items.GOLDEN_APPLE}) out.add(new Guns.Good(new ItemStack(item, item == Items.GOLDEN_APPLE ? 1 : 3), item == Items.GOLDEN_APPLE ? 8 : item == Items.BREAD ? 1 : 2));
		return out;
	}

	/** Somebody without a gun in their hand talks to a clerk. */
	public static void talk(ServerPlayer p, Motorist clerk) {
		if (clerk.afraid() || !(clerk.level() instanceof ServerLevel level)) return;
		Calora.Store store = at(level, clerk);
		if (store == null) return;
		Guns.sell(p, store.zone() == Calora.Zone.GUNS ? "Gun shop" : "Jolly Gas", store.zone() == Calora.Zone.GUNS ? Guns.goods() : goods(), who -> clerk.isAlive() && !clerk.afraid() && who.distanceToSqr(clerk) < 49);
	}

	private static Calora.@Nullable Store at(ServerLevel level, Motorist clerk) {
		Calora land = Calora.of(level);
		if (land == null || clerk.post == null) return null;
		return land.store(Math.floorDiv(clerk.post.getX(), Calora.CELL), Math.floorDiv(clerk.post.getZ(), Calora.CELL));
	}

	// ---------- robbing ----------

	/** A player has aimed at a clerk for so many ticks more. */
	static void rob(ServerPlayer p, Motorist clerk, int ticks) {
		if (!(clerk.level() instanceof ServerLevel level) || at(level, clerk) == null) return;
		Calora.Store store = at(level, clerk);
		long now = level.getGameTime();
		Till till = till(store);
		if (clerk.prey != null) return; // that one shoots back
		clerk.handsUp(p);
		if (now < till.fullAt) {
			if (till.robber == null) p.sendOverlayMessage(Component.literal("The till is empty"));
			return;
		}
		if (till.robber == null) {
			till.robber = p.getUUID();
			till.done = 0;
			till.alarm = false;
			if (store.zone() == Calora.Zone.GUNS && level.getRandom().nextInt(5) < 2) { // not everybody who sells guns gives up
				clerk.calmDown();
				clerk.prey = p;
				clerk.chase = 20 * 60;
				clerk.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Guns.Gun.SHOTGUN.item));
				clerk.angry();
				till.aimedAt = now;
				alarm(level, store, till);
				return;
			}
		} else if (!till.robber.equals(p.getUUID())) return;
		till.aimedAt = now;
		int before = till.done;
		till.done = Math.min(EMPTYING, till.done + ticks);
		p.sendOverlayMessage(Component.literal("Emptying the till  " + "■".repeat(till.done * 10 / EMPTYING) + "□".repeat(10 - till.done * 10 / EMPTYING)));
		if (till.done / 20 > before / 20) { // a handful over the counter
			ItemEntity cash = new ItemEntity(level, clerk.getX(), clerk.getY() + 1.4, clerk.getZ(), new ItemStack(Items.EMERALD, (store.zone() == Calora.Zone.GUNS ? 3 : 2) + level.getRandom().nextInt(2)));
			Vec3 to = p.position().subtract(clerk.position());
			cash.setDeltaMovement(to.scale(0.09).add(0, 0.22, 0));
			cash.setPickUpDelay(12);
			level.addFreshEntity(cash);
			level.playSound(null, clerk.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 0.5F, 0.7F);
		}
		if (till.done < EMPTYING) return;
		p.sendOverlayMessage(Component.literal("That is all of it. The police are coming"));
		alarm(level, store, till);
	}

	private static void alarm(ServerLevel level, Calora.Store store, Till till) {
		till.alarm = true;
		till.fullAt = level.getGameTime() + REFILL;
		level.playSound(null, store.clerk(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3, 1.4F);
		if (till.robber != null && level.getServer().getPlayerList().getPlayer(till.robber) instanceof ServerPlayer p && p.level() == level) City.wanted(p, 6);
		till.robber = null;
	}

	/** A clerk has fallen: the till is open, and the store has nobody for a while. */
	static void clerkFell(ServerLevel level, Motorist clerk) {
		Calora.Store store = at(level, clerk);
		if (store == null) return;
		Till till = till(store);
		long now = level.getGameTime();
		if (now >= till.fullAt) clerk.spawnAtLocation(level, new ItemStack(Items.EMERALD, 8));
		till.clerkAt = now + HIRING;
		till.fullAt = now + REFILL;
		till.robber = null;
	}
}
