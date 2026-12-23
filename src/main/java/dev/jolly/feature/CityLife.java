package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.net.Net;
import dev.jolly.world.Calora;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What there is to do in Calora besides driving about: jobs (Jobs), flats of one's own (Homes) and heists (Heists), and the City Life app that starts them. */
public final class CityLife {
	private CityLife() {}

	public static final int REFRESH = 0, JOB = 1, STOP = 2, BUY = 3, ROUTE = 4, HEIST = 5;
	/** Where a player only wants to be shown the way to. */
	private static final Map<UUID, BlockPos> routes = new HashMap<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.CityLifeC2S.TYPE, (p, c) -> act(c.player(), p.action(), p.what()));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!City.in(level) || player.isSpectator()) return InteractionResult.PASS;
			if (level.getBlockState(hit.getBlockPos()).is(JollyRegistry.HEIST_BOARD)) {
				if (player instanceof ServerPlayer p) show(p, true);
				return InteractionResult.SUCCESS;
			}
			return player instanceof ServerPlayer p && Heists.touch(p, hit.getBlockPos()) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> stop(handler.player));
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
			Heists.closeAll(s);
			Jobs.clear();
			routes.clear();
		});
	}

	public static @Nullable BlockPos goal(ServerPlayer p) {
		BlockPos at = Heists.goal(p);
		if (at == null) at = Jobs.goal(p);
		return at != null ? at : routes.get(p.getUUID());
	}

	private static void act(ServerPlayer p, int action, String what) {
		if (!City.in(p.level())) return;
		switch (action) {
			case JOB -> {
				stop(p);
				Jobs.start(p, what);
			}
			case STOP -> stop(p);
			case BUY -> Homes.buy(p, what);
			case ROUTE -> {
				BlockPos at = Homes.door(p, what);
				if (at != null) routes.put(p.getUUID(), at);
			}
			case HEIST -> {
				stop(p);
				Heists.start(p, what);
			}
			default -> {}
		}
		show(p, false);
	}

	/** Gives up whatever a player is doing. */
	static void stop(ServerPlayer p) {
		Jobs.stop(p);
		Heists.close(p);
		routes.remove(p.getUUID());
	}

	/** Knocked out or caught: the loot is gone too. */
	static void caught(ServerPlayer p) {
		stop(p);
		p.getInventory().clearOrCountMatchingItems(s -> s.is(JollyRegistry.LOOT_BAG), false, Integer.MAX_VALUE, p.inventoryMenu.getCraftSlots());
	}

	static void tick(ServerLevel level, ServerPlayer p) {
		int now = level.getServer().getTickCount();
		if (now % 20 == 0) Homes.tick(level, p);
		Jobs.tick(level, p);
		Heists.tick(level, p);
		BlockPos goal = goal(p);
		if (goal == null) return;
		if (goal.equals(routes.get(p.getUUID())) && goal.closerToCenterThan(p.position(), 6)) routes.remove(p.getUUID());
		if (now % 8 == 0 && goal.closerToCenterThan(p.position(), 90)) for (int i = 0; i < 9; i++) // a column of light
			level.sendParticles(p, i < 2 ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.END_ROD, true, false, goal.getX() + 0.5, goal.getY() + 0.4 + i * 1.1, goal.getZ() + 0.5, 1, i < 2 ? 0.6 : 0.05, 0.2, i < 2 ? 0.6 : 0.05, 0);
	}

	/** Sends the app what it shows. */
	static void show(ServerPlayer p, boolean open) {
		if (!ServerPlayNetworking.canSend(p, Net.CityLifeS2C.TYPE)) return;
		List<Net.CityLine> lines = new ArrayList<>(Jobs.lines());
		lines.addAll(Homes.lines(p));
		lines.addAll(Heists.lines(p));
		String task = Heists.goal(p) != null || Heists.on(p) ? Heists.task(p) : Jobs.task(p);
		ServerPlayNetworking.send(p, new Net.CityLifeS2C(task == null ? "" : task, Shop.emeralds(p), lines, open));
	}

	// ---------- what all of them need ----------

	public static boolean pay(ServerPlayer p, int emeralds) {
		if (p.hasInfiniteMaterials()) return true;
		if (Shop.emeralds(p) < emeralds) {
			p.sendOverlayMessage(Component.literal("That costs " + emeralds + " emeralds"));
			return false;
		}
		p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.EMERALD), false, emeralds, p.inventoryMenu.getCraftSlots());
		return true;
	}

	static void earn(ServerPlayer p, int emeralds) {
		for (int left = emeralds; left > 0; left -= 64) Guns.give(p, new ItemStack(Items.EMERALD, Math.min(64, left)));
		sound(p, JollyRegistry.fx("order_ding"));
	}

	static void sound(ServerPlayer p, SoundEvent sound) {
		p.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, 1, 1);
	}

	/** "230 m  0:45" */
	static String way(ServerPlayer p, BlockPos to, long ticks) {
		long s = Math.max(0, ticks / 20);
		return Math.round(Math.hypot(to.getX() + 0.5 - p.getX(), to.getZ() + 0.5 - p.getZ())) + " m" + (ticks < 0 ? "" : String.format("  %d:%02d", s / 60, s % 60));
	}

	/** The cells of the city from near to far, up to so many away. */
	static List<int[]> cells(BlockPos from, int far) {
		int i = Math.floorDiv(from.getX(), Calora.CELL), j = Math.floorDiv(from.getZ(), Calora.CELL);
		List<int[]> out = new ArrayList<>();
		for (int a = -far; a <= far; a++) for (int b = -far; b <= far; b++) out.add(new int[] {i + a, j + b, a * a + b * b});
		out.sort(java.util.Comparator.comparingInt(c -> c[2]));
		return out;
	}

	// ---------- for the tests ----------

	/** The vault's door of the heist a player is on, or null. */
	public static @Nullable BlockPos vault(ServerPlayer p) {
		return Heists.vault(p);
	}

	public static void knock(ServerPlayer p, BlockPos at) {
		Heists.touch(p, at);
	}

	public static dev.jolly.entity.@Nullable Motorist customer(ServerPlayer p) {
		return Jobs.customer(p);
	}
}
