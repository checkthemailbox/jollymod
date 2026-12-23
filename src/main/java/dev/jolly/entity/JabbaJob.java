package dev.jolly.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * A tame Jabba's job: he crawls far out into land nobody lives in, breaks real blocks there with the tools he was given
 * and carries what they drop back to his owner. {@link JabbaTrips} keeps the land around him loaded.
 */
public class JabbaJob extends Goal {
	public enum Kind {
		NONE("Rest", null), MINE("Mine", ItemTags.PICKAXES), CHOP("Chop", ItemTags.AXES), DIG("Dig", ItemTags.SHOVELS), FETCH("Get items", null), BUILD("Get materials", null), DESTROY("Tear down", null),
		/** Only as a stop of an errand: plants, what lies in caves, and wool. */
		GATHER("Gather", null),
		/** Stays at a farm of his owner until he is called: harvests, plants again and fills his chests. */
		FARM("Farm", null);

		public final String label;
		public final @Nullable TagKey<Item> tools;

		Kind(String label, @Nullable TagKey<Item> tools) {
			this.label = label;
			this.tools = tools;
		}
	}

	/** A builder comes back with his materials, is READY until his owner picks the spot, and then does his BUILDING. */
	public enum Phase { OUT, WORK, BACK, READY, BUILDING }

	/** A block to send him for: which states count, how deep it lies, and the land to look in if it is not everywhere. */
	public record Choice(Kind kind, Block icon, Predicate<BlockState> is, int depth, @Nullable Predicate<Holder<Biome>> land) {}

	static final int SURFACE = 999;
	private static final Predicate<Holder<Biome>> BADLANDS = b -> b.is(BiomeTags.IS_BADLANDS), RIVER = b -> b.is(Biomes.RIVER);
	/** What can be picked in his screen. At most 45: {@link JabbaMenu} sends them as three numbers of 15 bits. */
	public static final List<Choice> CHOICES = List.of(
		ore(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, 44), ore(Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, 44), ore(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, 16),
		ore(Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE, 0), ore(Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, -16), ore(Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, -50),
		ore(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, -50),
		new Choice(Kind.MINE, Blocks.EMERALD_ORE, s -> s.is(Blocks.EMERALD_ORE) || s.is(Blocks.DEEPSLATE_EMERALD_ORE), 90, b -> b.is(BiomeTags.IS_MOUNTAIN) || b.is(BiomeTags.IS_HILL)),
		block(Kind.MINE, Blocks.STONE, 40, null), block(Kind.MINE, Blocks.GRANITE, 30, null), block(Kind.MINE, Blocks.DIORITE, 30, null),
		block(Kind.MINE, Blocks.ANDESITE, 30, null), block(Kind.MINE, Blocks.TUFF, -20, null), block(Kind.MINE, Blocks.DEEPSLATE, -20, null),
		block(Kind.MINE, Blocks.SANDSTONE, SURFACE, b -> b.is(Biomes.DESERT)), block(Kind.MINE, Blocks.TERRACOTTA, SURFACE, BADLANDS),
		tree(Blocks.OAK_LOG, b -> b.is(Biomes.FOREST) || b.is(Biomes.FLOWER_FOREST) || b.is(Biomes.WINDSWEPT_FOREST)),
		tree(Blocks.BIRCH_LOG, b -> b.is(Biomes.BIRCH_FOREST) || b.is(Biomes.OLD_GROWTH_BIRCH_FOREST) || b.is(Biomes.FOREST)),
		tree(Blocks.SPRUCE_LOG, b -> b.is(BiomeTags.IS_TAIGA)), tree(Blocks.JUNGLE_LOG, b -> b.is(BiomeTags.IS_JUNGLE)),
		tree(Blocks.ACACIA_LOG, b -> b.is(BiomeTags.IS_SAVANNA)), tree(Blocks.DARK_OAK_LOG, b -> b.is(Biomes.DARK_FOREST)),
		tree(Blocks.CHERRY_LOG, b -> b.is(Biomes.CHERRY_GROVE)), tree(Blocks.MANGROVE_LOG, b -> b.is(Biomes.MANGROVE_SWAMP)),
		tree(Blocks.PALE_OAK_LOG, b -> b.is(Biomes.PALE_GARDEN)), tree(Blocks.POPLAR_LOG, b -> b.is(Biomes.DAPPLED_FOREST)),
		new Choice(Kind.DIG, Blocks.DIRT, s -> s.is(Blocks.DIRT) || s.is(Blocks.GRASS_BLOCK), SURFACE, null),
		block(Kind.DIG, Blocks.SAND, SURFACE, b -> b.is(Biomes.DESERT) || b.is(Biomes.BEACH)), block(Kind.DIG, Blocks.RED_SAND, SURFACE, BADLANDS),
		block(Kind.DIG, Blocks.GRAVEL, SURFACE, b -> RIVER.test(b) || b.is(Biomes.WINDSWEPT_GRAVELLY_HILLS)), block(Kind.DIG, Blocks.CLAY, SURFACE, RIVER),
		block(Kind.DIG, Blocks.MUD, SURFACE, b -> b.is(Biomes.MANGROVE_SWAMP)));

	private static Choice ore(Block ore, Block deep, int depth) {
		return new Choice(Kind.MINE, ore, s -> s.is(ore) || s.is(deep), depth, null);
	}

	private static Choice tree(Block log, Predicate<Holder<Biome>> land) {
		return block(Kind.CHOP, log, SURFACE, land);
	}

	private static Choice block(Kind kind, Block block, int depth, @Nullable Predicate<Holder<Biome>> land) {
		return new Choice(kind, block, s -> s.is(block), depth, land);
	}

	/** Blocks he goes at least before he starts; the game test shortens it. */
	public static int far = 800;
	/** How many Jabbas of one player can be out at once; the game test raises it. */
	public static int each = 1;
	/** One place he goes to: what he breaks there (null: nothing), how many, and the ticks he crafts then. */
	private record Stop(ResourceKey<Level> level, @Nullable Choice choice, int need, int craft) {}

	/** For a schematic he breaks at most this many of a kind himself; the rest only takes him time. Two hours of crafting at most. */
	private static final int BY_HAND = 256, CRAFTING = 144_000;
	/** Ticks for each block he builds, and for each he clears away or puts back. */
	private static final int BUILD_PACE = 8, CLEAR_PACE = 4;
	/** Ticks he works at most (ten minutes). */
	private static final int SHIFT = 12000;
	/** Players were near this chunk for longer than this many ticks in all: it may be somebody's base. */
	private static final long LIVED_IN = 3600;
	private static final double SPEED = 0.6;
	/** How far from here a Nether portal may be, as far as the game looks for one too. */
	private static final int PORTAL = 128;
	private static final int REACH = 3, ORE_REACH = 6, SITE = JabbaTrips.RADIUS * 16 - 8, LANE = 11;

	/** Builds he can remember: every one is a file of up to 4 MB. */
	private static final int MEMORY = 32;

