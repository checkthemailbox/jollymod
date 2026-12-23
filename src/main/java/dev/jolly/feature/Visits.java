package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.block.PresentBlock;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Whoever sleeps near a Christmas tree gets a visit, once a night: Santa, or very rarely somebody else. The sleeper watches it
 * (dev.jolly.client.Visit), the night waits for it to end, and then the presents are really there.
 */
public final class Visits {
	private Visits() {}

	/** How far the tree may be from the bed, and how often it is not Santa. */
	private static final int REACH = 8;
	private static final float OTHER = 0.05F;
	/** Ticks in which the sleeper's eyes close before it begins. */
	public static final int EYES = 40;

	/** until: the server's tick at which it is over. */
	private record Visit(Clip clip, BlockPos tree, Direction side, int until) {}

	private static final Map<UUID, Visit> visits = new HashMap<>();
	/** The last night each player had a visit. */
	private static final Map<UUID, Long> nights = new HashMap<>();
	/** For the tests: who comes next, if not left to chance. */
	public static @Nullable String next;

	public static void init() {
		EntitySleepEvents.START_SLEEPING.register((e, bed) -> {
			if (e instanceof ServerPlayer p) begin(p, bed);
		});
		EntitySleepEvents.ALLOW_RESETTING_TIME.register(p -> !visits.containsKey(p.getUUID())); // the night is not over before the visitors are gone
		ServerTickEvents.END_SERVER_TICK.register(server -> visits.entrySet().removeIf(e -> {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			Visit v = e.getValue();
			boolean over = server.getTickCount() >= v.until;
			if (p == null || !p.isSleeping()) return true; // who gets up too early gets nothing, but can lie down again
			if (!over) return false;
			nights.put(e.getKey(), night(p));
			presents(p.level(), v);
			return true;
		}));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> visits.remove(handler.player.getUUID()));
	}

	/** Whether a player had a visit in a night (Christmas counts them): Santa need not come twice. */
	static boolean came(ServerPlayer p, long night) {
		return nights.getOrDefault(p.getUUID(), -1L) == night;
	}

	private static long night(ServerPlayer p) {
		return p.level().getOverworldClockTime() / 24000;
	}

	private static void begin(ServerPlayer p, BlockPos bed) {
		ServerLevel level = p.level();
		if (!ServerPlayNetworking.canSend(p, Net.VisitS2C.TYPE) || came(p, night(p))) return;
		BlockPos tree = BlockPos.betweenClosedStream(bed.offset(-REACH, -4, -REACH), bed.offset(REACH, 4, REACH)).filter(b -> level.getBlockState(b).is(JollyRegistry.CHRISTMAS_TREE))
			.map(BlockPos::immutable).min(java.util.Comparator.comparingDouble(b -> b.distSqr(bed))).orElse(null);
		if (tree == null) return;
		Direction side = null;
		int best = 0;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			int room = room(level, tree, d);
			if (room > 0 && level.getBlockState(tree).getValue(dev.jolly.block.PropBlock.FACING) == d) room += 4;
			if (room > best) {
				best = room;
				side = d;
			}
		}
		if (side == null) {
			p.sendOverlayMessage(Component.literal("The Christmas tree needs some room in front of it for visitors."));
			return;
		}
		Clip clip = Clip.of(next != null ? next : level.getRandom().nextFloat() < OTHER ? "visit_herobrine" : "visit_santa");
		visits.put(p.getUUID(), new Visit(clip, tree, side, level.getServer().getTickCount() + EYES + Math.round(clip.seconds * 20)));
		ServerPlayNetworking.send(p, new Net.VisitS2C(clip.name, tree, side.get2DDataValue()));
	}

	/** A place in the visit's own space: the tree at 0, 0, 0 and the visitor in front of it, at z above 0. */
	private static BlockPos at(BlockPos tree, Direction side, int x, int y, int z) {
		return tree.offset(x * side.getStepZ() + z * side.getStepX(), y, -x * side.getStepX() + z * side.getStepZ());
	}

	/** How much room there is on one side of the tree; 0 if nobody could stand there. */
	private static int room(ServerLevel level, BlockPos tree, Direction side) {
		int free = 0;
		for (int x = -2; x <= 2; x++) for (int z = 1; z <= 4; z++) for (int y = 0; y < 3; y++) {
			BlockPos b = at(tree, side, x, y, z);
			boolean open = level.getBlockState(b).getCollisionShape(level, b).max(Direction.Axis.Y) < 0.3; // a carpet is fine
			if (open) free++;
			else if (Math.abs(x) < 2 && z < 3 && y < 2) return 0;
		}
		return free;
	}

	/** Puts down what the visitor left, each where it lay or as near to that as there is room. */
	private static void presents(ServerLevel level, Visit v) {
		if (!level.getBlockState(v.tree).is(JollyRegistry.CHRISTMAS_TREE)) return;
		boolean other = v.clip.name.equals("visit_herobrine");
		Block[] all = other ? new Block[] {JollyRegistry.RED_PRESENT} : new Block[] {JollyRegistry.RED_PRESENT, JollyRegistry.GREEN_PRESENT, JollyRegistry.BLUE_PRESENT};
		int[][] places = {{0, 1}, {1, 1}, {-1, 1}, {0, 2}, {1, 2}, {-1, 2}, {1, 0}, {-1, 0}};
		int next = 0;
		for (Block one : all) {
			BlockState present = one.defaultBlockState().setValue(PresentBlock.RARE, other);
			boolean put = false;
			while (!put && next < places.length) {
				BlockPos b = at(v.tree, v.side, places[next][0], 0, places[next++][1]);
				put = (level.getBlockState(b).canBeReplaced() || level.getBlockState(b).is(net.minecraft.tags.BlockTags.WOOL_CARPETS)) && level.getBlockState(b.below()).isFaceSturdy(level, b.below(), Direction.UP) && level.setBlock(b, present, Block.UPDATE_ALL);
			}
			if (!put) Block.popResource(level, v.tree, other ? Christmas.rareGift(level.getRandom()) : new ItemStack(one));
		}
	}
}
