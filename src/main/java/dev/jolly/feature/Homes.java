package dev.jolly.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.net.Net;
import dev.jolly.world.Calora;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The flats of Calora: one on the first floor of every hotel on the strip, behind the ladder, with a view of the pool. They are furnished when their owner first comes near. */
public final class Homes extends SavedData {
	private record Home(UUID owner, boolean furnished) {
		static final Codec<Home> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Home::owner), Codec.BOOL.fieldOf("furnished").forGetter(Home::furnished)).apply(i, Home::new));
	}

	private static final SavedDataType<Homes> TYPE = new SavedDataType<>(JollyMod.id("homes"), () -> new Homes(Map.of()),
		RecordCodecBuilder.create(i -> i.group(Codec.unboundedMap(Codec.STRING, Home.CODEC).fieldOf("homes").forGetter(h -> h.homes)).apply(i, Homes::new)), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
	/** The flat within its storey, from its north-west corner; the ladder's door opens into it. */
	private static final int FROM_U = 8, TO_U = 26, FROM_V = 25, TO_V = 47;

	private final Map<String, Home> homes;

	private Homes(Map<String, Home> homes) {
		this.homes = new HashMap<>(homes);
	}

	private static Homes get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	private static Calora.@Nullable Office hotel(@Nullable Calora land, String id) {
		String[] at = id.split(",");
		if (land == null || at.length != 3) return null;
		try {
			int i = Integer.parseInt(at[0]), j = Integer.parseInt(at[1]), a = Integer.parseInt(at[2]);
			return a >> 1 != 0 || land.zone(i, j) != Calora.Zone.STRIP ? null : land.building(i, j, a);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static BlockPos entrance(Calora.Office o) {
		return new BlockPos(o.x() + o.w() / 2, Calora.GROUND + 1, o.z() - 1);
	}

	private static int price(Calora.Office o) {
		return 48 + (int) Math.floorMod(o.id(), 5L) * 12;
	}

	public static boolean owns(ServerPlayer p) {
		return get(p.level().getServer()).homes.values().stream().anyMatch(h -> h.owner.equals(p.getUUID()));
	}

	/** Their own ones, and the nearest three for sale. */
	static List<Net.CityLine> lines(ServerPlayer p) {
		Calora land = Calora.of(p.level());
		List<Net.CityLine> out = new ArrayList<>();
		if (land == null) return out;
		Map<String, Home> homes = get(p.level().getServer()).homes;
		homes.forEach((id, home) -> {
			Calora.Office o = home.owner.equals(p.getUUID()) ? hotel(land, id) : null;
			if (o != null && out.size() < 4) out.add(new Net.CityLine(1, id, "Your flat", "1st floor, up the ladder. " + CityLife.way(p, entrance(o), -1), "Route", CityLife.ROUTE));
		});
		int sale = 0;
		for (int[] cell : CityLife.cells(p.blockPosition(), 14)) for (int a = 0; a < 2 && land.zone(cell[0], cell[1]) == Calora.Zone.STRIP; a++) {
			String id = cell[0] + "," + cell[1] + "," + a;
			Calora.Office o = land.building(cell[0], cell[1], a);
			if (homes.containsKey(id) || sale >= 3) continue;
			sale++;
			out.add(new Net.CityLine(1, id, "Beach flat", price(o) + " emeralds. " + CityLife.way(p, entrance(o), -1), "Buy", CityLife.BUY));
		}
		return out;
	}

	static @Nullable BlockPos door(ServerPlayer p, String id) {
		Calora.Office o = hotel(Calora.of(p.level()), id);
		return o == null ? null : entrance(o);
	}

	static void buy(ServerPlayer p, String id) {
		Calora.Office o = hotel(Calora.of(p.level()), id);
		Homes all = get(p.level().getServer());
		if (o == null || all.homes.containsKey(id) || !CityLife.pay(p, price(o))) return;
		all.homes.put(id, new Home(p.getUUID(), false));
		all.setDirty();
		CityLife.sound(p, JollyRegistry.fx("order_ding"));
		p.sendOverlayMessage(Component.literal("The flat is yours. The board on its wall starts heists").withColor(0x5FE08A));
	}

	/** Furnishes the flats of a player that are near and still empty. */
	static void tick(ServerLevel level, ServerPlayer p) {
		Homes all = get(level.getServer());
		for (var e : all.homes.entrySet()) {
			if (e.getValue().furnished || !e.getValue().owner.equals(p.getUUID())) continue;
			Calora.Office o = hotel(Calora.of(level), e.getKey());
			if (o == null || !entrance(o).closerToCenterThan(p.position(), 90) || !Stores.ready(level, o.inside())) continue;
			furnish(level, o);
			e.setValue(new Home(e.getValue().owner, true));
			all.setDirty();
		}
	}

	private static void furnish(ServerLevel level, Calora.Office o) {
		int y = Calora.GROUND + o.each();
		var set = new Object() {
			void block(int u, int h, int v, BlockState s) {
				level.setBlock(new BlockPos(o.x() + u, y + h, o.z() + v), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		};
		BlockState wall = Blocks.SMOOTH_QUARTZ.defaultBlockState(), floor = Blocks.DARK_OAK_PLANKS.defaultBlockState(), rug = Blocks.CARPET.pick(DyeColor.LIGHT_BLUE).defaultBlockState(), lamp = Blocks.SEA_LANTERN.defaultBlockState();
		int core = o.w() / 2;
		for (int u = FROM_U; u <= TO_U; u++) for (int v = FROM_V; v < TO_V; v++) {
			boolean edge = u == FROM_U || u == TO_U || v == FROM_V;
			set.block(u, 0, v, floor);
			for (int h = 1; h < o.each(); h++) if (edge && !(v == FROM_V && Math.abs(u - core) <= 1)) set.block(u, h, v, wall);
			if (u % 6 == 5 && v % 6 == 5) set.block(u, o.each(), v, lamp);
			if (u >= 11 && u <= 15 && v >= 34 && v <= 40) set.block(u, 1, v, rug);
		}
		// the bed by the window, a chest and a lamp beside it
		for (int u : new int[] {23, 24}) {
			BlockState bed = Blocks.BED.pick(DyeColor.PINK).defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH);
			set.block(u, 1, 45, bed.setValue(BedBlock.PART, BedPart.FOOT));
			set.block(u, 1, 46, bed.setValue(BedBlock.PART, BedPart.HEAD));
		}
		set.block(22, 1, 46, Blocks.BARREL.defaultBlockState());
		set.block(22, 2, 46, Blocks.LANTERN.defaultBlockState());
		BlockState chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST);
		set.block(25, 1, 38, chest.setValue(ChestBlock.TYPE, ChestType.LEFT));
		set.block(25, 1, 39, chest.setValue(ChestBlock.TYPE, ChestType.RIGHT));
		// the telly and a sofa in front of it
		set.block(9, 1, 37, Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState());
		set.block(9, 2, 37, JollyRegistry.TV.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
		for (int v = 36; v <= 38; v++) set.block(14, 1, v, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
		// the kitchen along the wall
		BlockState[] kitchen = {Blocks.CRAFTING_TABLE.defaultBlockState(), Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.SOUTH),
			Blocks.SMOKER.defaultBlockState().setValue(net.minecraft.world.level.block.SmokerBlock.FACING, Direction.SOUTH), Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3)};
		for (int n = 0; n < kitchen.length; n++) set.block(9 + n, 1, FROM_V + 1, kitchen[n]);
		set.block(9, 1, 45, Blocks.POTTED_FERN.defaultBlockState());
		set.block(22, 2, FROM_V + 1, JollyRegistry.HEIST_BOARD.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
	}

	/** For the tests: where the board of a flat hangs. */
	public static @Nullable BlockPos board(ServerPlayer p) {
		for (var e : get(p.level().getServer()).homes.entrySet()) {
			Calora.Office o = e.getValue().owner.equals(p.getUUID()) ? hotel(Calora.of(p.level()), e.getKey()) : null;
			if (o != null) return new BlockPos(o.x() + 22, Calora.GROUND + o.each() + 2, o.z() + FROM_V + 1);
		}
		return null;
	}
}
