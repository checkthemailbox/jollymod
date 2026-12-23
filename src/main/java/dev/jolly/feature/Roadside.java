package dev.jolly.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.world.Calora;
import dev.jolly.world.Roads;
import dev.jolly.entity.JabbaWorker;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Jolly Gas stations and garages, now and then on flat land in new overworld chunks, far apart from each other.
 * <ul>
 * <li>A gas station: a pad with two pumps under a green canopy (fill up free at a pump, or ask the attendant), a little
 * store with a counter where Jabba the attendant sells candy, drinks and coal, and a big Jolly Gas sign.</li>
 * <li>A garage: a stone-brick workshop with a wide door, a marked bay where cars are worked on, a workbench and Jabba the
 * Mechanic, who fixes cars there.</li>
 * <li>A tuning shop: the same workshop in black with neon lights, and Jabba the Tuner in it. In Calora one stands beside every gas station.</li>
 * </ul>
 * They are built from blocks when their land is loaded, facing south (+z), the way out.
 */
public final class Roadside {
	private Roadside() {}

	public enum Kind {
		GAS_STATION("a Jolly Gas station", 260, 21, 17), GARAGE("a garage with a mechanic", 320, 15, 15), TUNING("a tuning shop", 320, 15, 15);

		final String what;
		/** About one new chunk in this many gets one (if its land is flat enough and none is near), or one in 40 times fewer along a road. */
		final int chunks;
		/** Its size in blocks, x by z. */
		public final int width, depth;

		Kind(String what, int chunks, int width, int depth) {
			this.what = what;
			this.chunks = chunks;
			this.width = width;
			this.depth = depth;
		}
	}

	/** No two of a kind closer than this. */
	private static final int SPACING = 400;
	private static final LinkedHashMap<Long, Kind> pending = new LinkedHashMap<>();
	/** How many were built since the server started, and the last one (for the game test). */
	public static int built;
	public static @Nullable BlockPos lastBuilt;

