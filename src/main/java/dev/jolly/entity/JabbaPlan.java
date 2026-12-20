package dev.jolly.entity;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A schematic for a Jabba to build: Litematica's .litematic, Sponge's .schem (WorldEdit) or the game's own structure
 * .nbt. Only the blocks themselves: what is in chests or written on signs, and entities, are left out, since anybody
 * could put anything in there.
 */
public final class JabbaPlan {
	public static final int MAX_FILE = 4 << 20;
	private static final int MAX_VOLUME = 4_000_000, TILE = 16;
	private static final long MAX_NBT = 128L << 20;
	/** Counts that mean several of an item in one block. */
	private static final List<IntegerProperty> COUNTS = List.of(BlockStateProperties.CANDLES, BlockStateProperties.PICKLES, BlockStateProperties.LAYERS,
		BlockStateProperties.EGGS, BlockStateProperties.FLOWER_AMOUNT, BlockStateProperties.SEGMENT_AMOUNT);

	public final int sizeX, sizeY, sizeZ;
	private final List<BlockState> palette = new ArrayList<>();
	/** Which palette entry goes where; -1 is left as it is. */
	private final int[] cells;
	/** Cells from the top down and from the bottom up, one 16x16 tile after the other so that he need not run about. */
	public final int[] clearing, building;
	private final Map<Item, Integer> items = new HashMap<>();
	/** Blocks to build, and those he can't: not to be had in survival, or unknown to this server. */
	public int blocks, impossible;

	private JabbaPlan(int x, int y, int z) throws IOException {
		if (x < 1 || y < 1 || z < 1 || (long) x * y * z > MAX_VOLUME) throw new IOException("it is empty or too big (" + x + " x " + y + " x " + z + ")");
		sizeX = x;
		sizeY = y;
		sizeZ = z;
		cells = new int[x * y * z];
		Arrays.fill(cells, -1);
		clearing = new int[cells.length];
		building = new int[cells.length];
	}

	public static JabbaPlan read(byte[] file) throws IOException {
		try {
			CompoundTag tag = NbtIo.readCompressed(new ByteArrayInputStream(file), NbtAccounter.create(MAX_NBT));
			JabbaPlan plan = tag.contains("Regions") ? litematic(tag) : tag.contains("blocks") && tag.contains("size") ? structure(tag)
				: sponge(tag.getCompound("Schematic").orElse(tag));
			plan.prepare();
			return plan;
		} catch (RuntimeException e) { // whatever a broken file leads to
			throw new IOException("it is broken", e);
		}
	}

	// ---------------------------------------------------------------- file formats