	public record Build(UUID id, String name, GlobalPos at, int turn, int blocks) {
		static final Codec<Build> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(Build::id), Codec.STRING.fieldOf("name").forGetter(Build::name), GlobalPos.CODEC.fieldOf("at").forGetter(Build::at),
			Codec.intRange(0, 3).fieldOf("turn").forGetter(Build::turn), Codec.INT.fieldOf("blocks").forGetter(Build::blocks)).apply(i, Build::new));
	}

	/** How far around him a farm goes, sideways and up or down; and how many chests he puts down for one. */
	private static final int FIELD = 24, FIELD_HEIGHT = 6, CHESTS = 4;

	private static final Codec<List<Block>> PICKS = BuiltInRegistries.BLOCK.byNameCodec().listOf();

	private final Jabba jabba;
	private Kind kind = Kind.NONE;
	private Phase phase = Phase.OUT;
	private BlockPos home = BlockPos.ZERO, site = BlockPos.ZERO;
	private int worked, moves;
	/** Bits of the {@link #CHOICES} his owner picked. None of a kind: whatever he finds. */
	private long picked;
	/** Which pick he is after now, the blocks he broke. */
	private int turn, broken;
	/** Ticks he still has to come home by himself; then he is teleported to his owner. */
	private int patience;
	/** What he was asked to get, how many, and how many he has. */
	private @Nullable Item fetch;
	private int fetchCount;
	/** Where he goes for it all, worked out again after a restart. {@link #turn} is the stop he is at; blocks broken and ticks crafted there. */
	private @Nullable List<Stop> stops;
	private int fetched, crafted;
	/** The Nether portal near where he set off. */
	private @Nullable BlockPos gate;
	/** This trip goes through a portal to here (the Nether or the End), where he gets what he was sent for. */
	private @Nullable ResourceKey<Level> away;
	/** What he builds; read from his file again after a restart. */
	private @Nullable JabbaPlan plan;
	private String planName = "";
	private boolean gathered;
	private BlockPos corner = BlockPos.ZERO;
	/** A quarter turn each; what he does now (see {@link #build}), how far he is, and what he put right on this round. */
	private int planTurn, stage, cursor, repaired;
	/** What he has built, oldest first. The schematic of each is kept in a file named after its id. */
	private final List<Build> builds = new ArrayList<>();
	/** The one he tears down now. */
	private UUID wreck = net.minecraft.util.Util.NIL_UUID;
	/** Where his chests for the farm stand, or will. Kept when he stops, for the next time. */
	private final List<BlockPos> chests = new ArrayList<>();
	/** What he has harvested at farms: that goes into his chests, and nothing else from his pack. */
	private final java.util.Set<Item> crops = new java.util.HashSet<>();
	private @Nullable BlockPos lid;
	private boolean unloading, full;
	// mining: a shaft down, then tunnels side by side
	private final List<BlockPos> trail = new ArrayList<>();
	private Direction heading = Direction.NORTH;
	private boolean deep, turnRight;
	private int lane, stuck, aside;
	// not saved: found again after a restart
	private final List<BlockPos> queue = new ArrayList<>();
	private @Nullable BlockPos breaking, next, roam;
	/** What was there before the build he tears down, by cell of its plan. */
	private BlockState @Nullable [] land;
	private int pace, breakTicks, breakTime, check, climb;
	private double lastDistance;

	JabbaJob(Jabba jabba) {
		this.jabba = jabba;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	public Kind kind() {
		return kind;
	}

	public Phase phase() {
		return phase;
	}

	public boolean active() {
		return kind != Kind.NONE;
	}

	/** At work, and not just waiting for his owner to pick a spot. */
	public boolean busy() {
		return active() && phase != Phase.READY;
	}

	/** At a farm: it only runs while its land is loaded, like the plants themselves, so he counts as no trip. */
	boolean farming() {
		return kind == Kind.FARM && phase == Phase.WORK;
	}

	/** For the tracker on the phone. */
	String doing() {
		if (!active()) return jabba.isOrderedToSit() ? "Sitting" : "Following you";
		if (kind == Kind.FETCH && phase != Phase.BACK) return net.minecraft.util.StringUtil.truncateStringIfNecessary(
			(phase == Phase.OUT ? "Going out for " : progress() + " for ") + fetchCount + " " + new ItemStack(fetch).getItemName().getString(), 60, true);
		if (kind == Kind.BUILD && phase != Phase.BACK) return switch (phase) {
			case READY -> "Waiting for a spot: " + planName;
			case BUILDING -> "Building " + planName + (plan == null || stage > 1 ? "" : ", " + (int) (100L * cursor / Math.max(1, stage == 0 ? plan.clearing.length : plan.blocks)) + (stage == 0 ? "% cleared" : "%"));
			default -> net.minecraft.util.StringUtil.truncateStringIfNecessary((turn + 1) + "/" + stops().size() + " " + (phase == Phase.OUT ? "Going out" : progress()) + " for " + planName, 60, true);
		};
		if (kind == Kind.DESTROY && phase != Phase.BACK) return phase == Phase.OUT ? "Going to tear down " + planName : "Tearing down " + planName + (plan == null || stage > 0 ? "" : ", " + 100L * cursor / Math.max(1, plan.blocks) + "%");
		if (farming()) return full ? "Farming: his chests are full" : "Farming";
		return switch (phase) {
			case OUT -> "Going out to " + kind.label.toLowerCase(java.util.Locale.ROOT);
			case WORK -> "Working: " + kind.label.toLowerCase(java.util.Locale.ROOT);
			default -> "Coming back";
		};
	}

	public int distanceFromHome() {
		return active() && !abroad() ? (int) Math.sqrt(jabba.blockPosition().distSqr(home)) : 0;
	}

	public boolean picked(int choice) {
		return (picked >> choice & 1) != 0;
	}

	public void toggle(int choice) {
		if (!active()) picked ^= 1L << choice;
	}

	/** Sent for things, not for a kind of work: he needs no tool of his own, and goes from stop to stop. */
	private static boolean errand(Kind job) {
		return job == Kind.FETCH || job == Kind.BUILD;
	}

	/** The kind of work he does now. */
	private Kind task() {
		return !errand(kind) ? kind : leg().choice == null ? Kind.NONE : leg().choice.kind;
	}

	private Stop leg() {
		return stops().get(Math.min(turn, stops().size() - 1));
	}

	private List<Stop> stops() {
		if (stops == null) stops = stops(kind);
		return stops;
	}

	/** Every block he has to break, each in its own land: first the Overworld, then the Nether, then the End. */
	private List<Stop> stops(Kind job) {
		List<Map.Entry<Item, Integer>> items = job == Kind.FETCH ? List.of(Map.entry(fetch, fetchCount)) : plan() == null ? List.of() : plan.items();
		Map<Choice, Stop> mined = new LinkedHashMap<>();
		Map<ResourceKey<Level>, Stop> found = new LinkedHashMap<>();
		double craft = 0;
		for (var e : items) craft += e.getValue() * JabbaFetch.seconds(e.getKey()) * (job == Kind.BUILD ? 5.0 : 20.0); // many things at once go faster
		double share = job == Kind.BUILD && craft > CRAFTING ? CRAFTING / craft : 1;
		for (var e : items) {
			Item item = e.getKey();
			var source = JabbaFetch.source(item);
			int ticks = (int) (e.getValue() * JabbaFetch.seconds(item) * (job == Kind.BUILD ? 5.0 : 20.0) * share);
			var level = JabbaFetch.end(item) ? Level.END : JabbaFetch.nether(item) ? Level.NETHER : Level.OVERWORLD;
			if (source == null) found.merge(level, new Stop(level, null, 0, ticks), JabbaJob::add);
			else mined.merge(source.choice(), new Stop(level, source.choice(), (int) Math.ceil(e.getValue() * source.each()), ticks), JabbaJob::add);
		}
		List<Stop> all = new ArrayList<>();
		for (var level : JabbaTrips.WORK) {
			for (Stop s : mined.values()) if (s.level == level) all.add(job == Kind.BUILD && s.need > BY_HAND ? new Stop(level, s.choice, BY_HAND, s.craft + Math.min(CRAFTING / 4, (s.need - BY_HAND) * 10)) : s);
			if (found.containsKey(level)) all.add(found.get(level));
		}
		if (all.isEmpty()) all.add(new Stop(Level.OVERWORLD, null, 0, 100));
		return all;
	}

	private static Stop add(Stop a, Stop b) {
		return new Stop(a.level, a.choice, a.need + b.need, a.craft + b.craft);
	}

	private String progress() {
		Stop stop = leg();
		return fetched < stop.need ? "Getting " + fetched + "/" + stop.need + " " + stop.choice.icon.getName().getString() : "Crafting " + Math.max(0, (int) (100L * crafted / Math.max(1, stop.craft))) + "%";
	}

	/** What he was sent for, from the top down. */
	private List<Choice> picks(Kind job) {
		if (errand(job)) return leg().choice == null ? List.of() : List.of(leg().choice);
		return IntStream.range(0, CHOICES.size()).filter(this::picked).mapToObj(CHOICES::get).filter(c -> c.kind == job)
			.sorted(Comparator.comparingInt(c -> -c.depth)).toList();
	}

	/** The pick he is after now: each gets the same share of his time and tools. Null if nothing was picked. */
	private @Nullable Choice focus() {
		List<Choice> picks = picks(kind);
		return picks.isEmpty() ? null : errand(kind) ? picks.getFirst() : picks.get(Math.min(turn, picks.size() - 1));
	}

	/** Sends him off to find or craft something. Returns why not, or null when he goes. */
	public @Nullable String fetch(Item item, int count) {
		if (active()) return "Jabba is already working.";
		if (!JabbaFetch.items().contains(item) || count < 1 || count > JabbaFetch.most(item)) return "Jabba can't get that.";
		fetch = item;
		fetchCount = count;
		return begin(Kind.FETCH);
	}

	/** Sends him off for the materials of a schematic. Returns why not, or null when he goes. */
	public @Nullable String build(JabbaPlan what, String name, byte[] file) {
		if (active()) return "Jabba is already working.";
		if (what.blocks == 0) return "There is nothing in it that Jabba could build.";
		try {
			Files.createDirectories(file().getParent());
			Files.write(file(), file);
		} catch (IOException e) {
			JollyMod.LOG.warn("Could not save a schematic", e);
			return "The server could not save the schematic.";
		}
		plan = what;
		planName = net.minecraft.util.StringUtil.truncateStringIfNecessary(name, 28, true);
		gathered = false;
		String problem = begin(Kind.BUILD);
		if (problem != null) {
			forgetPlan();
			return problem;
		}
		int minutes = stops().stream().mapToInt(Stop::craft).sum() / 1200, mine = stops().stream().mapToInt(Stop::need).sum();
		tell("needs " + plan.blocks + " blocks of " + plan.kinds() + " kinds for " + planName + ": " + mine + " blocks to break in " + stops().size() + " places, and " + (minutes < 1 ? "less than a minute" : "about " + minutes + " min") + " of crafting."
			+ (plan.impossible == 0 ? "" : " He leaves out " + plan.impossible + " that nobody can have in survival, that are too precious, or that this server does not know."));
		return null;
	}

	/** The schematic he works with. */
	private Path file() {
		return file(kind == Kind.DESTROY ? wreck : jabba.getUUID());
	}

	private Path file(UUID id) {
		return ((ServerLevel) jabba.level()).getServer().getWorldPath(LevelResource.ROOT).resolve("jollymod").resolve("schematics").resolve(id + ".nbt");
	}

	public List<Build> builds() {
		return List.copyOf(builds);
	}

	/** Keeps the schematic and the spot, so that he can tear it down one day, also if he is stopped halfway. */
	private void remember(ServerLevel level) {
		Build build = new Build(UUID.randomUUID(), planName, GlobalPos.of(level.dimension(), corner), planTurn, plan.blocks);
		try {
			Files.copy(file(), file(build.id));
			saveLand(level, build.id);
		} catch (IOException e) {
			JollyMod.LOG.warn("Could not keep a schematic", e);
			tell("will not remember this one: the server could not save it.");
			return;
		}
		builds.add(build);
		if (builds.size() > MEMORY) {
			tell("can't remember more than " + MEMORY + " builds, and forgets " + builds.getFirst().name + ".");
			forget(builds.getFirst());
		}
	}

	private void forget(Build build) {
		builds.remove(build);
		try {
			Files.deleteIfExists(file(build.id));
			Files.deleteIfExists(landFile(build.id));
		} catch (IOException e) {
			JollyMod.LOG.warn("Could not delete a schematic", e);
		}
	}

	private Path landFile(UUID id) {
		return file(id).resolveSibling(id + "_land.nbt");
	}

	/** Keeps what stands where he is going to build. Without what is in chests: that falls out when he clears the spot. */
	private void saveLand(ServerLevel level, UUID id) throws IOException {
		Map<BlockState, Integer> states = new LinkedHashMap<>();
		int[] cells = new int[plan.clearing.length];
		for (int cell = 0; cell < cells.length; cell++) {
			BlockPos pos = plan.pos(corner, cell, planTurn);
			cells[cell] = states.computeIfAbsent(level.getBlockState(pos), s -> states.size());
		}
		var palette = new net.minecraft.nbt.ListTag();
		for (BlockState state : states.keySet()) palette.add(BlockState.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, state).getOrThrow());
		var tag = new net.minecraft.nbt.CompoundTag();
		tag.put("palette", palette);
		tag.putIntArray("cells", cells);
		net.minecraft.nbt.NbtIo.writeCompressed(tag, landFile(id));
	}

	/** Null if he does not know it: builds from before 1.16.0. */
	private BlockState @Nullable [] land() {
		if (land != null || !Files.exists(landFile(wreck))) return land;
		try {
			var tag = net.minecraft.nbt.NbtIo.readCompressed(landFile(wreck), net.minecraft.nbt.NbtAccounter.unlimitedHeap());
			var palette = tag.getListOrEmpty("palette").stream().map(t -> BlockState.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, t).result().orElse(Blocks.AIR.defaultBlockState())).toArray(BlockState[]::new);
			int[] cells = tag.getIntArray("cells").orElse(new int[0]);
			if (cells.length == plan.clearing.length) land = java.util.Arrays.stream(cells).mapToObj(i -> palette[i]).toArray(BlockState[]::new);
		} catch (IOException | RuntimeException e) {
			JollyMod.LOG.warn("Could not read what was there before a build", e);
		}
		return land;
	}

	/** He is dead or gone for good, and his memory with him. */
	void forgetBuilds() {
		builds().forEach(this::forget);
	}

	/** Sends him to tear down something he built. Returns why not, or null when he goes. */
	public @Nullable String destroy(ServerPlayer owner, UUID id) {
		ServerLevel level = (ServerLevel) jabba.level();
		if (active()) return "Jabba is already working.";
		Build build = builds.stream().filter(b -> b.id.equals(id)).findFirst().orElse(null);
		if (build == null) return "Jabba does not remember that.";
		if (build.at.dimension() != level.dimension()) return "That is in another dimension. Take Jabba there first.";
		JabbaTrips trips = JabbaTrips.get(level.getServer());
		if (trips.out(jabba) >= each) return "Only one of your Jabbas can work at a time.";
		if (level.dimension() == Level.OVERWORLD && trips.size() >= JabbaTrips.MAX) return "Too many Jabbas are out working already.";
		kind = Kind.DESTROY;
		away = null;
		wreck = id;
		land = null;
		planName = build.name;
		planTurn = build.turn;
		corner = site = build.at.pos();
		home = jabba.blockPosition();
		// shortcut: read on the game's own thread, a short hitch for huge ones; read it like JabbaMenu.build does if that bothers anybody
		String problem = plan() == null ? "Jabba forgot what " + planName + " looked like." : forbidden(level, owner, corner, planTurn);
		if (problem != null) {
			end();
			return problem;
		}
		worked = moves = broken = stage = cursor = repaired = 0;
		trail.clear();
		forget();
		phase = level.dimension() == Level.OVERWORLD && flat(corner, home) > 40 ? Phase.OUT : Phase.BUILDING;
		jabba.stopRiding();
		jabba.dropLeash();
		jabba.setOrderedToSit(false);
		tell("goes to tear down " + planName + " at " + corner.getX() + " " + corner.getY() + " " + corner.getZ() + ".");
		return null;
	}

	/** Why a player can't change the land that a build stands on, or null. */
	private @Nullable String forbidden(ServerLevel level, ServerPlayer owner, BlockPos at, int turn) {
		if (!owner.mayBuild()) return "You can't build here.";
		int x = (turn & 1) == 0 ? plan.sizeX : plan.sizeZ, z = (turn & 1) == 0 ? plan.sizeZ : plan.sizeX;
		for (int dx = 0; dx < x + 8; dx += 8)
			for (int dz = 0; dz < z + 8; dz += 8)
				if (!level.mayInteract(owner, at.offset(Math.min(dx, x - 1), 0, Math.min(dz, z - 1)))) return "You can't build here."; // spawn protection, world border
		return null;
	}

	private void forgetPlan() {
		plan = null;
		gathered = false;
		try {
			Files.deleteIfExists(file());
		} catch (IOException e) {
			JollyMod.LOG.warn("Could not delete a schematic", e);
		}
	}

	private @Nullable JabbaPlan plan() {
		if (plan == null) {
			try {
				plan = JabbaPlan.read(Files.readAllBytes(file()));
			} catch (IOException e) {
				JollyMod.LOG.warn("Could not read a schematic again", e);
				gathered = false;
			}
		}
		return plan;
	}

	/** Shows the owner what he is going to build, to pick the spot. */
	void askForSpot(ServerPlayer owner) {
		if (kind == Kind.BUILD && phase == Phase.READY && plan() != null) ServerPlayNetworking.send(owner, new Net.JabbaPlaceS2C(jabba.getId(), planName, plan.sizeX, plan.sizeY, plan.sizeZ));
	}

	/** Begins to build at the spot his owner picked. Returns why not, or null. */
	public @Nullable String place(ServerPlayer owner, BlockPos at, int turn) {
		ServerLevel level = (ServerLevel) jabba.level();
		if (kind != Kind.BUILD || phase != Phase.READY || turn < 0 || turn > 3 || plan() == null) return "Jabba has nothing to build.";
		int x = (turn & 1) == 0 ? plan.sizeX : plan.sizeZ, z = (turn & 1) == 0 ? plan.sizeZ : plan.sizeX;
		if (AABB.encapsulatingFullBlocks(at, at.offset(x - 1, plan.sizeY - 1, z - 1)).distanceToSqr(owner.position()) > 64 * 64) return "That is too far away from you.";
		if (at.getY() < level.getMinY() || at.getY() + plan.sizeY - 1 > level.getMaxY()) return "It does not fit there: too high or too low.";
		String problem = forbidden(level, owner, at, turn);
		if (problem != null) return problem;
		corner = at.immutable();
		planTurn = turn;
		away = null;
		stage = cursor = repaired = 0;
		phase = Phase.BUILDING;
		home = corner;
		forget();
		jabba.stopRiding();
		jabba.dropLeash();
		jabba.setOrderedToSit(false);
		tell("starts to build " + planName + ".");
		remember(level);
		return null;
	}

	/** Sends him off. Returns why not, or null when he goes. */
	public @Nullable String begin(Kind job) {
		ServerLevel level = (ServerLevel) jabba.level();
		if (active()) return "Jabba is already working.";
		if (level.dimension() != Level.OVERWORLD) return "Jabba only works in the Overworld.";
		if (job == Kind.FETCH ? fetch == null : job == Kind.NONE) return "Jabba needs to know what to get.";
		if (job.tools != null && !takeTool(job)) return "Jabba needs " + (job == Kind.MINE ? "a pickaxe" : job == Kind.CHOP ? "an axe" : "a shovel") + (picks(job).isEmpty() ? " for that." : " that is good enough for what you picked.");
		JabbaTrips trips = JabbaTrips.get(level.getServer());
		if (trips.out(jabba) >= each) return "Only one of your Jabbas can work at a time.";
		if (trips.size() >= JabbaTrips.MAX) return "Too many Jabbas are out working already.";
		turn = 0;
		stops = errand(job) ? stops(job) : null;
		List<Choice> picks = picks(job);
		boolean nether = errand(job) && stops.stream().anyMatch(s -> s.level == Level.NETHER), end = errand(job) && stops.stream().anyMatch(s -> s.level == Level.END);
		BlockPos netherPortal = nether ? portal(level) : null, endPortal = end ? trips.endPortal(level, jabba.blockPosition()) : null;
		away = errand(job) && leg().level != Level.OVERWORLD ? leg().level : null;
		gate = netherPortal;
		BlockPos goal = away == Level.END ? endPortal : away == Level.NETHER ? netherPortal : farAway(level, jabba.blockPosition(), picks.isEmpty() ? null : picks.getFirst());
		if (end && endPortal == null) return "Jabba needs a lit End portal for " + (job == Kind.FETCH ? "that." : "the End blocks in it.") + " If there is one, go near it once so that he knows the way.";
		if (nether && netherPortal == null) return "Jabba needs a Nether portal within " + PORTAL + " blocks for " + (job == Kind.FETCH ? "that." : "the Nether blocks in it.");
		if (goal == null) goal = farAway(level, jabba.blockPosition(), null); // he goes on from there until he finds the right land
		if (goal == null) return "Jabba can't get out of here.";
		home = jabba.blockPosition();
		site = goal;
		phase = Phase.OUT;
		worked = moves = lane = stuck = aside = broken = fetched = crafted = 0;
		deep = turnRight = false;
		trail.clear();
		forget();
		kind = job;
		trips.at(jabba);
		jabba.stopRiding();
		jabba.dropLeash();
		jabba.setOrderedToSit(false);
		jabba.setPersistenceRequired();
		if (away != null) tell("sets off to the " + (away == Level.END ? "End" : "Nether") + " portal at " + site.getX() + " " + site.getY() + " " + site.getZ() + ".");
		else tell("sets off to " + job.label.toLowerCase(java.util.Locale.ROOT) + " far away from here.");
		return null;
	}

	/** Lets him look after the plants around him. Returns why not, or null when he starts. */
	public @Nullable String farm(ServerPlayer owner) {
		ServerLevel level = (ServerLevel) jabba.level();
		if (active()) return "Jabba is already working.";
		if (!owner.mayBuild()) return "You can't farm here.";
		List<BlockPos> field = field(level, jabba.blockPosition(), JabbaJob::planted);
		if (field.isEmpty()) return "Jabba sees no farm within " + FIELD + " blocks. Plant something, and take him there.";
		if (field.stream().anyMatch(p -> !level.mayInteract(owner, p))) return "You can't farm here.";
		home = site = jabba.blockPosition();
		chests.removeIf(p -> !p.closerThan(home, FIELD) || !(level.getBlockEntity(p) instanceof ChestBlockEntity));
		if (chests.isEmpty() && !addChest(level)) return "Jabba finds no room for his chest beside the plants.";
		kind = Kind.FARM;
		phase = Phase.WORK;
		away = null;
		full = false;
		trail.clear();
		forget();
		jabba.stopRiding();
		jabba.dropLeash();
		jabba.setOrderedToSit(false);
		jabba.setPersistenceRequired();
		tell("looks after your farm now: " + field.size() + " plants. The harvest goes into his chest at " + chests.getFirst().toShortString() + ".");
		return null;
	}

	/** The nearest Nether portal, at its foot. */
	private @Nullable BlockPos portal(ServerLevel level) {
		BlockPos at = jabba.blockPosition();
		PoiManager pois = level.getPoiManager();
		pois.ensureLoadedAndValid(level, at, PORTAL);
		BlockPos found = pois.getInSquare(type -> type.is(PoiTypes.NETHER_PORTAL), at, PORTAL, PoiManager.Occupancy.ANY).map(PoiRecord::getPos)
			.filter(p -> level.getBlockState(p).is(Blocks.NETHER_PORTAL)).min(Comparator.comparingDouble(p -> p.distSqr(at))).orElse(null);
		while (found != null && level.getBlockState(found.below()).is(Blocks.NETHER_PORTAL)) found = found.below();
		return found;
	}

	/** Where he goes straight through everything, lava and water too. */
	boolean hardy() {
		return abroad() || active() && errand(kind) && phase == Phase.WORK && task() == Kind.GATHER;
	}

	boolean abroad() {
		return away != null && jabba.level().dimension() == away;
	}

	/** Through the portal at his site. The game makes a new Jabba on the other side, who carries on from there. False if there is no way. */
	private boolean cross(ServerLevel level, Phase then) {
		var to = level.getServer().getLevel(then == Phase.WORK ? away : Level.OVERWORLD);
		if (to == null || then == Phase.WORK && !level.isAllowedToEnterPortal(to)) return false;
		boolean end = away == Level.END; // from there the game would send him to where the world began
		TeleportTransition way = end && then != Phase.WORK ? null : ((Portal) (end ? Blocks.END_PORTAL : Blocks.NETHER_PORTAL)).getPortalDestination(level, jabba, site);
		if (way == null && then != Phase.WORK) way = new TeleportTransition(to, Vec3.atBottomCenterOf(home), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING);
		if (way == null) return false;
		letGo();
		Phase before = phase;
		phase = then;
		if (!(jabba.teleport(way) instanceof Jabba there)) {
			phase = before;
			return false;
		}
		there.job.site = there.blockPosition();
		there.job.plan = plan;
		there.job.patience = 1200 + 2 * PORTAL * 6; // enough to get home from the portal
		JabbaTrips.get(level.getServer()).at(there);
		return true;
	}

	/** Stops working and comes home. */
	public void recall(String why) {
		if (!active() || phase == Phase.BACK) return;
		if (phase == Phase.READY) {
			tell("forgets about " + planName + ".");
			end();
			return;
		}
		if (phase == Phase.BUILDING) gathered = false; // not to be built again somewhere else
		if (breaking != null) jabba.level().destroyBlockProgress(jabba.getId(), breaking, -1);
		phase = Phase.BACK;
		ServerPlayer owner = owner();
		double blocks = owner != null && owner.level() == jabba.level() ? jabba.distanceTo(owner) : distanceFromHome();
		patience = 1200 + (int) (blocks * 6); // a minute, and 0.3 seconds for each block: 5 minutes from 800 blocks away
		forget();
		tell(why + (abroad() ? " Coming home from the " + (away == Level.END ? "End." : "Nether.") : " Coming home from " + distanceFromHome() + " blocks away."));
	}

	private void forget() {
		queue.clear();
		breaking = next = roam = null;
		check = climb = 0;
		lastDistance = Double.MAX_VALUE;
	}

	/** Looks in many directions and takes the spot farthest from every player and their bed, in the right land. */
	private static @Nullable BlockPos farAway(ServerLevel level, BlockPos home, @Nullable Choice pick) {
		List<BlockPos> people = new ArrayList<>(List.of(home));
		for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
			if (p.level() == level) people.add(p.blockPosition());
			var bed = p.getRespawnConfig();
			if (bed != null && bed.respawnData().globalPos().dimension() == Level.OVERWORLD) people.add(bed.respawnData().globalPos().pos());
		}
		ToDoubleFunction<BlockPos> distance = pos -> people.stream().mapToDouble(p -> flat(p, pos)).min().orElseThrow();
		List<BlockPos> spots = new ArrayList<>();
		for (int i = 0; i < 24; i++) {
			double angle = level.getRandom().nextDouble() * Math.PI * 2, r = far * (1 + level.getRandom().nextDouble() * 0.5);
			BlockPos pos = home.offset((int) (Math.cos(angle) * r), 0, (int) (Math.sin(angle) * r));
			if (level.getWorldBorder().isWithinBounds(pos.getX(), pos.getZ(), 64)) spots.add(pos);
		}
		spots.sort(Comparator.comparingDouble(distance).reversed());
		for (BlockPos spot : spots.subList(0, Math.min(4, spots.size()))) {
			BlockPos pos = land(level, spot, pick);
			if (pos != null && distance.applyAsDouble(pos) >= Math.min(far * 0.9, distance.applyAsDouble(spot))) return pos;
		}
		return null;
	}

	/** The nearest place with the land that a pick is found in. */
	private static @Nullable BlockPos land(ServerLevel level, BlockPos from, @Nullable Choice pick) {
		if (pick == null || pick.land == null || pick.land.test(level.getUncachedNoiseBiome(from.getX() >> 2, 16, from.getZ() >> 2))) return from;
		// coarse on purpose: the server stands still while it looks. Only caves need a look at every height
		var chunks = level.getChunkSource();
		var found = pick.depth < SURFACE ? level.findClosestBiome3d(pick.land, from.atY(64), 4000, 128, 128)
			: chunks.getGenerator().getBiomeSource().findBiomeHorizontal(from.getX(), 64, from.getZ(), 4000, 32, pick.land, level.getRandom(), true, chunks.randomState());
		return found == null || !level.getWorldBorder().isWithinBounds(found.getFirst().getX(), found.getFirst().getZ(), 64) ? null : found.getFirst();
	}

	private static double flat(BlockPos a, BlockPos b) {
		return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
	}

	@Override
	public boolean canUse() {
		return busy();
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void stop() { // done, or a fight: back on the ground like any animal
		letGo();
	}

	@Override
	public void tick() {
		if (!busy()) return; // goals are stopped only every other tick: without this he comes home twice
		ServerLevel level = (ServerLevel) jabba.level();
		switch (phase) {
			case OUT -> {
				if (overland(level, site) && (away == null || step(Vec3.atBottomCenterOf(site)))) arrive(level);
			}
			case WORK -> {
				if (kind == Kind.FARM) farm(level);
				else if (errand(kind)) supply(level);
				else if (++worked > SHIFT) recall("worked long enough.");
				else work(level);
			}
			case BUILDING -> {
				if (kind == Kind.DESTROY) destroy(level);
				else build(level);
			}
			case READY -> {}
			case BACK -> {
				if (abroad()) { // back to where he came out
					if (fly(level, Vec3.atBottomCenterOf(site)) || --patience <= 0) cross(level, Phase.BACK);
					return;
				}
				ServerPlayer owner = owner();
				boolean there = owner != null && owner.level() == level && !owner.isSpectator();
				if (--patience <= 0 && there) {
					letGo();
					jabba.tryToTeleportToOwner(); // finds no room while the owner flies or swims: then he crawls on and tries again
					if (jabba.distanceToSqr(owner) < 64) {
						finish(true);
						return;
					}
				}
				if (!trail.isEmpty()) {
					if (step(Vec3.atBottomCenterOf(trail.getLast()))) trail.removeLast();
				} else {
					if (overland(level, there ? owner.blockPosition() : home) && step(there && owner.onGround() ? owner.position() : Vec3.atBottomCenterOf(there ? standing(level) : home))) finish(there);
				}
			}
		}
	}

	private void arrive(ServerLevel level) {
		if (kind == Kind.DESTROY) {
			phase = Phase.BUILDING;
			forget();
			return;
		}
		if (away != null) {
			if (!level.getBlockState(site).is(away == Level.END ? Blocks.END_PORTAL : Blocks.NETHER_PORTAL)) recall("found the portal gone.");
			else if (!cross(level, Phase.WORK)) recall("can't get through the portal.");
			return;
		}
		BlockPos ground = new BlockPos(site.getX(), surface(level, site.getX(), site.getZ()), site.getZ());
		Choice focus = focus();
		if (focus != null && focus.land != null && !focus.land.test(level.getBiome(site))) { // not this land yet
			goFarther(level, 1000);
			return;
		}
		if (livedIn(level) || task() == Kind.MINE && !level.getFluidState(ground.below()).isEmpty()) {
			goFarther(level, 96);
			return;
		}
		site = ground;
		phase = Phase.WORK;
		forget();
		if (task() == Kind.MINE) next = site;
	}

	private boolean livedIn(ServerLevel level) {
		int r = JabbaTrips.RADIUS;
		for (int x = -r; x <= r; x++)
			for (int z = -r; z <= r; z++) {
				var chunk = level.getChunkSource().getChunkNow((site.getX() >> 4) + x, (site.getZ() >> 4) + z);
				if (chunk != null && chunk.getInhabitedTime() > LIVED_IN) return true;
			}
		return false;
	}

	private void goFarther(ServerLevel level, int blocks) {
		if (errand(kind) && moves >= 12) {
			settle();
			return;
		}
		trail.clear();
		deep = false;
		blocks += moves * 32; // the same kind of land again would lead him back to the same spot
		double x = site.getX() - home.getX(), z = site.getZ() - home.getZ(), d = Math.max(1, Math.hypot(x, z));
		BlockPos far = site.offset((int) (x / d * blocks), 0, (int) (z / d * blocks)), right = land(level, far, focus()), on = right == null ? far : right;
		moves++;
		if (!level.getWorldBorder().isWithinBounds(on.getX(), on.getZ(), 64)) {
			recall("is at the end of the world.");
			return;
		}
		site = on;
		phase = Phase.OUT;
		forget();
	}

	// ---------------------------------------------------------------- crawling

	/** Crawls over land towards a place. True once he is there (horizontally). */
	private boolean overland(ServerLevel level, BlockPos to) {
		double x = to.getX() + 0.5 - jabba.getX(), z = to.getZ() + 0.5 - jabba.getZ(), distance = Math.hypot(x, z);
		if (distance < 1.5) return true;
		x /= distance;
		z /= distance;
		if (climb > 0) {
			climb--;
			climbOver(level, x, z);
			return false;
		}
		letGo();
		if (check % 10 == 0) { // looking for a way is slow, above all where there is none
			double ahead = Math.min(distance, 14);
			int wx = Mth.floor(jabba.getX() + x * ahead), wz = Mth.floor(jabba.getZ() + z * ahead);
			if (JabbaTrips.ready(level, wx, wz)) jabba.getNavigation().moveTo(wx + 0.5, surface(level, wx, wz), wz + 0.5, 2);
		}
		if (++check >= 40) { // hardly got anywhere in two seconds: a cliff, water or a wall
			if (lastDistance - distance < 5) climb = 50;
			lastDistance = distance;
			check = 0;
		}
		return false;
	}

	/** Like a slug: straight up cliffs and walls, and across water. */
	private void climbOver(ServerLevel level, double x, double z) {
		Vec3 at = jabba.position(), to = at.add(x * SPEED, 0, z * SPEED);
		int cx = Mth.floor(to.x), cz = Mth.floor(to.z);
		if (!JabbaTrips.ready(level, cx, cz)) return; // still being made
		double ground = surface(level, cx, cz);
		if (ground > at.y + SPEED) {
			climb = Math.max(climb, 10); // all the way over the top, or he falls back down and starts again
			step(new Vec3(at.x, ground, at.z));
		} else step(new Vec3(to.x, Math.max(ground, at.y - SPEED), to.z));
		jabba.setYRot((float) (Mth.atan2(z, x) * Mth.RAD_TO_DEG) - 90);
		jabba.setYBodyRot(jabba.getYRot());
	}

	/** Moves him a little straight towards a point, through anything. True once he is there. */
	private boolean step(Vec3 to) {
		return step(to, SPEED);
	}

	private boolean step(Vec3 to, double speed) {
		Vec3 way = to.subtract(jabba.position());
		double distance = way.length();
		jabba.getNavigation().stop();
		jabba.setNoGravity(true);
		jabba.noPhysics = true;
		jabba.setDeltaMovement(Vec3.ZERO);
		jabba.resetFallDistance();
		if (way.horizontalDistanceSqr() > 0.001) {
			jabba.setYRot((float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90);
			jabba.setYBodyRot(jabba.getYRot());
			jabba.setYHeadRot(jabba.getYRot());
		}
		Vec3 there = distance <= speed ? to : jabba.position().add(way.scale(speed / distance));
		if (!JabbaTrips.ready((ServerLevel) jabba.level(), Mth.floor(there.x), Mth.floor(there.z))) return false; // still being made
		jabba.setPos(there);
		return distance <= speed;
	}

	/** The same in the Nether and the End, where he has to wait for the land ahead. */
	private boolean fly(ServerLevel level, Vec3 to) {
		Vec3 ahead = jabba.position().add(to.subtract(jabba.position()).normalize().scale(16));
		return step(JabbaTrips.ready(level, Mth.floor(ahead.x), Mth.floor(ahead.z)) ? to : jabba.position()) && jabba.position().distanceToSqr(to) < 1;
	}

	private void letGo() {
		jabba.setNoGravity(false);
		jabba.noPhysics = false;
	}

	/** Where he can stand in a column: on the ground or on water, not on top of trees. */
	private static int surface(ServerLevel level, int x, int z) {
		var pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
		while (pos.getY() > level.getMinY()) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)) break;
			pos.move(0, -1, 0);
		}
		return pos.getY() + 1;
	}

	// ---------------------------------------------------------------- working

	/** Breaks what he needs at this stop, crafts, and goes on to the next one. */
	private void supply(ServerLevel level) {
		if (kind == Kind.BUILD && plan() == null) {
			recall("lost the schematic.");
			return;
		}
		Stop stop = leg();
		if (fetched < stop.need) {
			if (++worked > 2 * SHIFT) settle();
			else if (hardy()) hunt(level);
			else work(level);
			return;
		}
		if (hardy()) step(jabba.position());
		else letGo();
		if (crafted % 20 == 0) jabba.swingForAttack(InteractionHand.MAIN_HAND);
		if (++crafted < stop.craft) return;
		if (turn + 1 < stops().size()) {
			onward(level);
			return;
		}
		if (kind == Kind.BUILD) {
			gathered = true;
			recall("has everything for " + planName + ".");
			return;
		}
		boolean room = true;
		for (int left = fetchCount, most = fetch.getDefaultMaxStackSize(); left > 0; left -= most) room &= jabba.storage.addItem(new ItemStack(fetch, Math.min(left, most))).isEmpty();
		recall(room ? "has everything you asked for." : "can't carry any more.");
	}

	private void onward(ServerLevel level) {
		turn++;
		worked = moves = lane = stuck = aside = broken = fetched = crafted = 0;
		deep = turnRight = false;
		trail.clear();
		forget();
		var to = leg().level;
		if (to == level.dimension()) {
			if (abroad()) return;
			BlockPos at = jabba.blockPosition(), near = land(level, at, leg().choice);
			site = near == null ? at : near;
			phase = Phase.OUT;
			return;
		}
		var overworld = level.getServer().overworld();
		BlockPos portal = to == Level.END ? JabbaTrips.get(level.getServer()).endPortal(overworld, home) : gate;
		if (portal == null) {
			recall("does not find the portal any more.");
			return;
		}
		if (!abroad()) {
			away = to;
			site = portal;
			phase = Phase.OUT;
		} else if (!cross(level, Phase.OUT)) recall("can't get through the portal.");
		else if (overworld.getEntity(jabba.getUUID()) instanceof Jabba there) {
			there.job.away = to;
			there.job.site = portal;
		}
	}

	/** He does not find enough here: the rest only takes him time, longer than it would have to break it. */
	private void settle() {
		Stop stop = leg();
		phase = Phase.WORK;
		forget();
		moves = 0;
		crafted = -Math.min(72_000, (stop.need - fetched) * (kind == Kind.BUILD ? 40 : 240));
		fetched = stop.need;
		tell("does not find enough " + stop.choice.icon.getName().getString() + " and tries to get the rest some other way.");
	}

	/** The Nether, the End, plants and caves: through rock and over lava to every block he wants. */
	private void hunt(ServerLevel level) {
		if (breaking != null) {
			breakOn(level);
			return;
		}
		if (focus().icon == Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE) && shear(level)) return;
		if (!queue.isEmpty()) {
			BlockPos target = queue.getLast();
			if (!wanted(level.getBlockState(target))) queue.removeLast();
			else if (jabba.position().distanceToSqr(Vec3.atBottomCenterOf(target)) > REACH * REACH) fly(level, Vec3.atBottomCenterOf(target));
			else {
				queue.removeLast();
				start(level, target);
			}
			return;
		}
		if (roam != null) {
			boolean there = fly(level, Vec3.atBottomCenterOf(roam));
			if (!there && ++check % 40 != 0) return;
			if (look(level) || there) roam = null;
			return;
		}
		int depth = focus().depth;
		if (!abroad() && depth < SURFACE && Math.abs(jabba.getY() - depth) > 24 && focus().land == null) {
			roam = jabba.blockPosition().atY(depth);
			return;
		}
		if (look(level)) return;
		if (++moves > 80) {
			settle();
			return;
		}
		BlockPos at = jabba.blockPosition(), right = focus().land == null || focus().land.test(level.getBiome(at)) ? null : land(level, at, focus());
		if (right != null && right.distSqr(at) > 256) roam = abroad() ? right : right.atY(depth < SURFACE ? Math.max(right.getY(), -40) : 80);
		else if (away == Level.END && moves == 1) roam = new BlockPos(56, 60, 0); // the edge of the island
		else { // on, away from where he came in
			double angle = (flat(at, site) < 8 ? level.getRandom().nextDouble() * 6.28 : Math.atan2(at.getZ() - site.getZ(), at.getX() - site.getX())) + level.getRandom().nextDouble() - 0.5;
			int y = away == Level.END ? 60 : 35 + level.getRandom().nextInt(60);
			int x = at.getX() + (int) (Math.cos(angle) * 40), z = at.getZ() + (int) (Math.sin(angle) * 40);
			roam = new BlockPos(x, abroad() ? y : depth != SURFACE ? depth : JabbaTrips.ready(level, x, z) ? surface(level, x, z) : at.getY(), z);
		}
	}

	/** Goes to the nearest sheep and shears it, but none that somebody keeps. False if there is none. */
	private boolean shear(ServerLevel level) {
		Sheep sheep = level.getEntitiesOfClass(Sheep.class, jabba.getBoundingBox().inflate(40), s -> s.readyForShearing() && !s.isLeashed() && !s.hasCustomName() && level.getChunkAt(s.blockPosition()).getInhabitedTime() <= LIVED_IN)
			.stream().min(Comparator.comparingDouble(jabba::distanceToSqr)).orElse(null);
		if (sheep == null) return false;
		moves = 0;
		roam = null;
		if (jabba.distanceToSqr(sheep) > REACH * REACH) {
			fly(level, sheep.position());
			return true;
		}
		jabba.swingForAttack(InteractionHand.MAIN_HAND);
		level.playSound(null, sheep, net.minecraft.sounds.SoundEvents.SHEEP_SHEAR, net.minecraft.sounds.SoundSource.NEUTRAL, 1, 1);
		sheep.setSheared(true);
		fetched += 1 + level.getRandom().nextInt(3);
		return true;
	}

	/** Fills the queue with what he wants around him, nearest last, but not from where somebody lives. */
	private boolean look(ServerLevel level) {
		BlockPos at = jabba.blockPosition();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-16, -16, -16), at.offset(16, 16, 16))) {
			var chunk = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
			if (chunk != null && chunk.getInhabitedTime() <= LIVED_IN && wanted(chunk.getBlockState(p))) queue.add(p.immutable());
		}
		queue.sort(Comparator.<BlockPos>comparingDouble(p -> p.distSqr(at)).reversed());
		if (queue.size() > 64) queue.subList(0, queue.size() - 64).clear();
		if (!queue.isEmpty()) moves = 0;
		return !queue.isEmpty();
	}

	/**
	 * Builds it block by block: stage 0 clears the spot, 1 puts every block in its place, 2 and 3 put right what is not
	 * as drawn, and 4 counts what is still missing.
	 */
	private void build(ServerLevel level) {
		if (plan() == null) {
			recall("lost the schematic.");
			return;
		}
		if (stage == 4) {
			int missing = 0;
			for (int i = 0; i < plan.blocks; i++) {
				BlockPos pos = plan.pos(corner, plan.building[i], planTurn);
				if (JabbaTrips.ready(level, pos.getX(), pos.getZ()) && !level.getBlockState(pos).is(plan.state(plan.building[i], planTurn).getBlock())) missing++;
			}
			gathered = false;
			recall("finished " + planName + ": " + (missing == 0 ? "all " + plan.blocks + " blocks are in their place." : plan.blocks - missing + " of " + plan.blocks + " blocks are in their place, " + missing + " would not stay."));
			return;
		}
		int[] order = stage == 0 ? plan.clearing : plan.building;
		int end = stage == 0 ? order.length : plan.blocks, changes = changes();
		boolean now = stage > 1 || ++pace % (stage == 0 ? CLEAR_PACE : BUILD_PACE) == 0;
		for (int looked = 0; now && looked < 4096 && changes > 0 && cursor < end; looked++) {
			int cell = order[cursor];
			BlockPos pos = plan.pos(corner, cell, planTurn);
			if (!JabbaTrips.ready(level, pos.getX(), pos.getZ()) || flat(pos, jabba.blockPosition()) > 40) break; // he has to get there first
			cursor++;
			BlockState wanted = plan.state(cell, planTurn), there = level.getBlockState(pos);
			if (wanted == null || wanted == there || there.getDestroySpeed(level, pos) < 0) continue;
			if (stage == 0) {
				if (there.isAir()) continue;
				clear(level, pos);
			} else {
				if (stage > 1 && JabbaPlan.rare(wanted)) continue; // somebody took it: no second one for free
				level.setBlock(pos, wanted, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
				if (stage == 1 && cursor % 4 == 0) {
					var sound = wanted.getSoundType();
					level.playSound(null, pos, sound.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, 0.4F, sound.getPitch() * 0.8F);
				}
				repaired++;
			}
			changes--;
		}
		if (cursor < end) {
			step(Vec3.atBottomCenterOf(plan.pos(corner, order[cursor], planTurn).above()));
			if (now) jabba.swingForAttack(InteractionHand.MAIN_HAND);
			return;
		}
		stage = stage >= 2 && repaired == 0 ? 4 : stage + 1;
		cursor = repaired = 0;
	}

	/** How many blocks he does at once: big ones would take him days. */
	private int changes() {
		return Math.max(1, Math.max(plan.blocks, plan.clearing.length / 8) / 12000);
	}

	/**
	 * Makes the place what it was: stage 0 takes everything away from the top to the ground, 1 puts the old land back, 2
	 * lets the land around notice, so that water runs off and nothing hangs in the air. His own blocks are gone for good;
	 * what somebody else put there falls out as an item. Without the old land he only takes his own blocks.
	 */
	private void destroy(ServerLevel level) {
		if (plan() == null) {
			recall("forgot what " + planName + " looked like.");
			return;
		}
		BlockState[] land = land();
		if (stage == 1 && land == null) stage = 2;
		int[] order = stage == 2 ? plan.building : plan.clearing;
		int end = stage == 2 ? plan.blocks : order.length, changes = changes();
		boolean now = stage == 2 || ++pace % CLEAR_PACE == 0;
		for (int looked = 0; now && looked < (stage < 2 ? 4096 : 512) && changes > 0 && cursor < end; looked++) {
			int cell = order[stage == 0 ? cursor : end - 1 - cursor];
			BlockPos pos = plan.pos(corner, cell, planTurn);
			if (!JabbaTrips.ready(level, pos.getX(), pos.getZ()) || flat(pos, jabba.blockPosition()) > 40) break; // he has to get there first
			cursor++;
			BlockState built = plan.state(cell, planTurn), there = level.getBlockState(pos);
			if (stage == 2) {
				there.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
				level.updateNeighborsAt(pos, there.getBlock());
				continue;
			}
			if (built == null || there.getDestroySpeed(level, pos) < 0) continue; // he left that alone
			if (stage == 1) {
				if (there == land[cell]) continue;
				level.setBlock(pos, land[cell], Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
				changes--;
				continue;
			}
			if (there.isAir() || land != null && there == land[cell]) continue;
			boolean his = !built.isAir() && same(built, there);
			if (!his && land == null) {
				if (!built.isAir() && there.getFluidState().isEmpty()) broken++;
				continue;
			}
			if (!his) Block.dropResources(there, level, pos);
			else {
				repaired++;
				level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(there));
			}
			clear(level, pos);
			changes--;
		}
		if (cursor < end) {
			step(Vec3.atBottomCenterOf(plan.pos(corner, order[stage == 0 ? cursor : end - 1 - cursor], planTurn).above()));
			if (now) jabba.swingForAttack(InteractionHand.MAIN_HAND);
			return;
		}
		cursor = 0;
		if (stage++ < 2) return;
		builds().stream().filter(b -> b.id.equals(wreck)).forEach(this::forget);
		recall("tore down " + planName + ": " + repaired + " blocks are gone" + (land != null ? ", and the land is as it was." : broken == 0 ? "." : ", " + broken + " that were changed since stay."));
	}

	/** Still the block he put there, if perhaps overgrown, trodden or rusty by now. */
	private static boolean same(BlockState put, BlockState there) {
		return there.is(put.getBlock()) || soil(put) && soil(there) || WeatheringCopper.getFirst(put.getBlock()) == WeatheringCopper.getFirst(there.getBlock());
	}

	private static boolean soil(BlockState state) {
		return state.is(BlockTags.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH);
	}

	/** Takes a block away, and nobody gets it; only what is in a chest falls out. */
	private static void clear(ServerLevel level, BlockPos pos) {
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
	}

	private void work(ServerLevel level) {
		if (!errand(kind) && !takeTool(kind)) {
			recall("has no tool left for this.");
			return;
		}
		if (!errand(kind) && jabba.storage.getItems().stream().noneMatch(ItemStack::isEmpty)) {
			recall("can't carry any more.");
			return;
		}
		if (breaking != null) {
			breakOn(level);
			return;
		}
		int picks = picks(kind).size(), now = (int) ((double) worked / SHIFT * picks);
		if (!errand(kind) && now > turn && now < picks) { // on to the next pick: deeper down, or in another land
			turn = now;
			deep = false;
			lane = aside = 0;
			forget();
			if (!site.equals(land(level, site, focus()))) {
				site = jabba.blockPosition();
				goFarther(level, 0);
				return;
			}
		}
		if (next != null) {
			if (!step(Vec3.atBottomCenterOf(next))) return;
			if (task() == Kind.MINE) trail.add(next);
			next = null;
		} else if (task() == Kind.MINE) mine(level);
		else gather(level);
	}

	private ItemStack tool() {
		if (errand(kind)) return new ItemStack(task() == Kind.CHOP ? Items.IRON_AXE : task() == Kind.DIG ? Items.IRON_SHOVEL : task() == Kind.GATHER ? Items.DIAMOND_PICKAXE : Items.IRON_PICKAXE);
		return jabba.getItemBySlot(EquipmentSlot.OFFHAND);
	}

	/** Puts a fitting tool from his pack into his tool slot, if there is none. */
	private boolean takeTool(Kind job) {
		ItemStack held = tool();
		if (fits(held, job)) return true;
		for (int i = 0; i < jabba.storage.getContainerSize(); i++) {
			ItemStack stack = jabba.storage.getItem(i);
			if (!fits(stack, job)) continue;
			jabba.storage.setItem(i, held);
			jabba.setItemSlot(EquipmentSlot.OFFHAND, stack);
			jabba.setGuaranteedDrop(EquipmentSlot.OFFHAND);
			return true;
		}
		return false;
	}

	private boolean fits(ItemStack stack, Kind job) {
		return stack.is(job.tools) && picks(job).stream().map(c -> c.icon.defaultBlockState()).allMatch(s -> !s.requiresCorrectToolForDrops() || stack.isCorrectToolForDrops(s));
	}

	private void mine(ServerLevel level) {
		BlockPos at = jabba.blockPosition();
		ItemStack tool = tool();
		BlockPos ore = null;
		Choice focus = focus();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-ORE_REACH, -ORE_REACH, -ORE_REACH), at.offset(ORE_REACH, ORE_REACH, ORE_REACH)))
			if ((focus != null && focus.is.test(level.getBlockState(p)) || level.getBlockState(p).is(ConventionalBlockTags.ORES) && wanted(level.getBlockState(p))) && tool.isCorrectToolForDrops(level.getBlockState(p)) && safe(level, p)
				&& (ore == null || p.distSqr(at) < ore.distSqr(at))) ore = p.immutable();
		if (ore != null) {
			start(level, ore);
			return;
		}
		if (!deep && aside == 0) {
			int depth = focus != null ? Math.min(focus.depth, site.getY() - 4) : tool.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState()) ? -50 : tool.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState()) ? 16 : 44;
			BlockPos below = at.below();
			if (at.getY() <= depth || level.getBlockState(below).getDestroySpeed(level, below) < 0) deep = true; // deep enough, or bedrock
			else if (open(level, below)) next = below;
			else if (safe(level, below)) start(level, below);
			else if (at.getY() > site.getY() - 12) { // water right under the surface: another place
				goFarther(level, 48);
			} else if (++stuck > 12) deep = true;
			else aside = 4; // round the water or lava
			return;
		}
		moves = 0;
		BlockPos ahead = at.relative(heading);
		for (BlockPos p : new BlockPos[] {ahead.above(), ahead}) {
			if (open(level, p)) continue;
			if (!safe(level, p)) {
				turn(true);
				return;
			}
			start(level, p);
			return;
		}
		if (Math.max(Math.abs(ahead.getX() - site.getX()), Math.abs(ahead.getZ() - site.getZ())) > SITE) {
			turn(true);
			return;
		}
		next = ahead;
		if (aside > 0) aside--;
		else if (lane > 0 && --lane == 0) turn(false);
	}

	/** At the end of a tunnel: a few blocks sideways, then back the other way. */
	private void turn(boolean end) {
		if (end && ++stuck > 40) {
			stuck = 0;
			goFarther((ServerLevel) jabba.level(), 48);
			return;
		}
		if (end && lane > 0) { // the way aside is blocked as well: the other side then
			turnRight = !turnRight;
			heading = heading.getOpposite();
		} else heading = turnRight ? heading.getClockWise() : heading.getCounterClockWise();
		if (end) lane = LANE;
		else turnRight = !turnRight;
	}

	/** Trees for the axe; sand, gravel and clay for the shovel. */
	private void gather(ServerLevel level) {
		if (queue.isEmpty() && !scan(level)) {
			goFarther(level, 48);
			return;
		}
		BlockPos target = queue.getLast();
		if (!wanted(level.getBlockState(target))) {
			queue.removeLast();
			return;
		}
		if (flat(target, jabba.blockPosition()) > 2.5) climbOver(level, direction(target).x, direction(target).z);
		else if (Math.abs(target.getY() - jabba.getY()) > REACH) step(new Vec3(jabba.getX(), target.getY(), jabba.getZ()));
		else {
			queue.removeLast();
			start(level, target);
		}
	}

	private Vec3 direction(BlockPos to) {
		return new Vec3(to.getX() + 0.5 - jabba.getX(), 0, to.getZ() + 0.5 - jabba.getZ()).normalize();
	}

	private boolean wanted(BlockState state) {
		List<Choice> picks = picks(kind);
		if (!picks.isEmpty()) return picks.stream().anyMatch(c -> c.is.test(state));
		return kind == Kind.MINE ? state.is(ConventionalBlockTags.ORES) : task() == Kind.CHOP ? state.is(BlockTags.LOGS)
			: state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY) || state.is(Blocks.MUD)
			|| moves >= 6 && (state.is(BlockTags.DIRT) || state.is(Blocks.GRASS_BLOCK)); // nothing better anywhere
	}

	/** Fills the queue with what he wants around here, nearest last. */
	private boolean scan(ServerLevel level) {
		var pos = new BlockPos.MutableBlockPos();
		BlockPos at = jabba.blockPosition();
		for (int x = at.getX() - 20; x <= at.getX() + 20; x++)
			for (int z = at.getZ() - 20; z <= at.getZ() + 20; z++) {
				if (!JabbaTrips.ready(level, x, z)) continue;
				int top = level.getHeight(task() == Kind.DIG ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
				if (task() == Kind.DIG && level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1 - top > REACH) continue; // under deep water, or a tree
				BlockState crown = level.getBlockState(pos.set(x, top, z));
				// only trees that grew: wood under leaves that nobody placed
				if (task() == Kind.CHOP && !(crown.is(BlockTags.LEAVES) && !crown.getValueOrElse(BlockStateProperties.PERSISTENT, true))) continue;
				for (int y = top; y > top - (task() == Kind.CHOP ? 32 : 3); y--)
					if (wanted(level.getBlockState(pos.set(x, y, z)))) queue.add(pos.immutable());
					else if (task() == Kind.DIG) break;
			}
		// shovel from the top down, chop from the bottom up
		queue.sort(Comparator.<BlockPos>comparingInt(p -> (int) flat(p, at)).thenComparingInt(p -> task() == Kind.DIG ? -p.getY() : p.getY()).reversed());
		if (!queue.isEmpty()) moves = 0;
		return !queue.isEmpty();
	}

	private static boolean open(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
	}

	/** A natural block he may break without letting water or lava in. */
	private static boolean safe(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || !level.getFluidState(pos).isEmpty()) return false;
		if (!state.is(BlockTags.MINEABLE_WITH_PICKAXE) && !state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return false;
		for (Direction d : Direction.values()) if (!level.getFluidState(pos.relative(d)).isEmpty()) return false;
		return true;
	}

	private void start(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		boolean fits = !state.requiresCorrectToolForDrops() || tool().isCorrectToolForDrops(state);
		breaking = pos;
		breakTicks = 0; // as fast as a player when he is sent for things, else twice as fast
		breakTime = Mth.clamp(Mth.ceil(state.getDestroySpeed(level, pos) * (fits ? 15 : 50) * (errand(kind) ? 2 : 1) / tool().getDestroySpeed(state)), 2, 100);
	}

	private void breakOn(ServerLevel level) {
		BlockPos pos = breaking;
		step(jabba.position());
		jabba.getLookControl().setLookAt(Vec3.atCenterOf(pos));
		if (breakTicks % 8 == 0) jabba.swingForAttack(InteractionHand.OFF_HAND);
		if (++breakTicks < breakTime) {
			level.destroyBlockProgress(jabba.getId(), pos, breakTicks * 10 / breakTime);
			return;
		}
		breaking = null;
		level.destroyBlockProgress(jabba.getId(), pos, -1);
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) return;
		ItemStack tool = tool();
		List<ItemStack> drops = state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state) ? List.of() : Block.getDrops(state, level, pos, null, jabba, tool);
		if (!level.destroyBlock(pos, false, jabba)) return;
		tool.hurtAndBreak(1, jabba, EquipmentSlot.OFFHAND);
		if (broken++ == 0) tell("starts to " + kind.label.toLowerCase(java.util.Locale.ROOT) + " at " + site.getX() + ", " + site.getZ() + ", " + distanceFromHome() + " blocks away.");
		if (errand(kind)) { // it goes into what he crafts
			if (wanted(state)) fetched++;
			return;
		}
		// what he only dug through: a stack of each kind is enough, and nothing if he was sent for something else
		int enough = wanted(state) ? Integer.MAX_VALUE : focus() != null ? 0 : 64;
		for (ItemStack drop : drops) {
			ItemStack left = jabba.storage.countItem(drop.getItem()) >= enough ? drop : jabba.storage.addItem(drop);
			if (!left.isEmpty()) Block.popResource(level, pos, left);
		}
	}

	// ---------------------------------------------------------------- farming

	/** Plants he can look after, grown or not. */
	private static boolean planted(ServerLevel level, BlockPos pos, BlockState s) {
		return s.getBlock() instanceof CropBlock || s.is(Blocks.NETHER_WART) || s.is(Blocks.COCOA) || s.is(Blocks.SWEET_BERRY_BUSH)
			|| s.getBlock() instanceof StemBlock || s.getBlock() instanceof AttachedStemBlock || tall(s);
	}

	/** Those of which the lowest block stays, and grows again. */
	private static boolean tall(BlockState s) {
		return s.is(Blocks.SUGAR_CANE) || s.is(Blocks.CACTUS) || s.is(Blocks.BAMBOO);
	}

	private static boolean ripe(ServerLevel level, BlockPos pos, BlockState s) {
		if (s.getBlock() instanceof CropBlock crop) return crop.isMaxAge(s);
		if (s.is(Blocks.NETHER_WART)) return s.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE;
		if (s.is(Blocks.COCOA)) return s.getValue(CocoaBlock.AGE) == CocoaBlock.MAX_AGE;
		if (s.is(Blocks.SWEET_BERRY_BUSH)) return s.getValue(SweetBerryBushBlock.AGE) == SweetBerryBushBlock.MAX_AGE;
		if (tall(s)) return level.getBlockState(pos.below()).is(s.getBlock()) && !level.getBlockState(pos.above()).is(s.getBlock()); // from the top down
		return (s.is(Blocks.PUMPKIN) || s.is(Blocks.MELON)) && Direction.Plane.HORIZONTAL.stream().anyMatch(d -> { // not one that somebody put there
			BlockState stem = level.getBlockState(pos.relative(d));
			return stem.getBlock() instanceof AttachedStemBlock && stem.getValue(AttachedStemBlock.FACING) == d.getOpposite();
		});
	}

	/** What stands there after the harvest. */
	private static BlockState replanted(BlockState s) {
		if (s.getBlock() instanceof CropBlock crop) return crop.getStateForAge(0);
		if (s.is(Blocks.COCOA)) return s.setValue(CocoaBlock.AGE, 0);
		if (s.is(Blocks.SWEET_BERRY_BUSH)) return s.setValue(SweetBerryBushBlock.AGE, 1);
		return s.is(Blocks.NETHER_WART) ? s.getBlock().defaultBlockState() : Blocks.AIR.defaultBlockState();
	}

	private interface Plant {
		boolean test(ServerLevel level, BlockPos pos, BlockState state);
	}

	private static List<BlockPos> field(ServerLevel level, BlockPos middle, Plant which) {
		List<BlockPos> found = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-FIELD, -FIELD_HEIGHT, -FIELD), middle.offset(FIELD, FIELD_HEIGHT, FIELD)))
			if (JabbaTrips.ready(level, pos.getX(), pos.getZ()) && which.test(level, pos, level.getBlockState(pos))) found.add(pos.immutable());
		return found;
	}

	private void farm(ServerLevel level) {
		jabba.resetFallDistance(); // or he would trample it
		if (--pace > 0) return;
		if (lid != null) {
			lid(level, lid, false);
			lid = null;
		}
		if (next == null) {
			ItemStack carried = jabba.storage.getItems().stream().filter(s -> !s.isEmpty() && crops.contains(s.getItem())).findFirst().orElse(ItemStack.EMPTY);
			if (queue.isEmpty() && !full) queue.addAll(field(level, home, JabbaJob::ripe));
			boolean packed = jabba.storage.getItems().stream().noneMatch(ItemStack::isEmpty);
			unloading = !(level.getBlockEntity(chests.getFirst()) instanceof ChestBlockEntity) || !carried.isEmpty() && (packed || queue.isEmpty());
			if (unloading) {
				next = chest(level, carried);
				if (next == null) {
					if (!full) tell("has no more room in his chests at your farm. Empty them and he goes on.");
					full = true;
				} else full = false;
			} else {
				full = false;
				next = queue.stream().min(Comparator.comparingDouble(p -> p.distToCenterSqr(jabba.position()))).orElse(null);
				queue.remove(next);
			}
			if (next == null) {
				letGo();
				queue.clear();
				pace = 100;
				return;
			}
		}
		if (!step(Vec3.atBottomCenterOf(next), 0.3) && jabba.distanceToSqr(Vec3.atBottomCenterOf(next)) > 2.5) return;
		BlockPos at = next;
		next = null;
		if (unloading) unload(level, at);
		else harvest(level, at);
	}

	private void harvest(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!ripe(level, pos, state)) return; // somebody was faster
		List<ItemStack> drops = Block.getDrops(state, level, pos, null);
		BlockState after = replanted(state);
		if (!after.isAir() && !after.is(Blocks.SWEET_BERRY_BUSH)) { // one of the seeds goes back into the ground
			ItemStack seed = drops.stream().filter(s -> s.is(state.getBlock().asItem())).findFirst().orElse(ItemStack.EMPTY);
			if (seed.isEmpty()) after = Blocks.AIR.defaultBlockState();
			seed.shrink(1);
		}
		jabba.swingForAttack(InteractionHand.MAIN_HAND);
		level.levelEvent(2001, pos, Block.getId(state));
		level.setBlock(pos, after, Block.UPDATE_ALL);
		for (ItemStack drop : drops) {
			if (drop.isEmpty()) continue;
			crops.add(drop.getItem());
			ItemStack left = jabba.storage.addItem(drop);
			if (!left.isEmpty()) Block.popResource(level, pos, left);
		}
		pace = 6;
	}

	/** One of his chests with room for this, or the spot for a new one. Null if he has enough of them, or finds no spot. */
	private @Nullable BlockPos chest(ServerLevel level, ItemStack what) {
		for (BlockPos pos : chests)
			if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest) || IntStream.range(0, chest.getContainerSize()).mapToObj(chest::getItem)
				.anyMatch(s -> s.isEmpty() || ItemStack.isSameItemSameComponents(s, what) && s.getCount() < s.getMaxStackSize())) return pos;
		return chests.size() < CHESTS && addChest(level) ? chests.getLast() : null;
	}

	/** Picks the spot nearest to the plants for another chest: on firm ground, where nothing is and nothing grows. */
	private boolean addChest(ServerLevel level) {
		List<BlockPos> plants = field(level, home, JabbaJob::planted);
		if (plants.isEmpty()) return false;
		BlockPos middle = chests.isEmpty() ? plants.stream().min(Comparator.comparingDouble(p -> p.distSqr(home))).get() : chests.getFirst();
		BlockPos spot = BlockPos.betweenClosedStream(middle.offset(-8, -2, -8), middle.offset(8, 2, 8)).filter(p -> !chests.contains(p) && roomForChest(level, p))
			.map(BlockPos::immutable).min(Comparator.comparingDouble(p -> p.distSqr(middle))).orElse(null);
		return spot != null && chests.add(spot);
	}

	private static boolean roomForChest(ServerLevel level, BlockPos pos) {
		BlockPos under = pos.below();
		BlockState ground = level.getBlockState(under), there = level.getBlockState(pos);
		return JabbaTrips.ready(level, pos.getX(), pos.getZ()) && there.canBeReplaced() && there.getFluidState().isEmpty() && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
			&& ground.isFaceSturdy(level, under, Direction.UP) && !ground.is(Blocks.FARMLAND) && !ground.is(Blocks.SOUL_SAND)
			&& Direction.Plane.HORIZONTAL.stream().map(d -> level.getBlockState(pos.relative(d))).noneMatch(s -> s.getBlock() instanceof StemBlock || s.getBlock() instanceof AttachedStemBlock || s.is(Blocks.CACTUS)); // it would be in their way
	}

	/** Puts what he harvested into a chest of his, which he puts down first if it is not there. */
	private void unload(ServerLevel level, BlockPos pos) {
		if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity)) {
			if (!roomForChest(level, pos)) { // somebody built there
				chests.remove(pos);
				if (chests.isEmpty() && !addChest(level)) recall("finds no room for his chest any more.");
				return;
			}
			level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
			level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1, 0.8F);
		}
		if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) return;
		for (int i = 0; i < jabba.storage.getContainerSize(); i++)
			if (crops.contains(jabba.storage.getItem(i).getItem())) jabba.storage.setItem(i, HopperBlockEntity.addItem(null, chest, jabba.storage.getItem(i), null));
		lid(level, pos, true);
		lid = pos;
		pace = 12;
	}

	private static void lid(ServerLevel level, BlockPos pos, boolean open) {
		if (!level.getBlockState(pos).is(Blocks.CHEST)) return;
		level.blockEvent(pos, Blocks.CHEST, 1, open ? 1 : 0);
		level.playSound(null, pos, open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 1);
	}

	// ---------------------------------------------------------------- home again

	/** Back to his owner wherever they are now, or to where he left and sits down there. */
	private void finish(boolean there) {
		letGo();
		if (kind == Kind.BUILD) {
			if (gathered) {
				phase = Phase.READY;
				forget();
				JabbaTrips.get(((ServerLevel) jabba.level()).getServer()).done(jabba);
				tell("is back with everything for " + planName + ". Sneak and right-click him and press Build to pick the spot.");
			} else end();
			jabba.setOrderedToSit(!there);
			return;
		}
		Map<Component, Integer> haul = new LinkedHashMap<>();
		for (ItemStack stack : jabba.storage.getItems()) if (!stack.isEmpty() && !stack.isDamageableItem()) haul.merge(stack.getItemName(), stack.getCount(), Integer::sum);
		MutableComponent list = Component.empty();
		haul.forEach((name, count) -> list.append(list.getSiblings().isEmpty() ? "" : ", ").append(count + " ").append(name));
		tell(Component.literal("is back with ").append(haul.isEmpty() ? Component.literal("nothing") : list).append("."));
		end();
		jabba.setOrderedToSit(!there);
	}

	private BlockPos standing(ServerLevel level) {
		return new BlockPos(jabba.getBlockX(), surface(level, jabba.getBlockX(), jabba.getBlockZ()), jabba.getBlockZ());
	}

	private @Nullable ServerPlayer owner() {
		var owner = jabba.getOwnerReference();
		return owner == null ? null : ((ServerLevel) jabba.level()).getServer().getPlayerList().getPlayer(owner.getUUID());
	}

	/** Forgets the job without another word. */
	void end() {
		if (!active()) return;
		if (kind == Kind.BUILD) forgetPlan();
		plan = null;
		stops = null;
		land = null;
		kind = Kind.NONE;
		trail.clear();
		forget();
		JabbaTrips.get(((ServerLevel) jabba.level()).getServer()).done(jabba);
	}

	private void tell(String what) {
		tell(Component.literal(what));
	}

	void tell(Component what) {
		ServerPlayer player = owner();
		if (player != null) player.sendSystemMessage(Component.empty().withStyle(ChatFormatting.GREEN).append(jabba.getDisplayName()).append(" ").append(what));
	}

	void save(ValueOutput out) {
		out.store("job_picks", PICKS, IntStream.range(0, CHOICES.size()).filter(this::picked).mapToObj(i -> CHOICES.get(i).icon).toList());
		out.store("job_builds", Build.CODEC.listOf(), builds);
		out.store("job_chests", BlockPos.CODEC.listOf(), chests);
		out.store("job_crops", BuiltInRegistries.ITEM.byNameCodec().listOf(), List.copyOf(crops));
		if (!active()) return;
		out.putString("job", kind.name());
		out.putString("job_phase", phase.name());
		out.storeNullable("job_away", Level.RESOURCE_KEY_CODEC, away);
		out.store("job_home", BlockPos.CODEC, home);
		out.store("job_site", BlockPos.CODEC, site);
		out.store("job_trail", Codec.LONG.listOf(), trail.stream().map(BlockPos::asLong).toList());
		out.store("job_heading", Direction.CODEC, heading);
		out.putIntArray("job_numbers", new int[] {worked, moves, lane, stuck, deep ? 1 : 0, turnRight ? 1 : 0, aside, turn, broken, crafted, patience, fetchCount, fetched});
		out.storeNullable("job_gate", BlockPos.CODEC, gate);
		if (kind == Kind.FETCH) out.store("job_fetch", BuiltInRegistries.ITEM.byNameCodec(), fetch);
		if (kind == Kind.DESTROY) out.store("job_wreck", UUIDUtil.STRING_CODEC, wreck);
		else if (kind != Kind.BUILD) return;
		out.putString("job_plan", planName);
		out.store("job_corner", BlockPos.CODEC, corner);
		out.putIntArray("job_building", new int[] {gathered ? 1 : 0, planTurn, stage, cursor, repaired});
	}

	void load(ValueInput in) {
		List<Block> picks = in.read("job_picks", PICKS).orElse(List.of());
		picked = IntStream.range(0, CHOICES.size()).filter(i -> picks.contains(CHOICES.get(i).icon)).mapToLong(i -> 1L << i).sum();
		builds.clear();
		in.read("job_builds", Build.CODEC.listOf()).ifPresent(builds::addAll);
		chests.clear();
		in.read("job_chests", BlockPos.CODEC.listOf()).ifPresent(chests::addAll);
		crops.clear();
		in.read("job_crops", BuiltInRegistries.ITEM.byNameCodec().listOf()).ifPresent(crops::addAll);
		wreck = in.read("job_wreck", UUIDUtil.STRING_CODEC).orElse(wreck);
		String job = in.getStringOr("job", "NONE");
		int[] n = in.getIntArray("job_numbers").orElse(new int[0]);
		if (job.equals("NONE") || n.length < 10) {
			letGo();
			return;
		}
		kind = Kind.valueOf(job);
		phase = Phase.valueOf(in.getStringOr("job_phase", "BACK"));
		home = in.read("job_home", BlockPos.CODEC).orElse(jabba.blockPosition());
		site = in.read("job_site", BlockPos.CODEC).orElse(home);
		trail.clear();
		in.read("job_trail", Codec.LONG.listOf()).ifPresent(l -> l.forEach(p -> trail.add(BlockPos.of(p))));
		heading = in.read("job_heading", Direction.CODEC).orElse(Direction.NORTH);
		worked = n[0];
		moves = n[1];
		lane = n[2];
		stuck = n[3];
		deep = n[4] == 1;
		turnRight = n[5] == 1;
		aside = n[6];
		turn = n[7];
		broken = n[8];
		crafted = n[9];
		gate = in.read("job_gate", BlockPos.CODEC).orElse(null);
		stops = null;
		patience = n.length > 10 ? n[10] : 6000;
		away = in.read("job_away", Level.RESOURCE_KEY_CODEC).orElse(in.getBooleanOr("job_nether", false) ? Level.NETHER : null); // 1.14.0 knew only the Nether
		fetch = in.read("job_fetch", BuiltInRegistries.ITEM.byNameCodec()).filter(JabbaFetch.items()::contains).orElse(null);
		fetchCount = n.length > 12 ? n[11] : 0;
		fetched = n.length > 12 ? n[12] : 0;
		if (kind == Kind.FETCH && fetch == null) phase = Phase.BACK; // the item is gone from the game, or from his list
		planName = in.getStringOr("job_plan", "");
		corner = in.read("job_corner", BlockPos.CODEC).orElse(home);
		int[] b = in.getIntArray("job_building").filter(a -> a.length == 5).orElse(new int[5]);
		gathered = b[0] == 1;
		planTurn = b[1];
		stage = b[2];
		cursor = b[3];
		repaired = b[4];
		forget();
		if (kind == Kind.MINE && phase == Phase.WORK) next = trail.isEmpty() ? site : trail.getLast();
	}
}