	public static void init() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
			if (!generated || level.dimension() != Level.OVERWORLD || !JollyMod.config.naturalCars) return;
			RandomSource random = level.getRandom();
			Roads roads = JollyMod.config.roads ? Roads.of(level) : null;
			// with roads they stand beside one. shortcut: they all face south, so only on the north side of roads that run east-west; turn Builder to have them everywhere
			int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
			if (roads != null && Math.floorDiv(Mth.floor(roads.centre(false, roads.nearest(false, x, z + 8), x)), 16) != z >> 4) return;
			for (Kind kind : Kind.values()) {
				if (random.nextInt(roads == null ? kind.chunks : kind.chunks / 40) != 0) continue;
				pending.put(chunk.getPos().pack(), kind);
				if (pending.size() > 64) pending.remove(pending.keySet().iterator().next());
				break;
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(Roadside::tick);
		// /jolly spawn gas_station | garage (ops only): builds one right in front of you (north of you), facing you
		net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((d, ctx, env) -> d.register(net.minecraft.commands.Commands.literal("jolly")
			.requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))
			.then(net.minecraft.commands.Commands.literal("spawn")
				.then(net.minecraft.commands.Commands.literal("gas_station").executes(c -> spawn(c.getSource(), Kind.GAS_STATION)))
				.then(net.minecraft.commands.Commands.literal("garage").executes(c -> spawn(c.getSource(), Kind.GARAGE)))
				.then(net.minecraft.commands.Commands.literal("tuning_shop").executes(c -> spawn(c.getSource(), Kind.TUNING)))
				.then(net.minecraft.commands.Commands.literal("mechanic").executes(c -> spawn(c.getSource(), Kind.GARAGE))))));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 3) radar(server);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> pending.clear());
	}

	private static void tick(MinecraftServer server) {
		if (pending.isEmpty() || server.getTickCount() % 20 != 7) return;
		ServerLevel level = server.overworld();
		for (var it = pending.entrySet().iterator(); it.hasNext(); ) {
			var e = it.next();
			ChunkPos chunk = ChunkPos.unpack(e.getKey());
			Kind kind = e.getValue();
			Roads roads = JollyMod.config.roads ? Roads.of(level) : null;
			BlockPos corner = new BlockPos(chunk.getMinBlockX(), 0, roads == null ? chunk.getMinBlockZ() : beside(roads, chunk.getMinBlockX(), chunk.getMinBlockZ() + 8, kind));
			// all its land must be there, and the chunk's entities (for the worker)
			if (!level.areEntitiesLoaded(e.getKey()) || !ready(level, corner, kind)) continue;
			it.remove();
			BlockPos at = site(level, corner, kind);
			// a crest or a pond there: a little further along the road
			for (int d = 1; roads != null && at == null && d <= 6; d++) {
				int x = chunk.getMinBlockX() + (d % 2 == 0 ? d : -d - 1) * 6;
				BlockPos next = new BlockPos(x, 0, beside(roads, x, chunk.getMinBlockZ() + 8, kind));
				if (ready(level, next, kind)) at = site(level, next, kind);
			}
			if (at != null && Sites.get(server).free(kind, at)) {
				build(level, at, kind);
				if (roads != null) forecourt(level, roads, at, kind);
			}
			return; // one a second at most: it's a lot of blocks
		}
	}

	/** The corner's z for one with its west side at x whose front is just north of the road near z. */
	private static int beside(Roads roads, int x, int z, Kind kind) {
		int road = roads.nearest(false, x, z);
		double edge = 1e9;
		for (int d = -1; d <= kind.width; d++) edge = Math.min(edge, roads.centre(false, road, x + d + 0.5));
		return Mth.floor(edge - Roads.HALF) - 3 - kind.depth;
	}

	/** Paves the ground from its front to the asphalt. */
	private static void forecourt(ServerLevel level, Roads roads, BlockPos corner, Kind kind) {
		Builder b = new Builder(level, corner);
		int road = roads.nearest(false, corner.getX(), corner.getZ() + kind.depth);
		for (int x = -1; x <= kind.width; x++) {
			int end = Mth.floor(roads.centre(false, road, corner.getX() + x + 0.5) - Roads.HALF) - corner.getZ();
			while (level.getBlockState(b.at(x, -1, end)).is(JollyRegistry.ASPHALT) || level.getBlockState(b.at(x, 0, end)).is(JollyRegistry.ASPHALT)) end--; // the road leans
			b.ground(x, kind.depth + 1, x, end, Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.GRAY).defaultBlockState());
			b.clear(x, kind.depth + 1, x, end, 10);
			b.sweep(x, kind.depth + 1, x, end);
		}
	}

	private static boolean ready(ServerLevel level, BlockPos corner, Kind kind) {
		for (int x = corner.getX() - 2; x < corner.getX() + kind.width + 18; x += 16)
			for (int z = corner.getZ() - 2; z < corner.getZ() + kind.depth + 18; z += 16)
				if (!dev.jolly.entity.JabbaTrips.ready(level, x, z)) return false;
		return true;
	}

	/** The corner of the garage nearest to a place in the overworld, or null if there is none yet. */
	static @Nullable BlockPos garage(MinecraftServer server, BlockPos from) {
		BlockPos middle = Sites.get(server).nearest(Kind.GARAGE, from);
		return middle == null ? null : middle.offset(-Kind.GARAGE.width / 2, 0, -Kind.GARAGE.depth / 2);
	}

	/** Tells every player where the nearest gas station and garage are, for the phone's Roadside app. */
	private static void radar(MinecraftServer server) {
		Sites sites = Sites.get(server);
		for (var p : server.getPlayerList().getPlayers()) {
			if (!net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p, dev.jolly.net.Net.RoadsideS2C.TYPE)) continue;
			boolean here = p.level().dimension() == Level.OVERWORLD;
			BlockPos gas = here ? sites.nearest(Kind.GAS_STATION, p.blockPosition()) : null, garage = here ? sites.nearest(Kind.GARAGE, p.blockPosition()) : null, tuning = here ? sites.nearest(Kind.TUNING, p.blockPosition()) : null;
			net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new dev.jolly.net.Net.RoadsideS2C(
				gas != null, gas == null ? 0 : gas.getX(), gas == null ? 0 : gas.getZ(), garage != null, garage == null ? 0 : garage.getX(), garage == null ? 0 : garage.getZ(),
				tuning != null, tuning == null ? 0 : tuning.getX(), tuning == null ? 0 : tuning.getZ()));
		}
	}

	/** Where it can stand: flat dry land (a few blocks up or down at most), or null. */
	private static @Nullable BlockPos site(ServerLevel level, BlockPos corner, Kind kind) {
		Roads roads = JollyMod.config.roads ? Roads.of(level) : null;
		double low = 1e9, high = -1e9;
		if (roads != null) {
			double x = corner.getX() + kind.width / 2.0, z = corner.getZ() + kind.depth / 2.0;
			if (Math.abs(roads.across(true, roads.nearest(true, x, z), x, z)) < kind.width / 2.0 + 14) return null; // not on the other road
			int road = roads.nearest(false, x, corner.getZ() + kind.depth);
			for (int d = 0; d <= kind.width; d++) {
				double y = roads.height(false, road, corner.getX() + d);
				low = Math.min(low, y);
				high = Math.max(high, y);
			}
			if (high - low > 1.6) return null; // too steep to drive in
		}
		int[] ys = new int[9];
		int n = 0;
		for (int dx = 0; dx <= 2; dx++) for (int dz = 0; dz <= 2; dz++) {
			int x = corner.getX() + dx * kind.width / 2, z = corner.getZ() + dz * kind.depth / 2;
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos below = new BlockPos(x, y - 1, z);
			BlockState ground = level.getBlockState(below);
			if (!level.getFluidState(below).isEmpty() || ground.is(BlockTags.ICE) || ground.is(BlockTags.LEAVES)) return null;
			ys[n++] = y;
		}
		java.util.Arrays.sort(ys);
		if (ys[8] - ys[0] > (roads == null ? 4 : 7)) return null;
		int y = roads == null ? ys[4] : (int) Math.round((low + high) / 2);
		return Math.abs(y - ys[4]) > 5 ? null : new BlockPos(corner.getX(), y, corner.getZ());
	}

	private static int spawn(net.minecraft.commands.CommandSourceStack src, Kind kind) {
		BlockPos at = BlockPos.containing(src.getPosition());
		// the front (south side) ends 2 blocks north of you, centred on you
		BlockPos corner = at.offset(-kind.width / 2, 0, -kind.depth - 2);
		build(src.getLevel(), corner, kind);
		String what = kind.what;
		src.sendSuccess(() -> net.minecraft.network.chat.Component.literal("Built " + what + " just north of you, at " + corner.toShortString()), true);
		return 1;
	}

	/** Builds one with its corner (north-west, on the ground) at pos. */
	public static void build(ServerLevel level, BlockPos pos, Kind kind) {
		Sites.get(level.getServer()).add(kind, pos);
		var area = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(pos.offset(-1, -1, -1), pos.offset(kind.width + 1, 10, kind.depth + 1));
		for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, area, e -> e instanceof net.minecraft.world.entity.decoration.ItemFrame || e instanceof JabbaWorker)) e.discard();
		Builder b = new Builder(level, pos);
		if (kind == Kind.GAS_STATION) gasStation(level, b);
		else garage(level, b, kind == Kind.TUNING);
		b.sweep(-1, -1, kind.width + 1, kind.depth + 1);
		built++;
		lastBuilt = pos;
		JollyMod.LOG.info("Built {} at {}", kind.what, pos.toShortString());
	}

	/** A garage that doesn't count as one of the world's (see PopUp), with level ground all around it. */
	static void popUp(ServerLevel level, BlockPos corner, BlockPos from, BlockPos to) {
		Builder b = new Builder(level, corner);
		b.ground(from.getX(), from.getZ(), to.getX(), to.getZ(), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.GRAY).defaultBlockState());
		garage(level, b, false);
		b.sweep(from.getX(), from.getZ(), to.getX(), to.getZ());
	}

	/** Where the tuning shop beside a gas station of Calora is: its corner. */
	public static BlockPos tuningIn(int i, int j) {
		return new BlockPos(i * Calora.CELL + Calora.PAVEMENT + 3, Calora.GROUND + 1, j * Calora.CELL + Calora.PAVEMENT + 45);
	}

	/** Puts one up beside every gas station of Calora that a player comes near, also in cells made before there were any. */
	static void calora(ServerLevel level, net.minecraft.server.level.ServerPlayer p) {
		Calora land = Calora.of(level);
		int i = Math.floorDiv(p.getBlockX(), Calora.CELL), j = Math.floorDiv(p.getBlockZ(), Calora.CELL);
		if (land != null) for (int a = -1; a <= 1; a++) for (int c = -1; c <= 1; c++) {
			BlockPos at = tuningIn(i + a, j + c);
			if (land.zone(i + a, j + c) != Calora.Zone.GAS || !Stores.ready(level, net.minecraft.world.phys.AABB.encapsulatingFullBlocks(at, at.offset(14, 5, 14))) || level.getBlockState(at.offset(7, 4, 13)).is(JollyRegistry.TUNING_SIGN)) continue;
			garage(level, new Builder(level, at), true);
		}
	}

	private static void gasStation(ServerLevel level, Builder b) {
		BlockState pad = Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.GRAY).defaultBlockState(), line = Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.WHITE).defaultBlockState(), wall = Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.WHITE).defaultBlockState();
		BlockState green = Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.GREEN).defaultBlockState(), glass = Blocks.GLASS_PANE.defaultBlockState(), light = Blocks.SEA_LANTERN.defaultBlockState();
		b.ground(-1, -1, 21, 17, pad);
		b.clear(-1, -1, 21, 17, 10);
		// lane lines under the canopy
		for (int x = 10; x <= 20; x += 2) {
			b.set(x, -1, 5, line);
			b.set(x, -1, 11, line);
		}
		// the store: x 0..8, z 0..12, the door in front (z 12) at x 5..6
		b.box(0, 0, 0, 8, 3, 12, wall);
		b.fill(1, 0, 1, 7, 3, 11, Blocks.AIR.defaultBlockState());
		b.fill(0, 4, 0, 8, 4, 12, green);
		b.fill(0, 4, 0, 8, 4, 0, wall);
		for (int[] l : new int[][] {{2, 4}, {6, 4}, {2, 9}, {6, 9}}) b.set(l[0], 4, l[1], light); // lights in the ceiling
		b.fill(1, -1, 1, 7, -1, 11, Blocks.POLISHED_DIORITE.defaultBlockState());
		b.fill(5, 0, 12, 6, 1, 12, Blocks.AIR.defaultBlockState()); // the doorway
		b.fill(5, -1, 12, 6, -1, 12, Blocks.POLISHED_DIORITE.defaultBlockState());
		for (int x : new int[] {1, 2, 3, 7}) b.set(x, 1, 12, glass);
		for (int z : new int[] {2, 3, 5, 6, 8, 9, 10}) {
			b.set(0, 1, z, glass);
			b.set(8, 1, z, glass);
		}
		// the counter, with the till; Jabba stands behind it
		for (int x = 1; x <= 3; x++) b.set(x, 0, 3, Blocks.SMOOTH_QUARTZ.defaultBlockState());
		b.set(3, 1, 3, Blocks.LECTERN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
		for (int x = 5; x <= 7; x++) b.set(x, 0, 1, Blocks.BARREL.defaultBlockState()); // the stock room
		b.set(6, 1, 1, Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState());
		b.set(7, 0, 10, Blocks.CAULDRON.defaultBlockState()); // the coffee
		b.set(7, 1, 10, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
		// the aisle: a shelf down the middle (x 4, z 5..9) with the goods on show both sides, in glow item frames;
		// left-click one to buy it. The top row has every good once, the bottom row the same again
		b.fill(4, 0, 5, 4, 1, 9, Blocks.SPRUCE_PLANKS.defaultBlockState());
		b.fill(4, 2, 5, 4, 2, 9, Blocks.SPRUCE_SLAB.defaultBlockState());
		for (int i = 0; i < Shop.GOODS.size() && i < 10; i++) {
			boolean west = i < 5;
			int z = 5 + i % 5;
			for (int y = 0; y <= 1; y++) Shop.display(level, b.at(west ? 3 : 5, y, z), west ? Direction.WEST : Direction.EAST, i);
		}
		// the canopy: x 10..20, z 2..14, on four pillars, with lights under it
		for (int[] c : new int[][] {{10, 3}, {20, 3}, {10, 13}, {20, 13}}) b.fill(c[0], 0, c[1], c[0], 3, c[1], wall);
		b.fill(9, 4, 2, 21, 4, 14, green);
		b.fill(9, 5, 2, 21, 5, 2, wall);
		b.fill(9, 5, 14, 21, 5, 14, wall);
		for (int x = 12; x <= 18; x += 3) for (int z = 5; z <= 11; z += 6) b.set(x, 4, z, light);
		// the pump island and its two pumps, facing the lanes either side
		b.fill(12, -1, 8, 18, -1, 8, Blocks.SMOOTH_STONE.defaultBlockState());
		b.set(13, 0, 8, JollyRegistry.GAS_PUMP.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
		b.set(17, 0, 8, JollyRegistry.GAS_PUMP.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
		// the sign by the road
		b.set(3, 0, 15, JollyRegistry.JOLLY_GAS_SIGN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
		BlockPos post = b.at(2, 0, 2);
		JabbaWorker.hire(level, JabbaWorker.Role.ATTENDANT, post, BlockPos.ZERO, 0, 0);
	}

	private static void garage(ServerLevel level, Builder b, boolean tuning) {
		BlockState wall = (tuning ? Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.BLACK) : Blocks.STONE_BRICKS).defaultBlockState(), floor = (tuning ? Blocks.POLISHED_BLACKSTONE : Blocks.POLISHED_ANDESITE).defaultBlockState();
		BlockState stripe = (tuning ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.YELLOW)).defaultBlockState(), light = Blocks.SEA_LANTERN.defaultBlockState();
		b.ground(-1, -1, 15, 15, Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.GRAY).defaultBlockState());
		b.clear(-1, -1, 15, 15, 10);
		// the workshop: x 0..14, z 0..12, 5 high, the big door in front (z 12) at x 4..10
		b.box(0, 0, 0, 14, 4, 12, wall);
		b.fill(1, 0, 1, 13, 4, 11, Blocks.AIR.defaultBlockState());
		b.fill(0, 5, 0, 14, 5, 12, (tuning ? Blocks.POLISHED_BLACKSTONE_SLAB : Blocks.STONE_BRICK_SLAB).defaultBlockState());
		b.fill(1, -1, 1, 13, -1, 11, floor);
		b.fill(4, 0, 12, 10, 3, 12, Blocks.AIR.defaultBlockState());
		b.fill(4, -1, 12, 10, -1, 12, floor);
		for (int x : new int[] {1, 2, 12, 13}) b.set(x, 2, 12, Blocks.GLASS_PANE.defaultBlockState());
		// the bay, marked out in yellow: the car stands in the middle, facing the door
		for (int z = 2; z <= 10; z++) {
			b.set(4, -1, z, stripe);
			b.set(10, -1, z, stripe);
		}
		for (int x = 4; x <= 10; x++) b.set(x, -1, 2, stripe);
		for (int x = 5; x <= 9; x += 2) for (int z = 3; z <= 9; z += 3) b.set(x, 5, z, light);
		b.set(7, 5, 6, light);
		if (tuning) {
			// neon tubes round the walls, inside and out, and around the door
			BlockState pink = Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.MAGENTA).defaultBlockState(), glow = Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState();
			for (int x = 0; x <= 14; x++) if (x < 4 || x > 10) b.set(x, 3, 12, x % 2 == 0 ? glow : pink);
			for (int y = 0; y <= 2; y++) for (int x : new int[] {3, 11}) b.set(x, y, 12, glow);
			for (int z = 1; z <= 11; z++) for (int x : new int[] {0, 14}) b.set(x, 3, z, z % 2 == 0 ? glow : pink);
			for (int x = 1; x <= 13; x++) b.set(x, 3, 0, x % 2 == 0 ? glow : pink);
			// paint in every colour along the back, tools, and a stack of tyres
			net.minecraft.world.item.DyeColor[] dyes = net.minecraft.world.item.DyeColor.values();
			for (int x = 4; x <= 10; x++) {
				b.set(x, 0, 1, Blocks.BARREL.defaultBlockState());
				b.set(x, 1, 1, Blocks.DYED_CANDLE.pick(dyes[(x * 5 + 1) % dyes.length]).defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 4));
			}
			b.set(1, 0, 5, Blocks.ANVIL.defaultBlockState());
			b.set(1, 0, 7, Blocks.SMITHING_TABLE.defaultBlockState());
			b.set(1, 0, 8, Blocks.GRINDSTONE.defaultBlockState());
			for (int z = 8; z <= 10; z++) b.fill(13, 0, z, 13, z == 9 ? 2 : 1, z, Blocks.COAL_BLOCK.defaultBlockState());
			b.set(7, 4, 13, JollyRegistry.TUNING_SIGN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
			for (JabbaWorker w : level.getEntitiesOfClass(JabbaWorker.class, net.minecraft.world.phys.AABB.encapsulatingFullBlocks(b.at(-1, 0, -1), b.at(15, 5, 15)))) w.discard();
			JabbaWorker.hire(level, JabbaWorker.Role.TUNER, b.at(2, 0, 3), b.at(7, 0, 6), 0, 0);
			return;
		}
		// the workbench along the west wall
		b.set(1, 0, 2, Blocks.ANVIL.defaultBlockState());
		b.set(1, 0, 4, Blocks.SMITHING_TABLE.defaultBlockState());
		b.set(1, 0, 5, Blocks.CRAFTING_TABLE.defaultBlockState());
		b.set(1, 0, 6, Blocks.BARREL.defaultBlockState());
		b.set(1, 1, 6, Blocks.LANTERN.defaultBlockState());
		b.set(1, 0, 8, Blocks.GRINDSTONE.defaultBlockState());
		b.set(13, 0, 2, Blocks.BLAST_FURNACE.defaultBlockState());
		b.set(13, 0, 3, Blocks.IRON_BLOCK.defaultBlockState());
		b.set(13, 0, 4, Blocks.IRON_CHAIN.defaultBlockState());
		// the sign over the door, outside
		b.set(7, 4, 13, JollyRegistry.GARAGE_SIGN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
		JabbaWorker.hire(level, JabbaWorker.Role.MECHANIC, b.at(2, 0, 3), b.at(7, 0, 6), 0, 0);
	}

	/** Places blocks relative to a corner. */
	private record Builder(ServerLevel level, BlockPos origin) {
		BlockPos at(int x, int y, int z) {
			return origin.offset(x, y, z);
		}

		void set(int x, int y, int z, BlockState state) {
			level.setBlock(at(x, y, z), state, 2);
		}

		/** Throws away what plants dropped that lost their ground just now, or the place would be littered with seeds. */
		void sweep(int x0, int z0, int x1, int z1) {
			var area = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(at(x0 - 3, -10, z0 - 3), at(x1 + 3, 20, z1 + 3));
			level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area, e -> e.getAge() == 0).forEach(net.minecraft.world.entity.Entity::discard);
		}

		void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
			for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(x, y, z, state);
		}

		/** Walls all round, no roof or floor. */
		void box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
			fill(x0, y0, z0, x1, y1, z0, state);
			fill(x0, y0, z1, x1, y1, z1, state);
			fill(x0, y0, z0, x0, y1, z1, state);
			fill(x1, y0, z0, x1, y1, z1, state);
		}

		/** The floor at y -1, with ground filled in under it where the land dips. */
		void ground(int x0, int z0, int x1, int z1, BlockState top) {
			for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
				set(x, -1, z, top);
				for (int y = -2; y >= -8; y--) {
					BlockState s = level.getBlockState(at(x, y, z));
					if (!s.isAir() && !s.canBeReplaced() && s.getFluidState().isEmpty()) break;
					set(x, y, z, Blocks.DIRT.defaultBlockState());
				}
			}
		}

		/** Clears the air above the floor: hills, trees, grass. */
		void clear(int x0, int z0, int x1, int z1, int height) {
			for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = 0; y <= height; y++) {
				if (!level.getBlockState(at(x, y, z)).isAir()) set(x, y, z, Blocks.AIR.defaultBlockState());
			}
		}
	}

	/** Where they are, so no two of a kind are built near each other. */
	private static final class Sites extends SavedData {
		private static final SavedDataType<Sites> TYPE = new SavedDataType<>(JollyMod.id("roadside"), () -> new Sites(List.of(), List.of(), List.of()),
			RecordCodecBuilder.create(i -> i.group(Codec.LONG.listOf().fieldOf("gas").forGetter(s -> s.gas), Codec.LONG.listOf().fieldOf("garages").forGetter(s -> s.garages),
				Codec.LONG.listOf().optionalFieldOf("tuning", List.of()).forGetter(s -> s.tuning))
				.apply(i, Sites::new)), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

		private final List<Long> gas, garages, tuning;

		private Sites(List<Long> gas, List<Long> garages, List<Long> tuning) {
			this.gas = new ArrayList<>(gas);
			this.garages = new ArrayList<>(garages);
			this.tuning = new ArrayList<>(tuning);
		}

		private List<Long> of(Kind kind) {
			return switch (kind) {
				case GAS_STATION -> gas;
				case GARAGE -> garages;
				case TUNING -> tuning;
			};
		}

		static Sites get(MinecraftServer server) {
			return server.overworld().getDataStorage().computeIfAbsent(TYPE);
		}

		boolean free(Kind kind, BlockPos pos) {
			for (long p : of(kind)) {
				BlockPos o = BlockPos.of(p);
				if (Math.abs(o.getX() - pos.getX()) < SPACING && Math.abs(o.getZ() - pos.getZ()) < SPACING) return false;
			}
			for (Kind other : Kind.values()) if (other != kind) for (long p : of(other)) if (BlockPos.of(p).distSqr(pos) < 60 * 60) return false;
			return true;
		}

		/** The middle of the nearest one of a kind, or null if there is none yet. */
		@Nullable BlockPos nearest(Kind kind, BlockPos from) {
			BlockPos best = null;
			long bestD = Long.MAX_VALUE;
			for (long l : of(kind)) {
				BlockPos o = BlockPos.of(l).offset(kind.width / 2, 0, kind.depth / 2);
				long dx = o.getX() - from.getX(), dz = o.getZ() - from.getZ(), d = dx * dx + dz * dz;
				if (d < bestD) {
					bestD = d;
					best = o;
				}
			}
			return best;
		}

		void add(Kind kind, BlockPos pos) {
			of(kind).add(pos.asLong());
			setDirty();
		}
	}
}