	private static int[] xyz(CompoundTag tag) {
		return new int[] {tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0)};
	}

	private static JabbaPlan litematic(CompoundTag tag) throws IOException {
		int version = tag.getIntOr("MinecraftDataVersion", 0);
		CompoundTag regions = tag.getCompoundOrEmpty("Regions");
		int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, max = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
		for (String name : regions.keySet()) {
			int[] at = corner(regions.getCompoundOrEmpty(name)), size = xyz(regions.getCompoundOrEmpty(name).getCompoundOrEmpty("Size"));
			for (int i = 0; i < 3; i++) {
				min[i] = Math.min(min[i], at[i]);
				max[i] = Math.max(max[i], Math.addExact(at[i], Math.abs(size[i])));
			}
		}
		if (regions.isEmpty()) throw new IOException("it is empty");
		JabbaPlan plan = new JabbaPlan(Math.subtractExact(max[0], min[0]), Math.subtractExact(max[1], min[1]), Math.subtractExact(max[2], min[2]));
		for (String name : regions.keySet()) {
			CompoundTag region = regions.getCompoundOrEmpty(name);
			int[] at = corner(region), size = xyz(region.getCompoundOrEmpty("Size"));
			int w = Math.abs(size[0]), h = Math.abs(size[1]), l = Math.abs(size[2]);
			int[] palette = plan.palette(region.getListOrEmpty("BlockStatePalette"), version);
			long[] bits = region.getLongArray("BlockStates").orElseThrow();
			int width = Math.max(2, 32 - Integer.numberOfLeadingZeros(palette.length - 1));
			long mask = (1L << width) - 1;
			for (int i = 0; i < w * h * l; i++) { // entries run on from one long into the next
				long bit = (long) i * width;
				int word = (int) (bit >> 6), shift = (int) (bit & 63);
				long value = bits[word] >>> shift;
				if (shift + width > 64) value |= bits[word + 1] << 64 - shift;
				plan.set(at[0] - min[0] + i % w, at[1] - min[1] + i / (w * l), at[2] - min[2] + i / w % l, palette[(int) (value & mask)]);
			}
		}
		return plan;
	}

	/** A region may be given from any of its corners: its size is negative then. */
	private static int[] corner(CompoundTag region) {
		int[] at = xyz(region.getCompoundOrEmpty("Position")), size = xyz(region.getCompoundOrEmpty("Size"));
		for (int i = 0; i < 3; i++) if (size[i] < 0) at[i] = Math.addExact(at[i], size[i] + 1);
		return at;
	}

	private static JabbaPlan structure(CompoundTag tag) throws IOException {
		ListTag size = tag.getListOrEmpty("size");
		JabbaPlan plan = new JabbaPlan(size.getIntOr(0, 0), size.getIntOr(1, 0), size.getIntOr(2, 0));
		int[] palette = plan.palette(tag.getListOrEmpty("palette"), NbtUtils.getDataVersion(tag, 0));
		ListTag blocks = tag.getListOrEmpty("blocks");
		for (int i = 0; i < blocks.size(); i++) {
			CompoundTag block = blocks.getCompoundOrEmpty(i);
			ListTag pos = block.getListOrEmpty("pos");
			plan.set(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0), palette[block.getIntOr("state", 0)]);
		}
		return plan;
	}

	private static JabbaPlan sponge(CompoundTag tag) throws IOException {
		CompoundTag blocks = tag.getCompound("Blocks").orElse(tag); // version 3, or 2
		CompoundTag names = blocks.getCompoundOrEmpty("Palette");
		byte[] data = blocks.getByteArray("Data").or(() -> blocks.getByteArray("BlockData")).orElseThrow(() -> new IOException("it is no .litematic, .schem or structure .nbt"));
		JabbaPlan plan = new JabbaPlan(tag.getShortOr("Width", (short) 0) & 0xFFFF, tag.getShortOr("Height", (short) 0) & 0xFFFF, tag.getShortOr("Length", (short) 0) & 0xFFFF);
		int[] palette = new int[names.size()];
		for (String name : names.keySet()) palette[names.getIntOr(name, 0)] = plan.add(state(name), tag.getIntOr("DataVersion", 0));
		int at = 0;
		for (int i = 0; i < plan.cells.length; i++) {
			int value = 0, shift = 0;
			byte b;
			do {
				b = data[at++];
				value |= (b & 127) << shift;
				shift += 7;
			} while (b < 0);
			plan.cells[i] = palette[value];
		}
		return plan;
	}

	/** "minecraft:oak_stairs[facing=east,half=top]" as the game saves it. */
	private static CompoundTag state(String text) {
		CompoundTag tag = new CompoundTag(), properties = new CompoundTag();
		int open = text.indexOf('[');
		tag.putString("Name", open < 0 ? text : text.substring(0, open));
		if (open < 0) return tag;
		for (String pair : text.substring(open + 1, text.length() - 1).split(",")) {
			int is = pair.indexOf('=');
			if (is > 0) properties.putString(pair.substring(0, is), pair.substring(is + 1));
		}
		tag.put("Properties", properties);
		return tag;
	}

	private int[] palette(ListTag list, int version) {
		int[] ids = new int[list.size()];
		for (int i = 0; i < ids.length; i++) ids[i] = add(list.getCompoundOrEmpty(i), version);
		return ids;
	}

	/** Its place in the palette, or -1 for what he can't build and for "leave this as it is". */
	private int add(CompoundTag tag, int version) {
		int now = SharedConstants.getCurrentVersion().dataVersion().version();
		if (version > 0 && version < now && DataFixers.getDataFixer().update(References.BLOCK_STATE, new Dynamic<>(NbtOps.INSTANCE, tag), version, now).getValue() instanceof CompoundTag fixed) tag = fixed;
		if (!tag.contains("id")) { // written the old way
			CompoundTag renamed = new CompoundTag();
			renamed.putString("id", tag.getStringOr("Name", ""));
			tag.getCompound("Properties").ifPresent(p -> renamed.put("properties", p));
			tag = renamed;
		}
		Identifier id = Identifier.tryParse(tag.getStringOr("id", ""));
		BlockState state = id == null || !BuiltInRegistries.BLOCK.containsKey(id) ? null : NbtUtils.readBlockState(BuiltInRegistries.BLOCK, tag);
		if (state != null && state.is(Blocks.STRUCTURE_VOID)) return -1;
		palette.add(state != null && state.isAir() ? Blocks.AIR.defaultBlockState() : state != null && needs(state, new HashMap<>()) ? state : null);
		return palette.size() - 1;
	}

	private void set(int x, int y, int z, int id) {
		if (x < 0 || y < 0 || z < 0 || x >= sizeX || y >= sizeY || z >= sizeZ) throw new IndexOutOfBoundsException();
		cells[(y * sizeZ + z) * sizeX + x] = id;
	}

	// ---------------------------------------------------------------- what he needs

	/** Adds the items for a block. False if nobody can have it in survival. */
	private static boolean needs(BlockState state, Map<Item, Integer> items) {
		Block block = state.getBlock();
		String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
		if (name.equals("farmland") || name.equals("dirt_path")) {
			items.merge(Items.DIRT, 1, Integer::sum);
			return true;
		}
		if (JabbaFetch.never(name) || JabbaFetch.strong(block.asItem()) || name.contains("portal") || name.contains("gateway") || name.equals("moving_piston")) return false;
		if (state.getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF).orElse(null) == DoubleBlockHalf.UPPER
			|| state.getOptionalValue(BlockStateProperties.BED_PART).orElse(null) == BedPart.HEAD) return true; // comes with the other half
		if (block instanceof FlowerPotBlock pot && pot.getPotted() != Blocks.AIR) {
			items.merge(Items.FLOWER_POT, 1, Integer::sum);
			items.merge(pot.getPotted().asItem(), 1, Integer::sum);
			return true;
		}
		int count = state.getOptionalValue(BlockStateProperties.SLAB_TYPE).orElse(null) == SlabType.DOUBLE ? 2 : 1;
		for (IntegerProperty p : COUNTS) count = state.getOptionalValue(p).map(n -> Math.max(1, n)).orElse(count);
		if (block.asItem() != Items.AIR) items.merge(block.asItem(), count, Integer::sum); // water, fire, the head of a piston: no item of their own
		return true;
	}

	private void prepare() {
		int[] counts = new int[palette.size()];
		for (int i = 0; i < cells.length; i++) {
			if (cells[i] < 0) continue;
			if (palette.get(cells[i]) == null) {
				impossible++;
				cells[i] = -1;
			} else counts[cells[i]]++;
		}
		int[] kind = new int[palette.size()]; // whole blocks first, then what hangs on them, water and lava last
		for (int i = 0; i < counts.length; i++) {
			BlockState state = palette.get(i);
			if (state == null || counts[i] == 0 || state.isAir()) {
				kind[i] = -1;
				continue;
			}
			blocks += counts[i];
			Map<Item, Integer> one = new HashMap<>();
			needs(state, one);
			for (var e : one.entrySet()) items.merge(e.getKey(), e.getValue() * counts[i], Integer::sum);
			kind[i] = state.getBlock() instanceof LiquidBlock ? 2 : state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? 0 : 1;
		}
		int clear = 0, build = 0;
		for (int pass = -1; pass < 3; pass++)
			for (int tx = 0; tx < sizeX; tx += TILE)
				for (int tz = 0; tz < sizeZ; tz += TILE)
					for (int h = 0; h < sizeY; h++)
						for (int z = tz; z < Math.min(tz + TILE, sizeZ); z++)
							for (int x = tx; x < Math.min(tx + TILE, sizeX); x++) {
								int cell = ((pass < 0 ? sizeY - 1 - h : h) * sizeZ + z) * sizeX + x;
								if (pass < 0) clearing[clear++] = cell;
								else if (cells[cell] >= 0 && kind[cells[cell]] == pass) building[build++] = cell;
							}
	}

	public int kinds() {
		return items.size();
	}

	public boolean nether() {
		return items.keySet().stream().anyMatch(JabbaFetch::nether);
	}

	public boolean end() {
		return items.keySet().stream().anyMatch(JabbaFetch::end);
	}

	/** How long he is busy getting it all: common things in ten minutes at most, rare ones one after the other. */
	public int gatherTicks() {
		long common = 0, rare = 0;
		for (var e : items.entrySet()) {
			int seconds = JabbaFetch.seconds(e.getKey());
			if (seconds <= 2) common += e.getValue();
			else rare += e.getValue() * seconds * 5L; // four times as fast as when he is sent for one thing alone
		}
		return (int) Math.min(Integer.MAX_VALUE / 2, Math.min(common, 12000) + rare + 100);
	}

	public static boolean rare(BlockState state) {
		return JabbaFetch.seconds(state.getBlock().asItem()) > 2;
	}

	// ---------------------------------------------------------------- where it goes

	/** What belongs in a cell, null to leave it alone. */
	public BlockState state(int cell, int turn) {
		return cells[cell] < 0 ? null : palette.get(cells[cell]).rotate(Rotation.values()[turn]);
	}

	public BlockPos pos(BlockPos corner, int cell, int turn) {
		int x = cell % sizeX, y = cell / (sizeX * sizeZ), z = cell / sizeX % sizeZ;
		return switch (Rotation.values()[turn]) {
			case NONE -> corner.offset(x, y, z);
			case CLOCKWISE_90 -> corner.offset(sizeZ - 1 - z, y, x);
			case CLOCKWISE_180 -> corner.offset(sizeX - 1 - x, y, sizeZ - 1 - z);
			case COUNTERCLOCKWISE_90 -> corner.offset(z, y, sizeX - 1 - x);
		};
	}
}
